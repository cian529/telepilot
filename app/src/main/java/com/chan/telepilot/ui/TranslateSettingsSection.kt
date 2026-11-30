package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.SectionLabelStyle

/**
 * 设置页里的自动翻译分区（v1 翻译模块，全新实现）。
 *
 * 内容：翻译开关、目标语言（中文 zh-CN / 英文 en / 日文 ja 三选，
 * 默认 zh-CN，与本机系统语言一致）、自定义 key 输入框（密码型，
 * 提示“留空用免费翻译”——填了 Google 翻译 API key 后优先用自己的 key）。
 * key 输入框只由这里读写，初始值取一次存入本地 state，避免每次重组重置光标。
 */
@Composable
fun TranslateSettingsSection(settings: SettingsStore) {
    val enabled by settings.translateEnabled.collectAsState()
    val targetLang by settings.translateTargetLang.collectAsState()
    var keyInput by remember { mutableStateOf(settings.translateApiKey.value) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "自动翻译",
            style = SectionLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "翻译对方消息",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = enabled,
                onCheckedChange = { settings.setTranslateEnabled(it) },
            )
        }
        TranslateLangRow(
            label = "中文",
            lang = "zh-CN",
            selected = targetLang == "zh-CN",
            enabled = enabled,
            onClick = { settings.setTranslateTargetLang("zh-CN") },
        )
        TranslateLangRow(
            label = "英文",
            lang = "en",
            selected = targetLang == "en",
            enabled = enabled,
            onClick = { settings.setTranslateTargetLang("en") },
        )
        TranslateLangRow(
            label = "日文",
            lang = "ja",
            selected = targetLang == "ja",
            enabled = enabled,
            onClick = { settings.setTranslateTargetLang("ja") },
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = keyInput,
            onValueChange = {
                keyInput = it
                settings.setTranslateApiKey(it)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            label = { Text("自定义翻译 key") },
            placeholder = { Text("留空用免费翻译") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "填入 Google 翻译 API key 后优先用自己的 key。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TranslateLangRow(
    label: String,
    lang: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Text(
            text = "$label（$lang）",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
