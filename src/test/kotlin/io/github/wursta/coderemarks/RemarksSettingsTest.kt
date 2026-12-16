package io.github.wursta.coderemarks

import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.util.xmlb.XmlSerializer
import org.junit.Assert.*
import org.junit.Test

class RemarksSettingsTest {
    private val remark = Remark(path = "src/Example.php", startLine = 7, endLine = 7,
        text = "Почему здесь нужен повторный запрос?", codeSnapshot = "load();")

    @Test fun `export supports default custom multiline and absent introductions`() {
        val body = MarkdownExporter.export(listOf(remark), "")
        assertTrue(body.startsWith("1. src/Example.php:7–7\n"))
        assertEquals(body, MarkdownExporter.export(listOf(remark), " \n "))
        assertEquals("Вопросы\nи пожелания\n\n$body",
            MarkdownExporter.export(listOf(remark), "Вопросы\nи пожелания"))
        assertEquals(RemarksSettings.DEFAULT_INTRODUCTION + "\n\n" + body, MarkdownExporter.export(listOf(remark)))
        assertEquals("", MarkdownExporter.export(emptyList(), "Не копировать без пунктов"))
        assertEquals("", MarkdownExporter.export(listOf(remark.copy(resolved = true)), "Вступление"))
    }

    @Test fun `settings round trip preserves custom and empty text without sharing mutable state`() {
        val settings = RemarksSettings()
        assertEquals(RemarksSettings.DEFAULT_INTRODUCTION, settings.introduction)
        for (text in listOf("Мои вопросы <>&\nИ пожелания", "")) {
            settings.introduction = text
            val saved = settings.state
            val restored = XmlSerializer.deserialize(XmlSerializer.serialize(saved), RemarksSettingsState::class.java)
            val loaded = RemarksSettings()
            loaded.loadState(restored)
            restored.introduction = "Не должно изменить сервис"
            saved.introduction = "Тоже не должно изменить сервис"
            assertEquals(text, loaded.introduction)
            assertEquals(text, settings.introduction)
        }
        settings.loadState(RemarksSettingsState())
        assertEquals(RemarksSettings.DEFAULT_INTRODUCTION, settings.introduction)
        assertEquals(Service.Level.APP, RemarksSettings::class.java.getAnnotation(Service::class.java).value.single())
        assertEquals("code-remarks.xml", RemarksSettings::class.java.getAnnotation(State::class.java).storages.single().value)
    }

    @Test fun `default stays implicit while legacy stored and empty introductions are preserved`() {
        val settings = RemarksSettings()
        assertNull(settings.state.introduction)
        settings.introduction = RemarksSettings.DEFAULT_INTRODUCTION
        assertNull(settings.state.introduction)
        val legacy = org.jdom.Element("state").addContent(org.jdom.Element("option")
            .setAttribute("name", "introduction").setAttribute("value", "Сохранённое вступление"))
        settings.loadState(XmlSerializer.deserialize(legacy, RemarksSettingsState::class.java))
        assertEquals("Сохранённое вступление", settings.introduction)
        assertEquals("Сохранённое вступление", settings.state.introduction)
        settings.introduction = ""
        assertEquals("", settings.state.introduction)
    }

    @Test fun `snippet setting round trips and updates independently from introduction`() {
        val settings = RemarksSettings()
        assertTrue(settings.includeCodeSnippets)
        for (include in listOf(false, true)) {
            settings.includeCodeSnippets = include
            settings.introduction = "Custom introduction"
            assertEquals(include, settings.includeCodeSnippets)
            val state = settings.state
            val restored = XmlSerializer.deserialize(XmlSerializer.serialize(state), RemarksSettingsState::class.java)
            val loaded = RemarksSettings()
            loaded.loadState(restored)
            state.includeCodeSnippets = !include
            restored.includeCodeSnippets = !include
            assertEquals(include, loaded.includeCodeSnippets)
            assertEquals(include, settings.includeCodeSnippets)
            loaded.includeCodeSnippets = !include
            assertEquals("Custom introduction", loaded.introduction)
        }
        val legacy = org.jdom.Element("state").addContent(org.jdom.Element("option")
            .setAttribute("name", "introduction").setAttribute("value", "Legacy introduction"))
        settings.loadState(XmlSerializer.deserialize(legacy, RemarksSettingsState::class.java))
        assertTrue(settings.includeCodeSnippets)
        assertEquals("Legacy introduction", settings.introduction)
    }

    @Test fun `changing snippet preference preserves all explicitly stored introductions`() {
        val oldDefault = "Review the following code comments: make the necessary changes and answer the questions. " +
            "Paths are relative to the project root; line numbers and code snippets were saved when the remarks were created."
        for (text in listOf(null, "", "Custom", oldDefault)) {
            val settings = RemarksSettings()
            settings.loadState(RemarksSettingsState().also { it.introduction = text })
            settings.includeCodeSnippets = false
            assertEquals(text, settings.state.introduction)
            assertEquals(text ?: RemarksSettings.DEFAULT_INTRODUCTION, settings.introduction)
        }
    }

}
