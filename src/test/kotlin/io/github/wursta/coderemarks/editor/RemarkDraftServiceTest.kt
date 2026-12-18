package io.github.wursta.coderemarks.editor

import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.RemarkContext
import io.github.wursta.coderemarks.RemarkSource
import javax.swing.SwingUtilities

class RemarkDraftServiceTest {
    private val context = RemarkContext("src/A.php", 12, 16, "исходный код", RemarkSource.DIFF_OLD)

    @Test fun `exact draft stays attached to file A after selection in file B`() = SwingUtilities.invokeAndWait {
        val service = RemarkDraftService()
        var selection = io.github.wursta.coderemarks.normalizeSelection("A.md", "prefix value\nnext", 7, 13, RemarkSource.EDITOR)
        val expected = selection.remark("Review")
        val draft = service.begin(selection)!!
        selection = io.github.wursta.coderemarks.normalizeSelection("B.md", "other text", 1, 4, RemarkSource.EDITOR)
        assertNotEquals(selection, draft.context)
        val saved = service.finish(draft, "Review")!!
        assertEquals(expected.copy(id = saved.id), saved)
    }

    @Test fun `save uses captured context exactly once and blank input keeps draft open`() = SwingUtilities.invokeAndWait {
        val service = RemarkDraftService()
        var selected = context
        val draft = service.begin(selected)!!
        selected = context.copy(path = "B.php", startLine = 1, code = "другой код")
        assertNotEquals(selected, draft.context)
        assertNull(service.finish(draft, " \n "))
        assertTrue(service.isOpen)
        val saved = service.finish(draft, " текст ")!!
        assertEquals(context.path, saved.path)
        assertEquals(context.startLine, saved.startLine)
        assertEquals(context.endLine, saved.endLine)
        assertEquals(context.code, saved.codeSnapshot)
        assertEquals(context.source, saved.source)
        assertEquals("текст", saved.text)
        assertFalse(service.isOpen)
        assertNull(service.finish(draft, "повтор"))
    }

    @Test fun `projects are independent and every unsuccessful close releases draft`() = SwingUtilities.invokeAndWait {
        val first = RemarkDraftService()
        val second = RemarkDraftService()
        for (reason in listOf("отмена", "Esc", "крестик", "ошибка открытия")) {
            val draft = first.begin(context)!!
            assertNull(reason, first.begin(context))
            val other = second.begin(context)!!
            assertNull(first.finish(draft, null))
            assertFalse(first.isOpen)
            assertTrue(second.isOpen)
            second.finish(other, null)
        }
    }

    @Test fun `project disposal closes window and rejects late save and reopen`() = SwingUtilities.invokeAndWait {
        val service = RemarkDraftService()
        val draft = service.begin(context)!!
        var closed = 0
        draft.closeWindow = {
            closed++
            assertNull(service.finish(draft, "позднее сохранение"))
        }
        service.dispose()
        service.dispose()
        assertEquals(1, closed)
        assertFalse(service.isOpen)
        assertNull(service.begin(context))
    }
}
