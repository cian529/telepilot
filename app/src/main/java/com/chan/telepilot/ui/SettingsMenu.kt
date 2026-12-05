package com.chan.telepilot.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.appBackground
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

/**
 * 设置菜单行（0.2.2，官方 Telegram 样式）：
 * 每行一个彩色圆角方块图标（32dp、8dp 圆角、白图标）+ 标题 16sp +
 * 灰色副标题 12sp，行尾默认是右箭头（可换成自定义尾部，如当前值/对勾）。
 * 行高 56dp（与 SettingsRow 一致），放在 SettingsGroup 卡片里用。
 */
@Composable
fun SettingsMenuRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    iconBackground: Color,
    onClick: () -> Unit,
    trailingText: String? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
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
        if (trailingText != null) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 设置子页面脚手架（0.2.2）：顶部返回箭头 + 标题，下面是可滚动内容
 * （页边距 16dp）。子页面里的返回由调用方接（SettingsScreen 的 subPage 状态）。
 *
 * 0.2.61：子页顶栏铺玻璃——从 LocalSettingsGlass 取本页的玻璃状态（各子页
 * 顶层已包 SettingsGlassScope，不用改 28 个调用点；没包壳的调用点（如主
 * 页已归档）取到默认值全关，原样）。开着时顶栏是通栏玻璃胶囊（56dp 高、
 * 28dp 圆角、左右 12dp 边距，与主页顶栏同款），滚动内容挂 haze 作背景层；
 * 关着时恢复原来顶栏（48dp 行、左右 4dp 边距），一点残留没有。
 */
@Composable
fun SettingsSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = LocalSettingsGlass.current
    val scaffoldHazeState = remember { HazeState() }
    // 顶栏内容（返回键 + 标题），开/关两分支共用，Row 的 modifier 各用各的。
    val headerContent: @Composable () -> Unit = {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding(),
    ) {
        if (glass.enabled) {
            LiquidGlassBox(
                hazeState = scaffoldHazeState,
                enabled = true,
                blurEnabled = !glass.powerSaver,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                        .padding(start = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    headerContent()
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                headerContent()
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glass.enabled) Modifier.haze(scaffoldHazeState) else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            content = content,
        )
    }
}

/**
 * “即将推出”占位页（0.2.2）：一时接不上的设置项先做入口，点进来看到这页，
 * 而不是点了没反应的假开关。标题 + 一句说明，不做任何假功能。
 */
@Composable
fun ComingSoonPage(
    title: String,
    description: String,
    onBack: () -> Unit,
) {
    SettingsSubPageScaffold(title = title, onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Default.HourglassEmpty,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "即将推出",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}
