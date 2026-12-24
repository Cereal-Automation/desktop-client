package com.cereal.client.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

object CerealTypography {
    /** Uppercase text only: the wide tracking makes mixed case hard to read. */
    val sectionLabel: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.14.em)

    /** Uppercase column and value labels, tracked tighter than [sectionLabel] to fit narrow columns. */
    val tableHeader: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = sectionLabel.copy(letterSpacing = 0.1.em)

    val controlLabel: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)

    val paneTitle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, letterSpacing = (-0.01).em)

    val statusChipLabel: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.02.em)

    val rowTitle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)

    val logLine: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)

    /** Machine text in a supporting role: task numbers, configuration values, timestamps of checks. */
    val monoCaption: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
}

/** Equal-width digits, for numbers that line up in columns or change while on screen. */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
