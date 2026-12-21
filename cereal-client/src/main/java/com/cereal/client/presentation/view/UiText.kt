package com.cereal.client.presentation.view

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A message a ViewModel hands the UI: our own copy as a string resource, or text that already comes
 * worded from elsewhere (an exception, a script's validator). An arg may itself be a [UiText]; it is
 * resolved before formatting.
 */
sealed interface UiText {
    data class Resource(
        val resource: StringResource,
        val args: List<Any> = emptyList(),
    ) : UiText

    data class Plural(
        val resource: PluralStringResource,
        val count: Int,
        val args: List<Any> = listOf(count),
    ) : UiText

    data class Raw(
        val text: String,
    ) : UiText
}

@Composable
fun UiText.text(): String =
    when (this) {
        is UiText.Resource -> stringResource(resource, *args.map { (it as? UiText)?.text() ?: it }.toTypedArray())
        is UiText.Plural -> pluralStringResource(resource, count, *args.map { (it as? UiText)?.text() ?: it }.toTypedArray())
        is UiText.Raw -> text
    }

/** Non-composable counterpart of [text], for coroutine contexts such as a snackbar host. */
suspend fun UiText.resolve(): String =
    when (this) {
        is UiText.Resource -> getString(resource, *args.map { (it as? UiText)?.resolve() ?: it }.toTypedArray())
        is UiText.Plural -> getPluralString(resource, count, *args.map { (it as? UiText)?.resolve() ?: it }.toTypedArray())
        is UiText.Raw -> text
    }
