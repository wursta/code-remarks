package io.github.wursta.coderemarks.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.*
import com.intellij.ui.DocumentAdapter
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.Remark
import java.awt.*
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.*
import javax.swing.event.DocumentEvent

internal class RemarkDetailsPanel(
    private val project: Project,
    private val navigate: (Remark) -> Unit,
    private val copy: (Remark) -> Unit,
    private val copyCode: (String) -> Unit,
    private val save: (String, String) -> Unit,
    private val resolve: (Remark) -> Unit,
    private val delete: (Remark) -> Unit,
) : JPanel(CardLayout()), Disposable {
    var current: Remark? = null
        private set
    private var draft: RemarkDraft? = null
    private val readText = textArea(CodeRemarksBundle.message("remark.text"), false)
    private val editor = textArea(CodeRemarksBundle.message("remark.edit"), true).apply { rows = 7 }
    private val error = JBLabel(" ", AllIcons.General.BalloonError, SwingConstants.LEFT).apply { isVisible = false }
    private val textCards = VisibleCardPanel()
    private val location = ActionLink("").apply {
        setExternalLinkIcon()
        putClientProperty("html.disable", true)
        minimumSize = Dimension(0, 0)
        addActionListener { current?.let(navigate) }
        toolTipText = CodeRemarksBundle.message("action.navigate")
        accessibleContext.accessibleName = CodeRemarksBundle.message("navigation.accessible")
    }
    private val fileIcon = JBLabel().apply { border = JBUI.Borders.emptyRight(4) }
    private val code = textArea(CodeRemarksBundle.message("code.saved"), false).apply { lineWrap = false }
    private val numbers = textArea(CodeRemarksBundle.message("code.lines"), false).apply { lineWrap = false; isFocusable = false }
    private val codeToggle = JButton().apply {
        horizontalAlignment = SwingConstants.LEFT
        isContentAreaFilled = false
        border = JBUI.Borders.empty(5, 0)
        putClientProperty("html.disable", true)
    }
    private val codeScroll = JBScrollPane(code).apply {
        setRowHeaderView(numbers)
        preferredSize = JBUI.size(0, 180)
        minimumSize = JBUI.emptySize()
        border = JBUI.Borders.empty()
    }
    private val codeBody = JPanel(BorderLayout()).apply { add(codeScroll, BorderLayout.CENTER); isVisible = false }
    private val codeHeader: JPanel
    private val header: JPanel
    private var snapshotLoaded = false
    private val resolveAction = object : DumbAwareAction(CodeRemarksBundle.message("action.resolve"), null, AllIcons.Actions.Checked),
        com.intellij.openapi.actionSystem.ex.CustomComponentAction {
        override fun createCustomComponent(presentation: com.intellij.openapi.actionSystem.Presentation, place: String): JComponent =
            object : com.intellij.openapi.actionSystem.impl.ActionButtonWithText(this, presentation, place,
                com.intellij.openapi.actionSystem.ActionToolbar.DEFAULT_MINIMUM_BUTTON_SIZE) {
                override fun getMargins() = JBUI.insets(4, 8)
            }.apply { border = JBUI.Borders.empty(2) }

        init { templatePresentation.putClientProperty(com.intellij.openapi.actionSystem.ex.ActionUtil.SHOW_TEXT_IN_TOOLBAR, true) }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
        override fun update(event: AnActionEvent) {
            event.presentation.isEnabled = current != null
            event.presentation.text = if (current?.resolved == true) CodeRemarksBundle.message("action.reopen") else CodeRemarksBundle.message("action.resolve")
            event.presentation.description = null
            event.presentation.icon = if (current?.resolved == true) AllIcons.Actions.Rollback else
                com.intellij.util.IconUtil.toSize(AllIcons.Actions.Checked, JBUI.scale(16), JBUI.scale(16))
        }
        override fun actionPerformed(event: AnActionEvent) {
            if (finishEditing()) current?.let(resolve)
        }
    }
    private val resolveToolbar = actionToolbar("CodeRemarks.Resolve", DefaultActionGroup(resolveAction), this)
    private val resolveRow = JPanel(GridBagLayout()).apply {
        isOpaque = false
        add(resolveToolbar.component, GridBagConstraints().apply {
            weightx = 1.0; anchor = GridBagConstraints.EAST
        })
    }
    private val metadata = object : JBLabel() {
        override fun getToolTipText(event: java.awt.event.MouseEvent): String? =
            if (preferredSize.width > width) current?.let { pathTooltip(it.path) } else null
    }.apply {
        foreground = UIUtil.getContextHelpForeground()
        font = secondaryFont()
        putClientProperty("html.disable", true)
    }
    private val toolbar = actionToolbar("CodeRemarks.Details", DefaultActionGroup().apply {
        add(uiAction(CodeRemarksBundle.message("action.copy"), AllIcons.Actions.Copy, { current != null }, shortcuts = PanelShortcut.COPY.shortcuts) { current?.let(copy) })
        add(uiAction(CodeRemarksBundle.message("action.edit"), AllIcons.Actions.Edit, { current != null && draft == null }, shortcuts = PanelShortcut.EDIT.shortcuts) { beginEditing() })
        add(uiAction(CodeRemarksBundle.message("action.delete"), AllIcons.General.Delete, { current != null }, shortcuts = PanelShortcut.DELETE.shortcuts) {
            if (finishEditing()) current?.let(delete)
        })
    }, this)

    init {
        border = JBUI.Borders.empty(8, 10)
        minimumSize = JBUI.size(0, 140)
        add(JPanel(BorderLayout()).apply {
            add(JBLabel(CodeRemarksBundle.message("remark.select"), SwingConstants.CENTER).apply {
                foreground = UIUtil.getContextHelpForeground()
            }, BorderLayout.CENTER)
        }, "empty")
        textCards.isOpaque = false
        textCards.add(readText, "read")
        val editPanel = JPanel(BorderLayout(JBUI.scale(4), JBUI.scale(6))).apply {
            isOpaque = false
            add(JBScrollPane(editor).apply { minimumSize = JBUI.emptySize() }, BorderLayout.CENTER)
            add(JPanel(BorderLayout()).apply {
                isOpaque = false
                add(error, BorderLayout.NORTH)
                add(JPanel(FlowLayout(FlowLayout.LEFT, 0, JBUI.scale(4))).apply {
                    isOpaque = false
                    add(JButton(CodeRemarksBundle.message("action.save")).apply { addActionListener { saveEditing() } })
                    add(JButton(CodeRemarksBundle.message("action.cancel")).apply { addActionListener { cancelEditing() } })
                }, BorderLayout.SOUTH)
            }, BorderLayout.SOUTH)
        }
        textCards.add(editPanel, "edit")
        editor.document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(event: DocumentEvent) { draft?.text = editor.text; error.isVisible = false }
        })
        bind(editor, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "save") { saveEditing() }
        bind(editor, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.META_DOWN_MASK), "save") { saveEditing() }
        bind(editor, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel") { cancelEditing() }
        val codeToolbar = actionToolbar("CodeRemarks.Snapshot", DefaultActionGroup().apply {
            add(uiAction(CodeRemarksBundle.message("action.copy.code"), AllIcons.Actions.Copy, { current?.codeSnapshot?.isNotEmpty() == true }) {
                current?.let { copyCode(it.codeSnapshot) }
            })
        }, this)
        codeHeader = JPanel(BorderLayout()).apply {
            isOpaque = false
            border = javax.swing.BorderFactory.createCompoundBorder(
                com.intellij.ui.RoundedLineBorder(com.intellij.ui.JBColor.border(), JBUI.scale(12), JBUI.scale(1)), JBUI.Borders.empty(2, 8))
            add(JPanel(BorderLayout()).apply {
                isOpaque = false
                add(codeToggle, BorderLayout.CENTER)
                add(codeToolbar.component, BorderLayout.EAST)
            }, BorderLayout.NORTH)
            add(codeBody, BorderLayout.CENTER)
        }
        codeToggle.addActionListener {
            if (!snapshotLoaded) {
                current?.let { remark ->
                    code.text = remark.codeSnapshot
                    code.caretPosition = 0
                    numbers.text = remark.codeSnapshot.lines().indices.joinToString("\n") { (remark.startLine + it).toString() }
                }
                snapshotLoaded = true
            }
            codeBody.isVisible = !codeBody.isVisible
            updateCodeToggle()
            revalidate()
        }
        val stack = object : JPanel(GridBagLayout()), Scrollable {
            override fun getScrollableTracksViewportWidth() = true
            override fun getScrollableTracksViewportHeight() = false
            override fun getPreferredScrollableViewportSize(): Dimension = preferredSize
            override fun getScrollableUnitIncrement(visibleRect: Rectangle, orientation: Int, direction: Int) = JBUI.scale(16)
            override fun getScrollableBlockIncrement(visibleRect: Rectangle, orientation: Int, direction: Int) = visibleRect.height
        }.apply {
            isOpaque = false
            val c = GridBagConstraints().apply {
                gridx = 0; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL; anchor = GridBagConstraints.NORTHWEST
            }
            listOf(textCards, codeHeader).forEachIndexed { index, component ->
                c.gridy = index; c.insets = JBUI.insets(0, 0, 6, 0); add(component, c)
            }
            c.gridy = 2; c.weighty = 1.0; c.insets = JBUI.emptyInsets(); add(Box.createVerticalGlue(), c)
        }
        header = JPanel(BorderLayout()).apply {
            isOpaque = false
            add(JPanel(BorderLayout()).apply {
                isOpaque = false
                add(fileIcon, BorderLayout.WEST)
                add(this@RemarkDetailsPanel.location, BorderLayout.CENTER)
                add(toolbar.component, BorderLayout.EAST)
            }, BorderLayout.NORTH)
            add(metadata, BorderLayout.SOUTH)
        }
        add(JPanel(BorderLayout(0, JBUI.scale(6))).apply {
            isOpaque = false
            add(header, BorderLayout.NORTH)
            add(JBScrollPane(stack).apply {
                border = JBUI.Borders.empty(); horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            }, BorderLayout.CENTER)
            add(resolveRow, BorderLayout.SOUTH)
        }, "remark")
        (layout as CardLayout).show(this, "empty")
    }

    fun select(remark: Remark?): Boolean {
        if (current?.id != remark?.id && !finishEditing()) return false
        val changed = current?.id != remark?.id
        current = remark
        (layout as CardLayout).show(this, if (remark == null) "empty" else "remark")
        if (remark != null) {
            location.text = remark.path.substringAfterLast('/')
            metadata.text = detailsLocation(remark)
            metadata.toolTipText = ""
            fileIcon.icon = FileTypeRegistry.getInstance().getFileTypeByFileName(remark.path.substringAfterLast('/')).icon
            location.toolTipText = pathTooltip(remark.path)
            if (draft == null) { readText.text = remark.text; readText.caretPosition = 0 }
            if (changed) {
                codeBody.isVisible = false
                snapshotLoaded = false
                code.text = ""; numbers.text = ""
            }
            codeToggle.text = CodeRemarksBundle.message("code.title")
            codeToggle.isEnabled = remark.codeSnapshot.isNotEmpty()
            codeHeader.isVisible = remark.codeSnapshot.isNotEmpty()
            updateCodeToggle()
        }
        toolbar.updateActionsAsync()
        resolveToolbar.updateActionsAsync()
        updateTheme()
        revalidate()
        return true
    }

    fun beginEditing() {
        if (draft != null) { editor.requestFocusInWindow(); return }
        val remark = current ?: return
        draft = RemarkDraft(remark.id, remark.text)
        editor.text = remark.text
        error.isVisible = false
        (textCards.layout as CardLayout).show(textCards, "edit")
        editor.requestFocusInWindow()
        toolbar.updateActionsAsync()
    }

    fun finishEditing(): Boolean {
        val session = draft ?: return true
        if (!session.dirty) { cancelEditing(); return true }
        return when (Messages.showDialog(project, CodeRemarksBundle.message("remark.save.confirm"), "Code Remarks",
            arrayOf(CodeRemarksBundle.message("action.save"), CodeRemarksBundle.message("action.discard"), CodeRemarksBundle.message("action.cancel")), 0, Messages.getQuestionIcon())) {
            0 -> saveEditing()
            1 -> { cancelEditing(); true }
            else -> false
        }
    }

    private fun saveEditing(): Boolean {
        val session = draft ?: return true
        if (!session.valid) {
            error.text = CodeRemarksBundle.message("error.remark.required")
            error.isVisible = true
            editor.requestFocusInWindow()
            return false
        }
        draft = null
        current = current?.copy(text = session.text.trim())
        readText.text = session.text.trim()
        (textCards.layout as CardLayout).show(textCards, "read")
        save(session.id, session.text)
        toolbar.updateActionsAsync()
        return true
    }

    private fun cancelEditing() {
        draft = null
        readText.text = current?.text ?: ""
        (textCards.layout as CardLayout).show(textCards, "read")
        toolbar.updateActionsAsync()
    }

    fun updateTheme() {
        val scheme = EditorColorsManager.getInstance().globalScheme
        code.font = scheme.getFont(EditorFontType.PLAIN)
        numbers.font = code.font
        code.foreground = scheme.defaultForeground; code.background = scheme.defaultBackground; code.isOpaque = true
        numbers.foreground = scheme.getColor(EditorColors.LINE_NUMBERS_COLOR) ?: UIUtil.getContextHelpForeground()
        numbers.background = scheme.defaultBackground; numbers.isOpaque = true
        codeScroll.viewport.background = scheme.defaultBackground
        codeScroll.rowHeader.background = scheme.defaultBackground
        readText.foreground = UIUtil.getLabelForeground()
        readText.font = UIUtil.getLabelFont()
        editor.font = UIUtil.getLabelFont()
        codeToggle.font = UIUtil.getLabelFont()
        codeToggle.foreground = UIUtil.getLabelForeground()
        metadata.font = secondaryFont()
        metadata.foreground = UIUtil.getContextHelpForeground()
        minimumSize = Dimension(0, insets.top + insets.bottom + header.preferredSize.height +
            readText.getFontMetrics(readText.font).height * 2 + readText.insets.top + readText.insets.bottom +
            maxOf(resolveRow.preferredSize.height, JBUI.scale(28)) + (if (codeHeader.isVisible) codeHeader.preferredSize.height -
                (if (codeBody.isVisible) codeBody.preferredSize.height else 0) else 0) + JBUI.scale(24))
    }

    private fun updateCodeToggle() {
        val arrow = if (codeBody.isVisible) AllIcons.General.ArrowDown else AllIcons.General.ArrowRight
        codeToggle.icon = com.intellij.ui.RowIcon(arrow,
            com.intellij.util.ui.EmptyIcon.create(JBUI.scale(6), 0), AllIcons.Nodes.Tag)
        codeToggle.toolTipText = if (codeBody.isVisible) CodeRemarksBundle.message("code.collapse") else CodeRemarksBundle.message("code.expand")
    }

    override fun dispose() = Unit

    companion object {
        private fun textArea(name: String, editable: Boolean) = JBTextArea().apply {
            isEditable = editable; lineWrap = true; wrapStyleWord = true
            font = UIUtil.getLabelFont(); border = JBUI.Borders.empty(4)
            isOpaque = editable; accessibleContext.accessibleName = name
        }

        internal fun bind(component: JComponent, key: KeyStroke, id: String, run: () -> Unit) {
            component.getInputMap(JComponent.WHEN_FOCUSED).put(key, id)
            component.actionMap.put(id, object : AbstractAction() {
                override fun actionPerformed(event: ActionEvent) = run()
            })
        }
    }
}

// CardLayout normally reserves the taller editor even while the short read-only card is visible.
internal class VisibleCardPanel : JPanel(CardLayout()) {
    override fun getPreferredSize(): Dimension = components.firstOrNull { it.isVisible }?.preferredSize ?: Dimension()
    override fun getMinimumSize(): Dimension = components.firstOrNull { it.isVisible }?.minimumSize ?: Dimension()
}
