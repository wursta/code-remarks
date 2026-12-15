package io.github.wursta.coderemarks.editor

import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ide.ActivityTracker
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.ui.DialogWrapper
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.RemarksService
import io.github.wursta.coderemarks.ui.RemarkDialog

class AddRemarkAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        configureAddRemarkLabel(event.presentation, event.place)
        event.presentation.isEnabledAndVisible = event.project?.let {
            !it.isDisposed && it.getServiceIfCreated(RemarkDraftService::class.java)?.isOpen != true
        } == true &&
            (event.getData(CommonDataKeys.EDITOR) != null || event.getData(DiffDataKeys.CURRENT_EDITOR) != null)
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        if (project.isDisposed) return
        val drafts = project.getService(RemarkDraftService::class.java)
        if (drafts.isOpen) return
        val context = try { EditorContext.capture(event) } catch (e: IllegalArgumentException) {
            Messages.showInfoMessage(project, e.message ?: CodeRemarksBundle.message("error.selection"), "Code Remarks")
            return
        }
        val draft = drafts.begin(context) ?: return
        val sourceToolbar = event.inputEvent?.component?.let(ActionToolbar::findToolbarBy)
        fun refreshToolbars() {
            // Invalidate timer-driven action updates, including the native floating toolbar.
            ActivityTracker.getInstance().inc()
            sourceToolbar?.takeIf { it.component.isShowing }?.updateActionsAsync()
        }
        try {
            project.getServiceIfCreated(SelectionButtonService::class.java)?.hide()
            refreshToolbars()
            val dialog = RemarkDialog(project, context.remark("").location())
            draft.closeWindow = { dialog.close(DialogWrapper.CANCEL_EXIT_CODE) }
            Disposer.register(dialog.disposable) {
                val confirmed = dialog.isOK
                val remark = drafts.finish(draft, if (confirmed && !project.isDisposed) dialog.comment else null)
                if (!project.isDisposed) {
                    refreshToolbars()
                    if (remark != null) {
                        RemarksService.get(project).add(remark)
                        ToolWindowManager.getInstance(project).getToolWindow("Code Remarks")?.show()
                    }
                }
            }
            dialog.show()
        } catch (error: Throwable) {
            val close = draft.closeWindow
            drafts.finish(draft, null)
            close()
            refreshToolbars()
            throw error
        }
    }
}

internal fun configureAddRemarkLabel(presentation: Presentation, place: String) {
    if (place == "CodeRemarks.Selection") {
        presentation.text = CodeRemarksBundle.message("action.add")
        presentation.description = null
        presentation.putClientProperty(ActionUtil.SHOW_TEXT_IN_TOOLBAR, true)
    }
}
