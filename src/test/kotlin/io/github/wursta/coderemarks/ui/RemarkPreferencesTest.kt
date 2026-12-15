package io.github.wursta.coderemarks.ui

import org.junit.Assert.*
import org.junit.Test

class RemarkPreferencesTest {
    private fun migrate(values: MutableMap<String, String>) =
        migrateRemarkPreferences(values::get, { key, value -> values[key] = value }, { values.remove(it) })

    @Test fun `preserves legacy values and removes old keys`() {
        val values = mutableMapOf("pro.msazonov.codeRemarks.grouped" to "false",
            "pro.msazonov.codeRemarks.splitter" to "0.55")
        migrate(values)
        assertEquals(mapOf("io.github.wursta.coderemarks.grouped" to "false",
            "io.github.wursta.coderemarks.splitter" to "0.55"), values)
    }

    @Test fun `new preferences win including explicit defaults`() {
        val values = mutableMapOf("pro.msazonov.codeRemarks.grouped" to "false",
            "io.github.wursta.coderemarks.grouped" to "true",
            "pro.msazonov.codeRemarks.splitter" to "0.55",
            "io.github.wursta.coderemarks.splitter" to "0.75")
        migrate(values)
        assertEquals(mapOf("io.github.wursta.coderemarks.grouped" to "true",
            "io.github.wursta.coderemarks.splitter" to "0.75"), values)
        // PropertiesComponent may remove keys when the user resets to the default.
        values.clear()
        migrate(values)
        assertTrue(values.isEmpty())
    }

    @Test fun `missing preferences leave defaults untouched`() {
        val values = mutableMapOf<String, String>()
        migrate(values)
        assertTrue(values.isEmpty())
    }
}
