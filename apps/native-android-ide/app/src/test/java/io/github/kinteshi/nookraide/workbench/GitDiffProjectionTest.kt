package io.github.kinteshi.nookraide.workbench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitDiffProjectionTest {
    private val file = "diff --git a/file b/file\n--- a/file\n+++ b/file\n"

    @Test
    fun anchorsOneSidedChangesWithoutLosingOriginalHunkOrder() {
        val first = "@@ -2 +1,0 @@\n-repeat\n"
        val second = "@@ -10,0 +10,2 @@\n+repeat\n+new\n"
        val patch = file + first + second
        val projection = requireNotNull(projectGitDiff(patch))
        val (one, two) = projection.hunks
        assertEquals("repeat", projection.original.split('\n')[one.originalChangeLine])
        assertEquals("", projection.modified.split('\n')[one.modifiedChangeLine])
        assertTrue(one.modifiedChangeLine < two.modifiedHeaderLine)
        assertEquals("", projection.original.split('\n')[two.originalChangeLine])
        assertEquals("repeat", projection.modified.split('\n')[two.modifiedChangeLine])
        assertEquals(file + second, singleHunkPatch(patch, projection.hunks.indexOf(two)))
    }

    @Test
    fun showsFinalNewlineChangesThatHaveIdenticalLineText() {
        val marker = "\\ No newline at end of file"
        val projection = requireNotNull(projectGitDiff(file + "@@ -1 +1 @@\n-same\n$marker\n+same\n"))
        assertTrue(projection.original.contains("\nsame\n$marker\n"))
        assertEquals("@@ -1 +1 @@\nsame\n", projection.modified)
    }

    @Test
    fun rejectsUnsupportedAndIncompletePatches() {
        val hunk = "@@ -1 +1 @@\n-old\n+new\n"
        assertNull(projectGitDiff("diff --git a/file b/file\nGIT binary patch\nliteral 3\n"))
        assertNull(projectGitDiff(file + hunk + file.replace("file", "another") + hunk))
        assertNull(projectGitDiff(file + "@@@ -1 -1 +1 @@@\n--old\n++new\n"))
        assertNull(projectGitDiff(file + hunk.replace("+1 @@", "+1,2 @@")))
    }
}
