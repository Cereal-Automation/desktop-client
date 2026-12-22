package com.cereal.client.presentation.view

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.close
import com.cereal_automation.cereal_client.generated.resources.undo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.getString

/**
 * A one-off snackbar message a ViewModel emits (as a `Flow`). When [onUndo] is set the snackbar
 * carries an "Undo" action that invokes it.
 */
data class Notice(
    val message: UiText,
    val isError: Boolean = false,
    val onUndo: (() -> Unit)? = null,
)

/** Shows each [Notice] from [notices] as a snackbar; a newer notice replaces the one on screen. */
@Composable
fun NoticeHost(notices: Flow<Notice>) {
    val hostState = remember { SnackbarHostState() }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(notices) {
        // collectLatest replaces the snackbar on screen rather than queueing behind it, so an Undo is
        // never offered after its window has passed.
        notices.collectLatest { notice ->
            isError = notice.isError
            val result =
                hostState.showSnackbar(
                    message = notice.message.resolve(),
                    actionLabel = getString(if (notice.onUndo != null) Res.string.undo else Res.string.close),
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) notice.onUndo?.invoke()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        CerealSnackbarHost(
            hostState = hostState,
            modifier = Modifier.padding(16.dp),
            containerColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}
