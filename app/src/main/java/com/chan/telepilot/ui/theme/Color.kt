package com.chan.telepilot.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * TelePilot 调色板：与 ShellPilot / GitPilot / WatchPilot 同款紫渐变底 + 终端绿强调色。
 */
object TelePilotColors {
    /** 唯一强调色：主按钮、可交互强调。 */
    val Primary = Color(0xFF00E676)
    /** primary 底上的文字/图标。 */
    val OnPrimary = Color(0xFF00331C)
    /** primary @ 12%：选中态底、次按钮底。 */
    val PrimaryContainer = Color(0x1F00E676)
    /** 全紫版页面渐变三档（纵向）：上 #1D1528 → 中 #130E1C → 下 #0C0A12。 */
    val GradientTop = Color(0xFF1D1528)
    val GradientMid = Color(0xFF130E1C)
    val GradientBottom = Color(0xFF0C0A12)
    /** 页面底（少数纯黑处仍用；其余屏用渐变画刷）。 */
    val Background = Color(0xFF0A0A0A)
    /** 卡片/容器底（白 5% 半透明，渐变透出来）。 */
    val Surface = Color.White.copy(alpha = 0.05f)
    /** 嵌套容器、输入框底（白 7.5% 半透明）。 */
    val SurfaceContainer = Color.White.copy(alpha = 0.075f)
    /** 按压态、激活行（白 11% 半透明）。 */
    val SurfaceBright = Color.White.copy(alpha = 0.11f)
    /** 分隔线、卡片描边（白 9% 半透明）。 */
    val Outline = Color.White.copy(alpha = 0.09f)
    /** 悬浮层实色底：对话框、底单、菜单不能半透明。 */
    val SolidSurface = Color(0xFF141414)
    val SolidSurfaceContainer = Color(0xFF1D1D1D)
    val SolidSurfaceHigh = Color(0xFF262626)
    /** 一级文字：标题、主内容（带淡紫的白 #EFEAF7）。 */
    val OnSurface = Color(0xFFEFEAF7)
    /** 二级文字：副行、说明（薰衣草灰 #B4AACB）。 */
    val OnSurfaceSecondary = Color(0xFFB4AACB)
    /** 三级文字：时间戳、技术串、标签（深紫灰 #8B80A6）。 */
    val OnSurfaceTertiary = Color(0xFF8B80A6)
    /** 警告：超时、丢包。 */
    val Warning = Color(0xFFFFB020)
    /** 错误：失败、删除。 */
    val Error = Color(0xFFFF5C5C)

    // ---- 结果状态色 ----
    val StatusOk = Color(0xFF00E676)
    val StatusFail = Color(0xFFFF5C5C)
    val StatusUnknown = Color(0xFF8B80A6)
}

/** M3 ColorScheme 没有三级文字与 warning 角色，用扩展属性补。 */
val ColorScheme.onSurfaceTertiary: Color
    get() = TelePilotColors.OnSurfaceTertiary

val ColorScheme.warning: Color
    get() = TelePilotColors.Warning
