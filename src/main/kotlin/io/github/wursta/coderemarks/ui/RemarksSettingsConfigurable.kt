package io.github.wursta.coderemarks.ui

import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.RemarksSettings
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

class RemarksSettingsConfigurable : SearchableConfigurable {
    private var introduction: JBTextArea? = null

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
        val form = FormBuilder.createFormBuilder()
            .addLabeledComponent(CodeRemarksBundle.message("settings.introduction"), JBScrollPane(field), true)
            .addTooltip(CodeRemarksBundle.message("settings.introduction.help"))
            .addComponent(ActionLink(CodeRemarksBundle.message("settings.restore")) { field.text = RemarksSettings.DEFAULT_INTRODUCTION })
            .panel
        reset()
        return JPanel(BorderLayout()).apply { add(form, BorderLayout.NORTH) }
    }

    override fun isModified() = introduction?.let { it.text != RemarksSettings.get().introduction } ?: false
    override fun apply() { introduction?.let { RemarksSettings.get().introduction = it.text } }
    override fun reset() { introduction?.text = RemarksSettings.get().introduction }
    override fun disposeUIResources() { introduction = null }
}
