package com.cereal.client.presentation.error

import com.cereal.client.application.exception.CerealException
import com.cereal.client.presentation.view.UiText
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.ux_error_generic
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ErrorResolverTest {
    @Test
    fun `starts with no error`() {
        val resolver = ErrorResolver()

        assertSame(ErrorAction.None, resolver.errorAction.value)
    }

    @Test
    fun `setError with a message exposes a dismissible message action`() {
        val resolver = ErrorResolver()

        resolver.setError("Something broke")

        val action = resolver.errorAction.value as ErrorAction.Message
        assertEquals("Something broke", action.rawText)

        action.dismiss()
        assertSame(ErrorAction.None, resolver.errorAction.value)
    }

    @Test
    fun `setError with a user-facing exception shows its message`() {
        val resolver = ErrorResolver()

        resolver.setError(CerealException("boom"))

        val action = resolver.errorAction.value as ErrorAction.Message
        assertEquals(UiText.Raw("boom"), action.text)
    }

    @Test
    fun `setError never shows the raw text of an unexpected exception`() {
        val resolver = ErrorResolver()

        resolver.setError(IllegalStateException("lateinit property x has not been initialized"))

        val action = resolver.errorAction.value as ErrorAction.Message
        assertEquals(UiText.Resource(Res.string.ux_error_generic), action.text)
    }

    @Test
    fun `reset clears the current error`() {
        val resolver = ErrorResolver()
        resolver.setError("oops")
        assertTrue(resolver.errorAction.value is ErrorAction.Message)

        resolver.reset()

        assertSame(ErrorAction.None, resolver.errorAction.value)
    }
}
