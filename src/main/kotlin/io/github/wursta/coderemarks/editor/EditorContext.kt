package io.github.wursta.coderemarks.editor

import com.intellij.diff.DiffVcsDataKeys
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.contents.FileContent
import com.intellij.diff.tools.simple.SimpleThreesideDiffViewer
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.util.DiffDataKeys
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.diff.tools.util.side.OnesideTextDiffViewer
import com.intellij.diff.util.LineCol
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.diff.util.Side
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.*

object EditorContext {
    fun capture(event: AnActionEvent): RemarkContext {
        val project = requireNotNull(event.project) { CodeRemarksBundle.message("error.project") }
        val root = requireNotNull(project.basePath) { CodeRemarksBundle.message("error.project.root") }
        val viewer = event.getData(DiffDataKeys.DIFF_VIEWER)
        val request = event.getData(DiffDataKeys.DIFF_REQUEST)
        val editor = event.getData(CommonDataKeys.EDITOR) ?: event.getData(DiffDataKeys.CURRENT_EDITOR)
        require(event.getData(DiffDataKeys.MERGE_VIEWER) == null) {
            CodeRemarksBundle.message("error.merge") }
        return when (viewer) {
            // shortcut: unified diff uses platform implementation API, recheck before supporting a new IDE branch.
            is UnifiedDiffViewer -> {
                require(viewer.isContentGood && !viewer.isStateIsOutOfDate && !viewer.hasPendingRediff()) {
                    CodeRemarksBundle.message("error.diff.pending") }
                val offsets = trimSelectionBoundaryLines(viewer.editor.document.charsSequence.toString(), selection(viewer.editor))
                val selected = selectedLines(offsets.start, offsets.end, viewer.editor.document::getLineNumber)
                val mapped = mapUnifiedLines(selected) { line ->
                    DiffLines(viewer.transferLineFromOnesideStrict(Side.LEFT, line),
                        viewer.transferLineFromOnesideStrict(Side.RIGHT, line))
                }
                val side = if (mapped.old) Side.LEFT else Side.RIGHT
                val content = viewer.getContent(side)
                val sourceOffsets = mapUnifiedSelection(viewer.editor.document.charsSequence.toString(),
                    content.document.charsSequence.toString(), offsets, mapped)
                fromContent(root, content, sourceOffsets, side)
            }
            is OnesideTextDiffViewer -> {
                require(!viewer.hasPendingRediff()) { CodeRemarksBundle.message("error.diff.pending") }
                fromContent(root, viewer.content, selection(viewer.editor), viewer.side)
            }
            is SimpleThreesideDiffViewer -> {
                require(!viewer.hasPendingRediff()) { CodeRemarksBundle.message("error.diff.pending") }
                fromThreeContents(root, viewer.editors, com.intellij.diff.util.ThreeSide.values().map(viewer::getContent), editor)
            }
            is TwosideTextDiffViewer -> {
                require(!viewer.hasPendingRediff()) { CodeRemarksBundle.message("error.diff.pending") }
                val side = when (editor) {
                    viewer.editor1 -> Side.LEFT
                    viewer.editor2 -> Side.RIGHT
                    else -> viewer.currentSide
                }
                fromContent(root, viewer.getContent(side), selection(viewer.getEditor(side)), side)
            }
            else -> {
                require(viewer == null && request == null && event.getData(DiffDataKeys.MERGE_VIEWER) == null) {
                    CodeRemarksBundle.message("error.diff.unsupported") }
                val current = requireNotNull(editor) { CodeRemarksBundle.message("error.editor.line") }
                val file = requireNotNull(FileDocumentManager.getInstance().getFile(current.document)) {
                    CodeRemarksBundle.message("error.editor.file") }
                require(file.isInLocalFileSystem) { CodeRemarksBundle.message("error.file.local") }
                context(root, file.path, current.document, selection(current), RemarkSource.EDITOR)
            }
        }
    }

    internal fun selection(editor: Editor): SavedRange {
        require(editor.caretModel.caretCount == 1) { CodeRemarksBundle.message("error.selection.single") }
        val selection = editor.selectionModel
        return SavedRange(minOf(selection.selectionStart, selection.selectionEnd), maxOf(selection.selectionStart, selection.selectionEnd))
    }

    internal fun fromThreeContents(root: String, editors: List<Editor>, contents: List<DocumentContent>, editor: Editor?): RemarkContext {
        val index = editors.indexOfFirst { it === editor }
        require(editors.size == 3 && contents.size == 3 && index >= 0) {
            CodeRemarksBundle.message("error.diff.side") }
        return fromContent(root, contents[index], selection(editors[index]), null)
    }

    internal fun fromContent(root: String, content: DocumentContent, lines: IntRange, side: Side?): RemarkContext {
        require(lines.first >= 0 && lines.last < content.document.lineCount) {
            CodeRemarksBundle.message("error.lines.unavailable") }
        return fromContent(root, content, SavedRange(content.document.getLineStartOffset(lines.first),
            content.document.getLineEndOffset(lines.last)), side)
    }

    internal fun fromContent(root: String, content: DocumentContent, offsets: SavedRange, side: Side?): RemarkContext {
        val firstLine = content.document.getLineNumber(offsets.start)
        // Revision metadata preserves the old path when a file was renamed or deleted.
        val path = content.getUserData(DiffVcsDataKeys.REVISION_INFO)?.first?.path
            ?: content.highlightFile?.takeIf { it.isInLocalFileSystem }?.path
            ?: (content.getNavigatable(LineCol(firstLine, 0)) as? OpenFileDescriptor)
                ?.file?.takeIf { it.isInLocalFileSystem }?.path
        return context(root, requireNotNull(path) { CodeRemarksBundle.message("error.diff.path") },
            content.document, offsets, contentSource(content, side))
    }

    private fun contentSource(content: DocumentContent, side: Side?): RemarkSource {
        val revision = content.getUserData(DiffVcsDataKeys.REVISION_INFO)
        return when {
            revision != null && (side == null || revision.second != VcsRevisionNumber.NULL) -> RemarkSource.DIFF_OLD
            content is FileContent && content.file.isInLocalFileSystem -> RemarkSource.DIFF_NEW
            side != null -> if (side == Side.LEFT) RemarkSource.DIFF_OLD else RemarkSource.DIFF_NEW
            else -> throw IllegalArgumentException(CodeRemarksBundle.message("error.diff.version"))
        }
    }

    internal fun context(root: String, path: String, document: Document, offsets: SavedRange, source: RemarkSource): RemarkContext {
        val relative = requireNotNull(projectRelativePath(root, path)) { CodeRemarksBundle.message("error.file.outside") }
        return normalizeSelection(relative, document.charsSequence.toString(), offsets.start, offsets.end, source)
    }
}
