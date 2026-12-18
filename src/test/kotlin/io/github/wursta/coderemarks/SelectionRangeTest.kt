package io.github.wursta.coderemarks

import com.intellij.util.xmlb.XmlSerializer
import org.junit.Assert.*
import org.junit.Test

class SelectionRangeTest {
    private fun capture(text: String, start: Int, end: Int) =
        normalizeSelection("README.md", text, start, end, RemarkSource.EDITOR)

    @Test fun `selected whitespace on previous row is excluded before whole line normalization`() {
        val text = "previous text \t\n| Copy | Pending |\nnext"
        val start = text.indexOf(" \t")
        val end = text.indexOf("\nnext")
        val context = capture(text, start, end)
        assertEquals(2, context.startLine)
        assertEquals(2, context.endLine)
        assertNull(context.startColumn)
        assertEquals("| Copy | Pending |", context.code)
        assertEquals("README.md#L2", context.remark("Review").copiedLocation())
        assertEquals(context, capture(text, end, start))
        assertEquals(SavedRange(text.indexOf('|'), end), resolveSavedRange(context.remark("Review"), text))
    }

    @Test fun `blank outer rows are removed while indentation and interior blank rows remain`() {
        val text = "before \n \t\n  first  \n\t\n  last \t\n \t\n  after"
        val context = capture(text, text.indexOf(" \n"), text.indexOf("after"))
        assertEquals(3, context.startLine)
        assertEquals(5, context.endLine)
        assertNull(context.startColumn)
        assertEquals("  first  \n\t\n  last \t", context.code)
        assertEquals(context, capture(text, text.indexOf("after"), text.indexOf(" \n")))
    }

    @Test fun `dropping blank boundary rows preserves partial endpoints on retained rows`() {
        val text = "before \n  value suffix\n \tafter"
        val first = capture(text, text.indexOf(" \n"), text.indexOf(" suffix"))
        assertEquals("  value", first.code)
        assertEquals(2, first.startLine)
        assertEquals(1, first.startColumn)
        assertEquals(8, first.endColumn)
        val last = capture(text, text.indexOf("value") + 1, text.indexOf("after"))
        assertEquals("alue suffix", last.code)
        assertEquals(2, last.startLine)
        assertEquals(2, last.endLine)
        assertEquals(4, last.startColumn)
        assertEquals(15, last.endColumn)
        assertEquals(2, last.exclusiveEndLine)
    }

    @Test fun `blank only selections retain a target and Unicode whitespace is content`() {
        for (text in listOf(" \t\n \n\t", "\n\n", "  ")) {
            assertEquals(SavedRange(0, text.length), trimSelectionBoundaryLines(text, SavedRange(0, text.length)))
            assertTrue(capture(text, 0, text.length).remark("Review").hasValidAnchor())
        }
        val unicode = capture("x\u00a0\nwhole", 1, 8)
        assertEquals(1, unicode.startLine)
        assertEquals("\u00a0\nwhole", unicode.code)
        assertEquals(2, unicode.startColumn)
    }

    @Test fun `unified side classification excludes discarded whitespace boundary rows`() {
        val display = "old \nnew text\n  old again"
        val offsets = trimSelectionBoundaryLines(display, SavedRange(3, 16))
        val lines = selectedLines(offsets.start, offsets.end, RangeText(display)::lineAt)
        val mapped = mapUnifiedLines(lines) { line ->
            if (line == 1) DiffLines(-1, 0) else DiffLines(line, -1)
        }
        val source = "new text"
        val range = mapUnifiedSelection(display, source, offsets, mapped)
        val context = normalizeSelection("new.md", source, range.start, range.end, RemarkSource.DIFF_NEW)
        assertEquals("new text", context.code)
        assertNull(context.startColumn)
        assertEquals(1, context.startLine)
        assertEquals(1, context.endLine)
    }

    @Test fun `whole lines include omitted spaces and tabs but exclude final separator`() {
        val text = " \tfirst  \n\tsecond\t\nlast"
        for ((start, end) in listOf(0 to 10, 2 to 7, 0 to 9, 2 to 18)) {
            val context = capture(text, start, end)
            assertNull(context.startColumn)
            assertEquals(1, context.anchorVersion)
            assertEquals(if (end > 10) " \tfirst  \n\tsecond\t" else " \tfirst  ", context.code)
        }
        assertEquals(capture(text, 2, 7), capture(text, 7, 2))
    }

    @Test fun `non whitespace at either boundary preserves both endpoints`() {
        val text = "abc def ghi\nsecond\nthird"
        for ((start, end) in listOf(1 to 7, 0 to 7, 4 to 11, 4 to 16, 4 to 18)) {
            val context = capture(text, start, end)
            assertEquals(text.substring(start, end), context.code)
            assertNotNull(context.startColumn)
            assertTrue(context.remark("Review").hasValidAnchor())
            assertEquals(SavedRange(start, end), resolveSavedRange(context.remark("Review"), text))
        }
        val nextLine = capture(text, 4, 19)
        assertEquals(2, nextLine.endLine)
        assertEquals(3, nextLine.exclusiveEndLine)
        assertEquals(1, nextLine.endColumn)
        assertTrue(nextLine.code.endsWith('\n'))
    }

