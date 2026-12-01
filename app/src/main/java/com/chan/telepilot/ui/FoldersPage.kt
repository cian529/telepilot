package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 聊天文件夹页（0.2.5，设置 → 聊天文件夹，真功能）。
 * TDLib 1.8.71 的文件夹接口（javap 核对过）：
 * - 列表没有拉取函数，靠 UpdateChatFolders 推送（ChatRepository.folders 流）；
 * - 建：CreateChatFolder；删：DeleteChatFolder；改：EditChatFolder；
 *   查单个：GetChatFolder。
 * 功能：建文件夹（名字必填，可选包含类型：联系人/非联系人/机器人/群组/频道，
 * includedChatIds 先空、靠类型过滤）；删文件夹（对话回主列表）；
 * 每行文件夹点“添加聊天”可把指定对话放进/移出文件夹（EditChatFolder 改
 * includedChatIds）；首页分类胶囊条旁有文件夹 chips，点了切该文件夹的对话
 * （ChatListFolder）。
 */
@Composable
fun FoldersPage(
    client: TdLibClient?,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val emptyFolders = remember {
        kotlinx.coroutines.flow.MutableStateFlow<List<TdApi.ChatFolderInfo>>(emptyList())
    }
    val folders by (repository?.folders ?: emptyFolders).collectAsState()
    var chats by remember { mutableStateOf<List<ChatItem>?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }
    var editTarget by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }

    LaunchedEffect(repository) {
        repository?.loadChats()
        chats = repository?.chats?.value
        // 列表流后续变化（文件夹切换等）也会刷新这里的备选用聊列表。
        repository?.chats?.collect { chats = it }
    }

    SettingsSubPageScaffold(title = "聊天文件夹", onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        if (folders.isEmpty()) {
            Text(
                text = "还没有文件夹，点右下角 + 新建一个。建好后首页会出现文件夹切换条。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            SettingsGroup(title = "我的文件夹") {
                folders.forEachIndexed { index, folder ->
                    SettingsRow(
                        title = folder.name?.text?.text ?: "未命名",
                        subtitle = "点“添加聊天”把对话放进来",
                        icon = Icons.Default.Folder,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { editTarget = folder }) {
                                    Text("添加聊天")
                                }
                                IconButton(onClick = { deleteTarget = folder }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "删除文件夹",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                    )
                    if (index < folders.size - 1) SettingsDivider()
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = { showCreate = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text("新建文件夹")
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showCreate) {
        CreateFolderDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, contacts, nonContacts, bots, groups, channels ->
                showCreate = false
                scope.launch {
                    val info = repository?.createFolder(
                        name, contacts, nonContacts, bots, groups, channels,
                    )
                    if (info != null) {
                        Toast.makeText(context, "文件夹已创建", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "创建失败", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    val toDelete = deleteTarget
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除文件夹") },
            text = {
                Text(
                    "删除“${toDelete.name?.text?.text}”？里面的对话会回到主列表，不会退群也不会删聊天记录。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        val ok = repository?.deleteFolder(toDelete.id) == true
                        Toast.makeText(
                            context,
                            if (ok) "已删除" else "删除失败",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    val toEdit = editTarget
    val editRepo = repository
    if (toEdit != null && editRepo != null) {
        EditFolderChatsDialog(
            repository = editRepo,
            folder = toEdit,
            chats = chats,
            onDismiss = { editTarget = null },
            onSaved = { editTarget = null },
        )
    }
}

/** 新建文件夹对话框：名字必填 + 包含类型五选。 */
@Composable
private fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(true) }
    var nonContacts by remember { mutableStateOf(true) }
    var bots by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf(true) }
    var channels by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建文件夹") },
        text = {
            androidx.compose.foundation.layout.Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("文件夹名字") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "包含类型（没单独指定对话时按类型自动归类）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FolderTypeCheck("联系人", contacts) { contacts = it }
                FolderTypeCheck("非联系人", nonContacts) { nonContacts = it }
                FolderTypeCheck("机器人", bots) { bots = it }
                FolderTypeCheck("群组", groups) { groups = it }
                FolderTypeCheck("频道", channels) { channels = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    onCreate(name.trim(), contacts, nonContacts, bots, groups, channels)
                },
            ) { Text("创建") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun FolderTypeCheck(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * “添加聊天”对话框：列出当前对话，勾上的放进文件夹、取消勾的移出，
 * 保存时一次 EditChatFolder 写回 includedChatIds。
 */
@Composable
private fun EditFolderChatsDialog(
    repository: ChatRepository,
    folder: TdApi.ChatFolderInfo,
    chats: List<ChatItem>?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = remember { mutableStateMapOf<Long, Boolean>() }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(folder.id) {
        val full = repository.getFolder(folder.id)
        val included = full?.includedChatIds?.toSet() ?: emptySet()
        selected.clear()
        included.forEach { selected[it] = true }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("“${folder.name?.text?.text}”里的对话") },
        text = {
            when {
                loading -> androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                chats.isNullOrEmpty() -> Text("暂无对话")
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                ) {
                    items(chats, key = { it.id }) { chat ->
                        val checked = selected[chat.id] == true
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selected[chat.id] = it },
                            )
                            Text(
                                text = chat.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !loading && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val full = repository.getFolder(folder.id)
                        var ok = false
                        if (full != null) {
                            // 全量比对后逐个加减：add/remove 每次都重新取最新定义再改，
                            // 串行调不会互相覆盖。
                            ok = true
                            val current = full.includedChatIds.toSet()
                            val wanted = selected.filterValues { it }.keys
                            for (id in wanted) {
                                if (id !in current) {
                                    if (!repository.addChatToFolder(folder.id, id)) ok = false
                                }
                            }
                            for (id in current) {
                                if (id !in wanted) {
                                    if (!repository.removeChatFromFolder(folder.id, id)) ok = false
                                }
                            }
                        }
                        saving = false
                        Toast.makeText(
                            context,
                            if (ok) "已保存" else "保存失败",
                            Toast.LENGTH_SHORT,
                        ).show()
                        if (ok) onSaved() else onDismiss()
                    }
                },
            ) { Text(if (saving) "保存中…" else "保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
