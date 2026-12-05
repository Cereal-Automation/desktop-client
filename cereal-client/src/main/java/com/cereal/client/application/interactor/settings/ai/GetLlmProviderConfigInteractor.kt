package com.cereal.client.application.interactor.settings.ai

import com.cereal.client.application.FlowInteractor
import com.cereal.client.domain.model.llm.LlmConnection
import com.cereal.client.domain.repository.LlmProviderConfigRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Reads the user's saved [LlmConnection] once, emitting `null` when provider is "None". A
 * [FlowInteractor] only because a one-shot [com.cereal.client.application.Interactor] can't return null.
 */
@OptIn(FlowPreview::class)
class GetLlmProviderConfigInteractor(
    private val llmProviderConfigRepository: LlmProviderConfigRepository,
) : FlowInteractor<LlmConnection?, FlowInteractor.None>() {
    override suspend fun run(params: None): Flow<LlmConnection?> = flow { emit(llmProviderConfigRepository.get()) }
}
