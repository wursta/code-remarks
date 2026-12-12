package io.github.wursta.coderemarks.ui

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import io.github.wursta.coderemarks.CodeRemarksBundle
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.AbstractAction
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.KeyStroke

class RemarkDialog(project: Project, location: String, initial: String = "") :
    DialogWrapper(project, true, IdeModalityType.MODELESS) {
    private val input = JBTextArea(initial, 6, 55).apply {
        lineWrap = true
        wrapStyleWord = true
        accessibleContext.accessibleName = CodeRemarksBundle.message("remark.text")
    }
    private val locationLabel = JBLabel(location)
    val comment: String get() = input.text.trim()

    init {
        title = CodeRemarksBundle.message("remark.dialog.title")
        setOKButtonText(CodeRemarksBundle.message("action.save"))
        setCancelButtonText(CodeRemarksBundle.message("action.cancel"))
        init()
        for (modifier in listOf(InputEvent.CTRL_DOWN_MASK, InputEvent.META_DOWN_MASK)) {
            input.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, modifier), "saveRemark")
        }
        input.actionMap.put("saveRemark", object : AbstractAction() {
            override fun actionPerformed(event: ActionEvent) { doOKAction() }
        })
    }

    override fun createCenterPanel() = JPanel(BorderLayout(0, 8)).apply {
        add(locationLabel, BorderLayout.NORTH)
        add(JBScrollPane(input).apply { preferredSize = Dimension(540, 160) }, BorderLayout.CENTER)
    }

    override fun getPreferredFocusedComponent(): JComponent = input
    override fun doValidate(): ValidationInfo? =
        if (comment.isBlank()) ValidationInfo(CodeRemarksBundle.message("error.remark.required"), input) else null
}
