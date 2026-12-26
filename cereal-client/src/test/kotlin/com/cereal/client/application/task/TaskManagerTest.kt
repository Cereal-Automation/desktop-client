package com.cereal.client.application.task

import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.domain.model.script.MainScript
import com.cereal.client.domain.model.script.MainScriptInstance
import com.cereal.client.domain.model.script.ScriptPackage
import com.cereal.client.domain.model.script.ScriptPackageInstance
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationDefinition
import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.domain.repository.ScriptInstanceRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryScriptInstanceRepository
import com.cereal.client.infrastructure.data.repository.inmemory.InMemoryTasksRepository
import com.cereal.sdk.ScriptConfiguration
import fixtures.proxyGroup
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class TaskManagerTest {
    private val scriptInstanceRepository = mockk<ScriptInstanceRepository>(relaxed = true)
    private val taskConfigurationBuilder = mockk<TaskConfigurationBuilder>(relaxed = true)

    private val configDef =
        ScriptConfigurationDefinition(
            scriptConfigurationClass = ScriptConfiguration::class,
            configurationItems = emptyList(),
        )

    private val scriptPackage =
        ScriptPackage(
            source = File("."),
            manifest = mockk(relaxed = true),
            mainScript = MainScript(clazz = com.cereal.sdk.Script::class, configuration = configDef),
            childScripts = emptyMap(),
        )

    private val packageInstance =
        ScriptPackageInstance(
            id = "pkg-1",
            mainConfiguration = emptyMap(),
            childConfigurations = emptyMap(),
            definition = scriptPackage,
            createdAt = Clock.System.now(),
            numberOfConcurrentTasks = 2,
        )

    private val scriptInstance =
        MainScriptInstance(
            id = "script-1",
            definition = scriptPackage.mainScript!!,
            configuration = emptyMap(),
            createdAt = Clock.System.now(),
            packageInstance = packageInstance,
        )

    private fun buildTask(
        id: String,
        statusHistory: List<TaskStatus> = emptyList(),
    ) = JobTask(
        id = id,
        scriptInstance = scriptInstance,
        configuration = emptyMap(),
        statusHistory = statusHistory,
        createdAt = Clock.System.now(),
    )

    /**
     * Regression test for the "Task already running" race condition introduced in 1.9.0.
     *
     * Before the fix: two concurrent callers both captured the stale JobTask snapshot (job == null),
     * both passed performPreStartCheck, and both launched a TaskExecutor — resulting in duplicate
     * execution. The second caller would eventually throw from TaskExecutor internals.
     *
     * After the fix: startTask re-fetches from the repository inside startTaskMutex, so the second
     * caller sees the Running status written by the first and stops via MaxConcurrentTasksReachedException
     * rather than proceeding to launch a duplicate executor.
     *
     * This test verifies that two sequential calls (which simulate the post-mutex serialisation that
     * the fix provides) do not both reach the point of writing a Running status entry. The first call
     * writes Running; the second call must be rejected before writing its own Running entry.
     */
    @Test
    fun `startTask second call should not add a second Running status when first call already set Running`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            coEvery { taskConfigurationBuilder.get(any()) } returns emptyList()

            val taskManager =
                TaskManager(
                    // The script job never runs, so the first task stays Running: on the real IO dispatcher it could finish (and
                    // legitimately be started again) before the second call.
                    dispatcherProvider = CoroutinesDispatcherProvider().copy(io = StandardTestDispatcher()),
                    tasksRepository = tasksRepository,
                    taskConfigurationBuilder = taskConfigurationBuilder,
                    scriptInstanceRepository = scriptInstanceRepository,
                    jobTaskFactory = mockk(relaxed = true),
                    artifactRepository = mockk(relaxed = true),
                    goalRunReporter = mockk(relaxed = true),
                    failureReporter = mockk(relaxed = true),
                )

            val task = buildTask("task-race")
            tasksRepository.addTask(task)

            // First call should succeed and mark the task as Running.
            runCatching { taskManager.startTask("task-race") }

            val runningCountAfterFirst =
                tasksRepository
                    .getTask("task-race")
                    ?.statusHistory
                    ?.count { it is TaskStatus.Running }
                    ?: 0

            // Second call must be ignored, and crucially must NOT add another Running entry.
            val secondStart = runCatching { taskManager.startTask("task-race") }

            val runningCountAfterSecond =
                tasksRepository
                    .getTask("task-race")
                    ?.statusHistory
                    ?.count { it is TaskStatus.Running }
                    ?: 0

            // A double click on start is not an error to show: the task already runs.
            assertTrue(secondStart.isSuccess) { "Second start failed: ${secondStart.exceptionOrNull()}" }
            assertTrue(runningCountAfterFirst >= 1) {
                "Expected first startTask call to add a Running status, but statusHistory was empty"
            }
            assertEquals(runningCountAfterFirst, runningCountAfterSecond) {
                "Second startTask call must not add another Running status entry. " +
                    "Before: $runningCountAfterFirst Running entries, after: $runningCountAfterSecond Running entries"
            }
        }

    /**
     * A task that was still Running when the application closed is a "zombie" on the next launch.
     * Being interrupted by an app shutdown is not a failure, so restoreTasks must return it to Idle
     * rather than marking it as an Error.
     */
    @Test
    fun `restoreTasks moves a task left Running at shutdown back to Idle, not Error`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            coEvery { taskConfigurationBuilder.get(any()) } returns emptyList()
            coEvery { scriptInstanceRepository.getScriptInstances(packageInstance) } returns listOf(scriptInstance)

            val taskManager =
                TaskManager(
                    dispatcherProvider = CoroutinesDispatcherProvider(),
                    tasksRepository = tasksRepository,
                    taskConfigurationBuilder = taskConfigurationBuilder,
                    scriptInstanceRepository = scriptInstanceRepository,
                    jobTaskFactory = mockk(relaxed = true),
                    artifactRepository = mockk(relaxed = true),
                    goalRunReporter = mockk(relaxed = true),
                    failureReporter = mockk(relaxed = true),
                )

            // Simulate a task that was persisted in the Running state when the app was closed.
            tasksRepository.addTask(
                buildTask("zombie", statusHistory = listOf(TaskStatus.Running("Working", Clock.System.now()))),
            )

            taskManager.restoreTasks(packageInstance)

            val restoredStatus = tasksRepository.getTask("zombie")?.status
            assertTrue(restoredStatus is TaskStatus.Idle) {
                "Expected an interrupted task to be restored as Idle, but was $restoredStatus"
            }
        }

    /**
     * Tasks capture their setup when created. After the stepper raises the count, a task created before the change
     * must be allowed to start next to a running one: the start check reads the stored count, not the captured one.
     */
    @Test
    fun `startTask uses the setup's stored count, not the one its task captured`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            val scriptInstances = InMemoryScriptInstanceRepository()
            val captured = packageInstance.copy(mainConfiguration = proxyGroup(), numberOfConcurrentTasks = 1)
            val capturedScript = scriptInstance.copy(configuration = captured.mainConfiguration, packageInstance = captured)
            scriptInstances.addScriptPackageInstance("default", captured, capturedScript)
            scriptInstances.updateScriptPackageInstance(captured.copy(numberOfConcurrentTasks = 2))

            val taskManager =
                TaskManager(
                    dispatcherProvider = CoroutinesDispatcherProvider(),
                    tasksRepository = tasksRepository,
                    taskConfigurationBuilder = taskConfigurationBuilder,
                    scriptInstanceRepository = scriptInstances,
                    jobTaskFactory = mockk(relaxed = true),
                    artifactRepository = mockk(relaxed = true),
                    goalRunReporter = mockk(relaxed = true),
                    failureReporter = mockk(relaxed = true),
                )
            tasksRepository.addTask(
                buildTask("running", listOf(TaskStatus.Running("Working", Clock.System.now()))).copy(scriptInstance = capturedScript),
            )
            tasksRepository.addTask(buildTask("idle").copy(scriptInstance = capturedScript))

            taskManager.startTask("idle")

            assertTrue(tasksRepository.getTask("idle")!!.statusHistory.any { it is TaskStatus.Running })
        }

    @Test
    fun `removeAllTasks cancels running jobs before forgetting the tasks`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            val taskManager =
                TaskManager(
                    dispatcherProvider = CoroutinesDispatcherProvider(),
                    tasksRepository = tasksRepository,
                    taskConfigurationBuilder = taskConfigurationBuilder,
                    scriptInstanceRepository = scriptInstanceRepository,
                    jobTaskFactory = mockk(relaxed = true),
                    artifactRepository = mockk(relaxed = true),
                    goalRunReporter = mockk(relaxed = true),
                    failureReporter = mockk(relaxed = true),
                )
            tasksRepository.addTask(
                buildTask("running", statusHistory = listOf(TaskStatus.Running("Working", Clock.System.now()))),
            )
            val job = launch(Dispatchers.Default) { awaitCancellation() }
            tasksRepository.setTaskJob("running", job)

            taskManager.removeAllTasks()

            assertTrue(job.isCancelled)
            assertTrue(tasksRepository.getAllTasks().first().isEmpty())
        }

    private fun taskManager(
        tasksRepository: InMemoryTasksRepository,
        dispatcherProvider: CoroutinesDispatcherProvider = CoroutinesDispatcherProvider(),
        scriptInstances: ScriptInstanceRepository = scriptInstanceRepository,
    ) = TaskManager(
        dispatcherProvider = dispatcherProvider,
        tasksRepository = tasksRepository,
        taskConfigurationBuilder = taskConfigurationBuilder,
        scriptInstanceRepository = scriptInstances,
        jobTaskFactory = mockk(relaxed = true),
        artifactRepository = mockk(relaxed = true),
        goalRunReporter = mockk(relaxed = true),
        failureReporter = mockk(relaxed = true),
    )

    private val running = listOf(TaskStatus.Running("Working", Clock.System.now()))

    /** An updated script restores its tasks during the script sync, before every setup is restored. */
    @Test
    fun `restoreTasks remembers an interrupted task across a second restore, and hands it out once`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            coEvery { taskConfigurationBuilder.get(any()) } returns emptyList()
            coEvery { scriptInstanceRepository.getScriptInstances(packageInstance) } returns listOf(scriptInstance)
            val taskManager = taskManager(tasksRepository)
            tasksRepository.addTask(buildTask("interrupted", running))
            tasksRepository.addTask(buildTask("stopped", listOf(TaskStatus.Idle("Stopped", timestamp = Clock.System.now()))))

            taskManager.restoreTasks(packageInstance)
            taskManager.restoreTasks(packageInstance)

            assertEquals(setOf("interrupted"), taskManager.takeInterruptedTaskIds())
            assertEquals(emptySet<String>(), taskManager.takeInterruptedTaskIds())
        }

    @Test
    fun `stopTask cancels the task with the reason it is given`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            val taskManager = taskManager(tasksRepository)
            tasksRepository.addTask(buildTask("running", running))
            var stoppedWith: String? = null
            val job =
                // Undispatched, so it is waiting before the stop: a job cancelled before it starts never runs its body.
                launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } catch (e: CancellationException) {
                        stoppedWith = e.message
                        throw e
                    }
                }
            tasksRepository.setTaskJob("running", job)

            taskManager.stopTask("running", reason = "Stopped while the script updated.")
            job.join()

            assertEquals("Stopped while the script updated.", stoppedWith)
        }

    @Test
    fun `stopTasksForUpdate returns only the tasks it stopped, including one started by a finishing task`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            coEvery { scriptInstanceRepository.getScriptInstances(packageInstance) } returns listOf(scriptInstance)
            val taskManager = taskManager(tasksRepository)
            listOf("running", "finishing", "user-stopped", "next").forEach { tasksRepository.addTask(buildTask(it, running)) }

            fun runUntilStopped(
                id: String,
                atEnd: suspend () -> TaskStatus,
            ) = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable) { tasksRepository.addStatusHistory(id, atEnd()) }
                }
            }

            fun stopped() = TaskStatus.Idle("Stopped", timestamp = Clock.System.now())

            tasksRepository.setTaskJob("running", runUntilStopped("running") { stopped() })
            val userStopped = runUntilStopped("user-stopped") { stopped() }
            tasksRepository.setTaskJob("user-stopped", userStopped)
            // Reaches its own end just as the update stops it, and starts the next task.
            val finishing =
                runUntilStopped("finishing") {
                    tasksRepository.setTaskJob("next", runUntilStopped("next") { stopped() })
                    TaskStatus.Success("Done", timestamp = Clock.System.now())
                }
            tasksRepository.setTaskJob("finishing", finishing)
            userStopped.cancel()

            assertEquals(setOf("running", "next"), taskManager.stopTasksForUpdate(packageInstance))
            assertTrue(tasksRepository.getTasks(packageInstance).none { it.status.isRunning() })
        }

    @Test
    fun `stopTasksForQuit leaves no task running and starts no other`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            coEvery { taskConfigurationBuilder.get(any()) } returns emptyList()
            val taskManager = taskManager(tasksRepository)
            tasksRepository.addTask(buildTask("running", running))
            tasksRepository.addTask(buildTask("idle"))
            val job = launch(Dispatchers.Default) { awaitCancellation() }
            tasksRepository.setTaskJob("running", job)

            taskManager.stopTasksForQuit()
            taskManager.startTask("idle")

            assertTrue(job.isCancelled)
            assertTrue(tasksRepository.getTask("running")!!.status is TaskStatus.Idle)
            assertTrue(tasksRepository.getTask("idle")!!.statusHistory.none { it is TaskStatus.Running })
        }

    @Test
    fun `a task that ends while the process shuts down stays Running, so it resumes`() =
        runTest {
            val tasksRepository = InMemoryTasksRepository()
            val scriptInstances = InMemoryScriptInstanceRepository()
            scriptInstances.addScriptPackageInstance("default", packageInstance, scriptInstance)
            val io = StandardTestDispatcher(testScheduler)
            val taskManager = taskManager(tasksRepository, CoroutinesDispatcherProvider().copy(io = io), scriptInstances)
            tasksRepository.addTask(buildTask("task"))

            taskManager.startTask("task")
            taskManager.onProcessShutdown()
            // The mocked script can't run, so its executor ends in an error right away.
            tasksRepository.getTask("task")!!.job!!.join()

            assertTrue(tasksRepository.getTask("task")!!.status is TaskStatus.Running)
        }
}
