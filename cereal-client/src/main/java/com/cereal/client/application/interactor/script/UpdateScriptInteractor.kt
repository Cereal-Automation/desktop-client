package com.cereal.client.application.interactor.script

import com.cereal.client.application.Interactor
import com.cereal.client.application.exception.CerealException
import com.cereal.client.application.exception.CrashReporter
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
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

        // Once tasks are stopped the update must finish, even when the screen that asked for it closes.
        return withContext(NonCancellable) {
            val stoppedTaskIds = scriptManager.updateScript(scriptPackage, params.release)
            val notRestarted = if (params.restartTasks) restart(stoppedTaskIds) else stoppedTaskIds.size
            Result(stoppedTasks = stoppedTaskIds.size, notRestartedTasks = notRestarted)
        }
    }

    /**
     * Starts each task again and returns how many stay stopped; those keep the reason in their status. A child script
     * whose parent also stopped shares its parent's outcome: the parent starts it, as a task resume does (ADR 0013).
     */
    private suspend fun restart(taskIds: Set<String>): Int {
        val tasks = taskIds.mapNotNull { tasksRepository.getTask(it) }
        val stoppedScripts = tasks.map { it.scriptInstance.id }.toSet()
        val (children, toStart) = tasks.partition { task -> task.scriptInstance.ancestors().any { it.id in stoppedScripts } }
        val failed = toStart.filterNot { start(it) }
        val failedScripts = failed.map { it.scriptInstance.id }.toSet()
        val gone = taskIds.size - tasks.size
        return gone + failed.size + children.count { child -> child.scriptInstance.ancestors().any { it.id in failedScripts } }
    }

    private suspend fun start(task: JobTask): Boolean =
        try {
            // The start check covers the task's own values; this adds the rules the new version sets on the whole setup.
            if (!task.scriptInstance.getScriptPackageInstance().hasValidConfiguration()) throw InvalidScriptConfigurationException()
            taskManager.startTask(task.id, statusMessage = "Restarted after the script update")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: CerealException) {
            onNotRestarted(task, e.message)
        } catch (e: Exception) {
            // The rules are the script's own code and can throw anything; the other tasks must still restart.
            CrashReporter.report(e)
            onNotRestarted(task, reason = null)
        }

    private suspend fun onNotRestarted(
        task: JobTask,
        reason: String?,
    ): Boolean {
        val message = "Not restarted after the script update. ${reason ?: "Start it again yourself."}"
        tasksRepository.addStatusHistory(task.id, TaskStatus.Idle(message, timestamp = Clock.System.now()))
        return false
    }

    private fun ScriptInstance.ancestors(): Sequence<ScriptInstance> = generateSequence((this as? ChildScriptInstance)?.parent) { (it as? ChildScriptInstance)?.parent }

    data class Params(
        val packageName: String,
        val release: Release,
        val restartTasks: Boolean,
    )

    data class Result(
        /** Tasks the update stopped. */
        val stoppedTasks: Int,
        /** Stopped tasks that weren't started again: restart was off, or a task couldn't start on the new version. */
        val notRestartedTasks: Int,
    ) {
        val restartedTasks: Int get() = stoppedTasks - notRestartedTasks
    }
}
