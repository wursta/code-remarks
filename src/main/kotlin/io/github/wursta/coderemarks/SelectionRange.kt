package io.github.wursta.coderemarks

/** Document coordinates use normalized LF separators and UTF-16 code units, never visual columns. */
class RangeText(val text: String) {
    private val starts = buildList {
        add(0)
        text.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
    }
    val lineCount: Int get() = starts.size
    fun start(line: Int): Int = starts[line]
    fun end(line: Int): Int = if (line + 1 < lineCount) starts[line + 1] - 1 else text.length
    fun lineAt(offset: Int): Int {
        require(offset in 0..text.length)
        val index = starts.binarySearch(offset)
        return if (index >= 0) index else -index - 2
    }
    fun boundary(line: Int, column: Int): Int? {
        if (line !in 1..lineCount || column < 1) return null
        if (column > end(line - 1) - start(line - 1) + 1) return null
        return start(line - 1) + column - 1
    }
}

/** Half-open document offsets: [start] is inclusive and [end] is exclusive. */
data class SavedRange(val start: Int, val end: Int)

/** Drop whitespace-only selected boundary rows, keeping whitespace inside retained rows intact. */
fun trimSelectionBoundaryLines(text: String, offsets: SavedRange): SavedRange {
    var start = minOf(offsets.start, offsets.end)
    var end = maxOf(offsets.start, offsets.end)
    require(start >= 0 && end <= text.length)
    // A caret or an entirely blank selection still needs a representable target.
    if ((start until end).none { text[it] != ' ' && text[it] != '\t' && text[it] != '\n' }) {
        return SavedRange(start, end)
    }
    val document = RangeText(text)
    val lines = selectedLines(start, end, document::lineAt)
    var first = lines.first
    var last = lines.last
    while (first < last && (start until document.end(first)).all { text[it] == ' ' || text[it] == '\t' }) {
        first++
        start = document.start(first)
    }
    while (last > first && (document.start(last) until minOf(end, document.end(last))).all { text[it] == ' ' || text[it] == '\t' }) {
        last--
        end = document.end(last)
    }
    return SavedRange(start, end)
}

/** Map only verified affected lines; the next display line may belong to another revision. */
fun mapUnifiedSelection(displayText: String, sourceText: String, offsets: SavedRange,
    mapped: MappedLines): SavedRange {
    val display = RangeText(displayText)
    val source = RangeText(sourceText)
    val lines = selectedLines(offsets.start, offsets.end, display::lineAt)
    require(mapped.lines.first >= 0 && mapped.lines.last < source.lineCount) {
        CodeRemarksBundle.message("error.lines.unavailable") }
    val startColumn = offsets.start - display.start(lines.first) + 1
    val start = source.boundary(mapped.lines.first + 1, startColumn)
    val end = if (offsets.end > display.end(lines.last)) {
        if (mapped.lines.last + 1 < source.lineCount) source.start(mapped.lines.last + 1) else null
    } else source.boundary(mapped.lines.last + 1, offsets.end - display.start(lines.last) + 1)
    require(start != null && end != null && start <= end) { CodeRemarksBundle.message("error.lines.unavailable") }
    // Unified editors contain source text without gutter markers. Refuse stale or synthetic boundaries.
    require(displayText.substring(offsets.start, offsets.end) == sourceText.substring(start, end)) {
        CodeRemarksBundle.message("error.selection.mixed") }
    return SavedRange(start, end)
}

fun Remark.hasValidAnchor(): Boolean {
    if (startLine < 1 || endLine < startLine || anchorVersion !in 0..1) return false
    val columns = listOf(startColumn, endColumn, exclusiveEndLine)
    if (columns.all { it == null }) return true
    if (anchorVersion != 1 || columns.any { it == null }) return false
    val first = startColumn!!
    val last = endColumn!!
    val endpoint = exclusiveEndLine!!
    return first > 0 && last > 0 && endpoint >= startLine &&
        (endpoint > startLine || last > first) &&
        endLine == (if (last == 1 && endpoint > startLine) endpoint - 1 else endpoint)
}

fun normalizeSelection(path: String, text: String, firstOffset: Int, secondOffset: Int,
    source: RemarkSource): RemarkContext {
    val document = RangeText(text)
    val (start, end) = trimSelectionBoundaryLines(text, SavedRange(firstOffset, secondOffset))
    val lines = selectedLines(start, end, document::lineAt)
    val prefix = text.substring(document.start(lines.first), start)
    val suffix = if (end > document.end(lines.last)) "" else text.substring(end, document.end(lines.last))
    val whole = start == end || (prefix.all { it == ' ' || it == '\t' } && suffix.all { it == ' ' || it == '\t' })
    return if (whole) RemarkContext(path, lines.first + 1, lines.last + 1,
        text.substring(document.start(lines.first), document.end(lines.last)), source, anchorVersion = 1)
    else RemarkContext(path, lines.first + 1, lines.last + 1, text.substring(start, end), source,
        anchorVersion = 1, startColumn = start - document.start(lines.first) + 1,
        endColumn = end - document.start(document.lineAt(end)) + 1, exclusiveEndLine = document.lineAt(end) + 1)
}

fun resolveSavedRange(remark: Remark, text: String): SavedRange? {
    val document = RangeText(text)
    if (remark.anchorVersion == 0) {
        val first = (remark.startLine - 1).coerceIn(0, document.lineCount - 1)
        val last = (remark.endLine - 1).coerceIn(first, document.lineCount - 1)
        return SavedRange(document.start(first), document.end(last))
    }
    if (!remark.hasValidAnchor() || remark.endLine > document.lineCount) return null
    if (remark.startColumn == null) return SavedRange(document.start(remark.startLine - 1), document.end(remark.endLine - 1))
    val start = document.boundary(remark.startLine, remark.startColumn!!) ?: return null
    val end = document.boundary(remark.exclusiveEndLine!!, remark.endColumn!!) ?: return null
    return SavedRange(start, end).takeIf { start < end }
}

fun Remark.copiedLocation(): String = buildString {
    append(path).append("#L").append(startLine)
    if (startColumn != null) {
        append('C').append(startColumn).append("-L").append(exclusiveEndLine).append('C').append(endColumn)
    } else if (endLine != startLine) append("-L").append(endLine)
    if (source == RemarkSource.DIFF_OLD) append(CodeRemarksBundle.message("version.old.suffix"))
}
