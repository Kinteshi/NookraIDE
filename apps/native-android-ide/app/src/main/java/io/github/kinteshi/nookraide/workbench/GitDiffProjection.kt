package io.github.kinteshi.nookraide.workbench

internal data class GitDiffProjection(val original: String, val modified: String, val hunks: List<GitDiffHunk>)

internal data class GitDiffHunk(
    val header: String,
    val originalHeaderLine: Int,
    val modifiedHeaderLine: Int,
    val originalChangeLine: Int,
    val modifiedChangeLine: Int,
)

private val gitHunkRange = Regex("""^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@.*$""")
private const val NO_FINAL_NEWLINE = "\\ No newline at end of file"

/**
 * Project only the context and changes Git supplied, using each real `@@` header as a
 * shared divider. Hunk positions are in these projected buffers, not in the source file.
 */
internal fun projectGitDiff(patch: String): GitDiffProjection? {
    val (fileHeader, hunks) = patchHunks(patch)
    val headerLines = fileHeader.lineSequence().filter(String::isNotEmpty).toList()
    if (hunks.isEmpty() || !fileHeader.startsWith("diff --git ") ||
        headerLines.count { it.startsWith("diff --git ") } != 1 ||
        !headerLines.getOrNull(headerLines.size - 2).orEmpty().startsWith("--- ") ||
        !headerLines.lastOrNull().orEmpty().startsWith("+++ ") ||
        '\u0000' in patch
    ) return null

    val original = mutableListOf<String>()
    val modified = mutableListOf<String>()
    val projectedHunks = mutableListOf<GitDiffHunk>()
    var originalEnd = 0L
    var modifiedEnd = 0L
    for (hunk in hunks) {
        val lines = hunk.split('\n').dropLast(1)
        val header = lines.first()
        val range = gitHunkRange.matchEntire(header)?.groupValues ?: return null
        val originalStart = range[1].toIntOrNull() ?: return null
        val modifiedStart = range[3].toIntOrNull() ?: return null
        var originalRemaining = range[2].ifEmpty { "1" }.toIntOrNull() ?: return null
        var modifiedRemaining = range[4].ifEmpty { "1" }.toIntOrNull() ?: return null
        val originalIndex = if (originalRemaining == 0) originalStart else originalStart - 1
        val modifiedIndex = if (modifiedRemaining == 0) modifiedStart else modifiedStart - 1
        if (originalIndex < originalEnd || modifiedIndex < modifiedEnd) return null
        originalEnd = originalIndex.toLong() + originalRemaining
        modifiedEnd = modifiedIndex.toLong() + modifiedRemaining

        val originalHeader = original.size
        val modifiedHeader = modified.size
        original += header
        modified += header
        var firstChange: Pair<Int, Int>? = null
        var previous: Char? = null
        for (line in lines.drop(1)) {
            val prefix = line.firstOrNull() ?: return null
            when (prefix) {
                ' ', '-', '+' -> {
                    if (prefix != ' ' && firstChange == null) firstChange = original.size to modified.size
                    if (prefix != '+') {
                        original += line.substring(1)
                        originalRemaining--
                    }
                    if (prefix != '-') {
                        modified += line.substring(1)
                        modifiedRemaining--
                    }
                }
                '\\' -> {
                    if (line != NO_FINAL_NEWLINE || (previous != ' ' && previous != '-' && previous != '+')) return null
                    if (previous != '+') original += line
                    if (previous != '-') modified += line
                }
                else -> return null
            }
            previous = prefix
        }
        if (originalRemaining != 0 || modifiedRemaining != 0 || firstChange == null) return null
        // Keep a one-sided change at the end of a hunk anchored before the next hunk's header.
        original += ""
        modified += ""
        val (left, right) = firstChange
        projectedHunks += GitDiffHunk(header, originalHeader, modifiedHeader, left, right)
    }
    val originalText = original.joinToString("\n")
    val modifiedText = modified.joinToString("\n")
    if (originalText == modifiedText) return null
    return GitDiffProjection(originalText, modifiedText, projectedHunks)
}
