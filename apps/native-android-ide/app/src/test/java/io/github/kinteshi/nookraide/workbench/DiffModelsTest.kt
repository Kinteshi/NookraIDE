package io.github.kinteshi.nookraide.workbench

import org.junit.Assert.assertEquals
import org.junit.Test

class DiffModelsTest {
    @Test
    fun findsAnInsertionAfterTheCommonPrefix() {
        assertEquals(5..4 to (5..5), changedSpans("b = 2", "b = 20"))
    }

    @Test
    fun findsAndResolvesConflicts() {
        val text = listOf(
            "start", "<<<<<<< HEAD", "ours", "||||||| base", "old", "=======", "theirs", "more", ">>>>>>> feature", "end",
        ).joinToString("\n")
        val conflict = findConflicts(text).single()
        assertEquals(MergeConflict(1, 3, 5, 8, "HEAD", "feature"), conflict)
        assertEquals(listOf("ours"), conflictResolution(text, conflict, ConflictChoice.Current))
        assertEquals(listOf("theirs", "more"), conflictResolution(text, conflict, ConflictChoice.Incoming))
        assertEquals(listOf("ours", "theirs", "more"), conflictResolution(text, conflict, ConflictChoice.Both))
        assertEquals(emptyList<MergeConflict>(), findConflicts("no\n=======\nconflict"))
    }
}
