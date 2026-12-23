package com.cereal.client.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.cereal.client.presentation.theme.CerealTheme
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource

@Composable
fun CerealWindow(
    onCloseRequest: () -> Unit = { },
    state: WindowState = rememberWindowState(),
    visible: Boolean = true,
    title: String = "",
    icon: Painter? = painterResource(Res.drawable.application),
    undecorated: Boolean = false,
    resizable: Boolean = true,
    enabled: Boolean = true,
    focusable: Boolean = true,
    alwaysOnTop: Boolean = false,
    onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    onKeyEvent: (KeyEvent) -> Boolean = { false },
    content: @Composable FrameWindowScope.() -> Unit,
) {
    Window(
        title = title,
        visible = visible,
        onCloseRequest = onCloseRequest,
        state = state,
        icon = icon,
        undecorated = undecorated,
        resizable = resizable,
        enabled = enabled,
        focusable = focusable,
        alwaysOnTop = alwaysOnTop,
        onPreviewKeyEvent = onPreviewKeyEvent,
        onKeyEvent = onKeyEvent,
    ) {
        CerealTheme {
            if (undecorated) {
                content()
                return@CerealTheme
            }
            // The sidebar's colour, so the title bar reads as part of the app rather than a light strip.
            val titleBarColor = MaterialTheme.colorScheme.surface
            LaunchedEffect(window, titleBarColor) { applyDarkTitleBar(window, titleBarColor) }
            if (isMacOs) {
                // The window content runs up under the transparent title bar, so draw the bar ourselves in
                // the exact colour; macOS would otherwise tint it lighter than the sidebar.
                Column(Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    WindowDraggableArea {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(MAC_TITLE_BAR_HEIGHT)
                                .background(titleBarColor)
                                .pointerInput(window) {
                                    // Double-click does what the user chose in macOS, as on a native title bar.
                                    detectTapGestures(onDoubleTap = {
                                        scope.launch {
                                            val action = withContext(Dispatchers.IO) { readMacDoubleClickAction() }
                                            performDoubleClickAction(window, action)
                                        }
                                    })
                                },
                        )
                    }
                    Box(Modifier.weight(1f)) { content() }
                }
            } else {
                content()
            }
        }
    }
}

/** Brings this window to the front, also from the taskbar or Dock, on each of [showRequests]. */
@Composable
fun FrameWindowScope.ShowOnRequest(
    showRequests: Flow<Unit>,
    state: WindowState,
) {
    LaunchedEffect(showRequests, window) {
        showRequests.collect {
            state.isMinimized = false
            // Windows only flashes the taskbar button for a background app's toFront, unless it is briefly on top.
            val alwaysOnTop = window.isAlwaysOnTop
            window.isAlwaysOnTop = true
            window.toFront()
            window.requestFocus()
            window.isAlwaysOnTop = alwaysOnTop
        }
    }
}

/** The standard macOS title bar height, which the traffic lights sit in. */
private val MAC_TITLE_BAR_HEIGHT = 28.dp
