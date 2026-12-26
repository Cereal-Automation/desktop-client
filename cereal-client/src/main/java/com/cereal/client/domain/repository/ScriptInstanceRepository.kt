package com.cereal.client.domain.repository

import com.cereal.client.domain.model.llm.LlmModelId
import com.cereal.client.domain.model.script.ChildScriptInstance
import com.cereal.client.domain.model.script.MainScriptInstance
import com.cereal.client.domain.model.script.ScriptInstance
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.task.ScriptPackageGroup
import kotlinx.coroutines.flow.Flow

interface ScriptInstanceRepository {
    suspend fun addChildScriptInstance(
        parentInstance: ScriptInstance,
        name: String,
        scriptInstance: ChildScriptInstance,
    )

    suspend fun deleteScriptPackageInstance(scriptPackageInstance: ScriptPackageInstance)

    suspend fun getScriptPackageInstancesInGroup(scriptPackageGroup: ScriptPackageGroup): List<ScriptPackageInstance>

    suspend fun getScriptPackageInstancesInGroupFlow(groupId: String): Flow<List<ScriptPackageInstance>>

    suspend fun updateScriptPackageInstanceGroup(
        scriptPackageInstance: ScriptPackageInstance,
        newGroupId: String,
    )

    /**
     * Replaces the configuration of a stored setup: main and child configurations, number of concurrent tasks and
     * notification overrides. Its id, group and createdAt keep their stored values.
     */
    suspend fun updateScriptPackageInstance(scriptPackageInstance: ScriptPackageInstance)

    /**
     * Stores [count] as the number of concurrent tasks of [scriptPackageInstance]. Unlike [updateScriptPackageInstance],
     * its existing tasks, running ones too, stay usable without being rebuilt.
     */
    suspend fun setNumberOfConcurrentTasks(
        scriptPackageInstance: ScriptPackageInstance,
        count: Int,
    )

    suspend fun addScriptPackageInstance(
        groupId: String,
        scriptPackageInstance: ScriptPackageInstance,
        mainScriptInstance: MainScriptInstance,
    )

    suspend fun getScriptPackageInstances(): List<ScriptPackageInstance>

    suspend fun getScriptPackageInstances(packageName: String): List<ScriptPackageInstance>

    suspend fun getScriptPackageInstance(id: String): ScriptPackageInstance

    /**
     * Only setup [id]'s AI model, for a per-call read that mustn't load the whole setup; null when none was picked.
     * Throws [com.cereal.client.application.exception.ScriptInstanceNotFoundException] when there is no such setup.
     */
    suspend fun getModel(id: String): LlmModelId?

    /**
     * Per entry of [packageName] (variant id, null for the default entry), the AI model of its most recently updated
     * setup; an entry whose latest setup has no model is left out. Loads no setups.
     */
    suspend fun getLatestModels(packageName: String): Map<String?, LlmModelId>

    suspend fun getScriptInstances(scriptPackageInstance: ScriptPackageInstance): List<ScriptInstance>
}
