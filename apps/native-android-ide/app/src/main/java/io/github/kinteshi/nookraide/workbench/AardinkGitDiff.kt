package io.github.kinteshi.nookraide.workbench

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aardarch.aardink.core.CodeEditorState
import com.aardarch.aardink.core.DiffEditorState
import com.aardarch.aardink.core.EditorCommand
import com.aardarch.aardink.core.EditorTheme
import com.aardarch.aardink.core.PlainTextTokenizer
import com.aardarch.aardink.ui.CodeDiffEditorLayout
import com.aardarch.aardink.ui.DiffEditorOptions
import com.aardarch.aardink.ui.EditorOptions
import com.aardarch.aardink.ui.LocalEditorTheme
import com.aardarch.aardink.ui.fromColorScheme

@Composable
internal fun AardinkGitDiff(diff: GitDiffProjection, hunkActions: @Composable (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        AardinkGitDiffContent(diff, wide = maxWidth >= 600.dp, hunkActions)
    }
}

@Composable
private fun AardinkGitDiffContent(diff: GitDiffProjection, wide: Boolean, hunkActions: @Composable (Int) -> Unit) {
    val state = remember(diff) {
        DiffEditorState(CodeEditorState(diff.original, PlainTextTokenizer), CodeEditorState(diff.modified, PlainTextTokenizer))
    }
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val theme = remember(colors, dark) { EditorTheme.fromColorScheme(colors, dark) }
    val focus = remember { FocusRequester() }
    var activeHunk by remember(diff) { mutableIntStateOf(-1) }
    var preferInline by remember { mutableStateOf(false) }
    fun hunkAt(original: Boolean, line: Int) = diff.hunks.indexOfLast {
        (if (original) it.originalHeaderLine else it.modifiedHeaderLine) <= line
    }
    LaunchedEffect(focus) { focus.requestFocus() }
    LaunchedEffect(state) {
        snapshotFlow {
            when {
                state.original.isFocused -> hunkAt(true, state.original.cursorLine)
                state.modified.isFocused -> hunkAt(false, state.modified.cursorLine)
                else -> -1
            }
        }.collect { if (it >= 0) activeHunk = it }
    }

    fun moveHunk(backwards: Boolean) {
        activeHunk = when {
            activeHunk == -1 -> if (backwards) diff.hunks.lastIndex else 0
            backwards -> (activeHunk - 1).mod(diff.hunks.size)
            else -> (activeHunk + 1).mod(diff.hunks.size)
        }
        val hunk = diff.hunks[activeHunk]
        state.original.navigateTo(state.original.document.lineColToOffset(hunk.originalChangeLine, 0))
        state.modified.navigateTo(state.modified.document.lineColToOffset(hunk.modifiedChangeLine, 0))
    }

    fun moveChange(backwards: Boolean) {
        val originalFocused = state.original.isFocused
        val editor = if (originalFocused) state.original else state.modified
        val command = if (backwards) EditorCommand.PreviousChange else EditorCommand.NextChange
        if (editor.execute(command)) {
            activeHunk = hunkAt(originalFocused, editor.cursorLine)
        } else {
            moveHunk(backwards)
        }
    }

    val index = activeHunk.coerceAtLeast(0)
    Column(
        Modifier.fillMaxWidth()
            .onPreviewKeyEvent {
                if (it.key != Key.F7 || it.isAltPressed || it.isCtrlPressed || it.isMetaPressed) {
                    false
                } else {
                    if (it.type == KeyEventType.KeyDown) moveChange(it.isShiftPressed)
                    true
                }
            }
            .focusRequester(focus)
            .focusable(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { moveHunk(true) }, enabled = diff.hunks.size > 1) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous hunk")
            }
            Text("Hunk ${index + 1} of ${diff.hunks.size}", style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = { moveHunk(false) }, enabled = diff.hunks.size > 1) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next hunk")
            }
            if (wide) {
                TextButton(onClick = { preferInline = !preferInline }) {
                    Text(if (preferInline) "Side by side" else "Inline")
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                diff.hunks[index].header,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            hunkActions(index)
        }
        CompositionLocalProvider(LocalEditorTheme provides theme) {
            CodeDiffEditorLayout(
                state = state,
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                options = DiffEditorOptions(renderSideBySide = wide && !preferInline, ignoreTrimWhitespace = false),
                // The projected lines aren't file line numbers; the real ranges are in the @@ headers.
                editorOptions = EditorOptions(readOnly = true, showLineNumbers = false, fontSize = 13.sp),
            )
        }
    }
}
