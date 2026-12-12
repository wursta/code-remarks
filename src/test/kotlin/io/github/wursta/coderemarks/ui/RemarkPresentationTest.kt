package io.github.wursta.coderemarks.ui

import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.Remark
import java.awt.Font
import java.awt.image.BufferedImage

class RemarkPresentationTest {
    @Test fun `details show directory and single coordinate without repeating filename`() {
        val remark = Remark(path = "app/config/client.yaml", startLine = 17, endLine = 17)
        assertEquals("app/config · Line 17", detailsLocation(remark))
        assertEquals("app/config · Lines 17–20", detailsLocation(remark.copy(endLine = 20)))
        assertEquals("Line 17", detailsLocation(remark.copy(path = "client.yaml")))
    }

    @Test fun `preview wraps to two lines at native metrics and preserves narrow unicode`() {
        val graphics = BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics()
        try {
            val metrics = graphics.getFontMetrics(Font(Font.DIALOG, Font.PLAIN, 13))
            val lines = previewLines("Проверить обработку ошибки и повторные запросы. ".repeat(10), metrics, 180)
            assertEquals(2, lines.size)
            assertTrue(lines.last().endsWith("…"))
            assertTrue(lines.all { metrics.stringWidth(it) <= 180 })
            assertEquals(listOf("Коротко"), previewLines("Коротко", metrics, 180))
            assertTrue(previewLines("  \n ", metrics, 180).isEmpty())
            assertTrue(previewLines("Коротко", metrics, 0).isEmpty())
            assertTrue(previewLines("😀".repeat(200), metrics, 40).all { metrics.stringWidth(it) <= 40 })
        } finally { graphics.dispose() }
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
