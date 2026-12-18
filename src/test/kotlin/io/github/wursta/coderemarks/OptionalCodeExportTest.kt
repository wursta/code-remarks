package io.github.wursta.coderemarks

import org.junit.Assert.*
import org.junit.Test

class OptionalCodeExportTest {
    @Test fun `omitting snippets preserves comments locations order and old version labels`() {
        val first = Remark(path = "src/First.kt", startLine = 12, endLine = 16,
            text = "Keep this comment\n```\nAnd its fences", codeSnapshot = "privateCode()")
        val old = Remark(path = "old.php", startLine = 3, endLine = 3, text = "Old comment",
            codeSnapshot = "````\nsecret", source = RemarkSource.DIFF_OLD)
        val remarks = listOf(first, first.copy(resolved = true), old)
        val before = remarks.map { it.copy() }
        val expected = "1. ${first.copiedLocation()}\n   Keep this comment\n   ```\n   And its fences\n\n" +
            "2. ${old.copiedLocation()}\n   Old comment\n"
        assertEquals(expected, MarkdownExporter.export(remarks, "", false))
        assertEquals("Introduction\n\n$expected", MarkdownExporter.export(remarks, "Introduction", false))
        assertEquals(before, remarks)
        assertEquals("", MarkdownExporter.export(emptyList(), "Introduction", false))
        assertEquals("", MarkdownExporter.export(listOf(first.copy(resolved = true)), "", false))
        val withCode = MarkdownExporter.export(remarks, "", true)
        assertEquals(MarkdownExporter.export(remarks, ""), withCode)
        assertTrue(withCode.contains("```kotlin\n   privateCode()\n   ```"))
        assertTrue(withCode.contains("`````php\n   ````\n   secret\n   `````"))
    }
}
