package io.github.wursta.coderemarks.ui

import com.intellij.icons.AllIcons
import com.intellij.ide.HelpTooltip
import com.intellij.openapi.keymap.Keymap
import com.intellij.openapi.keymap.KeymapManagerListener
import com.intellij.ide.ui.LafManagerListener
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.SearchTextField
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.UIUtil
import com.intellij.util.ui.JBUI
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.*
import java.awt.*
import java.awt.datatransfer.StringSelection
import java.awt.event.*
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.TreeExpansionEvent
import javax.swing.event.TreeExpansionListener
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel

class RemarksPanel(private val project: Project) : JPanel(BorderLayout()), Disposable {
    private val service = RemarksService.get(project)
    private val bulkCopy = RemarksCopyService.get(project)
    private val preferences = PropertiesComponent.getInstance(project).also { migrateRemarkPreferences(it::getValue, it::setValue, it::unsetValue) }
    private val navigation = RemarkNavigation(project)
    private var grouped = preferences.getBoolean("io.github.wursta.coderemarks.grouped", true)
    private val model = RemarksTreeModel()
    private val collapsedGroups = mutableSetOf<String>()
    private var syncing = false
    private var refreshQueued = false
    private var disposed = false
    private var copying = false
    private var query = ""
    private var status = false
    private var hoveredRow = -1
    private var quickTooltipTarget: Pair<String, Boolean>? = null
    private var quickTooltipEvent: MouseEvent? = null
    private var items = service.snapshot()
    private val copyAction = uiAction(CodeRemarksBundle.message("action.copy"), AllIcons.Actions.Copy,
        enabled = { !copying && bulkCopy.canCopy() }, showText = true,
        description = CodeRemarksBundle.message("action.copy.all"), shortcuts = activeShortcuts("CodeRemarks.CopyAllActive")) { bulkCopy.copyAllActive() }
    private val details = RemarkDetailsPanel(project, navigation::open, ::copyRemark, ::copyCode,
        service::edit, ::toggleResolved, ::deleteRemark)
    private val tree: Tree = object : Tree(model) {
        override fun getScrollableTracksViewportWidth() = true
        override fun getToolTipText(event: MouseEvent): String? {
            val row = rowAt(event.point)
            val item = nodeAt(row)?.userObject
            return if (item is Remark && quickBounds(row)?.contains(event.point) == true) {
                null
            } else {
                val bounds = getRowBounds(row) ?: return null
                val path = when {
                    item is FileGroup -> item.path
                    item is Remark && nodeAt(row)?.parent?.parent == null -> item.path
                    else -> return null
                }
                val metrics = getFontMetrics(UIUtil.getLabelFont())
                val start = bounds.x + JBUI.scale(6)
                val end = minOf(bounds.x + bounds.width - JBUI.scale(34),
                    start + JBUI.scale(22) + metrics.stringWidth(path.substringAfterLast('/')))
                if (event.y < bounds.y + metrics.height + JBUI.scale(6) && event.x in start..end)
                    pathTooltip(path) else null
            }
        }
    }
    val preferredFocusedComponent: JComponent get() = tree

