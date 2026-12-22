package com.cereal.client.presentation.notification

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.notification.GetNotificationCenterLastSeenAtInteractor
import com.cereal.client.application.interactor.notification.MarkNotificationsSeenInteractor
import com.cereal.client.application.interactor.notification.ObserveNotificationAttemptsInteractor
import com.cereal.client.application.interactor.notification.ObserveNotificationCenterInteractor
import com.cereal.client.application.interactor.task.ObserveTasksInteractor
import com.cereal.client.domain.model.notification.NotificationDeliveryStatus
import com.cereal.client.domain.model.notification.NotificationHistory
import com.cereal.client.domain.model.notification.NotificationHistoryAttempt
import com.cereal.client.domain.model.task.Task
import com.cereal.client.presentation.error.ErrorResolver
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Drives the global Notification center. Observes recent notifications across all of the current
 * user's tasks (newest-first), resolves each to its source task's name, and exposes them as UI
 * models. While this screen is active the per-user `lastSeenAt` watermark is advanced to the newest
 * notification, so the sidebar badge clears on open and never re-counts arrivals viewed on-screen.
 */
@OptIn(FlowPreview::class)
class NotificationCenterViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val observeNotificationCenterInteractor: ObserveNotificationCenterInteractor,
    private val observeNotificationAttemptsInteractor: ObserveNotificationAttemptsInteractor,
    private val getNotificationCenterLastSeenAtInteractor: GetNotificationCenterLastSeenAtInteractor,
    private val markNotificationsSeenInteractor: MarkNotificationsSeenInteractor,
    private val observeTasksInteractor: ObserveTasksInteractor,
    private val errorResolver: ErrorResolver,
) {
    private val _notifications = mutableStateOf<List<NotificationCenterUiModel>>(emptyList())
    val notifications: State<List<NotificationCenterUiModel>> = _notifications

    private val _isLoading = mutableStateOf(true)
    val isLoading: State<Boolean> = _isLoading

    private val _loadFailed = mutableStateOf(false)
    val loadFailed: State<Boolean> = _loadFailed

    private val _unseenCount = mutableStateOf(0)
    val unseenCount: State<Int> = _unseenCount

    private val _expandedId = mutableStateOf<String?>(null)
    val expandedId: State<String?> = _expandedId

    private val _expandedAttempts = mutableStateOf<List<NotificationDeliveryUiModel>>(emptyList())
    val expandedAttempts: State<List<NotificationDeliveryUiModel>> = _expandedAttempts

    /** False while the expanded row's attempts are still loading, so "none" is not confused with "not yet". */
    private val _attemptsLoaded = mutableStateOf(false)
    val attemptsLoaded: State<Boolean> = _attemptsLoaded

    val errorAction = errorResolver.errorAction

    private var attemptsJob: Job? = null

    private var observeJob: Job? = null

    // Baseline for "unseen" row styling: what was unseen the last time the user looked. Captured once,
    // before the watermark is advanced, and kept across retries.
    private var seenBaseline: Long? = null

    private var lastMarkedSeen: Long? = null

    init {
        observeNotifications()
    }

    /** Restarts observing after a failed load; a failed flow has terminated and never recovers by itself. */
    fun onRetry() {
        _loadFailed.value = false
        _isLoading.value = true
        observeNotifications()
    }

    private fun observeNotifications() {
        observeJob?.cancel()
        observeJob =
            scope.launch(dispatcherProvider.io) {
                val baseline = seenBaseline ?: loadSeenBaseline().also { seenBaseline = it }

                combine(
                    observeNotificationCenterInteractor(Interactor.None()),
                    observeTasksInteractor(Interactor.None()).map { it.valueOrEmpty() },
                ) { history, tasks ->
                    when (history) {
                        is SuspendableResult.Success -> {
                            Snapshot(
                                items = history.value.map { it.toUiModel(tasks, baseline) },
                                newestTimestamp = history.value.maxOfOrNull { it.timestamp },
                            )
                        }

                        is SuspendableResult.Failure -> {
                            null
                        }
                    }
                }.collectLatest { snapshot ->
                    withContext(dispatcherProvider.main) {
                        if (snapshot != null) {
                            _notifications.value = snapshot.items
                            _unseenCount.value = snapshot.items.count { it.unseen }
                        }
                        _loadFailed.value = snapshot == null
                        _isLoading.value = false
                    }
                    // Hold the watermark at the newest notification for as long as the center is the
                    // active screen, so live arrivals viewed here never re-badge.
                    snapshot?.newestTimestamp?.let { advanceLastSeen(it) }
                }
            }
    }

    private suspend fun loadSeenBaseline(): Long {
        var baseline = 0L
        getNotificationCenterLastSeenAtInteractor(Interactor.None()) { result ->
            if (result is SuspendableResult.Success) baseline = result.value
        }
        return baseline
    }

    fun onToggleExpand(notificationId: String) {
        if (_expandedId.value == notificationId) {
            collapse()
            return
        }
        _expandedId.value = notificationId
        _expandedAttempts.value = emptyList()
        _attemptsLoaded.value = false
        attemptsJob?.cancel()
        attemptsJob =
            scope.launch(dispatcherProvider.io) {
                observeNotificationAttemptsInteractor(ObserveNotificationAttemptsInteractor.Params(notificationId))
                    .collectLatest { result ->
                        withContext(dispatcherProvider.main) {
                            when (result) {
                                is SuspendableResult.Success -> {
                                    _expandedAttempts.value = result.value.map { it.toUiModel() }
                                    _attemptsLoaded.value = true
                                }

                                is SuspendableResult.Failure -> {
                                    errorResolver.setError(result.error)
                                    collapse()
                                }
                            }
                        }
                    }
            }
    }

    private fun collapse() {
        _expandedId.value = null
        attemptsJob?.cancel()
        attemptsJob = null
        _expandedAttempts.value = emptyList()
        _attemptsLoaded.value = false
    }

    /** Runs inside the collector so writes stay ordered; skips the write when only task updates re-emitted. */
    private suspend fun advanceLastSeen(timestamp: Long) {
        if (timestamp == lastMarkedSeen) return
        markNotificationsSeenInteractor(MarkNotificationsSeenInteractor.Params(timestamp)) { result ->
            if (result is SuspendableResult.Success) lastMarkedSeen = timestamp
        }
    }

    private fun NotificationHistory.toUiModel(
        tasks: List<Task>,
        seenBaseline: Long,
    ): NotificationCenterUiModel {
        val taskName =
            tasks
                .firstOrNull { it.id == taskId }
                ?.scriptInstance
                ?.packageInstance
                ?.definition
                ?.manifest
                ?.name
                .orEmpty()
        return NotificationCenterUiModel(
            id = id,
            taskId = taskId,
            taskName = taskName,
            title = title,
            message = message,
            timestamp = timestamp,
            unseen = timestamp > seenBaseline,
        )
    }

    private fun NotificationHistoryAttempt.toUiModel() =
        NotificationDeliveryUiModel(
            id = id,
            channel = channel,
            delivered = status == NotificationDeliveryStatus.SUCCESS,
            errorMessage = errorMessage,
        )

    private fun <T> SuspendableResult<List<T>, Exception>.valueOrEmpty(): List<T> =
        when (this) {
            is SuspendableResult.Success -> value
            is SuspendableResult.Failure -> emptyList()
        }

    private data class Snapshot(
        val items: List<NotificationCenterUiModel>,
        val newestTimestamp: Long?,
    )
}
