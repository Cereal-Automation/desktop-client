package com.cereal.client.presentation.error

import com.cereal.client.presentation.view.UiText

sealed class ErrorAction {
    data class Message(
        val text: UiText,
        val onDismiss: () -> Unit,
    ) : ErrorAction() {
        constructor(message: String, onDismiss: () -> Unit) : this(UiText.Raw(message), onDismiss)

        /** The raw text, or the resource key for our own copy (resolve [text] in the UI instead). */
        val rawText: String
            get() =
                when (text) {
                    is UiText.Raw -> text.text
                    is UiText.Resource -> text.resource.key
                    is UiText.Plural -> text.resource.key
                }

        fun dismiss() {
            onDismiss()
        }
    }

    object None : ErrorAction()
}
