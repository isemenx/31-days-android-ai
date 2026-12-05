package com.isem.thirtyonedaysofandroidai.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Default = Typography()

// Day 5 design: extra-bold large titles, bold section labels, body text of at least 16sp.
val Typography = Typography(
    headlineLarge = Default.headlineLarge.copy(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = Default.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = Default.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = Default.titleLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    titleMedium = Default.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    bodyLarge = Default.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = Default.bodyMedium.copy(fontSize = 16.sp, lineHeight = 24.sp),
    labelLarge = Default.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
)
