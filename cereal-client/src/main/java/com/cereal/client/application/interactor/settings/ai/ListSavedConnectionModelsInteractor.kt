package com.cereal.client.application.interactor.settings.ai

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.llm.LlmModel
import com.cereal.client.domain.model.llm.LlmProviderType
import com.cereal.client.domain.provider.LlmProvider
import com.cereal.client.domain.repository.LlmProviderConfigRepository

/**
 * A task setup's model field: reads the saved connection and lists its models. Returns [SavedConnectionModels.None]
 * without a saved connection; a failed list call throws its
 * [com.cereal.client.domain.model.exception.LlmCallException].
 */
class ListSavedConnectionModelsInteractor(
    private val llmProviderConfigRepository: LlmProviderConfigRepository,
    private val llmProvider: LlmProvider,
) : Interactor<SavedConnectionModels, Interactor.None>() {
    override suspend fun run(params: None): SavedConnectionModels {
        val connection = llmProviderConfigRepository.get() ?: return SavedConnectionModels.None
        // LlmConnection guarantees a host.
        return SavedConnectionModels.Listed(connection.provider, connection.baseUrl.host.orEmpty(), llmProvider.listModels(connection))
    }
}

sealed interface SavedConnectionModels {
    /** No AI provider is set up. */
    data object None : SavedConnectionModels

    /** The saved connection's [provider] and [host], for naming it, and the [models] it offers. */
    data class Listed(
        val provider: LlmProviderType,
        val host: String,
        val models: List<LlmModel>,
    ) : SavedConnectionModels
}
