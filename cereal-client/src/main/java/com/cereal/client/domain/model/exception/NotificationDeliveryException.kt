package com.cereal.client.domain.model.exception

import com.cereal.client.application.exception.CerealException

/**
 * Delivery failures of a notification channel that the user can fix in Settings → Notifications.
 * [com.cereal.client.domain.provider.NotificationProvider] channels throw these for the causes they can tell
 * apart; anything else stays a plain [CerealException]. Messages end up in the notification history.
 */
sealed class NotificationDeliveryException(
    message: String,
    cause: Throwable? = null,
) : CerealException(message, cause) {
    /** Discord answered 401/404: the webhook was deleted or its URL is wrong. */
    class InvalidDiscordWebhook(
        statusCode: Int,
    ) : NotificationDeliveryException("Discord rejected the webhook URL (HTTP $statusCode).")

    /** Telegram answered 401/404: the bot token is wrong or revoked. */
    class InvalidTelegramBotToken(
        statusCode: Int,
    ) : NotificationDeliveryException("Telegram rejected the bot token (HTTP $statusCode).")

    /** Telegram can't post to the chat: it doesn't exist, or the bot isn't in it or was blocked. */
    class TelegramChatUnavailable(
        statusCode: Int,
    ) : NotificationDeliveryException("Telegram can't post to this chat (HTTP $statusCode).")

    /** The SMTP server rejected the username or password. */
    class EmailAuthenticationFailed(
        cause: Throwable,
    ) : NotificationDeliveryException("The mail server rejected the username or password.", cause)

    /** The host couldn't be resolved or refused the connection. */
    class Unreachable(
        cause: Throwable,
    ) : NotificationDeliveryException("The notification service can't be reached.", cause)

    /** The host didn't answer in time. */
    class TimedOut(
        cause: Throwable,
    ) : NotificationDeliveryException("The notification service didn't respond in time.", cause)
}
