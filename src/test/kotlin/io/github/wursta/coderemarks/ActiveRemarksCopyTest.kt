package io.github.wursta.coderemarks

import org.junit.Assert.*
import org.junit.Test

class ActiveRemarksCopyTest {
    @Test fun `bulk requests freeze exact anchors with and without snapshots`() {
        for (include in listOf(false, true)) {
            val first = normalizeSelection("A.md", "prefix ```value\nnext", 7, 16, RemarkSource.EDITOR).remark("First")
            val old = first.copy(id = "old", path = "old.md", source = RemarkSource.DIFF_OLD, text = "Second")
            val before = listOf(first.copy(), old.copy())
            val operation = ActiveRemarksCopy()
            val request = operation.begin(listOf(first, old), "Introduction", include)!!
            first.startColumn = 2
            old.exclusiveEndLine = 99
            val output = request.export()
            assertEquals(MarkdownExporter.export(before, "Introduction", include), output)
            assertTrue(output.contains("1. A.md#L1C8-L2C1"))
            assertTrue(output.contains("2. old.md#L1C8-L2C1 (old version)"))
            assertEquals(include, output.contains("   ````markdown\n   ```value\n"))
            operation.finish(request)
        }
    }
    @Test fun `copy captures saved active remarks and introduction without a panel`() {
        val first = Remark(path = "first.php", text = "First", codeSnapshot = "original")
        val resolved = Remark(path = "resolved.php", text = "Resolved", resolved = true)
        val last = Remark(path = "last.php", text = "Last", source = RemarkSource.DIFF_OLD)
        val snapshot = listOf(first, resolved, last)
        val expected = MarkdownExporter.export(snapshot, "Review these remarks")
        val operation = ActiveRemarksCopy()
        val request = operation.begin(snapshot, "Review these remarks")!!
        first.text = "Changed after invocation"
        first.codeSnapshot = "new code"
        last.resolved = true
        assertEquals(expected, request.export())
        assertFalse(request.export().contains("resolved.php"))
        assertTrue(operation.isCopying)
        operation.finish(request)
        assertFalse(operation.isCopying)
    }

    @Test fun `empty and resolved only requests do not start or replace clipboard contents`() {
        val operation = ActiveRemarksCopy()
        var clipboard = "Existing clipboard"
        for (snapshot in listOf(emptyList(), listOf(Remark(text = "Done", resolved = true)))) {
            operation.begin(snapshot, "Introduction")?.let { clipboard = it.export() }
            assertEquals("Existing clipboard", clipboard)
            assertFalse(operation.isCopying)
        }
    }

    @Test fun `busy guard rejects both entry points and ignores stale completion`() {
        val operation = ActiveRemarksCopy()
        val snapshot = listOf(Remark(path = "a.kt", text = "Saved"))
        val first = operation.begin(snapshot, "")!!
        assertNull(operation.begin(snapshot, ""))
        operation.finish(first)
        val second = operation.begin(snapshot, "")!!
        operation.finish(first)
        assertTrue(operation.isCopying)
        assertNull(operation.begin(snapshot, ""))
        operation.finish(second)
        assertFalse(operation.isCopying)
    }

    @Test fun `project operations are independent`() {
        val first = ActiveRemarksCopy()
        val second = ActiveRemarksCopy()
        val snapshot = listOf(Remark(path = "a.kt", text = "Saved"))
        val request = first.begin(snapshot, "")!!
        assertNotNull(second.begin(snapshot, ""))
        first.finish(request)
        assertFalse(first.isCopying)
        assertTrue(second.isCopying)
    }
    @Test fun `copy captures snippet preference for each request`() {
        val settings = RemarksSettings()
        settings.includeCodeSnippets = false
        val remark = Remark(path = "a.kt", text = "Saved comment", codeSnapshot = "secret code")
        val operation = ActiveRemarksCopy()
        val request = operation.begin(listOf(remark), "Introduction", settings.includeCodeSnippets)!!
        settings.includeCodeSnippets = true
        assertEquals("Introduction\n\n1. a.kt#L1\n   Saved comment\n", request.export())
        operation.finish(request)
        val next = operation.begin(listOf(remark), "", settings.includeCodeSnippets)!!
        assertEquals(MarkdownExporter.export(listOf(remark), "", true), next.export())
        assertTrue(next.export().contains("secret code"))
    }

}
