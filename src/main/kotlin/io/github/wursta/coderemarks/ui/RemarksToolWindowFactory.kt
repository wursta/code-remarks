package io.github.wursta.coderemarks.ui

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import io.github.wursta.coderemarks.CodeRemarksBundle

// Inherit JVM default methods directly instead of generating legacy delegation bridges.
@JvmDefaultWithoutCompatibility
class RemarksToolWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        toolWindow.setAdditionalGearActions(com.intellij.openapi.actionSystem.DefaultActionGroup(
            uiAction(CodeRemarksBundle.message("settings.open"), com.intellij.icons.AllIcons.General.Settings) {
                com.intellij.openapi.options.ShowSettingsUtil.getInstance()
                    .showSettingsDialog(project, RemarksSettingsConfigurable::class.java)
            }
        ))
        val panel = RemarksPanel(project)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        content.setPreferredFocusableComponent(panel.preferredFocusedComponent)
        content.setDisposer(panel)
        toolWindow.contentManager.addContent(content)
    }
}
