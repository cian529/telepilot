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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.chan.telepilot.ui.theme.appBackground
import kotlinx.coroutines.launch

/**
 * 联系人页（0.2.1，底部导航“联系人”tab）。
 * 数据：repository.loadContacts() 加载一次；点一行 → openPrivateChat → 成功进对话。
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

    LaunchedEffect(repository) {
        contacts = repository.loadContacts()
    }

    val list = contacts
    Box(modifier = Modifier.fillMaxSize().appBackground()) {
        when {
            list == null -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            list.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无联系人",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(list, key = { it.userId }) { contact ->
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

@Composable
private fun ContactRow(
    contact: ContactItem,
    repository: ChatRepository,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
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
                        style = MaterialTheme.typography.titleMedium,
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
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (contact.phone.isNotBlank()) {
                    Text(
                        text = contact.phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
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
