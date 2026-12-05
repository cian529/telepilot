package com.chan.telepilot.ui

import android.app.Activity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore

/**
 * 语言页（0.2.5，设置 → 语言，真功能）。
 * 三选：跟随系统 / 简体中文 / English。选完立刻写 settings.language，
 * 并 recreate 当前 Activity——attachBaseContext 会按新模式包 Locale，
 * 界面文案（AppText 对照表：设置页、底部导航、聊天列表、对话页 chrome、
 * 通用按钮）立刻变英文/中文并记住，重启还在。
 * 注意：项目无 appcompat，不能用 AppCompatDelegate.setApplicationLocales，
 * 用经典做法（attachBaseContext 换 Locale + recreate）。
 */
@Composable
fun LanguagePage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val mode by settings.language.collectAsState()
    val context = LocalContext.current
    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)

    fun select(newMode: String) {
        if (newMode == mode) return
        settings.setLanguage(newMode)
        (context as? Activity)?.recreate()
    }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "语言", onBack = onBack) {
        SettingsGroup(title = "语言") {
            LanguageOptionRow(
                label = "跟随系统",
                subtitle = "按手机系统语言显示",
                selected = mode == "system",
                onClick = { select("system") },
            )
            SettingsDivider()
            LanguageOptionRow(
                label = "简体中文",
                subtitle = "中文界面",
                selected = mode == "zh",
                onClick = { select("zh") },
            )
            SettingsDivider()
            LanguageOptionRow(
                label = "English",
                subtitle = "English interface",
                selected = mode == "en",
                onClick = { select("en") },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

@Composable
private fun LanguageOptionRow(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SettingsMenuRow(
        title = label,
        subtitle = subtitle,
        icon = Icons.Default.Language,
        iconBackground = Color(0xFFF44336),
        onClick = onClick,
        trailing = {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "当前语言",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        },
    )
}
