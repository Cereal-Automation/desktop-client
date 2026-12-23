package com.cereal.client.application.task

import com.cereal.client.application.exception.CerealException
import com.cereal.client.application.exception.CrashReporter
import com.cereal.client.application.interactor.notification.SendRestartNotificationInteractor
import com.cereal.client.application.script.hasValidConfiguration
import com.cereal.client.domain.model.exception.InvalidScriptConfigurationException
import com.cereal.client.domain.model.script.ChildScriptInstance
import com.cereal.client.domain.model.script.ScriptInstance
import com.cereal.client.domain.model.script.getScriptPackageInstance
import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.domain.repository.ApplicationPreferenceRepository
import com.cereal.client.domain.repository.TasksRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import kotlin.time.Clock

/** **Task resume**: starts the tasks again that were running when Cereal ended without the user ending them (ADR 0013). */
class TaskResumer(
    private val taskManager: TaskManager,
    private val tasksRepository: TasksRepository,
    private val applicationPreferenceRepository: ApplicationPreferenceRepository,
    private val sendRestartNotificationInteractor: SendRestartNotificationInteractor,
    private val scope: CoroutineScope,
) {
    private val logger = LoggerFactory.getLogger(TaskResumer::class.java)

    /** Call once the tasks are restored. */
    suspend fun resumeInterruptedTasks() {
        val interrupted = taskManager.takeInterruptedTaskIds().mapNotNull { tasksRepository.getTask(it) }
        if (interrupted.isEmpty()) return

        // A script starts its child scripts itself, so resuming those next to it would run them twice.
        val interruptedScripts = interrupted.map { it.scriptInstance.id }.toSet()
        val resumeEnabled = applicationPreferenceRepository.isResumeTasksEnabled()
        val (toResume, stayedStopped) =
            interrupted
                .filterNot { task -> task.scriptInstance.ancestors().any { it.id in interruptedScripts } }
                .partition { resumeEnabled && it.scriptInstance.getScriptPackageInstance().resumeAfterRestart }
        val (resumed, failed) = toResume.partition { resume(it) }
        logger.info("After a restart: ${resumed.size} tasks resumed, ${failed.size} couldn't, ${stayedStopped.size} have resume turned off.")

        // Sending can take a while (SMTP), and sign-in shouldn't wait for it.
        scope.launch {
            sendRestartNotificationInteractor(SendRestartNotificationInteractor.Params(resumed.size, failed.size, stayedStopped.size))
        }
    }

    /** Returns whether the task started. One that can't stays idle with the reason. */
    private suspend fun resume(task: JobTask): Boolean =
        try {
            // The start check covers the task's own values; this adds the errors a script reports on its whole setup.
            if (!task.scriptInstance.getScriptPackageInstance().hasValidConfiguration()) throw InvalidScriptConfigurationException()
            taskManager.startTask(task.id, statusMessage = "Resumed after a restart")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: CerealException) {
            onFailed(task, e, reason = e.message)
        } catch (e: Exception) {
            CrashReporter.report(e)
            onFailed(task, e, reason = null)
        }

    private suspend fun onFailed(
        task: JobTask,
        cause: Exception,
        reason: String?,
    ): Boolean {
        logger.warn("Couldn't resume task ${task.id}", cause)
        val message = "Couldn't resume after a restart. ${reason ?: "Start it again yourself."}"
        tasksRepository.addStatusHistory(task.id, TaskStatus.Idle(message, timestamp = Clock.System.now()))
        return false
    }

    private fun ScriptInstance.ancestors(): Sequence<ScriptInstance> = generateSequence((this as? ChildScriptInstance)?.parent) { (it as? ChildScriptInstance)?.parent }
}
