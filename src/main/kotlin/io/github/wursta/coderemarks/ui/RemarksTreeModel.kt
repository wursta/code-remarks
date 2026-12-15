package io.github.wursta.coderemarks.ui

import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.Remark
import java.util.Locale
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.JTree
import javax.swing.tree.TreePath

internal data class FileGroup(val path: String, val count: Int)

internal fun visibleRemarks(items: List<Remark>, resolved: Boolean, query: String): List<Remark> {
    val needle = query.trim().lowercase(Locale.ROOT)
    return items.filter { it.resolved == resolved &&
        (needle.isEmpty() || it.text.lowercase(Locale.ROOT).contains(needle) ||
            it.path.lowercase(Locale.ROOT).contains(needle)) }
}

internal fun lineLabel(remark: Remark): String =
    if (remark.startLine == remark.endLine) CodeRemarksBundle.message("line.single", remark.startLine.toString())
    else CodeRemarksBundle.message("line.range", remark.startLine.toString(), remark.endLine.toString())

internal fun compactLineLabel(remark: Remark): String =
    if (remark.startLine == remark.endLine) ":${remark.startLine}" else ":${remark.startLine}–${remark.endLine}"

internal fun nextSelectedId(previous: String?, oldIds: List<String>, newIds: List<String>): String? {
    if (previous in newIds) return previous
    if (newIds.isEmpty()) return null
    return newIds[oldIds.indexOf(previous).coerceIn(0, newIds.lastIndex)]
}

internal fun collapseFileGroups(tree: JTree, model: RemarksTreeModel, collapsedPaths: MutableSet<String>) {
    model.groupNodes().forEach { node ->
        collapsedPaths.add((node.userObject as FileGroup).path)
        tree.collapsePath(TreePath(node.path))
    }
}

internal class RemarksTreeModel : DefaultTreeModel(DefaultMutableTreeNode("Code Remarks")) {
    // The hidden root stays a container while its last group is replaced by flat rows.
    override fun isLeaf(node: Any?): Boolean = node !== root && super.isLeaf(node)

    private val remarks = mutableMapOf<String, DefaultMutableTreeNode>()
    private val groups = mutableMapOf<String, DefaultMutableTreeNode>()
    val rootNode get() = root as DefaultMutableTreeNode
    fun remarkNode(id: String?) = remarks[id]
    fun groupNode(path: String?) = groups[path]
    fun groupNodes(): List<DefaultMutableTreeNode> = groups.values.toList()
    fun remarkIds(): List<String> = rootNode.depthFirstEnumeration().toList()
        .mapNotNull { ((it as DefaultMutableTreeNode).userObject as? Remark)?.id }

    fun sync(items: List<Remark>, grouped: Boolean) {
        val aliveIds = items.mapTo(hashSetOf()) { it.id }
        items.forEach { remark ->
            val node = remarks.getOrPut(remark.id) { DefaultMutableTreeNode(remark) }
            if (node.userObject != remark) {
                node.userObject = remark
                if (node.parent != null) nodeChanged(node)
            }
        }
        val byFile = if (grouped) items.groupBy { it.path } else emptyMap()
        if (grouped) {
            val desiredGroups = byFile.map { (path, fileItems) ->
                if (fileItems.size == 1) return@map remarks.getValue(fileItems.single().id)
                val value = FileGroup(path, fileItems.size)
                val node = groups.getOrPut(path) { DefaultMutableTreeNode(value) }
                if (node.userObject != value) { node.userObject = value; if (node.parent != null) nodeChanged(node) }
                node
            }
            reconcile(rootNode, desiredGroups)
            byFile.filterValues { it.size > 1 }.forEach { (path, fileItems) -> reconcile(groups.getValue(path), fileItems.map { remarks.getValue(it.id) }) }
        } else reconcile(rootNode, items.map { remarks.getValue(it.id) })
        remarks.keys.retainAll(aliveIds)
        groups.keys.retainAll(byFile.filterValues { it.size > 1 }.keys)
    }

    private fun reconcile(parent: DefaultMutableTreeNode, desired: List<DefaultMutableTreeNode>) {
        val retained = desired.toHashSet()
        for (index in parent.childCount - 1 downTo 0) {
            val node = parent.getChildAt(index) as DefaultMutableTreeNode
            if (node !in retained) removeNodeFromParent(node)
        }
        desired.forEachIndexed { index, node ->
            if (node.parent !== parent || parent.getIndex(node) != index) {
                if (node.parent != null) removeNodeFromParent(node)
                insertNodeInto(node, parent, index)
            }
        }
    }
}