    private val scroll = JBScrollPane(tree).apply {
        border = JBUI.Borders.empty()
        horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
    }
    private val activeTab = JPanel(BorderLayout()).apply { minimumSize = JBUI.size(0, 80) }
    private val resolvedTab = JPanel(BorderLayout()).apply { minimumSize = JBUI.size(0, 80) }
    private val tabs = StatusTabs(activeTab, resolvedTab)
    private val search = SearchTextField(false).apply { textEditor.accessibleContext.accessibleName = CodeRemarksBundle.message("search.accessible") }
    private val searchHost = JPanel(BorderLayout()).apply {
        border = JBUI.Borders.empty(0, 8, 6, 8); add(search, BorderLayout.CENTER); isVisible = false
    }
    private val splitter = RemarksSplitter(tabs, details,
        if (preferences.isValueSet("io.github.wursta.coderemarks.splitter"))
            preferences.getFloat("io.github.wursta.coderemarks.splitter", .75f) else null).apply {
        addPropertyChangeListener(com.intellij.openapi.ui.Splitter.PROP_PROPORTION) {
            preferences.setValue("io.github.wursta.coderemarks.splitter", proportion, .75f)
        }
    }
    private val toolbar = actionToolbar("CodeRemarks.Toolbar", DefaultActionGroup().apply {
        add(copyAction)
        add(uiAction(CodeRemarksBundle.message("action.resolve.all"), com.intellij.util.IconUtil.toSize(AllIcons.Actions.Checked, JBUI.scale(16), JBUI.scale(16)),
            { items.any { !it.resolved } }) { resolveAll() })
        addSeparator()
        add(object : ToggleAction(CodeRemarksBundle.message("action.group"), CodeRemarksBundle.message("action.group.description"), AllIcons.Actions.GroupByFile), com.intellij.openapi.project.DumbAware {
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
            override fun isSelected(event: AnActionEvent) = grouped
            override fun setSelected(event: AnActionEvent, state: Boolean) {
                grouped = state; preferences.setValue("io.github.wursta.coderemarks.grouped", state, true); refresh()
            }
        })
        add(object : com.intellij.openapi.project.DumbAwareAction(CodeRemarksBundle.message("action.expand"), CodeRemarksBundle.message("action.expand"), AllIcons.Actions.Expandall) {
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
            override fun update(event: AnActionEvent) {
                val collapse = model.groupNodes().any { tree.isExpanded(TreePath(it.path)) }
                event.presentation.isEnabled = grouped && model.groupNodes().isNotEmpty()
                event.presentation.text = if (collapse) CodeRemarksBundle.message("action.collapse") else CodeRemarksBundle.message("action.expand")
                event.presentation.description = event.presentation.text
                event.presentation.icon = if (collapse) AllIcons.Actions.Collapseall else AllIcons.Actions.Expandall
            }
            override fun actionPerformed(event: AnActionEvent) {
                if (grouped && model.groupNodes().isNotEmpty() && details.finishEditing())
                    toggleFileGroups(tree, model, collapsedGroups)
            }
        })
        add(object : com.intellij.openapi.project.DumbAwareAction(CodeRemarksBundle.message("action.search"), CodeRemarksBundle.message("action.search"), AllIcons.Actions.Search), RightAlignedToolbarAction {
            init { registerCustomShortcutSet(PanelShortcut.SEARCH.shortcuts, null) }
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
            override fun update(event: AnActionEvent) { nativeShortcutHint(event.presentation, this) }
            override fun actionPerformed(event: AnActionEvent) { toggleSearch() }
        })
        add(object : com.intellij.openapi.project.DumbAwareAction(CodeRemarksBundle.message("action.clear.resolved"), CodeRemarksBundle.message("action.clear.resolved"), AllIcons.General.Delete), RightAlignedToolbarAction {
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
            private var dangerRgb: Int? = null
            private var dangerIcon: javax.swing.Icon = AllIcons.General.Delete
            override fun update(event: AnActionEvent) {
                val color = com.intellij.util.ui.NamedColorUtil.getErrorForeground()
                if (dangerRgb != color.rgb) {
                    dangerIcon = com.intellij.util.IconUtil.colorize(AllIcons.General.Delete, color)
                    dangerRgb = color.rgb
                }
                event.presentation.icon = dangerIcon
                event.presentation.isEnabled = items.any { it.resolved }
            }
            override fun actionPerformed(event: AnActionEvent) {
                if (items.any { it.resolved }) clearResolved()
            }
        })
    }, this)

