package io.github.wursta.coderemarks.ui

import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.*
import javax.swing.event.TreeModelEvent
import javax.swing.event.TreeModelListener
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import com.intellij.openapi.util.JDOMUtil
import com.intellij.util.xmlb.XmlSerializer
import javax.swing.JTree
import javax.swing.SwingUtilities
import javax.swing.tree.TreePath
import javax.swing.event.TreeExpansionEvent
import javax.swing.event.TreeExpansionListener

class RemarksUiModelTest {
    private fun remark(id: String, path: String = "src/Item.php", text: String = "Замечание $id", resolved: Boolean = false) =
        Remark(id = id, path = path, text = text, resolved = resolved, startLine = 10, endLine = 12, codeSnapshot = "saved\ncode")

    @Test fun `actual 0_1_2 persisted state opens with original ids status paragraphs and snapshot`() {
        // Fixture was serialized with the classes extracted from the installed 0.1.2 ZIP, not the redesigned UI.
        val xml = requireNotNull(javaClass.getResourceAsStream("/legacy-remarks-0.1.2.xml")).use { it.readBytes().toString(Charsets.UTF_8) }
        val state = XmlSerializer.deserialize(JDOMUtil.load(xml), RemarksState::class.java)
        val item = state.remarks.single()
        assertEquals("legacy-remark", item.id)
        assertEquals(0, item.anchorVersion)
        assertNull(item.startColumn)
        assertEquals("src/Legacy.php", item.path)
        assertEquals(12, item.startLine)
        assertEquals(13, item.endLine)
        assertTrue(item.resolved)
        assertEquals(RemarkSource.DIFF_OLD, item.source)
        assertEquals("First paragraph\n\nSecond paragraph <>&", item.text)
        assertEquals("echo \$first;\necho \$second;", item.codeSnapshot)
        val model = RemarksTreeModel()
        model.sync(visibleRemarks(state.snapshot(), true, ""), true)
        assertEquals(listOf("legacy-remark"), model.remarkIds())
        assertEquals("", MarkdownExporter.export(state.snapshot()))
    }

    @Test fun `search combines status text full path and case insensitivity without changing counts or export`() {
        val items = listOf(remark("1", "src/Order.php", "ЗАГРУЗИ данные"),
            remark("2", "tests/Order.php", resolved = true), remark("3", "src/Other.php"))
        val original = items.map { it.copy() }
        assertEquals(listOf("1"), visibleRemarks(items, false, " загрузи ").map { it.id })
        assertEquals(listOf("1"), visibleRemarks(items, false, "ORDER.PHP").map { it.id })
        assertEquals(listOf("2"), visibleRemarks(items, true, "tests/").map { it.id })
        assertTrue(visibleRemarks(items, false, "missing").isEmpty())
        assertEquals(2, items.count { !it.resolved })
        assertTrue(MarkdownExporter.export(items).contains("2. src/Other.php"))
        assertFalse(MarkdownExporter.export(items).contains("tests/Order.php"))
        assertEquals(original, items)
    }

    @Test fun `groups use complete paths and have counts with no empty groups`() {
        val model = RemarksTreeModel()
        val items = listOf(remark("1", "a/Item.php"), remark("2", "b/Item.php"), remark("3", "a/Item.php"))
        model.sync(items, true)
        assertEquals(2, model.rootNode.childCount)
        assertEquals(FileGroup("a/Item.php", 2), model.rootNode.getChildAt(0).let { (it as DefaultMutableTreeNode).userObject })
        assertEquals(items[1], model.rootNode.getChildAt(1).let { (it as DefaultMutableTreeNode).userObject })
        model.sync(listOf(items[1]), true)
        assertEquals(1, model.rootNode.childCount)
        assertEquals(listOf("2"), model.remarkIds())
        model.sync(emptyList(), true)
        assertEquals(0, model.rootNode.childCount)
        assertTrue(model.groupNodes().isEmpty())
    }

    @Test fun `editing one row preserves nodes and emits only a row change`() {
        val model = RemarksTreeModel()
        val items = listOf(remark("1"), remark("2"))
        model.sync(items, true)
        val node = model.remarkNode("2")
        val group = model.groupNodes().single()
        val events = Events().also(model::addTreeModelListener)
        model.sync(listOf(items[0], items[1].copy(text = "Изменённый текст")), true)
        assertSame(node, model.remarkNode("2"))
        assertSame(group, model.groupNodes().single())
        assertEquals(1, events.changed)
        assertEquals(0, events.inserted + events.removed + events.rebuilt)
        model.sync(listOf(items[0], items[1].copy(text = "Изменённый текст")), true)
        assertEquals(1, events.changed)
    }

    @Test fun `flat grouped toggles and reordering keep remark identity`() {
        val model = RemarksTreeModel()
        val items = listOf(remark("1", "a/A.php"), remark("2", "b/B.php"))
        model.sync(items, true)
        val node = model.remarkNode("1")
        model.sync(items.reversed(), false)
        assertSame(node, model.remarkNode("1"))
        assertEquals(listOf("2", "1"), model.remarkIds())
        model.sync(items, true)
        assertSame(node, model.remarkNode("1"))
        assertEquals(listOf("1", "2"), model.remarkIds())
    }

