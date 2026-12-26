package com.cereal.client.presentation.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

// Design-token defaults are raw ARGB color literals; naming each as a constant adds no clarity.
@Suppress("MagicNumber")
class CerealColors(
    val border: Color = Color(0xFF2A2A2A),
    val contentSecondary: Color = Color(0xFFB4AFB6),
    val contentTertiary: Color = Color(0xFF8A8A8A),
    val backgroundDark: Color = Color(0xFF141414),
    val borderDark: Color = Color(0xFF3E3E3E),
    /** Hairline rules between rows and sections; quieter than [border]. */
    val divider: Color = Color(0xFF232323),
    /** Fill a step above the surface: hover rows, pills, progress tracks. */
    val surfaceRaised: Color = Color(0xFF232323),
    /** Header strips above tables and settings sections. */
    val surfaceHeader: Color = Color(0xFF1A1A1A),
    /** Recessed panels, e.g. tables nested inside a card. */
    val surfaceSunken: Color = Color(0xFF121212),
    val inputBackground: Color = Color(0xFF1C1C1C),
    /** 4.6:1 on [inputBackground]; placeholder text still needs AA contrast. */
    val inputPlaceholder: Color = Color(0xFF858585),
    val success: Color = Color(0xFF2ECC71),
    /** Content on [success]; dark, because white on this green fails contrast. */
    val onSuccess: Color = Color(0xFF0C2418),
    val warning: Color = Color(0xFFF5B73A),
    val info: Color = Color(0xFF4F8CFF),
    val link: Color = Color(0xFF64B5F6),
    val highlight: Color = Color(0xFF0075FF),
    val securityWeak: Color = Color(0xFFE54848),
    val securityFair: Color = Color(0xFFF2C94C),
    val securityGood: Color = Color(0xFF3B82F6),
)

val cerealColors = CerealColors()

val darkColorScheme =
    darkColorScheme(
        primary = Color(0xFFE54848),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF3E1212),
        onPrimaryContainer = Color(0xFFFFDADA),
        secondary = Color(0xFFE54848),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFF3E1212),
        onSecondaryContainer = Color(0xFFFFDADA),
        tertiary = Color(0xFFE54848),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFF3E1212),
        onTertiaryContainer = Color(0xFFFFDADA),
        background = Color(0xFF1C1C1C),
        onBackground = Color.White,
        surface = Color(0xFF161616),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF222222),
        onSurfaceVariant = Color(0xFFB4AFB6),
        surfaceTint = Color(0xFFE54848),
        inverseSurface = Color(0xFFE6E1E5),
        inverseOnSurface = Color(0xFF313033),
        // Lighter than primary: error text is mostly small, and #E54848 is only 4.3:1 on the background.
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF1C1C1E),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        // Menus use surfaceContainer, alert dialogs surfaceContainerHigh; unset, both fall back to Material's purple-grey.
        surfaceContainerLowest = Color(0xFF121212),
        surfaceContainerLow = Color(0xFF1A1A1A),
        surfaceContainer = Color(0xFF222222),
        surfaceContainerHigh = Color(0xFF222222),
        surfaceContainerHighest = Color(0xFF2A2A2A),
        surfaceBright = Color(0xFF2A2A2A),
        surfaceDim = Color(0xFF141414),
        outline = Color(0xFF6A6A6A),
        outlineVariant = Color(0xFF3E3E3E),
        scrim = Color.Black,
    )
