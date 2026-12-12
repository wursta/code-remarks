package io.github.wursta.coderemarks.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.ui.ColorUtil
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.intellij.util.ui.tree.TreeUtil
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.Remark
import io.github.wursta.coderemarks.RemarkSource
import java.awt.*
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.font.LineBreakMeasurer
import java.awt.font.TextAttribute
import java.text.AttributedString
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreeCellRenderer

internal fun secondaryFont(): Font = UIUtil.getLabelFont().let { it.deriveFont(it.size2D * 0.9f) }

internal class RemarkTreeRenderer : JPanel(BorderLayout(JBUI.scale(6), 0)), TreeCellRenderer {
    private var observedTree: JTree? = null
    private var observedWidth = -1
    private val widthListener = object : ComponentAdapter() {
        override fun componentResized(event: ComponentEvent) {
            val tree = event.component as JTree
            if (tree.width != observedWidth) {
                observedWidth = tree.width
                tree.ui?.let { TreeUtil.invalidateCacheAndRepaint(it) }
            }
        }
    }
    private val icon = JBLabel()
    private val title = JBLabel()
    private val coordinates = JBLabel()
    private val preview = arrayOf(JBLabel(), JBLabel())
    private var nested = false
    private var fileGroup = false
    private var separator = false
    private var quoteColor = UIUtil.getTreeForeground()
    private var separatorColor = UIUtil.getTreeBackground()
    private val trailing = object : JBLabel() {
        override fun paintComponent(g: Graphics) {
            if (fileGroup) {
                val graphics = g.create() as Graphics2D
                try {
                    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    graphics.color = ColorUtil.mix(this@RemarkTreeRenderer.background, foreground, .10)
                    graphics.fillRoundRect(0, 0, width, preferredSize.height, JBUI.scale(8), JBUI.scale(8))
                } finally { graphics.dispose() }
            }
            super.paintComponent(g)
        }
    }
    private val previewBody = object : JPanel(BorderLayout()) {
        override fun paintComponent(g: Graphics) {
            if (!nested) {
                g.color = quoteColor
                g.fillRect(0, 0, JBUI.scale(2), height)
            }
        }
    }.apply {
        isOpaque = false
        border = JBUI.Borders.emptyLeft(10)
        add(preview[0], BorderLayout.NORTH); add(preview[1], BorderLayout.CENTER)
    }
    private val heading = JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
        isOpaque = false; add(title, BorderLayout.CENTER); add(coordinates, BorderLayout.EAST)
    }
    private val text = object : JPanel(BorderLayout(0, JBUI.scale(5))) {
        override fun paintComponent(g: Graphics) {
            if (nested) {
                g.color = quoteColor
                g.fillRect(0, 0, JBUI.scale(2), height)
            }
        }
    }.apply {
        isOpaque = false
        add(heading, BorderLayout.NORTH)
        add(previewBody, BorderLayout.CENTER)
    }

    init {
        border = JBUI.Borders.empty(6, 6)
        (listOf(icon, title, coordinates, trailing) + preview).forEach { it.putClientProperty("html.disable", true) }
        icon.verticalAlignment = SwingConstants.TOP
        trailing.verticalAlignment = SwingConstants.TOP
        trailing.horizontalAlignment = SwingConstants.CENTER
        add(icon, BorderLayout.WEST); add(text, BorderLayout.CENTER); add(trailing, BorderLayout.EAST)
    }

    override fun paintComponent(g: Graphics) {
        g.color = background
        g.fillRect(0, 0, width, height)
        if (separator) {
            g.color = separatorColor
            g.fillRect(JBUI.scale(6), 0, (width - JBUI.scale(12)).coerceAtLeast(0), JBUI.scale(1))
        }
    }

    override fun paintChildren(g: Graphics) {
        // CellRendererPane may skip validation when the same renderer switches row kinds.
        doLayout()
        text.doLayout()
        heading.doLayout()
        previewBody.doLayout()
        super.paintChildren(g)
    }

    override fun getTreeCellRendererComponent(tree: JTree, value: Any?, selected: Boolean, expanded: Boolean,
        leaf: Boolean, row: Int, hasFocus: Boolean): Component {
        if (observedTree !== tree) {
            observedTree?.removeComponentListener(widthListener)
            observedTree = tree
            observedWidth = tree.width
            tree.addComponentListener(widthListener)
        }
        val node = value as DefaultMutableTreeNode
        val item = node.userObject
        val normalFont = UIUtil.getLabelFont()
        val foreground = UIUtil.getTreeForeground()
        val standalone = item is Remark && node.parent?.parent == null
        fileGroup = item is FileGroup
        val fileHeading = fileGroup || standalone
        nested = item is Remark && !standalone
        val padding = if (nested) 6 else 8
        heading.border = if (nested) JBUI.Borders.emptyLeft(10) else JBUI.Borders.empty()
        border = JBUI.Borders.empty(padding, 6)
        separator = node.parent?.parent == null && node.parent?.getIndex(node) != 0 && node.parent != null
        background = if (selected) ColorUtil.mix(UIUtil.getTreeBackground(),
            UIUtil.getTreeSelectionBackground(false), 0.25) else UIUtil.getTreeBackground()
        (listOf(title, coordinates, trailing) + preview).forEach { it.font = normalFont; it.foreground = foreground }
        val metadataColor = ColorUtil.mix(foreground, background, .22)
        coordinates.foreground = metadataColor
        preview.forEach { it.foreground = ColorUtil.mix(foreground, background, .12) }
        quoteColor = ColorUtil.mix(background, foreground, .32)
        separatorColor = ColorUtil.mix(UIUtil.getTreeBackground(), foreground, .12)
        if (fileHeading) title.font = normalFont.deriveFont(mapOf(TextAttribute.WEIGHT to TextAttribute.WEIGHT_SEMIBOLD))
        else title.foreground = metadataColor
        icon.icon = null
        icon.isVisible = fileHeading
        title.text = ""
        trailing.font = secondaryFont()
        trailing.border = if (fileGroup) JBUI.Borders.empty(2, 4) else JBUI.Borders.empty()
        coordinates.text = ""
        trailing.text = ""
        trailing.icon = null
        preview.forEach { it.text = ""; it.isVisible = false }
        val indent = (UIManager.getInt("Tree.leftChildIndent") + UIManager.getInt("Tree.rightChildIndent"))
            .coerceAtLeast(JBUI.scale(16)) * node.level
        val available = (tree.width - indent - JBUI.scale(8)).coerceAtLeast(0)
        var lines = 0
        when (item) {
            is FileGroup -> {
                getAccessibleContext().accessibleName = CodeRemarksBundle.message("group.accessible", item.path, item.count.toString())
                getAccessibleContext().accessibleDescription = CodeRemarksBundle.message("group.accessible.help")
                title.text = item.path.substringAfterLast('/')
                icon.icon = fileIcon(item.path)
                trailing.text = item.count.toString()
            }
            is Remark -> {
                getAccessibleContext().accessibleName = CodeRemarksBundle.message("remark.accessible", item.location(),
                    CodeRemarksBundle.message(if (item.resolved) "status.resolved" else "status.active"), item.text.take(240))
                getAccessibleContext().accessibleDescription = CodeRemarksBundle.message("remark.accessible.help")
                title.text = if (standalone) item.path.substringAfterLast('/') else compactLineLabel(item)
                coordinates.text = buildString {
                    if (standalone) append(compactLineLabel(item))
                    if (item.source == RemarkSource.DIFF_OLD) append(if (isEmpty()) CodeRemarksBundle.message("version.old") else CodeRemarksBundle.message("version.old.inline"))
                }
                icon.icon = if (standalone) fileIcon(item.path) else null
                trailing.icon = if (item.resolved) AllIcons.Actions.Rollback else AllIcons.Actions.Checked
                val iconSpace = if (icon.isVisible) (icon.icon?.iconWidth ?: 0) + JBUI.scale(6) else 0
                val contentWidth = (available - JBUI.scale(12 + 6 + 28 + 10) - iconSpace).coerceAtLeast(0)
                val wrapped = previewLines(item.text, tree.getFontMetrics(normalFont), contentWidth)
                lines = wrapped.size
                preview.forEachIndexed { index, label ->
                    label.text = wrapped.getOrNull(index) ?: ""
                    label.isVisible = index < wrapped.size
                }
            }
        }
        previewBody.isVisible = lines > 0
        val countMetrics = tree.getFontMetrics(trailing.font)
        trailing.preferredSize = if (fileGroup)
            Dimension(maxOf(JBUI.scale(28), countMetrics.stringWidth(trailing.text) + JBUI.scale(8)), countMetrics.height + JBUI.scale(4))
        else Dimension(JBUI.scale(28), maxOf(trailing.font.size, trailing.icon?.iconHeight ?: 0))
        val metrics = tree.getFontMetrics(normalFont)
        val headerHeight = maxOf(tree.getFontMetrics(title.font).height, trailing.preferredSize.height)
        preferredSize = Dimension(available, maxOf(JBUI.scale(32),
            JBUI.scale(padding * 2 + if (lines > 0) 5 else 0) + headerHeight + metrics.height * lines))
        return this
    }

    private fun fileIcon(path: String) = FileTypeRegistry.getInstance().getFileTypeByFileName(path.substringAfterLast('/')).icon
}

private val previewWhitespace = Regex("\\s+")

internal fun previewLines(text: String, metrics: FontMetrics, width: Int): List<String> {
    if (width <= 0) return emptyList()
    val source = text.take(1024).replace(previewWhitespace, " ").trim()
    if (source.isEmpty()) return emptyList()
    val attributed = AttributedString(source).apply { addAttribute(TextAttribute.FONT, metrics.font) }
    val measurer = LineBreakMeasurer(attributed.iterator, metrics.fontRenderContext)
    val result = mutableListOf<String>()
    repeat(2) { index ->
        if (measurer.position >= source.length) return result
        val start = measurer.position
        measurer.nextLayout(width.toFloat())
        var line = source.substring(start, measurer.position).trim()
        if (index == 1 && (measurer.position < source.length || text.length > 1024)) {
            while (line.isNotEmpty() && metrics.stringWidth("$line…") > width)
                line = line.substring(0, line.offsetByCodePoints(line.length, -1))
            line += "…"
        }
        result.add(line)
    }
    return result
}
