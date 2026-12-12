package io.github.wursta.coderemarks.ui

internal fun migrateRemarkPreferences(
    read: (String) -> String?,
    write: (String, String) -> Unit,
    remove: (String) -> Unit,
) {
    for (suffix in listOf("grouped", "splitter")) {
        // Legacy keys are read only to preserve preferences from pre-publication builds.
        val oldKey = "pro.msazonov.codeRemarks.$suffix"
        val newKey = "io.github.wursta.coderemarks.$suffix"
        val oldValue = read(oldKey) ?: continue
        if (read(newKey) == null) write(newKey, oldValue)
        remove(oldKey)
    }
}
