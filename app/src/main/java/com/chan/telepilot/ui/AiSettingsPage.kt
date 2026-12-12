package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.chan.telepilot.ai.AiKeyStore
import com.chan.telepilot.ai.AiProvider
import com.chan.telepilot.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * AI 助手设置页（0.2.40）。
 * 选供应商（默认 Groq）+ 各家 Key 输入框。Key 只存本机 EncryptedSharedPreferences，
 * 不进任何备份/导出；保存按钮才写盘（避免每敲一字就走一次 Keystore）。
 * Gemini 行副文案带“免费档数据可能被 Google 用于训练”。
 */
@Composable
fun AiSettingsPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val text = rememberAppText(settings)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyStore = remember { AiKeyStore(context) }
    val providerId by settings.aiProvider.collectAsState()
    val provider = AiProvider.fromId(providerId)

    var keyField by remember { mutableStateOf("") }
    var keyPresent by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    // 0.2.77：Cloudflare Workers AI（智能体第三备用）——Token 存 AiKeyStore，
    // Account ID 存 SettingsStore（不是密钥），与 TerShell 里填的是同一套。
    var cfTokenField by remember { mutableStateOf("") }
    var cfTokenPresent by remember { mutableStateOf(false) }
    var cfAccountIdField by remember { mutableStateOf("") }
    var showCfToken by remember { mutableStateOf(false) }

    LaunchedEffect(provider) {
        val saved = withContext(Dispatchers.IO) { keyStore.get(provider) }
        keyField = saved.orEmpty()
        keyPresent = saved != null
    }

    LaunchedEffect(Unit) {
        val savedCf = withContext(Dispatchers.IO) { keyStore.getCloudflareToken() }
        cfTokenField = savedCf.orEmpty()
        cfTokenPresent = savedCf != null
        cfAccountIdField = settings.cloudflareAccountId.value
    }

    // 0.2.77.1：CF 凭证保存（Token 存 AiKeyStore、Account ID 存 SettingsStore，
    // 与下方 CF 区是同一份数据）；上方 Key 区选中 CF 时也调这份保存。
    val saveCf: () -> Unit = {
        scope.launch(Dispatchers.IO) {
            if (cfTokenField.isBlank()) keyStore.clearCloudflareToken()
            else keyStore.setCloudflareToken(cfTokenField)
            settings.setCloudflareAccountId(cfAccountIdField)
            cfTokenPresent = cfTokenField.isNotBlank()
            withContext(Dispatchers.Main) {
                Toast.makeText(context, text.aiKeySaved, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = text.aiAssistant, onBack = onBack) {
        SettingsGroup(title = text.aiProvider) {
            for (p in AiProvider.entries) {
                SettingsRow(
                    title = p.displayName,
                    subtitle = when (p) {
                        AiProvider.Groq -> "gpt-oss-120b · 免费"
                        AiProvider.Gemini -> "gemini-2.5-flash · 免费"
                        AiProvider.Cloudflare -> "mistral-small-3.1-24b · 免费"
                    },
                    onClick = { settings.setAiProvider(p.id) },
                    trailing = {
                        RadioButton(
                            selected = provider == p,
                            onClick = { settings.setAiProvider(p.id) },
                        )
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = provider.keyLabel) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                if (provider == AiProvider.Cloudflare) {
                    // 0.2.77.1：CF 要 Token + Account ID 两项，与下方 CF 区同一份
                    // 数据（cfTokenField / cfAccountIdField），不要另起存储。
                    OutlinedTextField(
                        value = cfTokenField,
                        onValueChange = { cfTokenField = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(text.agentCfToken) },
                        singleLine = true,
                        visualTransformation = if (showCfToken) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showCfToken = !showCfToken }) {
                                Icon(
                                    if (showCfToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showCfToken) "隐藏" else "显示",
                                )
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cfAccountIdField,
                        onValueChange = { cfAccountIdField = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(text.agentCfAccountId) },
                        singleLine = true,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (cfTokenPresent) text.aiKeySaved else text.aiKeyNotSet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = saveCf) {
                            Text(text.save)
                        }
                        TextButton(onClick = { openLink(context, provider.keyUrl, true) }) {
                            Text(text.aiGetKey)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = keyField,
                        onValueChange = { keyField = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(provider.keyLabel) },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showKey) "隐藏" else "显示",
                                )
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (keyPresent) text.aiKeySaved else text.aiKeyNotSet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (provider == AiProvider.Gemini) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text.aiGeminiTrainingNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = {
                            scope.launch(Dispatchers.IO) {
                                if (keyField.isBlank()) keyStore.clear(provider)
                                else keyStore.set(provider, keyField)
                                keyPresent = keyField.isNotBlank()
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, text.aiKeySaved, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) {
                            Text(text.save)
                        }
                        TextButton(onClick = { openLink(context, provider.keyUrl, true) }) {
                            Text(text.aiGetKey)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // 0.2.77：Cloudflare Workers AI——智能体第三备用（Groq → Gemini →
        // Cloudflare）；0.2.77.1 起也可选中当 AI 助手供应商，凭证与上方
        // Key 区选中 CF 时填的是同一份 Token + Account ID。
        SettingsGroup(title = text.agentCfTitle) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                OutlinedTextField(
                    value = cfTokenField,
                    onValueChange = { cfTokenField = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(text.agentCfToken) },
                    singleLine = true,
                    visualTransformation = if (showCfToken) VisualTransformation.None
                    else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showCfToken = !showCfToken }) {
                            Icon(
                                if (showCfToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showCfToken) "隐藏" else "显示",
                            )
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = cfAccountIdField,
                    onValueChange = { cfAccountIdField = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(text.agentCfAccountId) },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (cfTokenPresent) text.aiKeySaved else text.aiKeyNotSet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text.agentCfHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = saveCf) {
                    Text(text.save)
                }
            }
        }
    }
    }
}
