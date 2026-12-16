package io.github.wursta.coderemarks

import com.intellij.ide.ActivityTracker
import com.intellij.openapi.components.Service
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.wm.StatusBar
import com.intellij.util.messages.Topic
import java.awt.datatransfer.StringSelection
import javax.swing.SwingUtilities

fun interface RemarksCopyListener { fun changed() }

@Service(Service.Level.PROJECT)
class RemarksCopyService(private val project: Project) {
    private val operation = ActiveRemarksCopy()

    fun canCopy(): Boolean = !project.isDisposed && !operation.isCopying &&
        RemarksService.get(project).snapshot().any { !it.resolved }

    fun copyAllActive() {
        check(SwingUtilities.isEventDispatchThread())
        if (project.isDisposed) return
        val settings = RemarksSettings.get()
        val request = operation.begin(RemarksService.get(project).snapshot(), settings.introduction, settings.includeCodeSnippets) ?: return
        try {
            changed()
            object : Task.Backgroundable(project, CodeRemarksBundle.message("copy.task"), true) {
                private var message = ""
                override fun run(indicator: ProgressIndicator) {
                    indicator.checkCanceled()
                    message = request.export()
                    indicator.checkCanceled()
                }
                override fun onSuccess() {
                    if (!project.isDisposed && message.isNotEmpty()) {
                        CopyPasteManager.getInstance().setContents(StringSelection(message))
                        StatusBar.Info.set(CodeRemarksBundle.message("copy.done"), project)
                    }
                }
                override fun onThrowable(error: Throwable) {
                    if (!project.isDisposed) Messages.showErrorDialog(project,
                        error.message ?: CodeRemarksBundle.message("error.copy"), CodeRemarksBundle.message("plugin.name"))
                }
                override fun onFinished() { finish(request) }
            }.queue()
        } catch (error: Throwable) {
            finish(request)
            throw error
        }
    }

    private fun finish(request: ActiveRemarksCopy.Request) {
        operation.finish(request)
        changed()
    }

    private fun changed() {
        if (!project.isDisposed) {
            ActivityTracker.getInstance().inc()
            project.messageBus.syncPublisher(CHANGED).changed()
        }
    }

    companion object {
        val CHANGED = Topic.create("Code Remarks copy state changed", RemarksCopyListener::class.java)
        fun get(project: Project): RemarksCopyService = project.getService(RemarksCopyService::class.java)
    }
}
