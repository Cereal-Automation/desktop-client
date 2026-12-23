package com.cereal.client.application.interactor.notification

import com.cereal.client.domain.model.notification.GlobalNotificationConfig
import com.cereal.client.domain.repository.NotificationSettingsRepository
import kotlinx.coroutines.flow.first

/** The current global notification settings as the snapshot the `NotificationResolver` takes. */
internal suspend fun NotificationSettingsRepository.readGlobalConfig(): GlobalNotificationConfig =
    GlobalNotificationConfig(
        discord =
            GlobalNotificationConfig.Discord(
                enabled = isDiscordWebhookEnabled().first(),
                webhookUrl = getDiscordWebhookUrl().first().ifEmpty { null },
            ),
        telegram =
            GlobalNotificationConfig.Telegram(
                enabled = isTelegramEnabled().first(),
                botToken = getTelegramBotToken().first().ifEmpty { null },
                chatId = getTelegramChatId().first().ifEmpty { null },
            ),
        email =
            GlobalNotificationConfig.Email(
                enabled = isEmailEnabled().first(),
                smtpHost = getEmailSmtpHost().first().ifEmpty { null },
                smtpPort = getEmailSmtpPort().first().takeIf { it > 0 },
                username = getEmailUsername().first().ifEmpty { null },
                password = getEmailPassword().first().ifEmpty { null },
                from = getEmailFrom().first().ifEmpty { null },
                to = getEmailTo().first().ifEmpty { null },
                useTls = getEmailUseTls().first(),
            ),
        desktopEnabled = isDesktopNotificationsEnabled().first(),
    )
