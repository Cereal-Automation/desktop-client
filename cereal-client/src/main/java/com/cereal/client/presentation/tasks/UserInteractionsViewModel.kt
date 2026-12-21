package com.cereal.client.presentation.tasks

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.task.ObserveTasksInteractor
import com.cereal.client.application.interactor.task.UserInteractionDismissedInteractor
import com.cereal.client.presentation.error.ErrorResolver
import com.cereal.client.presentation.error.handleFailureOrElse
import com.cereal.client.presentation.tasks.model.TaskUiModel
import com.cereal.client.presentation.util.InteractorRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Every task's pending user interaction (browser, text input, confirmation), for the windows the main window hosts.
 * A Koin single that lives until the app quits: an interaction window that leaves composition cancels its interaction,
 * so these must not go away with the Tasks screen.
 */
class UserInteractionsViewModel(
    dispatcherProvider: CoroutinesDispatcherProvider,
    observeTasksInteractor: ObserveTasksInteractor,
    private val userInteractionDismissedInteractor: UserInteractionDismissedInteractor,
    errorResolver: ErrorResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.main)
    private val interactorRunner = InteractorRunner(scope, dispatcherProvider, errorResolver)
    val errorAction = errorResolver.errorAction

    private val _userInteractions = mutableStateOf<List<TaskUiModel>>(emptyList())
    val userInteractions: State<List<TaskUiModel>> = _userInteractions

    /** Per task, how often Review was pressed; each press brings its confirmation window to the front. */
    val confirmationReviews = mutableStateMapOf<String, Int>()

    init {
        scope.launch(dispatcherProvider.io) {
            observeTasksInteractor(Interactor.None()).collectLatest { result ->
                withContext(dispatcherProvider.main) {
                    result.handleFailureOrElse(errorResolver) { tasks ->
                        _userInteractions.value = TasksViewStateBuilder.extractUserInteractions(tasks)
                    }
                }
            }
        }
    }

    fun reviewConfirmation(taskId: String) {
        confirmationReviews[taskId] = (confirmationReviews[taskId] ?: 0) + 1
    }

    fun finishUserInteraction(taskId: String) {
        interactorRunner.launch(userInteractionDismissedInteractor, UserInteractionDismissedInteractor.Params(taskId))
    }
}
