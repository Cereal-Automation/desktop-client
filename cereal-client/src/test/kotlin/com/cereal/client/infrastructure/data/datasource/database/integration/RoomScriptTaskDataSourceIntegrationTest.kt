package com.cereal.client.infrastructure.data.datasource.database.integration

import com.cereal.client.domain.model.task.JobTask
import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.infrastructure.data.datasource.database.room.RoomScriptTaskDataSource
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class RoomScriptTaskDataSourceIntegrationTest : RoomUserDatabaseTestBase() {
    /**
     * A stopped task's job records its final status after the cancel returns, which can be after the task row was
     * deleted (task delete, setup delete, group delete). That write used to fail the FOREIGN KEY and crash the app.
     */
    @Test
    fun `addStatusToTask ignores a task whose row was already deleted`() =
        runTest {
            val dataSource = RoomScriptTaskDataSource(roomDatabases, mockk(relaxed = true))
            val taskId = seedTask()
            dataSource.removeTask(testUser, taskId)

            dataSource.addStatusToTask(testUser, taskId, TaskStatus.Idle("Task stopped by user", Clock.System.now()))

            val statuses =
                roomDatabases.getUserDatabase(testUser).scriptInstanceDao().getLatestTaskStatuses(UUID.fromString(taskId), limit = 10)
            assertTrue(statuses.isEmpty())
        }

    @Test
    fun `addStatusToTask keeps only the most recent statuses, in order`() =
        runTest {
            val dataSource = RoomScriptTaskDataSource(roomDatabases, mockk(relaxed = true))
            val taskId = seedTask()
            val otherTaskId = seedTask()
            // All in the same millisecond, so only the insertion order tells them apart.
            val now = Clock.System.now()
            dataSource.addStatusToTask(testUser, otherTaskId, TaskStatus.Running("other", now))

            repeat(JobTask.MAX_STATUS_HISTORY_SIZE + 5) { dataSource.addStatusToTask(testUser, taskId, TaskStatus.Running("status $it", now)) }

            val dao = roomDatabases.getUserDatabase(testUser).scriptInstanceDao()
            val stored = dao.getLatestTaskStatuses(UUID.fromString(taskId), limit = Int.MAX_VALUE).map { it.message?.value }
            assertEquals((5 until JobTask.MAX_STATUS_HISTORY_SIZE + 5).map { "status $it" }, stored)
            assertEquals(stored.takeLast(3), dao.getLatestTaskStatuses(UUID.fromString(taskId), limit = 3).map { it.message?.value })
            assertEquals(1, dao.getLatestTaskStatuses(UUID.fromString(otherTaskId), limit = 10).size)
        }
}
