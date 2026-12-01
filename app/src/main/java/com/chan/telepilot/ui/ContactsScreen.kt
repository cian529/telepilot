package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.HomeBadgeStyle
import com.chan.telepilot.ui.theme.HomeChatNameStyle
import com.chan.telepilot.ui.theme.HomePreviewStyle
import com.chan.telepilot.ui.theme.HomeTimeStyle
import com.chan.telepilot.ui.theme.appBackground
import kotlinx.coroutines.launch

/**
 * 联系人页（0.2.1，底部导航“联系人”tab）。
 * 数据：repository.loadContacts() 加载一次；点一行 → openPrivateChat → 成功进对话。
 * 0.2.8：顶部搜索框（按名字/电话本地过滤，照官方联系人页）。
 */
@Composable
fun ContactsScreen(
    client: TdLibClient,
    onOpenChat: (ChatItem) -> Unit,
) {
    val repository = remember(client) { ChatRepository(client) }
    DisposableEffect(repository) { onDispose { repository.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<ContactItem>?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(repository) {
        contacts = repository.loadContacts()
    }

    val list = contacts
    val filtered = remember(list, query) {
        val q = query.trim()
        if (q.isEmpty()) list
        else list?.filter {
            it.name.contains(q, ignoreCase = true) || it.phone.contains(q)
        }
    }
    Box(modifier = Modifier.fillMaxSize().appBackground()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "搜索联系人",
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
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
            when {
                filtered == null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                filtered.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (query.trim().isEmpty()) "暂无联系人" else "没有匹配的联系人",
                        // 0.2.6：空状态文案跟预览一样 15sp。
                        style = HomePreviewStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filtered, key = { it.userId }) { contact ->
                        ContactRow(
                            contact = contact,
                            repository = repository,
                            onClick = {
                                scope.launch {
                                    val chatId = repository.openPrivateChat(contact.userId)
                                    if (chatId == null) {
                                        Toast.makeText(context, "无法打开对话", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onOpenChat(contact.toChatItem(chatId))
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: ContactItem,
    repository: ChatRepository,
    onClick: () -> Unit,
) {
    // 0.2.2：行与行之间没有分隔线（与聊天列表一致），只用纵向留白区分。
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarImage(
            chat = contact.toChatItem(contact.userId),
            repository = repository,
            size = 48.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = contact.name,
                    // 0.2.6：联系人名字跟聊天名字一样放大到 17sp。
                    style = HomeChatNameStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (contact.isBot) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = "机器人",
                            // 0.2.6：“机器人”小标签 11sp→12sp。
                            style = HomeBadgeStyle,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (contact.phone.isNotBlank()) {
                Text(
                    text = contact.phone,
                    // 0.2.6：联系人电话跟预览一样 15sp。
                    style = HomePreviewStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 联系人 → 打开对话后要传给 ChatScreen 的 ChatItem（与 ChatListScreen 里新建消息共用同一构造）。 */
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
