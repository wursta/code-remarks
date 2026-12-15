package io.github.wursta.coderemarks.editor

import com.intellij.codeInsight.hint.HintManager
import com.intellij.codeInsight.hint.HintManagerImpl
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.event.SelectionEvent
import com.intellij.openapi.editor.event.SelectionListener
import com.intellij.openapi.project.Project
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.ActionToolbarListener
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.ui.HintHint
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.LightweightHint
import com.intellij.ui.codeFloatingToolbar.CodeFloatingToolbar
import com.intellij.util.ui.JBUI
import java.awt.Dimension
import java.awt.Point
import java.awt.Rectangle
import java.awt.BorderLayout
import javax.swing.JPanel
import javax.swing.SwingUtilities

class SelectionButtonListener : EditorFactoryListener {
    override fun editorCreated(event: EditorFactoryEvent) {
        event.editor.project?.takeUnless { it.isDisposed }?.getService(SelectionButtonService::class.java)
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        event.editor.project?.takeUnless { it.isDisposed }?.getServiceIfCreated(SelectionButtonService::class.java)?.released(event.editor)
    }
}

@Service(Service.Level.PROJECT)
class SelectionButtonService(private val project: Project) : Disposable {
    private var toolbarLifetime: Disposable? = null
    private var hint: LightweightHint? = null
    private var hintEditor: Editor? = null
    private var mouseEditor: Editor? = null
    private var disposed = false
    private var selectionVersion = 0

    init {
        val events = EditorFactory.getInstance().eventMulticaster
        events.addSelectionListener(object : SelectionListener {
            override fun selectionChanged(event: SelectionEvent) {
                if (event.editor.project !== project) return
                hide()
                if (mouseEditor == null) schedule(event.editor)
            }
        }, this)
        events.addEditorMouseListener(object : EditorMouseListener {
            override fun mousePressed(event: EditorMouseEvent) {
                if (event.editor.project !== project) return
                mouseEditor = event.editor
                hide()
            }
            override fun mouseReleased(event: EditorMouseEvent) {
                if (event.editor.project !== project) return
                mouseEditor = null
                if (!event.mouseEvent.isPopupTrigger && SwingUtilities.isLeftMouseButton(event.mouseEvent)) {
                    schedule(event.editor)
                }
            }
        }, this)
    }

    private fun schedule(editor: Editor) {
        SwingUtilities.invokeLater {
            if (disposed || project.isDisposed || editor.isDisposed || mouseEditor != null ||
                project.getServiceIfCreated(RemarkDraftService::class.java)?.isOpen == true ||
                !editor.contentComponent.isShowing || !editor.contentComponent.hasFocus() ||
                !editor.selectionModel.hasSelection() || editor.caretModel.caretCount != 1 ||
                !needsSelectionFallback(editor.editorKind, CodeFloatingToolbar.getToolbar(editor) != null)) return@invokeLater
            show(editor)
        }
    }

    private fun show(editor: Editor) {
        hide()
        val manager = ActionManager.getInstance()
        val version = selectionVersion
        val lifetime = Disposer.newDisposable("CodeRemarks selection toolbar")
        toolbarLifetime = lifetime
        Disposer.register(this, lifetime)
        val toolbar = manager.createActionToolbar("CodeRemarks.Selection",
            DefaultActionGroup(manager.getAction("CodeRemarks.Add")), true)
        toolbar.targetComponent = editor.contentComponent
        if (toolbar is Disposable) Disposer.register(lifetime, toolbar)
        val shown = showSelectionToolbar(toolbar, lifetime, show = { panel ->
            showToolbar(editor, panel)
        }, updated = {
            // addNotify can start an update while the hint is still being shown.
            SwingUtilities.invokeLater {
                if (version == selectionVersion && !disposed && !project.isDisposed &&
                    !editor.isDisposed && hint?.isVisible == true) {
                    if (mouseEditor != null || !editor.selectionModel.hasSelection() ||
                        !needsSelectionFallback(editor.editorKind, CodeFloatingToolbar.getToolbar(editor) != null) ||
                        editor.caretModel.caretCount != 1 || !toolbar.hasVisibleActions() ||
                        project.getServiceIfCreated(RemarkDraftService::class.java)?.isOpen == true) {
                        hide()
                    } else {
                        val popup = hint ?: return@invokeLater
                        val point = toolbarLocation(editor, popup.component)
                        if (point == null) hide() else {
                            popup.pack()
                            popup.setLocation(RelativePoint(editor.contentComponent, point))
                        }
                    }
                }
            }
        })
        if (!shown) hide()
    }

