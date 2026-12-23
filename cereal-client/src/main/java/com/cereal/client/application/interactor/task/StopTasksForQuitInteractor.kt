package com.cereal.client.application.interactor.task

import com.cereal.client.application.Interactor
import com.cereal.client.application.task.TaskManager

/** Stops every task for a **user quit**, so none of them resumes on the next launch. */
class StopTasksForQuitInteractor(
    private val taskManager: TaskManager,
) : Interactor<Unit, Interactor.None>() {
    override suspend fun run(params: None) = taskManager.stopTasksForQuit()
}
