package com.chan.telepilot.tdlib

import android.util.Log
import com.chan.telepilot.data.ActiveSessionInfo
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactItem
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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

    companion object {
        /** 首屏/每页拉取的目标条数（GetChatHistory 的 limit 上限是 100）。 */
        private const val HISTORY_PAGE_SIZE = 50
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val stateMutex = Mutex()

    private val _chats = MutableStateFlow<List<ChatItem>>(emptyList())
    val chats: StateFlow<List<ChatItem>> = _chats.asStateFlow()

    private val _failedIds = MutableStateFlow<Set<Long>>(emptySet())
    val failedIds: StateFlow<Set<Long>> = _failedIds.asStateFlow()

    /** 各对话在线人数（chatId -> onlineMemberCount），UpdateChatOnlineMemberCount 更新。 */
    private val _onlineMemberCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val onlineMemberCounts: StateFlow<Map<Long, Int>> = _onlineMemberCounts.asStateFlow()

    /** 正在向上分页加载旧消息的对话 id 集合（ChatScreen 的上滑守卫用）。 */
    private val _loadingMoreIds = MutableStateFlow<Set<Long>>(emptySet())
    val loadingMoreIds: StateFlow<Set<Long>> = _loadingMoreIds.asStateFlow()

    /**
     * 各对话已读到的最后一条发出消息 id（chatId -> lastReadOutboxMessageId，
     * 0.2.2 气泡内已读双勾用）。来源：打开对话时 GetChat 取一次初值，
     * 之后 UpdateChatReadOutbox 实时更新；值只增不减（取 max）。
     */
    private val _readOutboxIds = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val readOutboxIds: StateFlow<Map<Long, Long>> = _readOutboxIds.asStateFlow()

    /**
     * 聊天文件夹列表（0.2.5，ChatFolderInfo）。
     * 注意：TDLib 1.8.71 没有 GetChatFolders 这类拉列表的函数（javap 核过，
     * 只有 GetChatFolder(id) 查单个），文件夹列表只能靠 TDLib 主动推的
     * UpdateChatFolders（登录就绪后自动推，建/改/删文件夹后也推）。
     * 首页文件夹 chips 与文件夹页都读这份流。
     */
    private val _folders = MutableStateFlow<List<TdApi.ChatFolderInfo>>(emptyList())
    val folders: StateFlow<List<TdApi.ChatFolderInfo>> = _folders.asStateFlow()

    /** 打开对话时取该对话的已读水位（GetChat.lastReadOutboxMessageId）。 */
    fun loadReadState(chatId: Long) {
        val targetId = chatId
        scope.launch {
            val chat = fetchChat(targetId) ?: return@launch
            val readId = chat.lastReadOutboxMessageId
            if (readId != 0L) {
                stateMutex.withLock {
                    val current = _readOutboxIds.value[targetId] ?: 0L
                    if (readId > current) {
                        _readOutboxIds.value = _readOutboxIds.value + (targetId to readId)
                    }
                }
            }
        }
    }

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
    /** (chatId, messageId) -> 单条消息（getMessage 补查引用/置顶原消息的缓存）。 */
    private val repliedMessageCache = ConcurrentHashMap<Pair<Long, Long>, ChatMessage>()
    /** userId -> 是不是机器人（GetUser.type 是 UserTypeBot），只查一次。 */
    private val userIsBotCache = ConcurrentHashMap<Long, Boolean>()
    /** GetContacts 的 userId 集合，只加载一次并缓存；失败缓存空集（isContact 全 false）。 */
    @Volatile
    private var contactIdsCache: Set<Long>? = null
    private val contactIdsMutex = Mutex()
    /** 已确认到头的对话（上次分页返回不足一页），不再重复拉。 */
    private val exhaustedHistoryIds = ConcurrentHashMap.newKeySet<Long>()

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

    /**
     * 拉对话列表（0.2.5：chatList 参数化，默认主列表；传 ChatListFolder(id)
     * 就是该文件夹的对话，首页文件夹 chips 用）。
     * 注意：这里只换列表来源，消息历史加载逻辑一字不动。
     * 参数名叫 list 不叫 chatList——apply 里同名会把赋值打到 val 参数上
     * （0.2.4/0.2.5 的老坑：receiver 字段与参数同名时 LHS 解析到参数）。
     */
    fun loadChats(list: TdApi.ChatList = TdApi.ChatListMain()) {
        val targetList = list
        scope.launch {
            val result = sendAwait(
                TdApi.GetChats().apply {
                    chatList = targetList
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
            // toChatItem 是挂起函数（私聊要查 GetUser 判 Bot、查 GetContacts 判联系人），
            // 不能在 stateMutex 里等网络；先在锁外并行算好，再一次性写状态。
            val items = coroutineScope {
                fetched.map { chat -> async { toChatItem(chat) } }.awaitAll()
            }
            stateMutex.withLock {
                fetched.forEach { chatCache[it.id] = it }
                _chats.value = items.sortedForList()
            }
        }
    }

    private suspend fun fetchChat(id: Long): TdApi.Chat? {
        val result = sendAwait(TdApi.GetChat().apply { chatId = id })
        return result as? TdApi.Chat
    }

    /**
     * ChatItem.type / isContact 由 UI 子代理在 Models.kt 末尾追加（带默认值），这里直接用。
     * 私聊要查一次 GetUser 才能分 Bot/Private（结果进 userIsBotCache，只查一次）；
     * isContact 拿缓存的 GetContacts 集合比对（失败则全 false，不阻塞列表）。
     */
    private suspend fun toChatItem(chat: TdApi.Chat): ChatItem {
        val last = chat.lastMessage
        val lastText = when {
            last == null -> ""
            else -> contentPreview(last.content)
        }
        val type = when (val chatType = chat.type) {
            is TdApi.ChatTypePrivate ->
                if (isBotUser(chatType.userId)) ChatType.Bot else ChatType.Private
            is TdApi.ChatTypeBasicGroup -> ChatType.Group
            is TdApi.ChatTypeSupergroup ->
                if (chatType.isChannel) ChatType.Channel else ChatType.Group
            is TdApi.ChatTypeSecret -> ChatType.Secret
            else -> ChatType.Unknown
        }
        val peerUserId = when (val chatType = chat.type) {
            is TdApi.ChatTypePrivate -> chatType.userId
            is TdApi.ChatTypeSecret -> chatType.userId
            else -> 0L
        }
        // 群组没有 peerUserId，短路不调 contactIds()。
        val isContact = peerUserId != 0L && peerUserId in contactIds()
        return ChatItem(
            id = chat.id,
            title = chat.title ?: "",
            lastMessageText = lastText,
            lastMessageTime = last?.date?.toLong() ?: 0L,
            unreadCount = chat.unreadCount,
            avatarFileId = chat.photo?.small?.id ?: 0,
            isChannel = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true,
            type = type,
            isContact = isContact,
        )
    }

    private fun List<ChatItem>.sortedForList(): List<ChatItem> =
        sortedWith(compareByDescending<ChatItem> { it.lastMessageTime }.thenByDescending { it.id })

    private suspend fun upsertChat(chat: TdApi.Chat) {
        // toChatItem 可能发网络请求（判 Bot/联系人），先在锁外算好。
        val item = toChatItem(chat)
        stateMutex.withLock {
            chatCache[chat.id] = chat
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

    // ------------------------------------------------------------ 联系人与开聊（聊天列表 UI 用）

    /**
     * 打开/创建与某用户的私聊，返回 chatId；失败返回 null。
     * force=false：走网络请求建聊，拿到的 Chat 信息是准的（force=true 时除类型/标题/
     * 头像外都可能不准，见 TDLib 文档）。成功后顺手把对话写进列表。
     */
    suspend fun openPrivateChat(userId: Long): Long? {
        val targetUserId = userId
        val result = sendAwait(
            TdApi.CreatePrivateChat().apply {
                this.userId = targetUserId
                force = false
            },
        )
        val chat = result as? TdApi.Chat
        if (chat == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "openPrivateChat userId=$targetUserId failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return null
        }
        upsertChat(chat)
        return chat.id
    }

    /**
     * 联系人列表：GetContacts 拿 userId 列表，逐个 GetUser 取名字/电话/头像/isBot，
     * 按名字排序。单个 GetUser 失败跳过该人；GetContacts 失败返回空列表。
     */
    suspend fun loadContacts(): List<ContactItem> {
        val ids = contactIds()
        if (ids.isEmpty()) return emptyList()
        val items = coroutineScope {
            ids.map { contactId ->
                async {
                    val targetId = contactId
                    val result = sendAwait(TdApi.GetUser().apply { this.userId = targetId })
                    (result as? TdApi.User)?.let { toContactItem(it) }
                }
            }.awaitAll().filterNotNull()
        }
        return items.sortedBy { it.name }
    }

    /** 自己：GetMe 取 User，失败返回 null。 */
    suspend fun loadMe(): ContactItem? {
        val result = sendAwait(TdApi.GetMe())
        val user = result as? TdApi.User
        if (user == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "loadMe failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return null
        }
        return toContactItem(user)
    }

    private fun toContactItem(user: TdApi.User): ContactItem {
        val name = listOf(user.firstName ?: "", user.lastName ?: "")
            .filter { it.isNotEmpty() }.joinToString(" ")
            .ifEmpty { user.phoneNumber ?: "" }
        return ContactItem(
            userId = user.id,
            name = name,
            phone = user.phoneNumber ?: "",
            avatarFileId = user.profilePhoto?.small?.id ?: 0,
            isBot = user.type is TdApi.UserTypeBot,
            // TDLib 1.8.71 的 Usernames 没有 activeUsername 字段（只有
            // activeUsernames 数组）：取第一个在用的用户名。
            username = user.usernames?.activeUsernames?.firstOrNull() ?: "",
        )
    }

    /**
     * 个人简介（0.2.2 设置页账号头用）：GetUserFullInfo 的 bio（FormattedText，
     * 可空；失败/无简介返回空串）。只取文本，格式标签丢掉。
     */
    suspend fun loadUserBio(userId: Long): String {
        val targetUserId = userId
        val result = sendAwait(TdApi.GetUserFullInfo().apply { this.userId = targetUserId })
        val fullInfo = result as? TdApi.UserFullInfo
        if (fullInfo == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "loadUserBio userId=$targetUserId failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return ""
        }
        return fullInfo.bio?.text ?: ""
    }

    /** 该用户是不是机器人（User.type 是 UserTypeBot），只查一次，结果缓存。 */
    private suspend fun isBotUser(userId: Long): Boolean {
        val targetUserId = userId
        userIsBotCache[targetUserId]?.let { return it }
        val result = sendAwait(TdApi.GetUser().apply { this.userId = targetUserId })
        val user = result as? TdApi.User
        val isBot = user?.type is TdApi.UserTypeBot
        if (user != null) userIsBotCache[targetUserId] = isBot
        return isBot
    }

    /**
     * GetContacts 的 userId 集合，只加载一次并缓存。失败缓存空集——isContact 全按
     * false，不阻塞列表（本仓库实例生命周期内不再重拉）。
     */
    private suspend fun contactIds(): Set<Long> {
        contactIdsCache?.let { return it }
        return contactIdsMutex.withLock {
            contactIdsCache?.let { return@withLock it }
            val result = sendAwait(TdApi.GetContacts())
            val users = result as? TdApi.Users
            if (users == null) {
                val error = result as? TdApi.Error
                Log.d(
                    "ChatRepository",
                    "contactIds: GetContacts failed: " +
                        (error?.let { "Error code=${it.code} message=${it.message}" }
                            ?: "timeout/no response") +
                        ", isContact all false",
                )
            }
            val ids = users?.userIds?.toSet() ?: emptySet()
            contactIdsCache = ids
            ids
        }
    }

    // ------------------------------------------------------------ 设备与存储（0.2.2 设置页用）

    /**
     * 已登录会话列表（设备页用）：GetActiveSessions，按 TDLib 返回顺序展示
     * （当前会话在最前）。失败返回空列表。
     */
    suspend fun loadActiveSessions(): List<ActiveSessionInfo> {
        val result = sendAwait(TdApi.GetActiveSessions())
        val sessions = result as? TdApi.Sessions
        if (sessions == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "loadActiveSessions failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return emptyList()
        }
        return sessions.sessions?.map { session ->
            ActiveSessionInfo(
                id = session.id,
                deviceModel = session.deviceModel ?: "",
                applicationName = session.applicationName ?: "",
                platform = session.platform ?: "",
                ipAddress = session.ipAddress ?: "",
                location = session.location ?: "",
                logInDate = session.logInDate.toLong(),
                lastActiveDate = session.lastActiveDate.toLong(),
                isCurrent = session.isCurrent,
            )
        } ?: emptyList()
    }

    /** 终止一个会话（不能是当前会话，UI 层挡掉）；成功返回 true。 */
    suspend fun terminateSession(sessionId: Long): Boolean {
        val targetSessionId = sessionId
        val result = sendAwait(
            TdApi.TerminateSession().apply { this.sessionId = targetSessionId },
        )
        return result is TdApi.Ok
    }

    /** 终止除当前会话外的所有会话；成功返回 true。 */
    suspend fun terminateAllOtherSessions(): Boolean {
        val result = sendAwait(TdApi.TerminateAllOtherSessions())
        return result is TdApi.Ok
    }

    /**
     * 缓存统计（数据与存储页用）：GetStorageStatistics(chatLimit=100)，
     * 返回总大小/文件数/按对话拆分。失败返回 null。
     */
    suspend fun loadStorageStatistics(): TdApi.StorageStatistics? {
        val result = sendAwait(TdApi.GetStorageStatistics().apply { chatLimit = 100 })
        val stats = result as? TdApi.StorageStatistics
        if (stats == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "loadStorageStatistics failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
        }
        return stats
    }

    /**
     * 清理缓存（数据与存储页用）：OptimizeStorage(size=0，删到 0 字节为止，
     * immunityDelay=0，新文件也不豁免；fileTypes 为空走默认——缩略图/头像/
     * 贴纸/壁纸不删，秘密聊天缩略图删不掉）。
     * returnDeletedFileStatistics=true 时返回的是被删文件的统计，
     * 成功返回（删掉的字节数，删掉的文件数），失败返回 null。
     */
    suspend fun clearCache(): Pair<Long, Int>? {
        val result = sendAwait(
            TdApi.OptimizeStorage().apply {
                size = 0
                ttl = -1
                count = -1
                immunityDelay = 0
                fileTypes = null
                chatIds = null
                excludeChatIds = null
                returnDeletedFileStatistics = true
                chatLimit = 0
            },
        )
        val stats = result as? TdApi.StorageStatistics
        if (stats == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "clearCache failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return null
        }
        return stats.size to stats.count
    }

    /** 对话标题（存储页按 chatId 查分聊缓存的归属名；缓存里没有返回空串）。 */
    fun chatTitle(chatId: Long): String = chatCache[chatId]?.title ?: ""

    // ------------------------------------------------------------ 对话页顶栏 / 置顶 / 引用（0.2.4）

    /** 告诉 TDLib 该对话正在屏幕上（官方客户端打开对话即调）：触发 UpdateChatOnlineMemberCount 等。 */
    fun openChat(chatId: Long) {
        val targetId = chatId
        client.send(TdApi.OpenChat().apply { this.chatId = targetId }) { }
    }

    /** 离开对话时调（fire-and-forget，不等结果，界面销毁时也能发出去）。 */
    fun closeChat(chatId: Long) {
        val targetId = chatId
        client.send(TdApi.CloseChat().apply { this.chatId = targetId }) { }
    }

    /** 取该对话的 ChatItem（标题/头像/type/isChannel，顶栏用）；失败返回 null。 */
    suspend fun chatItem(chatId: Long): ChatItem? {
        val chat = fetchChat(chatId) ?: return null
        return toChatItem(chat)
    }

    /**
     * 群成员数：超大群组/频道走 GetSupergroupFullInfo.memberCount；
     * 普通群组走 GetBasicGroupFullInfo.members.size；其他返回 0。
     */
    suspend fun loadGroupMemberCount(chatId: Long): Int {
        val targetId = chatId
        val chat = fetchChat(targetId) ?: return 0
        return when (val type = chat.type) {
            is TdApi.ChatTypeSupergroup -> {
                // 注意：apply 里 RHS 与 receiver 字段同名会自赋值，必须改名。
                val targetSupergroupId = type.supergroupId
                val result = sendAwait(
                    TdApi.GetSupergroupFullInfo().apply {
                        this.supergroupId = targetSupergroupId
                    },
                )
                (result as? TdApi.SupergroupFullInfo)?.memberCount ?: 0
            }
            is TdApi.ChatTypeBasicGroup -> {
                val targetBasicGroupId = type.basicGroupId
                val result = sendAwait(
                    TdApi.GetBasicGroupFullInfo().apply {
                        this.basicGroupId = targetBasicGroupId
                    },
                )
                (result as? TdApi.BasicGroupFullInfo)?.members?.size ?: 0
            }
            else -> 0
        }
    }

    /** 最新一条置顶消息；没有置顶（404）或失败返回 null。 */
    suspend fun loadPinnedMessage(chatId: Long): ChatMessage? {
        val targetId = chatId
        val result = sendAwait(TdApi.GetChatPinnedMessage().apply { this.chatId = targetId })
        val message = result as? TdApi.Message ?: return null
        return toChatMessage(message)
    }

    /** 按 id 取单条消息（引用块、置顶跳转后补查用）；取不到返回 null，结果缓存。 */
    suspend fun getMessage(chatId: Long, messageId: Long): ChatMessage? {
        val key = chatId to messageId
        repliedMessageCache[key]?.let { return it }
        val targetChatId = chatId
        val targetMessageId = messageId
        val result = sendAwait(
            TdApi.GetMessage().apply {
                this.chatId = targetChatId
                this.messageId = targetMessageId
            },
        )
        val message = result as? TdApi.Message ?: return null
        val mapped = toChatMessage(message)
        repliedMessageCache[key] = mapped
        return mapped
    }

    // ------------------------------------------------------------------ 消息流

    fun messagesFor(chatId: Long): StateFlow<List<ChatMessage>> =
        messageFlows.getOrPut(chatId) { MutableStateFlow(emptyList()) }

    /**
     * 拉首屏历史（0.2.4 重写，根因见下）。
     *
     * 根因（0.2.3 实测 + 官方文档）：TDLib 文档明言 getChatHistory 回的条数由它定，
     * “can be smaller than the specified limit”，且“even if the end of the message
     * history has not been reached”——要 50 条只回 1 条是合法行为（刚升级完、
     * TDLib 还在同步时尤其容易出现）。0.2.1 的修法只修了“合并不替换”，
     * 却把“首个非空页即成功”当成结束条件：一页只回 1 条就直接 return，
     * 首屏永远只有最新那 1 条；随后 loadMoreHistory 又被“不足一页即到头”
     * 的旧规则堵死（见 loadMoreHistory）。0.2.3 的 CloudCone 群截图正是这样：
     * 流里只有最新一条 02:49 的消息，下面全空。
     *
     * 新规则：循环拉页，直到流里攒满 50 条，或某页连续两次都没带来新消息
     * （中间隔 1.5s 再拉同一锚点确认——同步中的 0 新可能是暂时的），
     * 才停。报错/超时连续 3 次才放弃。正常情况（本地库已热）第一页就是 50 条，
     * 循环只跑一轮，不多花请求。
     */
    fun loadHistory(chatId: Long) {
        val targetId = chatId
        scope.launch {
            var fromId = 0L
            var consecutiveEmptyPages = 0
            var consecutiveErrors = 0
            while (true) {
                val currentSize = messageFlows[targetId]?.value?.size ?: 0
                if (currentSize >= HISTORY_PAGE_SIZE) return@launch
                val result = sendAwait(
                    TdApi.GetChatHistory().apply {
                        this.chatId = targetId
                        fromMessageId = fromId
                        offset = 0
                        limit = HISTORY_PAGE_SIZE
                        onlyLocal = false
                    },
                )
                val history = result as? TdApi.Messages
                if (history == null) {
                    val error = result as? TdApi.Error
                    consecutiveErrors++
                    Log.d(
                        "ChatRepository",
                        "loadHistory chatId=$targetId fromId=$fromId error#$consecutiveErrors: " +
                            (error?.let { "Error code=${it.code} message=${it.message}" }
                                ?: "timeout/no response"),
                    )
                    if (consecutiveErrors >= 3) {
                        Log.d(
                            "ChatRepository",
                            "loadHistory chatId=$targetId: giving up after 3 errors",
                        )
                        return@launch
                    }
                    delay(1_000L * consecutiveErrors)
                    continue
                }
                consecutiveErrors = 0
                // TDLib 返回倒序（最新在前），展示用正序（id 升序）。
                val mapped = history.messages
                    ?.mapNotNull { toChatMessage(it) }
                    ?.sortedBy { it.id }
                    ?: emptyList()
                val before = messageFlows[targetId]?.value?.size ?: 0
                mergeHistory(targetId, mapped)
                val after = messageFlows[targetId]?.value?.size ?: 0
                val newCount = after - before
                Log.d(
                    "ChatRepository",
                    "loadHistory chatId=$targetId fromId=$fromId got=${mapped.size} " +
                        "totalCount=${history.totalCount} new=$newCount flow=$after",
                )
                if (newCount == 0) {
                    // 这一页没带来新消息：真到头，或同步未完成。等 1.5s 再拉一次
                    // 同一锚点确认；两次都 0 新才停——不在这里写死到头标记。
                    consecutiveEmptyPages++
                    if (consecutiveEmptyPages >= 2) return@launch
                    delay(1_500L)
                    continue
                }
                consecutiveEmptyPages = 0
                // 下一页锚点 = 当前最老一条；offset=0 含锚点本身，mergeHistory 按 id 去重。
                fromId = messageFlows[targetId]?.value?.minOfOrNull { it.id } ?: return@launch
            }
        }
    }

    /**
     * 向上翻页：以最老一条消息的 id 作 fromMessageId、offset=0、limit=50 再取一页。
     * 按 TDLib 文档 offset=0 表示“从 fromMessageId 这条消息本身开始取”（含锚点），
     * 所以锚点会重复出现一次，mergeHistory 按 id 去重兜住；即使另一种理解
     * （锚点不含）也一样去重合并，不丢不重。
     * 同对话的重复调用由 _loadingMoreIds 挡掉。
     *
     * 0.2.4 修正到头判定（0.2.3 的 bug）：旧规则“本页不足 50 条即到头”违反
     * TDLib 文档——短页也可能是同步未完成（要 50 只回 1 条是合法的），
     * 一页短就把对话永久标记 exhausted，之后再也不拉，首屏卡在 1 条消息上。
     * 新规则：只有连续两次拉到 0 条新消息（中间隔 1.5s 再确认一次）才算到头；
     * 短页（1–49 条新消息）不标记，下次上滑继续拉；报错/超时不标记，
     * 下次上滑再试。
     */
    fun loadMoreHistory(chatId: Long) {
        val targetId = chatId
        if (targetId in exhaustedHistoryIds) return
        scope.launch {
            val alreadyLoading = stateMutex.withLock {
                if (targetId in _loadingMoreIds.value) {
                    true
                } else {
                    _loadingMoreIds.value = _loadingMoreIds.value + targetId
                    false
                }
            }
            if (alreadyLoading) return@launch
            try {
                var emptyStreak = 0
                while (true) {
                    val oldestId = stateMutex.withLock {
                        messageFlows[targetId]?.value?.minOfOrNull { it.id }
                    } ?: return@launch
                    val result = sendAwait(
                        TdApi.GetChatHistory().apply {
                            this.chatId = targetId
                            fromMessageId = oldestId
                            offset = 0
                            limit = HISTORY_PAGE_SIZE
                            onlyLocal = false
                        },
                    )
                    val history = result as? TdApi.Messages
                    if (history == null) {
                        val error = result as? TdApi.Error
                        Log.d(
                            "ChatRepository",
                            "loadMoreHistory chatId=$targetId fromMessageId=$oldestId failed: " +
                                (error?.let { "Error code=${it.code} message=${it.message}" }
                                    ?: "timeout/no response") +
                                " (not marking exhausted)",
                        )
                        return@launch
                    }
                    val mapped = history.messages
                        ?.mapNotNull { toChatMessage(it) }
                        ?.sortedBy { it.id }
                        ?: emptyList()
                    val before = messageFlows[targetId]?.value?.size ?: 0
                    mergeHistory(targetId, mapped)
                    val after = messageFlows[targetId]?.value?.size ?: 0
                    val newCount = after - before
                    Log.d(
                        "ChatRepository",
                        "loadMoreHistory chatId=$targetId fromMessageId=$oldestId " +
                            "got=${mapped.size} totalCount=${history.totalCount} " +
                            "new=$newCount flow=$after",
                    )
                    if (newCount == 0) {
                        emptyStreak++
                        if (emptyStreak >= 2) {
                            exhaustedHistoryIds.add(targetId)
                            Log.d(
                                "ChatRepository",
                                "loadMoreHistory chatId=$targetId: marked exhausted " +
                                    "(0 new messages twice)",
                            )
                            return@launch
                        }
                        delay(1_500L)
                        continue
                    }
                    // 拉到新消息就停，等用户再上滑；短页不标记到头。
                    return@launch
                }
            } finally {
                stateMutex.withLock { _loadingMoreIds.value = _loadingMoreIds.value - targetId }
            }
        }
    }

    /** 该对话是不是已确认到头（ChatScreen 的置顶/引用跳转用，省得空转翻页）。 */
    fun isHistoryExhausted(chatId: Long): Boolean = chatId in exhaustedHistoryIds

    /** 历史页与流里已有的按 id 去重合并（新取到的同 id 覆盖旧映射），再按 id 升序。 */
    private suspend fun mergeHistory(chatId: Long, incoming: List<ChatMessage>) {
        val targetId = chatId
        stateMutex.withLock {
            val flow = messageFlows.getOrPut(targetId) { MutableStateFlow(emptyList()) }
            val byId = LinkedHashMap<Long, ChatMessage>(flow.value.size + incoming.size)
            flow.value.forEach { byId[it.id] = it }
            incoming.forEach { newMsg ->
                // 0.2.2 自动翻译缓存：分页重取会把同 id 消息换成新实例，旧实例上的
                // 翻译结果（message.translation）不能丢——新实例没译文时从旧实例带过来，
                // 同一条消息只翻一次。
                val old = byId[newMsg.id]
                byId[newMsg.id] = if (old != null && newMsg.translation == null &&
                    old.translation != null
                ) {
                    newMsg.copy(translation = old.translation)
                } else {
                    newMsg
                }
            }
            flow.value = byId.values.sortedBy { it.id }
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
        return downloadFileById(targetFileId)
    }

    /** 发送者头像：GetUser 取 profilePhoto.small.id，再走同一套下载等待。失败返回 null（画首字母）。 */
    suspend fun userAvatarFile(userId: Long): File? {
        val targetUserId = userId
        if (targetUserId == 0L) return null
        val result = sendAwait(TdApi.GetUser().apply { this.userId = targetUserId })
        val user = result as? TdApi.User ?: return null
        val fileId = user.profilePhoto?.small?.id ?: 0
        if (fileId == 0) return null
        return downloadFileById(fileId)
    }

    /** fileId -> 本地文件：缓存命中直接回，没有就 DownloadFile 下下来等 UpdateFile 完成（最多 30s）。 */
    private suspend fun downloadFileById(fileId: Int): File? {
        val targetFileId = fileId
        completedFilePaths[targetFileId]?.let { return File(it) }
        val result = sendAwait(
            TdApi.DownloadFile().apply {
                this.fileId = targetFileId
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
        // 0.2.4：引用回复（msg.replyTo 是 MessageReplyToMessage，带 chatId + messageId；
        // 1.8.26 起的新字段，旧的 reply_to_message_id 已删）、浏览数
        // （msg.interactionInfo.viewCount，私聊没有，天然为 0）。
        val replyTo = msg.replyTo as? TdApi.MessageReplyToMessage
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
            replyToChatId = replyTo?.chatId ?: 0L,
            replyToMessageId = replyTo?.messageId ?: 0L,
            viewCount = msg.interactionInfo?.viewCount ?: 0,
            senderUserId = (msg.senderId as? TdApi.MessageSenderUser)?.userId ?: 0L,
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
            is TdApi.UpdateChatReadOutbox -> {
                // 0.2.2：对方读了我的消息，已读水位前进，气泡内双勾变已读态。
                val targetId = update.chatId
                val readId = update.lastReadOutboxMessageId
                stateMutex.withLock {
                    val current = _readOutboxIds.value[targetId] ?: 0L
                    if (readId > current) {
                        _readOutboxIds.value = _readOutboxIds.value + (targetId to readId)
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
            is TdApi.UpdateChatOnlineMemberCount -> {
                // 0.2.4：群聊顶栏“X 人在线”用（TDLib 没有 getChatOnlineMemberCount
                // 这样的函数，在线数只靠这个更新推；打开对话后 OpenChat 会触发它）。
                val targetId = update.chatId
                val count = update.onlineMemberCount
                stateMutex.withLock {
                    _onlineMemberCounts.value = _onlineMemberCounts.value + (targetId to count)
                }
            }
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
            is TdApi.UpdateChatFolders -> {
                // 0.2.5：文件夹列表只靠这个更新推（1.8.71 没有 GetChatFolders）。
                _folders.value = update.chatFolders?.toList() ?: emptyList()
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

    // ------------------------------------------------------------ 聊天文件夹（0.2.5）

    /**
     * 建文件夹：名字必填；包含类型用 include* 五个开关（includedChatIds 先空，
     * 靠类型过滤；想把指定对话放进文件夹用 [addChatToFolder]）。
     * colorId 传 -1（禁用颜色）；icon 传 null（默认图标）。
     * 成功返回新建的 ChatFolderInfo，失败返回 null。
     */
    suspend fun createFolder(
        name: String,
        includeContacts: Boolean,
        includeNonContacts: Boolean,
        includeBots: Boolean,
        includeGroups: Boolean,
        includeChannels: Boolean,
    ): TdApi.ChatFolderInfo? {
        val folderName = TdApi.ChatFolderName().apply {
            text = TdApi.FormattedText().apply {
                this.text = name
                entities = arrayOf<TdApi.TextEntity>()
            }
            animateCustomEmoji = false
        }
        val folder = TdApi.ChatFolder().apply {
            this.name = folderName
            icon = null
            colorId = -1
            isShareable = false
            pinnedChatIds = longArrayOf()
            includedChatIds = longArrayOf()
            excludedChatIds = longArrayOf()
            excludeMuted = false
            excludeRead = false
            excludeArchived = false
            this.includeContacts = includeContacts
            this.includeNonContacts = includeNonContacts
            this.includeBots = includeBots
            this.includeGroups = includeGroups
            this.includeChannels = includeChannels
        }
        val result = sendAwait(TdApi.CreateChatFolder().apply { this.folder = folder })
        val info = result as? TdApi.ChatFolderInfo
        if (info == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "createFolder name=$name failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
        }
        return info
    }

    /** 删文件夹（leaveChatIds 传空：文件夹里的对话回到主列表，不退群/不删聊）。 */
    suspend fun deleteFolder(folderId: Int): Boolean {
        val targetFolderId = folderId
        val result = sendAwait(
            TdApi.DeleteChatFolder().apply {
                this.chatFolderId = targetFolderId
                leaveChatIds = longArrayOf()
            },
        )
        return result is TdApi.Ok
    }

    /** 查单个文件夹的完整定义（改 includedChatIds 前先取它）。失败返回 null。 */
    suspend fun getFolder(folderId: Int): TdApi.ChatFolder? {
        val targetFolderId = folderId
        val result = sendAwait(
            TdApi.GetChatFolder().apply { this.chatFolderId = targetFolderId },
        )
        return result as? TdApi.ChatFolder
    }

    /** 把指定对话放进文件夹（取现有定义 → includedChatIds 追加 → EditChatFolder）。 */
    suspend fun addChatToFolder(folderId: Int, chatId: Long): Boolean {
        val folder = getFolder(folderId) ?: return false
        if (chatId in folder.includedChatIds) return true
        val updated = folder.apply {
            includedChatIds = folder.includedChatIds + chatId
            excludedChatIds = folder.excludedChatIds.filter { it != chatId }.toLongArray()
        }
        return editFolder(folderId, updated)
    }

    /** 把指定对话移出文件夹（includedChatIds 删掉该 id → EditChatFolder）。 */
    suspend fun removeChatFromFolder(folderId: Int, chatId: Long): Boolean {
        val folder = getFolder(folderId) ?: return false
        if (chatId !in folder.includedChatIds) return true
        val updated = folder.apply {
            includedChatIds = folder.includedChatIds.filter { it != chatId }.toLongArray()
        }
        return editFolder(folderId, updated)
    }

    private suspend fun editFolder(folderId: Int, folder: TdApi.ChatFolder): Boolean {
        val targetFolderId = folderId
        val result = sendAwait(
            TdApi.EditChatFolder().apply {
                this.chatFolderId = targetFolderId
                this.folder = folder
            },
        )
        return result is TdApi.ChatFolderInfo
    }

    // ------------------------------------------------------------ 隐私与安全（0.2.5）

    /**
     * 最后上线时间可见性：GetUserPrivacySettingRules(UserPrivacySettingShowStatus)。
     * 返回 "all"（所有人）/ "contacts"（联系人）/ "nobody"（没人）/ "custom"
     * （规则混杂，页面上按“自定义”显示但不提供编辑入口）/ ""（取不到）。
     * 规则只看第一条 AllowAll / AllowContacts / RestrictAll。
     */
    suspend fun loadStatusVisibility(): String {
        val result = sendAwait(
            TdApi.GetUserPrivacySettingRules().apply {
                setting = TdApi.UserPrivacySettingShowStatus()
            },
        )
        val rules = result as? TdApi.UserPrivacySettingRules
        if (rules == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "loadStatusVisibility failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return ""
        }
        val first = rules.rules?.firstOrNull()
        return when (first) {
            is TdApi.UserPrivacySettingRuleAllowAll -> "all"
            is TdApi.UserPrivacySettingRuleAllowContacts -> "contacts"
            is TdApi.UserPrivacySettingRuleRestrictAll -> "nobody"
            else -> "custom"
        }
    }

    /** 设最后上线时间可见性：单条规则（AllowAll / AllowContacts / RestrictAll）。 */
    suspend fun setStatusVisibility(mode: String): Boolean {
        val rule: TdApi.UserPrivacySettingRule = when (mode) {
            "contacts" -> TdApi.UserPrivacySettingRuleAllowContacts()
            "nobody" -> TdApi.UserPrivacySettingRuleRestrictAll()
            else -> TdApi.UserPrivacySettingRuleAllowAll()
        }
        val result = sendAwait(
            TdApi.SetUserPrivacySettingRules().apply {
                setting = TdApi.UserPrivacySettingShowStatus()
                rules = TdApi.UserPrivacySettingRules().apply {
                    this.rules = arrayOf(rule)
                }
            },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 通知范围设置（0.2.5）

    /** 取某范围的通知设置（私聊/群组/频道）。失败返回 null，页面用本地偏好兜底。 */
    suspend fun scopeSettings(
        scope: TdApi.NotificationSettingsScope,
    ): TdApi.ScopeNotificationSettings? {
        val targetScope = scope
        val result = sendAwait(
            TdApi.GetScopeNotificationSettings().apply { this.scope = targetScope },
        )
        val settings = result as? TdApi.ScopeNotificationSettings
        if (settings == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "scopeSettings failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
        }
        return settings
    }

    /** 写某范围的通知设置。成功返回 true。 */
    suspend fun setScopeSettings(
        scope: TdApi.NotificationSettingsScope,
        settings: TdApi.ScopeNotificationSettings,
    ): Boolean {
        val targetScope = scope
        val targetSettings = settings
        val result = sendAwait(
            TdApi.SetScopeNotificationSettings().apply {
                this.scope = targetScope
                notificationSettings = targetSettings
            },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 改账号资料（0.2.5）

    /** 改名字（SetName，先名+后名）。成功返回 null，失败返回服务端错误文案。 */
    suspend fun setMyName(firstName: String, lastName: String): String? {
        val first = firstName
        val last = lastName
        val result = sendAwait(
            TdApi.SetName().apply {
                this.firstName = first
                this.lastName = last
            },
        )
        return (result as? TdApi.Error)?.message
    }

    /** 改用户名（SetUsername，不带 @；空串表示去掉用户名）。成功返回 null，失败返回错误文案。 */
    suspend fun setMyUsername(username: String): String? {
        val name = username
        val result = sendAwait(
            TdApi.SetUsername().apply { this.username = name },
        )
        return (result as? TdApi.Error)?.message
    }

    /** 改简介（SetBio）。成功返回 null，失败返回错误文案。 */
    suspend fun setMyBio(bio: String): String? {
        val text = bio
        val result = sendAwait(
            TdApi.SetBio().apply { this.bio = text },
        )
        return (result as? TdApi.Error)?.message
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
