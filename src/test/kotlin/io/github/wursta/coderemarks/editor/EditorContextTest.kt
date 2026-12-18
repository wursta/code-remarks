package io.github.wursta.coderemarks.editor

import com.intellij.diff.DiffVcsDataKeys
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.util.LineCol
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.diff.util.Side
import com.intellij.openapi.editor.impl.DocumentImpl
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.CaretModel
import com.intellij.openapi.editor.SelectionModel
import com.intellij.diff.contents.FileContent
import com.intellij.testFramework.LightVirtualFile
import io.github.wursta.coderemarks.MarkdownExporter
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.util.Pair
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vcs.FilePath
import com.intellij.openapi.vcs.history.VcsRevisionNumber
import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.RemarkSource
import io.github.wursta.coderemarks.SavedRange
import java.lang.reflect.Proxy

class EditorContextTest {
    private fun content(path: String, sourceText: String = "first\nsecond\nthird\n",
                        revision: VcsRevisionNumber = VcsRevisionNumber.NULL): DocumentContent {
        val filePath = Proxy.newProxyInstance(FilePath::class.java.classLoader, arrayOf(FilePath::class.java)) { _, method, _ ->
            when (method.name) { "getPath" -> path; else -> error("Unexpected call: ${method.name}") }
        } as FilePath
        return object : UserDataHolderBase(), DocumentContent {
            // DocumentImpl.getText normally enters an IDE read action; these tests do not start an application.
            private val backing = DocumentImpl(sourceText)
            private val doc = Proxy.newProxyInstance(Document::class.java.classLoader, arrayOf(Document::class.java)) { _, method, args ->
                if (method.name == "getText" && args?.singleOrNull() is TextRange) {
                    val range = args.single() as TextRange
                    sourceText.substring(range.startOffset, range.endOffset)
                } else method.invoke(backing, *(args ?: emptyArray()))
            } as Document
            override fun getDocument() = doc
            override fun getContentType(): FileType? = null
        }.apply { putUserData(DiffVcsDataKeys.REVISION_INFO, Pair.create(filePath, revision)) }
    }

    @Test fun `new file single side preserves new path and source lines`() {
        val context = EditorContext.fromContent("/project", content("/project/src/New.php"), 1..2, Side.RIGHT)
        assertEquals("src/New.php", context.path)
        assertEquals(RemarkSource.DIFF_NEW, context.source)
        assertEquals(2, context.startLine)
        assertEquals(3, context.endLine)
        assertEquals("second\nthird", context.code)
    }

    @Test fun `deleted file single side preserves old path and snapshot without a local file`() {
        val context = EditorContext.fromContent("/project", content("/project/src/Deleted.php"), 0..1, Side.LEFT)
        assertEquals("src/Deleted.php", context.path)
        assertEquals(RemarkSource.DIFF_OLD, context.source)
        assertEquals(1, context.startLine)
        assertEquals(2, context.endLine)
        assertEquals("first\nsecond", context.code)
    }

