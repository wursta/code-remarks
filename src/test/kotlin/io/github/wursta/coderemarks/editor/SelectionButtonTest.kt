package io.github.wursta.coderemarks.editor

import org.junit.Assert.*
import org.junit.Test
import java.awt.Dimension
import java.awt.Point
import java.awt.Rectangle

class SelectionButtonTest {
    private val visible = Rectangle(100, 200, 400, 300)
    private val button = Dimension(28, 28)

    @Test fun `button appears below selection without covering selected line`() {
        assertEquals(Point(150, 244), selectionButtonLocation(Point(150, 220), Point(150, 220), visible, button, 20))
    }

    @Test fun `button stays inside horizontally scrolled viewport`() {
        assertEquals(Point(472, 244), selectionButtonLocation(Point(495, 220), Point(495, 220), visible, button, 20))
    }

    @Test fun `button moves above selection at bottom edge`() {
        assertEquals(Point(150, 448), selectionButtonLocation(Point(150, 480), Point(150, 480), visible, button, 20))
    }

    @Test fun `no button for offscreen selection or viewport smaller than button`() {
        assertNull(selectionButtonLocation(Point(150, 180), Point(150, 180), visible, button, 20))
        assertNull(selectionButtonLocation(Point(150, 500), Point(150, 500), visible, button, 20))
        assertNull(selectionButtonLocation(Point(0, 0), Point(0, 0), Rectangle(0, 0, 10, 10), button, 20))
    }

    @Test fun `multiline block uses full extent in either selection direction`() {
        val first = Point(150, 220)
        val last = Point(350, 320)
        assertEquals(Point(150, 344), selectionButtonLocation(first, last, visible, button, 20))
        assertEquals(Point(150, 344), selectionButtonLocation(last, first, visible, button, 20))
    }

    @Test fun `selection filling viewport leaves no safe space`() {
        assertNull(selectionButtonLocation(Point(150, 180), Point(250, 490), visible, button, 20))
    }

    @Test fun `partially visible selection can use space above it`() {
        assertEquals(Point(150, 428),
            selectionButtonLocation(Point(150, 460), Point(250, 600), visible, button, 20))
    }

    @Test fun `horizontal offscreen single line and scaled toolbar`() {
        assertNull(selectionButtonLocation(Point(20, 220), Point(90, 220), visible, button, 20))
        assertEquals(Point(444, 268), selectionButtonLocation(Point(495, 220), Point(510, 220),
            visible, Dimension(56, 56), 40, 8))
    }
}
