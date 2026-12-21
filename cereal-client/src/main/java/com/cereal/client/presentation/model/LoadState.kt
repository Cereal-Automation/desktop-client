package com.cereal.client.presentation.model

import com.cereal.client.presentation.view.UiText

enum class AuthType {
    REGULAR,
    GUEST,
    GOOGLE,
    DISCORD,
}

sealed class LoadState {
    data class Error(
        val message: String,
        /** What to show; defaults to [message]. Our own copy is a resource, which [message] only names by key. */
        val text: UiText = UiText.Raw(message),
    ) : LoadState() {
        constructor(text: UiText) : this(
            message =
                when (text) {
                    is UiText.Raw -> text.text
                    is UiText.Resource -> text.resource.key
                    is UiText.Plural -> text.resource.key
                },
            text = text,
        )
    }

    data class NotLoading(
        val success: Boolean = false,
    ) : LoadState()

    data class Loading(
        val authType: AuthType? = null,
    ) : LoadState()
}
