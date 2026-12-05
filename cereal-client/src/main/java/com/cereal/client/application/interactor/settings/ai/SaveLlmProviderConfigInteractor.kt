package com.cereal.client.application.interactor.settings.ai

import com.cereal.client.application.Interactor
import com.cereal.client.application.SensitiveParams
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.model.llm.LlmProviderType
import com.cereal.client.domain.repository.LlmProviderConfigRepository

/**
 * Validates raw Settings → AI input into an [LlmConnection] and saves it, replacing any previous
 * one. Throws [com.cereal.client.domain.model.exception.InvalidLlmProviderConfigException] (nothing
 * saved) when the input is invalid. Makes no test call; [ConnectLlmProviderInteractor] tests first.
 */
class SaveLlmProviderConfigInteractor(
    private val llmProviderConfigRepository: LlmProviderConfigRepository,
) : Interactor<Unit, SaveLlmProviderConfigInteractor.Params>() {
    override suspend fun run(params: Params) {
        llmProviderConfigRepository.save(params.toConfig())
    }

    // NB: carries the API key — see [SensitiveParams].
    data class Params(
        val provider: LlmProviderType,
        val baseUrl: String,
        val apiKey: String,
    ) : SensitiveParams {
        /** The validated config; throws [com.cereal.client.domain.model.exception.InvalidLlmProviderConfigException]. */
        fun toConfig(): LlmConnection = LlmConnection.of(provider, baseUrl, apiKey)
    }
}