    init {
        Disposer.register(this, details)
        minimumSize = JBUI.emptySize()
        tree.isRootVisible = false; tree.showsRootHandles = true; tree.rowHeight = 0
        tree.isEditable = false
        // The single-line preview stays inside the viewport; overflow hints would cover the scrollbar.
        tree.setExpandableItemsEnabled(false)
        tree.scrollsOnExpand = false
        tree.expandsSelectedPaths = false
        tree.selectionModel.selectionMode = TreeSelectionModel.SINGLE_TREE_SELECTION
        tree.cellRenderer = RemarkTreeRenderer()
        tree.accessibleContext.accessibleName = CodeRemarksBundle.message("remarks.accessible")
        tree.toolTipText = ""
        tree.addTreeSelectionListener {
            if (!syncing && !details.select(selected())) restoreSelection()
            tree.repaint()
        }
        tree.addTreeExpansionListener(object : TreeExpansionListener {
            override fun treeExpanded(event: TreeExpansionEvent) { expanded(event, true) }
            override fun treeCollapsed(event: TreeExpansionEvent) { expanded(event, false) }
            private fun expanded(event: TreeExpansionEvent, open: Boolean) {
                if (syncing) return
                val path = ((event.path.lastPathComponent as? DefaultMutableTreeNode)?.userObject as? FileGroup)?.path ?: return
                if (open) collapsedGroups.remove(path) else collapsedGroups.add(path)
                toolbar.updateActionsAsync()
            }
        })
        tree.addMouseMotionListener(object : MouseMotionAdapter() {
            override fun mouseMoved(event: MouseEvent) {
                val previous = hoveredRow
                hoveredRow = rowAt(event.point)
                quickTooltipEvent = event
                // Replace tooltip listeners after this mouse event has finished dispatching.
                SwingUtilities.invokeLater {
                    if (!disposed && quickTooltipEvent === event) updateQuickTooltip(event)
                }
                if (previous != hoveredRow) tree.repaint()
                tree.cursor = if (nodeAt(hoveredRow)?.userObject is Remark && quickBounds(hoveredRow)?.contains(event.point) == true)
                    Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) else Cursor.getDefaultCursor()
            }
        })
        tree.addMouseListener(object : MouseAdapter() {
            override fun mouseExited(event: MouseEvent) { hoveredRow = -1; clearQuickTooltip(); tree.repaint() }
            override fun mousePressed(event: MouseEvent) { clearQuickTooltip(); popup(event) }
            override fun mouseReleased(event: MouseEvent) { popup(event) }
            override fun mouseClicked(event: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(event)) return
                val row = rowAt(event.point)
                val remark = nodeAt(row)?.userObject as? Remark ?: return
                if (quickBounds(row)?.contains(event.point) == true) {
                    if (event.clickCount == 1) toggleResolved(remark)
                    event.consume()
                } else if (event.clickCount == 2 && details.current?.id == remark.id) navigation.open(remark)
            }
        })
        bindRemarkListCommands(tree, ::selected, navigation::open, ::copyRemark,
            details::beginEditing, ::toggleResolved, ::deleteRemark)
        uiAction(CodeRemarksBundle.message("action.search"), shortcuts = PanelShortcut.SEARCH.shortcuts) {
            focusRemarkSearch(searchHost, search.textEditor)
        }.registerCustomShortcutSet(PanelShortcut.SEARCH.shortcuts, this, this)
        RemarkDetailsPanel.bind(tree, KeyStroke.getKeyStroke(KeyEvent.VK_F10, InputEvent.SHIFT_DOWN_MASK), "context") {
            val bounds = tree.selectionPath?.let(tree::getPathBounds)
            showContextMenu(bounds?.x ?: 0, bounds?.y ?: 0)
        }
        activeTab.add(scroll, BorderLayout.CENTER)
        tabs.addChangeListener {
            if (syncing) return@addChangeListener
            if (!details.finishEditing()) {
                syncing = true; tabs.selectedIndex = if (status) 1 else 0; syncing = false
            } else {
                status = tabs.selectedIndex == 1
                activeTab.remove(scroll); resolvedTab.remove(scroll)
                (if (status) resolvedTab else activeTab).add(scroll, BorderLayout.CENTER)
                refresh(); tabs.revalidate()
            }
        }
        search.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(event: DocumentEvent) {
                if (syncing) return
                val next = search.text
                // Leave the document's write lock before a dirty-edit confirmation or text replacement.
                SwingUtilities.invokeLater {
                    if (disposed || next != search.text) return@invokeLater
                    val current = details.current
                    if (current != null && visibleRemarks(listOf(current), status, next).isEmpty() && !details.finishEditing()) {
                        syncing = true; search.text = query; syncing = false
                    } else { query = next; refresh() }
                }
            }
        })
        RemarkDetailsPanel.bind(search.textEditor, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeSearch") { closeSearch() }
        add(JPanel(BorderLayout()).apply {
            add(toolbar.component, BorderLayout.NORTH)
            add(searchHost, BorderLayout.SOUTH)
        }, BorderLayout.NORTH)
        add(splitter, BorderLayout.CENTER)
        project.messageBus.connect(this).apply {
            subscribe(RemarksService.CHANGED, RemarksListener { scheduleRefresh() })
            subscribe(RemarksCopyService.CHANGED, RemarksCopyListener {
                if (!disposed) toolbar.updateActionsAsync()
            })
            subscribe(LafManagerListener.TOPIC, LafManagerListener { details.updateTheme(); tree.repaint(); revalidate() })
        }
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.connect(this).subscribe(
            KeymapManagerListener.TOPIC, object : KeymapManagerListener {
                override fun activeKeymapChanged(keymap: Keymap?) { refreshCopyShortcutHint() }
                override fun shortcutsChanged(keymap: Keymap, actionIds: Collection<String>, fromSettings: Boolean) {
                    if ("CodeRemarks.CopyAllActive" in actionIds) refreshCopyShortcutHint()
                }
            })
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.connect(this).subscribe(
            com.intellij.openapi.editor.colors.EditorColorsManager.TOPIC,
            com.intellij.openapi.editor.colors.EditorColorsListener {
                SwingUtilities.invokeLater {
                    if (!disposed && !project.isDisposed) { details.updateTheme(); revalidate(); repaint() }
                }
            })
        refresh()
    }

    private fun refreshCopyShortcutHint() {
        SwingUtilities.invokeLater { if (!disposed && !project.isDisposed) toolbar.updateActionsAsync() }
    }
    private fun clearQuickTooltip() {
        quickTooltipEvent = null
        quickTooltipTarget = null
        HelpTooltip.dispose(tree)
    }
    private fun updateQuickTooltip(event: MouseEvent) {
        val remark = (nodeAt(hoveredRow)?.userObject as? Remark)
            ?.takeIf { quickBounds(hoveredRow)?.contains(event.point) == true }
        val target = remark?.let { it.id to it.resolved }
        if (target == quickTooltipTarget) return
        clearQuickTooltip()
        if (remark == null) return
        quickTooltipTarget = target
        val tooltip = RowShortcutTooltip()
        tooltip.setTitle { CodeRemarksBundle.message(if (remark.resolved) "action.reopen" else "action.resolve") }
            .setShortcut(com.intellij.openapi.keymap.KeymapUtil.getFirstKeyboardShortcutText(PanelShortcut.RESOLVE.shortcuts))
            .installOn(tree)
        tooltip.showFor(event)
    }

    private fun selected() = (tree.lastSelectedPathComponent as? DefaultMutableTreeNode)?.userObject as? Remark
    private fun nodeAt(row: Int): DefaultMutableTreeNode? = tree.getPathForRow(row)?.lastPathComponent as? DefaultMutableTreeNode
    private fun rowAt(point: Point): Int {
        val row = tree.getClosestRowForLocation(point.x, point.y)
        val bounds = tree.getRowBounds(row) ?: return -1
        return if (point.y in bounds.y until bounds.y + bounds.height) row else -1
    }
    private fun quickBounds(row: Int): Rectangle? {
        val bounds = tree.getRowBounds(row) ?: return null
        val area = tree.visibleRect
        return Rectangle(area.x + area.width - JBUI.scale(34), bounds.y, JBUI.scale(28), bounds.height)
    }
    private fun restoreSelection() {
        syncing = true; tree.selectionPath = model.remarkNode(details.current?.id)?.let { TreePath(it.path) }; syncing = false
    }
    private fun scheduleRefresh() {
        SwingUtilities.invokeLater {
            if (!disposed && !refreshQueued) {
                refreshQueued = true
                SwingUtilities.invokeLater { refreshQueued = false; if (!disposed && !project.isDisposed) refresh() }
            }
        }
    }
    private fun refresh() {
        if (disposed) return
        clearQuickTooltip()
        val oldIds = visibleRowIds()
        val previous = details.current?.id
        val previousGroup = ((tree.lastSelectedPathComponent as? DefaultMutableTreeNode)?.userObject as? FileGroup)?.path
        val position = scroll.viewport.viewPosition
        items = service.snapshot()
        val visible = visibleRemarks(items, status, query)
        syncing = true
        model.sync(visible, grouped)
        model.groupNodes().forEach { node ->
            if ((node.userObject as FileGroup).path !in collapsedGroups) tree.expandPath(TreePath(node.path))
        }
        val id = nextSelectedId(previous, oldIds, visibleRowIds())
        val path = (model.groupNode(previousGroup) ?: model.remarkNode(id))?.let { TreePath(it.path) }
        if (tree.selectionPath != path) tree.selectionPath = path
        tabs.updateCounts(items.count { !it.resolved }, items.count { it.resolved })
        syncing = false
        details.select(selected())
        scroll.viewport.viewPosition = position
        tree.emptyText.clear()
        when {
            query.isNotBlank() -> {
                tree.emptyText.setText(CodeRemarksBundle.message("empty.search"))
                tree.emptyText.appendSecondaryText(CodeRemarksBundle.message("empty.search.reset"), SimpleTextAttributes.LINK_ATTRIBUTES) { search.text = "" }
            }
            status -> tree.emptyText.setText(CodeRemarksBundle.message("empty.resolved"))
            else -> {
                tree.emptyText.setText(CodeRemarksBundle.message("empty.active"))
                tree.emptyText.appendSecondaryText(CodeRemarksBundle.message("empty.hint"), SimpleTextAttributes.GRAYED_ATTRIBUTES, null)
            }
        }
        toolbar.updateActionsAsync(); tree.repaint()
    }
    private fun visibleRowIds(): List<String> = (0 until tree.rowCount).mapNotNull { (nodeAt(it)?.userObject as? Remark)?.id }
    private fun toggleSearch() {
        if (searchHost.isVisible) closeSearch() else focusRemarkSearch(searchHost, search.textEditor)
    }
    private fun closeSearch() {
        syncing = true; search.text = ""; query = ""; syncing = false
        searchHost.isVisible = false; refresh(); revalidate(); tree.requestFocusInWindow()
    }
    private fun toggleResolved(remark: Remark) {
        if (details.current?.id == remark.id && !details.finishEditing()) return
        service.resolve(remark.id, !remark.resolved)
    }
    private fun deleteRemark(remark: Remark) {
        if (details.current?.id == remark.id && !details.finishEditing()) return
        if (Messages.showYesNoDialog(project, CodeRemarksBundle.message("remark.delete.confirm", remark.location()), "Code Remarks", Messages.getQuestionIcon()) == Messages.YES)
            service.remove(remark.id)
    }
    private fun resolveAll() {
        if (!details.finishEditing()) return
        val count = items.count { !it.resolved }
        if (count > 0 && Messages.showYesNoDialog(project,
            CodeRemarksBundle.message("remarks.resolve.confirm", count.toString()), "Code Remarks", Messages.getQuestionIcon()) == Messages.YES) service.resolveAll()
    }
    private fun clearResolved() {
        if (!details.finishEditing()) return
        val count = items.count { it.resolved }
        if (count > 0 && Messages.showYesNoDialog(project, CodeRemarksBundle.message("remarks.clear.confirm", count.toString()), "Code Remarks", Messages.getQuestionIcon()) == Messages.YES)
            service.clearResolved()
    }
    private fun copyRemark(remark: Remark) = copyRemarks(listOf(remark.copy(resolved = false)), "")
    private fun copyCode(code: String) { CopyPasteManager.getInstance().setContents(StringSelection(code)); copied() }
    private fun copied() { com.intellij.openapi.wm.StatusBar.Info.set(CodeRemarksBundle.message("copy.done"), project) }
    private fun copyRemarks(snapshot: List<Remark>, introduction: String = io.github.wursta.coderemarks.RemarksSettings.get().introduction) {
        if (snapshot.none { !it.resolved }) return
        val includeCodeSnippets = io.github.wursta.coderemarks.RemarksSettings.get().includeCodeSnippets
        copying = true; toolbar.updateActionsAsync()
        object : Task.Backgroundable(project, CodeRemarksBundle.message("copy.task"), true) {
            private var message = ""
            override fun run(indicator: ProgressIndicator) { message = MarkdownExporter.export(snapshot, introduction, includeCodeSnippets) }
            override fun onSuccess() {
                if (!disposed && !project.isDisposed && message.isNotEmpty()) {
                    CopyPasteManager.getInstance().setContents(StringSelection(message)); copied()
                }
            }
            override fun onThrowable(error: Throwable) {
                if (!disposed) Messages.showErrorDialog(project, error.message ?: CodeRemarksBundle.message("error.copy"), "Code Remarks")
            }
            override fun onFinished() { copying = false; if (!disposed) toolbar.updateActionsAsync() }
        }.queue()
    }
    private fun popup(event: MouseEvent) {
        if (!event.isPopupTrigger) return
        val row = rowAt(event.point)
        if (nodeAt(row)?.userObject !is Remark) return
        tree.selectionPath = tree.getPathForRow(row)
        if (selected()?.id == details.current?.id) showContextMenu(event.x, event.y)
    }
    private fun showContextMenu(x: Int, y: Int) {
        val group = DefaultActionGroup().apply {
            add(uiAction(CodeRemarksBundle.message("action.navigate"), AllIcons.Actions.EditSource, { selected() != null }, shortcuts = PanelShortcut.NAVIGATE.shortcuts) { selected()?.let(navigation::open) })
            add(uiAction(CodeRemarksBundle.message("action.copy"), AllIcons.Actions.Copy, { selected() != null }, shortcuts = PanelShortcut.COPY.shortcuts) { selected()?.let(::copyRemark) })
            add(uiAction(CodeRemarksBundle.message("action.edit"), AllIcons.Actions.Edit, { selected() != null }, shortcuts = PanelShortcut.EDIT.shortcuts) { details.beginEditing() })
            add(uiAction(if (selected()?.resolved == true) CodeRemarksBundle.message("action.reopen") else CodeRemarksBundle.message("action.resolve"), AllIcons.Actions.Checked,
                { selected() != null }, shortcuts = PanelShortcut.RESOLVE.shortcuts) { selected()?.let(::toggleResolved) })
            addSeparator()
            add(uiAction(CodeRemarksBundle.message("action.delete"), AllIcons.General.Remove, { selected() != null }, shortcuts = PanelShortcut.DELETE.shortcuts) { selected()?.let(::deleteRemark) })
        }
        ActionManager.getInstance().createActionPopupMenu("CodeRemarks.Context", group).component.show(tree, x, y)
    }
    override fun dispose() {
        disposed = true
        clearQuickTooltip()
        splitter.dispose()
    }
}
