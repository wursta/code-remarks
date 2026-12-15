package io.github.wursta.coderemarks.ui

import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.Remark

class RemarkPresentationTest {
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
