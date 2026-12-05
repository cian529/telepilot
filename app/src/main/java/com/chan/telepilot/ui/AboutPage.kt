package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.BuildConfig
import com.chan.telepilot.data.SettingsStore

/**
 * 关于页（0.2.5，设置 → 关于，真信息）。
 * 版本号、TDLib 版本、开源地址都是真实值（版本号取 BuildConfig，
 * 与 versionCode 11 / versionName 0.2.8 一致）。
 */
@Composable
fun AboutPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃；关着时与原来一样）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "关于", onBack = onBack) {
        SettingsGroup(title = "CianGram") {
            SettingsRow(
                title = "版本",
                trailing = {
                    Text(
                        text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "TDLib",
                subtitle = "Telegram 官方数据库库",
                trailing = {
                    Text(
                        text = "1.8.71",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "开源地址",
                subtitle = "https://gitlab.com/cien121/telepilot",
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "第三方 Telegram 客户端，全功能免费、无广告。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}
