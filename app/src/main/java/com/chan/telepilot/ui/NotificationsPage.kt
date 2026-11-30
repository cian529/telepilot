package com.chan.telepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore

/**
 * 通知页（0.2.2，设置 → 通知）。
 * 标记是真开关：关了聊天列表、分类标签与底部导航的未读角标都不显示
 * （settings.showUnreadBadge，默认开）。
 * 声音、通话尚未接入：点进去是“即将推出”占位页，
 * 不做点了没反应的假开关。
 */
@Composable
fun NotificationsPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val showUnreadBadge by settings.showUnreadBadge.collectAsState()
    var comingSoon by remember { mutableStateOf<Pair<String, String>?>(null) }
    BackHandler(enabled = comingSoon != null) { comingSoon = null }

    val soon = comingSoon
    if (soon != null) {
        ComingSoonPage(
            title = soon.first,
            description = soon.second,
            onBack = { comingSoon = null },
        )
        return
    }

    SettingsSubPageScaffold(title = "通知", onBack = onBack) {
        SettingsGroup(title = "通知") {
            SettingsMenuRow(
                title = "声音",
                subtitle = "新消息提示音",
                icon = Icons.Default.VolumeUp,
                iconBackground = Color(0xFFE91E63),
                onClick = {
                    comingSoon = "声音" to "新消息提示音设置即将推出。"
                },
            )
            SettingsDivider()
            SettingsMenuRow(
                title = "通话",
                subtitle = "来电提醒与铃声",
                icon = Icons.Default.Call,
                iconBackground = Color(0xFF4CAF50),
                onClick = {
                    comingSoon = "通话" to "通话提醒设置即将推出，通话功能本身也尚未接入。"
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "标记",
                subtitle = "在聊天列表与底部导航显示未读角标",
                icon = Icons.Default.Badge,
                onClick = { settings.setShowUnreadBadge(!showUnreadBadge) },
                trailing = {
                    Switch(
                        checked = showUnreadBadge,
                        onCheckedChange = { settings.setShowUnreadBadge(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
