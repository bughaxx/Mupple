@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.bughaxx.mupple

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.*

val Inter = FontFamily(listOf(400, 500, 600, 700).flatMap { w ->
    listOf(
        Font(R.font.inter, FontWeight(w), FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(w))),
        Font(R.font.inter_italic, FontWeight(w), FontStyle.Italic, variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    )
})

val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Inter), displayMedium = displayMedium.copy(fontFamily = Inter), displaySmall = displaySmall.copy(fontFamily = Inter),
        headlineLarge = headlineLarge.copy(fontFamily = Inter), headlineMedium = headlineMedium.copy(fontFamily = Inter), headlineSmall = headlineSmall.copy(fontFamily = Inter),
        titleLarge = titleLarge.copy(fontFamily = Inter), titleMedium = titleMedium.copy(fontFamily = Inter), titleSmall = titleSmall.copy(fontFamily = Inter),
        bodyLarge = bodyLarge.copy(fontFamily = Inter), bodyMedium = bodyMedium.copy(fontFamily = Inter), bodySmall = bodySmall.copy(fontFamily = Inter),
        labelLarge = labelLarge.copy(fontFamily = Inter), labelMedium = labelMedium.copy(fontFamily = Inter), labelSmall = labelSmall.copy(fontFamily = Inter)
    )
}