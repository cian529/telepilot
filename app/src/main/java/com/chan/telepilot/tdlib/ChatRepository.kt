package com.chan.telepilot.tdlib

import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatMessage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi

/**
 * 聊天列表 + 消息仓库（模块 B）。
 *
 * 只通过 [TdLibClient] 与 TDLib 打交道。所有 TdApi 请求一律无参构造 + 逐字段赋值，
 * 字段均已用 io.github.tdlib-android:core:0.1.3（TDLib 1.8.71）的 AAR + javap 核对过。
 *
 * 注意三个与总契约原文不同的地方（AAR 实测，见文件头注释与回报）：
 * - 1.8.71 里没有 `GetChatList`，改用 `GetChats(chatList, limit)`，返回同样是 `Chats`。
 * - `Chat.photo` 的类型是 `ChatPhotoInfo`（不是 `ChatPhoto`），取头像仍是
 *   `chat.photo.small.id`；`Chat.unreadCount` 是 Int。
 * - `Message` 没有任何赞助标记字段（javap 全字段核对过），赞助消息在 TDLib 里是
 *   独立的 `SponsoredMessage`（须 `GetChatSponsoredMessages` 另取），不进消息流；
 *   本版不做去广告过滤（去广告模块未合入），全部消息正常显示。
 *
 * 发送失败：选“单独的 failedIds 集合暴露给 UI”——`failedIds` 是失败消息 id 的集合，
 * 气泡下显示“发送失败”。失败信号来自 `UpdateMessageSendFailed`（带 oldMessageId），
 * `SendMessage` 回调本身出错时没有消息 id 可标记，靠该更新补上。
 */