    @Test fun `real tree keeps flat rows visible after removing the last file group`() {
        SwingUtilities.invokeAndWait {
            val model = RemarksTreeModel()
            val tree = JTree(model).apply { isRootVisible = false; expandsSelectedPaths = false }
            val items = listOf(remark("1", "a/A.php"), remark("2", "a/A.php"))
            fun visibleIds() = (0 until tree.rowCount).mapNotNull {
                ((tree.getPathForRow(it).lastPathComponent as DefaultMutableTreeNode).userObject as? Remark)?.id
            }
            model.sync(items, true)
            model.groupNodes().forEach { tree.expandPath(TreePath(it.path)) }
            assertEquals(listOf("1", "2"), visibleIds())
            model.sync(items, false)
            assertEquals("Flat remarks must remain visible, not only present in the model", listOf("1", "2"), visibleIds())
            model.sync(emptyList(), false)
            assertEquals(0, tree.rowCount)
            model.sync(items, false)
            assertEquals(listOf("1", "2"), visibleIds())
            model.sync(items, true)
            model.groupNodes().forEach { tree.expandPath(TreePath(it.path)) }
            assertEquals(listOf("1", "2"), visibleIds())
        }
    }

    @Test fun `removing a row chooses a neighbor without jumping to first`() {
        assertEquals("b", nextSelectedId("b", listOf("a", "b", "c"), listOf("a", "b", "c")))
        assertEquals("c", nextSelectedId("b", listOf("a", "b", "c"), listOf("a", "c")))
        assertEquals("b", nextSelectedId("c", listOf("a", "b", "c"), listOf("a", "b")))
        assertNull(nextSelectedId("a", listOf("a"), emptyList()))
    }

    @Test fun `collapse all keeps groups visible and manually reopened group stays open after updates`() {
        SwingUtilities.invokeAndWait {
            val model = RemarksTreeModel()
            val tree = JTree(model).apply { isRootVisible = false; expandsSelectedPaths = false }
            val collapsed = mutableSetOf<String>()
            tree.addTreeExpansionListener(object : TreeExpansionListener {
                override fun treeExpanded(event: TreeExpansionEvent) {
                    val group = (event.path.lastPathComponent as DefaultMutableTreeNode).userObject as? FileGroup
                    group?.let { collapsed.remove(it.path) }
                }
                override fun treeCollapsed(event: TreeExpansionEvent) {
                    val group = (event.path.lastPathComponent as DefaultMutableTreeNode).userObject as? FileGroup
                    group?.let { collapsed.add(it.path) }
                }
            })
            val items = listOf(remark("1", "a/A.php"), remark("2", "b/B.php"),
                remark("a2", "a/A.php"), remark("b2", "b/B.php"))
            model.sync(items, true)
            model.groupNodes().forEach { tree.expandPath(TreePath(it.path)) }
            collapseFileGroups(tree, model, collapsed)
            assertEquals(2, tree.rowCount)
            assertTrue(tree.isExpanded(TreePath(model.rootNode.path)))
            assertEquals(setOf("a/A.php", "b/B.php"), collapsed)
            tree.expandPath(TreePath(model.groupNode("a/A.php")!!.path))
            assertEquals(setOf("b/B.php"), collapsed)
            model.sync(items + remark("3", "a/A.php"), true)
            assertTrue(tree.isExpanded(TreePath(model.groupNode("a/A.php")!!.path)))
            assertFalse(tree.isExpanded(TreePath(model.groupNode("b/B.php")!!.path)))
            model.sync(items.filter { it.path == "b/B.php" }, true)
            model.sync(items, true)
            model.groupNodes().forEach {
                if ((it.userObject as FileGroup).path !in collapsed) tree.expandPath(TreePath(it.path))
            }
            assertTrue(tree.isExpanded(TreePath(model.groupNode("a/A.php")!!.path)))
            assertFalse(tree.isExpanded(TreePath(model.groupNode("b/B.php")!!.path)))
        }
    }

    @Test fun `singleton stays visible and keeps identity through grouping and filtering`() {
        val model = RemarksTreeModel()
        val one = remark("one")
        model.sync(listOf(one), true)
        val node = model.remarkNode(one.id)
        assertSame(model.rootNode, node!!.parent)
        assertTrue(model.groupNodes().isEmpty())
        model.sync(listOf(one, remark("two")), true)
        assertSame(node, model.remarkNode(one.id))
        assertEquals(2, model.groupNodes().single().childCount)
        model.sync(listOf(one), true)
        assertSame(node, model.remarkNode(one.id))
        assertSame(model.rootNode, node.parent)
        assertTrue(model.groupNodes().isEmpty())
    }

