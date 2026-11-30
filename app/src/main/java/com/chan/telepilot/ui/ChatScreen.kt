package com.chan.telepilot.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.chatBackground
import com.chan.telepilot.ui.theme.BubbleColors
import com.chan.telepilot.ui.theme.SenderNameColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 对话页（0.2.2，Turrit 干净感）。
 * 内部 remember { ChatRepository(client) } 与 remember { MediaRepository(client) }（按契约）。
 * 消息气泡：官方 Telegram 式——按内容宽度自适应、最宽 75%、圆角 18dp、底部说话侧小圆角收口；
 * 己方右对齐蓝紫底、对方左对齐深灰底；对方气泡顶显示按人着色的发送者名；时间戳在气泡内右下角；
 * 己方消息带已读双勾（单勾=已发、双勾=已读）；日期分隔是居中胶囊条。
 * 文本用 D 的 MessageTextWithTranslation（原文 + 自动翻译/点按翻译），
 * photoFileId != 0 的用 C 的 PhotoMessageContent；根部用 E 的 chatBackground。
 * 打开对话时调 markChatRead；对话开着收到对方新消息时也再清一次未读。
 * 附件按钮用 GetContent 选图 -> MediaRepository.sendPhoto。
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
    val readOutboxIds by repository.readOutboxIds.collectAsState()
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
        repository.loadReadState(chatId)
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
    val readWaterline = readOutboxIds[chatId] ?: 0L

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
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                IconButton(
                    onClick = { photoPicker.launch("image/*") },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Default.AttachFile,
                        contentDescription = "附件",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    placeholder = {
                        Text(
                            "发消息…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    maxLines = 4,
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                // 发送按钮：有文字时实心强调蓝圆 + 白纸飞机；没文字时灰圆，不可点。
                Box(
                    modifier = Modifier.size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (input.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        )
                        .clickable(enabled = input.isNotBlank()) { send() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "发送",
                        tint = if (input.isNotBlank()) {
                            Color.White
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                // 同一天的第一条消息前放一个日期胶囊（今天/昨天/月日/年月日）。
                val showDate = index == 0 ||
                    messageDateKey(message.time) != messageDateKey(messages[index - 1].time)
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (showDate) {
                        DateSeparator(label = formatMessageDate(message.time))
                    }
                    MessageBubble(
                        message = message,
                        failed = message.id in failedIds,
                        isRead = message.isOutgoing && message.id <= readWaterline,
                        client = client,
                        settings = settings,
                        translator = translator,
                    )
                }
            }
        }
    }
}

/** 日期分隔：居中胶囊条（今天/昨天/月日/年月日）。 */
@Composable
private fun DateSeparator(label: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    failed: Boolean,
    isRead: Boolean,
    client: TdLibClient,
    settings: SettingsStore,
    translator: Translator,
) {
    val own = message.isOutgoing
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bubbleColor = if (own) {
        if (isDark) BubbleColors.OwnDark else BubbleColors.OwnLight
    } else {
        if (isDark) BubbleColors.OtherDark else BubbleColors.OtherLight
    }
    // 气泡内次级文字色（时间戳、已读勾、翻译按钮、译文）：在气泡底色上要看得清，
    // 不能直接用主题的 onSurfaceVariant（深色己方气泡是蓝紫底，蓝灰字会糊）。
    val bubbleSecondary = if (own) {
        if (isDark) Color(0xFFD8D3F5) else Color(0xFF1F4E79)
    } else {
        if (isDark) BubbleColors.OtherDarkTime else BubbleColors.OtherLightTime
    }
    // 气泡最大宽 = 屏幕宽的 75%（内容自适应，不足时按内容收窄）。
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.75f
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxBubbleWidth)
                    .background(color = bubbleColor, shape = bubbleShape(own))
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            ) {
                if (!own && message.senderName.isNotEmpty()) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = SenderNameColors.colorFor(message.senderName, isDark),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                if (message.photoFileId != 0) {
                    // 图片消息（含说明文字）由 C 的 PhotoMessageContent 全权渲染。
                    PhotoMessageContent(message = message, client = client)
                } else {
                    // 纯文本消息用 D 的 MessageTextWithTranslation：原文 + 自动翻译/点按翻译。
                    MessageTextWithTranslation(
                        message = message,
                        settings = settings,
                        translator = translator,
                        secondaryColor = bubbleSecondary,
                    )
                }
                Row(
                    modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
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
                        color = bubbleSecondary,
                    )
                    if (own) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isRead) Icons.Default.DoneAll else Icons.Default.Done,
                            contentDescription = if (isRead) "已读" else "已发送",
                            tint = bubbleSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 气泡形状：四角 18dp，底部说话侧收成 4dp 小圆角（官方 Telegram 的收口感）。
 * 己方右下收、对方左下收。
 */
private fun bubbleShape(own: Boolean): Shape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 18.dp,
    bottomStart = if (own) 18.dp else 4.dp,
    bottomEnd = if (own) 4.dp else 18.dp,
)

/** ChatMessage.time 是 Unix 秒，气泡里只显示 HH:mm。 */
private fun formatMessageTime(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSeconds * 1000))
}

/** 日期胶囊的分组键（yyyy-MM-dd，同一天同一组）。 */
private fun messageDateKey(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(epochSeconds * 1000))
}

/** 日期胶囊文案：今天 / 昨天 / M月d日（今年内）/ yyyy年M月d日。 */
private fun formatMessageDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val cal = Calendar.getInstance().apply { timeInMillis = epochSeconds * 1000 }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        isSameDay(cal, today) -> "今天"
        isSameDay(cal, yesterday) -> "昨天"
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
            SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(epochSeconds * 1000))
        else -> SimpleDateFormat("yyyy年M月d日", Locale.getDefault())
            .format(Date(epochSeconds * 1000))
    }
}

private fun isSameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
