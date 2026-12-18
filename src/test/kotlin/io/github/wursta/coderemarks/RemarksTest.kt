package io.github.wursta.coderemarks

import com.intellij.openapi.editor.impl.DocumentImpl
import com.intellij.util.xmlb.XmlSerializer
import com.intellij.openapi.components.State
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.project.Project
import com.intellij.util.messages.MessageBus
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class RemarksTest {
    private fun remark(text: String = "Убрать запрос из цикла") = Remark(
        path = "src/Order.php", startLine = 12, endLine = 16,
        codeSnapshot = "foreach (\$orders as \$order) {\n    load(\$order);\n}", text = text,
    )

    @Test fun `selection uses exclusive end and caret line`() {
        val doc = DocumentImpl("first\nsecond\nthird\n")
        assertEquals(0..1, selectedLines(0, 13, doc::getLineNumber))
        assertEquals(1..1, selectedLines(6, 6, doc::getLineNumber))
        assertEquals(2..2, selectedLines(13, 18, doc::getLineNumber))
        assertEquals(3..3, selectedLines(doc.textLength, doc.textLength, doc::getLineNumber))
        val empty = DocumentImpl("")
        assertEquals(0..0, selectedLines(0, 0, empty::getLineNumber))
    }

    @Test fun `CRLF selection excludes next line`() {
        val text = "one\r\ntwo\r\nthree"
        val lineAt: (Int) -> Int = { offset -> text.take(offset).count { it == '\n' } }
        assertEquals(0..1, selectedLines(0, 10, lineAt))
        assertEquals(2..2, selectedLines(10, text.length, lineAt))
    }

    @Test fun `paths are relative and cannot escape project`() {
        assertEquals("src/Old.php", projectRelativePath("/work/app", "/work/app/src/Old.php"))
        assertEquals("src/New.php", projectRelativePath("/work/app", "/work/app/src/New.php"))
        assertNull(projectRelativePath("/work/app", "/work/app-other/a.php"))
        assertNull(projectRelativePath("/work/app", "/work/app/../secret"))
        assertNull(projectRelativePath("/work/app", "/work/app"))
    }

    @Test fun `unified diff maps added lines to new source numbers`() {
        assertEquals(MappedLines(false, 40..42), mapUnifiedLines(75..77) { DiffLines(-1, it - 35) })
    }

    @Test fun `unified diff maps deleted lines to old source numbers`() {
        assertEquals(MappedLines(true, 12..14), mapUnifiedLines(20..22) { DiffLines(it - 8, -1) })
    }

    @Test fun `unified diff unchanged lines prefer current version`() {
        assertEquals(MappedLines(false, 20..21), mapUnifiedLines(30..31) { DiffLines(it - 20, it - 10) })
    }

    @Test fun `unified diff accepts context followed by removal`() {
        assertEquals(MappedLines(true, 10..11), mapUnifiedLines(20..21) {
            if (it == 20) DiffLines(10, 15) else DiffLines(11, -1)
        })
    }

    @Test fun `unified diff rejects mixed versions and discontinuities`() {
        assertThrows(IllegalArgumentException::class.java) {
            mapUnifiedLines(20..21) { if (it == 20) DiffLines(10, -1) else DiffLines(-1, 15) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            mapUnifiedLines(20..21) { DiffLines(-1, it * 2) }
        }
        assertThrows(IllegalArgumentException::class.java) { mapUnifiedLines(0..0) { DiffLines(-1, -1) } }
    }

    @Test fun `remark lifecycle preserves context and ordering`() {
        val state = RemarksState()
        val first = remark()
        val second = remark("Второй пункт")
        state.add(first); state.add(second)
        first.text = "Изменение внешнего объекта"
        state.edit(first.id, " Новый текст ")
        state.resolve(first.id, true)
        assertTrue(state.remarks.first().resolved)
        state.resolve(first.id, false)
        assertFalse(state.remarks.first().resolved)
        assertEquals(listOf(first.id, second.id), state.remarks.map { it.id })
        assertEquals("Новый текст", state.remarks.first().text)
        assertEquals(first.codeSnapshot, state.remarks.first().codeSnapshot)
        assertEquals(first.path, state.remarks.first().path)
        state.snapshot().first().text = "Внешнее изменение снимка"
        assertEquals("Новый текст", state.remarks.first().text)
        state.resolveAll()
        assertTrue(state.remarks.all { it.resolved })
        state.resolve(second.id, false)
        state.clearResolved()
        assertEquals(listOf(second.id), state.remarks.map { it.id })
        state.remove(second.id)
        assertTrue(state.remarks.isEmpty())
    }

    @Test fun `state rejects empty text and invalid coordinates`() {
        val state = RemarksState()
        assertThrows(IllegalArgumentException::class.java) { state.add(remark(" \n ")) }
        assertThrows(IllegalArgumentException::class.java) { state.add(remark().copy(startLine = 0)) }
        state.add(remark())
        assertThrows(IllegalArgumentException::class.java) { state.edit(state.remarks.first().id, " ") }
        assertEquals(1, state.remarks.size)
    }

    @Test fun `export contains only active remarks in order without mutations`() {
        val first = remark("Первое\nПродолжение")
        val resolved = remark("Не экспортировать").copy(resolved = true)
        val old = remark("Удалённый код").copy(source = RemarkSource.DIFF_OLD, path = "src/Old.php")
        val list = listOf(first, resolved, old)
        val before = list.map { it.copy() }
        val message = MarkdownExporter.export(list)
        assertTrue(message.contains("1. src/Order.php#L12-L16"))
        assertTrue(message.contains("2. src/Old.php#L12-L16 (old version)"))
        assertTrue(message.contains("   Первое\n   Продолжение"))
        assertFalse(message.contains("Не экспортировать"))
        assertEquals(before, list)
        assertEquals("", MarkdownExporter.export(listOf(resolved)))
        assertEquals("", MarkdownExporter.export(emptyList()))
    }

    @Test fun `export preserves markdown fences unicode and code`() {
        val code = "```php\n\$text = '<>& Привет';\n````"
        val message = MarkdownExporter.export(listOf(remark("```\nКомментарий\n```").copy(codeSnapshot = code)))
        assertTrue(message.contains("   `````php\n   ```php\n"))
        assertTrue(message.contains("   \$text = '<>& Привет';"))
        assertTrue(message.contains("   ````\n   `````"))
        assertTrue(message.contains("   ```\n   Комментарий\n   ```"))
    }

    @Test fun `export labels code fences by file extension with safe fallback`() {
        val languages = mapOf("Example.PHP" to "php", "template.phtml" to "php",
            "config.yml" to "yaml", "config.yaml" to "yaml", "package.json" to "json",
            "app.jsx" to "javascript", "app.tsx" to "typescript", "page.htm" to "html",
            "build.kts" to "kotlin", "main.py" to "python", "run.sh" to "bash",
            "main.rs" to "rust", "README.md" to "markdown", "query.sql" to "sql",
            "style.css" to "css", "config.toml" to "toml", "file.unknown" to "",
            "Makefile" to "", "src.php/file" to "", "file.php`bad" to "")
        for ((path, language) in languages) {
            val snapshot = "original <>&\nsecond line"
            val message = MarkdownExporter.export(listOf(remark().copy(path = path, codeSnapshot = snapshot)), "")
            assertTrue(path, message.contains("   ```$language\n   original <>&\n   second line\n   ```\n"))
        }
        val old = remark().copy(path = "deleted.php", source = RemarkSource.DIFF_OLD)
        assertTrue(MarkdownExporter.export(listOf(old), "").contains("   ```php\n"))
    }

    @Test fun `platform XML serialization round trip keeps all fields and project isolation`() {
        val state = RemarksState().apply {
            add(remark("Текст <>&\nВторая строка"))
            add(remark("Готово").copy(resolved = true, source = RemarkSource.DIFF_OLD))
        }
        val restored = XmlSerializer.deserialize(XmlSerializer.serialize(state), RemarksState::class.java)
        assertEquals(state.remarks, restored.remarks)
        restored.edit(restored.remarks.first().id, "Только в восстановленном состоянии")
        assertNotEquals(state.remarks.first().text, restored.remarks.first().text)
        assertTrue(RemarksState().remarks.isEmpty())
    }

    @Test fun `project service persists independent state and publishes changes`() {
        var changes = 0
        val listener = RemarksListener { changes++ }
        val bus = Proxy.newProxyInstance(MessageBus::class.java.classLoader, arrayOf(MessageBus::class.java)) { _, method, _ ->
            when (method.name) { "syncPublisher" -> listener; else -> error("Unexpected bus call: ${method.name}") }
        } as MessageBus
        val project = Proxy.newProxyInstance(Project::class.java.classLoader, arrayOf(Project::class.java)) { _, method, _ ->
            when (method.name) { "getMessageBus" -> bus; else -> error("Unexpected project call: ${method.name}") }
        } as Project
        val service = RemarksService(project)
        val item = remark()
        service.add(item)
        service.edit(item.id, "Исправить")
        service.resolve(item.id, true)
        assertEquals(3, changes)
        val saved = service.getState()
        val restored = RemarksService(project)
        restored.loadState(saved)
        assertEquals(service.snapshot(), restored.snapshot())
        saved.remarks.clear()
        assertEquals(1, restored.snapshot().size)
        restored.resolveAll()
        restored.clearResolved()
        assertTrue(restored.snapshot().isEmpty())
        assertEquals(1, service.snapshot().size)
        assertTrue(RemarksService(project).snapshot().isEmpty())
        val annotation = RemarksService::class.java.getAnnotation(State::class.java)
        assertEquals("CodeRemarks", annotation.name)
        assertEquals(StoragePathMacros.WORKSPACE_FILE, annotation.storages.single().value)
    }

    @Test fun `large list status and export performance self check`() {
        val state = RemarksState()
        repeat(1000) { state.add(remark("Пункт $it").copy(codeSnapshot = (1..20).joinToString("\n") { "line $it" })) }
        repeat(5) { MarkdownExporter.export(state.snapshot()) }
        val statusStart = System.nanoTime()
        repeat(1000) { state.resolve(state.remarks[it].id, true) }
        val statusMs = (System.nanoTime() - statusStart) / 1_000_000.0
        state.remarks.forEach { it.resolved = false }
        val exportStart = System.nanoTime()
        val message = MarkdownExporter.export(state.snapshot())
        val exportMs = (System.nanoTime() - exportStart) / 1_000_000.0
        println("Code Remarks benchmark: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}, Java ${System.getProperty("java.version")}; 1000 status updates=$statusMs ms; export=$exportMs ms; chars=${message.length}")
        assertTrue(message.contains("1000. src/Order.php"))
        assertTrue("1000 status updates: $statusMs ms", statusMs < 1000)
        assertTrue("Export: $exportMs ms", exportMs < 500)
    }
}
