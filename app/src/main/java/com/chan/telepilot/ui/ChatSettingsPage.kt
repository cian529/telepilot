package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore

/**
 * 聊天设置页（0.2.5，设置 → 聊天设置，真功能）。
 * - 主题（跟随系统/浅色/深色，ThemeModeSettings）+ 聊天背景（ChatBackgroundSettings），
 *   改了立刻生效并记住；
 * - 夜间模式开关：开 = 深色主题，关 = 跟随系统（浅色在主题三选里选）；
 * - 动画效果开关（animationsEnabled）：开着消息进场淡入+上滑、页面切换滑动/淡入；
 *   关掉全部静止、瞬时切换。省电模式开着时动画视为关（这里置灰并注明）；
 * - 自动翻译保留原入口（TranslateSettingsSection）。
 * 动画贴纸（.tgs）不做：项目无 Lottie 依赖，贴纸消息目前只显示占位、
 * 根本不渲染动效，这版先做界面与消息动效。
 */
@Composable
fun ChatSettingsPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val themeMode by settings.themeMode.collectAsState()
    val animationsEnabled by settings.animationsEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val nightMode = themeMode == "dark"

    SettingsSubPageScaffold(title = "聊天设置", onBack = onBack) {
        SettingsGroup(title = "外观") {
            SettingsRow(
                title = "夜间模式",
                subtitle = if (nightMode) "深色主题" else "关闭后跟随系统",
                onClick = {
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
                    "消息淡入、页面滑动切换"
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
