package com.cereal.client.application.interactor.notification

import com.cereal.client.application.ApplicationConfig
import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.notification.ChannelResolution
import com.cereal.client.domain.model.notification.DiscordEmbed
import com.cereal.client.domain.model.notification.FieldEmbed
import com.cereal.client.domain.model.notification.NotificationResolver
import com.cereal.client.domain.model.notification.ScriptDiscordNotification
import com.cereal.client.domain.model.notification.ScriptNotification
import com.cereal.client.domain.model.notification.discordPlainText
import com.cereal.client.domain.provider.NotificationProvider
import com.cereal.client.domain.repository.NotificationSettingsRepository
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import kotlin.time.Clock

/**
 * Tells the user on their global channels which tasks resumed after a restart. It belongs to no task, so it isn't
 * recorded in the notification history (ADR 0005); a channel that fails is only logged.
 */
class SendRestartNotificationInteractor(
    private val applicationConfig: ApplicationConfig,
    private val notificationProvider: NotificationProvider,
    private val notificationSettingsRepository: NotificationSettingsRepository,
    private val notificationResolver: NotificationResolver,
    private val clock: Clock = Clock.System,
) : Interactor<Unit, SendRestartNotificationInteractor.Params>() {
    private val logger = LoggerFactory.getLogger(SendRestartNotificationInteractor::class.java)

    override suspend fun run(params: Params) {
        if (params.groups().isEmpty() || !notificationSettingsRepository.isRestartNotificationEnabled()) return

        val notification = params.toNotification()
        notificationResolver
            .resolve(notification, overrides = null, config = notificationSettingsRepository.readGlobalConfig())
            .forEach { resolution ->
                when (resolution) {
                    is ChannelResolution.Resolved -> send(resolution)
                    is ChannelResolution.MissingConfig -> logger.warn("Restart notification skipped ${resolution.channel}: ${resolution.reason}")
                }
            }
    }

    private suspend fun send(resolution: ChannelResolution.Resolved) {
        try {
            notificationProvider.sendNotification(resolution.data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Restart notification failed on ${resolution.channel}", e)
        }
    }

    private fun Params.toNotification(): ScriptNotification {
        val title = "${applicationConfig.name} is running again"
        val lines = groups().joinToString("\n") { "${it.label}: ${it.names()}" }
        return ScriptNotification(
            title = title,
            message = lines,
            discordMessage =
                ScriptDiscordNotification(
                    username = applicationConfig.name,
                    avatarUrl = if (applicationConfig.isBranded) null else LOGO_URL,
                    embeds =
                        listOf(
                            DiscordEmbed(
                                title = title,
                                color = if (needAttention.isEmpty()) COLOR_SUCCESS else COLOR_WARNING,
                                timestamp = clock.now().toString(),
                                fields = groups().map { FieldEmbed(name = it.label, value = it.names(separator = "\n", format = ::discordPlainText)) },
                            ),
                        ),
                ),
        )
    }

    private fun Params.groups(): List<Group> =
        listOf(
            Group("▶️ Resumed", resumed),
            Group("⚠️ Needs your attention", needAttention),
            Group("⏸️ Stayed stopped", stayedStopped),
        ).filter { it.scripts.isNotEmpty() }

    private class Group(
        val label: String,
        val scripts: List<String>,
    ) {
        /** Each script once, with its number of tasks when it had several: "Stock Monitor (3 tasks)". */
        fun names(
            separator: String = ", ",
            format: (String) -> String = { it },
        ): String {
            val counts =
                scripts
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .toList()
            val shown =
                counts.take(MAX_NAMES).map { (name, count) ->
                    format(name.ellipsized()) + if (count > 1) " ($count tasks)" else ""
                }
            return (shown + listOfNotNull("and ${counts.size - MAX_NAMES} more".takeIf { counts.size > MAX_NAMES })).joinToString(separator)
        }

        private fun String.ellipsized() = if (length > MAX_NAME_LENGTH) take(MAX_NAME_LENGTH).trimEnd() + "…" else this
    }

    /** The script of each task, as the task list names it; a script with several tasks appears once for each. */
    data class Params(
        val resumed: List<String>,
        /** Tasks that should have resumed but couldn't. */
        val needAttention: List<String>,
        /** Tasks that were running, but whose setup has resume turned off. */
        val stayedStopped: List<String>,
    )

    private companion object {
        private const val LOGO_URL = "https://cereal-automation.com/assets/logo.png"
        private const val COLOR_SUCCESS = "#64EB74"
        private const val COLOR_WARNING = "#FBBF24"

        // Together they keep a field within Discord's 1024 characters, also with every character escaped.
        private const val MAX_NAMES = 8
        private const val MAX_NAME_LENGTH = 50
    }
}
