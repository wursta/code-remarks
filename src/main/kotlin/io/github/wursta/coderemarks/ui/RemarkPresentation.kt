package io.github.wursta.coderemarks.ui

import com.intellij.openapi.util.text.StringUtil
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import io.github.wursta.coderemarks.CodeRemarksBundle
import io.github.wursta.coderemarks.Remark
import io.github.wursta.coderemarks.RemarkSource
import javax.swing.JLabel

internal fun detailsLocation(remark: Remark): String = buildString {
    remark.path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() }?.let { append("$it · ") }
    append(lineLabel(remark))
    if (remark.source == RemarkSource.DIFF_OLD) append(CodeRemarksBundle.message("version.old.inline"))
}

internal fun pathTooltip(path: String): String {
    val metrics = JLabel().getFontMetrics(UIUtil.getLabelFont())
    val lines = mutableListOf<String>()
    var line = ""
    path.codePoints().forEach { point ->
        val next = String(Character.toChars(point))
        if (line.isNotEmpty() && metrics.stringWidth(line + next) > JBUI.scale(360)) {
            lines.add(line); line = ""
        }
        line += next
    }
    lines.add(line)
    return lines.joinToString("<br>", "<html>", "</html>") { StringUtil.escapeXmlEntities(it) }
}

internal fun snapshotLineNumbers(remark: Remark): String =
    remark.codeSnapshot.lines().indices.joinToString("\n") {
        val line = remark.startLine + it
        if (remark.anchorVersion == 1 && line > remark.endLine) "" else line.toString()
    }
