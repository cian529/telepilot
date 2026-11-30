package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.appBackground
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 聊天列表（0.2.1，官方 Telegram 样式）。
 * 顶栏：TelePilot 标题；标题下方是搜索框（本地过滤标题/最后消息）；
 * 再下方是分类标签行（所有 / 联系人 / 群组 / 机器人 / 频道 / 陌生人，带未读角标）；
 * 右下角新建消息悬浮按钮，点开联系人选择对话框。
 * 设置和账号入口改走底部导航（设置 tab / 个人资料页），本屏不再放。
 * settings 目前只按签名保留（主题由 MainActivity 按 settings.themeMode 统一套）。
 */
private enum class ChatFilter(val label: String) {
    All("所有"),
    Contacts("联系人"),
    Groups("群组"),
    Bots("机器人"),
    Channels("频道"),
    Strangers("陌生人"),
}

private fun ChatFilter.matches(chat: ChatItem): Boolean = when (this) {
    ChatFilter.All -> true
    ChatFilter.Contacts -> chat.type == ChatType.Private && chat.isContact
    ChatFilter.Groups -> chat.type == ChatType.Group
    ChatFilter.Bots -> chat.type == ChatType.Bot
    ChatFilter.Channels -> chat.type == ChatType.Channel
    ChatFilter.Strangers -> (chat.type == ChatType.Private || chat.type == ChatType.Bot) && !chat.isContact
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    client: TdLibClient,
    settings: SettingsStore,
    onOpenChat: (ChatItem) -> Unit,
) {
    val repository = remember(client) { ChatRepository(client) }
    DisposableEffect(repository) { onDispose { repository.close() } }
    val chats by repository.chats.collectAsState()

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ChatFilter.All) }
    var showNewMessage by remember { mutableStateOf(false) }

    LaunchedEffect(repository) { repository.loadChats() }

    val filtered = remember(chats, query, filter) {
        val q = query.trim()
        chats.filter { chat ->
            filter.matches(chat) &&
                (q.isEmpty() ||
                    chat.title.contains(q, ignoreCase = true) ||
                    chat.lastMessageText.contains(q, ignoreCase = true))
        }
    }
    val unreadByFilter = remember(chats) {
        ChatFilter.entries.associateWith { f -> chats.filter { f.matches(it) }.sumOf { it.unreadCount } }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().appBackground(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(title = { Text("TelePilot") })
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNewMessage = true }) {
                Icon(Icons.Default.Add, contentDescription = "新建消息")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索聊天") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (f in ChatFilter.entries) {
                    val unread = unreadByFilter[f] ?: 0
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(f.label)
                                if (unread > 0) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ) {
                                        Text(if (unread > 99) "99+" else unread.toString())
                                    }
                                }
                            }
                        },
                    )
                }
            }
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (chats.isEmpty()) "暂无对话" else "没有匹配的对话",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filtered, key = { it.id }) { chat ->
                        ChatRow(chat = chat, repository = repository, onClick = { onOpenChat(chat) })
                    }
                }
            }
        }
    }

    if (showNewMessage) {
        NewMessageDialog(
            repository = repository,
            onDismiss = { showNewMessage = false },
            onOpenChat = { chat ->
                showNewMessage = false
                onOpenChat(chat)
            },
        )
    }
}

/** 新建消息：联系人选择对话框。点一人 → openPrivateChat，成功进对话，失败 Toast。 */
@Composable
private fun NewMessageDialog(
    repository: ChatRepository,
    onDismiss: () -> Unit,
    onOpenChat: (ChatItem) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<ContactItem>?>(null) }

    LaunchedEffect(repository) {
        contacts = repository.loadContacts()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建消息") },
        text = {
            val list = contacts
            when {
                list == null -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                list.isEmpty() -> Text("暂无联系人")
                else -> LazyColumn {
                    items(list, key = { it.userId }) { contact ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val chatId = repository.openPrivateChat(contact.userId)
                                        if (chatId == null) {
                                            Toast.makeText(context, "无法打开对话", Toast.LENGTH_SHORT).show()
                                        } else {
                                            onOpenChat(contact.toChatItem(chatId))
                                        }
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarImage(
                                chat = contact.toChatItem(contact.userId),
                                repository = repository,
                                size = 40.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (contact.phone.isNotBlank()) {
                                    Text(
                                        text = contact.phone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 联系人 → 打开对话后要传给 ChatScreen 的 ChatItem。 */
private fun ContactItem.toChatItem(chatId: Long): ChatItem = ChatItem(
    id = chatId,
    title = name,
    lastMessageText = "",
    lastMessageTime = 0,
    unreadCount = 0,
    avatarFileId = avatarFileId,
    isChannel = false,
    type = if (isBot) ChatType.Bot else ChatType.Private,
    isContact = true,
)

@Composable
private fun ChatRow(chat: ChatItem, repository: ChatRepository, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarImage(chat = chat, repository = repository, size = 48.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = chat.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (chat.lastMessageTime > 0) {
                        Text(
                            text = formatChatTime(chat.lastMessageTime),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = chat.lastMessageText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (chat.unreadCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString())
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 72.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        )
    }
}

/** ChatItem.lastMessageTime 是 Unix 秒：今天显示 HH:mm，昨天显示“昨天”，同年 MM-dd，否则 yyyy-MM-dd。 */
private fun formatChatTime(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val date = Date(epochSeconds * 1000)
    val now = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { time = date }
    val sameDay = now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = yesterday.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "昨天"
    return if (now.get(Calendar.YEAR) == cal.get(Calendar.YEAR)) {
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)
    }
}
