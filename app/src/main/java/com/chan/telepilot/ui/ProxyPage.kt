package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ProxyItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch

/**
 * 代理设置（0.2.8，数据与存储 → 代理；官方同款）。
 * GetProxies 拉列表；AddProxy 加（SOCKS5 / HTTP / MTProto）；
 * 点一行启用该代理（再点停用）；长按行删。启用后 TDLib 全流量走代理。
 */
@Composable
fun ProxyPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var proxies by remember { mutableStateOf<List<ProxyItem>?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProxyItem?>(null) }

    fun reload() {
        scope.launch { proxies = repository?.loadProxies() }
    }

    LaunchedEffect(repository) { reload() }

    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "代理设置", onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        when (val list = proxies) {
            null -> Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            else -> {
                if (list.isEmpty()) {
                    Text(
                        text = "未添加代理。添加后，全部流量都经代理连接。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    SettingsGroup(title = "已添加的代理") {
                        list.forEachIndexed { index, proxy ->
                            SettingsRow(
                                title = "${proxy.server}:${proxy.port}",
                                subtitle = buildString {
                                    append(proxy.type.uppercase())
                                    if (proxy.username.isNotBlank()) append(" · ${proxy.username}")
                                    if (proxy.comment.isNotBlank()) append(" · ${proxy.comment}")
                                    if (proxy.isEnabled) append(" · 使用中")
                                },
                                onClick = {
                                    scope.launch {
                                        val ok = if (proxy.isEnabled) {
                                            repository.disableProxy()
                                        } else {
                                            repository.enableProxy(proxy.id)
                                        }
                                        if (ok) reload() else {
                                            Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(
                                            selected = proxy.isEnabled,
                                            onClick = {
                                                scope.launch {
                                                    val ok = if (proxy.isEnabled) {
                                                        repository.disableProxy()
                                                    } else {
                                                        repository.enableProxy(proxy.id)
                                                    }
                                                    if (ok) reload()
                                                }
                                            },
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        TextButton(onClick = { pendingDelete = proxy }) {
                                            Text("删除", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                },
                            )
                            if (index < list.size - 1) SettingsDivider()
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
                Button(
                    onClick = { showAdd = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("添加代理")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "点一行启用 / 停用代理；删除后该代理不再可用。\n代理只影响本 App 的网络连接，不影响系统其他应用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showAdd) {
        AddProxyDialog(
            onDismiss = { showAdd = false },
            onSave = { server, port, type, username, password, secret, enable, comment ->
                scope.launch {
                    val error = repository?.addProxy(
                        server, port, type, username, password, secret, enable, comment,
                    )
                    if (error == null) {
                        showAdd = false
                        reload()
                    } else {
                        Toast.makeText(context, "添加失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("删除代理？") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                Text("删除 ${toDelete.server}:${toDelete.port}？")
            },
            confirmButton = {
                Button(onClick = {
                    pendingDelete = null
                    scope.launch {
                        if (repository?.removeProxy(toDelete.id) == true) reload()
                        else Toast.makeText(context, "删除失败", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
    }
}

@Composable
private fun AddProxyDialog(
    onDismiss: () -> Unit,
    onSave: (
        server: String, port: Int, type: String,
        username: String, password: String, secret: String,
        enable: Boolean, comment: String,
    ) -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    var server by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("socks5") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var enable by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("添加代理") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            Column {
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it },
                    label = { Text("服务器地址") },
                    placeholder = { Text("如 127.0.0.1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() } },
                    label = { Text("端口") },
                    placeholder = { Text("如 1080") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "类型",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                for (option in listOf("socks5" to "SOCKS5", "http" to "HTTP", "mtproto" to "MTProto")) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RadioButton(
                            selected = type == option.first,
                            onClick = { type = option.first },
                        )
                        Text(text = option.second, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (type == "mtproto") {
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text("Secret（十六进制）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "添加后立即启用",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = enable, onCheckedChange = { enable = it })
                }
                if (error.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val port = portText.toIntOrNull()
                when {
                    server.isBlank() -> error = "请填服务器地址"
                    port == null || port !in 1..65535 -> error = "端口不对（1~65535）"
                    type == "mtproto" && secret.isBlank() -> error = "MTProto 需要 Secret"
                    else -> onSave(
                        server.trim(), port, type,
                        username.trim(), password, secret.trim(), enable, comment.trim(),
                    )
                }
            }) {
                Text("添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
