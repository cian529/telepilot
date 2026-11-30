package com.chan.telepilot.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * TelePilot 字阶（与 ShellPilot / GitPilot / WatchPilot 同款）。
 * 字号只用 11/12/13/14/16/20/24 七档；数字与日志一律等宽。
 */
val TelePilotTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.15.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp,
        fontWeight = FontWeight.Normal, letterSpacing = 0.5.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Normal, letterSpacing = 0.4.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp,
    ),
)

/** 分区标题：12sp Medium、字距 0.8、三级灰，不着色。 */
val SectionLabelStyle = TextStyle(
    fontSize = 12.sp, lineHeight = 16.sp,
    fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp,
)

/** 等宽正文：日志正文。 */
val MonoBodyStyle = TextStyle(
    fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp,
)

/** 等宽数据：地址、延迟、时间戳。 */
val MonoDataStyle = TextStyle(
    fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp,
)