    @Test fun `caret empty lines empty document and EOF capture whole lines`() {
        for ((text, offset, expected) in listOf(Triple("", 0, ""), Triple("a\n\n", 2, ""),
            Triple("a\n", 2, ""), Triple("abc", 3, "abc"), Triple("abc", 1, "abc"))) {
            val context = capture(text, offset, offset)
            assertEquals(expected, context.code)
            assertNull(context.startColumn)
            assertNotNull(resolveSavedRange(context.remark("Review"), text))
        }
    }

    @Test fun `columns count UTF16 units and tabs independently of visual layout`() {
        val text = "x\t😀word\nnext"
        val context = capture(text, 4, 8)
        assertEquals(5, context.startColumn)
        assertEquals(9, context.endColumn)
        assertEquals("word", context.code)
        assertEquals(SavedRange(4, 8), resolveSavedRange(context.remark("Review"), text))
        assertEquals(8, RangeText(text).boundary(1, 9))
        assertNull(RangeText(text).boundary(1, 10))
        assertNull(RangeText(text).boundary(2, Int.MAX_VALUE))
        val normalized = "a\r\nb\r\n".replace("\r\n", "\n")
        assertEquals("a\nb", capture(normalized, 0, 4).code)
    }

    @Test fun `invalid and incomplete metadata is rejected before adding`() {
        val exact = capture("abc def", 1, 5).remark("Review")
        for (invalid in listOf(exact.copy(anchorVersion = 0), exact.copy(anchorVersion = 2),
            exact.copy(startColumn = null), exact.copy(endColumn = 0), exact.copy(exclusiveEndLine = null),
            exact.copy(endColumn = 1), exact.copy(endLine = 2), exact.copy(exclusiveEndLine = 0))) {
            assertFalse(invalid.toString(), invalid.hasValidAnchor())
            assertThrows(IllegalArgumentException::class.java) { RemarksState().add(invalid) }
        }
    }

    @Test fun `new ranges are strict while legacy coordinates clamp without changing state`() {
        val exact = capture("prefix value\nsecond", 7, 12).remark("Review")
        val before = exact.copy()
        assertEquals(SavedRange(7, 12), resolveSavedRange(exact, "xxxxxx other\nsecond"))
        assertNull(resolveSavedRange(exact, "short"))
        assertNull(resolveSavedRange(exact.copy(endColumn = Int.MAX_VALUE), "prefix value\nsecond"))
        assertNull(resolveSavedRange(capture("prefix value\nsecond", 7, 13).remark("Review"), "prefix value"))
        val line = capture("a\nb\nc", 2, 5).remark("Review")
        assertNull(resolveSavedRange(line, "a\nb"))
        assertEquals(SavedRange(2, 5), resolveSavedRange(line, "x\ny\nz"))
        assertEquals(SavedRange(0, 1), resolveSavedRange(Remark(startLine = 12, endLine = 16), "x"))
        assertEquals(before, exact)
    }

    @Test fun `XML round trips preserve exact whole line and legacy interpretation`() {
        val state = RemarksState().apply {
            add(capture("abc def\nnext", 1, 8).remark("Exact"))
            add(capture("abc\nnext", 0, 4).remark("Line"))
            add(Remark(path = "old.kt", text = "Legacy", resolved = true))
        }
        val restored = XmlSerializer.deserialize(XmlSerializer.serialize(state), RemarksState::class.java)
        assertEquals(state.remarks, restored.remarks)
        assertEquals(0, restored.remarks.last().anchorVersion)
        assertNull(restored.remarks.last().startColumn)
    }

    @Test fun `unified boundaries map only verified source lines beside hunk changes`() {
        val display = "context\nold text\nnew text\nlast"
        val source = "before\ncontext\nold text\nafter"
        val offsets = SavedRange(10, 17)
        val mapped = mapUnifiedLines(1..1) { DiffLines(2, -1) }
        val range = mapUnifiedSelection(display, source, offsets, mapped)
        assertEquals("d text\n", source.substring(range.start, range.end))
        val context = normalizeSelection("old.md", source, range.start, range.end, RemarkSource.DIFF_OLD)
        assertEquals(3, context.endLine)
        assertEquals(4, context.exclusiveEndLine)
        assertEquals(1, context.endColumn)
        for (old in listOf(false, true)) {
            val mapping = MappedLines(old, 1..1)
            assertEquals(SavedRange(8, 11), mapUnifiedSelection("prefix\nabc\n", "before\nabc\n", SavedRange(8, 11), mapping))
        }
        assertThrows(IllegalArgumentException::class.java) {
            mapUnifiedSelection("abc\n", "xyz\n", SavedRange(1, 3), MappedLines(false, 0..0))
        }
    }

    @Test fun `copied locations preserve exclusive endpoints and omit UI columns`() {
        val exact = capture("prefix value\nnext", 7, 13).remark("Review")
        assertEquals("README.md#L1C8-L2C1", exact.copiedLocation())
        assertEquals("README.md:1–1", exact.location())
        assertEquals("README.md#L1C2-L1C5", capture("abcdef", 1, 4).remark("Review").copiedLocation())
        assertEquals("file#L12", Remark(path = "file", startLine = 12, endLine = 12).copiedLocation())
        assertEquals("file#L12-L16", Remark(path = "file", startLine = 12, endLine = 16).copiedLocation())
        for (snippets in listOf(false, true)) {
            val before = exact.copy()
            val output = MarkdownExporter.export(listOf(exact), "Introduction", snippets)
            assertTrue(output.startsWith("Introduction\n\n1. README.md#L1C8-L2C1\n"))
            assertEquals(before, exact)
            assertEquals(snippets, output.contains("   value\n"))
        }
    }
}
