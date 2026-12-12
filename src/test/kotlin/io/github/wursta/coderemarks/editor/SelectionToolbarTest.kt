package io.github.wursta.coderemarks.editor

import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.ex.ActionUtil
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.util.JDOMUtil
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class SelectionToolbarTest {
    private fun action() = JDOMUtil.load(Files.readString(Path.of("src/main/resources/META-INF/plugin.xml")))
        .getChild("actions").getChildren("action").single { it.getAttributeValue("id") == "CodeRemarks.Add" }

    @Test fun `same add action is registered in the native floating toolbar`() {
        assertTrue(action().getChildren("add-to-group").any { it.getAttributeValue("group-id") == "Floating.CodeToolbar" })
    }

    @Test fun `context menus and native toolbar share the comment icon`() {
        val action = action()
        assertEquals("AllIcons.General.Balloon", action.getAttributeValue("icon"))
        val groups = action.getChildren("add-to-group").map { it.getAttributeValue("group-id") }
        assertTrue(groups.containsAll(listOf("Floating.CodeToolbar", "EditorPopupMenu", "Diff.EditorPopupMenu")))
    }

    @Test fun `own hint is suppressed in normal editors even before the native toolbar initializes`() {
        assertFalse(needsSelectionFallback(EditorKind.MAIN_EDITOR, false))
        assertFalse(needsSelectionFallback(EditorKind.MAIN_EDITOR, true))
        assertFalse(needsSelectionFallback(EditorKind.DIFF, true))
        assertTrue(needsSelectionFallback(EditorKind.DIFF, false))
        assertFalse(needsSelectionFallback(EditorKind.CONSOLE, false))
    }

    @Test fun `diff label shows icon and text without tooltip and leaves other places intact`() {
        for (place in listOf("CodeRemarks.Selection", "EditorFloatingToolbar", "EditorPopupMenu")) {
            val presentation = Presentation().apply {
                text = "Add remark…"
                description = "Remark for selection"
                icon = AllIcons.General.Balloon
            }
            configureAddRemarkLabel(presentation, place)
            assertSame(AllIcons.General.Balloon, presentation.icon)
            if (place == "CodeRemarks.Selection") {
                assertEquals("Add remark", presentation.text)
                assertNull(presentation.description)
                assertEquals(true, presentation.getClientProperty(ActionUtil.SHOW_TEXT_IN_TOOLBAR))
            } else {
                assertEquals("Add remark…", presentation.text)
                assertEquals("Remark for selection", presentation.description)
                assertNull(presentation.getClientProperty(ActionUtil.SHOW_TEXT_IN_TOOLBAR))
            }
        }
    }
}
