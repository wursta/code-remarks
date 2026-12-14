package io.github.wursta.coderemarks.ui

import com.intellij.core.CoreApplicationEnvironment
import com.intellij.ide.ui.UITheme
import com.intellij.ide.ui.UIThemeProvider
import com.intellij.ide.ui.laf.darcula.DarculaLaf
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.client.ClientSessionsManager
import com.intellij.openapi.client.ClientAppSession
import com.intellij.util.ui.JBUI
import com.intellij.ui.ExperimentalUI
import com.intellij.ui.JBColor
import com.intellij.ui.scale.JBUIScale
import org.junit.Assert.*
import org.junit.Test
import io.github.wursta.coderemarks.Remark
import java.awt.Component
import java.awt.Container
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.plaf.FontUIResource

class RemarksRendererTest {
    @Test fun `native renderer supports light dark narrow and wide layouts without per row editors`() {
        val disposable = Disposer.newDisposable()
        val previous = UIManager.getLookAndFeel()
        val previousScale = JBUI.scale(100) / 100f
        try {
            val environment = CoreApplicationEnvironment(disposable)
            CoreApplicationEnvironment.registerExtensionPoint(environment.application.extensionArea,
                "com.intellij.themeProvider", UIThemeProvider::class.java)
            CoreApplicationEnvironment.registerExtensionPoint(environment.application.extensionArea,
                "com.intellij.themeRemapper", Class.forName("com.intellij.ide.ui.laf.UiThemeRemapper"))
            environment.application.registerService(ClientSessionsManager::class.java,
                ClientSessionsManager<ClientAppSession>(environment.application.getCoroutineScope()))
            environment.application.registerService(ExperimentalUI::class.java, object : ExperimentalUI() {
                override fun saveCurrentValueAndReapplyDefaultLaf() = Unit
            })
            SwingUtilities.invokeAndWait {
                for (name in listOf("light", "dark")) for (scale in listOf(1f, 2f)) {
                    JBUIScale.setUserScaleFactorForTest(scale)
                    UIManager.setLookAndFeel(DarculaLaf())
                    JBColor.setDark(name == "dark")
                    if (name == "light") {
                        val loader = UITheme.Companion.javaClass.getMethod("loadDeprecatedFromJson\$intellij_platform_ide_impl",
                            ByteArray::class.java, String::class.java, ClassLoader::class.java)
                        for (resource in listOf("themes/intellijlaf.theme.json", "themes/expUI/expUI_light.theme.json")) {
                            val bytes = requireNotNull(javaClass.classLoader.getResourceAsStream(resource)).use { it.readBytes() }
                            val theme = loader.invoke(UITheme.Companion, bytes, "code-remarks-preview-$resource", javaClass.classLoader) as UITheme
                            theme.applyTheme(UIManager.getLookAndFeelDefaults())
                        }
                    }
                    // The headless core has no IDE font manager: supply the corresponding scaled UI font.
                    val font = UIManager.getFont("Label.font")
                    UIManager.getLookAndFeelDefaults()["Label.font"] = FontUIResource(font.deriveFont(font.size2D * scale))
                    verifyTabAntialiasing()
                    verifySplitter()
                    val tree = JTree()
                    val renderer = RemarkTreeRenderer()
                    Files.createDirectories(Path.of("build/ui-previews"))
                    verifyWidthChange(renderer, name, scale)
                    for (width in listOf(240, 520)) {
                        val tabs = StatusTabs(JPanel(), JPanel()).apply {
                            this.font = font.deriveFont(font.size2D * scale)
                            updateCounts(6, 12)
                            setSize(JBUI.scale(width), JBUI.scale(100))
                            doLayout()
                        }
                        for (index in 0..1) {
                            assertNull(tabs.getTabComponentAt(index))
                            val bounds = tabs.getBoundsAt(index)
                            assertTrue(bounds.width >= tabs.getFontMetrics(tabs.font).stringWidth(tabs.getTitleAt(index)))
                        }
                        val tabImage = BufferedImage(tabs.width, tabs.height, BufferedImage.TYPE_INT_ARGB)
                        val tabGraphics = tabImage.createGraphics()
                        tabs.printAll(tabGraphics)
                        tabGraphics.dispose()
                        val tabOutput = Path.of("build/ui-previews/tabs-$name-$width-${scale.toInt()}x.png")
                        Files.createDirectories(tabOutput.parent)
                        ImageIO.write(tabImage, "png", tabOutput.toFile())
                        tree.setSize(JBUI.scale(width), JBUI.scale(200))
                        val root = DefaultMutableTreeNode("root")
                        val file = DefaultMutableTreeNode(FileGroup("src/very/long/path/to/Example.php", 2))
                        root.add(file)
                        val row = DefaultMutableTreeNode(Remark(path = "src/Example.php", text = "Длинный комментарий ".repeat(100)))
                        file.add(row)
                        val image = BufferedImage(JBUI.scale(width), JBUI.scale(160), BufferedImage.TYPE_INT_ARGB)
                        val graphics = image.createGraphics()
                        for ((index, node) in listOf(file, row).withIndex()) {
                            val component = renderer.getTreeCellRendererComponent(tree, node, index == 1, true, index == 1, index, true)
                            component.setSize(component.preferredSize)
                            layout(component)
                            assertTrue(component.width <= tree.width)
                            assertTrue(component.height >= JBUI.scale(32))
                            assertTrue(labels(component).all { it.width >= 0 })
                            if (index == 0) {
                                val fileLabel = labels(component).first { it.text == "Example.php" }
                                assertEquals(com.intellij.util.ui.UIUtil.getTreeForeground(), fileLabel.foreground)
                                assertEquals(com.intellij.util.ui.UIUtil.getLabelFont().size2D, fileLabel.font.size2D)
                                assertEquals(java.awt.font.TextAttribute.WEIGHT_SEMIBOLD,
                                    fileLabel.font.attributes[java.awt.font.TextAttribute.WEIGHT])
                                assertTrue(labels(component).none { it.text?.contains("src/") == true })
                                val foreground = fileLabel.foreground
                                val background = component.background
                                assertEquals("Native theme foreground/background contrast for $name", name == "light",
                                    foreground.red + foreground.green + foreground.blue < background.red + background.green + background.blue)
                            }
                            component.printAll(graphics)
                            graphics.translate(0, component.height)
                        }
                        graphics.dispose()
                        val output = Path.of("build/ui-previews/rows-$name-$width-${scale.toInt()}x.png")
                        Files.createDirectories(output.parent)
                        ImageIO.write(image, "png", output.toFile())
                        verifyHierarchy(renderer, tree)
                        for (count in listOf(30, 100)) for (resolved in listOf(false, true)) for (grouped in listOf(false, true)) {
                            val items = (0 until count).map { Remark(id = "$it",
                                path = if (it % 9 == 0) "src/LongConsultationServiceInterface$it.php" else "src/File${it / 8}.php",
                                text = "Проверить обработку ошибки №$it и повторные запросы клиента",
                                startLine = it + 1, endLine = it + 2, resolved = it % 2 == 0) }.filter { it.resolved == resolved }
                            val model = RemarksTreeModel()
                            model.sync(items, grouped)
                            val list = JTree(model).apply {
                                isRootVisible = false
                                cellRenderer = renderer
                                rowHeight = 0
                                setSize(JBUI.scale(width), JBUI.scale(480))
                            }
                            model.groupNodes().forEachIndexed { index, node ->
                                if (index % 2 == 0) list.expandPath(javax.swing.tree.TreePath(node.path))
                            }
                            list.setSelectionRow(if (grouped && model.groupNodes().isNotEmpty()) 1 else 0)
                            layout(list)
                            assertEquals(items.size, model.remarkIds().size)
                            if (!grouped) assertEquals(items.size, list.rowCount)
                            val preview = BufferedImage(list.width, list.height, BufferedImage.TYPE_INT_ARGB)
                            val paint = preview.createGraphics()
                            list.printAll(paint)
                            paint.dispose()
                            if (!grouped && items.isNotEmpty()) {
                                val quote = renderer.javaClass.getDeclaredField("previewBody").apply { isAccessible = true }.get(renderer) as JPanel
                                assertTrue("Reused renderer must lay out the comment body in the actual tree", quote.height > 0)
                                val origin = SwingUtilities.convertPoint(quote, 0, JBUI.scale(2), renderer)
                                val first = list.getRowBounds(0)
                                val x = first.x + origin.x; val y = first.y + origin.y
                                assertNotEquals("Actual tree must paint the quote, not an empty comment area",
                                    preview.getRGB(x, y), preview.getRGB(x + JBUI.scale(2), y))
                            }
                            val mode = "${if (resolved) "resolved" else "active"}-${if (grouped) "grouped" else "flat"}"
                            ImageIO.write(preview, "png", Path.of("build/ui-previews/list-$count-$name-$width-${scale.toInt()}x-$mode.png").toFile())
                        }
                    }
                }
            }
        } finally {
            JBUIScale.setUserScaleFactorForTest(previousScale)
            UIManager.setLookAndFeel(previous)
            JBColor.setDark(false)
            Disposer.dispose(disposable)
        }
    }