    private fun toolbarLocation(editor: Editor, panel: javax.swing.JComponent): Point? {
        val selected = editor.selectionModel
        return selectionButtonLocation(editor.offsetToXY(selected.selectionStart),
            editor.offsetToXY((selected.selectionEnd - 1).coerceAtLeast(selected.selectionStart)),
            editor.scrollingModel.visibleArea, panel.preferredSize, editor.lineHeight,
            JBUI.scale(4))
    }

    private fun showToolbar(editor: Editor, panel: javax.swing.JComponent): Boolean {
        val point = toolbarLocation(editor, panel) ?: return false
        val popup = LightweightHint(panel).apply {
            setForceShowAsPopup(true)
        }
        hint = popup
        hintEditor = editor
        val layeredPoint = SwingUtilities.convertPoint(editor.contentComponent, point,
            editor.contentComponent.rootPane.layeredPane)
        HintManagerImpl.getInstanceImpl().showEditorHint(popup, editor, layeredPoint,
            HintManager.HIDE_BY_ESCAPE or HintManager.HIDE_BY_ANY_KEY or HintManager.HIDE_BY_TEXT_CHANGE or
                HintManager.HIDE_BY_SCROLLING or HintManager.HIDE_BY_CARET_MOVE or HintManager.HIDE_BY_OTHER_HINT,
            0, false, HintHint(editor.contentComponent, point).setAwtTooltip(false).setRequestFocus(false))
        return popup.isVisible
    }

    internal fun released(editor: Editor) {
        if (hintEditor === editor) hide()
        if (mouseEditor === editor) mouseEditor = null
    }

    internal fun hide() {
        selectionVersion++
        hint?.hide()
        hint = null
        hintEditor = null
        toolbarLifetime?.let(Disposer::dispose)
        toolbarLifetime = null
    }

    override fun dispose() { disposed = true; hide(); mouseEditor = null }
}

/** A toolbar must be showing before its public update API will populate its actions. */
internal fun showSelectionToolbar(toolbar: ActionToolbar, lifetime: Disposable,
                                  show: (JPanel) -> Boolean, updated: () -> Unit): Boolean {
    val panel = JPanel(BorderLayout()).apply { add(toolbar.component, BorderLayout.CENTER) }
    toolbar.addListener(object : ActionToolbarListener {
        override fun actionsUpdated() = updated()
    }, lifetime)
    if (!show(panel)) return false
    toolbar.updateActionsAsync()
    return true
}

internal fun needsSelectionFallback(kind: EditorKind, nativeToolbarPresent: Boolean): Boolean =
    (kind == EditorKind.MAIN_EDITOR || kind == EditorKind.DIFF) && !nativeToolbarPresent

internal fun selectionButtonLocation(start: Point, end: Point, visible: Rectangle, size: Dimension,
                                    lineHeight: Int, gap: Int = 4): Point? {
    if (size.width <= 0 || size.height <= 0 || size.width > visible.width || size.height > visible.height) return null
    val top = minOf(start.y, end.y)
    val bottom = maxOf(start.y, end.y) + lineHeight
    val left = if (start.y == end.y) minOf(start.x, end.x) else visible.x
    val right = if (start.y == end.y) maxOf(start.x, end.x) + 1 else visible.x + visible.width
    val selected = Rectangle(left, top, right - left, bottom - top).intersection(visible)
    if (selected.isEmpty) return null
    val x = minOf(start.x, end.x).coerceIn(visible.x, visible.x + visible.width - size.width)
    val below = selected.y + selected.height + gap
    val above = selected.y - size.height - gap
    val y = when {
        below + size.height <= visible.y + visible.height -> below
        above >= visible.y -> above
        else -> return null
    }
    return Point(x, y)
}
