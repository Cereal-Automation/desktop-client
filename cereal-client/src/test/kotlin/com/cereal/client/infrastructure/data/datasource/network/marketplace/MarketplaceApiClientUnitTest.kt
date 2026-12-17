package com.cereal.client.infrastructure.data.datasource.network.marketplace

import com.cereal.client.infrastructure.data.datasource.network.exception.ApiException
import com.cereal.client.infrastructure.data.datasource.network.marketplace.interceptor.AuthorizationInterceptor
import com.cereal.client.infrastructure.data.datasource.network.marketplace.request.GuestLoginRequestBody
import com.cereal.client.infrastructure.data.datasource.network.marketplace.request.LoginRequestBody
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertFailsWith

class MarketplaceApiClientUnitTest {
    private lateinit var mockWebServer: MockWebServer
    private lateinit var apiClient: MarketplaceApiClient
    private val tokenDataSource = mockk<AuthorizationInterceptor.TokenDataSource>()

    @BeforeEach
    fun setup() {
        mockWebServer = MockWebServer()
        mockWebServer.start()

        every { tokenDataSource.getToken() } returns "mock-token"

        apiClient =
            MarketplaceApiClient(
                url = mockWebServer.url("/").toString(),
                version = TEST_VERSION,
                tokenDataSource = tokenDataSource,
                enableLogging = true,
                verifySignature = false, // Disable signature verification for unit tests
            )
    }

    @AfterEach
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `authenticateGuest sends correct request and returns valid response`() =
        runTest {
            // Given
            val deviceId = UUID.randomUUID().toString()
            val requestBody = GuestLoginRequestBody(deviceId)
            val expectedToken = "guest-token-123"
            val jsonResponse =
                """
                {
                    "token": "$expectedToken",
                    "user": {
                        "id": "user-id",
                        "username": "guest-user",
                        "name": "Guest User",
                        "email": "guest@example.com",
                        "key": "user-key",
                        "is_guest": true
                    }
                }
                """.trimIndent()

            mockWebServer.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(jsonResponse),
            )

            // When
            val response = apiClient.authenticateGuest(requestBody)

            // Then
            val recordedRequest = mockWebServer.takeRequest()
            assertEquals("/api/auth/guest-token", recordedRequest.path)
            assertEquals("POST", recordedRequest.method)
            assertEquals(expectedToken, response.token)
        }

    @Test
    fun `authenticate surfaces a two-factor 422 as ApiException with twoFactorRequired`() =
        runTest {
            mockWebServer.enqueue(
                MockResponse()
                    .setResponseCode(422)
                    .setBody("""{"message":"Two-factor authentication code required.","two_factor_required":true}"""),
            )

            val exception =
                assertFailsWith<ApiException> {
                    apiClient.authenticate(LoginRequestBody("alice@example.com", "secret", "device"))
                }

            assertTrue(exception.twoFactorRequired)
            assertEquals(422, exception.httpStatus)
            assertEquals("Two-factor authentication code required.", exception.message)
            // No second factor yet: the optional fields stay out of the JSON.
            val body = mockWebServer.takeRequest().body.readUtf8()
            assertFalse(body.contains("code"), body)
        }

    @Test
    fun `authenticate sends the second factor and an ordinary 422 is not a two-factor prompt`() =
        runTest {
            mockWebServer.enqueue(
                MockResponse()
                    .setResponseCode(422)
                    .setBody("""{"message":"The email field is required.","errors":["The email field is required."]}"""),
            )

            val exception =
                assertFailsWith<ApiException> {
                    apiClient.authenticate(LoginRequestBody("alice@example.com", "secret", "device", recoveryCode = "aaaa-bbbb"))
                }

            assertFalse(exception.twoFactorRequired)
            val body = mockWebServer.takeRequest().body.readUtf8()
            assertTrue(body.contains("\"recovery_code\":\"aaaa-bbbb\""), body)
        }

    @Test
    fun `requests carry the client version header`() =
        runTest {
            mockWebServer.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("[]"),
            )

            apiClient.getFreeScripts()

            val recordedRequest = mockWebServer.takeRequest()
            assertEquals(TEST_VERSION, recordedRequest.getHeader("X-Client-Version"))
        }

    private companion object {
        const val TEST_VERSION = "1.2.3"
    }
}
