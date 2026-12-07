package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.AccentColors
import kotlinx.coroutines.launch

/**
 * 聊天设置页（0.2.5，设置 → 聊天设置，真功能）。
 * - 主题（跟随系统/浅色/深色，ThemeModeSettings）+ 聊天背景（ChatBackgroundSettings），
 *   改了立刻生效并记住；
 * - 夜间模式开关：开 = 深色主题，关 = 跟随系统（浅色在主题三选里选）；
 * - 动画效果开关（animationsEnabled）：开着消息进场淡入+上滑、页面切换滑动/淡入；
 *   关掉全部静止、瞬时切换。省电模式开着时动画视为关（这里置灰并注明）；
 * - 自动翻译保留原入口（TranslateSettingsSection）。
 * 0.2.7 新增（照官方聊天设置三图）：
 * - 主题颜色：五档强调色，点了整站 primary 真跟着变；
 * - 消息圆角：滑条调气泡圆角（4~24dp），对话页实时生效；
 * - 预览聊天列表：两行/三行切换，主页预览行数跟着变；
 * - 应用图标：三款 activity-alias 切换；
 * - 应用内浏览器 / 回车发送 / 直接分享 / 显示 18+ 内容 四个开关；
 * - 名称颜色、贴纸与表情两个入口（各自是真功能页）。
 * 动画贴纸（.tgs）不做：项目无 Lottie 依赖，贴纸消息目前只显示占位、
 * 根本不渲染动效，这版先做界面与消息动效。
 */
