package com.cereal.client.domain.model.app

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WindowPlacementTest {
    private val laptop = ScreenArea(0, 0, 1440, 900)
    private val externalOnTheRight = ScreenArea(1440, 0, 2560, 1440)

    private fun placement(
        x: Int,
        y: Int,
        width: Int = 1200,
        height: Int = 800,
    ) = WindowPlacement(x, y, width, height, maximized = false)

    @Test
    fun `fits when its title bar is on a screen`() {
        assertTrue(placement(100, 50).fitsOn(listOf(laptop)))
    }

    @Test
    fun `fits on a second screen while that screen is attached`() {
        assertTrue(placement(2000, 100).fitsOn(listOf(laptop, externalOnTheRight)))
        assertFalse(placement(2000, 100).fitsOn(listOf(laptop)))
    }

    @Test
    fun `does not fit when the title bar is above every screen`() {
        assertFalse(placement(100, -200).fitsOn(listOf(laptop)))
    }

    @Test
    fun `does not fit when it is larger than the screen it is on`() {
        assertFalse(placement(0, 0, width = 2560, height = 1440).fitsOn(listOf(laptop)))
    }

    @Test
    fun `does not fit when it is too small to use`() {
        assertFalse(placement(100, 100, width = 50, height = 50).fitsOn(listOf(laptop)))
    }

    @Test
    fun `does not fit when no screen is attached`() {
        assertFalse(placement(100, 50).fitsOn(emptyList()))
    }
}
