package com.cereal.client.infrastructure.data.repository.inmemory

import com.cereal.client.domain.model.settings.ProxyHealthCheckInterval
import com.cereal.client.domain.model.task.TaskSetupSort
import com.cereal.client.domain.repository.ApplicationPreferenceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory [ApplicationPreferenceRepository] for screen and interactor tests. Every setting is
 * backed by a [MutableStateFlow] so getters return live values and setters update them.
 */
class InMemoryApplicationPreferenceRepository : ApplicationPreferenceRepository {
    private val developmentScriptsEnabled = MutableStateFlow(false)
    private val discordActivityStatusEnabled = MutableStateFlow(true)
    private val showDebugLogs = MutableStateFlow(false)
    private val sidebarCollapsed = MutableStateFlow(false)
    private val myScriptsIntroDismissed = MutableStateFlow(false)
    private val proxyHealthCheckInterval = MutableStateFlow(ProxyHealthCheckInterval.Default)
    private val taskSetupSort = MutableStateFlow(TaskSetupSort.Default)
    private val resumeTasksEnabled = MutableStateFlow(true)

    override suspend fun setDiscordActivityStatusEnabled(enabled: Boolean) {
        discordActivityStatusEnabled.value = enabled
    }

    override suspend fun isDiscordActivityStatusEnabled(): Flow<Boolean> = discordActivityStatusEnabled

    override suspend fun setDevelopmentScriptsEnabled(enabled: Boolean) {
        developmentScriptsEnabled.value = enabled
    }

    override suspend fun isDevelopmentScriptsEnabled(): Flow<Boolean> = developmentScriptsEnabled

    override suspend fun setShowDebugLogs(enabled: Boolean) {
        showDebugLogs.value = enabled
    }

    override suspend fun isShowDebugLogs(): Flow<Boolean> = showDebugLogs

    override suspend fun setSidebarCollapsed(collapsed: Boolean) {
        sidebarCollapsed.value = collapsed
    }

    override suspend fun isSidebarCollapsed(): Flow<Boolean> = sidebarCollapsed

    override suspend fun setMyScriptsIntroDismissed(dismissed: Boolean) {
        myScriptsIntroDismissed.value = dismissed
    }

    override suspend fun isMyScriptsIntroDismissed(): Flow<Boolean> = myScriptsIntroDismissed

    override suspend fun setProxyHealthCheckInterval(interval: ProxyHealthCheckInterval) {
        proxyHealthCheckInterval.value = interval
    }

    override suspend fun getProxyHealthCheckInterval(): Flow<ProxyHealthCheckInterval> = proxyHealthCheckInterval

    override suspend fun setTaskSetupSort(sort: TaskSetupSort) {
        taskSetupSort.value = sort
    }

    override suspend fun getTaskSetupSort(): Flow<TaskSetupSort> = taskSetupSort

    override suspend fun isResumeTasksEnabled(): Boolean = resumeTasksEnabled.value

    override suspend fun setResumeTasksEnabled(enabled: Boolean) {
        resumeTasksEnabled.value = enabled
    }
}
