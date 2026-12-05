package com.cereal.client.domain.model.llm

import com.cereal.client.domain.model.exception.InvalidLlmProviderConfigException
import com.cereal.client.domain.model.script.configuration.Secret
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LlmConnectionTest {
    @Test
    fun `Anthropic defaults to its base URL`() {
        assertEquals("https://api.anthropic.com/v1", LlmProviderType.ANTHROPIC.defaultBaseUrl)
    }

    @Test
    fun `OpenAI-compatible defaults to the OpenAI base URL`() {
        assertEquals("https://api.openai.com/v1", LlmProviderType.OPENAI_COMPATIBLE.defaultBaseUrl)
    }

    @Test
    fun `of builds a connection from form input`() {
        val config =
            LlmConnection.of(
                provider = LlmProviderType.ANTHROPIC,
                baseUrl = " https://api.anthropic.com/v1/ ",
                apiKey = "sk-ant-1",
            )

        assertEquals(LlmProviderType.ANTHROPIC, config.provider)
        assertEquals("https://api.anthropic.com/v1", config.baseUrl.value)
        assertEquals(Secret("sk-ant-1"), config.apiKey)
    }

    @Test
    fun `of rejects a non-http base URL`() {
        val error =
            assertThrows<InvalidLlmProviderConfigException> {
                LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "ftp://localhost:11434", "")
            }
        assertEquals(LlmConnection.Field.BASE_URL, error.field)
    }

    @Test
    fun `of rejects a base URL without a host`() {
        val error =
            assertThrows<InvalidLlmProviderConfigException> {
                LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "http:localhost", "")
            }
        assertEquals(LlmConnection.Field.BASE_URL, error.field)
    }

    @Test
    fun `Anthropic requires an API key`() {
        val error =
            assertThrows<InvalidLlmProviderConfigException> {
                LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", " ")
            }
        assertEquals(LlmConnection.Field.API_KEY, error.field)
    }

    @Test
    fun `OpenAI-compatible accepts a missing API key`() {
        val config = LlmConnection.of(LlmProviderType.OPENAI_COMPATIBLE, "http://localhost:11434/v1", "")

        assertNull(config.apiKey)
    }

    @Test
    fun `toString never shows the API key`() {
        val config = LlmConnection.of(LlmProviderType.ANTHROPIC, "https://api.anthropic.com/v1", "sk-ant-secret")

        assert("sk-ant-secret" !in config.toString())
    }
}
