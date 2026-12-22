package com.cereal.client.presentation.home

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.agent.GoalRunDetails
import com.cereal.client.application.agent.goalRunDetails
import com.cereal.client.application.agent.isAiBrowserAgent
import com.cereal.client.application.interactor.task.ObserveTasksInteractor
import com.cereal.client.domain.model.script.entryName
import com.cereal.client.domain.model.task.Task
import com.cereal.client.presentation.tasks.mappers.toDisplayStatus
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

data class RecentRunUiModel(
    val taskId: String,
    val status: String,
    val goal: String,
    val site: String,
    val mode: String,
    /** Latest "Cost: $x" the agent reported in a status message; null until it reports one. */
    val cost: String?,
)

/** The recent runs below Home's composer slot. */
class HomeActivityViewModel(
    scope: CoroutineScope,
    dispatcherProvider: CoroutinesDispatcherProvider,
    observeTasksInteractor: ObserveTasksInteractor,
) {
    private val _recentRuns = mutableStateOf<List<RecentRunUiModel>>(emptyList())
    val recentRuns: State<List<RecentRunUiModel>> = _recentRuns

    /** False until the runs are read, so Home doesn't claim there are none. */
    private val _isLoaded = mutableStateOf(false)
    val isLoaded: State<Boolean> = _isLoaded

    init {
        scope.launch(dispatcherProvider.io) {
            observeTasksInteractor(Interactor.None()).collectLatest { result ->
                if (result is SuspendableResult.Success) {
                    val runs =
                        result.value
                            .sortedByDescending { it.createdAt }
                            .take(RECENT_RUNS)
                            .map { it.toRecentRun() }
                    withContext(dispatcherProvider.main) {
                        _recentRuns.value = runs
                        _isLoaded.value = true
                    }
                }
            }
        }
    }

    private fun Task.toRecentRun(): RecentRunUiModel {
        val packageInstance = scriptInstance.packageInstance
        val details = if (packageInstance.definition.isAiBrowserAgent) goalRunDetails() else GoalRunDetails("", "", "", null)
        return RecentRunUiModel(
            taskId = id,
            status = status.toDisplayStatus(),
            // Only the goal composer's entry has a goal; other runs are titled by their entry's name.
            goal = details.goal.ifEmpty { packageInstance.entryName },
            site = runCatching { URI(details.startUrl).host }.getOrNull() ?: details.startUrl,
            mode = details.mode,
            cost = details.cost,
        )
    }

    private companion object {
        const val RECENT_RUNS = 3
    }
}
