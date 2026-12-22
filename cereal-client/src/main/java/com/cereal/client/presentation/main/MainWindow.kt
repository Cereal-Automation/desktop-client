package com.cereal.client.presentation.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.cereal.client.application.ApplicationConfig
import com.cereal.client.presentation.navigation.Root
import com.cereal.client.presentation.tasks.UserInteractionWindows
import com.cereal.client.presentation.view.CerealWindow
import com.cereal.client.presentation.view.isMacOs
import com.cereal_automation.cereal_client.generated.resources.Res
import com.cereal_automation.cereal_client.generated.resources.bootstrap_quit
import com.cereal_automation.cereal_client.generated.resources.ux_menu_check_for_updates
import com.cereal_automation.cereal_client.generated.resources.ux_menu_discord
import com.cereal_automation.cereal_client.generated.resources.ux_menu_file
import com.cereal_automation.cereal_client.generated.resources.ux_menu_github
import com.cereal_automation.cereal_client.generated.resources.ux_menu_help
import com.cereal_automation.cereal_client.generated.resources.ux_menu_open_logs
import com.cereal_automation.cereal_client.generated.resources.ux_menu_settings
import com.cereal_automation.cereal_client.generated.resources.ux_menu_view
import com.cereal_automation.cereal_client.generated.resources.ux_menu_website
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.java.KoinJavaComponent
import java.awt.GraphicsEnvironment

@OptIn(FlowPreview::class)
@Composable
fun MainWindow(
    applicationConfig: ApplicationConfig = koinInject(),
    viewModel: MainViewModel = remember { KoinJavaComponent.get(MainViewModel::class.java) },
    onCloseRequest: () -> Unit,
) {
    // Read the saved placement before showing the window, so it opens where it was left instead of
    // jumping there. A local read, so the gap after the boot screen is not noticeable.
    val windowState by produceState<WindowState?>(null) {
        val graphics = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val screens = graphics.screenDevices.map { it.defaultConfiguration.bounds }
        value = viewModel.savedWindowState(screens) ?: firstLaunchWindowState(graphics)
    }

    windowState?.let { state ->
        LaunchedEffect(state) {
            // Saved as it changes (debounced), so quitting from the tray or a crash keeps it too.
            snapshotFlow { Triple(state.placement, state.position, state.size) }
                .debounce(SAVE_DEBOUNCE_MILLIS)
                .collect { viewModel.saveWindowState(state) }
        }

        CerealWindow(
            title = applicationConfig.title,
            state = state,
            onCloseRequest = onCloseRequest,
        ) {
            MainMenuBar(viewModel, applicationConfig, onQuit = onCloseRequest)
            MainScreen(viewModel = viewModel)
            // Outlives the Tasks screen, so leaving it doesn't cancel a task's open interaction.
            UserInteractionWindows()
        }
    }
}

/**
 * Maximized, pre-sized to the screen's maximized area. The OS still applies the Maximized placement,
 * but because the floating size already equals the maximized size there is nothing to animate, so the
 * window appears at full size instantly. Without this, macOS animates setExtendedState(MAXIMIZED_BOTH)
 * from the default 800x600, producing a visible "zoom" as the main window opens after the boot screen.
 */
private fun firstLaunchWindowState(graphics: GraphicsEnvironment): WindowState {
    val maxBounds = graphics.maximumWindowBounds
    return WindowState(
        placement = WindowPlacement.Maximized,
        position = WindowPosition(maxBounds.x.dp, maxBounds.y.dp),
        size = DpSize(maxBounds.width.dp, maxBounds.height.dp),
    )
}

@Composable
private fun FrameWindowScope.MainMenuBar(
    viewModel: MainViewModel,
    applicationConfig: ApplicationConfig,
    onQuit: () -> Unit,
) {
    MenuBar {
        Menu(stringResource(Res.string.ux_menu_file)) {
            Item(stringResource(Res.string.ux_menu_settings), shortcut = commandShortcut(Key.Comma)) {
                viewModel.requestNavigation(Root.Routing.ApplicationSettings())
            }
            // macOS already puts Quit (Cmd+Q) in the application menu.
            if (!isMacOs) {
                Separator()
                Item(stringResource(Res.string.bootstrap_quit), onClick = onQuit)
            }
        }
        Menu(stringResource(Res.string.ux_menu_view)) {
            viewModel.sidebarDestinations().forEachIndexed { index, item ->
                val route = item.route ?: return@forEachIndexed
                Item(
                    text = item.titleOverride ?: stringResource(item.titleResource),
                    shortcut = NUMBER_KEYS.getOrNull(index)?.let { commandShortcut(it) },
                ) { viewModel.requestNavigation(route) }
            }
        }
        Menu(stringResource(Res.string.ux_menu_help)) {
            Item(stringResource(Res.string.ux_menu_check_for_updates)) {
                viewModel.requestNavigation(Root.Routing.ApplicationSettings(checkForUpdates = true))
            }
            Item(stringResource(Res.string.ux_menu_open_logs), onClick = viewModel::openLogsFolder)
            Separator()
            Item(stringResource(Res.string.ux_menu_website)) { viewModel.openUrl(applicationConfig.websiteUrl) }
            Item(stringResource(Res.string.ux_menu_discord)) { viewModel.openUrl(applicationConfig.discordUrl) }
            Item(stringResource(Res.string.ux_menu_github)) { viewModel.openUrl(applicationConfig.githubUrl) }
        }
    }
}

/** Cmd+[key] on macOS, Ctrl+[key] elsewhere. */
private fun commandShortcut(key: Key) = KeyShortcut(key, ctrl = !isMacOs, meta = isMacOs)

private val NUMBER_KEYS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

private const val SAVE_DEBOUNCE_MILLIS = 500L
