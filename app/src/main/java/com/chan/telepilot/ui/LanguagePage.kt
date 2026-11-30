package com.chan.telepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 语言页（0.2.2，设置 → 语言）。
 * 目前只有简体中文（已选中）；英文点进去是“即将推出”占位页，
 * 界面翻译尚未做，不做点了没反应的假选项。
 */
@Composable
fun LanguagePage(onBack: () -> Unit) {
    var comingSoon by remember { mutableStateOf(false) }
    BackHandler(enabled = comingSoon) { comingSoon = false }

    if (comingSoon) {
        ComingSoonPage(
            title = "English",
            description = "英文界面即将推出，目前只有简体中文。",
            onBack = { comingSoon = false },
        )
        return
    }

    SettingsSubPageScaffold(title = "语言", onBack = onBack) {
        SettingsGroup(title = "语言") {
            SettingsMenuRow(
                title = "简体中文",
                subtitle = "当前语言",
                icon = Icons.Default.Language,
                iconBackground = Color(0xFFF44336),
                onClick = { /* 已是当前语言，无操作 */ },
                trailing = {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "当前语言",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
            )
            SettingsDivider()
            SettingsMenuRow(
                title = "English",
                subtitle = "即将推出",
                icon = Icons.Default.Language,
                iconBackground = Color(0xFFF44336),
                onClick = { comingSoon = true },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
