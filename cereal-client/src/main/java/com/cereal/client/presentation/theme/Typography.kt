package com.cereal.client.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val MontserratFontFamily =
    FontFamily(
        Font(resource = "fonts/Montserrat-Regular.ttf", weight = FontWeight.Normal),
        Font(resource = "fonts/Montserrat-Medium.ttf", weight = FontWeight.Medium),
        Font(resource = "fonts/Montserrat-SemiBold.ttf", weight = FontWeight.SemiBold),
        Font(resource = "fonts/Montserrat-Bold.ttf", weight = FontWeight.Bold),
    )

// Slots not customised below keep Material 3's sizes but must still use the brand font,
// otherwise they silently fall back to the platform default typeface.
private val m3Defaults = Typography()

// Untrimmed and centered, so a line is as tall as its line height on its own as well as in a paragraph.
private val evenLines = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)

private fun montserrat(
    weight: FontWeight,
    size: TextUnit,
    lineHeight: TextUnit,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) = TextStyle(
    fontFamily = MontserratFontFamily,
    fontWeight = weight,
    fontSize = size,
    lineHeight = lineHeight,
    lineHeightStyle = evenLines,
    letterSpacing = letterSpacing,
)

val typography =
    Typography(
        displayLarge = m3Defaults.displayLarge.copy(fontFamily = MontserratFontFamily),
        displayMedium = m3Defaults.displayMedium.copy(fontFamily = MontserratFontFamily),
        displaySmall = m3Defaults.displaySmall.copy(fontFamily = MontserratFontFamily),
        headlineLarge = montserrat(FontWeight.Bold, 30.sp, lineHeight = 38.sp, letterSpacing = (-0.01).em),
        headlineMedium = montserrat(FontWeight.Bold, 26.sp, lineHeight = 34.sp, letterSpacing = (-0.01).em),
        // White, because alert dialog titles merge this style over the ambient one and would otherwise keep its grey.
        headlineSmall = montserrat(FontWeight.Bold, 22.sp, lineHeight = 28.sp, letterSpacing = (-0.01).em).copy(color = Color.White),
        titleLarge = montserrat(FontWeight.Bold, 18.sp, lineHeight = 24.sp),
        titleMedium = montserrat(FontWeight.Bold, 16.sp, lineHeight = 22.sp),
        titleSmall = montserrat(FontWeight.Bold, 14.sp, lineHeight = 20.sp),
        bodyLarge = montserrat(FontWeight.Medium, 16.sp, lineHeight = 24.sp).copy(color = cerealColors.contentSecondary),
        bodyMedium = montserrat(FontWeight.Normal, 14.sp, lineHeight = 20.sp),
        bodySmall = montserrat(FontWeight.Normal, 12.sp, lineHeight = 17.sp),
        labelLarge = montserrat(FontWeight.Normal, 14.sp, lineHeight = 20.sp),
        labelMedium = montserrat(FontWeight.Medium, 12.sp, lineHeight = 16.sp),
        labelSmall = montserrat(FontWeight.Normal, 11.sp, lineHeight = 16.sp),
    )
