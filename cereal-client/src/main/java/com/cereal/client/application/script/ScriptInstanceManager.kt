package com.cereal.client.application.script

import com.cereal.client.application.task.TaskManager
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.repository.ScriptInstanceRepository
import com.cereal.client.domain.repository.TasksRepository
import kotlinx.coroutines.joinAll

class ScriptInstanceManager(
    private val taskManager: TaskManager,
    private val tasksRepository: TasksRepository,
    private val scriptInstanceRepository: ScriptInstanceRepository,
) {
    suspend fun deleteScriptInstance(scriptPackageInstance: ScriptPackageInstance) {
        tasksRepository.getTasks(scriptPackageInstance).forEach {
            taskManager.deleteTask(it)
        }

        // Remove the script instance.
        scriptInstanceRepository.deleteScriptPackageInstance(scriptPackageInstance)
    }

    /**
     * Stops the setup's tasks, waits until each has recorded why it stopped, then loads them again on the installed
     * script. Without the wait a stopped task could still look Running and be restored as interrupted by a shutdown.
     */
    suspend fun reloadScriptInstance(scriptPackageInstance: ScriptPackageInstance) {
        val tasks = tasksRepository.getTasks(scriptPackageInstance)
        tasks.forEach { taskManager.stopTask(it.id, reason = STOPPED_FOR_UPDATE_MESSAGE) }
        tasks.mapNotNull { it.job }.joinAll()
        val reloadedScriptInstance = scriptInstanceRepository.getScriptPackageInstance(scriptPackageInstance.id)
        taskManager.restoreTasks(reloadedScriptInstance)
    }
}

/** The status a task stops with while its script is updated. */
const val STOPPED_FOR_UPDATE_MESSAGE = "Stopped while the script updated."
