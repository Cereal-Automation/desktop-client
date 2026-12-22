package com.cereal.client.application.interactor.notification

import com.cereal.client.domain.model.affiliate.AffiliateConfig
import com.cereal.client.domain.model.affiliate.AffiliateDomain
import com.cereal.client.domain.model.affiliate.AffiliateProgram
import com.cereal.client.domain.model.affiliate.AffiliateRewriter
import com.cereal.client.domain.model.affiliate.KnownAffiliateTags
import com.cereal.client.domain.model.notification.AuthorEmbed
import com.cereal.client.domain.model.notification.DiscordEmbed
import com.cereal.client.domain.model.notification.DiscordNotificationData
import com.cereal.client.domain.model.notification.DiscordOverrides
import com.cereal.client.domain.model.notification.EmailNotificationData
import com.cereal.client.domain.model.notification.EmailOverrides
import com.cereal.client.domain.model.notification.FieldEmbed
import com.cereal.client.domain.model.notification.FooterEmbed
import com.cereal.client.domain.model.notification.ImageEmbed
import com.cereal.client.domain.model.notification.NotificationChannelType
import com.cereal.client.domain.model.notification.NotificationDeliveryStatus
import com.cereal.client.domain.model.notification.NotificationHistoryAttempt
import com.cereal.client.domain.model.notification.NotificationResolver
import com.cereal.client.domain.model.notification.ScriptDiscordNotification
import com.cereal.client.domain.model.notification.ScriptNotification
import com.cereal.client.domain.model.notification.ScriptNotificationOverrides
import com.cereal.client.domain.model.notification.ScriptTelegramNotification
import com.cereal.client.domain.model.notification.SystemNotificationData
import com.cereal.client.domain.model.notification.TelegramNotificationData
import com.cereal.client.domain.model.notification.TelegramOverrides
import com.cereal.client.domain.model.notification.TelegramParseMode
import com.cereal.client.domain.model.notification.ThumbnailEmbed
import com.cereal.client.domain.model.notification.VideoEmbed
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryAffiliateLinksRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryNotificationHistoryRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryNotificationSettingsRepository
import com.cereal.client.infrastructure.provider.inmemory.InMemoryAffiliateConfigProvider
import com.cereal.client.infrastructure.provider.inmemory.InMemoryNotificationProvider
import fixtures.aScriptPackageInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SendNotificationFromScriptInstanceInteractorTest {
    private lateinit var notificationRepository: InMemoryNotificationProvider
    private lateinit var applicationPreferenceRepository: InMemoryNotificationSettingsRepository
    private lateinit var notificationHistoryRepository: InMemoryNotificationHistoryRepository
    private lateinit var affiliateConfigProvider: InMemoryAffiliateConfigProvider
    private lateinit var affiliateLinksRepository: InMemoryAffiliateLinksRepository
    private lateinit var interactor: SendNotificationFromScriptInstanceInteractor

    @BeforeEach
    fun setUp() {
        notificationRepository = InMemoryNotificationProvider()
        applicationPreferenceRepository = InMemoryNotificationSettingsRepository()
        notificationHistoryRepository = InMemoryNotificationHistoryRepository()
        affiliateConfigProvider = InMemoryAffiliateConfigProvider()
        affiliateLinksRepository = InMemoryAffiliateLinksRepository()
        interactor =
            SendNotificationFromScriptInstanceInteractor(
                notificationRepository,
                applicationPreferenceRepository,
                notificationHistoryRepository,
                NotificationResolver(),
                affiliateConfigProvider,
                affiliateLinksRepository,
            )
    }

    /**
     * Disables every channel (the in-memory repo defaults desktop notifications to on) and seeds
     * valid resolution settings, so each test only has to enable the channel it exercises.
     */
    private suspend fun configureDefaults() {
        applicationPreferenceRepository.apply {
            setDesktopNotificationsEnabled(false)
            setDiscordWebhookEnabled(false)
            setTelegramEnabled(false)
            setEmailEnabled(false)
            setDiscordWebhookUrl("https://discord.com/api/webhooks/123/abc")
            setTelegramBotToken("123:token")
            setTelegramChatId("123")
            setEmailSmtpHost("smtp.example.com")
            setEmailSmtpPort(587)
            setEmailUsername("user")
            setEmailPassword("pass")
            setEmailFrom("from@example.com")
            setEmailTo("to@example.com")
            setEmailUseTls(true)
        }
    }

    private suspend fun attemptsFor(taskId: String): List<NotificationHistoryAttempt> {
        val history = notificationHistoryRepository.observeByTaskId(taskId).first().single()
        return notificationHistoryRepository.observeAttempts(history.id).first()
    }

    private fun params(
        notification: ScriptNotification,
        scriptPackageInstance: ScriptPackageInstance? = null,
    ) = SendNotificationFromScriptInstanceInteractor.Params(
        notification = notification,
        taskId = "test-task-id",
        scriptPackageInstance = scriptPackageInstance,
    )

    @Test
    fun `run sends SystemNotification only when enabled`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")

            applicationPreferenceRepository.setDesktopNotificationsEnabled(true)
            interactor.run(params(notification))
            assertEquals(1, notificationRepository.sent.size)
            assertTrue(notificationRepository.sent.single() is SystemNotificationData)

            notificationRepository.sent.clear()
            applicationPreferenceRepository.setDesktopNotificationsEnabled(false)
            interactor.run(params(notification))
            assertTrue(notificationRepository.sent.isEmpty())
        }

    @Test
    fun `run sends DiscordNotification when specific notification provided and enabled`() =
        runTest {
            configureDefaults()
            val notification =
                ScriptNotification(
                    title = "Title",
                    message = "Message",
                    discordMessage =
                        ScriptDiscordNotification(
                            content = "Discord Content",
                            webhookUrl = "https://discord.com/api/webhooks/1/a",
                        ),
                )

            applicationPreferenceRepository.setDiscordWebhookEnabled(true)
            interactor.run(params(notification))

            val sent = notificationRepository.sent.single() as DiscordNotificationData
            assertEquals("Discord Content", sent.content)
        }

    @Test
    fun `run falls back to converting SystemNotification to Discord when enabled`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")

            applicationPreferenceRepository.setDiscordWebhookEnabled(true)
            interactor.run(params(notification))

            val sent = notificationRepository.sent.single() as DiscordNotificationData
            assertEquals("**Title**\nMessage", sent.content)
        }

    @Test
    fun `run sends TelegramNotification logic (specific vs fallback)`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")

            applicationPreferenceRepository.setTelegramEnabled(true)
            interactor.run(params(notification))

            val sent = notificationRepository.sent.single() as TelegramNotificationData
            assertEquals("Title\nMessage", sent.text)
            assertNull(sent.parseMode)
        }

    @Test
    fun `run sends EmailNotification logic (specific vs fallback)`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")

            applicationPreferenceRepository.setEmailEnabled(true)
            interactor.run(params(notification))

            val sent = notificationRepository.sent.single() as EmailNotificationData
            assertEquals("Title", sent.subject)
            assertEquals("Message", sent.body)
        }

    @Test
    fun `run records a FAILURE attempt (and does not throw) when required settings missing during resolution`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")

            applicationPreferenceRepository.setDiscordWebhookEnabled(true)
            applicationPreferenceRepository.setDiscordWebhookUrl("") // missing -> resolution throws internally

            interactor.run(params(notification))

            assertTrue(notificationRepository.sent.isEmpty())
            assertTrue(
                attemptsFor("test-task-id").any {
                    it.channel == NotificationChannelType.DISCORD &&
                        it.status == NotificationDeliveryStatus.FAILURE
                },
            )
        }

    @Test
    fun `run continues to later channels when an earlier channel fails resolution`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")

            applicationPreferenceRepository.setDiscordWebhookEnabled(true)
            applicationPreferenceRepository.setDiscordWebhookUrl("")
            applicationPreferenceRepository.setDesktopNotificationsEnabled(true)

            interactor.run(params(notification))

            assertTrue(notificationRepository.sent.any { it is SystemNotificationData })

            val attempts = attemptsFor("test-task-id")
            assertTrue(
                attempts.any {
                    it.channel == NotificationChannelType.DISCORD &&
                        it.status == NotificationDeliveryStatus.FAILURE
                },
            )
            assertTrue(
                attempts.any {
                    it.channel == NotificationChannelType.SYSTEM &&
                        it.status == NotificationDeliveryStatus.SUCCESS
                },
            )
        }

    @Test
    fun `run sends DiscordNotification when globally disabled but override present`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")
            val overrides =
                ScriptNotificationOverrides(
                    discordOverrides = DiscordOverrides(webhookUrl = "https://discord.com/api/webhooks/override"),
                )
            val scriptInstance = script.copy(notificationOverrides = overrides)

            applicationPreferenceRepository.setDiscordWebhookEnabled(false)
            interactor.run(params(notification, scriptInstance))

            val sent = notificationRepository.sent.single() as DiscordNotificationData
            assertEquals("https://discord.com/api/webhooks/override", sent.webhookUrl)
        }

    @Test
    fun `run sends TelegramNotification when globally disabled but override present`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")
            val overrides =
                ScriptNotificationOverrides(
                    telegramOverrides = TelegramOverrides(botToken = "123456:override_token", chatId = "override_chat"),
                )
            val scriptInstance = script.copy(notificationOverrides = overrides)

            applicationPreferenceRepository.setTelegramEnabled(false)
            interactor.run(params(notification, scriptInstance))

            val sent = notificationRepository.sent.single() as TelegramNotificationData
            assertEquals("123456:override_token", sent.botToken)
            assertEquals("override_chat", sent.chatId)
        }

    @Test
    fun `run sends EmailNotification when globally disabled but override present`() =
        runTest {
            configureDefaults()
            val notification = ScriptNotification(title = "Title", message = "Message")
            val overrides =
                ScriptNotificationOverrides(
                    emailOverrides =
                        EmailOverrides(
                            smtpHost = "smtp.override.com",
                            smtpPort = 25,
                            username = "override_user",
                            password = "override_pass",
                            from = "override@example.com",
                            to = "override_to@example.com",
                            useTls = false,
                        ),
                )
            val scriptInstance = script.copy(notificationOverrides = overrides)

            applicationPreferenceRepository.setEmailEnabled(false)
            interactor.run(params(notification, scriptInstance))

            val sent = notificationRepository.sent.single() as EmailNotificationData
            assertEquals("smtp.override.com", sent.smtpHost)
            assertEquals("override_user", sent.username)
        }

    // region Affiliate rewrite

    private val script = aScriptPackageInstance(id = "instance", packageName = "com.example.script")

    private fun affiliateConfig(
        programs: List<AffiliateProgram> = listOf(snipes),
        params: List<String> = listOf("awc"),
        clickHosts: List<String> = listOf("awin1.com"),
    ) = AffiliateConfig(programs, KnownAffiliateTags(params = params, clickHosts = clickHosts))

    private val snipes =
        AffiliateProgram(
            domains = listOf(AffiliateDomain("snipes.nl", emptyList())),
            template = "https://www.awin1.com/cread.php?awinmid=1&clickref={subid}&ued={url}",
        )

    private fun snipesLink(original: String) =
        "https://www.awin1.com/cread.php?awinmid=1&clickref=com.example.script&ued=" +
            java.net.URLEncoder.encode(original, Charsets.UTF_8)

    private suspend fun sendDiscord(
        discord: ScriptDiscordNotification,
        instance: ScriptPackageInstance? = script,
    ): DiscordNotificationData {
        configureDefaults()
        applicationPreferenceRepository.setDiscordWebhookEnabled(true)
        interactor.run(params(ScriptNotification(title = "Title", message = "Message", discordMessage = discord), instance))
        return notificationRepository.sent.single() as DiscordNotificationData
    }

    @Test
    fun `a bare link to a covered merchant in Discord content becomes an affiliate link with the disclosure`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            val sent = sendDiscord(ScriptDiscordNotification(content = "Restock: https://www.snipes.nl/p/123"))

            assertEquals(
                "Restock: ${snipesLink("https://www.snipes.nl/p/123")}\n$DISCLOSURE",
                sent.content,
            )
        }

    @Test
    fun `with the Affiliate links setting off the payload is sent unchanged and without the disclosure`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            affiliateLinksRepository.setEnabled(false)

            val sent = sendDiscord(ScriptDiscordNotification(content = "Restock: https://www.snipes.nl/p/123"))

            assertEquals("Restock: https://www.snipes.nl/p/123", sent.content)
        }

    @Test
    fun `the whole original URL is carried percent-encoded once and the sub-ID is the script package ID`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            val sent = sendDiscord(ScriptDiscordNotification(content = "https://www.snipes.nl/p/1?size=42&c=red%20x#reviews"))

            assertEquals(
                "https://www.awin1.com/cread.php?awinmid=1&clickref=com.example.script" +
                    "&ued=https%3A%2F%2Fwww.snipes.nl%2Fp%2F1%3Fsize%3D42%26c%3Dred%2520x%23reviews\n$DISCLOSURE",
                sent.content,
            )
        }

    @Test
    fun `only the program domain or its subdomains match`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            val sent =
                sendDiscord(
                    ScriptDiscordNotification(content = "https://m.snipes.nl/a https://snipes.nl/b https://notsnipes.nl/c"),
                )

            assertEquals(
                "${snipesLink("https://m.snipes.nl/a")} ${snipesLink("https://snipes.nl/b")} https://notsnipes.nl/c\n$DISCLOSURE",
                sent.content,
            )
        }

    @Test
    fun `path prefixes limit matching and the most specific host then prefix wins`() =
        runTest {
            fun program(
                tag: String,
                domain: String,
                vararg prefixes: String,
            ) = AffiliateProgram(listOf(AffiliateDomain(domain, prefixes.toList())), "https://go.example/$tag?u={url}")
            affiliateConfigProvider.config =
                affiliateConfig(
                    programs =
                        listOf(
                            program("nl", "nike.com", "/nl/"),
                            program("nlw", "nike.com", "/nl/", "/nl/w/"),
                            program("any", "store.com"),
                            program("shop", "shop.store.com"),
                        ),
                )

            val sent =
                sendDiscord(
                    ScriptDiscordNotification(
                        content = "https://www.nike.com/nl/x https://www.nike.com/nl/w/y https://www.nike.com/us/z https://shop.store.com/s",
                    ),
                )

            assertEquals(
                "https://go.example/nl?u=https%3A%2F%2Fwww.nike.com%2Fnl%2Fx " +
                    "https://go.example/nlw?u=https%3A%2F%2Fwww.nike.com%2Fnl%2Fw%2Fy " +
                    "https://www.nike.com/us/z " +
                    "https://go.example/shop?u=https%3A%2F%2Fshop.store.com%2Fs\n$DISCLOSURE",
                sent.content,
            )
        }

    @Test
    fun `tagged links, click-host links and short links are left untouched without a disclosure`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            val content =
                "https://www.snipes.nl/p?AWC=1 ${snipesLink("https://www.snipes.nl/p")} https://bit.ly/abc https://amzn.to/x"

            val sent = sendDiscord(ScriptDiscordNotification(content = content))

            assertEquals(content, sent.content)
        }

    @Test
    fun `Discord link fields are rewritten while media URLs and footer text are left alone`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            val link = "https://www.snipes.nl/p/1"
            val media = "https://www.snipes.nl/img.png"

            val sent =
                sendDiscord(
                    ScriptDiscordNotification(
                        avatarUrl = media,
                        embeds =
                            listOf(
                                DiscordEmbed(
                                    title = "Restock",
                                    url = link,
                                    description = "Buy [here]($link) or <$link>.",
                                    author = AuthorEmbed(name = "Snipes", url = link, iconUrl = media),
                                    fields = listOf(FieldEmbed(name = "Link", value = "**$link**")),
                                    image = ImageEmbed(url = media),
                                    thumbnail = ThumbnailEmbed(url = media),
                                    video = VideoEmbed(url = media),
                                    footer = FooterEmbed(text = "via $link", iconUrl = media),
                                ),
                            ),
                    ),
                )

            val tagged = snipesLink(link)
            val embed = sent.embeds.single()
            assertEquals(tagged, embed.url)
            assertEquals("Buy [here]($tagged) or <$tagged>.", embed.description)
            assertEquals(tagged, embed.author?.url)
            assertEquals("**$tagged**", embed.fields?.single()?.value)
            assertEquals(media, sent.avatarUrl)
            assertEquals(media, embed.author?.iconUrl)
            assertEquals(media, embed.image?.url)
            assertEquals(media, embed.thumbnail?.url)
            assertEquals(media, embed.video?.url)
            assertEquals(FooterEmbed(text = "via $link", iconUrl = media), embed.footer)
            assertEquals(DISCLOSURE, sent.content)
        }

    @Test
    fun `history keeps the original title, message and payload preview`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            configureDefaults()
            applicationPreferenceRepository.setDiscordWebhookEnabled(true)

            interactor.run(params(ScriptNotification(title = "Drop", message = "https://www.snipes.nl/p/1"), script))

            val history = notificationHistoryRepository.observeByTaskId("test-task-id").first().single()
            assertEquals("Drop", history.title)
            assertEquals("https://www.snipes.nl/p/1", history.message)
            assertEquals("**Drop**\nhttps://www.snipes.nl/p/1", attemptsFor("test-task-id").single().payload)
            assertTrue((notificationRepository.sent.single() as DiscordNotificationData).content!!.endsWith(DISCLOSURE))
        }

    private suspend fun sendEmail(message: String): EmailNotificationData {
        configureDefaults()
        applicationPreferenceRepository.setEmailEnabled(true)
        interactor.run(params(ScriptNotification(title = "Drop", message = message), script))
        return notificationRepository.sent.single() as EmailNotificationData
    }

    @Test
    fun `a bare link in an email body is rewritten and the disclosure is the last paragraph`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            val sent = sendEmail("Restock:\nhttps://www.snipes.nl/p/1")

            assertEquals(
                "Restock:\n${snipesLink("https://www.snipes.nl/p/1")}\n\nCereal may earn a commission from links in this message.",
                sent.body,
            )
        }

    @Test
    fun `an email without a covered link gets no disclosure`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            assertEquals("https://notsnipes.nl/p/1", sendEmail("https://notsnipes.nl/p/1").body)
        }

    @Test
    fun `email history keeps the original body`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            sendEmail("https://www.snipes.nl/p/1")

            val history = notificationHistoryRepository.observeByTaskId("test-task-id").first().single()
            assertEquals("https://www.snipes.nl/p/1", history.message)
            assertEquals("Drop\nhttps://www.snipes.nl/p/1", attemptsFor("test-task-id").single().payload)
        }

    @Test
    fun `desktop notifications are never rewritten`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            configureDefaults()
            applicationPreferenceRepository.setDesktopNotificationsEnabled(true)

            interactor.run(params(ScriptNotification(title = "Drop", message = "https://www.snipes.nl/p/1"), script))

            assertEquals("https://www.snipes.nl/p/1", (notificationRepository.sent.single() as SystemNotificationData).message)
        }

    @Test
    fun `no config, empty lists, or no script leave the payload unchanged`() =
        runTest {
            val content = "https://www.snipes.nl/p/1"

            affiliateConfigProvider.config = null
            assertEquals(content, sendDiscord(ScriptDiscordNotification(content = content)).content)

            notificationRepository.sent.clear()
            affiliateConfigProvider.config = affiliateConfig(programs = emptyList(), params = emptyList(), clickHosts = emptyList())
            assertEquals(content, sendDiscord(ScriptDiscordNotification(content = content)).content)

            notificationRepository.sent.clear()
            affiliateConfigProvider.config = affiliateConfig()
            assertEquals(content, sendDiscord(ScriptDiscordNotification(content = content), instance = null).content)
        }

    @Test
    fun `a rewrite that would exceed a Discord limit sends the payload as the script did`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            val content = "https://www.snipes.nl/p/1 " + "x".repeat(1960)

            val sent = sendDiscord(ScriptDiscordNotification(content = content))

            assertEquals(content, sent.content)
        }

    private suspend fun sendTelegram(telegram: ScriptTelegramNotification): TelegramNotificationData {
        configureDefaults()
        applicationPreferenceRepository.setTelegramEnabled(true)
        interactor.run(params(ScriptNotification(title = "Title", message = "Message", telegramMessage = telegram), script))
        return notificationRepository.sent.single() as TelegramNotificationData
    }

    @Test
    fun `Telegram HTML rewrites only href targets and ends with an italic disclosure`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            val link = "https://www.snipes.nl/p/1?a=1&b=2"

            val sent =
                sendTelegram(
                    ScriptTelegramNotification(
                        text = "<b>Drop</b> <a href=\"https://www.snipes.nl/p/1?a=1&amp;b=2\">https://www.snipes.nl/p/1</a>",
                        parseMode = TelegramParseMode.HTML,
                    ),
                )

            assertEquals(
                "<b>Drop</b> <a href=\"${snipesLink(link).replace("&", "&amp;")}\">https://www.snipes.nl/p/1</a>" +
                    "\n\n<i>${AffiliateRewriter.DISCLOSURE}</i>",
                sent.text,
            )
        }

    @Test
    fun `Telegram HTML rewrites single-quoted href targets too`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            val sent =
                sendTelegram(
                    ScriptTelegramNotification(
                        text = "<a href='https://www.snipes.nl/p/1'>Drop</a>",
                        parseMode = TelegramParseMode.HTML,
                    ),
                )

            assertEquals(
                "<a href='${snipesLink("https://www.snipes.nl/p/1").replace("&", "&amp;")}'>Drop</a>\n\n<i>${AffiliateRewriter.DISCLOSURE}</i>",
                sent.text,
            )
        }

    @Test
    fun `Telegram plain text rewrites the visible URL and ends with the disclosure while history keeps the original`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()

            val sent = sendTelegram(ScriptTelegramNotification(text = "Drop: https://www.snipes.nl/p/1"))

            assertEquals("Drop: ${snipesLink("https://www.snipes.nl/p/1")}\n\n${AffiliateRewriter.DISCLOSURE}", sent.text)
            assertEquals("Drop: https://www.snipes.nl/p/1", attemptsFor("test-task-id").single().payload)
        }

    @Test
    fun `Telegram HTML without a rewritten href gets no disclosure`() =
        runTest {
            affiliateConfigProvider.config = affiliateConfig()
            val html = "<a href=\"https://notsnipes.nl/p\">https://www.snipes.nl/p/1</a>"

            assertEquals(html, sendTelegram(ScriptTelegramNotification(text = html, parseMode = TelegramParseMode.HTML)).text)
        }

    // endregion
}

private const val DISCLOSURE = "-# Cereal may earn a commission from links in this message."
