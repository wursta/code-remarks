package io.github.wursta.coderemarks

object MarkdownExporter {
    private fun codeLanguage(path: String): String = when (val extension = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()) {
        "php", "phtml" -> "php"
        "yml", "yaml" -> "yaml"
        "js", "mjs", "cjs", "jsx" -> "javascript"
        "ts", "mts", "cts", "tsx" -> "typescript"
        "htm", "html" -> "html"
        "kt", "kts" -> "kotlin"
        "py" -> "python"
        "sh", "bash", "zsh" -> "bash"
        "rs" -> "rust"
        "md", "markdown" -> "markdown"
        "json", "xml", "css", "scss", "less", "sql", "java", "go", "toml", "ini" -> extension
        else -> ""
    }

    fun export(remarks: List<Remark>, introduction: String = RemarksSettings.DEFAULT_INTRODUCTION,
        includeCodeSnippets: Boolean = true): String {
        val active = remarks.filterNot { it.resolved }
        if (active.isEmpty()) return ""
        return buildString {
            if (introduction.isNotBlank()) append(introduction.trim()).append("\n\n")
            active.forEachIndexed { index, remark ->
                append("${index + 1}. ${remark.copiedLocation()}\n")
                remark.text.lines().forEach { append("   $it\n") }
                append('\n')
                if (includeCodeSnippets) {
                    val longest = Regex("`+").findAll(remark.codeSnapshot).maxOfOrNull { it.value.length } ?: 0
                    val fence = "`".repeat(maxOf(3, longest + 1))
                    append("   $fence${codeLanguage(remark.path)}\n")
                    remark.codeSnapshot.lines().forEach { append("   $it\n") }
                    append("   $fence\n\n")
                }
            }
        }.trimEnd() + "\n"
    }
}
