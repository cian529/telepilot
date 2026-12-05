package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.SectionLabelStyle
import com.chan.telepilot.ui.theme.liquidGlassCard
import dev.chrisbanes.haze.HazeState

/**
 * 设置页玻璃状态（0.2.61，Liquid Glass 全面开铺）。
 * 几乎所有设置子页都用 SettingsGroup 搭分组，一个 CompositionLocal 就能让
 * 十几个子页自动铺上玻璃，不用每个 SettingsGroup 调用点都传参：
 * 各页面在顶层调 rememberSettingsGlass(settings) 拿到一份，提供给整页；
 * 没提供的地方用默认值（enabled=false），界面与原来一模一样。
 * isDark 与 LiquidGlassBox 同口径（background luminance < 0.5f），
 * 供弹窗 containerColor 等需要的地方复用。
 */
data class SettingsGlassState(
    val enabled: Boolean,
    val powerSaver: Boolean,
    val hazeState: HazeState,
    val isDark: Boolean,
)

/** 未提供的默认值：玻璃关着——任何漏包页面的地方都渲染成原来样子。 */
val LocalSettingsGlass = staticCompositionLocalOf {
    SettingsGlassState(
        enabled = false,
        powerSaver = false,
        hazeState = HazeState(),
        isDark = true,
    )
}

/**
 * 读一次开关 + 省电 + 记一个 HazeState（每页一份）。
 * 在页面顶层无条件调用（hooks 必须在任何早退 return 之前），
 * 再用 CompositionLocalProvider(LocalSettingsGlass provides glass)
 * 包住整页内容（脚手架 + 弹窗）。
 */
@Composable
fun rememberSettingsGlass(settings: SettingsStore): SettingsGlassState {
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val hazeState = remember { HazeState() }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return remember(liquidGlass, powerSaver, hazeState, isDark) {
        SettingsGlassState(liquidGlass, powerSaver, hazeState, isDark)
    }
}

/**
 * 设置子页的玻璃壳（0.2.61）：只做一件事——CompositionLocalProvider，
 * 把本页的玻璃状态给页里所有 SettingsGroup / 弹窗。
 * 0.2.62：删掉原来挂在这里的 Modifier.haze(glass.hazeState)——Haze 1.1.0
 * 禁止 hazeChild 落在同 HazeState 的 haze 源里面（HazeChildNode.draw 里
 * require(!state.contentDrawing)），0.2.61 的壳是模糊源、里面的 SettingsGroup
 * 是同 state 的 hazeChild，子页首帧就闪退；卡片已改轻量玻璃（不走 hazeChild），
 * 这个源没人采了，留着只会每帧白录一层。子页顶栏的真模糊走脚手架自己的
 * scaffoldHazeState（顶栏与滚动列是兄弟，合法）。
 * 有早退 return 的页面（隐私/通知/账号的子页替换）：壳放在早退之后，
 * 被换上去的子页自己再包一个壳（各有 settings 参数，见各页）。
 */
@Composable
fun SettingsGlassScope(
    glass: SettingsGlassState,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalSettingsGlass provides glass) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            content()
        }
    }
}

/**
 * 设置页分组样式（0.2.2，Turrit 分组样式）。
 * 分组标题（12sp Medium、0.8 字距、次级色）+ 圆角 12dp 卡片；
 * 卡片内行高 56dp（上下各 8dp 内边距 + 内容最小 40dp）、行尾放开关/单选/箭头；
 * 行与行之间用细线分隔（仅设置分组卡片内，聊天列表/联系人列表没有分隔线）。
 * 0.2.61：玻璃开着时卡片换成 LiquidGlassBox（同款 12dp 圆角，Haze 实时模糊 +
 * 折射 + 边缘高光；省电模式开着时模糊降级成半透明底）；关着时走原来的 Surface，
 * 与原来一模一样。行本身不单独做玻璃——行在玻璃卡片里就是玻璃上的文字，
 * 再套一层行玻璃是玻璃摞玻璃，字反而糊、滑动也更卡；分隔线保持原样。
 * 0.2.62：LiquidGlassBox 改轻量玻璃卡片（liquidGlassCard，不走 hazeChild）——
 * Haze 1.1.0 禁止 hazeChild 落在同 HazeState 的 haze 源里面，0.2.61 的卡片
 * 是滚动列 haze 源里的同 state hazeChild，点设置/进子页首帧就闪退；轻量卡片
 * 是聊天行同款配方（半透明底 + 光斑 + 3dp 描边），外观一致、永不触发那条 require。
 * 顶栏的真模糊不受影响（顶栏是滚动列的兄弟，采滚动内容做模糊源）。
 */
@Composable
fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = LocalSettingsGlass.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = SectionLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (glass.enabled) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .liquidGlassCard(
                        isDark = glass.isDark,
                        enabled = true,
                        shape = RoundedCornerShape(12.dp),
                    ),
                content = content,
            )
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(content = content)
            }
        }
    }
}

/** 分组卡片内两行之间的细线（从内容左缘 16dp 起，不断到卡片右缘）。 */
@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
    )
}

/**
 * 分组卡片内的一行：标题 16sp Regular（bodyLarge）、副标题 12sp（bodySmall，次级色）、
 * 左侧可选图标（24dp，次级色）、右侧可选尾部控件（开关/单选/箭头/文字）。
 * 点整行触发 onClick（为 null 时不可点）；enabled=false 时标题与图标变暗。
 */
@Composable
fun SettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    leading: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}
