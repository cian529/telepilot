package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chan.telepilot.PendingShare
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.ui.theme.HomeChatNameStyle
import com.chan.telepilot.ui.theme.HomePreviewStyle

/**
 * 分享目标选择页（0.2.7）：别的 App 分享文字/图片到 TelePilot、未指定目标聊天时，
 * 顶部显示要分享的内容摘要，下面列出聊天，点一个就发过去。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareTargetScreen(
    chats: List<ChatItem>,
    repository: ChatRepository?,
    pendingShare: PendingShare,
    onPick: (Long) -> Unit,
    onCancel: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("分享到…") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = "取消")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val summary = when {
                pendingShare.text != null && pendingShare.imageUri != null ->
                    "图片 + 文字：${pendingShare.text}"
                pendingShare.text != null -> pendingShare.text
                else -> "图片"
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(chats, key = { it.id }) { chat ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onPick(chat.id) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (repository != null) {
                            AvatarImage(chat = chat, repository = repository, size = 48.dp)
                        } else {
                            AvatarImage(
                                file = null,
                                name = chat.title,
                                isDeleted = chat.isDeletedAccount,
                                size = 48.dp,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                // 0.2.42：已删号的对话显示“已删除账号”（本页无 AppText，
                                // 与本页其他文案一样用中文硬编码）。
                                text = if (chat.isDeletedAccount) "已删除账号" else chat.title,
                                style = HomeChatNameStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (chat.lastMessageText.isNotEmpty()) {
                                Text(
                                    text = chat.lastMessageText,
                                    style = HomePreviewStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
