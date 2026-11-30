package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.theme.appBackground

/**
 * 设置页脚手架（契约签名）。
 * 依次调用 D 的 TranslateSettingsSection、E 的 ThemeSettingsSection、
 * E 的 AccountsSection，再加一行关于（版本号 0.2.0）。
 * translator 按契约签名传入（翻译分区本身只改设置，不直接用它）。
 */
@Composable
fun SettingsScreen(
    manager: TdLibManager,
    settings: SettingsStore,
    @Suppress("UNUSED_PARAMETER") translator: Translator,
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit,
    onAddAccount: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "设置",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            TranslateSettingsSection(settings)
            Spacer(modifier = Modifier.height(16.dp))
            ThemeSettingsSection(settings)
            Spacer(modifier = Modifier.height(16.dp))
            AccountsSection(manager, onAddAccount, onOpenAccounts)
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "关于",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "TelePilot 0.2.0",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "第三方 Telegram 客户端，全功能免费、无广告。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
