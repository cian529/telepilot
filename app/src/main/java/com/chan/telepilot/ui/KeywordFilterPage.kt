package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore

/**
 * 关键词过滤页（0.2.75）：本地过滤，只影响本机显示，不动服务器数据。
 * 开关默认关；开着时，正文含任一关键词的消息在对话里折叠成占位行
 * （“此消息含过滤词，点击展开”），点一下展开看原文。
 * 关键词最多 50 个（SettingsStore 上限），匹配不区分大小写；
 * 相册消息不折叠（只看单条气泡）。
 */
@Composable
fun KeywordFilterPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val text = rememberAppText(settings)
    val enabled by settings.keywordFilterEnabled.collectAsState()
    val words by settings.keywordFilterWords.collectAsState()
    var input by remember { mutableStateOf("") }

    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = text.keywordFilterTitle, onBack = onBack) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = text.keywordFilterTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = text.keywordFilterSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { settings.setKeywordFilterEnabled(it) },
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text.keywordFilterHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(text.keywordFilterHint) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    settings.addKeywordFilterWord(input)
                    input = ""
                },
                enabled = input.isNotBlank(),
            ) {
                Text(text.keywordFilterAdd)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (words.isEmpty()) {
            Text(
                text = text.keywordFilterEmpty,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            words.forEach { word ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = word,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { settings.removeKeywordFilterWord(word) }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
    }
}
