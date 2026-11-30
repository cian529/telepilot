package com.chan.telepilot.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.AppBackgroundBrush
import com.chan.telepilot.ui.theme.SectionLabelStyle

/**
 * 设置页里的主题 + 聊天背景分区（SettingsScreen 内部调用）。
 *
 * 主题三选：跟随系统（system）/ 浅色（light）/ 深色（dark），调
 * settings.setThemeMode；MainActivity 按 themeMode 决定传给
 * TelePilotTheme 的 darkTheme。
 *
 * 聊天背景五选：默认（default，紫渐变）/ 绿 / 蓝 / 紫 / 自定义图片；
 * 图片用 OpenDocument 选，存 `image:<uri>`，并取持久读权限
 * （takePersistableUriPermission），重启后仍能读到图。
 */
@Composable
fun ThemeSettingsSection(settings: SettingsStore) {
    val themeMode by settings.themeMode.collectAsState()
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

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "主题",
            style = SectionLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        ThemeOptionRow(
            label = "跟随系统",
            selected = themeMode == "system",
            onClick = { settings.setThemeMode("system") },
        )
        ThemeOptionRow(
            label = "浅色",
            selected = themeMode == "light",
            onClick = { settings.setThemeMode("light") },
        )
        ThemeOptionRow(
            label = "深色",
            selected = themeMode == "dark",
            onClick = { settings.setThemeMode("dark") },
        )

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "聊天背景",
            style = SectionLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        BackgroundOptionRow(
            label = "默认",
            selected = chatBackground == "default",
            onClick = { settings.setChatBackground("default") },
            preview = { Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(brush = AppBackgroundBrush)) },
        )
        BackgroundOptionRow(
            label = "绿",
            selected = chatBackground == "green",
            onClick = { settings.setChatBackground("green") },
            preview = { Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF0B2E1F))) },
        )
        BackgroundOptionRow(
            label = "蓝",
            selected = chatBackground == "blue",
            onClick = { settings.setChatBackground("blue") },
            preview = { Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF0B1E33))) },
        )
        BackgroundOptionRow(
            label = "紫",
            selected = chatBackground == "purple",
            onClick = { settings.setChatBackground("purple") },
            preview = { Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF1D1528))) },
        )
        // 自定义图片：点整行（或“选择图片”按钮）都打开系统选图。
        // 按钮放第二行，避免窄屏上单行溢出。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { pickImage.launch(arrayOf("image/*")) }
                .padding(vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = isCustomImage,
                    onClick = { pickImage.launch(arrayOf("image/*")) },
                )
                Text(
                    text = if (isCustomImage) "自定义图片（已选）" else "自定义图片",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier.padding(start = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { pickImage.launch(arrayOf("image/*")) }) {
                    Text(text = if (isCustomImage) "换一张" else "选择图片")
                }
                if (isCustomImage) {
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(onClick = { settings.setChatBackground("default") }) {
                        Text(text = "清除自定义图片")
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun BackgroundOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Box(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        ) { preview() }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
