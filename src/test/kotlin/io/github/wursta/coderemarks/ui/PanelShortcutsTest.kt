package io.github.wursta.coderemarks.ui

import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.actionSystem.KeyboardShortcut
import io.github.wursta.coderemarks.MarkdownExporter
import io.github.wursta.coderemarks.Remark
import org.junit.Assert.*
import org.junit.Test
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.event.KeyEvent
import javax.swing.*

class PanelShortcutsTest {
    private class ListComponent : JTree() {
        fun press(key: KeyStroke): Boolean = processKeyBinding(key,
            KeyEvent(this, KeyEvent.KEY_PRESSED, 0, key.modifiers, key.keyCode, KeyEvent.CHAR_UNDEFINED), WHEN_FOCUSED, true)
    }

    @Test fun `list commands use selected remark and no selection leaves clipboard and state alone`() = SwingUtilities.invokeAndWait {
        val tree = ListComponent()
        val remark = Remark(path = "Example.kt", text = "Saved comment", codeSnapshot = "val value = 1")
        var selected: Remark? = null
        var clipboard = "Existing clipboard"
        val calls = mutableListOf<String>()
        bindRemarkListCommands(tree, { selected }, { calls += "navigate:${it.id}" },
            { clipboard = MarkdownExporter.export(listOf(it.copy(resolved = false)), "") },
            { calls += "edit" }, { calls += "resolve:${it.id}" }, { calls += "delete:${it.id}" })
        val commands = listOf(PanelShortcut.COPY, PanelShortcut.NAVIGATE, PanelShortcut.EDIT,
            PanelShortcut.RESOLVE, PanelShortcut.DELETE)
        commands.forEach { assertTrue(tree.press(it.key)) }
        assertEquals("Existing clipboard", clipboard)
        assertTrue(calls.isEmpty())
        selected = remark
        commands.forEach { assertTrue(tree.press(it.key)) }
        assertEquals(MarkdownExporter.export(listOf(remark), ""), clipboard)
        assertEquals(listOf("navigate:${remark.id}", "edit", "resolve:${remark.id}", "delete:${remark.id}"), calls)
        assertEquals("Saved comment", remark.text)
        assertFalse(remark.resolved)
    }

    @Test fun `list bindings do not leak to parent or text fields and text copy keeps selection semantics`() = SwingUtilities.invokeAndWait {
        val tree = ListComponent()
        val text = JTextArea("Selected text and more").apply { select(0, 13) }
        val panel = JPanel().apply { add(tree); add(text) }
        val textCopyBinding = text.getInputMap(JComponent.WHEN_FOCUSED).get(PanelShortcut.COPY.key)
        val handler = text.transferHandler
        var commands = 0
        bindRemarkListCommands(tree, { Remark(text = "A remark") }, { commands++ }, { commands++ },
            { commands++ }, { commands++ }, { commands++ })
        for (shortcut in listOf(PanelShortcut.COPY, PanelShortcut.NAVIGATE, PanelShortcut.EDIT,
            PanelShortcut.RESOLVE, PanelShortcut.DELETE)) {
            assertNull(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(shortcut.key))
            assertNull(tree.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(shortcut.key))
        }
        assertEquals(textCopyBinding, text.getInputMap(JComponent.WHEN_FOCUSED).get(PanelShortcut.COPY.key))
        assertSame(handler, text.transferHandler)
        val clipboard = Clipboard("test clipboard")
        text.transferHandler.exportToClipboard(text, clipboard, TransferHandler.COPY)
        assertEquals("Selected text", clipboard.getData(DataFlavor.stringFlavor))
        assertEquals(0, commands)
        assertEquals("Selected text and more", text.text)
    }

    @Test fun `platform deletion key matches displayed shortcut without changing text editing`() = SwingUtilities.invokeAndWait {
        val tree = ListComponent()
        val remark = Remark(path = "Example.kt", text = "Saved comment")
        var selected: Remark? = remark
        val deleted = mutableListOf<Remark>()
        val editor = object : JTextArea("abc") {
            fun press(key: KeyStroke): Boolean = processKeyBinding(key,
                KeyEvent(this, KeyEvent.KEY_PRESSED, 0, key.modifiers, key.keyCode, KeyEvent.CHAR_UNDEFINED), WHEN_FOCUSED, true)
        }
        val panel = JPanel().apply { add(tree); add(editor) }
        bindRemarkListCommands(tree, { selected }, {}, {}, {}, {}, { deleted += it })
        val key = KeyStroke.getKeyStroke(if (SystemInfo.isMac) KeyEvent.VK_BACK_SPACE else KeyEvent.VK_DELETE, 0)
        val displayed = PanelShortcut.DELETE.shortcuts.shortcuts.single() as KeyboardShortcut
        assertEquals(key, displayed.firstKeyStroke)
        assertTrue(tree.press(key))
        assertEquals(listOf(remark), deleted)
        assertNull(panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(key))
        selected = null
        assertTrue(tree.press(key))
        assertEquals(1, deleted.size)
        editor.caretPosition = 2
        assertTrue(editor.press(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0)))
        assertEquals("ac", editor.text)
        assertTrue(editor.press(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0)))
        assertEquals("a", editor.text)
        assertEquals(1, deleted.size)
    }

    @Test fun `search opens and focuses repeatedly without clearing query or comment draft`() = SwingUtilities.invokeAndWait {
        var focusRequests = 0
        val field = object : JTextField("Existing query") {
            override fun requestFocusInWindow(): Boolean { focusRequests++; return true }
        }
        val host = JPanel().apply { add(field); isVisible = false }
        val draft = JTextArea("Unsaved comment")
        JPanel().apply { add(host); add(draft) }
        focusRemarkSearch(host, field)
        assertTrue(host.isVisible)
        assertEquals(1, focusRequests)
        focusRemarkSearch(host, field)
        assertEquals(2, focusRequests)
        assertEquals("Existing query", field.text)
        assertEquals("Unsaved comment", draft.text)
    }
}