@Composable
fun ChatSettingsPage(
    settings: SettingsStore,
    client: TdLibClient?,
    onBack: () -> Unit,
    onOpenNameColor: () -> Unit,
    onOpenStickers: () -> Unit,
) {
    val themeMode by settings.themeMode.collectAsState()
    val animationsEnabled by settings.animationsEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    // 0.2.61：本页的玻璃状态（下面的脚手架 + 主题/背景/翻译三个 section 共用）。
    val glass = rememberSettingsGlass(settings)
    // 0.2.8：纯黑也算夜间模式（深色/纯黑都算开；关 → 跟随系统；开 → 深色）。
    val nightMode = themeMode == "dark" || themeMode == "pureblack"

    // 0.2.7：18+ 开关读 TDLib 当前值（SetOption ignore_sensitive_content_restrictions）。
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val scope = rememberCoroutineScope()
    var sensitiveVisible by remember { mutableStateOf(false) }
    LaunchedEffect(repository) {
        sensitiveVisible = repository?.isSensitiveContentVisible() ?: false
    }

    // 0.2.61：整页包玻璃壳——各 SettingsGroup 自动变玻璃卡片；
    // Liquid Glass 开关行本身也在里面，关掉后整页恢复原样。
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "聊天设置", onBack = onBack) {
        SettingsGroup(title = "外观") {
            SettingsRow(
                title = "夜间模式",
                subtitle = when (themeMode) {
                    "pureblack" -> "纯黑主题"
                    "dark" -> "深色主题"
                    else -> "关闭后跟随系统"
                },
                onClick = {
                    // 0.2.15：只换模式，不换壁纸（主题配壁纸已整个拿掉）。
                    settings.setThemeMode(if (nightMode) "system" else "dark")
                },
                trailing = {
                    Switch(
                        checked = nightMode,
                        onCheckedChange = { on ->
                            settings.setThemeMode(if (on) "dark" else "system")
                        },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "动画效果",
                subtitle = if (powerSaver) {
                    "省电模式已开启，动画已暂停"
                } else if (animationsEnabled) {
                    "消息淡入、页面切换"
                } else {
                    "已关闭，界面瞬时切换"
                },
                enabled = !powerSaver,
                onClick = { settings.setAnimationsEnabled(!animationsEnabled) },
                trailing = {
                    Switch(
                        checked = animationsEnabled && !powerSaver,
                        enabled = !powerSaver,
                        onCheckedChange = { settings.setAnimationsEnabled(it) },
                    )
                },
            )
            // 0.2.64：开屏动画开关（默认开；关了冷启动直接进主界面，不播纸飞机）。
            SettingsDivider()
            val splashEnabled by settings.splashEnabled.collectAsState()
            SettingsRow(
                title = "开屏动画",
                subtitle = if (splashEnabled) {
                    "启动时播放纸飞机动画"
                } else {
                    "已关闭，启动直接进主界面"
                },
                onClick = { settings.setSplashEnabled(!splashEnabled) },
                trailing = {
                    Switch(
                        checked = splashEnabled,
                        onCheckedChange = { settings.setSplashEnabled(it) },
                    )
                },
            )
            // 0.2.56：Liquid Glass（实验功能，默认关）——顶栏、底部导航、悬浮按钮、
            // 弹窗变玻璃（Haze 实时模糊 + AGSL 折射 + 边缘高光），聊天列表每行变
            // 轻量玻璃。省电模式开着时模糊自动降级成半透明底（开关本身不用关）。
            SettingsDivider()
            val liquidGlass by settings.liquidGlassEnabled.collectAsState()
            SettingsRow(
                title = "Liquid Glass",
                subtitle = if (powerSaver) {
                    "省电模式已开启，模糊已暂停（只留玻璃底色）"
                } else if (liquidGlass) {
                    "顶栏、底栏、悬浮按钮、设置页已变玻璃"
                } else {
                    "顶栏、底栏、悬浮按钮、设置页变玻璃（实验功能）"
                },
                onClick = { settings.setLiquidGlassEnabled(!liquidGlass) },
                trailing = {
                    Switch(
                        checked = liquidGlass,
                        onCheckedChange = { settings.setLiquidGlassEnabled(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // ---- 0.2.7：主题颜色（五档强调色，点了真改主题）----
        // 0.2.15：只留圆圈，点颜色只换强调色，不换壁纸（用户：主题颜色不应该有壁纸）。
        val accentKey by settings.accentColor.collectAsState()
        SettingsGroup(title = "主题颜色") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for (option in AccentColors.options) {
                    val selected = accentKey == option.key
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { settings.setAccentColor(option.key) },
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(option.color)
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            2.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text(
                                    text = "✓",
                                    color = androidx.compose.ui.graphics.Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "当前：${AccentColors.options.firstOrNull { it.key == accentKey }?.label ?: "蓝"}；点颜色只换强调色，壁纸在聊天背景里单独换。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // ---- 0.2.7：消息（圆角滑条 + 列表预览行数）----
        val bubbleRadius by settings.bubbleRadius.collectAsState()
        // 0.2.21：气泡透明度（默认 75%，0 全透明、100 不透明）。
        val bubbleOpacity by settings.bubbleOpacity.collectAsState()
        val previewLines by settings.chatListPreviewLines.collectAsState()
        SettingsGroup(title = "消息") {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "消息圆角：${bubbleRadius}dp",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = bubbleRadius.toFloat(),
                    onValueChange = { settings.setBubbleRadius(it.toInt().coerceIn(4, 24)) },
                    valueRange = 4f..24f,
                    steps = 19,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "滑条实时生效，对话页气泡圆角跟着变。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 0.2.21：气泡透明度滑条（圆角滑条同款，0% 全透明、100% 不透明）。
                Text(
                    text = "气泡透明度：${bubbleOpacity}%",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = bubbleOpacity.toFloat(),
                    onValueChange = { settings.setBubbleOpacity(it.toInt().coerceIn(0, 100)) },
                    valueRange = 0f..100f,
                    steps = 99,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "滑条实时生效，对话页气泡跟着变透；0% 全透明、100% 不透明。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // 0.2.29：消息字体大小滑条（气泡透明度滑条同款，默认 19sp = 现在的字号，
                // 可调 14~22sp；只改聊天消息气泡正文——正文、译文、配文、引用、链接预览
                // 正文；主页列表与设置页等其他页面字号不动）。
                val messageFontSize by settings.messageFontSize.collectAsState()
                Text(
                    text = "消息字体大小：${messageFontSize}sp",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Slider(
                    value = messageFontSize.toFloat(),
                    onValueChange = { settings.setMessageFontSize(it.toInt().coerceIn(14, 22)) },
                    valueRange = 14f..22f,
                    steps = 7,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "滑条实时生效，对话页气泡正文跟着变大变小；默认 19sp。14sp 最小、22sp 最大。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingsDivider()
            SettingsRow(
                title = "预览聊天列表",
                subtitle = "主页每条聊天显示 $previewLines 行预览",
                onClick = {
                    settings.setChatListPreviewLines(if (previewLines == 2) 3 else 2)
                },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (lines in listOf(2, 3)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (previewLines == lines) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    )
                                    .clickable { settings.setChatListPreviewLines(lines) }
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "$lines 行",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (previewLines == lines) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // ---- 0.2.7：应用（图标 + 浏览器 + 回车发送 + 直接分享 + 18+）----
        val context = LocalContext.current
        val appIconKey by settings.appIcon.collectAsState()
        val inAppBrowser by settings.inAppBrowser.collectAsState()
        val sendOnEnter by settings.sendOnEnter.collectAsState()
        val directShare by settings.directShare.collectAsState()
        SettingsGroup(title = "应用") {
            for (key in AppIconHelper.options) {
                val selected = appIconKey == key
                SettingsRow(
                    title = "图标：${AppIconHelper.labelFor(key)}",
                    subtitle = if (selected) "当前使用" else null,
                    onClick = {
                        AppIconHelper.switchTo(context, key)
                        settings.setAppIcon(key)
                    },
                    trailing = {
                        if (selected) {
                            Text(
                                text = "✓",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
                if (key != AppIconHelper.options.last()) SettingsDivider()
            }
            SettingsDivider()
            SettingsRow(
                title = "应用内浏览器",
                subtitle = if (inAppBrowser) "链接在应用内打开" else "链接走系统浏览器",
                onClick = { settings.setInAppBrowser(!inAppBrowser) },
                trailing = {
                    Switch(
                        checked = inAppBrowser,
                        onCheckedChange = { settings.setInAppBrowser(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "使用回车键发送消息",
                subtitle = if (sendOnEnter) "回车直接发送" else "回车换行，点纸飞机发送",
                onClick = { settings.setSendOnEnter(!sendOnEnter) },
                trailing = {
                    Switch(
                        checked = sendOnEnter,
                        onCheckedChange = { settings.setSendOnEnter(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "直接分享",
                subtitle = if (directShare) {
                    "分享面板里直接出现最近的聊天"
                } else {
                    "关掉后分享面板不再显示聊天快捷方式"
                },
                onClick = { settings.setDirectShare(!directShare) },
                trailing = {
                    Switch(
                        checked = directShare,
                        onCheckedChange = { settings.setDirectShare(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "显示 18+ 内容",
                subtitle = if (sensitiveVisible) "已开启" else "已关闭",
                enabled = repository != null,
                onClick = {
                    val repo = repository ?: return@SettingsRow
                    val next = !sensitiveVisible
                    sensitiveVisible = next
                    scope.launch {
                        if (!repo.setSensitiveContentVisible(next)) {
                            sensitiveVisible = !next
                        }
                    }
                },
                trailing = {
                    Switch(
                        checked = sensitiveVisible,
                        enabled = repository != null,
                        onCheckedChange = { on ->
                            val repo = repository ?: return@Switch
                            sensitiveVisible = on
                            scope.launch {
                                if (!repo.setSensitiveContentVisible(on)) {
                                    sensitiveVisible = !on
                                }
                            }
                        },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // ---- 0.2.7：名称颜色、贴纸与表情（真功能页）----
        SettingsGroup(title = "个性化") {
            SettingsRow(
                title = "名称颜色",
                subtitle = "我的名字和个人资料页的强调色",
                onClick = onOpenNameColor,
            )
            SettingsDivider()
            SettingsRow(
                title = "贴纸与表情",
                subtitle = "已安装 / 已归档的贴纸包管理",
                onClick = onOpenStickers,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        ThemeModeSettings(settings)
        Spacer(modifier = Modifier.height(24.dp))
        ChatBackgroundSettings(settings)
        Spacer(modifier = Modifier.height(24.dp))
        TranslateSettingsSection(settings)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "动画贴纸（.tgs）暂不支持动效：本版先做界面与消息动效，贴纸动效下版再做。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}
