package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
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
import com.chan.telepilot.ui.theme.HomeBadgeStyle
import com.chan.telepilot.ui.theme.HomeChatNameStyle
import com.chan.telepilot.ui.theme.HomeFilterTabSelectedStyle
import com.chan.telepilot.ui.theme.HomeFilterTabStyle
import com.chan.telepilot.ui.theme.HomePreviewStyle
import com.chan.telepilot.ui.theme.HomeTimeStyle
import com.chan.telepilot.ui.theme.HomeTopTitleStyle
import com.chan.telepilot.ui.theme.appBackground
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 聊天列表（0.2.2，Turrit 干净感：行与行之间没有分隔线，只用留白区分）。
 * 顶栏：TelePilot 标题；标题下方是搜索框（本地过滤标题/最后消息）；
 * 再下方是分类标签行（所有 / 联系人 / 群组 / 机器人 / 频道 / 陌生人，带未读角标）；
 * 右下角新建消息悬浮按钮，点开联系人选择对话框。
 * 设置和账号入口改走底部导航（设置 tab / 个人资料页），本屏不再放。
 * settings 目前只按签名保留（主题由 MainActivity 按 settings.themeMode 统一套）。
 */
private enum class ChatFilter {
    All,
    Contacts,
    Groups,
    Bots,
    Channels,
    Strangers,
}

