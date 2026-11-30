package com.chan.telepilot.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.chatBackground
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 对话页（模块 B）。
 * 内部 remember { ChatRepository(client) } 与 remember { MediaRepository(client) }（按契约）。
 * 消息气泡：己方右、对方左，显示发送者名 + 时间；文本用 D 的 MessageTextWithTranslation
 * （原文 + 点按翻译），photoFileId != 0 的用 C 的 PhotoMessageContent；
 * 根部用 E 的 chatBackground。
 * 打开对话时调 markChatRead；对话开着收到对方新消息时也再清一次未读。
 * 图片按钮用 GetContent 选图 -> MediaRepository.sendPhoto。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    chatId: Long,
    title: String,
    client: TdLibClient,
    settings: SettingsStore,
    translator: Translator,
    onBack: () -> Unit,
) {
    val repository = remember(client) { ChatRepository(client) }
    val mediaRepository = remember(client) { MediaRepository(client) }
    DisposableEffect(repository) { onDispose { repository.close() } }

    val messages by repository.messagesFor(chatId).collectAsState()
    val failedIds by repository.failedIds.collectAsState()
    val loadingMoreIds by repository.loadingMoreIds.collectAsState()
    val background by settings.chatBackground.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch { mediaRepository.sendPhoto(chatId, uri, "", context) }
        }
    }

    LaunchedEffect(chatId) {
        repository.loadHistory(chatId)
        repository.markChatRead(chatId)
    }
    // 对话开着收到对方新消息时也清未读（只盯最后一条对方消息的 id，避免每次重组都发请求）。
    val lastIncomingId = messages.lastOrNull { !it.isOutgoing }?.id
    LaunchedEffect(lastIncomingId) {
        if (lastIncomingId != null) repository.markChatRead(chatId)
    }
    // 只在最新一条消息的 id 变化时滚到底部（新消息到达/刚打开）。
    // 上滑分页 prepend 旧消息时最新 id 不变，不把用户拽到底部。
    val lastMessageId = messages.lastOrNull()?.id
    LaunchedEffect(lastMessageId) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }
    // 滑到顶部加载更多旧消息。只盯 firstVisibleItemIndex：翻页后它仍是 0，
    // effect 不重跑，不会一页接一页连锁拉；loadingMoreIds 守卫防重复触发，
    // 仓库里还有到头标记与去重合并兜底。
    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (listState.firstVisibleItemIndex == 0 && messages.isNotEmpty() &&
            chatId !in loadingMoreIds
        ) {
            repository.loadMoreHistory(chatId)
        }
    }

    val send = {
        val body = input.trim()
        if (body.isNotEmpty()) {
            repository.sendText(chatId, body)
            input = ""
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().chatBackground(background).imePadding(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { photoPicker.launch("image/*") }) {
                    Icon(Icons.Default.Image, contentDescription = "发送图片")
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("发消息…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(onClick = send, enabled = input.isNotBlank()) {
                    Icon(Icons.Default.Send, contentDescription = "发送")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(messages, key = { it.id }) { message ->
                MessageBubble(
                    message = message,
                    failed = message.id in failedIds,
                    client = client,
                    settings = settings,
                    translator = translator,
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    failed: Boolean,
    client: TdLibClient,
    settings: SettingsStore,
    translator: Translator,
) {
    val own = message.isOutgoing
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    color = if (own) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    shape = RoundedCornerShape(12.dp),
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (!own && message.senderName.isNotEmpty()) {
                Text(
                    text = message.senderName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            if (message.photoFileId != 0) {
                // 图片消息（含说明文字）由 C 的 PhotoMessageContent 全权渲染。
                PhotoMessageContent(message = message, client = client)
            } else {
                // 纯文本消息用 D 的 MessageTextWithTranslation：原文 + 点按翻译。
                MessageTextWithTranslation(
                    message = message,
                    settings = settings,
                    translator = translator,
                )
            }
            Row(
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (failed) {
                    Text(
                        text = "发送失败",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = formatMessageTime(message.time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** ChatMessage.time 是 Unix 秒，气泡里只显示 HH:mm。 */
private fun formatMessageTime(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSeconds * 1000))
}
