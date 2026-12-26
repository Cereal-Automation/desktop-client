package com.cereal.client.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal.client.presentation.view.fields.MaskedOutputTransformation
import com.cereal.client.presentation.view.fields.PlaintextCopy

/**
 * The app's one text input: the design's filled box (38dp single-line, taller when multi-line) with a
 * 1dp border that brightens on focus and turns red on error. Every text field renders through this so they
 * all look alike; labels, help and error text belong to the caller.
 *
 * Two ways to hide the text:
 * - [secure]: a password. Rendered by `BasicSecureTextField`, which also blocks copy and cut; [revealed]
 *   shows the characters without losing focus.
 * - [masked]: a credential the user may want to reuse elsewhere. Dots on screen, but copy still yields the
 *   plaintext (see [PlaintextCopy]).
 */
@Composable
fun CerealTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    secure: Boolean = false,
    revealed: Boolean = false,
    masked: Boolean = false,
    // Edits are filtered here, not in onValueChange: the field keeps its own text and would show a rejected edit.
    inputTransformation: InputTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val (state, syncedInput) = rememberSyncedTextFieldState(value, onValueChange, inputTransformation)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = MaterialTheme.shapes.medium
    val border =
        when {
            isError -> MaterialTheme.colorScheme.error
            focused -> InputBorderFocused
            else -> InputBorder
        }
    val style = textStyle.copy(color = if (enabled) MaterialTheme.colorScheme.onSurface else CerealTheme.colorScheme.contentTertiary)
    val oneLine = singleLine || secure
    val boxModifier = modifier.then(if (oneLine) Modifier.height(38.dp) else Modifier.heightIn(min = 92.dp))
    val onKeyboardAction = keyboardActions.toHandler(keyboardOptions.imeAction)
    val cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
    val decorator =
        TextFieldDecorator { inner ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(CerealTheme.colorScheme.inputBackground, shape)
                        .border(1.dp, border, shape)
                        .padding(horizontal = 12.dp, vertical = if (oneLine) 0.dp else 12.dp),
                verticalAlignment = if (oneLine) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                leadingIcon?.invoke()
                Box(Modifier.weight(1f)) {
                    if (state.text.isEmpty() && placeholder != null) {
                        CerealText(
                            placeholder,
                            style = style.copy(color = CerealTheme.colorScheme.inputPlaceholder),
                            maxLines = if (oneLine) 1 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                trailingIcon?.invoke()
            }
        }
    if (secure) {
        BasicSecureTextField(
            state = state,
            modifier = boxModifier,
            enabled = enabled,
            inputTransformation = syncedInput,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            interactionSource = interactionSource,
            cursorBrush = cursorBrush,
            decorator = decorator,
            textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        )
    } else {
        PlaintextCopy(state, masked) {
            BasicTextField(
                state = state,
                modifier = boxModifier,
                enabled = enabled,
                inputTransformation = syncedInput,
                textStyle = style,
                keyboardOptions = keyboardOptions,
                onKeyboardAction = onKeyboardAction,
                lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
                interactionSource = interactionSource,
                cursorBrush = cursorBrush,
                outputTransformation = if (masked) MaskedOutputTransformation else null,
                decorator = decorator,
            )
        }
    }
}

/**
 * A [TextFieldState] kept in step with a caller that holds the text as a plain `value` + `onValueChange`.
 * Typing is reported through [onValueChange]; a [value] the caller changes on its own (a reset, a prefill)
 * replaces the field's text.
 *
 * Returns the state and the [InputTransformation] the field must use: [filter] followed by the step that
 * reports an edit as it happens, so the caller already has the new text when, say, Enter submits the form.
 */
@Composable
internal fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
    filter: InputTransformation? = null,
): Pair<TextFieldState, InputTransformation> {
    val state = rememberTextFieldState(value)
    // The text both sides last agreed on. When the caller's value comes back as the echo of an edit the field
    // already reported, it must not be written back: keystrokes typed in the meantime would be lost.
    val agreed = remember { arrayOf(value) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    fun report(text: String) {
        if (text != agreed[0]) {
            agreed[0] = text
            latestOnValueChange(text)
        }
    }
    LaunchedEffect(value) {
        if (value != agreed[0]) {
            agreed[0] = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    // Undo and redo bypass the input transformation; this catches them, a frame later.
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { report(it) }
    }
    val reportEdit = remember { InputTransformation { report(asCharSequence().toString()) } }
    return state to remember(filter) { filter?.then(reportEdit) ?: reportEdit }
}

/** Runs the [KeyboardActions] callback for the field's [imeAction], as the value-based text field did. */
private fun KeyboardActions.toHandler(imeAction: ImeAction): KeyboardActionHandler? {
    val action =
        when (imeAction) {
            ImeAction.Done -> onDone
            ImeAction.Go -> onGo
            ImeAction.Next -> onNext
            ImeAction.Previous -> onPrevious
            ImeAction.Search -> onSearch
            ImeAction.Send -> onSend
            else -> null
        } ?: return null
    return KeyboardActionHandler { performDefaultAction ->
        object : KeyboardActionScope {
            override fun defaultKeyboardAction(imeAction: ImeAction) = performDefaultAction()
        }.action()
    }
}
