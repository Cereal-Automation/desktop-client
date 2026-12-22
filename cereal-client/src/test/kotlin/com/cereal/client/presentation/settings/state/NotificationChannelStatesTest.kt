package com.cereal.client.presentation.settings.state

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NotificationChannelStatesTest {
    @Test
    fun `a bot token may contain dashes and underscores`() {
        assertNull(TelegramBotTokenValidator().validate("123456789:AAH-dash_token"))
        assertNotNull(TelegramBotTokenValidator().validate("123456789"))
    }

    @Test
    fun `validating drops whitespace pasted around the value`() {
        val state = DiscordWebhookUrlState()
        state.text = " https://discord.com/api/webhooks/123/token\n"

        assertTrue(state.validate())
        assertEquals("https://discord.com/api/webhooks/123/token", state.text)
    }
}
