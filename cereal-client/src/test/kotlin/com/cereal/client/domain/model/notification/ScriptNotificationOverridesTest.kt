package com.cereal.client.domain.model.notification

import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScriptNotificationOverridesTest {
    @Test
    fun `toString masks every override credential`() {
        val overrides =
            ScriptNotificationOverrides(
                discordOverrides = DiscordOverrides("https://discord.com/api/webhooks/1/WEBHOOK-TOKEN"),
                telegramOverrides = TelegramOverrides("123:BOT-TOKEN", "42"),
                emailOverrides =
                    EmailOverrides(
                        smtpHost = "smtp.example.test",
                        smtpPort = 587,
                        username = "smtp-user",
                        password = "SMTP-PASSWORD",
                        from = "a@example.test",
                        to = "b@example.test",
                        useTls = true,
                    ),
            )

        val rendered = overrides.toString()

        listOf("WEBHOOK-TOKEN", "BOT-TOKEN", "SMTP-PASSWORD", "smtp-user").forEach {
            assertFalse(rendered.contains(it), "toString leaked $it: $rendered")
        }
        assertTrue(rendered.contains("smtp.example.test"))
        assertTrue(rendered.contains("chatId=42"))
    }
}
