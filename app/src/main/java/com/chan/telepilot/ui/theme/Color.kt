package com.chan.telepilot.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * TelePilot 配色（0.2.2，Turrit 干净感）。
 *
 * 深色：深蓝灰底 + 强调蓝 + 白字，次级文字蓝灰；浅色：白底 + 强调蓝 + 深灰字。
 * 强调色从终端绿 #00E676 改为 Telegram 蓝 #5288C1（0.2.2 全站统一，
 * 徽标、开关、单选、气泡、发送按钮都吃这一个色）。
 * 气泡色见 [BubbleColors]（自己/别人、深/浅各一套），不在这里硬编码。
 */
object TelePilotColors {
    /** 强调色：Telegram 蓝（深/浅共用）。 */
    val Primary = Color(0xFF5288C1)
    val OnPrimary = Color(0xFFFFFFFF)

    /** 强调色容器：深色下是实色蓝灰（FAB/选中态要看得清），浅色下是淡蓝。 */
    val PrimaryContainerDark = Color(0xFF2B5278)
    val PrimaryContainerLight = Color(0xFFD6E9F8)
    val OnPrimaryContainerDark = Color(0xFFFFFFFF)
    val OnPrimaryContainerLight = Color(0xFF1F4E79)

    /** 深色聊天背景渐变：深蓝灰（旧版是紫渐变）。 */
    val GradientTop = Color(0xFF17212B)
    val GradientMid = Color(0xFF0E1621)
    val GradientBottom = Color(0xFF0A0F16)
    val Background = Color(0xFF0E1621)

    /** 深色 surface（白字叠加透明度——0.2.1 起固定用这套，不再走 Material 动态值）。 */
    val Surface = Color(0xFF121212)
    val SurfaceContainer = Color(0x1AFFFFFF)
    val SurfaceBright = Color(0x26FFFFFF)
    val Outline = Color(0x17FFFFFF)

    /** 深色实色 surface（需要不透明底的地方，如气泡、卡片、输入框）。 */
    val SolidSurface = Color(0xFF17212B)
    val SolidSurfaceContainer = Color(0xFF1C2733)
    val SolidSurfaceHigh = Color(0xFF232E3C)

    /** 文字主次色（深色）：纯白主色 + 蓝灰次色；浅色主题见 Theme.kt。 */
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceSecondary = Color(0xFF7F91A4)
    val OnSurfaceTertiary = Color(0xFF5F7285)

    /** 浅色实色 surface。 */
    val SolidSurfaceLight = Color(0xFFFFFFFF)
    val SolidSurfaceContainerLight = Color(0xFFF0F2F5)
    val SolidSurfaceHighLight = Color(0xFFE4E9EE)
    val OnSurfaceLight = Color(0xFF1A1A1A)
    val OnSurfaceSecondaryLight = Color(0xFF6B7A8A)
    val OnSurfaceTertiaryLight = Color(0xFF8A99A8)

    val Warning = Color(0xFFFFC107)
    val Error = Color(0xFFCF6679)

    // ---- 结果状态色 ----
    val StatusOk = Color(0xFF4CAF50)
    val StatusFail = Color(0xFFF44336)
    val StatusUnknown = Color(0xFF9E9E9E)
}

/**
 * 消息气泡色（0.2.2，Turrit / 官方 Telegram 观感）。
 * 深色：自己蓝紫 #766AC8、别人深灰 #182533；浅色：自己淡绿、别人白。
 * 气泡内文字：深色下自己白字、别人白字；浅色下都是深灰字。
 * 时间戳/已读勾：气泡内右下角小字，颜色比正文淡一档。
 */
object BubbleColors {
    val OwnDark = Color(0xFF766AC8)
    val OtherDark = Color(0xFF182533)
    val OwnDarkText = Color(0xFFFFFFFF)
    val OtherDarkText = Color(0xFFFFFFFF)
    val OwnDarkTime = Color(0xB3FFFFFF)
    val OtherDarkTime = Color(0xFF7F91A4)

    /**
     * 0.2.8 纯黑主题的对方气泡：#182533 在纯黑底上太暗看不清，提亮到 #25364A，
     * 白字时间戳色不变（#7F91A4 在 #25364A 上对比度足够）。
     */
    val OtherPureBlack = Color(0xFF25364A)

    val OwnLight = Color(0xFFC8F7DC)
    val OtherLight = Color(0xFFFFFFFF)
    val OwnLightText = Color(0xFF1A1A1A)
    val OtherLightText = Color(0xFF1A1A1A)
    val OwnLightTime = Color(0xFF5A6B5E)
    val OtherLightTime = Color(0xFF8A99A8)
}

/**
 * 群聊发送者名字着色（0.2.2）：按名字哈希轮换红/橙/紫/绿/蓝。
 * 深浅两套，浅色下加深一级保证在白气泡上看得清。
 */
object SenderNameColors {
    val Dark = listOf(
        Color(0xFFFF845E), // 红
        Color(0xFFFFB84D), // 橙
        Color(0xFFB48CFF), // 紫
        Color(0xFF7ED957), // 绿
        Color(0xFF64B5EF), // 蓝
    )
    val Light = listOf(
        Color(0xFFD9480F), // 红
        Color(0xFFE8590C), // 橙
        Color(0xFF7048E8), // 紫
        Color(0xFF2B8A3E), // 绿
        Color(0xFF1971C2), // 蓝
    )

    fun colorFor(name: String, isDark: Boolean): Color {
        val palette = if (isDark) Dark else Light
        val index = (name.hashCode() and Int.MAX_VALUE) % palette.size
        return palette[index]
    }
}

/** M3 ColorScheme 没有三级文字与 warning 角色，用扩展属性补。 */
val ColorScheme.onSurfaceTertiary: Color
    get() = TelePilotColors.OnSurfaceTertiary

val ColorScheme.warning: Color
    get() = TelePilotColors.Warning

/**
 * 主题强调色五档（0.2.7，聊天设置 → 主题颜色）：
 * 蓝（默认，Telegram 蓝）/ 绿 / 紫 / 粉 / 橙。key 存 settings.accentColor。
 */
object AccentColors {
    data class Option(val key: String, val label: String, val color: Color)

    val options = listOf(
        Option("blue", "蓝", Color(0xFF5288C1)),
        Option("green", "绿", Color(0xFF43A047)),
        Option("purple", "紫", Color(0xFF7E57C2)),
        Option("pink", "粉", Color(0xFFEC407A)),
        Option("orange", "橙", Color(0xFFFB8C00)),
    )

    fun colorFor(key: String): Color =
        options.firstOrNull { it.key == key }?.color ?: TelePilotColors.Primary
}
