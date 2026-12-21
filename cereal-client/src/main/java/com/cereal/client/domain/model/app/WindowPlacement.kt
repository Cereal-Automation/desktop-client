package com.cereal.client.domain.model.app

/** Where the main window was left: its bounds in screen coordinates and whether it was maximized. */
data class WindowPlacement(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val maximized: Boolean,
) {
    /**
     * Whether restoring this placement leaves the window usable on one of [screens]: a sensible size,
     * no bigger than the screen, with the middle of its title bar on that screen so it can be dragged.
     * False after a monitor was unplugged or the resolution dropped.
     */
    fun fitsOn(screens: List<ScreenArea>): Boolean {
        if (width < MIN_SIZE || height < MIN_SIZE) return false
        val titleBarX = x + width / 2
        val titleBarY = y + TITLE_BAR_PROBE
        return screens.any { it.contains(titleBarX, titleBarY) && width <= it.width && height <= it.height }
    }

    private companion object {
        const val MIN_SIZE = 200
        const val TITLE_BAR_PROBE = 10
    }
}

/** A screen's bounds in the same coordinate space as [WindowPlacement]. */
data class ScreenArea(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    fun contains(
        pointX: Int,
        pointY: Int,
    ): Boolean = pointX in x until x + width && pointY in y until y + height
}
