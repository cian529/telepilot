package com.chan.telepilot.ui.theme

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush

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

/** 各屏根部修饰：铺满紫渐变底。 */
fun Modifier.appBackground(): Modifier = this.background(brush = AppBackgroundBrush)
