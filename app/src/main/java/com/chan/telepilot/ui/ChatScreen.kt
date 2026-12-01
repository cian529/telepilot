package com.chan.telepilot.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.LinkPreviewData
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.chatBackground
import com.chan.telepilot.ui.theme.BubbleColors
import com.chan.telepilot.ui.theme.ChatBodyStyle
import com.chan.telepilot.ui.theme.ChatDateCapsuleStyle
import com.chan.telepilot.ui.theme.ChatPinnedPreviewStyle
import com.chan.telepilot.ui.theme.ChatQuoteNameStyle
import com.chan.telepilot.ui.theme.ChatQuotePreviewStyle
import com.chan.telepilot.ui.theme.ChatSenderNameStyle
import com.chan.telepilot.ui.theme.ChatTimeStyle
import com.chan.telepilot.ui.theme.SenderNameColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 对话页（0.2.2，Turrit 干净感）。
 * 内部 remember { ChatRepository(client) } 与 remember { MediaRepository(client) }（按契约）。
 * 消息气泡：官方 Telegram 式——按内容宽度自适应、最宽 65%、圆角 16dp、底部说话侧小圆角收口；
 * 己方右对齐蓝紫底、对方左对齐深灰底；对方气泡顶显示按人着色的发送者名；
 * 时间戳 inline 跟在正文最后一行末尾（己方带已读双勾）；翻译按钮在气泡下方、
 * 不撑宽气泡；日期分隔是居中胶囊条。
 * 文本用 D 的 MessageTextWithTranslation（原文 + 自动翻译），翻译状态只创建一次、
 * 气泡内译文与气泡外小按钮共用；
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
    DisposableEffect(repository) {
        onDispose {
            // 先告诉 TDLib 对话关了，再停仓库（closeChat 是 fire-and-forget，不等结果）。
            repository.closeChat(chatId)
            repository.close()
        }
    }

    val messages by repository.messagesFor(chatId).collectAsState()
    val failedIds by repository.failedIds.collectAsState()
    val loadingMoreIds by repository.loadingMoreIds.collectAsState()
    val readOutboxIds by repository.readOutboxIds.collectAsState()
    val onlineMemberCounts by repository.onlineMemberCounts.collectAsState()
    val background by settings.chatBackground.collectAsState()
    val text = rememberAppText(settings)
    // 0.2.5：动画实际开关（聊天设置里的开关 + 省电模式视为关）。
    val animationsEnabled by settings.animationsEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val animEnabled = animationsEnabled && !powerSaver
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var showEmoji by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // 0.2.4：顶栏信息（头像/type/成员数）与置顶消息，进对话时一次取好。
    var headerItem by remember { mutableStateOf<ChatItem?>(null) }
    var memberCount by remember { mutableStateOf(0) }
    var pinned by remember { mutableStateOf<ChatMessage?>(null) }
    // 引用原消息的补查缓存（不在已加载列表里的引用，按 id 取一次放这里）。
    val quotedCache = remember { mutableStateMapOf<Long, ChatMessage>() }
    val isGroup = headerItem?.type == ChatType.Group
    val isChannel = headerItem?.type == ChatType.Channel
    // 0.2.7：⋮ 菜单 / 静音 / 本聊天搜索 / 频道信息 / 讨论串。
    var showOverflowMenu by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showChannelInfo by remember { mutableStateOf(false) }
    var threadMessage by remember { mutableStateOf<ChatMessage?>(null) }
    // 0.2.7：回车发送开关、气泡圆角（改了立刻生效）。
    val sendOnEnter by settings.sendOnEnter.collectAsState()
    val bubbleRadius by settings.bubbleRadius.collectAsState()
    // 0.2.7：看图翻页用的全部图片消息（按 id 升序，即时间顺序）。
    val photoMessages = messages.filter { it.photoFileId != 0 }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch { mediaRepository.sendPhoto(chatId, uri, "", context) }
        }
    }

    LaunchedEffect(chatId) {
        repository.openChat(chatId)
        repository.loadHistory(chatId)
        repository.loadReadState(chatId)
        repository.markChatRead(chatId)
        headerItem = repository.chatItem(chatId)
        memberCount = repository.loadGroupMemberCount(chatId)
        pinned = repository.loadPinnedMessage(chatId)
        muted = repository.isChatMuted(chatId)
    }
    // 跳到指定消息（置顶栏/引用块点按）：已加载直接滚；没加载就向上翻页找，
    // 最多翻 6 页，到头或 6 页都没找到就停。
    val scrollToMessage: (Long) -> Unit = { targetId ->
        scope.launch {
            fun indexOf(id: Long) = messages.indexOfFirst { it.id == id }
            var idx = indexOf(targetId)
            var tries = 0
            while (idx < 0 && tries < 6 && !repository.isHistoryExhausted(chatId)) {
                tries++
                repository.loadMoreHistory(chatId)
                withTimeoutOrNull(3_000L) {
                    snapshotFlow { messages }.first { list -> list.any { it.id == targetId } }
                }
                idx = indexOf(targetId)
            }
            if (idx >= 0) listState.animateScrollToItem(idx)
        }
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
    // 0.2.7：静音开关（⋮ 菜单与频道底栏共用）：先改界面态，再写服务端，失败回滚。
    // 显式标 () -> Unit：lambda 末尾是 scope.launch（返回 Job），不标类型会变成 () -> Job，
    // 传给 onClick: () -> Unit / TextButton 时类型对不上。
    val toggleMute: () -> Unit = {
        val next = !muted
        muted = next
        scope.launch {
            val ok = repository.setChatMuted(chatId, next)
            if (!ok) {
                muted = !next
                Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val readWaterline = readOutboxIds[chatId] ?: 0L

    // 0.2.7：本聊天搜索 / 频道信息 / 讨论串是全屏页，盖在对话页之上
    // （hooks 都在上面无条件调用完了，这里只按状态选页）。
    if (showSearch) {
        LinkUriHandlerProvider(settings) {
            ChatSearchScreen(
                chatId = chatId,
                title = title,
                repository = repository,
                onBack = { showSearch = false },
                onJumpToMessage = { targetId ->
                    showSearch = false
                    scrollToMessage(targetId)
                },
            )
        }
        return
    }
    if (showChannelInfo && headerItem != null) {
        val item = headerItem!!
        LinkUriHandlerProvider(settings) {
            ChannelInfoScreen(
                item = item,
                memberCount = memberCount,
                repository = repository,
                muted = muted,
                onToggleMute = toggleMute,
                onOpenSearch = {
                    showChannelInfo = false
                    showSearch = true
                },
                onBack = { showChannelInfo = false },
            )
        }
        return
    }
    val threadRoot = threadMessage
    if (threadRoot != null) {
        LinkUriHandlerProvider(settings) {
            ThreadScreen(
                root = threadRoot,
                chatId = chatId,
                title = title,
                client = client,
                settings = settings,
                translator = translator,
                repository = repository,
                photoMessages = photoMessages,
                bubbleRadius = bubbleRadius,
                onBack = { threadMessage = null },
            )
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().chatBackground(background).imePadding(),
        containerColor = Color.Transparent,
        topBar = {
            // 0.2.3：顶栏透明，露出聊天背景——整屏一个色，别像 0.2.2 那样顶上一块纯黑。
            // 0.2.4：群聊顶栏加头像 + 成员数/在线数（官方样式），别只有光秃秃一个标题。
            TopAppBar(
                title = {
                    val item = headerItem
                    if (item != null) {
                        // 0.2.7：频道/群组点标题进频道信息（官方同款）。
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = if (isChannel || isGroup) {
                                Modifier.clickable { showChannelInfo = true }
                            } else {
                                Modifier
                            },
                        ) {
                            AvatarImage(
                                chat = item,
                                repository = repository,
                                size = 40.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = when (item.type) {
                                    ChatType.Group -> {
                                        val online = onlineMemberCounts[chatId]
                                        when {
                                            memberCount > 0 && online != null ->
                                                "$memberCount 位成员，$online 人在线"
                                            memberCount > 0 -> "$memberCount 位成员"
                                            else -> null
                                        }
                                    }
                                    ChatType.Channel -> {
                                        if (memberCount > 0) "$memberCount 位订阅者" else null
                                    }
                                    else -> null
                                }
                                if (subtitle != null) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(title)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    // 0.2.7：右上角 ⋮ 菜单（官方同款）：静音、搜索本聊天、查看频道信息。
                    IconButton(onClick = { showOverflowMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (muted) "取消静音" else "静音") },
                            onClick = {
                                showOverflowMenu = false
                                toggleMute()
                            },
                            leadingIcon = {
                                Icon(
                                    if (muted) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = null,
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("搜索本聊天") },
                            onClick = {
                                showOverflowMenu = false
                                showSearch = true
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null)
                            },
                        )
                        if (isChannel || isGroup) {
                            DropdownMenuItem(
                                text = { Text(if (isChannel) "查看频道信息" else "查看群组信息") },
                                onClick = {
                                    showOverflowMenu = false
                                    showChannelInfo = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Info, contentDescription = null)
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
        bottomBar = {
            if (isChannel) {
                // 0.2.7：频道底部是静音开关（官方样式，广播频道不能直接发消息）。
                // 群组仍走输入框；静音开关也在 ⋮ 菜单里。
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(onClick = toggleMute) {
                        Icon(
                            if (muted) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (muted) "已静音，点击取消" else "静音",
                            style = ChatDateCapsuleStyle,
                        )
                    }
                }
            } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showEmoji) {
                    EmojiPanel(onPick = { emoji -> input += emoji })
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // 0.2.4：表情按钮放最左（官方样式），点开表情面板。
                    IconButton(
                        onClick = { showEmoji = !showEmoji },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Default.Mood,
                            contentDescription = text.emoji,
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
                                text.sendMessageHint,
                                style = ChatBodyStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        // 0.2.7：输入框自动换行——平时只占一排，字多了自动长高，
                        // 最多 5 行，超出在框内滚动（BasicTextField 到 maxLines 后
                        // 内部滚动是默认行为）。回车发送开关开着时回车直接发，
                        // 关着回车换行（默认）。
                        singleLine = false,
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (sendOnEnter) ImeAction.Send else ImeAction.Default,
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = { send() },
                        ),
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
                        textStyle = ChatBodyStyle,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { photoPicker.launch("image/*") },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Default.AttachFile,
                            contentDescription = text.attach,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    // 0.2.4：有文字时实心强调蓝圆 + 白纸飞机；没文字时蓝色圆形语音按钮（官方样式）。
                    if (input.isNotBlank()) {
                        Box(
                            modifier = Modifier.size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable { send() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Send,
                                contentDescription = text.send,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable {
                                    Toast.makeText(context, "语音消息即将推出", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Mic,
                                contentDescription = text.voice,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 0.2.4：置顶消息栏（顶栏下面一条，点它跳到那条消息）。
            val pinnedMessage = pinned
            if (pinnedMessage != null) {
                PinnedMessageBar(
                    message = pinnedMessage,
                    label = text.pinnedMessage,
                    onClick = { scrollToMessage(pinnedMessage.id) },
                )
            }
            // 0.2.7：链接点按走“应用内浏览器”开关（见 LinkHelper），包住整个消息列。
            LinkUriHandlerProvider(settings) {
            LazyColumn(
                state = listState,
                // 0.2.4：消息列左右留边、整体往中间收（官方样式），气泡不贴屏幕边。
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                    // 同一天的第一条消息前放一个日期胶囊（今天/昨天/月日/年月日）。
                    val showDate = index == 0 ||
                        messageDateKey(message.time) != messageDateKey(messages[index - 1].time)
                    // 引用原消息：先找已加载的，没有就按 id 补查一次（缓存进 quotedCache）。
                    val quotedFromList = if (message.replyToMessageId != 0L) {
                        messages.firstOrNull { it.id == message.replyToMessageId }
                    } else {
                        null
                    }
                    val quoted = quotedFromList ?: quotedCache[message.replyToMessageId]
                    LaunchedEffect(message.replyToMessageId) {
                        if (message.replyToMessageId != 0L && quotedFromList == null &&
                            !quotedCache.containsKey(message.replyToMessageId)
                        ) {
                            val targetChat =
                                if (message.replyToChatId != 0L) message.replyToChatId else chatId
                            repository.getMessage(targetChat, message.replyToMessageId)?.let {
                                quotedCache[message.replyToMessageId] = it
                            }
                        }
                    }
                    // 0.2.5：消息进场动画（新消息淡入+上滑），只给最新一条加——
                    // 旧消息滚动回来不再重播。开关关了（或省电模式开着）直接显示，无动画。
                    val isNewest = message.id == messages.lastOrNull()?.id
                    AnimatedVisibility(
                        visible = true,
                        enter = if (animEnabled && isNewest) {
                            fadeIn(animationSpec = tween(250)) +
                                slideInVertically(animationSpec = tween(250)) { it / 3 }
                        } else {
                            EnterTransition.None
                        },
                        exit = ExitTransition.None,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                        if (showDate) {
                            DateSeparator(label = formatMessageDate(message.time))
                        }
                        if (isGroup) {
                            // 0.2.4：群聊每条消息左侧显示发送者头像（官方样式），头像列也给了左留边。
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                SenderAvatar(message = message, repository = repository)
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    MessageBubble(
                                        message = message,
                                        failed = message.id in failedIds,
                                        isRead = message.isOutgoing && message.id <= readWaterline,
                                        client = client,
                                        settings = settings,
                                        translator = translator,
                                        repository = repository,
                                        quotedMessage = quoted,
                                        onQuoteClick = {
                                            if (message.replyToMessageId != 0L) {
                                                scrollToMessage(message.replyToMessageId)
                                            }
                                        },
                                        onOpenThread = { threadMessage = it },
                                        photoMessages = photoMessages,
                                        bubbleRadius = bubbleRadius,
                                    )
                                }
                            }
                        } else {
                            MessageBubble(
                                message = message,
                                failed = message.id in failedIds,
                                isRead = message.isOutgoing && message.id <= readWaterline,
                                client = client,
                                settings = settings,
                                translator = translator,
                                repository = repository,
                                quotedMessage = quoted,
                                onQuoteClick = {
                                    if (message.replyToMessageId != 0L) {
                                        scrollToMessage(message.replyToMessageId)
                                    }
                                },
                                onOpenThread = { threadMessage = it },
                                photoMessages = photoMessages,
                                bubbleRadius = bubbleRadius,
                            )
                        }
                        } // Column
                    } // AnimatedVisibility（0.2.5 消息进场动画）
                }
            }
            } // LinkUriHandlerProvider（0.2.7）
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
                style = ChatDateCapsuleStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * 置顶消息栏（0.2.4，官方样式）：顶栏下面一条，左侧竖线 + “置顶消息”标题 +
 * 内容预览，点它跳到那条消息。
 */
@Composable
private fun PinnedMessageBar(message: ChatMessage, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(2.dp).height(32.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp)),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = ChatDateCapsuleStyle,
                color = MaterialTheme.colorScheme.primary,
            )
            val preview = message.text.ifEmpty {
                if (message.photoFileId != 0) "[图片]" else ""
            }
            if (preview.isNotEmpty()) {
                Text(
                    text = preview,
                    style = ChatPinnedPreviewStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 群聊消息左侧的发送者头像（0.2.4）：有照片显示照片，没有画名字首字母圆块。 */
@Composable
private fun SenderAvatar(message: ChatMessage, repository: ChatRepository) {
    var file by remember(message.id, message.senderUserId) { mutableStateOf<File?>(null) }
    LaunchedEffect(message.id, message.senderUserId) {
        file = null
        if (message.senderUserId != 0L) {
            file = repository.userAvatarFile(message.senderUserId)
        }
    }
    AvatarImage(
        file = file,
        name = message.senderName.ifEmpty { "?" },
        size = 36.dp,
    )
}

/** 表情面板（0.2.4）：点表情插进输入框，面板保持打开可连续选；再点表情按钮收起。 */
@Composable
private fun EmojiPanel(onPick: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(8),
        modifier = Modifier.fillMaxWidth().height(192.dp).padding(horizontal = 8.dp),
    ) {
        items(EMOJI_LIST) { emoji ->
            Box(
                modifier = Modifier.size(44.dp).clickable { onPick(emoji) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = emoji, fontSize = 24.sp)
            }
        }
    }
}

private val EMOJI_LIST = listOf(
    "😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎",
    "🤔", "😅", "😭", "😡", "😴", "🤯", "🥳", "😇",
    "👍", "👎", "🙏", "👏", "💪", "👀", "🙌", "🤝",
    "❤️", "💔", "🔥", "✨", "⭐", "🎉", "🎂", "🌹",
    "☕", "🍺", "⚽", "🎮", "🚗", "✈️", "💡", "🎵",
    "✅", "❌", "❓", "❗", "💯", "📷", "🎁", "👋",
)

/**
 * 引用块（0.2.4，官方样式）：被引用的那段，左侧竖线 + 引用人名字 + 内容（最多两行），
 * 点它跳到原消息。放在气泡内正文上方，不撑宽气泡（外层已卡 65% 上限）。
 */
@Composable
private fun QuoteBlock(
    quoted: ChatMessage,
    isDark: Boolean,
    secondaryColor: Color,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.padding(bottom = 4.dp)
            .clickable(enabled = onClick != null) { onClick?.invoke() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(2.dp).height(28.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp)),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = quoted.senderName.ifEmpty { "消息" },
                style = ChatQuoteNameStyle,
                color = SenderNameColors.colorFor(quoted.senderName, isDark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val preview = quoted.text.ifEmpty {
                if (quoted.photoFileId != 0) "[图片]" else ""
            }
            if (preview.isNotEmpty()) {
                Text(
                    text = preview,
                    style = ChatQuotePreviewStyle,
                    color = secondaryColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
    quotedMessage: ChatMessage? = null,
    onQuoteClick: (() -> Unit)? = null,
    repository: ChatRepository? = null,
    onOpenThread: ((ChatMessage) -> Unit)? = null,
    photoMessages: List<ChatMessage> = emptyList(),
    bubbleRadius: Int = 16,
) {
    val own = message.isOutgoing
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val text = rememberAppText(settings)
    val bubbleColor = if (own) {
        if (isDark) BubbleColors.OwnDark else BubbleColors.OwnLight
    } else {
        if (isDark) BubbleColors.OtherDark else BubbleColors.OtherLight
    }
    // 气泡内次级文字色（时间戳、已读勾、译文）：在气泡底色上要看得清，
    // 不能直接用主题的 onSurfaceVariant（深色己方气泡是蓝紫底，蓝灰字会糊）。
    val bubbleSecondary = if (own) {
        if (isDark) Color(0xFFD8D3F5) else Color(0xFF1F4E79)
    } else {
        if (isDark) BubbleColors.OtherDarkTime else BubbleColors.OtherLightTime
    }
    // 0.2.3：翻译状态只创建一次，气泡内译文与气泡外小按钮共用同一份态。
    // 图片消息不走翻译（说明文字不翻译），也不跑自动翻译。
    val translationState = rememberTranslationState(
        message = message,
        settings = settings,
        translator = translator,
        enableAutoTranslate = message.photoFileId == 0,
    )
    val translateEnabled by settings.translateEnabled.collectAsState()
    val targetLang by settings.translateTargetLang.collectAsState()
    val showTranslateButton = message.photoFileId == 0 &&
        translationState.canTranslate(translateEnabled)

    // 0.2.3：气泡最宽从 75% 收到 65%，按内容收紧，不再通栏宽。
    // 0.2.6：又放宽到 85%（照官方——官方的长消息气泡几乎占满宽），
    // 让 https://github.com/2dust/v2rayNG/releases/tag/2.2.0 这类链接消息排两行而不是三行；
    // 短消息按内容收紧，不受影响。气泡里仍不留满宽元素（翻译按钮在气泡下方）。
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.85f
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
        ) {
            // 外层 Column 只卡宽度上限、不撑满：气泡 + 气泡下方的小按钮/失败提示。
            Column(modifier = Modifier.widthIn(max = maxBubbleWidth)) {
                Column(
                    modifier = Modifier
                        .background(color = bubbleColor, shape = bubbleShape(own, bubbleRadius))
                        // 0.2.3：内边距收小（横 10dp、纵 7/5dp）。
                        // 0.2.5：字放大了，内边距跟着走（横 12dp、纵 8/6dp），别让字贴着气泡边。
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                ) {
                    // 0.2.4：引用块放正文上方（有引用才显示）。
                    if (quotedMessage != null) {
                        QuoteBlock(
                            quoted = quotedMessage,
                            isDark = isDark,
                            secondaryColor = bubbleSecondary,
                            onClick = onQuoteClick,
                        )
                    }
                    if (!own && message.senderName.isNotEmpty()) {
                        Text(
                            text = message.senderName,
                            style = ChatSenderNameStyle,
                            color = SenderNameColors.colorFor(message.senderName, isDark),
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                    if (message.photoFileId != 0) {
                        // 图片消息（含说明文字）由 C 的 PhotoMessageContent 全权渲染。
                        PhotoMessageContent(
                            message = message,
                            client = client,
                            settings = settings,
                            photoMessages = photoMessages,
                        )
                        // 图片消息：时间戳仍在气泡内右下角单独一行——图片宽度固定，
                        // 这行不撑宽气泡；只有纯文本才用 inline 时间戳。
                        Row(
                            modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 0.2.4：浏览数（👁 158）显示在时间戳旁边。
                            if (message.viewCount > 0) {
                                ViewCount(viewCount = message.viewCount, color = bubbleSecondary)
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = formatMessageTime(message.time),
                                style = ChatTimeStyle,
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
                    } else {
                        // 0.2.3：时间戳 inline——跟在正文最后一行末尾，不单独占一行。
                        // 内容右侧预留时间戳宽度，时间戳行贴在 Box 右下角。
                        Box {
                            MessageTextWithTranslation(
                                state = translationState,
                                secondaryColor = bubbleSecondary,
                                // 0.2.7：链接颜色——己方蓝紫底用白字链接，别方用主题强调色。
                                linkColor = if (own) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.padding(
                                    end = timeReserveWidth(own, message.viewCount > 0),
                                ),
                            )
                            Row(
                                modifier = Modifier.align(Alignment.BottomEnd),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // 0.2.4：浏览数（👁 158）显示在时间戳旁边。
                                if (message.viewCount > 0) {
                                    ViewCount(viewCount = message.viewCount, color = bubbleSecondary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = formatMessageTime(message.time),
                                    style = ChatTimeStyle,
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
                    // 0.2.7：链接预览卡片（带链接的消息下面，官方同款；只有文本消息有预览）。
                    val preview = message.linkPreview
                    if (preview != null) {
                        LinkPreviewCard(
                            preview = preview,
                            client = client,
                            settings = settings,
                            isDark = isDark,
                        )
                    }
                    // 0.2.7：表情回应行（点表情切换自己的回应，+ 号打开选择器）。
                    if (message.reactions.isNotEmpty()) {
                        ReactionsRow(
                            message = message,
                            repository = repository,
                            bubbleSecondary = bubbleSecondary,
                        )
                    }
                    // 0.2.7：频道帖子评论行（点进讨论串）。
                    if (message.isChannelPost && message.replyCount > 0) {
                        CommentsRow(
                            message = message,
                            bubbleSecondary = bubbleSecondary,
                            onClick = { onOpenThread?.invoke(message) },
                        )
                    }
                }
                // 0.2.3：翻译按钮移出气泡、放气泡下方，小一点，不撑宽气泡。
                if (showTranslateButton) {
                    TranslateButton(
                        state = translationState,
                        targetLang = targetLang,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                // 发送失败提示也放气泡下方（原来在时间戳行里）。
                if (failed) {
                    Text(
                        text = text.sendFailed,
                        style = ChatTimeStyle,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** 浏览数（0.2.4，官方样式）：👁 158，跟在时间戳旁边。 */
@Composable
private fun ViewCount(viewCount: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.Visibility,
            contentDescription = "浏览数",
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = viewCount.toString(),
            style = ChatTimeStyle,
            color = color,
        )
    }
}

/** inline 时间戳预留宽度：己方“22:07 + 双勾”约 53dp、对方“22:07”约 33dp，各留一点余量；有浏览数时再加约 45dp。 */
private fun timeReserveWidth(own: Boolean, showViews: Boolean): Dp = when {
    own && showViews -> 105.dp
    own -> 60.dp
    showViews -> 85.dp
    else -> 40.dp
}

/**
 * 气泡形状：四角圆角（0.2.3 从 18dp 略收），底部说话侧收成 4dp 小圆角
 * （官方 Telegram 的收口感）。己方右下收、对方左下收。
 * 0.2.7：圆角大小走聊天设置的滑条（默认 16dp，可调 4~24dp），实时生效。
 */
private fun bubbleShape(own: Boolean, radiusDp: Int = 16): Shape {
    val radius = radiusDp.dp
    return RoundedCornerShape(
        topStart = radius,
        topEnd = radius,
        bottomStart = if (own) radius else 4.dp,
        bottomEnd = if (own) 4.dp else radius,
    )
}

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

// ================================================================== 0.2.7 新增

/**
 * 链接预览卡片（0.2.7，官方样式）：气泡里链接消息下面一张小卡——
 * 站名（强调色小字）+ 标题 + 简介 + 右侧缩略图（有图才显示）。
 * 点卡片走 LocalUriHandler 打开链接（按“应用内浏览器”开关）。
 * 预览是 TDLib 随消息给的（MessageText.linkPreview），不是现查的；
 * TDLib 没给预览的链接只显示裸链接，不做假卡片。
 */
@Composable
private fun LinkPreviewCard(
    preview: LinkPreviewData,
    client: TdLibClient,
    settings: SettingsStore,
    isDark: Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val mediaRepository = remember(client, settings) {
        MediaRepository(client, settings, context.applicationContext)
    }
    var thumbBitmap by remember(preview.thumbFileId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(preview.thumbFileId) {
        if (preview.thumbFileId != 0) {
            val file = mediaRepository.localPhotoFile(
                preview.thumbFileId,
                MediaRepository.MediaKind.PHOTO,
            )
            thumbBitmap = withContext(Dispatchers.IO) {
                file?.let { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
            }
        }
    }
    Surface(
        color = if (isDark) {
            Color.White.copy(alpha = 0.10f)
        } else {
            Color.Black.copy(alpha = 0.06f)
        },
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .padding(top = 6.dp)
            .clickable { uriHandler.openUri(preview.url) },
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (preview.siteName.isNotEmpty()) {
                    Text(
                        text = preview.siteName,
                        style = ChatTimeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (preview.title.isNotEmpty()) {
                    Text(
                        text = preview.title,
                        style = ChatSenderNameStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (preview.description.isNotEmpty()) {
                    Text(
                        text = preview.description,
                        style = ChatQuotePreviewStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (preview.siteName.isEmpty() && preview.title.isEmpty() &&
                    preview.description.isEmpty()
                ) {
                    Text(
                        text = preview.url,
                        style = ChatQuotePreviewStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val bitmap = thumbBitmap
            if (bitmap != null) {
                Spacer(modifier = Modifier.width(8.dp))
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "预览图",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

/**
 * 表情回应行（0.2.7，官方样式）：表情 + 数量，点自己点过的取消、点别人的加上；
 * 末尾 + 号打开选择器（GetMessageAvailableReactions 取可选表情）。
 * 点完不本地改数——等 TDLib 推 UpdateMessageInteractionInfo 回来刷新。
 */
@Composable
private fun ReactionsRow(
    message: ChatMessage,
    repository: ChatRepository?,
    bubbleSecondary: Color,
) {
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(showPicker) {
        if (showPicker && repository != null) {
            available = repository.loadAvailableReactions(message.chatId, message.id)
        }
    }

    Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (reaction in message.reactions) {
            Surface(
                color = if (reaction.isChosen) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.clickable {
                    val repo = repository ?: return@clickable
                    scope.launch {
                        repo.addMessageReaction(
                            message.chatId,
                            message.id,
                            if (reaction.isChosen) null else reaction.emoji,
                        )
                    }
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = reaction.emoji, fontSize = 15.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = reaction.count.toString(),
                        style = ChatTimeStyle,
                        color = bubbleSecondary,
                    )
                }
            }
        }
        if (repository != null) {
            Surface(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.clickable { showPicker = true },
            ) {
                Text(
                    text = "+",
                    style = ChatTimeStyle,
                    color = bubbleSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("选择回应") },
            text = {
                if (available.isEmpty()) {
                    Text(
                        text = "没有可用的回应",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 48.dp),
                        modifier = Modifier.height(200.dp),
                    ) {
                        items(available) { emoji ->
                            TextButton(onClick = {
                                showPicker = false
                                scope.launch {
                                    repository?.addMessageReaction(
                                        message.chatId,
                                        message.id,
                                        emoji,
                                    )
                                }
                            }) {
                                Text(text = emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) { Text("取消") }
            },
        )
    }
}

/** 频道帖子评论行（0.2.7，官方样式）：“N 条评论 · 留言”，点进讨论串。 */
@Composable
private fun CommentsRow(
    message: ChatMessage,
    bubbleSecondary: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(top = 6.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Comment,
            contentDescription = null,
            tint = bubbleSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "${message.replyCount} 条评论",
            style = ChatTimeStyle,
            color = bubbleSecondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "留言",
            style = ChatTimeStyle,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * 讨论串页（0.2.7）：频道消息的评论——顶部是原帖子，下面是回复列表，
 * 底部输入框发出去就是对原帖的回复（sendText 的 replyTo）。
 * 回复列表 = GetMessageThread 拉到的 + 主消息流里 replyTo 指向原帖的
 * （后者是活的，新回复进来不用刷新页面）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThreadScreen(
    root: ChatMessage,
    chatId: Long,
    title: String,
    client: TdLibClient,
    settings: SettingsStore,
    translator: Translator,
    repository: ChatRepository,
    photoMessages: List<ChatMessage>,
    bubbleRadius: Int,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val background by settings.chatBackground.collectAsState()
    val messages by repository.messagesFor(chatId).collectAsState()
    var loaded by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(root.id) {
        loaded = repository.loadMessageThread(chatId, root.id)
    }
    // 活的回复：主消息流里 replyTo 指向原帖的消息（新回复实时进来）。
    val liveReplies = messages.filter { it.replyToMessageId == root.id }
    val replies = ((loaded ?: emptyList()) + liveReplies)
        .distinctBy { it.id }.sortedBy { it.id }
    val lastReplyId = replies.lastOrNull()?.id
    LaunchedEffect(lastReplyId) {
        if (replies.isNotEmpty()) listState.animateScrollToItem(replies.size - 1)
    }

    val send = {
        val body = input.trim()
        if (body.isNotEmpty()) {
            repository.sendText(chatId, body, replyToMessageId = root.id)
            input = ""
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().chatBackground(background).imePadding(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("评论", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    placeholder = {
                        Text(
                            text = "留言…",
                            style = ChatBodyStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    singleLine = false,
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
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
                    textStyle = ChatBodyStyle,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable { send() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "发送",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 原帖（只读，不带回应/评论行，避免套娃）。
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                MessageBubble(
                    message = root,
                    failed = false,
                    isRead = false,
                    client = client,
                    settings = settings,
                    translator = translator,
                    repository = repository,
                    photoMessages = photoMessages,
                    bubbleRadius = bubbleRadius,
                )
            }
            LinkUriHandlerProvider(settings) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (loaded == null) {
                        item {
                            Text(
                                text = "正在加载评论…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else if (replies.isEmpty()) {
                        item {
                            Text(
                                text = "还没有评论，来抢沙发。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        items(replies, key = { it.id }) { reply ->
                            MessageBubble(
                                message = reply,
                                failed = false,
                                isRead = false,
                                client = client,
                                settings = settings,
                                translator = translator,
                                repository = repository,
                                photoMessages = photoMessages,
                                bubbleRadius = bubbleRadius,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 本聊天搜索页（0.2.7，SearchChatMessages）：
 * 输入关键字（停 400ms 后查），结果按时间升序，点一条跳回对话里那条消息。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatSearchScreen(
    chatId: Long,
    title: String,
    repository: ChatRepository,
    onBack: () -> Unit,
    onJumpToMessage: (Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            results = null
            searching = false
            return@LaunchedEffect
        }
        searching = true
        kotlinx.coroutines.delay(400L)
        results = repository.searchChatMessages(chatId, query)
        searching = false
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜索本聊天", style = ChatBodyStyle) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary,
                        ),
                        textStyle = ChatBodyStyle,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清空")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val list = results
            when {
                query.isBlank() -> {
                    Text(
                        text = "输入关键字搜索本聊天的消息。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                searching -> {
                    Text(
                        text = "搜索中…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                list == null || list.isEmpty() -> {
                    Text(
                        text = "没有找到相关消息。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(list, key = { it.id }) { message ->
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { onJumpToMessage(message.id) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = message.senderName.ifEmpty { "我" },
                                    style = ChatSenderNameStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                                Text(
                                    text = message.text,
                                    style = ChatBodyStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatMessageTime(message.time),
                                    style = ChatTimeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 频道/群组信息页（0.2.7）：头像 + 名字 + 类型 + 成员数 + 简介 + 静音开关
 * + 搜索本聊天入口。简介走 GetSupergroupFullInfo/BasicGroupFullInfo。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelInfoScreen(
    item: ChatItem,
    memberCount: Int,
    repository: ChatRepository,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onOpenSearch: () -> Unit,
    onBack: () -> Unit,
) {
    var description by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(item.id) {
        description = repository.loadChatDescription(item.id)
    }
    val isChannel = item.type == ChatType.Channel

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(if (isChannel) "频道信息" else "群组信息") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            AvatarImage(chat = item, repository = repository, size = 96.dp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    isChannel && memberCount > 0 -> "频道 · $memberCount 位订阅者"
                    isChannel -> "频道"
                    memberCount > 0 -> "群组 · $memberCount 位成员"
                    else -> "群组"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
            val desc = description
            if (desc != null && desc.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = "简介",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = linkifyText(desc, MaterialTheme.colorScheme.primary),
                        style = ChatBodyStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "静音",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    androidx.compose.material3.Switch(
                        checked = muted,
                        onCheckedChange = { onToggleMute() },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSearch)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "搜索本聊天",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
