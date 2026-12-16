package io.github.wursta.coderemarks

/** Owns one bulk-copy request independently of any tool window. */
internal class ActiveRemarksCopy {
    private var current: Request? = null
    @get:Synchronized val isCopying: Boolean get() = current != null

    class Request(private val remarks: List<Remark>, private val introduction: String,
        private val includeCodeSnippets: Boolean) {
        fun export(): String = MarkdownExporter.export(remarks, introduction, includeCodeSnippets)
    }

    @Synchronized fun begin(snapshot: List<Remark>, introduction: String, includeCodeSnippets: Boolean = true): Request? {
        if (current != null) return null
        val active = snapshot.filterNot { it.resolved }.map { it.copy() }
        if (active.isEmpty()) return null
        return Request(active, introduction, includeCodeSnippets).also { current = it }
    }

    @Synchronized fun finish(request: Request) {
        if (current === request) current = null
    }
}
