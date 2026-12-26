package com.cereal.client.application.script

import com.cereal.client.application.task.TaskManager
import com.cereal.client.domain.model.ScopeLinker
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.repository.ScriptInstanceRepository
import com.cereal.client.domain.repository.TasksRepository

class ScriptInstanceManager(
    private val taskManager: TaskManager,
    private val tasksRepository: TasksRepository,
    private val scriptInstanceRepository: ScriptInstanceRepository,
    private val scopeLinker: ScopeLinker,
) {
    suspend fun deleteScriptInstance(scriptPackageInstance: ScriptPackageInstance) {
        tasksRepository.getTasks(scriptPackageInstance).forEach {
            taskManager.deleteTask(it)
        }

        // Remove the script instance.
        scriptInstanceRepository.deleteScriptPackageInstance(scriptPackageInstance)
    }

    /**
     * Stops the setup's tasks, then loads them again on the installed script.
     *
     * @return the ids of the tasks this stopped; one that finished or was stopped by the user first isn't among them.
     */
    suspend fun reloadScriptInstance(scriptPackageInstance: ScriptPackageInstance): Set<String> {
        val stoppedTaskIds = taskManager.stopTasksForUpdate(scriptPackageInstance)
        tasksRepository.getTasks(scriptPackageInstance).forEach { task ->
            scopeLinker.closeScopes(task)
            // A task that never started isn't stored, so restoring wouldn't replace it: it would keep the old version.
            if (task.statusHistory.isEmpty()) tasksRepository.removeTask(task)
        }
        val reloadedScriptInstance = scriptInstanceRepository.getScriptPackageInstance(scriptPackageInstance.id)
        taskManager.restoreTasks(reloadedScriptInstance)
        return stoppedTaskIds
    }
}
