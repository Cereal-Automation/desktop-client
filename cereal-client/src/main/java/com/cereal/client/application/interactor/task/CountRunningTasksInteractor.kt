package com.cereal.client.application.interactor.task

import com.cereal.client.application.Interactor
import com.cereal.client.domain.model.task.filterRunningTasks
import com.cereal.client.domain.repository.TasksRepository
import kotlinx.coroutines.flow.first

class CountRunningTasksInteractor(
    private val tasksRepository: TasksRepository,
) : Interactor<Int, Interactor.None>() {
    override suspend fun run(params: None): Int =
        tasksRepository
            .getAllTasks()
            .first()
            .filterRunningTasks()
            .size
}
