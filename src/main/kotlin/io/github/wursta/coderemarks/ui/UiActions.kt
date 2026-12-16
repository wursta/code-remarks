package io.github.wursta.coderemarks.ui

import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.actionSystem.toolbarLayout.ToolbarLayoutStrategy
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.project.DumbAwareAction
import javax.swing.Icon
import javax.swing.JComponent

internal fun uiAction(text: String, icon: Icon? = null, enabled: () -> Boolean = { true },
    showText: Boolean = false, description: String = text, shortcuts: ShortcutSet? = null, run: () -> Unit): AnAction =
    object : DumbAwareAction(text, description, icon) {
        init {
            templatePresentation.putClientProperty(com.intellij.openapi.actionSystem.ex.ActionUtil.SHOW_TEXT_IN_TOOLBAR, showText)
            if (shortcuts != null) {
                registerCustomShortcutSet(shortcuts, null)
                nativeShortcutHint(templatePresentation, this)
            }
        }
        override fun getActionUpdateThread() = ActionUpdateThread.EDT
        override fun update(event: AnActionEvent) {
            event.presentation.isEnabled = enabled()
            if (shortcuts != null) nativeShortcutHint(event.presentation, this)
        }
        override fun actionPerformed(event: AnActionEvent) { if (enabled()) run() }
    }

internal fun actionToolbar(place: String, group: ActionGroup, target: JComponent): ActionToolbar =
    ActionManager.getInstance().createActionToolbar(place, group, true).apply {
        targetComponent = target
        setLayoutStrategy(ToolbarLayoutStrategy.AUTOLAYOUT_STRATEGY)
        component.isOpaque = false
        if (target is Disposable && this is Disposable) Disposer.register(target, this)
    }

internal data class RemarkDraft(val id: String, val original: String, var text: String = original) {
    val dirty get() = text != original
    val valid get() = text.isNotBlank()
}

internal fun expandFileGroups(tree: javax.swing.JTree, model: RemarksTreeModel, collapsedPaths: MutableSet<String>) {
    model.groupNodes().forEach { node ->
        collapsedPaths.remove((node.userObject as FileGroup).path)
        tree.expandPath(javax.swing.tree.TreePath(node.path))
    }
}


internal fun toggleFileGroups(tree: javax.swing.JTree, model: RemarksTreeModel, collapsedPaths: MutableSet<String>) {
    if (model.groupNodes().any { tree.isExpanded(javax.swing.tree.TreePath(it.path)) })
        collapseFileGroups(tree, model, collapsedPaths)
    else expandFileGroups(tree, model, collapsedPaths)
}
