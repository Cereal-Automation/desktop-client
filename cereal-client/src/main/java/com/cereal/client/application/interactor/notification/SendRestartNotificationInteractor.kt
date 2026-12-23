package com.cereal.client.application.interactor.notification

import com.cereal.client.application.ApplicationConfig
import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.notification.ChannelResolution
import com.cereal.client.domain.model.notification.NotificationResolver
import com.cereal.client.domain.model.notification.ScriptNotification
import com.cereal.client.domain.provider.NotificationProvider
import com.cereal.client.domain.repository.NotificationSettingsRepository
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

/**
 * Tells the user on their global channels how many tasks resumed after a restart. It belongs to no task, so it isn't
 * recorded in the notification history (ADR 0005); a channel that fails is only logged.
 */
class SendRestartNotificationInteractor(
    private val applicationConfig: ApplicationConfig,
    private val notificationProvider: NotificationProvider,
    private val notificationSettingsRepository: NotificationSettingsRepository,
    private val notificationResolver: NotificationResolver,
) : Interactor<Unit, SendRestartNotificationInteractor.Params>() {
    private val logger = LoggerFactory.getLogger(SendRestartNotificationInteractor::class.java)

    override suspend fun run(params: Params) {
        if (params.resumed + params.needAttention + params.stayedStopped == 0 || !notificationSettingsRepository.isRestartNotificationEnabled()) return

        val notification = ScriptNotification(title = "${applicationConfig.name} restarted", message = params.message())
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

    private fun Params.message(): String {
        val need = if (needAttention == 1) "needs" else "need"
        val parts =
            listOf(resumed to "resumed", needAttention to "$need your attention", stayedStopped to "stayed stopped")
                .filter { (count, _) -> count > 0 }
        // Only the first count names the noun: "5 tasks resumed, 1 needs your attention."
        return parts
            .mapIndexed { index, (count, what) -> "${if (index == 0) tasks(count) else count} $what" }
            .joinToString(", ", postfix = ".")
    }

    private fun tasks(count: Int) = if (count == 1) "1 task" else "$count tasks"

    data class Params(
        val resumed: Int,
        /** Tasks that should have resumed but couldn't. */
        val needAttention: Int,
        /** Tasks that were running, but whose setup or the global setting has resume turned off. */
        val stayedStopped: Int,
    )
}
