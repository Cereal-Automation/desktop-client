package com.cereal.client.presentation.tasks

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.Dp

/**
 * The Tasks screen's view settings for this session: filters, search, collapsed setups, the selected task and the
 * inspector width. A Koin single, so they outlive the per-visit [TasksViewModel] until the app quits.
 */
class TasksScreenSession {
    private val _width = mutableStateOf<Dp?>(null)

    /** Null until the user drags the inspector; the screen then uses its default width. */
    val width: State<Dp?> = _width

    fun setWidth(width: Dp) {
        _width.value = width
    }

    val statusFilter: MutableState<TaskFilter> = mutableStateOf(TaskFilter.ALL)
    val groupFilter: MutableState<String?> = mutableStateOf(null)
    val nameQuery: MutableState<String> = mutableStateOf("")
    val collapsedSetupIds: MutableState<Set<String>> = mutableStateOf(emptySet())

    /** Reselected when the screen comes back, as long as the task still exists. */
    val selectedTaskId: MutableState<String?> = mutableStateOf(null)
}
