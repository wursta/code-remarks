package io.github.wursta.coderemarks.ui

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.LightVirtualFile
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.Remark
import io.github.wursta.coderemarks.RemarkSource
import io.github.wursta.coderemarks.projectRelativePath
import io.github.wursta.coderemarks.resolveSavedRange
import io.github.wursta.coderemarks.copiedLocation
import java.nio.file.Path

internal class RemarkNavigation(private val project: Project) {
    fun open(remark: Remark) {
        if (remark.source == RemarkSource.DIFF_OLD) { showSnapshot(remark); return }
        object : Task.Backgroundable(project, CodeRemarksBundle.message("navigation.task"), false) {
            private var descriptor: OpenFileDescriptor? = null
            override fun run(indicator: ProgressIndicator) {
                val base = project.basePath ?: return
                val path = Path.of(base).resolve(remark.path).normalize()
                if (projectRelativePath(base, path.toString()) == null) return
                val file = LocalFileSystem.getInstance().findFileByNioFile(path) ?: return
                descriptor = ReadAction.nonBlocking<OpenFileDescriptor?> {
                    val document = FileDocumentManager.getInstance().getDocument(file) ?: return@nonBlocking null
                    val range = resolveSavedRange(remark, document.charsSequence.toString()) ?: return@nonBlocking null
                    OpenFileDescriptor(project, file, range.start)
                }.expireWith(project).executeSynchronously()
            }
            override fun onSuccess() {
                if (project.isDisposed) return
                val target = descriptor
                if (target == null) {
                    showUnavailableSnapshot(remark)
                    return
                }
                val editor = FileEditorManager.getInstance(project).openTextEditor(target, true)
                if (editor == null) {
                    showUnavailableSnapshot(remark)
                    return
                }
                val range = resolveSavedRange(remark, editor.document.charsSequence.toString())
                if (range == null) {
                    showUnavailableSnapshot(remark)
                } else {
                    editor.caretModel.moveToOffset(range.start)
                    editor.selectionModel.setSelection(range.start, range.end)
                }
            }
            override fun onThrowable(error: Throwable) {
                if (!project.isDisposed) {
                    Messages.showInfoMessage(project, error.message ?: CodeRemarksBundle.message("error.file.unavailable"), CodeRemarksBundle.message("plugin.name"))
                    showSnapshot(remark)
                }
            }
        }.queue()
    }

    private fun showUnavailableSnapshot(remark: Remark) {
        Messages.showInfoMessage(project, CodeRemarksBundle.message("navigation.unavailable"), CodeRemarksBundle.message("plugin.name"))
        showSnapshot(remark)
    }

    private fun showSnapshot(remark: Remark) {
        val file = LightVirtualFile(CodeRemarksBundle.message("snapshot.title", remark.path.substringAfterLast('/')),
            savedSnapshotText(remark))
        file.isWritable = false
        FileEditorManager.getInstance(project).openFile(file, true)
    }

}

internal fun savedSnapshotText(remark: Remark): String =
    CodeRemarksBundle.message("snapshot.content", remark.copiedLocation(), remark.codeSnapshot)
