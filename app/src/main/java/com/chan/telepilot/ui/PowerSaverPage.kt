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
 * 省电页（0.2.5，设置 → 省电，真功能）。
 * 开关状态存 SettingsStore.powerSaver，重启还在。打开时实际关掉的三件事
 * （只写代码里真实有的行为，不编没有的东西）：
 * 1. 动画视为关（animationsEnabled 不动，但界面与消息动效全部静止）；
 * 2. 自动下载视为全关（数据与存储的 6 个开关不动，但下载入口直接返回 null，
 *    图片显示“点按下载”手动触发）；
 * 3. 自动翻译不自动预取（autoTranslate 开关不动，但气泡进入可见时不再自动翻，
 *    只手动点“翻译”才翻）。
 * 页面写明以上三条，关掉省电立即恢复。
 */
@Composable
fun PowerSaverPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val powerSaver by settings.powerSaver.collectAsState()

    SettingsSubPageScaffold(title = "省电", onBack = onBack) {
        SettingsGroup(title = "省电模式") {
            SettingsRow(
                title = "省电模式",
                subtitle = if (powerSaver) "已开启" else "降低耗电与后台活动",
                onClick = { settings.setPowerSaver(!powerSaver) },
                trailing = {
                    Switch(
                        checked = powerSaver,
                        onCheckedChange = { settings.setPowerSaver(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "省电模式下会关掉") {
            SettingsRow(
                title = "动画效果",
                subtitle = "界面转场与消息进场动画全部静止",
            )
            SettingsDivider()
            SettingsRow(
                title = "媒体自动下载",
                subtitle = "照片、视频、文件都不自动下，点按才下载",
            )
            SettingsDivider()
            SettingsRow(
                title = "自动翻译预取",
                subtitle = "外语消息不再自动翻，只手动点“翻译”才翻",
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "这三项的开关本身不动：关掉省电模式就按原来的开关恢复，" +
                "不用重新设置。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}
