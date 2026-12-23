package com.cereal.client.presentation.main

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.cereal.client.application.CoroutinesDispatcherProvider
import com.cereal.client.application.Interactor
import com.cereal.client.application.interactor.task.CountRunningTasksInteractor
import com.cereal.client.application.interactor.task.StopTasksForQuitInteractor
import com.github.kittinunf.result.coroutines.SuspendableResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Closing the main window: asks first while tasks run, then stops them and lets the app exit. */
class QuitViewModel(
    private val scope: CoroutineScope,
    private val dispatcherProvider: CoroutinesDispatcherProvider,
    private val countRunningTasksInteractor: CountRunningTasksInteractor,
    private val stopTasksForQuitInteractor: StopTasksForQuitInteractor,
) {
    /** The number of running tasks to confirm closing for, or null while not asking. */
    private val _confirmRunningTasks = mutableStateOf<Int?>(null)
    val confirmRunningTasks: State<Int?> = _confirmRunningTasks

    private val _isQuitting = mutableStateOf(false)
    val isQuitting: State<Boolean> = _isQuitting

    private val _readyToExit = mutableStateOf(false)
    val readyToExit: State<Boolean> = _readyToExit

    fun onCloseRequest() {
        if (_isQuitting.value) return
        scope.launch(dispatcherProvider.io) {
            countRunningTasksInteractor(Interactor.None()) { result ->
                // A failed count must not keep the window from closing.
                val running = (result as? SuspendableResult.Success)?.value ?: 0
                withContext(dispatcherProvider.main) {
                    if (running > 0) _confirmRunningTasks.value = running else quit()
                }
            }
        }
    }

    fun onConfirm() {
        _confirmRunningTasks.value = null
        quit()
    }

    fun onDismiss() {
        _confirmRunningTasks.value = null
    }

    private fun quit() {
        if (_isQuitting.value) return
        _isQuitting.value = true
        scope.launch(dispatcherProvider.io) {
            stopTasksForQuitInteractor(Interactor.None()) {
                withContext(dispatcherProvider.main) { _readyToExit.value = true }
            }
        }
    }
}
