package com.cereal.client.presentation.view

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import org.slf4j.LoggerFactory
import java.awt.Frame
import java.awt.Window
import java.io.IOException
import javax.swing.RootPaneContainer

internal val isMacOs: Boolean = System.getProperty("os.name", "").lowercase().startsWith("mac")

private val logger = LoggerFactory.getLogger("com.cereal.client.presentation.view.TitleBar")

/**
 * Colours the native title bar of a decorated [window] to match the app instead of the system's light
 * default, the way Discord and other dark desktop apps do. The window keeps its native title bar, so
 * dragging, double-click to zoom, snapping and the window buttons keep working as the OS defines them.
 *
 * - macOS: a transparent title bar with the window content running up under it (`CerealWindow` draws a
 *   [color] strip there), in the dark appearance so the traffic lights and any sheet use dark styling.
 *   The title text is hidden.
 * - Windows 11: the caption takes [color] and its text turns light. Windows 10 (20H1 and later) only
 *   has the dark mode title bar, which is a near-black grey.
 * - Linux: left alone; the window manager draws the title bar in the user's own theme.
 *
 * Best effort: a platform that doesn't support a step keeps its default title bar.
 */
@Suppress("TooGenericExceptionCaught") // JNA and AWT fail in many ways; any of them only costs the colour.
internal fun applyDarkTitleBar(
    window: Window,
    color: Color,
) {
    val isWindows = System.getProperty("os.name", "").lowercase().startsWith("win")
    try {
        when {
            isMacOs -> applyMacTitleBar(window, color)
            isWindows -> applyWindowsTitleBar(window, color)
        }
    } catch (e: Throwable) {
        // Native look only; never fail the window over it.
        logger.warn("Could not apply the dark title bar", e)
    }
}

private fun applyMacTitleBar(
    window: Window,
    color: Color,
) {
    val rootPane = (window as? RootPaneContainer)?.rootPane ?: return
    rootPane.putClientProperty("apple.awt.windowAppearance", "NSAppearanceNameDarkAqua")
    rootPane.putClientProperty("apple.awt.fullWindowContent", true)
    rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
    rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
    // A transparent title bar shows the NSWindow background, which AWT takes from the window's.
    window.background = java.awt.Color(color.toArgb(), true)
}

private fun applyWindowsTitleBar(
    window: Window,
    color: Color,
) {
    if (!window.isDisplayable) return
    val hwnd = Native.getWindowPointer(window) ?: return
    val dwm = Dwmapi.INSTANCE
    val on = IntByReference(1)
    // Windows 10 20H1+ and 11 use 20; Windows 10 builds before 20H1 used 19.
    if (dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, on, Int.SIZE_BYTES) != S_OK) {
        dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, on, Int.SIZE_BYTES)
    }
    // Windows 11 only; older versions return an error and keep the dark mode grey.
    dwm.DwmSetWindowAttribute(hwnd, DWMWA_CAPTION_COLOR, IntByReference(color.toColorRef()), Int.SIZE_BYTES)
    dwm.DwmSetWindowAttribute(hwnd, DWMWA_TEXT_COLOR, IntByReference(Color.White.toColorRef()), Int.SIZE_BYTES)
}

/** A Win32 COLORREF: 0x00BBGGRR, alpha dropped. */
internal fun Color.toColorRef(): Int {
    val rgb = java.awt.Color(toArgb())
    return (rgb.blue shl BLUE_SHIFT) or (rgb.green shl GREEN_SHIFT) or rgb.red
}

@Suppress("FunctionName")
private interface Dwmapi : Library {
    fun DwmSetWindowAttribute(
        hwnd: Pointer,
        attribute: Int,
        value: IntByReference,
        size: Int,
    ): Int

    companion object {
        val INSTANCE: Dwmapi by lazy { Native.load("dwmapi", Dwmapi::class.java) }
    }
}

private const val S_OK = 0
private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19
private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
private const val DWMWA_CAPTION_COLOR = 35
private const val DWMWA_TEXT_COLOR = 36
private const val GREEN_SHIFT = 8
private const val BLUE_SHIFT = 16

/** What a double-click on the title bar does, as the user set it in macOS (Desktop & Dock). */
internal enum class TitleBarDoubleClickAction { Zoom, Minimize, None }

/**
 * Reads the user's macOS setting for a title bar double-click (`AppleActionOnDoubleClick`). macOS leaves
 * the key unset until it is changed, and its default is to zoom. Runs a short `defaults` process, so call
 * it off the UI thread.
 */
internal fun readMacDoubleClickAction(): TitleBarDoubleClickAction =
    try {
        val process =
            ProcessBuilder("defaults", "read", "-g", "AppleActionOnDoubleClick")
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        if (process.waitFor() == 0) parseDoubleClickAction(output) else TitleBarDoubleClickAction.Zoom
    } catch (e: IOException) {
        logger.debug("Could not read the title bar double-click setting", e)
        TitleBarDoubleClickAction.Zoom
    }

/** "Maximize" (Zoom) and "Fill" both enlarge the window; "Minimize" and "None" do what they say. */
internal fun parseDoubleClickAction(value: String): TitleBarDoubleClickAction =
    when (value.trim()) {
        "Minimize" -> TitleBarDoubleClickAction.Minimize
        "None" -> TitleBarDoubleClickAction.None
        else -> TitleBarDoubleClickAction.Zoom
    }

/** Does [action] to [frame]: zoom toggles between maximized and the previous size. */
internal fun performDoubleClickAction(
    frame: Frame,
    action: TitleBarDoubleClickAction,
) {
    when (action) {
        TitleBarDoubleClickAction.Zoom -> {
            val maximized = frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
            frame.extendedState = if (maximized) Frame.NORMAL else Frame.MAXIMIZED_BOTH
        }

        TitleBarDoubleClickAction.Minimize -> {
            frame.extendedState = frame.extendedState or Frame.ICONIFIED
        }

        TitleBarDoubleClickAction.None -> {}
    }
}
