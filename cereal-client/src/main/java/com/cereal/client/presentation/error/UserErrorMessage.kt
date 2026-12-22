package com.cereal.client.presentation.error

import com.cereal.client.application.exception.CerealException
import com.cereal.client.application.exception.UnexpectedException
import com.cereal.client.application.exception.UserNotAuthenticatedException
import com.cereal.client.presentation.view.UiText
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.ux_error_generic
import com.cereal_automation.cereal_client.generated.resources.ux_error_network
import com.cereal_automation.cereal_client.generated.resources.ux_error_no_connection
import com.cereal_automation.cereal_client.generated.resources.ux_error_session_expired
import com.cereal_automation.cereal_client.generated.resources.ux_error_timeout
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * The one place that turns a failure into what the user reads, with a suggested next step. The raw
 * exception text never reaches the screen (it is in the logs): connectivity, timeout and expired
 * session get their own copy, a [CerealException] keeps its message (those are written for users),
 * and anything else gets a polite generic message.
 */
fun Throwable.toUserMessage(): UiText {
    val chain = generateSequence(this) { it.cause.takeIf { cause -> cause !== it } }.take(MAX_CAUSE_DEPTH).toList()
    return when {
        chain.any { it is UnknownHostException || it is ConnectException || it is NoRouteToHostException } -> {
            UiText.Resource(Res.string.ux_error_no_connection)
        }

        chain.any { it is SocketTimeoutException } -> {
            UiText.Resource(Res.string.ux_error_timeout)
        }

        chain.any { it is UserNotAuthenticatedException } -> {
            UiText.Resource(Res.string.ux_error_session_expired)
        }

        // Written for users, except the Interactor's wrapper around an unexpected failure.
        this is CerealException && this !is UnexpectedException && !message.isNullOrBlank() -> {
            UiText.Raw(message!!)
        }

        this is IOException -> {
            UiText.Resource(Res.string.ux_error_network)
        }

        else -> {
            UiText.Resource(Res.string.ux_error_generic)
        }
    }
}

private const val MAX_CAUSE_DEPTH = 10
