package io.github.wursta.coderemarks.editor

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import io.github.wursta.coderemarks.RemarksCopyService

class CopyAllActiveRemarksAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabled = event.project?.takeUnless { it.isDisposed }
            ?.let { RemarksCopyService.get(it).canCopy() } == true
    }

    override fun actionPerformed(event: AnActionEvent) {
        event.project?.takeUnless { it.isDisposed }?.let { RemarksCopyService.get(it).copyAllActive() }
    }
}
