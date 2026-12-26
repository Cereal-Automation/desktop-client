package com.cereal.client.application.task

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.agent.FailureReporter
import com.cereal.client.application.agent.GoalRunReporter
import com.cereal.client.application.exception.MaxConcurrentTasksReachedException
import com.cereal.client.domain.model.exception.InvalidScriptConfigurationException
import com.cereal.client.domain.model.script.ScriptInstance
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.getNumberOfConcurrentTasks
import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.domain.model.task.UserInteraction
import com.cereal.client.domain.model.task.filterIdleTasks
import com.cereal.client.domain.model.task.filterRunningTasks
import com.cereal.client.domain.repository.ArtifactRepository
import com.cereal.client.domain.repository.ScriptInstanceRepository
import com.cereal.client.domain.repository.TasksRepository
import com.cereal.client.presentation.tasks.script.overview.configuration.isValid
import com.cereal.sdk.component.userinteraction.UserInteractionCanceledException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class TaskManager(
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val tasksRepository: TasksRepository,
    private val taskConfigurationBuilder: TaskConfigurationBuilder,
    private val scriptInstanceRepository: ScriptInstanceRepository,
    private val jobTaskFactory: JobTaskFactory,
    private val artifactRepository: ArtifactRepository,
    private val goalRunReporter: GoalRunReporter,
    private val failureReporter: FailureReporter,
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val startTaskMutex = Mutex()
    private val startTasksToConcurrencyLimitMutex = Mutex()

    /** Tasks [restoreTasks] found still running from before Cereal ended, until [takeInterruptedTaskIds] hands them out. */
    private val interruptedTaskIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var quitting = false

    @Volatile
    private var shuttingDown = false

    /**
     * This method should only be called once per script instance (at startup).
     */
    suspend fun restoreTasks(scriptPackageInstance: ScriptPackageInstance) {
        scriptInstanceRepository.getScriptInstances(scriptPackageInstance).forEach {
            // First restore the tasks that persisted.
            val persistedTasks = tasksRepository.getJobTasksFromHistory(it)
            tasksRepository.addAllTasks(persistedTasks)

            // Any task that was still running when the application stopped is now a zombie.
            // This isn't a failure (the app was simply closed), so return it to idle.
            persistedTasks.forEach { task ->
                if (task.status is TaskStatus.Running) {
                    interruptedTaskIds += task.id
                    tasksRepository.addStatusHistory(
                        task.id,
                        TaskStatus.Idle(
                            "Task was interrupted because the application was closed.",
                            timestamp = Clock.System.now(),
                        ),
                    )
                }
            }

            // Fill up remainder by creating new tasks.
            createTasks(it)
        }
    }

    /**
     * The tasks that were running when Cereal ended, each handed out once. Collected while restoring because an updated
     * script restores its tasks during the script sync, which already returns them to idle in the database.
     */
    fun takeInterruptedTaskIds(): Set<String> = interruptedTaskIds.toSet().also { interruptedTaskIds.removeAll(it) }

    /**
     * Stops every running task because the user closes Cereal, so none of them resumes on the next launch. A script that
     * doesn't stop within [QUIT_TIMEOUT] is recorded as stopped anyway: it ends with the process.
     */
    suspend fun stopTasksForQuit() {
        // Under the lock, so a start in progress has set its job, and none follows (a finishing task starts the next one).
        startTaskMutex.withLock { quitting = true }

        val running = tasksRepository.getAllTasks().first().filterRunningTasks()
        running.forEach { stopTask(it.id) }
        withTimeoutOrNull(QUIT_TIMEOUT) { running.mapNotNull { it.job }.joinAll() }
        running.forEach {
            if (tasksRepository.getTask(it.id)?.status is TaskStatus.Running) {
                tasksRepository.addStatusHistory(
                    it.id,
                    TaskStatus.Idle("Stopped because Cereal was closed.", timestamp = Clock.System.now()),
                )
            }
        }
    }

    /**
     * The process is ending. Whatever a task ends with from here on is a side effect of that (its browser is gone, say),
     * so it isn't recorded: the task stays Running in the database and resumes on the next launch.
     */
    fun onProcessShutdown() {
        shuttingDown = true
    }

    /**
     * Stops every running task, waits for it to record its final status, then forgets all tasks. Removing a task from
     * the repository doesn't cancel its job, so without the stop a logged-out user's scripts would keep running.
     */
    suspend fun removeAllTasks() {
        val tasks = tasksRepository.getAllTasks().first()
        tasks.forEach { stopTask(it.id) }
        tasks.mapNotNull { it.job }.joinAll()
        tasksRepository.removeAllTasks()
        interruptedTaskIds.clear()
    }

    suspend fun createTasks(scriptInstance: ScriptInstance): List<JobTask> {
        val taskConfigurations = taskConfigurationBuilder.get(scriptInstance)

        val tasks =
            taskConfigurations.map {
                val task =
                    jobTaskFactory.create(
                        UUID.randomUUID().toString(),
                        scriptInstance,
                        it,
                    )
                task
            }
        tasksRepository.addAllTasks(tasks)
        return tasks
    }

    /**
     * Rebuilds the tasks of [scriptPackageInstance] on its stored configuration, keeping their ids, status history and
     * creation time. Tasks are reassigned configurations oldest first; tasks beyond the new count are deleted and
     * missing ones are created. None of the tasks may be running.
     */
    suspend fun reconfigureTasks(scriptPackageInstance: ScriptPackageInstance) {
        scriptInstanceRepository.getScriptInstances(scriptPackageInstance).forEach { scriptInstance ->
            val existing = tasksRepository.getTasks(scriptInstance).sortedBy { it.createdAt }
            existing.forEach { tasksRepository.removeTask(it) }

            val configurations = taskConfigurationBuilder.get(scriptInstance)
            val reconfigured =
                existing.zip(configurations) { task, configuration ->
                    jobTaskFactory.create(task.id, scriptInstance, configuration, task.statusHistory, createdAt = task.createdAt)
                }
            tasksRepository.addAllTasks(reconfigured)
            // Started tasks are persisted with their configuration, so a restart must not bring back the old one.
            reconfigured.filter { it.statusHistory.isNotEmpty() }.forEach { tasksRepository.createPersistedTask(it.id) }
            existing.drop(configurations.size).forEach { deleteTask(it) }
            createTasks(scriptInstance)
        }
    }

    suspend fun deleteTask(task: JobTask) {
        stopTask(task.id)
        // Remove the task's artifact files. The DB rows cascade when the task row is deleted, but the on-disk bytes
        // must be removed explicitly. Only done here (a genuine delete) — never on the restart path, which re-persists
        // the same task id and must keep its artifacts.
        artifactRepository.deleteForTask(task.id)
        failureReporter.forgetTask(task.id)
        tasksRepository.deletePersistedTask(task.id)
        tasksRepository.removeTask(task)
    }

    suspend fun startTask(
        id: String,
        statusMessage: String = "Starting script",
    ) {
        val task = tasksRepository.getTask(id) ?: error("No task with id $id found.")
        startTask(task, statusMessage)
    }

    private suspend fun performPreStartCheck(task: JobTask) {
        if (task.job?.isActive == true) {
            error("Task already running.")
        }

        val numberOfRunningTasks =
            tasksRepository.getTasks(task.scriptInstance).filter {
                it.status is TaskStatus.Running
            }
        val numberOfConcurrentTasks = storedNumberOfConcurrentTasks(task.scriptInstance)
        if (numberOfRunningTasks.size >= numberOfConcurrentTasks) {
            throw MaxConcurrentTasksReachedException(numberOfConcurrentTasks)
        }

        if (!task.scriptInstance.definition.configuration
                .isValid(task.configuration, isTaskConfiguration = true)
        ) {
            throw InvalidScriptConfigurationException()
        }
    }

    private suspend fun startTask(
        task: JobTask,
        statusMessage: String = "Starting script",
    ) = startTaskMutex.withLock {
        if (quitting) return@withLock
        // Re-fetch the task from the repository to ensure we check the latest state,
        // avoiding a race condition where a stale task object (with a null job) passes
        // the pre-start check after another coroutine has already started the same task.
        val freshTask = tasksRepository.getTask(task.id) ?: return@withLock
        // A double click on start: the task already does what was asked.
        if (freshTask.job?.isActive == true) return@withLock
        performPreStartCheck(freshTask)

        val executor =
            TaskExecutor(
                task = freshTask,
                onStatusChange = { status ->
                    withContext(NonCancellable) {
                        tasksRepository.addStatusHistory(
                            freshTask.id,
                            TaskStatus.Running(status, Clock.System.now()),
                        )
                    }
                },
            )

        // Persisting a task that is already stored (manual restart after error/success) replaces its
        // configuration and status rows in place, keeping its artifacts.
        tasksRepository.createPersistedTask(freshTask.id)
        tasksRepository.addStatusHistory(freshTask.id, TaskStatus.Running(statusMessage, Clock.System.now()))
        goalRunReporter.onStarted(freshTask)
        val job =
            scope.launch(dispatcherProvider.io) {
                val result = executor.run()
                if (shuttingDown) return@launch
                withContext(NonCancellable) {
                    tasksRepository.addStatusHistory(freshTask.id, result)
                    // Re-read for the status history, which holds the cost the agent reported.
                    goalRunReporter.onFinished(tasksRepository.getTask(freshTask.id) ?: freshTask, result)
                }

                if (result.inFinishedState()) {
                    onTaskFinished(freshTask)
                }
            }

        tasksRepository.setTaskJob(freshTask.id, job)
    }

    /**
     * Cancels a running task; [reason] becomes the status it stops with. When the task isn't running this method won't
     * do anything.
     */
    suspend fun stopTask(
        id: String,
        reason: String = STOPPED_BY_USER_MESSAGE,
    ) {
        val task = tasksRepository.getTask(id) ?: return
        // Only proceed if the task is actually running
        if (!task.status.isRunning()) return

        // Cancel any active user interaction first
        task.userInteraction?.let { userInteraction ->
            cancelUserInteraction(id, userInteraction)
        }

        task.job?.cancel(CancellationException(reason))
    }

    /**
     * Stops the setup's running tasks because its script updates, and waits until each has recorded why. Without the wait
     * a stopped task could still look Running and be restored as interrupted by a shutdown.
     *
     * @return the ids of the tasks this stopped. A task that finished by itself, or that the user stopped, isn't among
     * them: starting it again would repeat work nobody asked to repeat.
     */
    suspend fun stopTasksForUpdate(scriptPackageInstance: ScriptPackageInstance): Set<String> {
        val stopped = mutableSetOf<String>()
        // Repeats because a task that finishes meanwhile starts the setup's next one.
        while (true) {
            // Under the lock, so a start in progress has set its job.
            val unfinished =
                startTaskMutex.withLock { tasksRepository.getTasks(scriptPackageInstance) }.filter { it.job?.isCompleted == false }
            if (unfinished.isEmpty()) break
            stopped += unfinished.filter { it.job?.isActive == true }.map { it.id }
            unfinished.forEach { stopTask(it.id, reason = STOPPED_FOR_UPDATE_MESSAGE) }
            unfinished.mapNotNull { it.job }.joinAll()
        }
        return stopped.filter { tasksRepository.getTask(it)?.status is TaskStatus.Idle }.toSet()
    }

    private suspend fun cancelUserInteraction(
        id: String,
        userInteraction: UserInteraction,
    ) {
        if (userInteraction is UserInteraction.Browser && !userInteraction.continuation.isCompleted) {
            // Cancel the continuation to close the browser window
            userInteraction.continuation.cancel(
                UserInteractionCanceledException(),
            )
        }
        // Clear the user interaction from the task
        tasksRepository.setUserInteraction(id, null)
    }

    private suspend fun onTaskFinished(task: JobTask) {
        // Check if new task can be started to fulfill the concurrency limit.
        startTasksToConcurrencyLimit(task.scriptInstance)
    }

    suspend fun startTasksToConcurrencyLimit(scriptInstance: ScriptInstance) =
        startTasksToConcurrencyLimitMutex.withLock {
            val tasks = tasksRepository.getTasks(scriptInstance)

            val numberOfConcurrentTasks = storedNumberOfConcurrentTasks(scriptInstance)
            val activeTasks = tasks.filterRunningTasks()
            val idleTasks = tasks.filterIdleTasks()

            if (activeTasks.size < numberOfConcurrentTasks) {
                idleTasks.take(numberOfConcurrentTasks - activeTasks.size).forEach {
                    startTask(it)
                }
            }
        }

    /**
     * A task captures its setup when it is created, so read the count from the stored setup: the stepper can change it
     * while the task exists.
     */
    private suspend fun storedNumberOfConcurrentTasks(scriptInstance: ScriptInstance): Int =
        (
            scriptInstanceRepository
                .getScriptInstances(scriptInstance.packageInstance)
                .firstOrNull { it.id == scriptInstance.id } ?: scriptInstance
        ).getNumberOfConcurrentTasks()

    private companion object {
        val QUIT_TIMEOUT = 5.seconds
    }
}

private const val STOPPED_BY_USER_MESSAGE = "Task stopped by user"
private const val STOPPED_FOR_UPDATE_MESSAGE = "Stopped while the script updated."