    @Test fun `single side keeps path and range validation`() {
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromContent("/project", content("/outside/New.php"), 0..0, Side.RIGHT)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromContent("/project", content("/project/New.php"), 0..10, Side.RIGHT)
        }
    }

    private fun editor(content: DocumentContent, line: Int, offsets: SavedRange? = null): Editor {
        val caret = Proxy.newProxyInstance(CaretModel::class.java.classLoader, arrayOf(CaretModel::class.java)) { _, method, _ ->
            when (method.name) { "getCaretCount" -> 1; else -> error(method.name) }
        } as CaretModel
        val selection = Proxy.newProxyInstance(SelectionModel::class.java.classLoader, arrayOf(SelectionModel::class.java)) { _, method, _ ->
            when (method.name) {
                "getSelectionStart" -> offsets?.start ?: content.document.getLineStartOffset(line)
                "getSelectionEnd" -> offsets?.end ?: content.document.getLineEndOffset(line)
                else -> error(method.name)
            }
        } as SelectionModel
        return Proxy.newProxyInstance(Editor::class.java.classLoader, arrayOf(Editor::class.java)) { _, method, _ ->
            when (method.name) {
                "getDocument" -> content.document
                "getCaretModel" -> caret
                "getSelectionModel" -> selection
                else -> error(method.name)
            }
        } as Editor
    }

    @Test fun `source panels preserve exact boundaries and normalize against source text`() {
        val text = "prefix value\n  whole  \nlast"
        for (side in listOf(Side.LEFT, Side.RIGHT)) {
            val source = content("/project/A.md", text)
            val exact = EditorContext.fromContent("/project", source, SavedRange(7, 13), side)
            assertEquals("value\n", exact.code)
            assertEquals(8, exact.startColumn)
            assertEquals(1, exact.endColumn)
            assertEquals(2, exact.exclusiveEndLine)
            assertEquals(1, exact.endLine)
            assertEquals(if (side == Side.LEFT) RemarkSource.DIFF_OLD else RemarkSource.DIFF_NEW, exact.source)
            val whole = EditorContext.fromContent("/project", source, SavedRange(15, 20), side)
            assertNull(whole.startColumn)
            assertEquals("  whole  ", whole.code)
        }
        val contents = (1..3).map { content("/project/$it.md", text) }
        val editors = contents.map { editor(it, 0, SavedRange(7, 13)) }
        for (index in editors.indices) {
            val result = EditorContext.fromThreeContents("/project", editors, contents, editors[index])
            assertEquals("${index + 1}.md", result.path)
            assertEquals("value\n", result.code)
            assertEquals(8, result.startColumn)
            assertEquals(2, result.exclusiveEndLine)
            assertEquals(RemarkSource.DIFF_OLD, result.source)
        }
        val document = contents.first().document
        val ordinary = EditorContext.context("/project", "/project/A.md", document, SavedRange(7, 12), RemarkSource.EDITOR)
        assertEquals("value", ordinary.code)
        assertEquals(8, ordinary.startColumn)
        assertEquals(13, ordinary.endColumn)
        assertEquals(RemarkSource.EDITOR, ordinary.source)
    }

    @Test fun `each amend panel can identify current local content independently of position`() {
        for (index in 0..2) {
            val contents = (0..2).map { panel ->
                val snapshot = content("/project/$panel.md", "prefix value\nnext")
                if (panel != index) snapshot else {
                    val local = object : LightVirtualFile("$panel.md") {
                        override fun isInLocalFileSystem() = true
                        override fun getPath() = "/project/$panel.md"
                    }
                    object : UserDataHolderBase(), DocumentContent, FileContent {
                        override fun getDocument() = snapshot.document
                        override fun getFile() = local
                        override fun getHighlightFile() = local
                        override fun getContentType(): FileType? = null
                    }
                }
            }
            val editors = contents.map { editor(it, 0, SavedRange(7, 12)) }
            val result = EditorContext.fromThreeContents("/project", editors, contents, editors[index])
            assertEquals(RemarkSource.DIFF_NEW, result.source)
            assertEquals("$index.md", result.path)
            assertEquals("value", result.code)
            assertEquals(8, result.startColumn)
            assertEquals(13, result.endColumn)
        }
    }

    @Test fun `each of three panels uses its own text renamed path and source lines`() {
        val contents = listOf(
            content("/project/old/A.php", "left\nleft 2"),
            content("/project/base/B.php", "base\nbase 2\nbase 3"),
            content("/project/deleted/C.php", "right\nright 2\nright 3\nright 4"))
        val editors = contents.mapIndexed { index, content -> editor(content, index + 1) }
        for (index in contents.indices) {
            val result = EditorContext.fromThreeContents("/project", editors, contents, editors[index])
            assertEquals(listOf("old/A.php", "base/B.php", "deleted/C.php")[index], result.path)
            assertEquals(index + 2, result.startLine)
            assertEquals(index + 2, result.endLine)
            assertEquals(listOf("left 2", "base 3", "right 4")[index], result.code)
            assertEquals(RemarkSource.DIFF_OLD, result.source)
            val exported = MarkdownExporter.export(listOf(result.remark("текст")))
            assertTrue(exported.contains("(old version)"))
            assertTrue(exported.contains(result.code))
        }
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromThreeContents("/project", editors, contents, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromThreeContents("/project", editors, contents, editor(contents[0], 0))
        }
    }

    @Test fun `historical right panel overrides side in one two and unified mappings`() {
        val revision = object : VcsRevisionNumber {
            override fun asString() = "historical"
            override fun compareTo(other: VcsRevisionNumber) = 0
        }
        val right = content("/project/renamed/Old.php", revision = revision)
        assertEquals(RemarkSource.DIFF_OLD, EditorContext.fromContent("/project", right, 0..0, Side.RIGHT).source)
    }

    @Test fun `three panels require version metadata and preserve range and project checks`() {
        val unknown = content("/project/A.php").apply { putUserData(DiffVcsDataKeys.REVISION_INFO, null) }
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromContent("/project", unknown, 0..0, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromContent("/project", content("/outside/A.php"), 0..0, null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EditorContext.fromContent("/project", content("/project/A.php"), 0..99, null)
        }
    }

    @Test fun `navigation descriptor supplies local path when revision and highlight metadata are absent`() {
        val snapshot = content("/project/Current.php")
        val local = object : LightVirtualFile("Current.php") {
            override fun isInLocalFileSystem() = true
            override fun getPath() = "/project/Current.php"
        }
        val project = Proxy.newProxyInstance(Project::class.java.classLoader, arrayOf(Project::class.java)) { _, method, _ ->
            when (method.name) {
                "isDisposed" -> false
                "toString" -> "test project"
                else -> error(method.name)
            }
        } as Project
        var position: LineCol? = null
        val navigatable = object : UserDataHolderBase(), DocumentContent {
            override fun getDocument() = snapshot.document
            override fun getContentType(): FileType? = null
            override fun getNavigatable(requested: LineCol): OpenFileDescriptor {
                position = requested
                return OpenFileDescriptor(project, local)
            }
        }
        val result = EditorContext.fromContent("/project", navigatable, 1..2, Side.RIGHT)
        assertEquals("Current.php", result.path)
        assertEquals(1, position?.line)
        assertEquals(0, position?.column)
        assertEquals(2, result.startLine)
        assertEquals(3, result.endLine)
        assertEquals("second\nthird", result.code)
        assertEquals(RemarkSource.DIFF_NEW, result.source)
    }

    @Test fun `local file content identifies current revision without relying on panel position`() {
        val snapshot = content("/project/Current.php")
        val local = object : LightVirtualFile("Current.php") {
            override fun isInLocalFileSystem() = true
            override fun getPath() = "/project/Current.php"
        }
        val current = object : UserDataHolderBase(), DocumentContent, FileContent {
            override fun getDocument() = snapshot.document
            override fun getFile() = local
            override fun getHighlightFile() = local
            override fun getContentType(): FileType? = null
        }
        assertEquals(RemarkSource.DIFF_NEW, EditorContext.fromContent("/project", current, 0..0, null).source)
    }
}
