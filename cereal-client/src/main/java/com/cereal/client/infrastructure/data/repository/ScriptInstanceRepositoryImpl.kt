package com.cereal.client.infrastructure.data.repository

import com.cereal.client.application.exception.ScriptInstanceNotFoundException
import com.cereal.client.domain.model.llm.LlmModelId
import com.cereal.client.domain.model.script.ChildScriptInstance
import com.cereal.client.domain.model.script.MainScriptInstance
import com.cereal.client.domain.model.script.ScriptInstance
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.task.ScriptPackageGroup
import com.cereal.client.domain.model.user.User
import com.cereal.client.domain.repository.ScriptInstanceRepository
import com.cereal.client.infrastructure.data.datasource.auth.UserSession
import com.cereal.client.infrastructure.data.datasource.database.ScriptInstanceDataSource
import com.cereal.client.infrastructure.data.datasource.filesystem.FileSystemScriptsDataSource
import com.cereal.client.infrastructure.data.datasource.network.SubscriptionDataSource
import com.cereal.client.infrastructure.data.datasource.network.getSupportUrlByPackageName
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import org.koin.core.component.KoinComponent

class ScriptInstanceRepositoryImpl(
    private val scriptInstanceDataSource: ScriptInstanceDataSource,
    private val fileSystemScriptsDataSource: FileSystemScriptsDataSource,
    private val userSession: UserSession,
    private val subscriptionDataSource: SubscriptionDataSource,
) : ScriptInstanceRepository,
    KoinComponent {
    override suspend fun updateScriptPackageInstanceGroup(
        scriptPackageInstance: ScriptPackageInstance,
        newGroupId: String,
    ) {
        val user = userSession.requireUser()
        scriptInstanceDataSource.updateScriptPackageInstanceGroup(user, scriptPackageInstance, newGroupId)
    }

    override suspend fun updateScriptPackageInstance(scriptPackageInstance: ScriptPackageInstance) {
        // Script scopes keep their script instance as source; close them so they are rebuilt on the new configuration.
        getScriptInstances(scriptPackageInstance).forEach {
            getKoin().getScopeOrNull(it.id)?.close()
        }
        scriptInstanceDataSource.updateScriptPackageInstance(userSession.requireUser(), scriptPackageInstance)
    }

    override suspend fun setNumberOfConcurrentTasks(
        scriptPackageInstance: ScriptPackageInstance,
        count: Int,
    ) {
        // The script scopes stay open: the tasks aren't rebuilt, and theirs are linked to them.
        scriptInstanceDataSource.updateScriptPackageInstance(userSession.requireUser(), scriptPackageInstance.copy(numberOfConcurrentTasks = count))
    }

    override suspend fun addScriptPackageInstance(
        groupId: String,
        scriptPackageInstance: ScriptPackageInstance,
        mainScriptInstance: MainScriptInstance,
    ) {
        scriptInstanceDataSource.addScriptPackageInstance(
            userSession.requireUser(),
            scriptPackageInstance,
            mainScriptInstance,
            groupId,
        )
    }

    override suspend fun addChildScriptInstance(
        parentInstance: ScriptInstance,
        name: String,
        scriptInstance: ChildScriptInstance,
    ) {
        scriptInstanceDataSource.addChildScript(
            userSession.requireUser(),
            name,
            scriptInstance,
            parentInstance.id,
        )
    }

    override suspend fun getScriptPackageInstancesInGroup(scriptPackageGroup: ScriptPackageGroup): List<ScriptPackageInstance> {
        val user = userSession.requireUser()
        val scriptPackageDefinitions =
            subscriptionDataSource.enrichByPackageName(
                fileSystemScriptsDataSource.getScriptDefinitions(user).first(),
            )
        return scriptInstanceDataSource
            .getScriptPackageInstancesInGroup(
                user,
                scriptPackageGroup.id,
                scriptPackageDefinitions,
            )
    }

    override suspend fun deleteScriptPackageInstance(scriptPackageInstance: ScriptPackageInstance) {
        getScriptInstances(scriptPackageInstance).forEach {
            getKoin().getScopeOrNull(it.id)?.close()
        }

        scriptInstanceDataSource.deleteScriptPackageInstance(
            userSession.requireUser(),
            scriptPackageInstance.id,
        )
        getKoin().getScopeOrNull(scriptPackageInstance.id)?.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun getScriptPackageInstancesInGroupFlow(groupId: String): Flow<List<ScriptPackageInstance>> {
        val user = userSession.requireUser()
        // Fetch the support-URL map once and reuse it across emissions rather than re-querying the
        // back end every time the filesystem definitions change.
        val supportUrlByPackageName = subscriptionDataSource.getSupportUrlByPackageName()
        val scriptDefinitionsFlow =
            fileSystemScriptsDataSource
                .getScriptDefinitions(user)
                .map { scriptPackages -> scriptPackages.toScriptPackagesByPackageName(supportUrlByPackageName) }

        return scriptDefinitionsFlow.flatMapLatest { scriptPackageDefinitions ->
            scriptInstanceDataSource
                .getScriptPackagesInGroupFlow(
                    user,
                    groupId,
                    scriptPackageDefinitions,
                )
        }
    }

    override suspend fun getScriptPackageInstances(): List<ScriptPackageInstance> {
        val user = userSession.requireUser()
        val scriptPackageDefinitions =
            subscriptionDataSource.enrichByPackageName(
                fileSystemScriptsDataSource.getScriptDefinitions(user).first(),
            )
        return scriptInstanceDataSource
            .getScriptPackageInstances(user, scriptPackageDefinitions)
    }

    // Only this package's definition: the data source then maps only its setups.
    override suspend fun getScriptPackageInstances(packageName: String): List<ScriptPackageInstance> {
        val user = userSession.requireUser()
        val definition = definitionFor(packageName, user) ?: return emptyList()
        return scriptInstanceDataSource.getScriptPackageInstances(user, mapOf(packageName to definition))
    }

    override suspend fun getScriptPackageInstance(id: String): ScriptPackageInstance {
        val user = userSession.requireUser()

        // First, get the package name for the script package
        val packageName =
            scriptInstanceDataSource.getScriptPackageNameById(user, id)
                ?: throw ScriptInstanceNotFoundException()

        val scriptPackageDefinition = definitionFor(packageName, user) ?: throw ScriptInstanceNotFoundException()

        return scriptInstanceDataSource
            .getScriptPackageInstance(
                user,
                id,
                scriptPackageDefinition,
            ) ?: throw ScriptInstanceNotFoundException()
    }

    override suspend fun getModel(id: String): LlmModelId? = (scriptInstanceDataSource.getScriptPackageModel(userSession.requireUser(), id) ?: throw ScriptInstanceNotFoundException()).model

    override suspend fun getLatestModels(packageName: String): Map<String?, LlmModelId> =
        scriptInstanceDataSource
            .getLatestScriptPackageModels(userSession.requireUser(), packageName)
            .mapNotNull { latest -> latest.model?.let { latest.variantId to it } }
            .toMap()

    /** [packageName]'s installed definition, enriched with its support URL; null when it isn't installed. */
    private suspend fun definitionFor(
        packageName: String,
        user: User,
    ): ScriptPackage? =
        fileSystemScriptsDataSource
            .getScriptPackageDefinition(packageName, user)
            ?.let { subscriptionDataSource.enrich(it) }

    override suspend fun getScriptInstances(scriptPackageInstance: ScriptPackageInstance): List<ScriptInstance> =
        scriptInstanceDataSource.getScriptInstances(
            userSession.requireUser(),
            scriptPackageInstance,
        )
}
