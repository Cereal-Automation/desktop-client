package com.cereal.client.domain.model.llm

import com.cereal.client.domain.model.exception.InvalidLlmProviderConfigException
import com.cereal.client.domain.model.script.configuration.Secret
import com.cereal.client.domain.model.url.WebUrl

/**
 * The user's app-wide AI connection (Settings → AI): which API, where it lives and how to authenticate.
 * Everything a call needs except the model, which each task setup picks. One per Cereal user; none saved
 * means provider "None".
 *
 * The base URL is an http(s) URL with a host and [LlmProviderType.requiresApiKey] providers carry a key;
 * violations throw [InvalidLlmProviderConfigException] naming the offending field. [toString] masks the
 * key (see [Secret]).
 */
data class LlmConnection(
    val provider: LlmProviderType,
    val baseUrl: WebUrl,
    val apiKey: Secret?,
) {
    /** [baseUrl]'s host, never blank. */
    val host: String = baseUrl.host?.takeIf { it.isNotBlank() } ?: throw InvalidLlmProviderConfigException(Field.BASE_URL, INVALID_BASE_URL)

    init {
        if (provider.requiresApiKey && apiKey?.reveal().isNullOrBlank()) {
            throw InvalidLlmProviderConfigException(Field.API_KEY, MISSING_API_KEY)
        }
    }

    enum class Field { BASE_URL, API_KEY }

    companion object {
        private const val INVALID_BASE_URL = "Enter an http:// or https:// base URL."
        private const val MISSING_API_KEY = "This provider needs an API key."

        /**
         * Builds a connection from raw form input: trims everything, drops trailing slashes from the base
         * URL, and treats a blank key as no key.
         */
        fun of(
            provider: LlmProviderType,
            baseUrl: String,
            apiKey: String,
        ): LlmConnection =
            LlmConnection(
                provider = provider,
                baseUrl =
                    WebUrl.parse(baseUrl.trim().trimEnd('/'))
                        ?: throw InvalidLlmProviderConfigException(Field.BASE_URL, INVALID_BASE_URL),
                apiKey = apiKey.trim().takeIf { it.isNotEmpty() }?.let(::Secret),
            )
    }
}
