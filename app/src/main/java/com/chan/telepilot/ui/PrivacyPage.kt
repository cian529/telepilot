package com.chan.telepilot.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch

/**
 * 隐私与安全页（0.2.5，设置 → 隐私与安全，真功能）。
 * - 最后上线时间可见性：GetUserPrivacySettingRules / SetUserPrivacySettingRules，
 *   setting=UserPrivacySettingShowStatus，三档（所有人/联系人/没人）；
 *   服务端规则混杂时显示“自定义”，不提供编辑入口（不做假的三档映射）。
 * - 登录设备：已有的真功能 DevicesPage（GetActiveSessions/TerminateSession），
 *   从这里跳过去。
 * - 通行密钥：TDLib 1.8.71 没有对应接口，诚实标“即将推出”，不做假开关。
 */
@Composable
fun PrivacyPage(
    client: TdLibClient?,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var visibility by remember { mutableStateOf("") }
    var passkeySoon by remember { mutableStateOf(false) }
    BackHandler(enabled = passkeySoon) { passkeySoon = false }

    if (passkeySoon) {
        ComingSoonPage(
            title = "通行密钥",
            description = "TDLib 1.8.71 没有通行密钥接口，无法实现免密登录，敬请期待后续版本。",
            onBack = { passkeySoon = false },
        )
        return
    }

    LaunchedEffect(repository) {
        visibility = repository?.loadStatusVisibility() ?: ""
    }

    fun setVisibility(mode: String) {
        val previous = visibility
        visibility = mode
        scope.launch {
            val ok = repository?.setStatusVisibility(mode) == true
            if (!ok) {
                visibility = previous
                Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    SettingsSubPageScaffold(title = "隐私与安全", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        SettingsGroup(title = "最后上线时间") {
            VisibilityRow(
                label = "所有人",
                selected = visibility == "all",
                onClick = { setVisibility("all") },
            )
            SettingsDivider()
            VisibilityRow(
                label = "我的联系人",
                selected = visibility == "contacts",
                onClick = { setVisibility("contacts") },
            )
            SettingsDivider()
            VisibilityRow(
                label = "没人",
                selected = visibility == "nobody",
                onClick = { setVisibility("nobody") },
            )
            if (visibility == "custom") {
                SettingsDivider()
                SettingsRow(
                    title = "自定义",
                    subtitle = "服务端规则较复杂，暂不支持在本页编辑",
                )
            }
            if (visibility.isEmpty()) {
                SettingsDivider()
                SettingsRow(
                    title = "正在加载…",
                    subtitle = "正在读取当前设置",
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "登录设备") {
            SettingsMenuRow(
                title = "登录设备",
                subtitle = "查看已登录的设备",
                icon = Icons.Default.Devices,
                iconBackground = Color(0xFF5288C1),
                onClick = onOpenDevices,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "通行密钥") {
            SettingsMenuRow(
                title = "通行密钥",
                subtitle = "免密登录（TDLib 暂不支持）",
                icon = Icons.Default.Key,
                iconBackground = Color(0xFF7048E8),
                onClick = { passkeySoon = true },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun VisibilityRow(label: String, selected: Boolean, onClick: () -> Unit) {
    SettingsRow(
        title = label,
        onClick = onClick,
        trailing = {
            RadioButton(selected = selected, onClick = onClick)
        },
    )
}
