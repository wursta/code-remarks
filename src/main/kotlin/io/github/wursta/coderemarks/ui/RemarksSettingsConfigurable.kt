package io.github.wursta.coderemarks.ui

import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.RemarksSettings
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

class RemarksSettingsConfigurable(private val getSettings: () -> RemarksSettings = RemarksSettings::get) : SearchableConfigurable {
    private var introduction: JBTextArea? = null
    private var includeCodeSnippets: JBCheckBox? = null

    override fun getId() = "io.github.wursta.coderemarks.settings"
    override fun getDisplayName() = "Code Remarks"
    override fun getPreferredFocusedComponent(): JComponent? = introduction

    override fun createComponent(): JComponent {
        val field = JBTextArea(6, 50).apply {
            font = com.intellij.util.ui.UIUtil.getLabelFont()
            lineWrap = true
            wrapStyleWord = true
            border = JBUI.Borders.empty(6)
            accessibleContext.accessibleName = CodeRemarksBundle.message("settings.introduction")
        }
        introduction = field
        val checkbox = JBCheckBox(CodeRemarksBundle.message("settings.include.code.snippets"))
        includeCodeSnippets = checkbox
        val form = FormBuilder.createFormBuilder()
            .addComponent(checkbox)
            .addLabeledComponent(CodeRemarksBundle.message("settings.introduction"), JBScrollPane(field), true)
            .addTooltip(CodeRemarksBundle.message("settings.introduction.help"))
            .addComponent(ActionLink(CodeRemarksBundle.message("settings.restore")) { field.text = RemarksSettings.DEFAULT_INTRODUCTION })
            .panel
        reset()
        return JPanel(BorderLayout()).apply { add(form, BorderLayout.NORTH) }
    }

    override fun isModified(): Boolean {
        val settings = getSettings()
        return introduction?.let { it.text != settings.introduction } == true ||
            includeCodeSnippets?.let { it.isSelected != settings.includeCodeSnippets } == true
    }

    override fun apply() {
        val settings = getSettings()
        introduction?.let { if (it.text != settings.introduction) settings.introduction = it.text }
        includeCodeSnippets?.let { settings.includeCodeSnippets = it.isSelected }
    }

    override fun reset() {
        val settings = getSettings()
        introduction?.text = settings.introduction
        includeCodeSnippets?.isSelected = settings.includeCodeSnippets
    }

    override fun disposeUIResources() {
        introduction = null
        includeCodeSnippets = null
    }
}
