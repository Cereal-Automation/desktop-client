package com.cereal.client.presentation.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.cereal.client.application.ApplicationConfig
import com.cereal.client.presentation.view.CerealWindow
import com.cereal.client.presentation.view.ConfirmationDialog
import com.cereal.client.presentation.view.ShowOnRequest
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.close
import com.cereal_automation.cereal_client.generated.resources.quit_confirmation_message
import com.cereal_automation.cereal_client.generated.resources.quit_confirmation_title
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import org.koin.java.KoinJavaComponent
import java.awt.Dimension
import java.awt.GraphicsEnvironment

private const val MIN_WIDTH = 800
private const val MIN_HEIGHT = 600

@Composable
fun MainWindow(
    applicationConfig: ApplicationConfig = koinInject(),
    startMinimized: Boolean = false,
    showRequests: Flow<Unit> = emptyFlow(),
    onQuitting: () -> Unit = {},
    onCloseRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val quitViewModel = remember { KoinJavaComponent.get<QuitViewModel>(QuitViewModel::class.java, parameters = { parametersOf(scope) }) }
    LaunchedEffect(quitViewModel.isQuitting.value) {
        if (quitViewModel.isQuitting.value) onQuitting()
    }
    LaunchedEffect(quitViewModel.readyToExit.value) {
        if (quitViewModel.readyToExit.value) onCloseRequest()
    }

    // Pre-size and position the window to the screen's maximized area before it is shown. The OS
    // still applies the Maximized placement, but because the floating size already equals the
    // maximized size there is nothing to animate, so the window appears at full size instantly.
    // Without this, macOS animates setExtendedState(MAXIMIZED_BOTH) from the default 800x600,
    // producing a visible "zoom" resize as the main window opens after the boot screen.
    val maxBounds = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    val windowState =
        rememberWindowState(
            placement = WindowPlacement.Maximized,
            isMinimized = startMinimized,
            position = WindowPosition(maxBounds.x.dp, maxBounds.y.dp),
            size = DpSize(maxBounds.width.dp, maxBounds.height.dp),
        )
    val runningTasks = quitViewModel.confirmRunningTasks.value
    LaunchedEffect(runningTasks) {
        // Closing from the taskbar can happen while minimized, where the question would go unseen.
        if (runningTasks != null) windowState.isMinimized = false
    }
    CerealWindow(
        title = applicationConfig.title,
        state = windowState,
        // Stopping the tasks takes a moment; to the user the app is already closed.
        visible = !quitViewModel.isQuitting.value,
        onCloseRequest = quitViewModel::onCloseRequest,
    ) {
        // Narrower or lower than this, screens no longer fit; a small display still gets what it has.
        LaunchedEffect(window) {
            window.minimumSize = Dimension(minOf(MIN_WIDTH, maxBounds.width), minOf(MIN_HEIGHT, maxBounds.height))
        }
        ShowOnRequest(showRequests, windowState)
        MainScreen()

        if (runningTasks != null) {
            ConfirmationDialog(
                title = stringResource(Res.string.quit_confirmation_title, applicationConfig.name),
                message = pluralStringResource(Res.plurals.quit_confirmation_message, runningTasks, runningTasks, applicationConfig.name),
                confirmButtonText = stringResource(Res.string.close),
                isDestructive = true,
                onConfirm = quitViewModel::onConfirm,
                onDismiss = quitViewModel::onDismiss,
            )
        }
    }
}
