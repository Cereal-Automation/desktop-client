package com.cereal.client.application.interactor.notification

import com.cereal.client.application.ApplicationConfig
import com.cereal.client.domain.model.notification.DiscordNotificationData
import com.cereal.client.domain.model.notification.FieldEmbed
import com.cereal.client.domain.model.notification.NotificationResolver
import com.cereal.client.domain.model.notification.SystemNotificationData
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryNotificationSettingsRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryNotificationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SendRestartNotificationInteractorTest {
    private val provider = InMemoryNotificationProvider()
    private val settings = InMemoryNotificationSettingsRepository()
    private var branded = false
    private val interactor =
        SendRestartNotificationInteractor(
            applicationConfig =
                mockk<ApplicationConfig> {
                    every { name } returns "Cereal"
                    every { isBranded } answers { branded }
                },
            notificationProvider = provider,
            notificationSettingsRepository = settings,
            notificationResolver = NotificationResolver(),
        )

    private suspend fun send(
        resumed: List<String> = emptyList(),
        needAttention: List<String> = emptyList(),
        stayedStopped: List<String> = emptyList(),
    ) {
        provider.sent.clear()
        interactor.run(SendRestartNotificationInteractor.Params(resumed, needAttention, stayedStopped))
    }

    private suspend fun enableDiscord() {
        settings.setDiscordWebhookEnabled(true)
        settings.setDiscordWebhookUrl("https://discord.com/api/webhooks/1/a")
    }

    private fun discord() = provider.sent.filterIsInstance<DiscordNotificationData>().single()

    @Test
    fun `one message names the scripts per outcome`() =
        runTest {
            send(resumed = listOf("Monitor", "Agent", "Monitor"), needAttention = listOf("Raffle"))

            val message = provider.sent.filterIsInstance<SystemNotificationData>().single()
            assertEquals("Cereal is running again", message.title)
            assertEquals("▶️ Resumed: Monitor (2 tasks), Agent\n⚠️ Needs your attention: Raffle", message.message)
        }

    @Test
    fun `discord gets a card from Cereal with a field per outcome`() =
        runTest {
            enableDiscord()

            send(resumed = listOf("Size_Raffle"), stayedStopped = listOf("Checkout"))

            assertEquals("Cereal", discord().username)
            assertNull(discord().content)
            val card = discord().embeds.single()
            assertEquals(listOf(FieldEmbed("▶️ Resumed", "Size\\_Raffle"), FieldEmbed("⏸️ Stayed stopped", "Checkout")), card.fields)

            send(needAttention = listOf("Raffle"))
            assertNotEquals(card.color, discord().embeds.single().color)
        }

    @Test
    fun `many long names still fit a Discord field`() =
        runTest {
            enableDiscord()

            send(resumed = List(30) { "$it" + "_".repeat(200) })

            val value =
                discord()
                    .embeds
                    .single()
                    .fields!!
                    .single()
                    .value
            assertTrue(value.length <= 1024)
            assertContains(value, "and 22 more")
        }

    @Test
    fun `a branded build doesn't show Cereal's logo`() =
        runTest {
            enableDiscord()
            branded = true

            send(resumed = listOf("Monitor"))

            assertNull(discord().avatarUrl)
        }

    @Test
    fun `nothing is sent when nothing was running or the setting is off`() =
        runTest {
            send()
            assertTrue(provider.sent.isEmpty())

            settings.setRestartNotificationEnabled(false)
            send(resumed = listOf("Monitor"))

            assertTrue(provider.sent.isEmpty())
        }
}