class ChatRepository(private val client: TdLibClient) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val stateMutex = Mutex()

    private val _chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val chats: StateFlow<List<ChatItem>> = _chats.asStateFlow()

    private val _failedIds = MutableStateFlow<Set<Long>>(emptySet())
    val failedIds: StateFlow<Set<Long>> = _failedIds.asStateFlow()

    /** 每个打开过的对话一条消息流（正序展示，id 升序）。 */
    private val messageFlows = ConcurrentHashMap<Long, MutableStateFlow<List<ChatMessage>>>()
    /** GetChat 拿到的原始 Chat，供头像/未读/最后消息 id 等复用。 */
    private val chatCache = ConcurrentHashMap<Long, TdApi.Chat>()
    /** userId -> "名 姓"，GetUser 异步补。 */
    private val userNameCache = ConcurrentHashMap<Long, String>()
    private val pendingUserFetches = ConcurrentHashMap<Long, Boolean>()
    /** messageId -> 发消息的 userId（发送者名异步补齐后用它定位要改的消息）。 */
    private val messageUserSenders = ConcurrentHashMap<Long, Long>()
    /** messageId -> 发消息的 chatId（频道帖子用，发送者名取对话标题）。 */
    private val messageChatSenders = ConcurrentHashMap<Long, Long>()

    /** 已下载完成的头像本地路径：fileId -> path。 */
    private val completedFilePaths = ConcurrentHashMap<Int, String>()
    /** UpdateFile 完成事件，供 avatarFile 等待下载完成。 */
    private val fileUpdates = MutableSharedFlow<TdApi.File>(replay = 32, extraBufferCapacity = 64)

    private val updatesJob: Job = scope.launch {
        client.updates.collect { onUpdate(it) }
    }

    /** 界面销毁时调：停掉更新订阅与内部协程（两个 Screen 都用 DisposableEffect 调它）。 */
    fun close() {
        updatesJob.cancel()
        scope.cancel()
    }

    // ------------------------------------------------------------------ 对话列表

    fun loadChats() {
        scope.launch {
            val result = sendAwait(
                TdApi.GetChats().apply {
                    chatList = TdApi.ChatListMain()
                    limit = 100
                },
            )
            val chatsResult = result as? TdApi.Chats ?: return@launch
            // chatIds 是 LongArray，没有 mapNotNull；fetchChat 又是挂起函数，
            // 不能放进 mapNotNull 的 lambda，改成挂起上下文里的 for 循环逐个取。
            val fetched = ArrayList<TdApi.Chat>()
            for (id in chatsResult.chatIds) {
                fetchChat(id)?.let { fetched.add(it) }
            }
            stateMutex.withLock {
                fetched.forEach { chatCache[it.id] = it }
                _chats.value = fetched.map { toChatItem(it) }.sortedForList()
            }
        }
    }

    private suspend fun fetchChat(id: Long): TdApi.Chat? {
        val result = sendAwait(TdApi.GetChat().apply { chatId = id })
        return result as? TdApi.Chat
    }

    private fun toChatItem(chat: TdApi.Chat): ChatItem {
        val last = chat.lastMessage
        val lastText = when {
            last == null -> ""
            else -> contentPreview(last.content)
        }
        return ChatItem(
            id = chat.id,
            title = chat.title ?: "",
            lastMessageText = lastText,
            lastMessageTime = last?.date?.toLong() ?: 0L,
            unreadCount = chat.unreadCount,
            avatarFileId = chat.photo?.small?.id ?: 0,
            isChannel = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true,
        )
    }

    private fun List<ChatItem>.sortedForList(): List<ChatItem> =
        sortedWith(compareByDescending<ChatItem> { it.lastMessageTime }.thenByDescending { it.id })

    private suspend fun upsertChat(chat: TdApi.Chat) {
        stateMutex.withLock {
            chatCache[chat.id] = chat
            val item = toChatItem(chat)
            val current = _chats.value.toMutableList()
            val idx = current.indexOfFirst { it.id == item.id }
            if (idx >= 0) current[idx] = item else current.add(item)
            _chats.value = current.sortedForList()
        }
    }

    /** 更新到来后重拉该对话（标题/头像/最后消息/未读都以服务器最新状态为准）。 */
    private suspend fun refreshChat(id: Long) {
        fetchChat(id)?.let { upsertChat(it) }
    }

    // ------------------------------------------------------------------ 消息流

    fun messagesFor(chatId: Long): StateFlow<List<ChatMessage>> =
        messageFlows.getOrPut(chatId) { MutableStateFlow(emptyList()) }

    fun loadHistory(chatId: Long) {
        val targetId = chatId
        scope.launch {
            val result = sendAwait(
                TdApi.GetChatHistory().apply {
                    this.chatId = targetId
                    fromMessageId = 0
                    offset = 0
                    limit = 50
                    onlyLocal = false
                },
            )
            val history = result as? TdApi.Messages ?: return@launch
            // TDLib 返回倒序（最新在前），展示用正序（id 升序）。
            val mapped = history.messages
                ?.mapNotNull { toChatMessage(it) }
                ?.sortedBy { it.id }
                ?: emptyList()
            stateMutex.withLock {
                messageFlows.getOrPut(targetId) { MutableStateFlow(emptyList()) }.value = mapped
            }
        }
    }

    fun sendText(chatId: Long, text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        val targetChatId = chatId
        scope.launch {
            val content = TdApi.InputMessageText().apply {
                this.text = TdApi.FormattedText().apply { this.text = body }
            }
            val request = TdApi.SendMessage().apply {
                this.chatId = targetChatId
                // topicId / replyTo / options / replyMarkup 全留 null：
                // td_api.tl 原文就是 "pass null if none" / "pass null to use default options"。
                inputMessageContent = content
            }
            val result = sendAwait(request)
            if (result is TdApi.Message) {
                // 自己的消息随后也会经 UpdateNewMessage / UpdateMessageSendSucceeded 到达；
                // 这里先行补位，发送后列表不留白。失败时不走这里，
                // UpdateMessageSendFailed 会把该消息标进 failedIds。
                onNewMessage(result)
            }
        }
    }

    fun markChatRead(chatId: Long) {
        val targetChatId = chatId
        scope.launch {
            val ids = stateMutex.withLock {
                val cached = messageFlows[targetChatId]?.value
                    ?.map { it.id }?.toLongArray()
                // LongArray 没有 isNullOrEmpty（只有 isEmpty/isNotEmpty），直接判空。
                if (cached != null && cached.isNotEmpty()) {
                    cached
                } else {
                    val lastId = chatCache[targetChatId]?.lastMessage?.id ?: 0L
                    if (lastId != 0L) longArrayOf(lastId) else longArrayOf()
                }
            }
            val request = TdApi.ViewMessages().apply {
                this.chatId = targetChatId
                messageIds = ids
                source = TdApi.MessageSourceChatHistory()
                forceRead = true
            }
            sendAwait(request)
        }
    }

    /** 对话头像小图 fileId -> 本地文件（没有就 DownloadFile 下下来等完成）。 */
    suspend fun avatarFile(chat: ChatItem): File? {
        val targetFileId = chat.avatarFileId
        if (targetFileId == 0) return null
        completedFilePaths[targetFileId]?.let { return File(it) }
        val result = sendAwait(
            TdApi.DownloadFile().apply {
                fileId = targetFileId
                priority = 1
                offset = 0
                limit = 0
                synchronous = false
            },
        )
        val file = result as? TdApi.File
            ?: return completedFilePaths[targetFileId]?.let { File(it) }
        val local = file.local
        if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
            completedFilePaths[targetFileId] = local.path
            return File(local.path)
        }
        return withTimeoutOrNull<File?>(30_000) {
            while (true) {
                completedFilePaths[targetFileId]?.let { return@withTimeoutOrNull File(it) }
                val done = fileUpdates.first {
                    it.id == targetFileId && it.local?.isDownloadingCompleted == true
                }
                val path = done.local?.path
                if (!path.isNullOrEmpty()) {
                    completedFilePaths[targetFileId] = path
                    return@withTimeoutOrNull File(path)
                }
            }
            // while (true) 本身是 Unit，lambda 须返回 File?：正常退出只走上面的
            // return@withTimeoutOrNull，这里补 null 让类型对齐（超时返回 null 时走 ?: 兜底）。
            // 编译器会把这行报成 unreachable 警告，不影响构建。
            null
        } ?: completedFilePaths[targetFileId]?.let { File(it) }
    }

    // ------------------------------------------------------------------ 消息映射

    private fun toChatMessage(msg: TdApi.Message): ChatMessage {
        val content = msg.content
        val photoFileId = if (content is TdApi.MessagePhoto) {
            content.photo?.sizes?.maxByOrNull { it.width }?.photo?.id ?: 0
        } else {
            0
        }
        val text = when (content) {
            is TdApi.MessageText -> content.text?.text ?: ""
            is TdApi.MessagePhoto -> content.caption?.text ?: ""
            else -> contentPreview(content)
        }
        when (val sender = msg.senderId) {
            is TdApi.MessageSenderUser -> messageUserSenders[msg.id] = sender.userId
            is TdApi.MessageSenderChat -> messageChatSenders[msg.id] = sender.chatId
            else -> { /* 不记录 */ }
        }
        return ChatMessage(
            id = msg.id,
            chatId = msg.chatId,
            senderName = senderNameOf(msg),
            text = text,
            time = msg.date.toLong(),
            isOutgoing = msg.isOutgoing,
            photoFileId = photoFileId,
            // 1.8.71 的 TdApi.Message 没有赞助标记字段（javap 全字段核对过）；
            // 本版不做去广告过滤，该字段恒为 false，留给以后扩展。
            isSponsored = false,
        )
    }

    private fun senderNameOf(msg: TdApi.Message): String {
        if (msg.isOutgoing) return ""
        return when (val sender = msg.senderId) {
            is TdApi.MessageSenderUser -> {
                val cached = userNameCache[sender.userId]
                if (cached == null) fetchUserName(sender.userId)
                cached ?: ""
            }
            is TdApi.MessageSenderChat -> {
                val title = chatCache[sender.chatId]?.title
                if (title == null) fetchChatTitle(sender.chatId)
                title ?: ""
            }
            else -> ""
        }
    }

    private fun fetchUserName(userId: Long) {
        val targetUserId = userId
        if (pendingUserFetches.putIfAbsent(targetUserId, true) != null) return
        scope.launch {
            // 注意：apply 里 `this.userId = userId` 会自赋值（右边先解析到 receiver 的字段），
            // 必须用改名后的局部变量。
            val result = sendAwait(TdApi.GetUser().apply { this.userId = targetUserId })
            val user = result as? TdApi.User
            if (user != null) {
                val name = listOf(user.firstName ?: "", user.lastName ?: "")
                    .filter { it.isNotEmpty() }.joinToString(" ")
                if (name.isNotEmpty()) {
                    userNameCache[userId] = name
                    refreshSenderNames(userId, name)
                }
            }
            pendingUserFetches.remove(userId)
        }
    }

    private fun fetchChatTitle(id: Long) {
        scope.launch {
            val chat = fetchChat(id) ?: return@launch
            val title = chat.title ?: return@launch
            stateMutex.withLock {
                messageFlows.forEach { (_, flow) ->
                    flow.value = flow.value.map { msg ->
                        if (messageChatSenders[msg.id] == id && msg.senderName.isEmpty()) {
                            msg.copy(senderName = title)
                        } else {
                            msg
                        }
                    }
                }
            }
        }
    }

    private suspend fun refreshSenderNames(userId: Long, name: String) {
        stateMutex.withLock {
            messageFlows.forEach { (_, flow) ->
                flow.value = flow.value.map { msg ->
                    if (messageUserSenders[msg.id] == userId && msg.senderName.isEmpty()) {
                        msg.copy(senderName = name)
                    } else {
                        msg
                    }
                }
            }
        }
    }

    /** 列表/气泡里的非文本内容占位文案（C 模块只渲染 MessagePhoto，其余按文本 fallback）。 */
    private fun contentPreview(content: TdApi.MessageContent?): String = when (content) {
        is TdApi.MessageText -> content.text?.text ?: ""
        is TdApi.MessagePhoto -> content.caption?.text?.takeIf { it.isNotEmpty() } ?: "[图片]"
        is TdApi.MessageVideo -> "[视频]"
        is TdApi.MessageAnimation -> "[动图]"
        is TdApi.MessageVoiceNote -> "[语音]"
        is TdApi.MessageAudio -> "[音频]"
        is TdApi.MessageDocument -> "[文件]"
        is TdApi.MessageSticker -> "[贴纸]"
        is TdApi.MessageLocation -> "[位置]"
        is TdApi.MessageContact -> "[联系人]"
        is TdApi.MessagePoll -> "[投票]"
        is TdApi.MessageCall -> "[通话]"
        is TdApi.MessageGame -> "[游戏]"
        else -> "[消息]"
    }

    // ------------------------------------------------------------------ 更新订阅

    private suspend fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateNewChat -> upsertChat(update.chat)
            is TdApi.UpdateChatLastMessage -> refreshChat(update.chatId)
            is TdApi.UpdateChatReadInbox -> {
                val targetId = update.chatId
                val targetUnread = update.unreadCount
                stateMutex.withLock {
                    val current = _chats.value
                    val idx = current.indexOfFirst { it.id == targetId }
                    if (idx >= 0) {
                        val next = current.toMutableList()
                        next[idx] = current[idx].copy(unreadCount = targetUnread)
                        _chats.value = next
                    }
                }
            }
            is TdApi.UpdateChatTitle -> {
                val targetId = update.chatId
                val newTitle = update.title
                stateMutex.withLock {
                    _chats.value = _chats.value.map { item ->
                        if (item.id == targetId) item.copy(title = newTitle) else item
                    }
                }
            }
            is TdApi.UpdateChatPhoto -> refreshChat(update.chatId)
            is TdApi.UpdateNewMessage -> onNewMessage(update.message)
            is TdApi.UpdateMessageContent ->
                onMessageContentChanged(update.chatId, update.messageId, update.newContent)
            is TdApi.UpdateDeleteMessages -> onMessagesDeleted(update.chatId, update.messageIds)
            is TdApi.UpdateMessageSendSucceeded -> onSendSucceeded(update)
            is TdApi.UpdateMessageSendFailed -> onSendFailed(update)
            is TdApi.UpdateFile -> {
                val file = update.file
                val local = file.local
                if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
                    completedFilePaths[file.id] = local.path
                    fileUpdates.tryEmit(file)
                }
            }
            else -> { /* 其他更新本模块不关心 */ }
        }
    }

    private suspend fun onNewMessage(msg: TdApi.Message) {
        val flow = messageFlows[msg.chatId]
        if (flow == null) {
            // 对话没打开：只刷新列表（最后消息/未读）。
            refreshChat(msg.chatId)
            return
        }
        val mapped = toChatMessage(msg)
        stateMutex.withLock {
            val current = flow.value.toMutableList()
            val idx = current.indexOfFirst { it.id == mapped.id }
            if (idx >= 0) current[idx] = mapped else current.add(mapped)
            current.sortBy { it.id }
            flow.value = current
        }
        refreshChat(msg.chatId)
    }

    private suspend fun onMessageContentChanged(
        chatId: Long,
        messageId: Long,
        newContent: TdApi.MessageContent,
    ) {
        val flow = messageFlows[chatId] ?: return
        stateMutex.withLock {
            flow.value = flow.value.map { msg ->
                if (msg.id != messageId) {
                    msg
                } else {
                    val newText = when (newContent) {
                        is TdApi.MessageText -> newContent.text?.text ?: msg.text
                        is TdApi.MessagePhoto -> newContent.caption?.text ?: msg.text
                        else -> contentPreview(newContent)
                    }
                    val newPhotoId = if (newContent is TdApi.MessagePhoto) {
                        newContent.photo?.sizes?.maxByOrNull { it.width }?.photo?.id
                            ?: msg.photoFileId
                    } else {
                        msg.photoFileId
                    }
                    msg.copy(text = newText, photoFileId = newPhotoId)
                }
            }
        }
    }

    private suspend fun onMessagesDeleted(chatId: Long, messageIds: LongArray) {
        val removed = messageIds.toSet()
        val flow = messageFlows[chatId]
        stateMutex.withLock {
            if (flow != null) {
                flow.value = flow.value.filter { it.id !in removed }
            }
            if (_failedIds.value.any { it in removed }) {
                _failedIds.value = _failedIds.value - removed
            }
        }
        refreshChat(chatId)
    }

    private suspend fun onSendSucceeded(update: TdApi.UpdateMessageSendSucceeded) {
        val newMessage = update.message
        val flow = messageFlows[newMessage.chatId]
        stateMutex.withLock {
            _failedIds.value = _failedIds.value - update.oldMessageId - newMessage.id
            if (flow != null) {
                val mapped = toChatMessage(newMessage)
                val current = flow.value
                    .filter { it.id != update.oldMessageId }
                    .toMutableList()
                val idx = current.indexOfFirst { it.id == mapped.id }
                if (idx >= 0) current[idx] = mapped else current.add(mapped)
                current.sortBy { it.id }
                flow.value = current
            }
        }
    }

    private suspend fun onSendFailed(update: TdApi.UpdateMessageSendFailed) {
        val failedMessage = update.message
        val flow = messageFlows[failedMessage.chatId]
        stateMutex.withLock {
            _failedIds.value = _failedIds.value + update.oldMessageId + failedMessage.id
            if (flow != null) {
                val mapped = toChatMessage(failedMessage)
                val current = flow.value
                    .filter { it.id != update.oldMessageId }
                    .toMutableList()
                val idx = current.indexOfFirst { it.id == mapped.id }
                if (idx >= 0) current[idx] = mapped else current.add(mapped)
                current.sortBy { it.id }
                flow.value = current
            }
        }
    }

    // ------------------------------------------------------------------ 请求工具

    /**
     * 把回调式 [TdLibClient.send] 包成挂起函数。
     * 按 TdLibClient 的约定，出错时 onResult 收到的是 TdApi.Error（调用方用 is 检查）；
     * 30 秒等不到回包按 null 处理（Client 被 close 等情况不会一直挂起）。
     */
    private suspend fun <T : TdApi.Object> sendAwait(
        request: TdApi.Function<T>,
    ): TdApi.Object? =
        withTimeoutOrNull(30_000) {
            suspendCancellableCoroutine { cont ->
                client.send(request) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
        }
}
