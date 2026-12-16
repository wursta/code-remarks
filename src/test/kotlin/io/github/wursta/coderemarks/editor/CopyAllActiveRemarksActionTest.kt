package io.github.wursta.coderemarks.editor

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory

class CopyAllActiveRemarksActionTest {
    @Test fun `copy action is registered without shortcuts and existing add action is unchanged`() {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(Path.of("src/main/resources/META-INF/plugin.xml").toFile())
        val actions = document.getElementsByTagName("action")
        val copy = (0 until actions.length).map { actions.item(it) as org.w3c.dom.Element }
            .single { it.getAttribute("id") == "CodeRemarks.CopyAllActive" }
        assertEquals(CopyAllActiveRemarksAction::class.java.name, copy.getAttribute("class"))
        assertEquals(0, copy.getElementsByTagName("keyboard-shortcut").length)
        val add = (0 until actions.length).map { actions.item(it) as org.w3c.dom.Element }
            .single { it.getAttribute("id") == "CodeRemarks.Add" }
        assertEquals(AddRemarkAction::class.java.name, add.getAttribute("class"))
        assertEquals(0, add.getElementsByTagName("keyboard-shortcut").length)
        assertEquals(3, add.getElementsByTagName("add-to-group").length)
    }

}
