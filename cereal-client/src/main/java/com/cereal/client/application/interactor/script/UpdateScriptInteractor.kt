package com.cereal.client.application.interactor.script

import com.cereal.client.application.Interactor
import com.cereal.client.application.exception.CerealException
import com.cereal.client.application.script.ScriptManager
import com.cereal.client.application.script.hasValidConfiguration
import com.cereal.client.application.task.TaskManager
import com.cereal.client.domain.model.exception.InvalidScriptConfigurationException
import com.cereal.client.domain.model.script.ChildScriptInstance
import com.cereal.client.domain.model.script.Release
import com.cereal.client.domain.model.script.ScriptInstance
import com.cereal.client.domain.model.script.getScriptPackageInstance
import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.domain.repository.ScriptRepository
import com.cereal.client.domain.repository.TasksRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Updates one installed script to [Params.release]. Its running tasks stop while the new version installs; with
 * [Params.restartTasks] each of them is started again on the new version, unless its settings no longer fit it.
 */
@OptIn(ExperimentalTime::class)
class UpdateScriptInteractor(
    private val scriptRepository: ScriptRepository,
    private val scriptManager: ScriptManager,
    private val tasksRepository: TasksRepository,
    private val taskManager: TaskManager,
) : Interactor<UpdateScriptInteractor.Result, UpdateScriptInteractor.Params>() {
    override suspend fun run(params: Params): Result {
        val scriptPackage =
            scriptRepository.getScript(params.packageName)
                ?: throw CerealException("This script is no longer installed.")
        val runningTaskIds =
            tasksRepository
                .getAllTasks()
                .first()
                .filter { it.status.isRunning() && it.scriptInstance.packageInstance.definition.manifest.packageName == params.packageName }
                .map { it.id }

        // Once tasks are stopped the update must finish, even when the screen that asked for it closes.
        return withContext(NonCancellable) {
            scriptManager.updateScript(scriptPackage, params.release)
            val notRestarted = if (params.restartTasks) restart(runningTaskIds) else runningTaskIds.size
            Result(stoppedTasks = runningTaskIds.size, notRestartedTasks = notRestarted)
        }
    }

    /**
     * Starts each task again and returns how many couldn't start; those keep the reason in their status. A child script
     * whose parent also stopped is left out: the parent starts it, as a task resume does (ADR 0013).
     */
    private suspend fun restart(taskIds: List<String>): Int {
        val tasks = taskIds.mapNotNull { tasksRepository.getTask(it) }
        val stoppedScripts = tasks.map { it.scriptInstance.id }.toSet()
        val toStart = tasks.filterNot { task -> task.scriptInstance.ancestors().any { it.id in stoppedScripts } }
        val gone = taskIds.size - tasks.size
        return gone + toStart.count { !start(it) }
    }

    private suspend fun start(task: JobTask): Boolean =
        try {
            // The start check covers the task's own values; this adds the rules the new version sets on the whole setup.
            if (!task.scriptInstance.getScriptPackageInstance().hasValidConfiguration()) throw InvalidScriptConfigurationException()
            taskManager.startTask(task.id, statusMessage = "Restarted after the script update")
            true
        } catch (e: CerealException) {
            tasksRepository.addStatusHistory(
                task.id,
                TaskStatus.Idle("Not restarted after the script update. ${e.message}", timestamp = Clock.System.now()),
            )
            false
        }

    private fun ScriptInstance.ancestors(): Sequence<ScriptInstance> = generateSequence((this as? ChildScriptInstance)?.parent) { (it as? ChildScriptInstance)?.parent }

    data class Params(
        val packageName: String,
        val release: Release,
        val restartTasks: Boolean,
    )

    data class Result(
        /** Tasks that were running and stopped for the update. */
        val stoppedTasks: Int,
        /** Stopped tasks that weren't started again: restart was off, or a task no longer fits the new version. */
        val notRestartedTasks: Int,
    ) {
        val restartedTasks: Int get() = stoppedTasks - notRestartedTasks
    }
}
