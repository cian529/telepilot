package com.chan.telepilot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * TelePilot 主题（0.2.2，Turrit 干净感）。
 * - 唯一强调色 Telegram 蓝 #5288C1（深/浅共用）
 * - 深色页面底深蓝灰渐变（见 Background.kt），surface 三档白半透明
 * - surfaceContainerHigh 保持实色——AlertDialog 默认用它做容器，
 *   半透明会让对话框透底。
 */
private val DarkColorScheme = darkColorScheme(
    primary = TelePilotColors.Primary,
    onPrimary = TelePilotColors.OnPrimary,
    primaryContainer = TelePilotColors.PrimaryContainerDark,
    onPrimaryContainer = TelePilotColors.OnPrimaryContainerDark,
    secondary = TelePilotColors.Primary,
    onSecondary = TelePilotColors.OnPrimary,
    secondaryContainer = TelePilotColors.PrimaryContainerDark,
    onSecondaryContainer = TelePilotColors.OnPrimaryContainerDark,
    tertiary = TelePilotColors.Primary,
    onTertiary = TelePilotColors.OnPrimary,
    tertiaryContainer = TelePilotColors.PrimaryContainerDark,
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
 * 浅色方案：与深色同一套强调蓝，其余全部实色。
 * 注意：TelePilotColors.Surface / SurfaceContainer / Outline 是白半透明，
 * 只在深色底上才看得见，浅色下绝不能用——这里 surfaceContainer*
 * 各档、outline、surfaceDim/Bright/Tint 全部给浅色实色值。
 */
private val LightColorScheme = lightColorScheme(
    primary = TelePilotColors.Primary,
    onPrimary = TelePilotColors.OnPrimary,
    primaryContainer = TelePilotColors.PrimaryContainerLight,
    onPrimaryContainer = TelePilotColors.OnPrimaryContainerLight,
    secondary = TelePilotColors.Primary,
    onSecondary = TelePilotColors.OnPrimary,
    secondaryContainer = TelePilotColors.PrimaryContainerLight,
    onSecondaryContainer = TelePilotColors.OnPrimaryContainerLight,
    tertiary = TelePilotColors.Primary,
    onTertiary = TelePilotColors.OnPrimary,
    tertiaryContainer = TelePilotColors.PrimaryContainerLight,
    onTertiaryContainer = TelePilotColors.OnPrimaryContainerLight,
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

@Composable
fun TelePilotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // 按 darkTheme 切深色/浅色两套方案；MainActivity 按 settings.themeMode
    // 决定传什么（system → isSystemInDarkTheme()，light → false，dark → true）。
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = TelePilotTypography,
        content = content
    )
}
