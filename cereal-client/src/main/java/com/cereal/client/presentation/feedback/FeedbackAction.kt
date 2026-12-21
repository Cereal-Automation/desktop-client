package com.cereal.client.presentation.feedback

import com.cereal.client.presentation.view.UiText

sealed class FeedbackAction {
    data class Success(
        val message: UiText,
        val onDismiss: () -> Unit,
    ) : FeedbackAction() {
        fun dismiss() {
            onDismiss()
        }
    }

    data class Error(
        val message: UiText,
        val onDismiss: () -> Unit,
    ) : FeedbackAction() {
        fun dismiss() {
            onDismiss()
        }
    }

    object None : FeedbackAction()
}
