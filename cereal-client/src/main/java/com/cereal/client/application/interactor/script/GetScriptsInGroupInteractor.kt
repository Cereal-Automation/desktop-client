package com.cereal.client.application.interactor.script

import com.cereal.client.application.FlowInteractor
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.repository.ScriptInstanceRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow

/** The task setups in a group. Leaves out their tasks on purpose: those change many times a second while scripts run. */
@OptIn(FlowPreview::class)
class GetScriptsInGroupInteractor(
    private val scriptInstanceRepository: ScriptInstanceRepository,
) : FlowInteractor<List<ScriptPackageInstance>, GetScriptsInGroupInteractor.Params>() {
    override suspend fun run(params: Params): Flow<List<ScriptPackageInstance>> = scriptInstanceRepository.getScriptPackageInstancesInGroupFlow(params.groupId)

    data class Params(
        val groupId: String,
    )
}
