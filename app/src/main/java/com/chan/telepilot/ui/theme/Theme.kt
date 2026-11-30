package com.chan.telepilot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * TelePilot 主题：与 ShellPilot / GitPilot / WatchPilot 同款深色主题。
 * - 唯一强调色终端绿 #00E676
 * - 页面底紫渐变（见 Background.kt），surface 三档白半透明
 * - surfaceContainerHigh 保持实色 #262626——AlertDialog 默认用它做容器，
 *   半透明会让对话框透底。
 */
private val DarkColorScheme = darkColorScheme(
    primary = TelePilotColors.Primary,
    onPrimary = TelePilotColors.OnPrimary,
    primaryContainer = TelePilotColors.PrimaryContainer,
    onPrimaryContainer = TelePilotColors.Primary,
    secondary = TelePilotColors.Primary,
    onSecondary = TelePilotColors.OnPrimary,
    secondaryContainer = TelePilotColors.PrimaryContainer,
    onSecondaryContainer = TelePilotColors.Primary,
    tertiary = TelePilotColors.Primary,
    onTertiary = TelePilotColors.OnPrimary,
    tertiaryContainer = TelePilotColors.PrimaryContainer,
    onTertiaryContainer = TelePilotColors.Primary,
    background = TelePilotColors.Background,
    onBackground = TelePilotColors.OnSurface,
    surface = TelePilotColors.Surface,
    onSurface = TelePilotColors.OnSurface,
    surfaceVariant = TelePilotColors.SurfaceContainer,
    onSurfaceVariant = TelePilotColors.OnSurfaceSecondary,
    surfaceContainerLowest = TelePilotColors.Background,
    surfaceContainerLow = TelePilotColors.Surface,
    surfaceContainer = TelePilotColors.SurfaceContainer,
    surfaceContainerHigh = Color(0xFF262626),
    surfaceContainerHighest = Color(0xFF2E2E2E),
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

@Composable
fun TelePilotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Always dark: chan wants dark theme only.
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = TelePilotTypography,
        content = content
    )
}
