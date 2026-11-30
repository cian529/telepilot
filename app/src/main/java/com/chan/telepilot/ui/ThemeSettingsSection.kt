package com.chan.telepilot.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.AppBackgroundBrush

/**
 * 设置页里的主题 + 聊天背景（0.2.2，拆成两个独立小节，供设置菜单的子页面复用）。
 *
 * 主题三选：跟随系统（system）/ 浅色（light）/ 深色（dark），调
 * settings.setThemeMode；MainActivity 按 themeMode 决定传给
 * TelePilotTheme 的 darkTheme。
 *
 * 聊天背景五选：默认（default，深蓝灰渐变）/ 绿 / 蓝 / 紫 / 自定义图片；
 * 图片用 OpenDocument 选，存 `image:<uri>`，并取持久读权限
 * （takePersistableUriPermission），重启后仍能读到图。
 * 点“自定义图片”行打开选图（可换一张）；选了自定义图后出现
 * “清除自定义图片”行，点它回默认。
 */
@Composable
fun ThemeModeSettings(settings: SettingsStore) {
    val themeMode by settings.themeMode.collectAsState()

    SettingsGroup(title = "主题") {
        ThemeOptionRow(
            label = "跟随系统",
            selected = themeMode == "system",
            onClick = { settings.setThemeMode("system") },
        )
        SettingsDivider()
        ThemeOptionRow(
            label = "浅色",
            selected = themeMode == "light",
            onClick = { settings.setThemeMode("light") },
        )
        SettingsDivider()
        ThemeOptionRow(
            label = "深色",
            selected = themeMode == "dark",
            onClick = { settings.setThemeMode("dark") },
        )
    }
}

@Composable
fun ChatBackgroundSettings(settings: SettingsStore) {
    val chatBackground by settings.chatBackground.collectAsState()
    val context = LocalContext.current

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // OpenDocument 的 Uri 支持持久授权：取一次，重启后仍能读图。
        try {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // 个别文档提供方不支持持久授权时忽略（解不出图会回落 default）。
        }
        settings.setChatBackground("image:$uri")
    }

    val isCustomImage = chatBackground.startsWith("image:")

    SettingsGroup(title = "聊天背景") {
        BackgroundOptionRow(
            label = "默认",
            selected = chatBackground == "default",
            onClick = { settings.setChatBackground("default") },
            preview = {
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape)
                        .background(brush = AppBackgroundBrush)
                )
            },
        )
        SettingsDivider()
        BackgroundOptionRow(
            label = "绿",
            selected = chatBackground == "green",
            onClick = { settings.setChatBackground("green") },
            preview = {
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape)
                        .background(Color(0xFF0B2E1F))
                )
            },
        )
        SettingsDivider()
        BackgroundOptionRow(
            label = "蓝",
            selected = chatBackground == "blue",
            onClick = { settings.setChatBackground("blue") },
            preview = {
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape)
                        .background(Color(0xFF0B1E33))
                )
            },
        )
        SettingsDivider()
        BackgroundOptionRow(
            label = "紫",
            selected = chatBackground == "purple",
            onClick = { settings.setChatBackground("purple") },
            preview = {
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape)
                        .background(Color(0xFF1D1528))
                )
            },
        )
        SettingsDivider()
        // 自定义图片：点整行打开系统选图（可换一张）；单选态表示当前在用它。
        SettingsRow(
            title = if (isCustomImage) "自定义图片（已选）" else "自定义图片",
            icon = Icons.Default.Image,
            onClick = { pickImage.launch(arrayOf("image/*")) },
            trailing = {
                RadioButton(
                    selected = isCustomImage,
                    onClick = { pickImage.launch(arrayOf("image/*")) },
                )
            },
        )
        if (isCustomImage) {
            SettingsDivider()
            SettingsRow(
                title = "清除自定义图片",
                onClick = { settings.setChatBackground("default") },
            )
        }
    }
}

@Composable
private fun ThemeOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    SettingsRow(
        title = label,
        onClick = onClick,
        trailing = {
            RadioButton(selected = selected, onClick = onClick)
        },
    )
}

@Composable
private fun BackgroundOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    SettingsRow(
        title = label,
        onClick = onClick,
        leading = {
            Box(
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            ) { preview() }
        },
        trailing = {
            RadioButton(selected = selected, onClick = onClick)
        },
    )
}
