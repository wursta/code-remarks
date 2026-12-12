package io.github.wursta.coderemarks.ui

import com.intellij.openapi.ui.Divider
import com.intellij.ui.JBSplitter
import com.intellij.ui.ColorUtil
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.Cursor
import java.awt.Graphics
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.JComponent

internal class RemarksSplitter(list: JComponent, details: JComponent, savedProportion: Float?) :
    JBSplitter(true, savedProportion ?: .75f) {
    private var initialLayout = savedProportion == null

    init {
        dividerWidth = JBUI.scale(10)
        setShowDividerControls(false)
        setAllowSwitchOrientationByMouseClick(false)
        setHonorComponentsMinimumSize(true)
        firstComponent = list
        secondComponent = details
    }

    override fun createDivider(): Divider = object : DividerImpl() {
        private var hovered = false
        private var dragging = false

        init {
            isOpaque = false
            border = JBUI.Borders.empty()
            cursor = Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR)
        }

        override fun processMouseEvent(event: MouseEvent) {
            when (event.id) {
                MouseEvent.MOUSE_ENTERED -> hovered = true
                MouseEvent.MOUSE_EXITED -> hovered = false
                MouseEvent.MOUSE_PRESSED -> if (SwingUtilities.isLeftMouseButton(event)) dragging = true
                MouseEvent.MOUSE_RELEASED -> { dragging = false; hovered = contains(event.point) }
                MouseEvent.MOUSE_CLICKED -> if (event.clickCount == 2 && SwingUtilities.isLeftMouseButton(event)) {
                    initialLayout = false
                    proportion = .75f
                    this@RemarksSplitter.revalidate()
                    this@RemarksSplitter.repaint()
                    return
                }
            }
            super.processMouseEvent(event)
            repaint()
        }

        override fun paintComponent(g: Graphics) {
            val active = hovered || dragging
            val neutral = JBColor.border()
            val accent = UIManager.getColor("Component.focusColor") ?: UIUtil.getLabelForeground()
            g.color = if (active) ColorUtil.mix(neutral, accent, .35) else neutral
            val line = JBUI.scale(1)
            val y = (height - line) / 2
            g.fillRect(0, y, width, line)
            if (active) {
                g.color = UIUtil.getContextHelpForeground()
                val dot = JBUI.scale(2)
                val pitch = JBUI.scale(5)
                val x = (width - (3 * pitch + dot)) / 2
                for (row in 0..1) for (column in 0..3) {
                    g.fillOval(x + column * pitch, (height - JBUI.scale(6)) / 2 + row * JBUI.scale(4), dot, dot)
                }
            }
        }
    }

    override fun doLayout() {
        if (initialLayout && height > dividerWidth) {
            initialLayout = false
            val available = height - dividerWidth
            // Short comments need less than a quarter; later manual resizing remains unrestricted.
            val content = secondComponent.preferredSize.height.coerceAtLeast(secondComponent.minimumSize.height)
            proportion = 1f - minOf(available * .25f, content.toFloat()) / available
        }
        super.doLayout()
    }
}
