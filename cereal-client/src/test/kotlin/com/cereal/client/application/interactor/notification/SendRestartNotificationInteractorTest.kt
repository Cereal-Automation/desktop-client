package com.cereal.client.application.interactor.notification

import com.cereal.client.application.ApplicationConfig
import com.cereal.client.domain.model.notification.NotificationResolver
import com.cereal.client.domain.model.notification.SystemNotificationData
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryNotificationSettingsRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryNotificationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SendRestartNotificationInteractorTest {
    private val provider = InMemoryNotificationProvider()
    private val settings = InMemoryNotificationSettingsRepository()
    private val interactor =
        SendRestartNotificationInteractor(
            applicationConfig = mockk<ApplicationConfig> { every { name } returns "Cereal" },
            notificationProvider = provider,
            notificationSettingsRepository = settings,
            notificationResolver = NotificationResolver(),
        )

    private suspend fun messageFor(
        resumed: Int = 0,
        needAttention: Int = 0,
        stayedStopped: Int = 0,
    ): String? {
        provider.sent.clear()
        interactor.run(SendRestartNotificationInteractor.Params(resumed, needAttention, stayedStopped))
        return (provider.sent.singleOrNull() as SystemNotificationData?)?.message
    }

    @Test
    fun `one message counts what happened to the running tasks`() =
        runTest {
            assertEquals("1 task resumed.", messageFor(resumed = 1))
            assertEquals("5 tasks resumed, 1 needs your attention.", messageFor(resumed = 5, needAttention = 1))
            assertEquals("2 tasks need your attention, 3 stayed stopped.", messageFor(needAttention = 2, stayedStopped = 3))
            assertEquals("4 tasks stayed stopped.", messageFor(stayedStopped = 4))
        }

    @Test
    fun `nothing is sent when nothing was running or the setting is off`() =
        runTest {
            assertEquals(null, messageFor())

            settings.setRestartNotificationEnabled(false)

            assertEquals(null, messageFor(resumed = 1))
        }
}