    private fun verifyWidthChange(renderer: RemarkTreeRenderer, theme: String, scale: Float) {
        val items = listOf(
            Remark(id = "standalone", path = "src/Single.php", text = "Long preview text ".repeat(40)),
            Remark(id = "nested", path = "src/Expanded.php", text = "First\nsecond\tline"),
            Remark(id = "empty", path = "src/Expanded.php", text = ""),
            Remark(id = "collapsed1", path = "src/Collapsed.php", text = "Short"),
            Remark(id = "collapsed2", path = "src/Collapsed.php", text = "Another")
        )
        val model = RemarksTreeModel().apply { sync(items, true) }
        val paintedTexts = mutableListOf<String>()
        val previewLabel = renderer.javaClass.getDeclaredField("preview").apply { isAccessible = true }.get(renderer) as JLabel
        previewLabel.setUI(object : com.intellij.ide.ui.laf.darcula.ui.DarculaLabelUI() {
            override fun paintEnabledText(label: JLabel, graphics: java.awt.Graphics, value: String, x: Int, y: Int) {
                if (label.text.startsWith("Long")) paintedTexts.add(value)
                super.paintEnabledText(label, graphics, value, x, y)
            }
        })
        val paintedWidths = mutableListOf<Int>()
        val paintingRenderer = object : JPanel(java.awt.BorderLayout()) {
            override fun paintChildren(g: java.awt.Graphics) {
                paintedWidths.add(x + width)
                doLayout()
                super.paintChildren(g)
            }
        }.apply { add(renderer) }
        val tree = JTree(model).apply {
            setUI(com.intellij.ui.tree.ui.DefaultTreeUI())
            isRootVisible = false; rowHeight = 0
            cellRenderer = javax.swing.tree.TreeCellRenderer { currentTree, value, selected, expanded, leaf, row, focus ->
                renderer.getTreeCellRendererComponent(currentTree, value, selected, expanded, leaf, row, focus)
                paintingRenderer.preferredSize = renderer.preferredSize
                paintingRenderer
            }
            setSize(JBUI.scale(520), JBUI.scale(400))
        }
        val expanded = javax.swing.tree.TreePath(model.groupNode("src/Expanded.php")!!.path)
        val collapsed = javax.swing.tree.TreePath(model.groupNode("src/Collapsed.php")!!.path)
        val selected = javax.swing.tree.TreePath(model.remarkNode("nested")!!.path)
        tree.expandPath(expanded)
        tree.collapsePath(collapsed)
        tree.selectionPath = selected
        val heights = mutableMapOf<Any, Int>()
        for (width in listOf(520, 240, 520)) {
            tree.setSize(JBUI.scale(width), JBUI.scale(400))
            tree.dispatchEvent(java.awt.event.ComponentEvent(tree, java.awt.event.ComponentEvent.COMPONENT_RESIZED))
            layout(tree)
            val image = BufferedImage(tree.width, tree.height, BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics()
            paintedWidths.clear()
            paintedTexts.clear()
            tree.paint(graphics)
            graphics.dispose()
            assertTrue("Actual painted rows must fit the current viewport: $paintedWidths at ${tree.width}",
                paintedWidths.isNotEmpty() && paintedWidths.all { it <= tree.width })
            assertTrue("Native label UI must paint an ellipsis for overflow: $paintedTexts",
                paintedTexts.isNotEmpty() && paintedTexts.all { it.endsWith("...") || it.endsWith("…") })
            for (row in 0 until tree.rowCount) {
                val node = tree.getPathForRow(row).lastPathComponent as DefaultMutableTreeNode
                val bounds = tree.getRowBounds(row)
                val previous = heights.putIfAbsent(node, bounds.height)
                if (previous != null) assertEquals("Resizing must preserve row height", previous, bounds.height)
                renderer.getTreeCellRendererComponent(tree, node, tree.isRowSelected(row), tree.isExpanded(row), node.isLeaf, row, false)
                // Match the native full-width tree renderer's painting area.
                renderer.setSize(tree.width - bounds.x, bounds.height)
                layout(renderer)
                if (node.userObject is Remark) {
                    val preview = renderer.javaClass.getDeclaredField("preview").apply { isAccessible = true }.get(renderer) as JLabel
                    assertEquals(previewText((node.userObject as Remark).text), preview.text)
                    assertTrue("Preview must fit its reserved line", preview.height >= preview.getFontMetrics(preview.font).height)
                    val trailing = renderer.javaClass.getDeclaredField("trailing").apply { isAccessible = true }.get(renderer) as JLabel
                    assertTrue("Quick action must remain inside the row", trailing.x + trailing.width <= renderer.width)
                    assertTrue("Quick action must keep its width", trailing.width >= JBUI.scale(28))
                }
            }
            assertEquals(selected, tree.selectionPath)
            assertTrue(tree.isExpanded(expanded))
            assertFalse(tree.isExpanded(collapsed))
            assertEquals(items[0].text, (model.remarkNode("standalone")!!.userObject as Remark).text)
            ImageIO.write(image, "png", Path.of("build/ui-previews/resize-$theme-$width-${scale.toInt()}x.png").toFile())
        }
        val groupHeight = heights.getValue(model.groupNode("src/Expanded.php")!!)
        assertTrue(groupHeight < heights.getValue(model.remarkNode("nested")!!))
        assertEquals(heights.getValue(model.remarkNode("nested")!!), heights.getValue(model.remarkNode("empty")!!))
    }

    private fun verifyHierarchy(renderer: RemarkTreeRenderer, tree: JTree) {
        fun field(name: String): Any = renderer.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(renderer)
        val root = DefaultMutableTreeNode("root")
        val group = DefaultMutableTreeNode(FileGroup("src/Group.php", 2)).also(root::add)
        val note = DefaultMutableTreeNode(Remark(path = "src/Group.php", text = "Проверить обработку ошибки ".repeat(12),
            startLine = 61, endLine = 63)).also(group::add)
        group.add(DefaultMutableTreeNode(Remark(path = "src/Group.php", text = "Второе замечание")))
        val single = DefaultMutableTreeNode(Remark(path = "src/VeryLongConsultationServiceInterface.php",
            text = "Комментарий к единственному замечанию", startLine = 25, endLine = 25)).also(root::add)
        val nextGroup = DefaultMutableTreeNode(FileGroup("src/Next.php", 3)).also(root::add)
        val title = field("title") as JLabel
        val coordinates = field("coordinates") as JLabel
        val trailing = field("trailing") as JLabel
        val icon = field("icon") as JLabel
        val quote = field("previewBody") as JPanel
        val heading = field("heading") as JPanel
        var componentCount: Int? = null
        for (selected in listOf(false, true)) for (node in listOf(group, note, single, nextGroup)) {
            val component = renderer.getTreeCellRendererComponent(tree, node, selected, true, node.isLeaf, 0, selected)
            assertSame(renderer, component)
            component.setSize(component.preferredSize)
            layout(component)
            if (componentCount == null) componentCount = labels(component).size
            assertEquals(componentCount, labels(component).size)
            val isGroup = node.userObject is FileGroup
            assertEquals(isGroup || node.parent === root, icon.isVisible)
            assertEquals(!isGroup, quote.isVisible)
            assertTrue(trailing.width >= trailing.preferredSize.width)
            if (node === note) {
                assertFalse(icon.isVisible)
                assertNull(icon.icon)
                assertEquals(":61–63", title.text)
                assertFalse(title.font.isBold)
            }
            if (node === single) {
                assertEquals(":25", coordinates.text)
                assertTrue(coordinates.width >= coordinates.preferredSize.width)
                assertNotNull(trailing.icon)
            }
            val image = BufferedImage(component.width, component.height, BufferedImage.TYPE_INT_ARGB)
            val graphics = image.createGraphics()
            component.printAll(graphics)
            graphics.dispose()
            val separated = node.parent === root && root.getIndex(node) > 0
            assertEquals(separated, image.getRGB(component.width / 2, 0) != component.background.rgb)
            if (!isGroup) {
                assertEquals(JBUI.scale(10), quote.insets.left)
                val nested = node.parent !== root
                assertEquals(JBUI.scale(if (nested) 10 else 0), heading.insets.left)
                val headerPoint = SwingUtilities.convertPoint(heading, 0, 0, component)
                val lineColor = (field("quoteColor") as java.awt.Color).rgb
                val headerHasLine = (0 until heading.height).all {
                    image.getRGB(headerPoint.x, headerPoint.y + it) == lineColor
                }
                assertEquals("Only nested quotes include the coordinate header", nested, headerHasLine)
                if (nested) {
                    val between = SwingUtilities.convertPoint(heading, 0, heading.height + JBUI.scale(2), component)
                    assertNotEquals("Nested quote must be continuous between coordinates and comment",
                        component.background.rgb, image.getRGB(between.x, between.y))
                }
                assertEquals(JBUI.scale(if (nested) 6 else 8), (component as JPanel).insets.top)
                val origin = SwingUtilities.convertPoint(quote, 0, quote.height / 2, component)
                for (offset in 0 until JBUI.scale(2))
                    assertNotEquals(component.background.rgb, image.getRGB(origin.x + offset, origin.y))
                assertEquals(component.background.rgb, image.getRGB(origin.x + JBUI.scale(2), origin.y))
                val comments = labels(quote).filter { it.isVisible }
                assertEquals(1, comments.size)
                comments.forEach {
                    assertEquals(com.intellij.util.ui.UIUtil.getLabelFont(), it.font)
                    assertTrue("Comment contrast must remain readable", contrast(it.foreground, component.background) >= 4.5)
                    assertNotEquals(com.intellij.util.ui.UIUtil.getTreeForeground(), it.foreground)
                    assertFalse(it.text.contains('\n'))
                }
            } else {
                assertEquals(com.intellij.util.ui.UIUtil.getTreeForeground(), title.foreground)
                assertEquals(java.awt.font.TextAttribute.WEIGHT_SEMIBOLD, title.font.attributes[java.awt.font.TextAttribute.WEIGHT])
                val point = SwingUtilities.convertPoint(trailing, trailing.width / 2, JBUI.scale(2), component)
                assertNotEquals(component.background.rgb, image.getRGB(point.x, point.y))
            }
        }
    }

    private fun contrast(first: java.awt.Color, second: java.awt.Color): Double {
        fun luminance(color: java.awt.Color): Double {
            fun channel(value: Int): Double = (value / 255.0).let { if (it <= .04045) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4) }
            return .2126 * channel(color.red) + .7152 * channel(color.green) + .0722 * channel(color.blue)
        }
        val a = luminance(first); val b = luminance(second)
        return (maxOf(a, b) + .05) / (minOf(a, b) + .05)
    }

