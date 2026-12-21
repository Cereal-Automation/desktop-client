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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class UserErrorMessageTest {
    @Test
    fun `an unknown host, even wrapped by the interactor, means no connection`() {
        val error = CerealException("A network error occurred.", UnknownHostException("api.cereal-automation.com"))

        assertEquals(UiText.Resource(Res.string.ux_error_no_connection), error.toUserMessage())
    }

    @Test
    fun `a refused connection means no connection`() {
        assertEquals(UiText.Resource(Res.string.ux_error_no_connection), ConnectException("Connection refused").toUserMessage())
    }

    @Test
    fun `a socket timeout is a timeout`() {
        val error = CerealException("A network error occurred.", SocketTimeoutException("Read timed out"))

        assertEquals(UiText.Resource(Res.string.ux_error_timeout), error.toUserMessage())
    }

    @Test
    fun `an unauthenticated user is told the session expired`() {
        assertEquals(UiText.Resource(Res.string.ux_error_session_expired), UserNotAuthenticatedException().toUserMessage())
    }

    @Test
    fun `a domain exception keeps its user-facing message`() {
        assertEquals(UiText.Raw("Max tasks reached."), CerealException("Max tasks reached.").toUserMessage())
    }

    @Test
    fun `the interactor's wrapper around an unexpected failure gets the generic message`() {
        val error = UnexpectedException(IllegalStateException("index out of bounds"))

        assertEquals(UiText.Resource(Res.string.ux_error_generic), error.toUserMessage())
    }

    @Test
    fun `a bare IO failure gets the network message`() {
        assertEquals(UiText.Resource(Res.string.ux_error_network), IOException("Connection reset").toUserMessage())
    }

    @Test
    fun `an exception without a message never yields null text`() {
        assertEquals(UiText.Resource(Res.string.ux_error_generic), RuntimeException().toUserMessage())
        assertEquals(UiText.Resource(Res.string.ux_error_generic), CerealException("").toUserMessage())
    }
}
