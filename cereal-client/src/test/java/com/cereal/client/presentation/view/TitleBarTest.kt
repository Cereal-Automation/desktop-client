package com.cereal.client.presentation.view

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TitleBarTest {
    @Test
    fun `toColorRef orders the channels as Win32 COLORREF 0x00BBGGRR`() {
        assertEquals(0x00332211, Color(0xFF112233).toColorRef())
    }

    @Test
    fun `toColorRef drops alpha`() {
        assertEquals(0x00FFFFFF, Color.White.copy(alpha = 0.5f).toColorRef())
    }

    @Test
    fun `parseDoubleClickAction follows the macOS setting and defaults to zoom`() {
        assertEquals(TitleBarDoubleClickAction.Minimize, parseDoubleClickAction("Minimize\n"))
        assertEquals(TitleBarDoubleClickAction.None, parseDoubleClickAction("None\n"))
        assertEquals(TitleBarDoubleClickAction.Zoom, parseDoubleClickAction("Maximize\n"))
        assertEquals(TitleBarDoubleClickAction.Zoom, parseDoubleClickAction("Fill\n"))
    }
}