/** 分类标签文案走语言对照表（AppText）。 */
private fun ChatFilter.label(text: AppText): String = when (this) {
    ChatFilter.All -> text.all
    ChatFilter.Contacts -> text.contacts
    ChatFilter.Groups -> text.groups
    ChatFilter.Bots -> text.bots
    ChatFilter.Channels -> text.channels
    ChatFilter.Strangers -> text.strangers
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
    val showUnreadBadge by settings.showUnreadBadge.collectAsState()
    // 0.2.7：列表预览行数（聊天设置 2 行/3 行切换，实时生效）。
    val previewLines by settings.chatListPreviewLines.collectAsState()
    val text = rememberAppText(settings)

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ChatFilter.All) }
    var showNewMessage by remember { mutableStateOf(false) }

    // 0.2.5：聊天文件夹 chips（UpdateChatFolders 推来的列表）。
    // 选了文件夹就按 ChatListFolder(id) 拉该文件夹的对话，没选拉主列表。
    val folders by repository.folders.collectAsState()
    var selectedFolderId by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(folders) {
        val selected = selectedFolderId
        if (selected != null && folders.none { it.id == selected }) {
            selectedFolderId = null
        }
    }
    LaunchedEffect(repository, selectedFolderId) {
        val folderId = selectedFolderId
        repository.loadChats(
            if (folderId == null) TdApi.ChatListMain()
            else TdApi.ChatListFolder().apply { chatFolderId = folderId },
        )
    }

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
            // 0.2.3：顶栏透明，露出深蓝灰渐变底——整屏一个色，别像 0.2.2 那样顶上一块纯黑。
            TopAppBar(
                // 0.2.6：顶栏标题跟着放大到 22sp（照官方主页比例）。
                title = { Text("TelePilot", style = HomeTopTitleStyle) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNewMessage = true }) {
                Icon(Icons.Default.Add, contentDescription = "新建消息")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 0.2.2：搜索框是无边框圆角胶囊（官方样式），不要 OutlinedTextField 的描边方框。
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text.searchChats,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
            // 0.2.4：分类标签装进大圆角胶囊容器（官方样式）：整条深色胶囊，
            // 选中项是蓝色胶囊底 + 白字；有未读的标签带角标（选中项角标融在蓝胶囊里，
            // 未选中项角标是浅色小圆点）。角标数复用 0.2.1 的各分类未读统计（unreadByFilter）。
            Box(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        RoundedCornerShape(28.dp),
                    )
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (f in ChatFilter.entries) {
                        val unread = unreadByFilter[f] ?: 0
                        val selected = filter == f
                        Row(
                            modifier = Modifier.clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .clickable { filter = f }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = f.label(text),
                                // 0.2.6：分类标签放大到 15sp（选中加粗、未选中常规）。
                                style = if (selected) {
                                    HomeFilterTabSelectedStyle
                                } else {
                                    HomeFilterTabStyle
                                },
                                color = if (selected) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (showUnreadBadge && unread > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier.clip(CircleShape)
                                        .background(
                                            if (selected) {
                                                Color.White.copy(alpha = 0.25f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            },
                                        )
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (unread > 99) "99+" else unread.toString(),
                                        // 0.2.6：分类角标数字跟着放大到 12sp。
                                        style = HomeBadgeStyle,
                                        color = if (selected) {
                                            Color.White
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 0.2.5：文件夹 chips（分类胶囊条下面一行）：全部 + 各文件夹名，
            // 点了切该文件夹的对话列表（ChatListFolder），再点“全部”回主列表。
            if (folders.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FolderChip(
                        label = text.all,
                        selected = selectedFolderId == null,
                        onClick = { selectedFolderId = null },
                    )
                    for (folder in folders) {
                        FolderChip(
                            label = folder.name?.text?.text ?: "未命名",
                            selected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = folder.id },
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (chats.isEmpty()) text.noChats else text.noMatchingChats,
                        // 0.2.6：空状态文案跟预览一样 15sp。
                        style = HomePreviewStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filtered, key = { it.id }) { chat ->
                        ChatRow(
                            chat = chat,
                            repository = repository,
                            showUnreadBadge = showUnreadBadge,
                            previewLines = previewLines,
                            text = text,
                            onClick = { onOpenChat(chat) },
                        )
                    }
                }
            }
        }
    }

    if (showNewMessage) {
        NewMessageDialog(
            repository = repository,
            text = text,
            onDismiss = { showNewMessage = false },
            onOpenChat = { chat ->
                showNewMessage = false
                onOpenChat(chat)
            },
        )
    }
}

/** 文件夹切换 chip（0.2.5）：选中是蓝色胶囊底 + 白字，未选中是灰色。 */
@Composable
private fun FolderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(20.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            // 0.2.6：文件夹 chip 跟分类标签一样放大到 15sp。
            style = if (selected) {
                HomeFilterTabSelectedStyle
            } else {
                HomeFilterTabStyle
            },
            color = if (selected) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** 新建消息：联系人选择对话框。点一人 → openPrivateChat，成功进对话，失败 Toast。 */
@Composable
private fun NewMessageDialog(
    repository: ChatRepository,
    text: AppText,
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
        title = { Text(text.newMessage) },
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
                                        // 0.2.6：新建消息对话框里的电话 12sp→13sp。
                                        style = HomeTimeStyle,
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
private fun ChatRow(
    chat: ChatItem,
    repository: ChatRepository,
    showUnreadBadge: Boolean,
    previewLines: Int = 2,
    text: AppText,
    onClick: () -> Unit,
) {
    // 0.2.2：行与行之间没有分隔线（官方/Turrit 样式），只用 12dp 纵向留白区分。
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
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
                    // 0.2.6：聊天名字放大到 17sp（加粗不变）。
                    style = HomeChatNameStyle,
                    // 0.2.2：名字显式白色（深色底上要看得清），预览显式浅灰。
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (chat.lastMessageTime > 0) {
                    Text(
                        text = formatChatTime(chat.lastMessageTime, text.yesterday),
                        // 0.2.6：右边时间放大到 13sp。
                        style = HomeTimeStyle,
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
                    // 0.2.6：最后一条消息预览放大到 15sp。
                    // 0.2.7：预览行数走聊天设置（2 行/3 行），行数少时一行也行。
                    style = HomePreviewStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = previewLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (showUnreadBadge && chat.unreadCount > 0) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(
                            if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                            // 0.2.6：列表角标数字跟着放大到 12sp。
                            style = HomeBadgeStyle,
                        )
                    }
                }
            }
        }
    }
}

/** ChatItem.lastMessageTime 是 Unix 秒：今天显示 HH:mm，昨天显示“昨天”，同年 MM-dd，否则 yyyy-MM-dd。 */
private fun formatChatTime(epochSeconds: Long, yesterdayLabel: String = "昨天"): String {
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
    if (isYesterday) return yesterdayLabel
    return if (now.get(Calendar.YEAR) == cal.get(Calendar.YEAR)) {
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)
    }
}
