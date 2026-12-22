package com.cereal.client.application.interactor.task

import com.cereal.client.application.FlowInteractor
import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.task.Task
import com.cereal.client.domain.repository.TasksRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transform

@OptIn(FlowPreview::class)
class ObserveTasksInteractor(
    private val tasksRepository: TasksRepository,
) : FlowInteractor<List<Task>, Interactor.None>() {
    override suspend fun run(params: Interactor.None): Flow<List<Task>> =
        tasksRepository
            .getAllTasks()
            .conflate()
            .transform {
                emit(it)
                delay(MIN_INTERVAL_MS)
            }

    companion object {
        /**
         * Minimum time between task-list emissions. Rapidly looping scripts can produce status
         * updates every 50 ms; only the latest is emitted per interval so the UI recomposes at a
         * reasonable rate. Not a debounce: that emits nothing for as long as the updates keep coming.
         */
        const val MIN_INTERVAL_MS = 100L
    }
}
