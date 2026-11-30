package com.chan.telepilot.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance

/**
 * 全紫版页面渐变：纵向三档 #1D1528 → #130E1C → #0C0A12（与 ShellPilot / GitPilot / WatchPilot 同款）。
 * 各屏根部用 [appBackground] 铺满；Scaffold 用时须同时把 containerColor 置为透明。
 */
val AppBackgroundBrush: Brush = Brush.verticalGradient(
    listOf(
        TelePilotColors.GradientTop,
        TelePilotColors.GradientMid,
        TelePilotColors.GradientBottom,
    )
)

/**
 * 各屏根部修饰：深色主题铺紫渐变底，浅色主题用纯色底（渐变在浅色下会糊成一片，
 * 而且渐变里的深色字在浅底上看不清——浅色屏一律走 MaterialTheme 的 background）。
 */
@Composable
fun Modifier.appBackground(): Modifier {
    return if (MaterialTheme.colorScheme.background.luminance() > 0.5f) {
        this.background(MaterialTheme.colorScheme.background)
    } else {
        this.background(brush = AppBackgroundBrush)
    }
}
