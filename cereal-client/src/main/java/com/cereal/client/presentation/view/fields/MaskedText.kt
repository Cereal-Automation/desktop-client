package com.cereal.client.presentation.view.fields

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import java.awt.datatransfer.StringSelection

/** The glyph each masked character is drawn as; the same one `BasicSecureTextField` uses. */
const val MASK_CHARACTER: Char = '•'

/**
 * Draws every character as [MASK_CHARACTER]. Each is replaced on its own, one for one, so the caret and
 * selection land where the user expects.
 *
 * This only changes what is drawn: the field's state still holds the plaintext, which is what validators
 * inspect and what is saved.
 */
object MaskedOutputTransformation : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        for (i in 0 until length) replace(i, i + 1, MASK_CHARACTER.toString())
    }
}

/**
 * Keeps copy and cut working on a field masked by [MaskedOutputTransformation], so the user can reuse a key
 * in another script's configuration. Anyone who can reach the clipboard can reach the reveal toggle anyway.
 *
 * Compose copies the text it *draws*, so a masked field would put dots on the clipboard. While [masked], the
 * field's clipboard is swapped for one that writes the plaintext of the selection instead. `BasicSecureTextField`
 * is not an option here: it blocks copy outright. (Opts in because `ClipEntry`'s desktop constructor is experimental.)
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PlaintextCopy(
    state: TextFieldState,
    masked: Boolean,
    content: @Composable () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val isMasked by rememberUpdatedState(masked)
    // Cut deletes the selection before it writes the clipboard, so the cut text is the last selection seen.
    val lastSelected = remember { arrayOf("") }
    LaunchedEffect(state) {
        snapshotFlow { state.selection to state.text }.collect { (selection, text) ->
            if (!selection.collapsed) lastSelected[0] = text.substring(selection.min, selection.max)
        }
    }
    val plaintextClipboard =
        remember(state, clipboard) {
            object : Clipboard by clipboard {
                override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                    if (!isMasked || clipEntry == null) return clipboard.setClipEntry(clipEntry)
                    val selection = state.selection
                    val text = if (selection.collapsed) lastSelected[0] else state.text.substring(selection.min, selection.max)
                    clipboard.setClipEntry(ClipEntry(StringSelection(text)))
                }
            }
        }
    CompositionLocalProvider(LocalClipboard provides plaintextClipboard, content = content)
}