    private fun verifyTabAntialiasing() {
        val tabs = StatusTabs(JPanel(), JPanel())
        val image = BufferedImage(JBUI.scale(400), JBUI.scale(50), BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = com.intellij.util.ui.UIUtil.getPanelBackground()
            graphics.fillRect(0, 0, image.width, image.height)
            graphics.font = tabs.font
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
            val metrics = graphics.getFontMetrics(tabs.font)
            val origin = JBUI.scale(4)
            val paint = tabs.ui.javaClass.getDeclaredMethod("paintText", java.awt.Graphics::class.java,
                Integer.TYPE, java.awt.Font::class.java, java.awt.FontMetrics::class.java,
                Integer.TYPE, String::class.java, java.awt.Rectangle::class.java, java.lang.Boolean.TYPE)
            paint.isAccessible = true
            paint.invoke(tabs.ui, graphics, JTabbedPane.TOP, tabs.font, metrics, 0, "Active 6",
                java.awt.Rectangle(origin, origin, JBUI.scale(250), metrics.height), true)
            val colors = mutableSetOf<Int>()
            for (x in origin until origin + metrics.stringWidth("Active"))
                for (y in origin until origin + metrics.height) colors.add(image.getRGB(x, y))
            assertTrue("Tab glyphs must have antialiased edge pixels", colors.size > 2)
            assertEquals("Tab text must not change caller rendering hints",
                java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_OFF,
                graphics.getRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING))
            assertEquals(tabs.font, graphics.font)
        } finally { graphics.dispose() }
    }

    private fun verifySplitter() {
        fun pane(min: Int, preferred: Int) = JPanel().apply {
            minimumSize = JBUI.size(0, min)
            preferredSize = JBUI.size(240, preferred)
        }
        val list = pane(80, 600)
        val details = pane(120, 200)
        val splitter = RemarksSplitter(list, details, null)
        try {
            splitter.setSize(JBUI.scale(400), JBUI.scale(600))
            splitter.doLayout()
            assertEquals(.75f, splitter.proportion, .005f)
            splitter.proportion = .6f
            splitter.doLayout()
            assertEquals(.6f, splitter.proportion, .005f)
            val divider = splitter.divider
            assertEquals(JBUI.scale(10), divider.height)
            assertEquals(splitter.width, divider.width)
            fun mouse(id: Int, x: Int = divider.width / 2, y: Int = divider.height / 2, clicks: Int = 0) {
                val button = if (id in listOf(java.awt.event.MouseEvent.MOUSE_PRESSED,
                    java.awt.event.MouseEvent.MOUSE_RELEASED, java.awt.event.MouseEvent.MOUSE_CLICKED))
                    java.awt.event.MouseEvent.BUTTON1 else java.awt.event.MouseEvent.NOBUTTON
                divider.dispatchEvent(java.awt.event.MouseEvent(divider, id, System.currentTimeMillis(), 0, x, y, clicks, false, button))
            }
            fun pixels(): IntArray {
                val image = BufferedImage(divider.width, divider.height, BufferedImage.TYPE_INT_ARGB)
                val g = image.createGraphics(); divider.paint(g); g.dispose()
                return image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
            }
            val neutral = pixels()
            val lineRows = (0 until divider.height).count { y -> neutral[y * divider.width + 2] ushr 24 != 0 }
            assertEquals(JBUI.scale(1), lineRows)
            mouse(java.awt.event.MouseEvent.MOUSE_ENTERED)
            assertEquals(java.awt.Cursor.N_RESIZE_CURSOR, divider.cursor.type)
            val hover = pixels()
            assertFalse(neutral.contentEquals(hover))
            mouse(java.awt.event.MouseEvent.MOUSE_PRESSED)
            mouse(java.awt.event.MouseEvent.MOUSE_EXITED)
            assertArrayEquals(hover, pixels())
            mouse(java.awt.event.MouseEvent.MOUSE_RELEASED, y = -1)
            assertArrayEquals(neutral, pixels())
            var savedValue = splitter.proportion
            splitter.addPropertyChangeListener(com.intellij.openapi.ui.Splitter.PROP_PROPORTION) { savedValue = splitter.proportion }
            mouse(java.awt.event.MouseEvent.MOUSE_CLICKED, clicks = 2)
            splitter.doLayout()
            assertEquals(.75f, splitter.proportion, .005f)
            assertEquals(.75f, savedValue, .005f)
            splitter.setSize(JBUI.scale(400), JBUI.scale(240))
            splitter.doLayout()
            assertTrue(details.height >= details.minimumSize.height - 1)
            assertTrue(list.height >= list.minimumSize.height - 1)
            mouse(java.awt.event.MouseEvent.MOUSE_CLICKED, clicks = 2)
            splitter.doLayout()
            assertTrue(details.height >= details.minimumSize.height - 1)
            assertTrue(list.height >= list.minimumSize.height - 1)
        } finally { splitter.dispose() }
        val short = RemarksSplitter(pane(80, 600), pane(100, 110), null)
        try {
            short.setSize(JBUI.scale(400), JBUI.scale(800))
            short.doLayout()
            assertTrue(short.secondComponent.height <= JBUI.scale(111))
        } finally { short.dispose() }
        val saved = RemarksSplitter(pane(80, 600), pane(100, 110), .58f)
        try {
            saved.setSize(JBUI.scale(400), JBUI.scale(800))
            saved.doLayout()
            assertEquals(.58f, saved.proportion, .005f)
        } finally { saved.dispose() }
    }

    private fun layout(component: Component) {
        if (component is Container) { component.doLayout(); component.components.forEach(::layout) }
    }
    private fun labels(component: Component): List<JLabel> =
        (if (component is JLabel) listOf(component) else emptyList()) +
            (if (component is Container) component.components.flatMap(::labels) else emptyList())
}
