package com.chan.telepilot.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 深蓝灰页面渐变（0.2.2，Turrit 干净感）：纵向三档 #17212B → #0E1621 → #0A0F16。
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
 * 各屏根部修饰：深色主题铺深蓝灰渐变底，浅色主题用纯色底（渐变在浅色下会糊成一片，
 * 而且渐变里的深色字在浅底上看不清——浅色屏一律走 MaterialTheme 的 background）。
 * 0.2.8：纯黑主题（background 是 #000000，luminance 0）铺纯黑平铺，不走渐变。
 */
@Composable
fun Modifier.appBackground(): Modifier {
    val bg = MaterialTheme.colorScheme.background
    return when {
        bg.luminance() > 0.5f -> this.background(bg)
        bg == Color.Black -> this.background(Color.Black)
        else -> this.background(brush = AppBackgroundBrush)
    }
}
