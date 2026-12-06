package com.cereal.client.domain.model.notification

import com.cereal.client.domain.model.script.configuration.Secret

/**
 * Domain model representing notification channel setting overrides for a specific script.
 * When a script sends a notification, these settings take precedence over global settings
 * if they are specified (non-null).
 */
data class ScriptNotificationOverrides(
    val discordOverrides: DiscordOverrides? = null,
    val telegramOverrides: TelegramOverrides? = null,
    val emailOverrides: EmailOverrides? = null,
) {
    /**
     * Returns true if any override is configured.
     */
    fun hasAnyOverrides(): Boolean = discordOverrides != null || telegramOverrides != null || emailOverrides != null
}

/*
 * The override types below mask their credentials in `toString`: crash reports attach interactor
 * params (which embed these via ScriptPackageInstance) by `toString`, so the generated data-class
 * version would send them to Sentry. Same approach as Proxy and Secret.
 */

/**
 * Discord notification settings override for a script. The webhook URL embeds its token, so it is masked.
 */
data class DiscordOverrides(
    val webhookUrl: String,
) {
    override fun toString(): String = "DiscordOverrides(webhookUrl=${Secret.MASK})"
}

/**
 * Telegram notification settings override for a script.
 */
data class TelegramOverrides(
    val botToken: String,
    val chatId: String,
) {
    override fun toString(): String = "TelegramOverrides(botToken=${Secret.MASK}, chatId=$chatId)"
}

/**
 * Email notification settings override for a script.
 */
data class EmailOverrides(
    val smtpHost: String,
    val smtpPort: Int,
    val username: String,
    val password: String,
    val from: String,
    val to: String,
    val useTls: Boolean,
) {
    override fun toString(): String =
        "EmailOverrides(smtpHost=$smtpHost, smtpPort=$smtpPort, username=${Secret.MASK}, password=${Secret.MASK}, " +
            "from=$from, to=$to, useTls=$useTls)"
}
