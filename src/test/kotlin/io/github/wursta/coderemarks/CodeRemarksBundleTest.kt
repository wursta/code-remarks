package io.github.wursta.coderemarks

import org.junit.Assert.*
import org.junit.Test
import java.text.MessageFormat
import java.util.Locale
import java.util.ResourceBundle

class CodeRemarksBundleTest {
    private val baseName = "messages.CodeRemarksBundle"
    private val control = ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES)

    private fun bundle(locale: Locale) = ResourceBundle.getBundle(baseName, locale, javaClass.classLoader, control)

    @Test fun `English and Russian bundles contain matching valid message patterns`() {
        val english = bundle(Locale.ROOT)
        val russian = bundle(Locale.forLanguageTag("ru"))
        assertEquals(english.keySet(), russian.keySet())
        for (key in english.keySet()) {
            val source = MessageFormat(english.getString(key), Locale.ENGLISH)
            val translated = MessageFormat(russian.getString(key), Locale.forLanguageTag("ru"))
            assertEquals("Message parameters for $key", source.formatsByArgumentIndex.size, translated.formatsByArgumentIndex.size)
            assertTrue("Empty English message: $key", english.getString(key).isNotBlank())
            assertTrue("Empty Russian message: $key", russian.getString(key).isNotBlank())
        }
        assertEquals("Save", english.getString("action.save"))
        assertEquals("Сохранить", russian.getString("action.save"))
        assertEquals("Строки 1000–1002", MessageFormat(russian.getString("line.range"))
            .format(arrayOf("1000", "1002")))
    }

    @Test fun `regional Russian resolves translation and unsupported languages fall back to English`() {
        assertEquals("Сохранить", bundle(Locale.forLanguageTag("ru-RU")).getString("action.save"))
        assertEquals("Save", bundle(Locale.GERMAN).getString("action.save"))
        assertEquals(" (old version)", bundle(Locale.ENGLISH).getString("version.old.suffix"))
        assertEquals(" · старая версия", bundle(Locale.forLanguageTag("ru")).getString("version.old.inline"))
    }

    @Test fun `coordinates remain ungrouped in localized UI labels`() {
        val remark = Remark(startLine = 1000, endLine = 1002)
        assertEquals("Lines 1000–1002", io.github.wursta.coderemarks.ui.lineLabel(remark))
    }
}
