package io.github.wursta.coderemarks

import java.nio.file.Path
import java.util.UUID

enum class RemarkSource { EDITOR, DIFF_NEW, DIFF_OLD }

data class Remark(
    var id: String = UUID.randomUUID().toString(),
    var path: String = "",
    var startLine: Int = 1,
    var endLine: Int = 1,
    var codeSnapshot: String = "",
    var source: RemarkSource = RemarkSource.EDITOR,
    var text: String = "",
    var resolved: Boolean = false,
    var anchorVersion: Int = 0,
    var startColumn: Int? = null,
    var endColumn: Int? = null,
    var exclusiveEndLine: Int? = null,
) {
    fun location(): String = "$path:$startLine–$endLine" +
        if (source == RemarkSource.DIFF_OLD) CodeRemarksBundle.message("version.old.suffix") else ""
}

data class RemarkContext(
    val path: String,
    val startLine: Int,
    val endLine: Int,
    val code: String,
    val source: RemarkSource,
    val anchorVersion: Int = 0,
    val startColumn: Int? = null,
    val endColumn: Int? = null,
    val exclusiveEndLine: Int? = null,
) {
    fun remark(text: String) = Remark(
        path = path, startLine = startLine, endLine = endLine,
        codeSnapshot = code, source = source, text = text.trim(),
        anchorVersion = anchorVersion, startColumn = startColumn, endColumn = endColumn,
        exclusiveEndLine = exclusiveEndLine,
    )
}

class RemarksState {
    var remarks: MutableList<Remark> = mutableListOf()

    fun add(remark: Remark) {
        require(remark.text.isNotBlank()) { CodeRemarksBundle.message("error.remark.empty") }
        require(remark.path.isNotBlank() && remark.startLine > 0 && remark.endLine >= remark.startLine)
        require(remark.hasValidAnchor())
        require(remarks.none { it.id == remark.id })
        remarks.add(remark.copy())
    }

    fun edit(id: String, text: String) {
        require(text.isNotBlank()) { CodeRemarksBundle.message("error.remark.empty") }
        remarks.find { it.id == id }?.text = text.trim()
    }

    fun resolve(id: String, resolved: Boolean) { remarks.find { it.id == id }?.resolved = resolved }
    fun remove(id: String) { remarks.removeAll { it.id == id } }
    fun resolveAll() { remarks.forEach { it.resolved = true } }
    fun clearResolved() { remarks.removeAll { it.resolved } }
    fun snapshot() = remarks.map { it.copy() }
}

fun projectRelativePath(root: String, file: String): String? {
    val base = Path.of(root).toAbsolutePath().normalize()
    val target = Path.of(file).toAbsolutePath().normalize()
    if (target == base || !target.startsWith(base)) return null
    return base.relativize(target).toString().replace('\\', '/')
}

// Selection end is exclusive: an end at the next line's start excludes that line.
fun selectedLines(start: Int, end: Int, lineAt: (Int) -> Int): IntRange =
    lineAt(start)..lineAt(if (end > start) end - 1 else start)

data class DiffLines(val old: Int, val new: Int)
data class MappedLines(val old: Boolean, val lines: IntRange)

fun mapUnifiedLines(lines: IntRange, map: (Int) -> DiffLines): MappedLines {
    var oldStart = -1
    var newStart = -1
    var oldValid = true
    var newValid = true
    for (line in lines) {
        val mapped = map(line)
        if (line == lines.first) { oldStart = mapped.old; newStart = mapped.new }
        val offset = line - lines.first
        oldValid = oldValid && mapped.old >= 0 && mapped.old == oldStart + offset
        newValid = newValid && mapped.new >= 0 && mapped.new == newStart + offset
    }
    require(oldValid || newValid) { CodeRemarksBundle.message("error.selection.mixed") }
    val start = if (newValid) newStart else oldStart
    return MappedLines(!newValid, start..start + (lines.last - lines.first))
}
