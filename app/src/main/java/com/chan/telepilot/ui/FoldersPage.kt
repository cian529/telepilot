package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 聊天文件夹页（0.2.8 重写，官方结构）。
 * 推荐的文件夹（GetRecommendedChatFolders：Unread、Personal 等，点添加按
 * 该推荐的定义调 CreateChatFolder）；文件夹列表（点 ⋮ 菜单：重命名/添加聊
 * 天/删除；上/下箭头移动排序调 ReorderChatFolders——不用拖拽手势，
 * Compose 拖拽 API 不确定且无真机验证，诚实标注）；创建新文件夹；
 * 显示文件夹标签（ToggleChatFolderTags；Telegram Premium 专属功能，
 * 非 Premium 显示锁 + 说明）。
 */
@Composable
fun FoldersPage(
    client: TdLibClient?,
    settings: SettingsStore,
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
    val tagsEnabled by (repository?.foldersTagsEnabled
        ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsState()
    var chats by remember { mutableStateOf<List<ChatItem>?>(null) }
    var recommended by remember { mutableStateOf<List<TdApi.RecommendedChatFolder>?>(null) }
    var isPremium by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }
    var editTarget by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }
    var renameTarget by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }
    var menuTarget by remember { mutableStateOf<TdApi.ChatFolderInfo?>(null) }

    LaunchedEffect(repository) {
        repository?.loadChats()
        chats = repository?.chats?.value
        repository?.chats?.collect { chats = it }
    }
    LaunchedEffect(repository) {
        recommended = repository?.loadRecommendedFolders()
        isPremium = repository?.loadIsPremium() == true
    }

    fun moveFolder(folder: TdApi.ChatFolderInfo, up: Boolean) {
        val ids = folders.map { it.id }.toMutableList()
        val index = ids.indexOf(folder.id)
        val target = if (up) index - 1 else index + 1
        if (index < 0 || target < 0 || target >= ids.size) return
        ids.removeAt(index)
        ids.add(target, folder.id)
        scope.launch {
            if (repository?.reorderFolders(ids.toIntArray()) != true) {
                Toast.makeText(context, "排序失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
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
        // —— 推荐的文件夹 ——
        val rec = recommended
        if (rec != null && rec.isNotEmpty()) {
            SettingsGroup(title = "推荐的文件夹") {
                rec.forEachIndexed { index, item ->
                    SettingsRow(
                        title = item.folder.name?.text?.text ?: "未命名",
                        subtitle = item.description,
                        icon = Icons.Default.Folder,
                        trailing = {
                            TextButton(onClick = {
                                scope.launch {
                                    if (repository.createFolderFromRecommended(item.folder)) {
                                        Toast.makeText(context, "文件夹已添加", Toast.LENGTH_SHORT).show()
                                        recommended = repository.loadRecommendedFolders()
                                    } else {
                                        Toast.makeText(context, "添加失败", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) {
                                Text("添加")
                            }
                        },
                    )
                    if (index < rec.size - 1) SettingsDivider()
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        // —— 文件夹列表 ——
        if (folders.isEmpty()) {
            Text(
                text = "还没有文件夹，点下面“创建新文件夹”新建一个。建好后首页会出现文件夹切换条。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        } else {
            SettingsGroup(title = "我的文件夹") {
                folders.forEachIndexed { index, folder ->
                    SettingsRow(
                        title = folder.name?.text?.text ?: "未命名",
                        subtitle = "点 ⋮ 菜单管理；上下箭头调整顺序",
                        icon = Icons.Default.Folder,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { moveFolder(folder, true) },
                                    enabled = index > 0,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowUp,
                                        contentDescription = "上移",
                                        tint = if (index > 0) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { moveFolder(folder, false) },
                                    enabled = index < folders.size - 1,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "下移",
                                        tint = if (index < folders.size - 1) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuTarget = folder }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "更多",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuTarget?.id == folder.id,
                                        onDismissRequest = { menuTarget = null },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("重命名") },
                                            onClick = {
                                                menuTarget = null
                                                renameTarget = folder
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("添加聊天") },
                                            onClick = {
                                                menuTarget = null
                                                editTarget = folder
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                                            onClick = {
                                                menuTarget = null
                                                deleteTarget = folder
                                            },
                                        )
                                    }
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
            Text("创建新文件夹")
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 显示文件夹标签（Premium 锁定） ——
        SettingsGroup(title = "文件夹标签") {
            SettingsRow(
                title = "显示文件夹标签",
                subtitle = if (isPremium) "在聊天列表顶部显示文件夹名称标签"
                else "Telegram Premium 专属功能（当前账号未开通）",
                icon = if (isPremium) null else Icons.Default.Lock,
                trailing = {
                    Switch(
                        checked = tagsEnabled,
                        enabled = isPremium,
                        onCheckedChange = { next ->
                            scope.launch {
                                if (!repository.toggleFolderTags(next)) {
                                    Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                },
            )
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
                        recommended = repository?.loadRecommendedFolders()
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
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("删除文件夹") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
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

    val toRename = renameTarget
    if (toRename != null && repository != null) {
        RenameFolderDialog(
            folder = toRename,
            onDismiss = { renameTarget = null },
            onSave = { newName ->
                renameTarget = null
                scope.launch {
                    val ok = repository.renameFolder(toRename.id, newName)
                    Toast.makeText(
                        context,
                        if (ok) "已重命名" else "重命名失败",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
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
}

/** 重命名文件夹对话框。 */
@Composable
private fun RenameFolderDialog(
    folder: TdApi.ChatFolderInfo,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    var name by remember { mutableStateOf(folder.name?.text?.text ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("重命名文件夹") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("文件夹名字") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = { onSave(name.trim()) },
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 新建文件夹对话框：名字必填 + 包含类型五选。 */
@Composable
private fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    var name by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf(true) }
    var nonContacts by remember { mutableStateOf(true) }
    var bots by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf(true) }
    var channels by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("新建文件夹") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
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
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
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
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("“${folder.name?.text?.text}”里的对话") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            when {
                loading -> Box(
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