    @Test fun `draft validation preserves paragraphs and original until explicit save or discard`() {
        val item = remark("1", text = "Первый абзац\n\nВторой абзац")
        val draft = RemarkDraft(item.id, item.text)
        assertFalse(draft.dirty)
        draft.text = "Новый абзац\n\nЕщё один\n"
        assertTrue(draft.valid)
        assertTrue(draft.dirty)
        assertEquals("Первый абзац\n\nВторой абзац", item.text)
        val state = RemarksState().apply { add(item) }
        state.edit(draft.id, draft.text)
        assertEquals("Новый абзац\n\nЕщё один", state.remarks.single().text)
        assertEquals("saved\ncode", state.remarks.single().codeSnapshot)
        draft.text = " \n "
        assertFalse(draft.valid)
    }

    @Test fun `single line and block labels use saved coordinates`() {
        assertEquals(":10", compactLineLabel(remark("1").copy(endLine = 10)))
        assertEquals(":10–12", compactLineLabel(remark("1")))
        assertEquals("Line 10", lineLabel(remark("1").copy(endLine = 10)))
        assertEquals("Lines 10–12", lineLabel(remark("1")))
    }

    @Test fun `1000 rows use incremental notifications and stay responsive compared with rebuild baseline`() {
        val items = (0 until 1000).map { remark(it.toString(), "src/File${it % 20}.php") }
        val model = RemarksTreeModel()
        model.sync(items, true)
        repeat(5) { model.sync(items, true) }
        val events = Events().also(model::addTreeModelListener)
        val updated = items.map { if (it.id == "500") it.copy(text = "Обновлено") else it }
        val start = System.nanoTime()
        model.sync(updated, true)
        val incrementalMs = (System.nanoTime() - start) / 1e6
        val legacyRoot = DefaultMutableTreeNode("Code Remarks")
        val legacyModel = DefaultTreeModel(legacyRoot)
        val baselineStart = System.nanoTime()
        val active = DefaultMutableTreeNode("Активные")
        val resolved = DefaultMutableTreeNode("Исправленные")
        legacyRoot.add(active); legacyRoot.add(resolved)
        updated.forEach { (if (it.resolved) resolved else active).add(DefaultMutableTreeNode(it)) }
        legacyModel.reload()
        val baselineMs = (System.nanoTime() - baselineStart) / 1e6
        assertEquals(1, events.changed)
        assertEquals(0, events.inserted + events.removed + events.rebuilt)
        assertEquals(1000, model.remarkIds().size)
        println("Code Remarks UI model: 1000 rows, incremental=$incrementalMs ms; legacy full rebuild=$baselineMs ms; no Swing painting included")
        assertTrue("Model update took $incrementalMs ms", incrementalMs < 500)
    }

    @Test fun `expand all opens visible groups and preserves hidden collapse preferences`() {
        SwingUtilities.invokeAndWait {
            val model = RemarksTreeModel()
            val items = listOf(remark("a1", "a/A.php"), remark("a2", "a/A.php"),
                remark("b1", "b/B.php"), remark("b2", "b/B.php"))
            model.sync(items, true)
            val tree = JTree(model).apply { isRootVisible = false }
            val collapsed = mutableSetOf("hidden/Other.php")
            collapseFileGroups(tree, model, collapsed)
            expandFileGroups(tree, model, collapsed)
            assertTrue(model.groupNodes().all { tree.isExpanded(TreePath(it.path)) })
            assertEquals(setOf("hidden/Other.php"), collapsed)
            assertEquals(6, tree.rowCount)
            assertEquals(items.map { it.id }, model.remarkIds())
        }
    }

    @Test fun `group command collapses mixed groups then expands all while keeping hidden preferences`() {
        SwingUtilities.invokeAndWait {
            val model = RemarksTreeModel()
            model.sync(listOf(remark("a1", "a/A.php"), remark("a2", "a/A.php"),
                remark("b1", "b/B.php"), remark("b2", "b/B.php")), true)
            val tree = JTree(model).apply { isRootVisible = false }
            val collapsed = mutableSetOf("hidden/Other.php")
            collapseFileGroups(tree, model, collapsed)
            tree.expandPath(TreePath(model.groupNode("a/A.php")!!.path))
            toggleFileGroups(tree, model, collapsed)
            assertTrue(model.groupNodes().none { tree.isExpanded(TreePath(it.path)) })
            toggleFileGroups(tree, model, collapsed)
            assertTrue(model.groupNodes().all { tree.isExpanded(TreePath(it.path)) })
            assertEquals(setOf("hidden/Other.php"), collapsed)
        }
    }

    private class Events : TreeModelListener {
        var changed = 0; var inserted = 0; var removed = 0; var rebuilt = 0
        override fun treeNodesChanged(event: TreeModelEvent) { changed++ }
        override fun treeNodesInserted(event: TreeModelEvent) { inserted++ }
        override fun treeNodesRemoved(event: TreeModelEvent) { removed++ }
        override fun treeStructureChanged(event: TreeModelEvent) { rebuilt++ }
    }
}
