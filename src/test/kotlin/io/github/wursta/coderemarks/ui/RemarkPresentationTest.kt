package io.github.wursta.coderemarks.ui

import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.Remark

class RemarkPresentationTest {
    @Test fun `opened snapshots format whole line and legacy locations without inferred columns`() {
        val legacy = Remark(path = "tr.php", startLine = 3, endLine = 5, codeSnapshot = "saved\ncode")
        for (remark in listOf(legacy, legacy.copy(anchorVersion = 1))) {
            assertEquals("tr.php#L3-L5\nCoordinates were saved when the remark was created.\n\nsaved\ncode",
                savedSnapshotText(remark))
            assertTrue(savedSnapshotText(remark.copy(endLine = 3)).startsWith("tr.php#L3\n"))
        }
        val exact = legacy.copy(anchorVersion = 1, startColumn = 8, endColumn = 12, exclusiveEndLine = 5)
        assertTrue(savedSnapshotText(exact).startsWith("tr.php#L3C8-L5C12\n"))
        assertEquals("Lines 3–5", detailsLocation(exact))
    }
    @Test fun `unavailable and historical snapshots preserve original text context and state`() {
        val exact = io.github.wursta.coderemarks.normalizeSelection("README.md", "prefix value\nnext", 7, 13,
            io.github.wursta.coderemarks.RemarkSource.EDITOR).remark("Review")
        for (remark in listOf(exact, exact.copy(source = io.github.wursta.coderemarks.RemarkSource.DIFF_OLD))) {
            val before = remark.copy()
            assertNull(io.github.wursta.coderemarks.resolveSavedRange(remark, "short"))
            val snapshot = savedSnapshotText(remark)
            assertTrue(snapshot.startsWith("README.md#L1C8-L2C1" +
                (if (remark.source == io.github.wursta.coderemarks.RemarkSource.DIFF_OLD) " (old version)" else "") + "\n"))
            assertTrue(snapshot.endsWith("\n\nvalue\n"))
            assertFalse(snapshot.contains("prefix"))
            assertEquals(before, remark)
        }
    }
    @Test fun `partial snapshots keep affected line labels and leave terminal row unnumbered`() {
        val exact = io.github.wursta.coderemarks.normalizeSelection("README.md", "prefix value\nnext", 7, 13,
            io.github.wursta.coderemarks.RemarkSource.EDITOR).remark("Review")
        assertEquals("1\n", snapshotLineNumbers(exact))
        assertEquals("Line 1", detailsLocation(exact))
        assertEquals("value\n", exact.codeSnapshot)
        val multiline = io.github.wursta.coderemarks.normalizeSelection("README.md", "prefix value\nnext", 7, 15,
            io.github.wursta.coderemarks.RemarkSource.EDITOR).remark("Review")
        assertEquals("1\n2", snapshotLineNumbers(multiline))
        assertEquals("Lines 1–2", detailsLocation(multiline))
        assertEquals("1\n2", snapshotLineNumbers(Remark(startLine = 1, endLine = 2, codeSnapshot = "whole\nlines", anchorVersion = 1)))
    }
    @Test fun `details show directory and single coordinate without repeating filename`() {
        val remark = Remark(path = "app/config/client.yaml", startLine = 17, endLine = 17)
        assertEquals("app/config · Line 17", detailsLocation(remark))
        assertEquals("app/config · Lines 17–20", detailsLocation(remark.copy(endLine = 20)))
        assertEquals("Line 17", detailsLocation(remark.copy(path = "client.yaml")))
    }

    @Test fun `preview normalizes whitespace to one line and preserves unicode`() {
        val remark = Remark(text = "  First\n\tsecond  😀  ")
        assertEquals("First second 😀", previewText(remark.text))
        assertEquals("  First\n\tsecond  😀  ", remark.text)
        assertEquals("", previewText("  \n "))
        assertEquals("😀".repeat(200), previewText("😀".repeat(200)))
    }

    @Test fun `path tooltip escapes markup and wraps long paths`() {
        val path = "directory/".repeat(12) + "<file>&.php"
        val tooltip = pathTooltip(path)
        assertTrue(tooltip.contains("<br>"))
        assertFalse(tooltip.contains("<file>"))
        assertTrue(tooltip.contains("&lt;file&gt;&amp;.php"))
        assertEquals(path, tooltip.removePrefix("<html>").removeSuffix("</html>")
            .replace("<br>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"))
    }
}
