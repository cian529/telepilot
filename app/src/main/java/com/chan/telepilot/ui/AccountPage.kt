package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch

/**
 * 账号页（0.2.5，设置 → 账号，真功能）。
 * 显示 TDLib 拉到的真实信息（头像/名字/电话/@用户名/简介，loadMe + loadUserBio）：
 * - 名字可改（SetName，先名+后名，输入框里空格前是名、后是姓）；
 * - 用户名可改（SetUsername，不带 @；被占/不合规时服务端报错，直接显示报错）；
 * - 简介可改（SetBio）。
 * 电话只显示、改不了（页面写明“换号要重新登录”）。
 * 改完调接口，成功刷新显示、失败 Toast 给提示。
 * 底部“多账号管理”进原来的 AccountsScreen。
 */
@Composable
fun AccountPage(
    client: TdLibClient?,
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var me by remember { mutableStateOf<ContactItem?>(null) }
    var bio by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var usernameInput by remember { mutableStateOf("") }
    var bioInput by remember { mutableStateOf("") }
    var savingName by remember { mutableStateOf(false) }
    var savingUsername by remember { mutableStateOf(false) }
    var savingBio by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            val loadedMe = repository?.loadMe()
            me = loadedMe
            if (loadedMe != null) {
                bio = repository?.loadUserBio(loadedMe.userId) ?: ""
                nameInput = loadedMe.name
                usernameInput = loadedMe.username
                bioInput = bio
            }
            loaded = true
        }
    }

    LaunchedEffect(repository) { reload() }

    SettingsSubPageScaffold(title = "账号", onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        if (!loaded) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        val current = me
        if (current == null) {
            Text(
                text = "账号信息加载失败",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }

        SettingsGroup(title = "账号信息") {
            SettingsRow(
                title = "电话",
                subtitle = current.phone.ifBlank { "未显示" } + "\n换号要重新登录",
            )
            SettingsDivider()
            SettingsRow(
                title = "用户名",
                subtitle = if (current.username.isNotBlank()) "@${current.username}" else "未设置",
            )
        }
        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "名字",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("名字（空格前是名、后是姓）") },
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                val trimmed = nameInput.trim()
                if (trimmed.isEmpty()) {
                    Toast.makeText(context, "名字不能为空", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                val parts = trimmed.split(" ", limit = 2)
                val first = parts[0]
                val last = if (parts.size > 1) parts[1] else ""
                savingName = true
                scope.launch {
                    val error = repository.setMyName(first, last)
                    savingName = false
                    if (error == null) {
                        Toast.makeText(context, "名字已更新", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "改名失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
            enabled = !savingName,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (savingName) "保存中…" else "保存名字")
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "用户名",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = usernameInput,
            onValueChange = { usernameInput = it.trim().removePrefix("@") },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("用户名（不带 @，留空去掉用户名）") },
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                savingUsername = true
                scope.launch {
                    val error = repository.setMyUsername(usernameInput.trim())
                    savingUsername = false
                    if (error == null) {
                        Toast.makeText(context, "用户名已更新", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "改用户名失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
            enabled = !savingUsername,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (savingUsername) "保存中…" else "保存用户名")
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "简介",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = bioInput,
            onValueChange = { bioInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("个人简介") },
            minLines = 2,
            maxLines = 4,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                savingBio = true
                scope.launch {
                    val error = repository.setMyBio(bioInput)
                    savingBio = false
                    if (error == null) {
                        Toast.makeText(context, "简介已更新", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "改简介失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
            enabled = !savingBio,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (savingBio) "保存中…" else "保存简介")
        }

        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "多账号") {
            SettingsMenuRow(
                title = "多账号管理",
                subtitle = "切换、添加或删除账号",
                icon = Icons.Default.Person,
                iconBackground = Color(0xFF5288C1),
                onClick = onOpenAccounts,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
