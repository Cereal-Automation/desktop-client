package com.cereal.client.presentation.error

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.presentation.util.exhaustive
import com.cereal.client.presentation.view.UiText
import com.github.kittinunf.result.coroutines.SuspendableResult
import org.slf4j.LoggerFactory

class ErrorResolver {
    private val _errorAction = mutableStateOf<ErrorAction>(ErrorAction.None)
    val errorAction: State<ErrorAction> = _errorAction

    fun setError(
        ex: Exception,
        onDismiss: () -> Unit = {},
    ) {
        // The raw text stays in the log; the user gets the mapped, actionable message.
        logger.info("Showing error to the user", ex)
        setError(ex.toUserMessage(), onDismiss)
    }

    /**
     * Convenience method to set an [ErrorAction.Message] with the provider message as error.
     */
    fun setError(
        message: String,
        onDismiss: () -> Unit = {},
    ) {
        setError(UiText.Raw(message), onDismiss)
    }

    private fun setError(
        text: UiText,
        onDismiss: () -> Unit,
    ) {
        val error =
            ErrorAction.Message(text) {
                // Reset error on dismiss.
                _errorAction.value = ErrorAction.None
                onDismiss()
            }
        _errorAction.value = error
    }

    /**
     * Removes the current error.
     */
    fun reset() {
        _errorAction.value = ErrorAction.None
    }

    private companion object {
        private val logger = LoggerFactory.getLogger(ErrorResolver::class.java)
    }
}

fun <V : Any, E : Exception> SuspendableResult<V, E>.handleFailureOrElse(
    errorResolver: ErrorResolver,
    success: (result: V) -> Unit,
) {
    when (this) {
        is SuspendableResult.Failure -> errorResolver.setError(error)
        is SuspendableResult.Success -> success(value)
    }.exhaustive
}
