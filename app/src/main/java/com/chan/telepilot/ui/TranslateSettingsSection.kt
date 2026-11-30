package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore

/**
 * 设置页里的自动翻译分区（v1 翻译模块；0.2.2 加自动翻译开关 + Turrit 分组样式）。
 *
 * 内容：翻译总开关、自动翻译开关（默认开：进聊天自动翻外语消息）、
 * 目标语言（中文 zh-CN / 英文 en / 日文 ja 三选，默认 zh-CN）、
 * 自定义 key 输入框（密码型，提示“留空用免费翻译”——填了 Google 翻译 API key
 * 后优先用自己的 key）。
 * key 输入框只由这里读写，初始值取一次存入本地 state，避免每次重组重置光标。
 */
@Composable
fun TranslateSettingsSection(settings: SettingsStore) {
    val enabled by settings.translateEnabled.collectAsState()
    val autoTranslate by settings.autoTranslate.collectAsState()
    val targetLang by settings.translateTargetLang.collectAsState()
    var keyInput by remember { mutableStateOf(settings.translateApiKey.value) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroup(title = "自动翻译") {
            SettingsRow(
                title = "翻译对方消息",
                icon = Icons.Default.Translate,
                onClick = { settings.setTranslateEnabled(!enabled) },
                trailing = {
                    Switch(
                        checked = enabled,
                        onCheckedChange = { settings.setTranslateEnabled(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "自动翻译外语消息",
                subtitle = "打开聊天自动翻，不用手动点",
                enabled = enabled,
                onClick = { settings.setAutoTranslate(!autoTranslate) },
                trailing = {
                    Switch(
                        checked = autoTranslate,
                        enabled = enabled,
                        onCheckedChange = { settings.setAutoTranslate(it) },
                    )
                },
            )
            SettingsDivider()
            TranslateLangRow(
                label = "中文（zh-CN）",
                selected = targetLang == "zh-CN",
                enabled = enabled,
                onClick = { settings.setTranslateTargetLang("zh-CN") },
            )
            SettingsDivider()
            TranslateLangRow(
                label = "英文（en）",
                selected = targetLang == "en",
                enabled = enabled,
                onClick = { settings.setTranslateTargetLang("en") },
            )
            SettingsDivider()
            TranslateLangRow(
                label = "日文（ja）",
                selected = targetLang == "ja",
                enabled = enabled,
                onClick = { settings.setTranslateTargetLang("ja") },
            )
        }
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
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    SettingsRow(
        title = label,
        enabled = enabled,
        onClick = onClick,
        trailing = {
            RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        },
    )
}
