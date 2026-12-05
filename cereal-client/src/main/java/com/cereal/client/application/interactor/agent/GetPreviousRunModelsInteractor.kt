package com.cereal.client.application.interactor.agent

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.llm.LlmModelId
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.repository.ScriptInstanceRepository

/**
 * The AI model of [Params.agent]'s most recently saved task setup per entry (variant id, null for the default
 * entry): what the Home composer starts on, so a goal run keeps the previous run's model across restarts, including
 * one changed later through Edit. An entry whose latest setup has no model is left out.
 */
class GetPreviousRunModelsInteractor(
    private val scriptInstanceRepository: ScriptInstanceRepository,
) : Interactor<Map<String?, LlmModelId>, GetPreviousRunModelsInteractor.Params>() {
    override suspend fun run(params: Params): Map<String?, LlmModelId> =
        buildMap {
            scriptInstanceRepository
                .getScriptPackageInstances(params.agent.manifest.packageName)
                .groupBy { it.variantId }
                .forEach { (variantId, setups) -> setups.maxBy { it.updatedAt }.model?.let { put(variantId, it) } }
        }

    data class Params(
        val agent: ScriptPackage,
    )
}
