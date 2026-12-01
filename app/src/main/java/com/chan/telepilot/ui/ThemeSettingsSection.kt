package com.chan.telepilot.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.chan.telepilot.R
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.AppBackgroundBrush

/**
 * 设置页里的主题 + 聊天背景（0.2.2，拆成两个独立小节，供设置菜单的子页面复用）。
 *
 * 主题四选：跟随系统（system）/ 浅色（light）/ 深色（dark）/ 纯黑（pureblack），调
 * settings.applyThemeMode（0.2.14：换主题 +（开关开着）换配套壁纸）；
 * MainActivity 按 themeMode 决定传给
 * TelePilotTheme 的 darkTheme / pureBlack（纯黑 = 背景 #000000，对方气泡
 * 提亮到 #25364A，见 BubbleColors.OtherPureBlack）。
 *
 * 聊天背景：默认（default，深蓝灰渐变）/ 绿 / 蓝 / 紫 / 纯黑（0.2.14，#000000）/
 * 自定义图片；点“自定义图片”行打开选图（可换一张）；选了自定义图后出现
 * “清除自定义图片”行，点它回默认。
 * 0.2.7：再加三张内置背景（纸飞机夜空/暗色极光/深色几何，drawable-nodpi，
 * 存 `builtin:plane|aurora|geo`），点缩略图就换上，选中描边。
 * 0.2.14：再加十张科幻内置图（`builtin:scifi_01..10`，美女+机械人+科幻风），
 * 动态视差只对这十张生效；纯黑主题配纯黑壁纸，主题页有“选主题时同时换壁纸”开关。
 */
@Composable
fun ThemeModeSettings(settings: SettingsStore) {
    val themeMode by settings.themeMode.collectAsState()
    // 0.2.14：选主题时同时换配套壁纸（默认开）——关了只换颜色，壁纸不动。
    val followWallpaper by settings.themeFollowWallpaper.collectAsState()

    SettingsGroup(title = "主题") {
        ThemeOptionRow(
            label = "跟随系统",
            selected = themeMode == "system",
            onClick = { settings.applyThemeMode("system") },
        )
        SettingsDivider()
        ThemeOptionRow(
            label = "浅色",
            selected = themeMode == "light",
            onClick = { settings.applyThemeMode("light") },
        )
        SettingsDivider()
        ThemeOptionRow(
            label = "深色",
            selected = themeMode == "dark",
            onClick = { settings.applyThemeMode("dark") },
        )
        SettingsDivider()
        ThemeOptionRow(
            label = "纯黑",
            selected = themeMode == "pureblack",
            onClick = { settings.applyThemeMode("pureblack") },
        )
        SettingsDivider()
        SettingsRow(
            title = "选主题时同时换壁纸",
            subtitle = if (followWallpaper) {
                "换主题会换上配套壁纸（纯黑主题配纯黑壁纸）"
            } else {
                "已关：只换颜色，壁纸不动"
            },
            onClick = { settings.setThemeFollowWallpaper(!followWallpaper) },
            trailing = {
                Switch(
                    checked = followWallpaper,
                    onCheckedChange = { settings.setThemeFollowWallpaper(it) },
                )
            },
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
        // 0.2.14：纯黑（#000000 纯色，单独一张，不算在 10 张科幻图里；纯黑主题的配套壁纸）。
        BackgroundOptionRow(
            label = "纯黑",
            selected = chatBackground == "black",
            onClick = { settings.setChatBackground("black") },
            preview = {
                Box(
                    modifier = Modifier.size(24.dp).clip(CircleShape)
                        .background(Color.Black)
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
        // 0.2.7：内置背景（三张图，点缩略图即换，选中描边；3 号浅色水彩他不要，没放进来）。
        // 0.2.14：再加 10 张科幻图（赛博朋克/太空宇航员/未来女战士/白衣仿生人/
        // 沙漠机甲/雪原极光/深海仿生人/赛博歌手/未来都市女警/机械花园，美女+机械人+
        // 科幻风；动态视差只对这 10 张生效）。13 张按 3 列排，点缩略图即换。
        SettingsDivider()
        SettingsRow(title = "内置背景")
        for (chunk in BuiltinBackgrounds.chunked(3)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for ((key, label, resId) in chunk) {
                    val selected = chatBackground == "builtin:$key"
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        Image(
                            painter = painterResource(resId),
                            contentDescription = label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { settings.setChatBackground("builtin:$key") },
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                // 最后一行不满 3 张时补空白占位，保持三列对齐。
                repeat(3 - chunk.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 内置背景（0.2.7 三张 + 0.2.14 十张科幻图）：key 存 chatBackground，label 显示用，图在 drawable-nodpi。 */
private val BuiltinBackgrounds = listOf(
    Triple("plane", "纸飞机夜空", R.drawable.bg_plane),
    Triple("aurora", "暗色极光", R.drawable.bg_aurora),
    Triple("geo", "深色几何", R.drawable.bg_geo),
) + SciFiBackgrounds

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
