package com.cereal.client.application.interactor.marketplace

import com.cereal.client.application.FlowInteractor
import com.cereal.client.application.Interactor
import com.cereal.client.domain.repository.TasksRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How many tasks run per script package; packages without a running task are left out. */
@OptIn(FlowPreview::class)
class GetRunningTaskCountsInteractor(
    private val tasksRepository: TasksRepository,
) : FlowInteractor<Map<String, Int>, Interactor.None>() {
    override suspend fun run(params: Interactor.None): Flow<Map<String, Int>> =
        tasksRepository.getAllTasks().map { tasks ->
            tasks
                .filter { it.status.isRunning() }
                .groupingBy { it.scriptInstance.packageInstance.definition.manifest.packageName }
                .eachCount()
        }
}
