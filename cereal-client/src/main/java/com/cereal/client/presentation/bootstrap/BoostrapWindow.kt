package com.cereal.client.presentation.bootstrap

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.cereal.client.presentation.view.CerealWindow
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.ux_bootstrap_window_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun BootstrapWindow(onCompleted: () -> Unit) {
    CerealWindow(
        // Shown in the taskbar / Dock, so the splash can be found again once other windows cover it.
        title = stringResource(Res.string.ux_bootstrap_window_title),
        state =
            rememberWindowState(
                width = 500.dp,
                height = 300.dp,
                position = WindowPosition.Aligned(Alignment.Center),
            ),
        undecorated = true,
    ) {
        // Come to the front once at launch, but don't stay on top through script sync and update
        // downloads, which can take minutes.
        LaunchedEffect(Unit) { window.toFront() }
        BootstrapScreen(onCompleted = onCompleted)
    }
}
