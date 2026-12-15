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
                    val line = (remark.startLine - 1).coerceIn(0, document.lineCount - 1)
                    OpenFileDescriptor(project, file, line, 0)
                }.expireWith(project).executeSynchronously()
            }
            override fun onSuccess() {
                if (project.isDisposed) return
                val target = descriptor
                if (target == null) {
                    Messages.showInfoMessage(project, CodeRemarksBundle.message("navigation.unavailable"), "Code Remarks")
                    showSnapshot(remark)
                } else FileEditorManager.getInstance(project).openTextEditor(target, true)?.let { editor ->
                    val document = editor.document
                    val start = (remark.startLine - 1).coerceIn(0, document.lineCount - 1)
                    val end = (remark.endLine - 1).coerceIn(start, document.lineCount - 1)
                    editor.selectionModel.setSelection(document.getLineStartOffset(start), document.getLineEndOffset(end))
                }
            }
            override fun onThrowable(error: Throwable) {
                if (!project.isDisposed) {
                    Messages.showInfoMessage(project, error.message ?: CodeRemarksBundle.message("error.file.unavailable"), "Code Remarks")
                    showSnapshot(remark)
                }
            }
        }.queue()
    }

    private fun showSnapshot(remark: Remark) {
        val file = LightVirtualFile("Code Remarks — ${remark.path.substringAfterLast('/')}",
            CodeRemarksBundle.message("snapshot.content", remark.location(), remark.codeSnapshot))
        file.isWritable = false
        FileEditorManager.getInstance(project).openFile(file, true)
    }

}
