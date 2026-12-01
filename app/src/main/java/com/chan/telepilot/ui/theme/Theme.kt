package com.chan.telepilot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * TelePilot 主题（0.2.2，Turrit 干净感；0.2.7 强调色可切）。
 * - 强调色默认 Telegram 蓝 #5288C1（深/浅共用），聊天设置里五档可切
 *   （蓝/绿/紫/粉/橙），primary/secondary/tertiary 与容器色都跟着走；
 *   容器色由强调色现算（深色往黑里混、浅色往白里混），不硬编码五套。
 * - 深色页面底深蓝灰渐变（见 Background.kt），surface 三档白半透明
 * - surfaceContainerHigh 保持实色——AlertDialog 默认用它做容器，
 *   半透明会让对话框透底。
 */
private fun buildDarkScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = TelePilotColors.OnPrimary,
    primaryContainer = accent.mixedWith(Color.Black, 0.55f),
    onPrimaryContainer = TelePilotColors.OnPrimaryContainerDark,
    secondary = accent,
    onSecondary = TelePilotColors.OnPrimary,
    secondaryContainer = accent.mixedWith(Color.Black, 0.55f),
    onSecondaryContainer = TelePilotColors.OnPrimaryContainerDark,
    tertiary = accent,
    onTertiary = TelePilotColors.OnPrimary,
    tertiaryContainer = accent.mixedWith(Color.Black, 0.55f),
    onTertiaryContainer = TelePilotColors.OnPrimaryContainerDark,
    background = TelePilotColors.Background,
    onBackground = TelePilotColors.OnSurface,
    surface = TelePilotColors.Surface,
    onSurface = TelePilotColors.OnSurface,
    surfaceVariant = TelePilotColors.SurfaceContainer,
    onSurfaceVariant = TelePilotColors.OnSurfaceSecondary,
    surfaceContainerLowest = TelePilotColors.Background,
    surfaceContainerLow = TelePilotColors.Surface,
    surfaceContainer = TelePilotColors.SurfaceContainer,
    surfaceContainerHigh = TelePilotColors.SolidSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2B3948),
    surfaceDim = TelePilotColors.Background,
    surfaceBright = TelePilotColors.SurfaceBright,
    surfaceTint = TelePilotColors.SolidSurface,
    outline = TelePilotColors.Outline,
    outlineVariant = TelePilotColors.Outline,
    error = TelePilotColors.Error,
    onError = Color(0xFF2B0000),
    errorContainer = Color(0x1FFF5C5C),
    onErrorContainer = TelePilotColors.Error,
)

/**
 * 浅色方案：与深色同一套强调色，其余全部实色。
 * 注意：TelePilotColors.Surface / SurfaceContainer / Outline 是白半透明，
 * 只在深色底上才看得见，浅色下绝不能用——这里 surfaceContainer*
 * 各档、outline、surfaceDim/Bright/Tint 全部给浅色实色值。
 */
private fun buildLightScheme(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = TelePilotColors.OnPrimary,
    primaryContainer = accent.mixedWith(Color.White, 0.82f),
    onPrimaryContainer = accent.mixedWith(Color.Black, 0.45f),
    secondary = accent,
    onSecondary = TelePilotColors.OnPrimary,
    secondaryContainer = accent.mixedWith(Color.White, 0.82f),
    onSecondaryContainer = accent.mixedWith(Color.Black, 0.45f),
    tertiary = accent,
    onTertiary = TelePilotColors.OnPrimary,
    tertiaryContainer = accent.mixedWith(Color.White, 0.82f),
    onTertiaryContainer = accent.mixedWith(Color.Black, 0.45f),
    background = Color(0xFFFFFFFF),
    onBackground = TelePilotColors.OnSurfaceLight,
    surface = TelePilotColors.SolidSurfaceContainerLight,
    onSurface = TelePilotColors.OnSurfaceLight,
    surfaceVariant = TelePilotColors.SolidSurfaceContainerLight,
    onSurfaceVariant = TelePilotColors.OnSurfaceSecondaryLight,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = TelePilotColors.SolidSurfaceContainerLight,
    surfaceContainerHigh = TelePilotColors.SolidSurfaceHighLight,
    surfaceContainerHighest = Color(0xFFD2D2D2),
    surfaceDim = Color(0xFFEDEDED),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceTint = TelePilotColors.SolidSurfaceContainerLight,
    outline = Color(0xFFDDDDDD),
    outlineVariant = Color(0xFFE8E8E8),
    error = Color(0xFFD32F2F),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE7E7),
    onErrorContainer = Color(0xFF7A1F1F),
)

/** 两种颜色按比例混合（ratio 是 other 占的比重，0~1）。 */
private fun Color.mixedWith(other: Color, ratio: Float): Color {
    val r = ratio.coerceIn(0f, 1f)
    return Color(
        red = red * (1f - r) + other.red * r,
        green = green * (1f - r) + other.green * r,
        blue = blue * (1f - r) + other.blue * r,
        alpha = alpha,
    )
}

/**
 * 纯黑方案（0.2.8，主题选项“纯黑”）：背景与 surface 全是 #000000，
 * 容器三档深灰（#111111 / #1A1A1A / #222222），其余与深色方案一致
 * （强调色、文字色、错误色都不变）。
 */
private fun buildPureBlackScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = TelePilotColors.OnPrimary,
    primaryContainer = accent.mixedWith(Color.Black, 0.55f),
    onPrimaryContainer = TelePilotColors.OnPrimaryContainerDark,
    secondary = accent,
    onSecondary = TelePilotColors.OnPrimary,
    secondaryContainer = accent.mixedWith(Color.Black, 0.55f),
    onSecondaryContainer = TelePilotColors.OnPrimaryContainerDark,
    tertiary = accent,
    onTertiary = TelePilotColors.OnPrimary,
    tertiaryContainer = accent.mixedWith(Color.Black, 0.55f),
    onTertiaryContainer = TelePilotColors.OnPrimaryContainerDark,
    background = Color(0xFF000000),
    onBackground = TelePilotColors.OnSurface,
    surface = Color(0xFF000000),
    onSurface = TelePilotColors.OnSurface,
    surfaceVariant = Color(0xFF111111),
    onSurfaceVariant = TelePilotColors.OnSurfaceSecondary,
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceDim = Color(0xFF000000),
    surfaceBright = Color(0xFF222222),
    surfaceTint = Color(0xFF111111),
    outline = Color(0xFF222222),
    outlineVariant = Color(0xFF1A1A1A),
    error = TelePilotColors.Error,
    onError = Color(0xFF2B0000),
    errorContainer = Color(0x1FFF5C5C),
    onErrorContainer = TelePilotColors.Error,
)

@Composable
fun TelePilotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: Color = TelePilotColors.Primary,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    // 按 darkTheme 切深色/浅色两套方案；MainActivity 按 settings.themeMode
    // 决定传什么（system → isSystemInDarkTheme()，light → false，dark → true，
    // pureblack → darkTheme=true + pureBlack=true），
    // 强调色按 settings.accentColor 传（0.2.7 五档可切）。
    MaterialTheme(
        colorScheme = when {
            pureBlack -> buildPureBlackScheme(accent)
            darkTheme -> buildDarkScheme(accent)
            else -> buildLightScheme(accent)
        },
        typography = TelePilotTypography,
        content = content
    )
}
