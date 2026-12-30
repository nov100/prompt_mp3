package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val ThaiFontFamily = FontFamily(
    Font(R.font.ibm_plex_sans_thai, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_thai, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_thai, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_thai, FontWeight.Bold),
)

private val BaseThaiStyle = TextStyle(
    fontFamily = ThaiFontFamily,
    platformStyle = PlatformTextStyle(includeFontPadding = true),
)

// ขนาดตัวอักษรอย่างน้อย 14sp และเว้น lineHeight เผื่อสระและวรรณยุกต์ภาษาไทยไม่ให้ถูกตัด
val AppTypography = Typography(
    displaySmall = BaseThaiStyle.copy(
        fontSize = 28.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
    ),
    headlineMedium = BaseThaiStyle.copy(
        fontSize = 24.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
    ),
    headlineSmall = BaseThaiStyle.copy(
        fontSize = 20.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = BaseThaiStyle.copy(
        fontSize = 20.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = BaseThaiStyle.copy(
        fontSize = 16.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = BaseThaiStyle.copy(
        fontSize = 15.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyLarge = BaseThaiStyle.copy(
        fontSize = 16.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = BaseThaiStyle.copy(
        fontSize = 14.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = BaseThaiStyle.copy(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = BaseThaiStyle.copy(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = BaseThaiStyle.copy(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = BaseThaiStyle.copy(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
)
