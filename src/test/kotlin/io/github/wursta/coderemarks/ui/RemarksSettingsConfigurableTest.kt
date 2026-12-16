package io.github.wursta.coderemarks.ui

import com.intellij.core.CoreApplicationEnvironment
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextArea
import io.github.wursta.coderemarks.RemarksSettings
import io.github.wursta.coderemarks.RemarksSettingsState
import org.junit.Assert.*
import org.junit.Test
import java.awt.Component
import java.awt.Container
import javax.swing.SwingUtilities

class RemarksSettingsConfigurableTest {
    private fun descendants(component: Component): List<Component> = listOf(component) +
        if (component is Container) component.components.flatMap(::descendants) else emptyList()

    @Test fun `checkbox edits apply reset and cancel independently of introduction`() {
        val disposable = Disposer.newDisposable()
        try {
            CoreApplicationEnvironment(disposable)
            SwingUtilities.invokeAndWait {
                val settings = RemarksSettings()
                settings.loadState(RemarksSettingsState().also { it.introduction = "Saved introduction" })
                val configurable = RemarksSettingsConfigurable { settings }
                val components = descendants(configurable.createComponent())
                val checkbox = components.filterIsInstance<JBCheckBox>().single()
                val introduction = components.filterIsInstance<JBTextArea>().single()
                assertTrue(checkbox.isSelected)
                assertFalse(configurable.isModified)
                checkbox.isSelected = false
                assertTrue(configurable.isModified)
                assertTrue(settings.includeCodeSnippets)
                configurable.reset()
                assertTrue(checkbox.isSelected)
                assertFalse(configurable.isModified)
                checkbox.isSelected = false
                configurable.apply()
                assertFalse(settings.includeCodeSnippets)
                assertEquals("Saved introduction", settings.state.introduction)
                assertFalse(configurable.isModified)
                components.filterIsInstance<ActionLink>().single().doClick()
                assertEquals(RemarksSettings.DEFAULT_INTRODUCTION, introduction.text)
                assertFalse(checkbox.isSelected)
                assertEquals("Saved introduction", settings.introduction)
                configurable.reset()
                checkbox.isSelected = true
                introduction.text = "Unapplied edit"
                configurable.disposeUIResources()
                assertFalse(settings.includeCodeSnippets)
                assertEquals("Saved introduction", settings.introduction)
            }
        } finally {
            Disposer.dispose(disposable)
        }
    }
}
