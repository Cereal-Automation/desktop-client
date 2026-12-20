package com.cereal.client.infrastructure.provider

import com.cereal.client.domain.model.affiliate.AffiliateConfig
import com.cereal.client.domain.model.affiliate.AffiliateDomain
import com.cereal.client.domain.model.affiliate.AffiliateProgram
import com.cereal.client.domain.model.affiliate.KnownAffiliateTags
import com.cereal.client.infrastructure.data.datasource.database.integration.RoomUserDatabaseTestBase
import com.cereal.client.infrastructure.data.datasource.database.room.RoomKeyValueDataSource
import com.cereal.client.infrastructure.data.datasource.network.RealMarketplaceDataSource
import com.cereal.client.infrastructure.data.datasource.network.marketplace.MarketplaceApiClient
import com.cereal.client.infrastructure.data.datasource.network.marketplace.interceptor.AuthorizationInterceptor
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

/** The affiliate config fetch (signed, MockWebServer) and its cache (real Room `KeyValueDataSource`). */
class AffiliateConfigProviderImplTest : RoomUserDatabaseTestBase() {
    private val server = MockWebServer().apply { start() }
    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @AfterEach
    fun tearDown() = server.shutdown()

    private fun keyValueDataSource() = RoomKeyValueDataSource(roomDatabases)

    private fun provider() =
        AffiliateConfigProviderImpl(
            RealMarketplaceDataSource(
                MarketplaceApiClient(
                    url = server.url("/").toString(),
                    version = "2.0.0",
                    publicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded),
                    tokenDataSource =
                        object : AuthorizationInterceptor.TokenDataSource {
                            override fun getToken() = "guest-token"
                        },
                ),
            ),
            keyValueDataSource(),
        )

    /** Serves [body] with a valid signature over the request's salt, as the Web app does. */
    private fun serveSigned(body: String) {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val salt = request.getHeader("X-Salt")!!
                    val signature =
                        Signature.getInstance("SHA256withRSA").run {
                            initSign(keyPair.private)
                            update(salt.toByteArray() + Base64.getEncoder().encode(body.toByteArray()))
                            Base64.getEncoder().encodeToString(sign())
                        }
                    return MockResponse().setBody(body).setHeader("X-Signature", signature)
                }
            }
    }

    private suspend fun seedCache(raw: String) = keyValueDataSource().setStringByKey(AffiliateConfigProviderImpl.CACHE_KEY, raw)

    private val nikeJson =
        """
        {
          "programs": [{ "domains": [{ "domain": "nike.com", "pathPrefixes": ["/nl/"] }], "template": "https://n.example/?ref={subid}&u={url}" }],
          "knownTags": { "params": ["awc"], "clickHosts": ["awin1.com"] }
        }
        """.trimIndent()

    private val nikeConfig =
        AffiliateConfig(
            programs = listOf(AffiliateProgram(listOf(AffiliateDomain("nike.com", listOf("/nl/"))), "https://n.example/?ref={subid}&u={url}")),
            knownTags = KnownAffiliateTags(params = listOf("awc"), clickHosts = listOf("awin1.com")),
        )

    private val snipesJson =
        """
        {
          "programs": [{ "domains": [{ "domain": "snipes.nl" }], "template": "https://s.example/?u={url}" }],
          "knownTags": { "params": [], "clickHosts": [] }
        }
        """.trimIndent()

    private val snipesConfig =
        AffiliateConfig(
            programs = listOf(AffiliateProgram(listOf(AffiliateDomain("snipes.nl", emptyList())), "https://s.example/?u={url}")),
            knownTags = KnownAffiliateTags(params = emptyList(), clickHosts = emptyList()),
        )

    @Test
    fun `a successful fetch replaces the cached config, also for the next app start`() =
        runTest {
            seedCache(snipesJson)
            serveSigned(nikeJson)

            provider().refresh()

            assertEquals("/api/affiliate/config", server.takeRequest().path)
            assertEquals(nikeConfig, provider().getConfig())
        }

    @Test
    fun `a failed fetch keeps the cached config`() =
        runTest {
            seedCache(snipesJson)
            server.enqueue(MockResponse().setResponseCode(500))

            val provider = provider()
            provider.refresh()

            assertEquals(snipesConfig, provider.getConfig())
        }

    @Test
    fun `an unauthorized fetch keeps the cached config and does not throw`() =
        runTest {
            seedCache(snipesJson)
            server.enqueue(MockResponse().setResponseCode(401))

            provider().refresh()

            assertEquals(snipesConfig, provider().getConfig())
        }

    @Test
    fun `a response with a bad signature keeps the cached config`() =
        runTest {
            seedCache(snipesJson)
            server.enqueue(MockResponse().setBody(nikeJson).setHeader("X-Signature", "AAAA"))

            provider().refresh()

            assertEquals(snipesConfig, provider().getConfig())
        }

    @Test
    fun `without a cached config there is no config`() =
        runTest {
            assertNull(provider().getConfig())
        }

    @Test
    fun `a cached config that does not parse fails open to no config`() =
        runTest {
            seedCache("{ not json")

            assertNull(provider().getConfig())
        }

    @Test
    fun `unknown fields are ignored and a program with an unknown placeholder is skipped`() =
        runTest {
            seedCache(
                """
                {
                  "version": 3,
                  "programs": [
                    { "domains": [{ "domain": "snipes.nl", "weight": 1 }], "template": "https://s.example/?u={url}", "network": "awin" },
                    { "domains": [{ "domain": "nike.com" }], "template": "https://n.example/?u={url}&c={campaign}" }
                  ],
                  "knownTags": { "params": [], "clickHosts": [], "future": true }
                }
                """.trimIndent(),
            )

            assertEquals(snipesConfig, provider().getConfig())
        }
}
