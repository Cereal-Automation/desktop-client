package com.cereal.client.presentation.bootstrap

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.cereal.client.presentation.view.CerealWindow
import com.cereal.client.presentation.view.ShowOnRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun BootstrapWindow(
    startMinimized: Boolean = false,
    showRequests: Flow<Unit> = emptyFlow(),
    onCompleted: () -> Unit,
) {
    val windowState =
        rememberWindowState(
            isMinimized = startMinimized,
            width = 500.dp,
            height = 300.dp,
            position = WindowPosition.Aligned(Alignment.Center),
        )
    CerealWindow(
        title = "Loading…",
        state = windowState,
        alwaysOnTop = true,
        undecorated = true,
    ) {
        ShowOnRequest(showRequests, windowState)
        BootstrapScreen(onCompleted = onCompleted)
    }
}
