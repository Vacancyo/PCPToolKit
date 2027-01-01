package com.pcptoolkit.app.feature.sandbox

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SandboxFileOrderingTest {
    private fun entry(name: String, directory: Boolean = false, size: Long = 0) =
        SandboxFileEntry(name, name, directory, size, 0)

    @Test
    fun listOrderingAndBookmarksMatchPreviousStableSort() {
        val original = listOf(
            entry("z.txt"), entry("b", true), entry("a.TXT"), entry("A.txt"),
            entry("A", true), entry("a", true), entry("İ.JSON"), entry("ß.txt"),
            entry("z", true), entry("B.TXT")
        )
        val sorted = original.toMutableList()
        val previous = compareByDescending<SandboxFileEntry> { it.isDirectory }
            .thenBy { it.name.lowercase(Locale.ROOT) }
        sortSandboxEntries(sorted)
        assertEquals(original.sortedWith(previous), sorted)
        for (marked in listOf(emptySet(), setOf("a.TXT", "b", "z.txt"), setOf("missing"), original.map { it.relativePath }.toSet())) {
            val expected = sorted.sortedWith(compareByDescending<SandboxFileEntry> { it.relativePath in marked }
                .then(previous))
            assertEquals(expected, prioritizeBookmarkedEntries(sorted, marked))
        }
        assertSame(sorted, prioritizeBookmarkedEntries(sorted, emptySet()))
    }

    @Test
    fun textEditingChecksStillRespectExtensionTypeAndSize() {
        assertTrue(entry("SAVE.JSON", size = 2L * 1024 * 1024).isEditableText)
        assertFalse(entry("SAVE.JSON", size = 2L * 1024 * 1024 + 1).isEditableText)
        assertFalse(entry("SAVE.JSON", directory = true).isEditableText)
        assertFalse(entry("SAVE.bin").isEditableText)
        assertFalse(entry("json").isEditableText)
    }
}
