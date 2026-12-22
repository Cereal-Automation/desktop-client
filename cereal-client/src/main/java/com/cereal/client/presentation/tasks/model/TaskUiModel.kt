package com.cereal.client.presentation.tasks.model

import androidx.compose.runtime.Immutable
import com.cereal.client.domain.model.task.Task
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** [Immutable] so a row whose task did not change skips recomposition: the list is rebuilt whenever any task changes. */
@OptIn(ExperimentalTime::class)
@Immutable
data class TaskUiModel(
    val id: Task,
    val taskNumber: Int,
    val isRunning: Boolean,
    val isError: Boolean,
    val isSuccess: Boolean,
    val isIdle: Boolean,
    val hasSupportUrl: Boolean,
    val message: String,
    val status: String,
    val configuration: String,
    val stackTrace: String?,
    /** When the current status began, or when the task was created if it has no status history yet. */
    val statusSince: Instant,
)
