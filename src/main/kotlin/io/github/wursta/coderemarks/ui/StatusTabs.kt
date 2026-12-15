package io.github.wursta.coderemarks.ui

import com.intellij.ide.ui.AntialiasingType
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.wursta.coderemarks.CodeRemarksBundle
import java.awt.Component
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.Insets
import java.awt.Rectangle
import javax.swing.JTabbedPane
import javax.swing.UIManager
import javax.swing.plaf.basic.BasicTabbedPaneUI

internal class StatusTabs(active: Component, resolved: Component) : JTabbedPane(TOP, WRAP_TAB_LAYOUT) {
    init {
        isRequestFocusEnabled = false
        addTab(CodeRemarksBundle.message("status.active.count", 0), active)
        addTab(CodeRemarksBundle.message("status.resolved.count", 0), resolved)
        getAccessibleContext().accessibleName = CodeRemarksBundle.message("status.accessible")
    }

    // Keep Swing's keyboard navigation and accessibility, with only an underline for selection.
    override fun updateUI() {
        setUI(object : BasicTabbedPaneUI() {
            override fun installDefaults() {
                super.installDefaults()
                tabInsets = JBUI.insets(6, 8)
                selectedTabPadInsets = Insets(0, 0, 0, 0)
                tabAreaInsets = JBUI.insets(0, 4)
                tabRunOverlay = 0
                contentBorderInsets = Insets(0, 0, 0, 0)
            }
            override fun calculateTabWidth(placement: Int, index: Int, metrics: java.awt.FontMetrics): Int =
                super.calculateTabWidth(placement, index, metrics) + JBUI.scale(12)
            override fun paintTabBackground(g: Graphics, placement: Int, index: Int, x: Int, y: Int, w: Int, h: Int, selected: Boolean) = Unit
            override fun paintTabBorder(g: Graphics, placement: Int, index: Int, x: Int, y: Int, w: Int, h: Int, selected: Boolean) {
                if (selected) {
                    g.color = UIManager.getColor("TabbedPane.underlineColor") ?: UIUtil.getLabelForeground()
                    g.fillRect(x, y + h - JBUI.scale(2), w, JBUI.scale(2))
                }
            }
            override fun paintContentBorder(g: Graphics, placement: Int, selected: Int) = Unit
            override fun paintText(g: Graphics, placement: Int, font: java.awt.Font, metrics: java.awt.FontMetrics,
                index: Int, title: String, rect: Rectangle, selected: Boolean) {
                val graphics = g.create() as Graphics2D
                try {
                    val textInfo = AntialiasingType.getAATextInfoForSwingComponent()
                    graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        textInfo?.aaHint ?: RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
                    textInfo?.lcdContrastHint?.let {
                        graphics.setRenderingHint(RenderingHints.KEY_TEXT_LCD_CONTRAST, it)
                    }
                    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    val label = title.substringBeforeLast(' ')
                    val count = title.substringAfterLast(' ')
                    graphics.font = font
                    graphics.color = UIUtil.getLabelForeground()
                    val baseline = rect.y + metrics.ascent
                    graphics.drawString(label, rect.x, baseline)
                    graphics.font = font.deriveFont(font.size2D * .9f)
                    val countMetrics = graphics.fontMetrics
                    val x = rect.x + metrics.stringWidth(label) + JBUI.scale(8)
                    val padding = JBUI.scale(4)
                    val badgeWidth = countMetrics.stringWidth(count) + padding * 2
                    graphics.color = com.intellij.ui.ColorUtil.mix(UIUtil.getPanelBackground(), UIUtil.getLabelForeground(), .12)
                    graphics.fillRoundRect(x, baseline - countMetrics.ascent, badgeWidth, countMetrics.height,
                        JBUI.scale(8), JBUI.scale(8))
                    graphics.color = UIUtil.getLabelForeground()
                    graphics.drawString(count, x + padding, baseline)
                } finally {
                    graphics.dispose()
                }
            }
        })
        font = UIUtil.getLabelFont()
    }

    fun updateCounts(active: Int, resolved: Int) {
        setTitleAt(0, CodeRemarksBundle.message("status.active.count", active.toString()))
        setTitleAt(1, CodeRemarksBundle.message("status.resolved.count", resolved.toString()))
    }
}
