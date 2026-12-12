package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore

/**
 * 省电页（0.2.8 重写，官方结构）。
 * 省电模式：关闭 / 低于阈值时开启（滑条调电量阈值 5~50%，默认 10%）
 * / 开启；生效条件 = 开启，或（自动 且 当前电量 ≤ 阈值），
 * 电量用 BatteryManager 在启动/回到前台时评估（SettingsStore.refreshPowerSaverState）。
 * 生效时真实关掉的三件事（0.2.5 已有）：动画、媒体自动下载、自动翻译预取。
 * 省电选项全是真开关：动态贴纸 / 动态表情符号（0.2.79，.tgs 自 0.2.44 起
 * Lottie 真渲染，关掉只显示静态缩略图；省电生效时也不播）；
 * 自动播放视频 / 自动播放 GIF（接视频点按播放）；
 * 启用平滑过渡是真开关（接转场动画门控）。
 */
@Composable
fun PowerSaverPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val powerSaver by settings.powerSaver.collectAsState()
    val mode by settings.powerSaverMode.collectAsState()
    val threshold by settings.powerSaverThreshold.collectAsState()
    val smoothTransitions by settings.smoothTransitions.collectAsState()
    val autoplayVideo by settings.autoplayVideo.collectAsState()
    val autoplayGif by settings.autoplayGif.collectAsState()
    val animateStickers by settings.animateStickers.collectAsState()
    val animateEmoji by settings.animateEmoji.collectAsState()
    val battery = settings.batteryLevel()
    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)

    fun setMode(newMode: String) {
        settings.setPowerSaverMode(newMode)
        settings.refreshPowerSaverState()
    }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "省电", onBack = onBack) {
        SettingsGroup(title = "省电模式") {
            for ((value, label) in listOf(
                "off" to "关闭",
                "auto" to "电量低于阈值时开启",
                "on" to "开启",
            )) {
                SettingsRow(
                    title = label,
                    subtitle = when (value) {
                        "auto" -> "电量 ≤ $threshold% 时自动开启"
                        "on" -> "一直开启"
                        else -> "不省电"
                    },
                    onClick = { setMode(value) },
                    trailing = {
                        RadioButton(
                            selected = mode == value,
                            onClick = { setMode(value) },
                        )
                    },
                )
            }
        }
        if (mode == "auto") {
            Spacer(modifier = Modifier.height(16.dp))
            SettingsGroup(title = "电量阈值") {
                SettingsRow(
                    title = "低于 $threshold% 时开启",
                    subtitle = if (battery >= 0) "当前电量：$battery%" else "当前电量：读取不到",
                )
                Slider(
                    value = threshold.toFloat(),
                    onValueChange = { settings.setPowerSaverThreshold(it.toInt()) },
                    onValueChangeFinished = { settings.refreshPowerSaverState() },
                    valueRange = 5f..50f,
                    steps = 44,
                    modifier = Modifier.height(48.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "当前状态") {
            SettingsRow(
                title = "省电模式",
                subtitle = if (powerSaver) "已生效" else "未生效" +
                    if (mode == "auto" && battery >= 0) "（当前电量 $battery%，阈值 $threshold%）" else "",
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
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
        SettingsGroup(title = "省电选项") {
            SettingsRow(
                title = "动态贴纸",
                subtitle = "关掉后动态贴纸只显示静态图（省电生效时也不播）",
                trailing = {
                    Switch(
                        checked = animateStickers,
                        onCheckedChange = { settings.setAnimateStickers(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "动态表情符号",
                subtitle = "关掉后动态表情只显示静态图（省电生效时也不播）",
                trailing = {
                    Switch(
                        checked = animateEmoji,
                        onCheckedChange = { settings.setAnimateEmoji(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "自动播放视频",
                subtitle = "聊天里的视频点按才播放，还是自动播放",
                trailing = {
                    Switch(
                        checked = autoplayVideo,
                        onCheckedChange = { settings.setAutoplayVideo(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "自动播放 GIF",
                subtitle = "聊天里的动图自动播放",
                trailing = {
                    Switch(
                        checked = autoplayGif,
                        onCheckedChange = { settings.setAutoplayGif(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "过渡") {
            SettingsRow(
                title = "启用平滑过渡",
                subtitle = "页面切换与消息进场用平滑动画（省电生效时不播）",
                trailing = {
                    Switch(
                        checked = smoothTransitions,
                        onCheckedChange = { settings.setSmoothTransitions(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "省电生效时，上面“省电模式下会关掉”的三项按省电走，开关本身不动：" +
                "关掉省电就按原来的开关恢复，不用重新设置。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}
