package com.cereal.client.infrastructure.data.datasource.database.integration

import com.cereal.client.domain.model.task.TaskStatus
import com.cereal.client.infrastructure.data.datasource.database.room.RoomScriptTaskDataSource
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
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
                roomDatabases.getUserDatabase(testUser).scriptInstanceDao().getTaskStatusesByTaskId(UUID.fromString(taskId))
            assertTrue(statuses.isEmpty())
        }
}
