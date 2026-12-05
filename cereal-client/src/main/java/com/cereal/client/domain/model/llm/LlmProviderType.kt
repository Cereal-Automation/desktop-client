package com.cereal.client.domain.model.llm

/**
 * The LLM API a user can configure in Settings → AI. "None" is the absence of a saved
 * [LlmConnection], not a value here.
 *
 * @param defaultBaseUrl pre-filled in the form when the provider is chosen. Endpoints are appended to
 *   it (`{baseUrl}/models`, `{baseUrl}/messages`), so it carries the API version segment.
 * @param requiresApiKey whether a config without a key is invalid (local OpenAI-compatible servers
 *   such as Ollama or LM Studio need none).
 */
enum class LlmProviderType(
    val defaultBaseUrl: String,
    val requiresApiKey: Boolean,
) {
    ANTHROPIC(
        defaultBaseUrl = "https://api.anthropic.com/v1",
        requiresApiKey = true,
    ),
    OPENAI_COMPATIBLE(
        defaultBaseUrl = "https://api.openai.com/v1",
        requiresApiKey = false,
    ),
}
