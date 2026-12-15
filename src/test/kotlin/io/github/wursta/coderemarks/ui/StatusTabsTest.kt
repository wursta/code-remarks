package io.github.wursta.coderemarks.ui

import org.junit.Assert.*
import org.junit.Test
import javax.swing.JPanel
import javax.swing.JTabbedPane
import javax.swing.SwingUtilities

class StatusTabsTest {
    @Test fun `counter updates preserve native titles selection and content without scroll overflow`() {
        SwingUtilities.invokeAndWait {
            val active = JPanel()
            val resolved = JPanel()
            val tabs = StatusTabs(active, resolved)
            tabs.selectedIndex = 1
            tabs.updateCounts(6, 12)
            assertEquals("Active 6", tabs.getTitleAt(0))
            assertEquals("Resolved 12", tabs.getTitleAt(1))
            assertEquals(1, tabs.selectedIndex)
            assertSame(active, tabs.getComponentAt(0))
            assertSame(resolved, tabs.getComponentAt(1))
            assertNull(tabs.getTabComponentAt(0))
            assertNull(tabs.getTabComponentAt(1))
            assertEquals(JTabbedPane.WRAP_TAB_LAYOUT, tabs.tabLayoutPolicy)
            for (width in listOf(240, 520)) {
                tabs.setSize(width, 180)
                tabs.doLayout()
                val first = tabs.getBoundsAt(0)
                val second = tabs.getBoundsAt(1)
                assertTrue(first.width > 0 && second.width > 0)
                assertFalse(first.intersects(second))
            }
            tabs.updateCounts(0, 1000)
            assertEquals("Active 0", tabs.getTitleAt(0))
            assertEquals("Resolved 1000", tabs.getTitleAt(1))
        }
    }
    @Test fun `details reserve only the visible card height`() {
        SwingUtilities.invokeAndWait {
            val cards = VisibleCardPanel()
            cards.add(JPanel().apply { preferredSize = java.awt.Dimension(220, 32) }, "read")
            cards.add(JPanel().apply { preferredSize = java.awt.Dimension(220, 240) }, "edit")
            assertEquals(32, cards.preferredSize.height)
            (cards.layout as java.awt.CardLayout).show(cards, "edit")
            assertEquals(240, cards.preferredSize.height)
            (cards.layout as java.awt.CardLayout).show(cards, "read")
            assertEquals(32, cards.preferredSize.height)
        }
    }

}
