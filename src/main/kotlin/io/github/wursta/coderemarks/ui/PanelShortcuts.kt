package io.github.wursta.coderemarks.ui

import com.intellij.ide.HelpTooltip
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.CustomShortcutSet
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.ShortcutSet
import com.intellij.openapi.actionSystem.impl.ActionButton
import com.intellij.openapi.keymap.KeymapManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.util.SystemInfo
import io.github.wursta.coderemarks.Remark
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.KeyStroke

internal enum class PanelShortcut(val key: KeyStroke) {
    NAVIGATE(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)),
    RESOLVE(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0)),
    EDIT(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0)),
    DELETE(KeyStroke.getKeyStroke(if (SystemInfo.isMac) KeyEvent.VK_BACK_SPACE else KeyEvent.VK_DELETE, 0)),
    COPY(menuKey(KeyEvent.VK_C)),
    SEARCH(menuKey(KeyEvent.VK_F));

    val shortcuts: ShortcutSet = CustomShortcutSet(key)
}

private fun menuKey(keyCode: Int): KeyStroke = KeyStroke.getKeyStroke(keyCode,
    if (SystemInfo.isMac) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK)

internal fun activeShortcuts(actionId: String): ShortcutSet = ShortcutSet {
    KeymapManager.getInstance().activeKeymap.getShortcuts(actionId)
}

internal fun nativeShortcutHint(presentation: Presentation, action: AnAction) {
    presentation.putClientProperty(ActionButton.CUSTOM_HELP_TOOLTIP, HelpTooltip()
        .setTitle { presentation.description ?: presentation.text }
        .setShortcut(KeymapUtil.getFirstKeyboardShortcutText(action.shortcutSet)))
}

internal fun bindRemarkListCommands(tree: JComponent, selected: () -> Remark?, navigate: (Remark) -> Unit,
    copy: (Remark) -> Unit, edit: () -> Unit, resolve: (Remark) -> Unit, delete: (Remark) -> Unit) {
    val commands = mapOf<PanelShortcut, (Remark) -> Unit>(
        PanelShortcut.NAVIGATE to navigate,
        PanelShortcut.COPY to copy,
        PanelShortcut.EDIT to { edit() },
        PanelShortcut.RESOLVE to resolve,
        PanelShortcut.DELETE to delete,
    )
    commands.forEach { (shortcut, run) ->
        RemarkDetailsPanel.bind(tree, shortcut.key, "CodeRemarks.${shortcut.name}") { selected()?.let(run) }
    }
}

internal fun focusRemarkSearch(host: JComponent, field: JComponent) {
    host.isVisible = true
    host.parent?.revalidate()
    field.requestFocusInWindow()
}

/** Starts a native tooltip when a renderer hit target is entered inside an already hovered tree. */
internal class RowShortcutTooltip : HelpTooltip() {
    fun showFor(event: MouseEvent) { myMouseListener.mouseMoved(event) }
}
