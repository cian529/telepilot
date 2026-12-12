package com.chan.telepilot.tdlib

import android.util.Log
import com.chan.telepilot.data.ActiveSessionInfo
import com.chan.telepilot.data.BlockedSender
import com.chan.telepilot.data.BusinessInfoData
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactData
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.LocationData
import com.chan.telepilot.data.PollData
import com.chan.telepilot.data.PollOptionData
import com.chan.telepilot.data.InlineKeyboardButtonData
import com.chan.telepilot.data.LinkPreviewData
import com.chan.telepilot.data.MessageReactionData
import com.chan.telepilot.data.MyAccentInfo
import com.chan.telepilot.data.NetworkUsageData
import com.chan.telepilot.data.PasswordStateInfo
import com.chan.telepilot.data.PersonalChatOption
import com.chan.telepilot.data.ProxyItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.data.StickerSetItem
import com.chan.telepilot.data.StoryItem
import com.chan.telepilot.diagnostics.CrashLogger
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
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
class ChatRepository(
    private val client: TdLibClient,
    private val settings: SettingsStore? = null,
) {

    companion object {
        /** 首屏/每页拉取的目标条数（GetChatHistory 的 limit 上限是 100）。 */
        private const val HISTORY_PAGE_SIZE = 50
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // 0.2.30：标读专用域——close() 不取消它。标读（入口/拉到底/离开时）必须活过
    // 对话页销毁：用户回主页瞬间 ChatScreen 销毁、close() 取消 scope，正在途的
    // ViewMessages 会被静默取消（sendAwait 是 suspendCancellableCoroutine，
    // 取消即丢、无重试无日志），服务端水位钉在旧值，第二次进来又落回旧分割线。
    // markScope 只跑短命的标读任务，跑完即走，不常驻；随仓库实例一起回收。
    private val markScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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
    // 0.2.25：首载进行中标记——ChatScreen 的初次滚动要等首载稳了（窗口盖住未读分割线）
    // 再滚，拿这个信号区分“还在循环取页”和“首载停了”。
    private val _loadingHistoryIds = MutableStateFlow<Set<Long>>(emptySet())
    val loadingHistoryIds: StateFlow<Set<Long>> = _loadingHistoryIds.asStateFlow()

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

    /**
     * 0.2.8：主列表在文件夹顺序里的位置 + 文件夹标签是否启用
     * （UpdateChatFolders 推，文件夹排序与“显示文件夹标签”行用）。
     */
    private val _foldersMainPosition = MutableStateFlow(0)
    val foldersMainPosition: StateFlow<Int> = _foldersMainPosition.asStateFlow()

    private val _foldersTagsEnabled = MutableStateFlow(false)
    val foldersTagsEnabled: StateFlow<Boolean> = _foldersTagsEnabled.asStateFlow()

    /**
     * 0.2.8：回应通知设置（TDLib 无 getter，只能靠 UpdateReactionNotificationSettings
     * 推；null 表示还没收到过，页面用本地偏好兜底）。
     */
    private val _reactionNotificationSettings =
        MutableStateFlow<TdApi.ReactionNotificationSettings?>(null)
    val reactionNotificationSettings: StateFlow<TdApi.ReactionNotificationSettings?> =
        _reactionNotificationSettings.asStateFlow()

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

    /**
     * 0.2.14：未读分割线用的收件水位（GetChat.lastReadInboxMessageId）。
     * 挂起函数——对话页打开时先 await 它再 markChatRead，否则 mark 完
     * 服务端水位就变最新，未读分割线没处放了。有未读才返回水位 id，
     * 没未读返回 0（不显示分割线）。字段名 javap 核过 TdApi.Chat（1.8.71 有）。
     */
    suspend fun loadUnreadDividerId(chatId: Long): Long {
        val chat = fetchChat(chatId) ?: return 0L
        if (chat.unreadCount <= 0) return 0L
        return chat.lastReadInboxMessageId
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
    /**
     * 0.2.42：“?”占位聊天的根因——userId -> GetUser 拿到的完整 User，只查一次
     * （失败不缓存，下次再试）。用来判对方是不是已删号（UserTypeDeleted）与
     * 标题为空时补对方真名；isBotUser 也改走它，一个 peer 只发一次 GetUser。
     */
    private val peerUserCache = ConcurrentHashMap<Long, TdApi.User>()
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

    // ------------------------------------------------------------ 隐私可见性缓存（0.2.15）
    /** 隐私可见性内存缓存：key = TDLib setting 类名，value = all / contacts / nobody / custom。 */
    private val privacyCache = ConcurrentHashMap<String, String>()

    init {
        // 启动时把上次持久化的已知值读进内存（按账号），进隐私页先显示它。
        settings?.getPrivacyCache(client.accountId)?.let { privacyCache.putAll(it) }
    }

    private fun privacyCacheKey(setting: TdApi.UserPrivacySetting): String =
        setting::class.simpleName ?: "?"

    /** 缓存快照（key = setting 类名），供隐私页进页先显示。 */
    fun privacyCacheSnapshot(): Map<String, String> = privacyCache.toMap()

    /** 保存成功 / 读到新值后立刻更新缓存（内存 + 按账号持久化）。空值不写。 */
    fun updatePrivacyCache(setting: TdApi.UserPrivacySetting, mode: String) {
        if (mode.isEmpty()) return
        privacyCache[privacyCacheKey(setting)] = mode
        val store = settings ?: return
        try {
            store.setPrivacyCache(client.accountId, privacyCache.toMap())
        } catch (_: Exception) {
            // 缓存持久化失败不影响主流程。
        }
    }

    private val updatesJob: Job = scope.launch {
        // 0.2.15：单条更新抛异常不能悄悄杀掉整个收集器（SupervisorJob 下只死
        // 这一个协程，更新流断了界面再也不刷新），也不能带崩 App——逐条接住记日志。
        // 0.2.16：CancellationException 是正常取消（界面销毁/退出登录），不是
        // 故障——必须原样再抛（否则取消被吞、协程停不掉），也不记进诊断日志
        // （16:34:56 那条“updates collect died: JobCancellationException”就是
        // 取消噪音，害用户以为又出问题了）。
        try {
            client.updates.collect { update ->
                try {
                    onUpdate(update)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.d("ChatRepository", "onUpdate threw: $e")
                    CrashLogger.log("updates onUpdate threw: ${e::class.simpleName}: ${e.message}")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("ChatRepository", "updates collect died: $e")
            CrashLogger.log("updates collect died: ${e::class.simpleName}: ${e.message}")
        }
    }

    /** 界面销毁时调：停掉更新订阅与内部协程（两个 Screen 都用 DisposableEffect 调它）。 */
    fun close() {
        updatesJob.cancel()
        scope.cancel()
        // 注意：markScope 故意不取消（见上面注释）——回主页后标读还要跑完。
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
        // 0.2.42：“?”占位聊天——对方已删号时服务端给的 chat.title 是空串
        // （已删号的 User 没有名/姓/头像），列表只剩绿色“?”头像 + 空名字。
        // 判删号：peer 的 User.type 是 UserTypeDeleted（javap 核过，1.8.71
        // 有这个类）；同时标题为空时拿对方真名补（服务端标题未同步的兜底，
        // 删号的拿不到名字，标题仍为空，UI 用 displayTitle 显示“已删除账号”）。
        val peerUser = if (peerUserId != 0L) getPeerUser(peerUserId) else null
        val isDeletedAccount = peerUser?.type is TdApi.UserTypeDeleted
        val peerName = peerUser?.let {
            listOf(it.firstName, it.lastName).filter { name -> name.isNotEmpty() }
                .joinToString(" ").ifEmpty { it.phoneNumber ?: "" }
        } ?: ""
        val title = chat.title?.takeIf { it.isNotEmpty() } ?: peerName
        // 0.2.8：置顶/静音/归档/草稿——positions 里找当前列表的位置；
        // 草稿是 DraftMessageContentText 的文本。
        val mainPosition = chat.positions?.firstOrNull {
            it.list is TdApi.ChatListMain
        }
        val archivePosition = chat.positions?.firstOrNull {
            it.list is TdApi.ChatListArchive
        }
        val draftText = (chat.draftMessage?.content as? TdApi.DraftMessageContentText)
            ?.text?.text ?: ""
        return ChatItem(
            id = chat.id,
            title = title,
            lastMessageText = lastText,
            lastMessageTime = last?.date?.toLong() ?: 0L,
            unreadCount = chat.unreadCount,
            avatarFileId = chat.photo?.small?.id ?: 0,
            isChannel = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true,
            type = type,
            isContact = isContact,
            isPinned = mainPosition?.isPinned == true,
            isMuted = (chat.notificationSettings?.muteFor ?: 0) > 0,
            isArchived = archivePosition != null,
            draftText = draftText,
            isDeletedAccount = isDeletedAccount,
            // 0.2.67：统一收件箱——行归属账号（client.accountId 就是
            // TdLibAccount.id），合并列表与跨号打开都靠它。
            accountId = client.accountId,
        )
    }

    private fun List<ChatItem>.sortedForList(): List<ChatItem> =
        // 0.2.8：置顶优先（官方同款），再按最后消息时间、id。
        sortedWith(
            compareByDescending<ChatItem> { it.isPinned }
                .thenByDescending { it.lastMessageTime }
                .thenByDescending { it.id },
        )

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
     * 新建普通群组（0.2.11，TDLib 1.8.71 CreateNewBasicGroupChat，AAR + javap 核对过）：
     * 成功返回 chatId（失败 null）。失败打日志（错误码 + 服务端原话），界面只 Toast
     * “创建群组失败”。建完的群组本身不升级超级群组（官方也是先建普通群组再升级）。
     */
    suspend fun createBasicGroup(userIds: LongArray, title: String): Long? {
        val result = sendAwait(
            TdApi.CreateNewBasicGroupChat().apply {
                this.userIds = userIds
                this.title = title
                this.messageAutoDeleteTime = 0
            },
        )
        val created = result as? TdApi.CreatedBasicGroupChat
        if (created == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "createBasicGroup failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return null
        }
        return created.chatId
    }

    /**
     * 新建频道（0.2.39，TDLib 1.8.71 CreateNewSupergroupChat，AAR + javap 核对过）：
     * isChannel=true、isForum=false、location=null、messageAutoDeleteTime=0、
     * forImport=false，建私密频道（不设公开用户名）。注意：1.8.71 里
     * CreateNewSupergroupChat 直接返回 TdApi.Chat（没有 CreatedSupergroupChat
     * 这个类）。成功返回 chatId（失败 null），失败打日志。
     */
    suspend fun createChannel(title: String, description: String): Long? {
        val result = sendAwait(
            TdApi.CreateNewSupergroupChat().apply {
                this.title = title
                this.isForum = false
                this.isChannel = true
                this.description = description
                this.location = null
                this.messageAutoDeleteTime = 0
                this.forImport = false
            },
        )
        val chat = result as? TdApi.Chat
        if (chat == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "createChannel failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return null
        }
        return chat.id
    }

    /**
     * 导入新联系人（0.2.39，TDLib 1.8.71 ImportContacts，AAR + javap 核对过）：
     * 注意入参是 ImportedContact（phoneNumber/firstName/lastName/note），不是
     * Contact；返回 ImportedContacts.userIds。成功返回导入的 userId（失败 null），
     * 并清 contactIds 缓存（GetContacts 只拉一次、失败还缓存空集，不清下次进
     * 联系人列表还是旧的）。失败打日志。
     */
    suspend fun importContact(phoneNumber: String, firstName: String, lastName: String): Long? {
        val result = sendAwait(
            TdApi.ImportContacts().apply {
                contacts = arrayOf(
                    TdApi.ImportedContact().apply {
                        this.phoneNumber = phoneNumber
                        this.firstName = firstName
                        this.lastName = lastName
                        this.note = null
                    },
                )
            },
        )
        val imported = result as? TdApi.ImportedContacts
        if (imported == null) {
            val error = result as? TdApi.Error
            Log.d(
                "ChatRepository",
                "importContact failed: " +
                    (error?.let { "Error code=${it.code} message=${it.message}" }
                        ?: "timeout/no response"),
            )
            return null
        }
        val userId = imported.userIds?.firstOrNull() ?: 0L
        if (userId == 0L) {
            Log.d("ChatRepository", "importContact: empty userIds")
            return null
        }
        invalidateContactIdsCache()
        return userId
    }

    /** 导入联系人成功后清掉 contactIds 缓存，下次重拉 GetContacts。 */
    suspend fun invalidateContactIdsCache() {
        contactIdsMutex.withLock { contactIdsCache = null }
    }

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
    /**
     * 0.2.42：取 peer 的完整 User（缓存优先，失败不缓存）。一个 peer 在本仓库
     * 生命周期内只发一次 GetUser。
     */
    private suspend fun getPeerUser(userId: Long): TdApi.User? {
        peerUserCache[userId]?.let { return it }
        val result = sendAwait(TdApi.GetUser().apply { this.userId = userId })
        val user = result as? TdApi.User
        if (user != null) peerUserCache[userId] = user
        return user
    }

    private suspend fun isBotUser(userId: Long): Boolean {
        val targetUserId = userId
        userIsBotCache[targetUserId]?.let { return it }
        val user = getPeerUser(targetUserId)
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
            // 0.2.8：当前会话显示我们自己的应用名与版本（CianGram 0.2.8）。
            // 服务端返回的 applicationName 是 api_id 在 my.telegram.org 注册时的
            // 旧名字（telepilot），不是应用现在的显示名；当前会话就是本 App，
            // 用真实的应用名与版本覆盖，其他会话（官方客户端等）保持原样。
            val isCurrent = session.isCurrent
            ActiveSessionInfo(
                id = session.id,
                deviceModel = session.deviceModel ?: "",
                applicationName = if (isCurrent) "CianGram" else session.applicationName ?: "",
                platform = session.platform ?: "",
                ipAddress = session.ipAddress ?: "",
                location = session.location ?: "",
                logInDate = session.logInDate.toLong(),
                lastActiveDate = session.lastActiveDate.toLong(),
                isCurrent = isCurrent,
                applicationVersion = if (isCurrent) TdLibConfig.APP_VERSION else "",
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
            // 0.2.31：防重入——新消息到达时也可能再调本函数（见 onNewMessage），
            // 同一对话只跑一个首载循环。
            val alreadyLoading = stateMutex.withLock {
                if (targetId in _loadingHistoryIds.value) {
                    true
                } else {
                    _loadingHistoryIds.value = _loadingHistoryIds.value + targetId
                    false
                }
            }
            if (alreadyLoading) return@launch
            val loadStartMs = System.currentTimeMillis()
            var firstPageLogged = false
            var emptyRounds = 0
            try {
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
                            CrashLogger.log(
                                "ChatRead load chat=$targetId: giving up after 3 errors",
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
                    // 0.2.31：首载关键节点进诊断日志（首个 page 到达耗时、每页
                    // got/new、放弃原因），只写 Log.d 时诊断页看不到。
                    if (!firstPageLogged) {
                        firstPageLogged = true
                        CrashLogger.log(
                            "ChatRead load chat=$targetId first page got=${mapped.size} " +
                                "new=$newCount flow=$after " +
                                "ms=${System.currentTimeMillis() - loadStartMs}",
                        )
                    } else {
                        CrashLogger.log(
                            "ChatRead load chat=$targetId fromId=$fromId got=${mapped.size} " +
                                "new=$newCount flow=$after",
                        )
                    }
                    if (newCount == 0) {
                        // 这一页没带来新消息：真到头，或同步未完成。0.2.31：
                        // 旧逻辑两次 0 新就永久放弃，flow 永远是空的、初始滚动
                        // 永不执行（07:14:09 进去 7 秒无 bottom 即此）。改成退避
                        // 后继续等：前两次 1.5s、之后 5s 一次，最多再等 12 轮
                        // （约一分钟，TDLib 同步滞后一般几秒就好）；轮数到了
                        // 才停，并记诊断日志（真到头时服务器一直回 0 新）。
                        consecutiveEmptyPages++
                        emptyRounds++
                        if (emptyRounds >= 12) {
                            CrashLogger.log(
                                "ChatRead load chat=$targetId: giving up after " +
                                    "$emptyRounds empty pages flow=$after",
                            )
                            return@launch
                        }
                        delay(if (consecutiveEmptyPages <= 2) 1_500L else 5_000L)
                        continue
                    }
                    consecutiveEmptyPages = 0
                    // 下一页锚点 = 当前最老一条；offset=0 含锚点本身，mergeHistory 按 id 去重。
                    fromId = messageFlows[targetId]?.value?.minOfOrNull { it.id } ?: return@launch
                }
            } finally {
                stateMutex.withLock { _loadingHistoryIds.value = _loadingHistoryIds.value - targetId }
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

    /**
     * 聊天总结用：取最近约 limit 条带文本的消息（发送者，文本），按时间升序。
     * 只取文本（图片说明算文本，语音/贴纸/纯媒体无文本，跳过）。
     * 翻页口径照 loadMoreHistory 的教训：短页不算到头，连续两页 0 新消息才停，
     * 最多翻 4 页；toChatMessage 不返回 null（mapNotNull 只是防万一）。
     */
    suspend fun loadRecentTexts(chatId: Long, limit: Int = 100): List<Pair<String, String>> {
        val targetId = chatId
        val seen = HashSet<Long>()
        val collected = ArrayList<Pair<String, String>>()
        var fromId = 0L
        var emptyPages = 0
        var pages = 0
        while (collected.size < limit && emptyPages < 2 && pages < 4) {
            pages++
            val result = sendAwait(
                TdApi.GetChatHistory().apply {
                    this.chatId = targetId
                    fromMessageId = fromId
                    offset = 0
                    this.limit = HISTORY_PAGE_SIZE
                    onlyLocal = false
                },
            )
            val history = result as? TdApi.Messages
            if (history == null) {
                emptyPages++
                delay(800L)
                continue
            }
            val mapped = history.messages
                ?.mapNotNull { toChatMessage(it) }
                ?.sortedBy { it.id }
                ?: emptyList()
            val fresh = mapped.filter { seen.add(it.id) }
            if (fresh.isEmpty()) {
                emptyPages++
                delay(800L)
                continue
            }
            emptyPages = 0
            val texts = fresh.filter { it.text.isNotBlank() }
                .map { it.senderName to it.text }
            // 旧页插到前面，整体保持时间升序。
            collected.addAll(0, texts)
            fromId = fresh.minOf { it.id }
        }
        return collected.takeLast(limit)
    }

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

    /**
     * 发文字消息。replyToMessageId 非 0 时作为对那条消息的回复发
     * （0.2.7 讨论串用；SendMessage.replyTo = InputMessageReplyToMessage）。
     */
    fun sendText(chatId: Long, text: String, replyToMessageId: Long = 0L, silent: Boolean = false) {
        val body = text.trim()
        if (body.isEmpty()) return
        scope.launch {
            val sent = sendTextAwait(chatId, body, replyToMessageId, silent = silent)
            if (sent != null) {
                // 自己的消息随后也会经 UpdateNewMessage / UpdateMessageSendSucceeded 到达；
                // 这里先行补位，发送后列表不留白。失败时不走这里，
                // UpdateMessageSendFailed 会把该消息标进 failedIds。
                onNewMessage(sent)
            }
        }
    }

    /**
     * 0.2.69：同群换号发言——发文字并等回包。
     * 成功返回服务端消息，失败（Error / 30 秒超时）返回 null；失败不写
     * failedIds，调用方自己 Toast——跨号发送的失败不会进本号仓库的
     * UpdateMessageSendFailed，必须可见报错，不能静默。
     */
    suspend fun sendTextAwait(
        chatId: Long,
        text: String,
        replyToMessageId: Long = 0L,
        // 0.2.70：定时发送——sendDate>0（Unix 秒）时带 schedulingState。
        sendDate: Int = 0,
        // 0.2.75：静默发送——对方收到消息但不响铃。
        silent: Boolean = false,
    ): TdApi.Message? {
        val body = text.trim()
        if (body.isEmpty()) return null
        val content = TdApi.InputMessageText().apply {
            this.text = TdApi.FormattedText().apply { this.text = body }
        }
        val request = TdApi.SendMessage().apply {
            this.chatId = chatId
            // 0.2.7：有回复目标时带上 replyTo——SendMessage.replyTo 是
            // InputMessageReplyTo，回复消息用 InputMessageReplyToMessage
            //（只有 messageId，没有 chatId 字段；目标聊天就是 SendMessage.chatId）。
            // 没有回复目标时留 null。
            if (replyToMessageId != 0L) {
                replyTo = TdApi.InputMessageReplyToMessage().apply {
                    this.messageId = replyToMessageId
                }
            }
            // 0.2.70：定时发送——javap 核过 1.8.71：
            // MessageSendOptions.schedulingState /
            // MessageSchedulingStateSendAtDate(sendDate, repeatPeriod)。
            // 0.2.75：静默发送——MessageSendOptions.disableNotification（javap 核过）。
            if (sendDate > 0 || silent) {
                options = TdApi.MessageSendOptions().apply {
                    if (sendDate > 0) {
                        schedulingState = TdApi.MessageSchedulingStateSendAtDate(sendDate, 0)
                    }
                    disableNotification = silent
                }
            }
            inputMessageContent = content
        }
        val result = sendAwait(request)
        if (result is TdApi.Error) {
            CrashLogger.log(
                "SendTextAwait failed chat=$chatId code=${result.code} msg=${result.message}",
            )
        }
        return result as? TdApi.Message
    }

    /**
     * 0.2.74：发起投票。
     * javap 核过 TDLib 1.8.71：InputMessagePoll(question: FormattedText,
     * options: InputPollOption[], description, media: InputPollMedia,
     * isAnonymous, allowsMultipleAnswers, allowsRevoting, membersOnly,
     * countryCodes, shuffleOptions, hideResultsUntilCloses, type:
     * InputPollType, openPeriod, closeDate, isClosed)；InputPollOption(text,
     * media)；InputPollTypeRegular(allowAddingOptions)。只做普通投票（不做测验），
     * description/media 留空（null / 空 FormattedText），不设时长、不提前关闭。
     * 成功返回 true，失败记诊断日志、返回 false。
     */
    suspend fun sendPollAwait(
        chatId: Long,
        question: String,
        options: List<String>,
        isAnonymous: Boolean,
        allowsMultipleAnswers: Boolean,
    ): Boolean {
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (question.trim().isEmpty() || cleanOptions.size < 2) return false
        val content = TdApi.InputMessagePoll().apply {
            this.question = TdApi.FormattedText().apply { this.text = question.trim() }
            this.options = cleanOptions.map { opt ->
                TdApi.InputPollOption().apply {
                    this.text = TdApi.FormattedText().apply { this.text = opt }
                    media = null
                }
            }.toTypedArray()
            description = TdApi.FormattedText().apply { this.text = "" }
            media = null
            this.isAnonymous = isAnonymous
            this.allowsMultipleAnswers = allowsMultipleAnswers
            allowsRevoting = true
            membersOnly = false
            countryCodes = arrayOf()
            shuffleOptions = false
            hideResultsUntilCloses = false
            type = TdApi.InputPollTypeRegular(false)
            openPeriod = 0
            closeDate = 0
            isClosed = false
        }
        val request = TdApi.SendMessage().apply {
            this.chatId = chatId
            inputMessageContent = content
        }
        val result = sendAwait(request)
        if (result is TdApi.Error) {
            CrashLogger.log(
                "SendPoll failed chat=$chatId code=${result.code} msg=${result.message}",
            )
            return false
        }
        return result is TdApi.Message
    }

    /**
     * 0.2.74：发送位置（InputMessageLocation + Location，javap 核过 1.8.71：
     * Location(latitude, longitude, horizontalAccuracy)）。
     */
    suspend fun sendLocationAwait(
        chatId: Long,
        latitude: Double,
        longitude: Double,
        horizontalAccuracy: Double,
    ): Boolean {
        val content = TdApi.InputMessageLocation().apply {
            location = TdApi.Location(latitude, longitude, horizontalAccuracy)
        }
        val request = TdApi.SendMessage().apply {
            this.chatId = chatId
            inputMessageContent = content
        }
        val result = sendAwait(request)
        if (result is TdApi.Error) {
            CrashLogger.log(
                "SendLocation failed chat=$chatId code=${result.code} msg=${result.message}",
            )
            return false
        }
        return result is TdApi.Message
    }

    /**
     * 0.2.74：分享联系人（InputMessageContact + Contact，javap 核过 1.8.71：
     * Contact(phoneNumber, firstName, lastName, vcard, userId)；vcard 留空、
     * userId 不知道就填 0，服务端只按名片发）。
     */
    suspend fun sendContactAwait(
        chatId: Long,
        phoneNumber: String,
        firstName: String,
        lastName: String,
    ): Boolean {
        if (phoneNumber.isBlank()) return false
        val content = TdApi.InputMessageContact().apply {
            contact = TdApi.Contact(phoneNumber, firstName, lastName, "", 0L)
        }
        val request = TdApi.SendMessage().apply {
            this.chatId = chatId
            inputMessageContent = content
        }
        val result = sendAwait(request)
        if (result is TdApi.Error) {
            CrashLogger.log(
                "SendContact failed chat=$chatId code=${result.code} msg=${result.message}",
            )
            return false
        }
        return result is TdApi.Message
    }

    /**
     * 0.2.74：投票点选（SetPollAnswer，javap 核过 1.8.71：
     * SetPollAnswer(chatId, messageId, optionIds: IntArray)；PollOption.id
     * 是 String（如 "0"），调用方先转 int；空数组表示撤回投票）。
     */
    suspend fun setPollAnswerAwait(
        chatId: Long,
        messageId: Long,
        optionIds: IntArray,
    ): Boolean {
        val result = sendAwait(TdApi.SetPollAnswer(chatId, messageId, optionIds))
        if (result is TdApi.Error) {
            CrashLogger.log(
                "SetPollAnswer failed chat=$chatId msg=$messageId " +
                    "code=${result.code} msg=${result.message}",
            )
            return false
        }
        return result is TdApi.Ok
    }

    /** 机器人命令的一条（0.2.74，BotCommand.command/description）。 */
    data class BotCommandData(
        val command: String,
        val description: String,
    )

    /**
     * 0.2.74：机器人命令菜单——取该聊天机器人可用命令。
     * 注意：1.8.71 里没有 GetBotCommands，函数名是 GetCommands(scope,
     * languageCode)（javap 核过；任务书写的 GetBotCommands 不存在，别照抄）。
     * 先问 BotCommandScopeChat(chatId)（私聊机器人返回该机器人命令；群组返回
     * 适用该群的命令），空了再问 BotCommandScopeDefault() 兜底；都空返回空列表，
     * 输入框不弹菜单。languageCode 传空串表示按账号语言。
     */
    suspend fun getBotCommands(chatId: Long): List<BotCommandData> {
        val scopes = listOf<TdApi.BotCommandScope>(
            TdApi.BotCommandScopeChat(chatId),
            TdApi.BotCommandScopeDefault(),
        )
        for (cmdScope in scopes) {
            val result = sendAwait(
                TdApi.GetCommands().apply {
                    scope = cmdScope
                    languageCode = ""
                },
            )
            val commands = result as? TdApi.BotCommands
            if (commands == null) {
                val error = result as? TdApi.Error
                CrashLogger.log(
                    "GetCommands failed chat=$chatId scope=${cmdScope.javaClass.simpleName} " +
                        (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
                )
                continue
            }
            val list = commands.commands?.mapNotNull { cmd ->
                val name = cmd?.command?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                BotCommandData(name, cmd.description ?: "")
            } ?: emptyList()
            if (list.isNotEmpty()) return list
        }
        return emptyList()
    }

    /**
     * 0.2.74：我在这个群/频道能不能管人——创建者直接能；管理员须
     * rights.canRestrictMembers（javap 核过 1.8.71 的
     * ChatAdministratorRights 字段）。不能就不显示管理入口。
     */
    suspend fun canRestrictMembers(chatId: Long): Boolean {
        val myId = myUserId()
        if (myId == 0L) return false
        val memberResult = sendAwait(
            TdApi.GetChatMember().apply {
                this.chatId = chatId
                memberId = TdApi.MessageSenderUser(myId)
            },
        )
        val member = memberResult as? TdApi.ChatMember ?: return false
        return when (val status = member.status) {
            is TdApi.ChatMemberStatusCreator -> true
            is TdApi.ChatMemberStatusAdministrator -> status.rights.canRestrictMembers
            else -> false
        }
    }

    /** 群管理动作（0.2.74）：踢人 / 禁言 / 解禁。 */
    enum class MemberAction { Kick, Mute, Unmute }

    /**
     * 0.2.74：群管理——SetChatMemberStatus（javap 核过 1.8.71：
     * SetChatMemberStatus(chatId, memberId: MessageSender, status)；
     * ChatMemberStatusBanned(bannedUntilDate)、
     * ChatMemberStatusRestricted(isMember, restrictedUntilDate, permissions)、
     * ChatMemberStatusMember(memberUntilDate)、ChatMemberStatusLeft()）。
     * - 踢人：先 Banned(0) 再 Left()——只封禁对方就回不来了，先封后解才是
     *   “踢出、可通过邀请链接重新加入”；第二步失败也算踢出成功（人已不在群里，
     *   只是变成了永久封禁），只记日志。
     * - 禁言：Restricted(isMember=true, restrictedUntilDate=0,
     *   permissions=全 false 的 ChatPermissions 无参构造）——0 表示无限期。
     * - 解禁：Member(0) 恢复普通成员。
     * 成功返回 true；失败（没权限、对方是创建者等）记服务端原文、返回 false。
     */
    suspend fun setMemberStatus(chatId: Long, userId: Long, action: MemberAction): Boolean {
        val sender = TdApi.MessageSenderUser(userId)
        val firstStatus: TdApi.ChatMemberStatus = when (action) {
            MemberAction.Kick -> TdApi.ChatMemberStatusBanned(0)
            MemberAction.Mute -> TdApi.ChatMemberStatusRestricted(
                true,
                0,
                TdApi.ChatPermissions(),
            )
            MemberAction.Unmute -> TdApi.ChatMemberStatusMember(0)
        }
        val first = sendAwait(
            TdApi.SetChatMemberStatus().apply {
                this.chatId = chatId
                memberId = sender
                status = firstStatus
            },
        )
        if (first !is TdApi.Ok) {
            val error = first as? TdApi.Error
            CrashLogger.log(
                "SetMemberStatus failed chat=$chatId user=$userId action=$action " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
            return false
        }
        if (action == MemberAction.Kick) {
            val second = sendAwait(
                TdApi.SetChatMemberStatus().apply {
                    this.chatId = chatId
                    memberId = sender
                    status = TdApi.ChatMemberStatusLeft()
                },
            )
            if (second !is TdApi.Ok) {
                val error = second as? TdApi.Error
                CrashLogger.log(
                    "SetMemberStatus kick-unban failed chat=$chatId user=$userId " +
                        (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
                )
            }
        }
        return true
    }

    /** 已定时消息（0.2.70）：GetChatScheduledMessages 返回的消息 + 定时时间。 */
    data class ScheduledMessage(
        val id: Long,
        val text: String,
        val sendDate: Int,
    )

    /** 拉本聊天已定时未发的消息（按定时时间升序）。失败返回空列表。 */
    suspend fun getScheduledMessages(chatId: Long): List<ScheduledMessage> {
        val result = sendAwait(TdApi.GetChatScheduledMessages(chatId))
        val messages = (result as? TdApi.Messages)?.messages ?: return emptyList()
        return messages.mapNotNull { msg ->
            val sendDate = (msg.schedulingState as? TdApi.MessageSchedulingStateSendAtDate)
                ?.sendDate ?: return@mapNotNull null
            val content = msg.content
            val preview = if (content is TdApi.MessageText) content.text.text else "[消息]"
            ScheduledMessage(id = msg.id, text = preview, sendDate = sendDate)
        }.sortedBy { it.sendDate }
    }

    /** 取消一条已定时消息（DeleteMessages revoke=true）。成功返回 true。 */
    suspend fun deleteScheduledMessage(chatId: Long, messageId: Long): Boolean {
        val result = sendAwait(
            TdApi.DeleteMessages().apply {
                this.chatId = chatId
                messageIds = longArrayOf(messageId)
                revoke = true
            },
        )
        return result is TdApi.Ok
    }

    /**
     * 发语音消息（0.2.41）。
     *
     * 录音文件必须是 Telegram 语音的 Opus/OGG（VoiceRecorder 保证）；waveform 是
     * 5-bit 值（0~31，最多 100 字节），算不出就传空数组，别编假数据。
     * javap 核对过 1.8.71：InputMessageVoiceNote.voiceNote 是 InputVoiceNote
     * （不是 InputFile）；InputVoiceNote(InputFile, duration, waveform)；
     * caption / selfDestructType 留 null。返回 true = 服务端已收下（Message），
     * false = 出错或 30 秒超时（调用方 Toast，不静默）；成功时同样先行补位。
     * 注意：返回 true 只表示 SendMessage 已回包，文件上传仍在后台跑——
     * 调用方不要立刻删录音文件（删了上传会断）；临时文件由 VoiceRecorder
     * 的过期清理删（下次录音时清 24 小时前的）。
     */
    suspend fun sendVoiceNoteAwait(
        chatId: Long,
        file: File,
        durationSec: Int,
        waveform: ByteArray,
        replyToMessageId: Long = 0L,
    ): Boolean {
        val targetChatId = chatId
        val targetReplyId = replyToMessageId
        val content = TdApi.InputMessageVoiceNote().apply {
            voiceNote = TdApi.InputVoiceNote().apply {
                this.voiceNote = TdApi.InputFileLocal(file.absolutePath)
                duration = durationSec
                this.waveform = waveform
            }
        }
        val request = TdApi.SendMessage().apply {
            this.chatId = targetChatId
            if (targetReplyId != 0L) {
                replyTo = TdApi.InputMessageReplyToMessage().apply {
                    this.messageId = targetReplyId
                }
            }
            inputMessageContent = content
        }
        val result = sendAwait(request)
        if (result is TdApi.Message) {
            onNewMessage(result)
            return true
        }
        CrashLogger.log("Voice send failed chat=$chatId file=${file.name} result=${result?.javaClass?.simpleName}")
        return false
    }

    // ============================================================ 0.2.41：加群
    /**
     * 非成员打开对话时的加入栏状态（GetChatMember + Chat.actionBar 判定）：
     * - MEMBER：已是成员（Member/Creator/Administrator/Restricted），显示输入框；
     * - JOINABLE：不是成员、可直接加（JoinChat 即进群）；
     * - REQUEST_NEEDED：不是成员、要管理员通过（JoinChat 即发申请）；
     * - REQUEST_SENT：申请已发、等管理员通过（actionBar.requestDate != 0）；
     * - UNKNOWN：查不到（GetChatMember 报错等），失败时放行、显示输入框，不挡路。
     * ChatActionBarJoinRequest 是 TDLib 给“要申请的群/频道”的 actionBar：
     * requestDate == 0 还没申请，!= 0 已申请（日期即申请时间）。
     * 0.2.55：inviteCreatesJoinRequest 是从邀请链接进来的提示
     * （ChatInviteLinkInfo.createsJoinRequest，javap 核过 1.8.71）——
     * 没加过的私密频道/群组 GetChatMember 常直接报错（UNKNOWN），actionBar 也
     * 拿不到；这时靠它决定加入栏文案是“加入”还是“申请加入”，而不是放行到
     * 输入框/静音行、让加入栏消失（0.2.54 的问题 2）。不是从邀请链接进来的
     * 对话不传，行为与原来一致。
     */
    enum class JoinState { UNKNOWN, MEMBER, JOINABLE, REQUEST_NEEDED, REQUEST_SENT }

    /** JoinChat 的返回：Done（ChatJoinResult 四种结果）或 Failed（服务端错误原文）。 */
    sealed interface JoinOutcome {
        data class Done(val result: TdApi.ChatJoinResult) : JoinOutcome
        data class Failed(val message: String) : JoinOutcome
    }

    suspend fun getJoinState(
        chatId: Long,
        inviteCreatesJoinRequest: Boolean? = null,
    ): JoinState {
        val targetId = chatId
        val myId = myUserId()
        if (myId == 0L) {
            CrashLogger.log("JoinState chat=$targetId: myUserId=0")
            return JoinState.UNKNOWN
        }
        val memberResult = sendAwait(
            TdApi.GetChatMember().apply {
                this.chatId = targetId
                memberId = TdApi.MessageSenderUser(myId)
            },
        )
        val member = memberResult as? TdApi.ChatMember
        if (member == null) {
            val error = memberResult as? TdApi.Error
            CrashLogger.log(
                "JoinState chat=$targetId: GetChatMember failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
            // 0.2.55：从邀请链接进来、又查不到成员身份时，别回 UNKNOWN（对话页
            // 会放行到输入框/静音行，加入栏直接消失——0.2.54 的问题 2）：
            // 链接说了要批准就是 REQUEST_NEEDED，否则 JOINABLE；点加入后服务端
            // 会再校验（已是成员会直接成功），不会错加。
            if (inviteCreatesJoinRequest != null) {
                return if (inviteCreatesJoinRequest) JoinState.REQUEST_NEEDED else JoinState.JOINABLE
            }
            return JoinState.UNKNOWN
        }
        // Left/Banned = 不是成员；其余（Member/Creator/Administrator/Restricted）= 成员。
        if (member.status !is TdApi.ChatMemberStatusLeft &&
            member.status !is TdApi.ChatMemberStatusBanned
        ) {
            return JoinState.MEMBER
        }
        val bar = fetchChat(targetId)?.actionBar as? TdApi.ChatActionBarJoinRequest
        return if (bar != null) {
            if (bar.requestDate != 0) JoinState.REQUEST_SENT else JoinState.REQUEST_NEEDED
        } else if (inviteCreatesJoinRequest == true) {
            // 0.2.55：没加过的对话 actionBar 常拿不到（对话不在本地列表），
            // 但链接本身说了要批准——按钮文案用“申请加入”。
            JoinState.REQUEST_NEEDED
        } else {
            JoinState.JOINABLE
        }
    }

    /**
     * 频道发帖权（0.2.47）：自己能不能在这个频道发消息（以频道身份发帖）。
     * - 创建者（ChatMemberStatusCreator）→ 能；
     * - 管理员（ChatMemberStatusAdministrator）且 rights.canPostMessages → 能；
     * - 其余（普通成员/受限/已离开/被封禁）→ 不能。
     * 查不到（GetChatMember 报错/超时）→ 不能：频道场景失败时关掉输入框，
     * 不回退到显示输入框（订阅者点了发送才报错更糟）；同时写诊断日志。
     * javap 核对过 TDLib 1.8.71：ChatMemberStatusAdministrator.rights 是
     * ChatAdministratorRights，含 canPostMessages 字段；ChatMemberStatusCreator
     * 只有 isAnonymous/isMember 两个字段。
     */
    suspend fun canPostToChannel(chatId: Long): Boolean {
        val targetId = chatId
        val myId = myUserId()
        if (myId == 0L) {
            CrashLogger.log("CanPost chat=$targetId: myUserId=0")
            return false
        }
        val memberResult = sendAwait(
            TdApi.GetChatMember().apply {
                this.chatId = targetId
                memberId = TdApi.MessageSenderUser(myId)
            },
        )
        val member = memberResult as? TdApi.ChatMember
        if (member == null) {
            val error = memberResult as? TdApi.Error
            CrashLogger.log(
                "CanPost chat=$targetId: GetChatMember failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
            return false
        }
        val canPost = when (val status = member.status) {
            is TdApi.ChatMemberStatusCreator -> true
            is TdApi.ChatMemberStatusAdministrator -> status.rights.canPostMessages
            else -> false
        }
        CrashLogger.log(
            "CanPost chat=$targetId status=${member.status.javaClass.simpleName} " +
                "canPost=$canPost",
        )
        return canPost
    }

    /** 当前账号的 userId（GetMe），UI 层判断“这次成员变化是不是自己”用。 */
    suspend fun myId(): Long = myUserId()

    /**
     * 0.2.69：同群换号发言——该账号能不能在这个对话发消息。
     * 群组：是成员即可（getJoinState == MEMBER；查不到按不能处理，否则
     * 选了发不出去还要再报错一次）；频道：须有发帖权（canPostToChannel，
     * 创建者 / 有 canPostMessages 的管理员）。
     */
    suspend fun canSendAs(chatId: Long, isChannel: Boolean): Boolean {
        return if (isChannel) canPostToChannel(chatId) else getJoinState(chatId) == JoinState.MEMBER
    }

    /**
     * 频道/群组邀请链接（0.2.52）：自己是群主/管理员时返回主邀请链接，
     * 信息页显示出来、点一下复制；只是普通成员（或查不到权限）返回 null，
     * 信息页不显示这一行。
     * - 权限：GetChatMember 查自己身份——创建者直接能；管理员须
     *   rights.canInviteUsers；其余不能（javap 核过 1.8.71：
     *   ChatAdministratorRights 含 canInviteUsers 字段）。
     * - 取链：GetChatInviteLinks（creatorUserId=自己，isRevoked=false）
     *   列出自己建的链接，优先 isPrimary 的主链接，没有就取第一条；
     *   Chat 里没有 inviteLink 字段（javap 核过 1.8.71），只能这么取。
     *   私密频道的主链接一直存在（建频道时自动生成），群主一定能取到。
     */
    suspend fun loadInviteLink(chatId: Long): String? {
        val targetId = chatId
        val myId = myUserId()
        if (myId == 0L) {
            CrashLogger.log("InviteLink chat=$targetId: myUserId=0")
            return null
        }
        val memberResult = sendAwait(
            TdApi.GetChatMember().apply {
                this.chatId = targetId
                memberId = TdApi.MessageSenderUser(myId)
            },
        )
        val member = memberResult as? TdApi.ChatMember
        if (member == null) {
            val error = memberResult as? TdApi.Error
            CrashLogger.log(
                "InviteLink chat=$targetId: GetChatMember failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
            return null
        }
        val canInvite = when (val status = member.status) {
            is TdApi.ChatMemberStatusCreator -> true
            is TdApi.ChatMemberStatusAdministrator -> status.rights.canInviteUsers
            else -> false
        }
        if (!canInvite) return null
        val linksResult = sendAwait(
            TdApi.GetChatInviteLinks().apply {
                this.chatId = targetId
                creatorUserId = myId
                isRevoked = false
                offsetDate = 0
                offsetInviteLink = ""
                limit = 10
            },
        )
        val links = linksResult as? TdApi.ChatInviteLinks
        if (links == null) {
            val error = linksResult as? TdApi.Error
            CrashLogger.log(
                "InviteLink chat=$targetId: GetChatInviteLinks failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
            return null
        }
        val list = links.inviteLinks ?: return null
        val primary = list.firstOrNull { it.isPrimary } ?: list.firstOrNull()
        return primary?.inviteLink?.takeIf { it.isNotBlank() }
    }

    /** 频道/超级群组成员角色（UI 据此显示“创建者 / 管理员 / 订阅者（成员）”）。 */
    enum class MemberRole { Creator, Admin, Member }

    /** 频道/群组成员列表里的一行：名字、用户名、头像文件、角色。 */
    data class SupergroupMember(
        val userId: Long,
        val displayName: String,
        val username: String?,
        val avatarFile: File?,
        val role: MemberRole,
        val isDeleted: Boolean,
        /** 0.2.74：是不是被禁言（status 是 ChatMemberStatusRestricted）；群管理菜单据此显示“禁言”还是“解禁”。 */
        val isRestricted: Boolean = false,
    )

    /** 一页成员 + 总数 + 本页实际取到的条数（分页偏移按 fetched 走，取完即停）。 */
    data class SupergroupMembersPage(
        val totalCount: Int,
        val members: List<SupergroupMember>,
        val fetched: Int,
    )

    /**
     * 0.2.54：频道/超级群组成员分页拉取。
     * javap 核过 TDLib 1.8.71：GetSupergroupMembers(supergroupId, filter, offset, limit)
     * -> ChatMembers{totalCount, members}；ChatMember{memberId, status}；
     * MessageSenderUser{userId} / MessageSenderChat{chatId}；
     * User{firstName, lastName, usernames.activeUsernames, profilePhoto}。
     * 只返回 TDLib 给的成员，不自己拼权限判断；非超级群组 / 报错 / 超时回 null。
     * 头像并发取（单张最多等 30 秒是 downloadFileById 的上限，串行会拖死长列表）。
     */
    suspend fun loadSupergroupMembers(
        chatId: Long,
        pageOffset: Int,
        pageLimit: Int,
    ): SupergroupMembersPage? {
        val targetId = chatId
        val chat = fetchChat(targetId) ?: return null
        val supergroup = chat.type as? TdApi.ChatTypeSupergroup ?: return null
        val targetSupergroupId = supergroup.supergroupId
        val result = sendAwait(
            TdApi.GetSupergroupMembers().apply {
                this.supergroupId = targetSupergroupId
                filter = TdApi.SupergroupMembersFilterRecent()
                this.offset = pageOffset
                this.limit = pageLimit
            },
        )
        val page = result as? TdApi.ChatMembers
        if (page == null) {
            val error = result as? TdApi.Error
            CrashLogger.log(
                "Members chat=$targetId: GetSupergroupMembers failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
            return null
        }
        val rawMembers = page.members ?: emptyArray<TdApi.ChatMember>()
        val members = coroutineScope {
            rawMembers.map { member ->
                async {
                    val role = when (member.status) {
                        is TdApi.ChatMemberStatusCreator -> MemberRole.Creator
                        is TdApi.ChatMemberStatusAdministrator -> MemberRole.Admin
                        else -> MemberRole.Member
                    }
                    // 0.2.74：禁言态（Restricted）单独记下来，管理菜单据此显示禁言/解禁。
                    val isRestricted = member.status is TdApi.ChatMemberStatusRestricted
                    when (val sender = member.memberId) {
                        is TdApi.MessageSenderUser -> {
                            val user = getPeerUser(sender.userId)
                            val deleted = user?.type is TdApi.UserTypeDeleted
                            val name = user?.let {
                                listOf(it.firstName, it.lastName)
                                    .filter { n -> n.isNotEmpty() }
                                    .joinToString(" ")
                                    .ifEmpty { it.phoneNumber ?: "" }
                            } ?: ""
                            SupergroupMember(
                                userId = sender.userId,
                                displayName = if (deleted) "已删除账号" else name,
                                username = user?.usernames?.activeUsernames?.firstOrNull(),
                                avatarFile = userAvatarFile(sender.userId),
                                role = role,
                                isDeleted = deleted,
                                isRestricted = isRestricted,
                            )
                        }
                        is TdApi.MessageSenderChat -> {
                            val subChat = fetchChat(sender.chatId)
                            SupergroupMember(
                                userId = 0L,
                                displayName = subChat?.title ?: "",
                                username = null,
                                avatarFile = subChat?.photo?.small?.id
                                    ?.takeIf { it != 0 }?.let { downloadFileById(it) },
                                role = role,
                                isDeleted = false,
                            )
                        }
                        else -> null
                    }
                }
            }.awaitAll().filterNotNull()
        }
        return SupergroupMembersPage(
            totalCount = page.totalCount,
            members = members,
            fetched = rawMembers.size,
        )
    }

    /**
     * 加入群组/频道。inviteLink 非空（从 t.me/+xxx 邀请链接进来）时走
     * JoinChatByInviteLink，否则走 JoinChat。两个调用都返回 ChatJoinResult：
     * Success（直接进群）、RequestSent（申请已发）、Declined（被拒）、
     * GuardBotApprovalRequired（要守卫机器人验证，带 botUserId + queryId）。
     * 注意：AnswerChatJoinRequestQuery 是守卫机器人审批那侧用的，用户侧不要调。
     */
    suspend fun joinChat(chatId: Long, inviteLink: String?): JoinOutcome {
        val targetId = chatId
        return try {
            val result = if (inviteLink != null) {
                sendAwait(TdApi.JoinChatByInviteLink(inviteLink))
            } else {
                sendAwait(TdApi.JoinChat(targetId))
            }
            val joined = result as? TdApi.ChatJoinResult
            if (joined != null) {
                // 0.2.42：诊断日志——下次真机复测直接看诊断页就知道群走哪条验证链路：
                // GuardBotApprovalRequired（WebApp，带 botUserId/queryId）还是
                // RequestSent（管理员通过制 + 守卫机器人私聊发验证码）。别凭猜做决定。
                // 账号也记上：同一个群，不同账号可能走不同链路（服务端对号有不同
                // 处理），下次复测按账号对得上。
                val extra = if (joined is TdApi.ChatJoinResultGuardBotApprovalRequired) {
                    " botUserId=${joined.botUserId} queryId=${joined.queryId}"
                } else {
                    ""
                }
                CrashLogger.log(
                    "JoinChat account=${myUserId()} chat=$targetId " +
                        "result=${joined.javaClass.simpleName}$extra",
                )
                JoinOutcome.Done(joined)
            } else {
                val error = result as? TdApi.Error
                val msg = error?.message ?: "加入失败"
                CrashLogger.log("JoinChat chat=$targetId failed: $msg")
                JoinOutcome.Failed(msg)
            }
        } catch (e: Exception) {
            CrashLogger.log("JoinChat chat=$targetId exception: ${e.message}")
            JoinOutcome.Failed(e.message ?: "加入失败")
        }
    }

    /**
     * 0.2.55：只走邀请链接的加入（JoinChatByInviteLink），供搜索预览行 /
     * 链接确认框在 chatId 还拿不到（非成员，CheckChatInviteLink 回 chatId=0）
     * 时用——不用先有 chatId，成功时 ChatJoinResultSuccess 里直接给 chatId。
     * 四种结果与 joinChat 一致（Success/RequestSent/Declined/
     * GuardBotApprovalRequired），调用方按结果给反馈。
     */
    suspend fun joinChatByInviteLink(inviteLink: String): JoinOutcome {
        return try {
            val result = sendAwait(TdApi.JoinChatByInviteLink(inviteLink))
            val joined = result as? TdApi.ChatJoinResult
            if (joined != null) {
                val extra = if (joined is TdApi.ChatJoinResultGuardBotApprovalRequired) {
                    " botUserId=${joined.botUserId} queryId=${joined.queryId}"
                } else {
                    ""
                }
                CrashLogger.log(
                    "JoinChatByInviteLink account=${myUserId()} " +
                        "result=${joined.javaClass.simpleName}$extra",
                )
                JoinOutcome.Done(joined)
            } else {
                val error = result as? TdApi.Error
                val msg = error?.message ?: "加入失败"
                CrashLogger.log("JoinChatByInviteLink failed: $msg")
                JoinOutcome.Failed(msg)
            }
        } catch (e: Exception) {
            CrashLogger.log("JoinChatByInviteLink exception: ${e.message}")
            JoinOutcome.Failed(e.message ?: "加入失败")
        }
    }

    /** LeaveChat 的返回：Done（Ok）或 Failed（服务端错误原文）。 */
    sealed interface LeaveOutcome {
        data object Done : LeaveOutcome
        data class Failed(val message: String) : LeaveOutcome
    }

    /**
     * 0.2.42：退出群组/频道（LeaveChat，javap 核过：LeaveChat(long)，返回 Ok）。
     * 成功回 Ok；失败回服务端错误原文（群主退群会被服务端拒绝，调用方 Toast
     * 透传即可，不特殊处理）。
     */
    suspend fun leaveChat(chatId: Long): LeaveOutcome {
        val targetId = chatId
        return try {
            val result = sendAwait(TdApi.LeaveChat(targetId))
            if (result is TdApi.Ok) {
                LeaveOutcome.Done
            } else {
                val error = result as? TdApi.Error
                val msg = error?.message ?: "退出失败"
                CrashLogger.log("LeaveChat chat=$targetId failed: $msg")
                LeaveOutcome.Failed(msg)
            }
        } catch (e: Exception) {
            CrashLogger.log("LeaveChat chat=$targetId exception: ${e.message}")
            LeaveOutcome.Failed(e.message ?: "退出失败")
        }
    }

    /** 0.2.42：守卫机器人私聊（申请页验证横条点开的目标对话）。 */
    data class GuardBotChat(val chatId: Long, val title: String)

    /**
     * 0.2.42：找守卫机器人发来的验证私聊。链路判定（用户 2026-12-03 22:03 实测
     * CloudCone中文网）：这类群 JoinChat 回 RequestSent（管理员通过制），验证
     * 不走 WebApp——守卫机器人在私聊里发验证码图片，约 120 秒过期、过期后
     * 120 秒内不能重新申请。找法：最近 20 个对话里，最后一条消息是机器人
     * 本人发来的（senderId == 私聊对方）、且时间在 sinceEpochSec 之后的
     * 机器人私聊；第一条命中的就是验证消息所在的对话。找不到返回 null
     * （验证还没发来，横条显示等待态 + 刷新）。
     */
    suspend fun findGuardBotChat(sinceEpochSec: Long): GuardBotChat? {
        val result = sendAwait(TdApi.GetChats(TdApi.ChatListMain(), 20))
        val chatIds = (result as? TdApi.Chats)?.chatIds ?: return null
        for (id in chatIds) {
            val chat = fetchChat(id) ?: continue
            val private = chat.type as? TdApi.ChatTypePrivate ?: continue
            val last = chat.lastMessage ?: continue
            if (last.date < sinceEpochSec) continue
            val senderId = (last.senderId as? TdApi.MessageSenderUser)?.userId ?: continue
            if (senderId != private.userId) continue
            if (!isBotUser(private.userId)) continue
            val userResult = sendAwait(TdApi.GetUser().apply { this.userId = private.userId })
            val user = userResult as? TdApi.User ?: continue
            val title = listOf(user.firstName ?: "", user.lastName ?: "")
                .filter { it.isNotEmpty() }.joinToString(" ")
                .ifEmpty { user.phoneNumber ?: "" }
            return GuardBotChat(id, title.ifEmpty { "守卫机器人" })
        }
        return null
    }

    /**
     * 0.2.42：按 userId 开守卫机器人私聊（GuardBotApprovalRequired 但 WebApp
     * 打不开时，退到机器人私聊去验证；官方就是申请后跳机器人私聊）。
     * 复用已有的 openPrivateChat（CreatePrivateChat + 写进列表），再补 GetUser
     * 取机器人名字。失败返回 null（调用方 Toast，不静默）。
     */
    suspend fun openGuardBotChat(userId: Long): GuardBotChat? {
        val chatId = openPrivateChat(userId) ?: return null
        val userResult = sendAwait(TdApi.GetUser().apply { this.userId = userId })
        val user = userResult as? TdApi.User
        val title = user?.let {
            listOf(it.firstName ?: "", it.lastName ?: "")
                .filter { it.isNotEmpty() }.joinToString(" ")
                .ifEmpty { it.phoneNumber ?: "" }
        } ?: ""
        return GuardBotChat(chatId, title.ifEmpty { "守卫机器人" })
    }

    /**
     * 守卫机器人验证页地址（GetGuardBotWebAppUrl，WebAppOpenParameters 全屏打开）。
     * 失败返回 null（调用方 Toast，不静默）。
     */
    suspend fun getGuardBotWebAppUrl(queryId: Long, theme: TdApi.ThemeParameters): String? {
        val result = sendAwait(
            TdApi.GetGuardBotWebAppUrl().apply {
                this.queryId = queryId
                parameters = TdApi.WebAppOpenParameters().apply {
                    this.theme = theme
                    applicationName = "CianGram"
                    mode = TdApi.WebAppOpenModeFullSize()
                }
            },
        )
        val webAppUrl = result as? TdApi.WebAppUrl
        if (webAppUrl == null) {
            val error = result as? TdApi.Error
            CrashLogger.log(
                "GuardBotWebApp query=$queryId failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
        }
        return webAppUrl?.url
    }

    /**
     * 邀请链接解析（CheckChatInviteLink），供 t.me/+xxx 入口用；解不开返回 null。
     * 0.2.55：注意 chatId == 0 不是失败——TDLib 口径（文档 + 原生核实）：
     * 非成员加入前拿不到 chatId，但 title/memberCount/createsJoinRequest 都在，
     * 预览行照常显示；调用方不要再把 chatId == 0 当解不开丢掉（0.2.54 的问题 1）。
     * 链接本身不记日志（里面是私密 hash），只记解析结果。
     */
    suspend fun checkInviteLink(inviteLink: String): TdApi.ChatInviteLinkInfo? {
        val result = sendAwait(TdApi.CheckChatInviteLink(inviteLink))
        val info = result as? TdApi.ChatInviteLinkInfo
        if (info == null) {
            val error = result as? TdApi.Error
            CrashLogger.log(
                "CheckInviteLink failed " +
                    (error?.let { "code=${it.code} msg=${it.message}" } ?: "timeout"),
            )
        } else {
            CrashLogger.log(
                "CheckInviteLink chatId=${info.chatId} title=${info.title} " +
                    "members=${info.memberCount} createsJoinRequest=${info.createsJoinRequest}",
            )
        }
        return info
    }

    /** 公开用户名解析（SearchPublicChat），供 t.me/<用户名> 入口用；找不到返回 null。 */
    suspend fun searchPublicChat(username: String): TdApi.Chat? {
        val result = sendAwait(TdApi.SearchPublicChat(username))
        return result as? TdApi.Chat
    }

    /**
     * 标已读（入口 / 新消息到达 / 列表操作三处调）。
     *
     * 0.2.29 回弹根因（23:50 用户报“第二次进去又回弹到第一次的位置”）：
     * 旧实现快照 messageFlows[chatId] 当时已加载的消息 id——入口瞬间首载
     * loadHistory 还没回来（flow 空），或 flow 是上次打开该群留下的旧数据
     * （messageFlows 是 repository 级、跨 ChatScreen 销毁常驻）；回落的
     * chatCache 也可能过期。TDLib 的 view_messages 只把水位推到所传 ids
     * 的最大值（MessagesManager::view_messages → force_read 时
     * read_dialog_inbox(d, max_message_id)），所以旧/空 ids 等于水位钉在
     * 原地；第二次进 fresh GetChat 仍报同一 lastReadInboxMessageId，于是
     * 又落在同一分割线。且旧实现 fire-and-forget、无结果检查、无重试，
     * 静默失败谁也不知道。
     *
     * 新实现（[markChatReadAwait]）：以 fresh GetChat 的 lastMessage.id
     * 为准标（单 id 即够，max 语义，水位直接推到最新）；标完重取一次 GetChat
     * 核对 unreadCount==0，不为 0 重试一次；全程 Log.d("ChatRead")。
     * 本函数仍是 fire-and-forget 包装（调用点不动），核对与重试在挂起版里做。
     *
     * 0.2.30 补洞（回弹落点每次不一样的三条时序链）：
     * ① 本包装原来走 repository.scope，ChatScreen 销毁时 close() 取消 scope，
     * 回主页瞬间还在途的标读被静默取消，服务端水位不动——改走 markScope，
     * close() 不取消它，标读活过对话页；② latestId 只取 GetChat.lastMessage，
     * 同步滞后时会比用户实际看到的还旧、水位只推一半——取 max(服务端最新，
     * 调用方传的已见最新 id)；③ 全程同时写 CrashLogger.log，失败有据可查。
     */
    fun markChatRead(chatId: Long, maxIdHint: Long = 0L) {
        val targetChatId = chatId
        val hint = maxIdHint
        markScope.launch {
            markChatReadAwait(targetChatId, hint)
        }
    }

    /**
     * 0.2.29：可核对的标已读——返回 true 表示已亲眼确认服务端 unreadCount==0。
     * 调用方（入口 effect）不等它，滚动不被它拖慢；失败时兜底靠持久化的
     * lastViewed 水位（SettingsStore.getLastViewedMessageId），不靠它重试到天荒地老。
     * maxIdHint（0.2.30）：调用方实际看到的最新消息 id 下限，防 GetChat.lastMessage
     * 同步滞后（见 markChatRead 的 0.2.30 注释）。
     */
    suspend fun markChatReadAwait(chatId: Long, maxIdHint: Long = 0L): Boolean {
        var lastAfterUnread = -1
        var lastAfterWatermark = -1L
        repeat(2) { attempt ->
            val before = fetchChat(chatId)
            if (before == null) {
                Log.d("ChatRead", "mark chat=$chatId attempt=$attempt fetchChat=null, retry")
                CrashLogger.log("ChatRead mark chat=$chatId attempt=$attempt fetchChat=null")
                return@repeat
            }
            val beforeUnread = before.unreadCount
            val beforeWatermark = before.lastReadInboxMessageId
            // 0.2.30：latestId 取 GetChat.lastMessage 与 UI 实际看到的最新 id 的
            // 最大值——TDLib 同步滞后时 GetChat 的 lastMessage 可能比用户已看到的
            // 还旧，只按它标会把水位推到一半，分割线移到随机中间位置。
            val latestId = maxOf(before.lastMessage?.id ?: 0L, maxIdHint)
            Log.d(
                "ChatRead",
                "mark chat=$chatId attempt=$attempt before unread=$beforeUnread " +
                    "watermark=$beforeWatermark latest=$latestId hint=$maxIdHint",
            )
            if (latestId == 0L) {
                // 空对话：没东西可标，算已读。
                Log.d("ChatRead", "mark chat=$chatId attempt=$attempt latest=0, nothing to mark")
                return true
            }
            val ok = viewMessagesUpTo(chatId, latestId)
            val after = fetchChat(chatId)
            val afterUnread = after?.unreadCount ?: -1
            val afterWatermark = after?.lastReadInboxMessageId ?: -1L
            lastAfterUnread = afterUnread
            lastAfterWatermark = afterWatermark
            Log.d(
                "ChatRead",
                "mark chat=$chatId attempt=$attempt viewOk=$ok " +
                    "after unread=$afterUnread watermark=$afterWatermark",
            )
            CrashLogger.log(
                "ChatRead mark chat=$chatId attempt=$attempt viewOk=$ok " +
                    "afterUnread=$afterUnread watermark=$afterWatermark",
            )
            if (ok && afterUnread == 0) return true
        }
        Log.d("ChatRead", "mark chat=$chatId FAILED after 2 attempts")
        CrashLogger.log(
            "ChatRead mark chat=$chatId FAILED after 2 attempts " +
                "lastUnread=$lastAfterUnread lastWatermark=$lastAfterWatermark",
        )
        return false
    }

    /** 单次 ViewMessages：只传最新一条 id（max 语义即推到最新），返回是否拿到 Ok。 */
    private suspend fun viewMessagesUpTo(chatId: Long, maxId: Long): Boolean {
        val request = TdApi.ViewMessages().apply {
            this.chatId = chatId
            messageIds = longArrayOf(maxId)
            source = TdApi.MessageSourceChatHistory()
            forceRead = true
        }
        val result = sendAwait(request)
        return result is TdApi.Ok
    }

    /**
     * 0.2.68：一键已读——把本仓库当前列表里所有未读对话逐个标已读。
     * 复用已验证的 [markChatReadAwait]（fresh GetChat + ViewMessages
     * forceRead + 核对 unreadCount==0 + 最多重试一次）；标成功后再调
     * ReadAllChatMentions 清 @ 提醒（javap 核过 1.8.71：
     * ReadAllChatMentions(chatId)，@ 提醒是独立计数，ViewMessages
     * 不一定清掉；失败只记日志，不算标读失败）。
     * 逐个顺序标（不并发，免得 TDLib 请求互相挤）；返回 Pair(成功数, 失败数)。
     * 调用方在后台协程里跑，不要在 UI 线程调。
     */
    suspend fun markAllChatsRead(): Pair<Int, Int> {
        val targets = chats.value.filter { it.unreadCount > 0 }
        var marked = 0
        var failed = 0
        for (chat in targets) {
            val ok = markChatReadAwait(chat.id)
            if (ok) {
                marked++
                val mentionResult = sendAwait(
                    TdApi.ReadAllChatMentions().apply { chatId = chat.id },
                )
                if (mentionResult !is TdApi.Ok) {
                    CrashLogger.log(
                        "MarkAllRead chat=${chat.id} ReadAllChatMentions not Ok",
                    )
                }
            } else {
                failed++
            }
        }
        CrashLogger.log(
            "MarkAllRead repo marked=$marked failed=$failed total=${targets.size}",
        )
        return marked to failed
    }

    /**
     * 清某对话的 @ 提醒计数（0.2.78.1 智能体批量标已读用，照
     * [markAllChatsRead] 内部口径：@ 提醒是独立计数，ViewMessages
     * 不一定清掉；失败只记日志，不算标读失败）。
     */
    suspend fun readAllChatMentions(chatId: Long) {
        val result = sendAwait(
            TdApi.ReadAllChatMentions().apply { this.chatId = chatId },
        )
        if (result !is TdApi.Ok) {
            CrashLogger.log("ReadAllChatMentions chat=$chatId not Ok")
        }
    }

    /** 0.2.29：当前账号自己的头像小图文件（账号管理页用）。 */
    suspend fun ownAvatarFile(): File? {
        val result = sendAwait(TdApi.GetMe())
        val me = result as? TdApi.User ?: return null
        val fileId = me.profilePhoto?.small?.id ?: 0
        if (fileId == 0) return null
        return downloadFileById(fileId)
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
            // 0.2.73：文件消息的说明文字也进 text（气泡里文件行下方显示），没说明就是空串。
            is TdApi.MessageDocument -> content.caption?.text ?: ""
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
        // 0.2.7：链接预览（MessageText.linkPreview）、表情回应
        // （interactionInfo.reactions）、评论数（interactionInfo.replyInfo）、
        // 频道标记（msg.isChannelPost）。
        val replyTo = msg.replyTo as? TdApi.MessageReplyToMessage
        // 0.2.8：语音/视频/动图/贴纸的媒体字段（对话页按类型渲染，不再只显示 "[语音]" 这类占位文案）。
        val voiceNote = (content as? TdApi.MessageVoiceNote)?.voiceNote
        val video = (content as? TdApi.MessageVideo)?.video
        val animation = (content as? TdApi.MessageAnimation)?.animation
        val sticker = (content as? TdApi.MessageSticker)?.sticker
        // 0.2.73：文件消息（MessageDocument）的文件字段；javap 核过 1.8.71：
        // Document.fileName/mimeType/document(File)，File.id/size。
        val document = (content as? TdApi.MessageDocument)?.document
        // 0.2.74：投票 / 位置 / 联系人名片字段（javap 核过 1.8.71：
        // MessagePoll.poll / MessageLocation.location /
        // MessageContact.contact；Poll.question 是 FormattedText）。
        val poll = (content as? TdApi.MessagePoll)?.let { toPollData(it) }
        val location = (content as? TdApi.MessageLocation)?.location?.let {
            LocationData(it.latitude, it.longitude)
        }
        val contact = (content as? TdApi.MessageContact)?.contact?.let {
            ContactData(
                it.phoneNumber ?: "",
                it.firstName ?: "",
                it.lastName ?: "",
                it.userId,
            )
        }
        // 0.2.44：动态表情（MessageAnimatedEmoji）的贴纸也走贴纸字段（通常是 .tgs，
        // 也有 .webm 的），否则气泡里只剩占位文案“[动态表情]”。
        val animatedEmojiSticker =
            (content as? TdApi.MessageAnimatedEmoji)?.animatedEmoji?.sticker
        return ChatMessage(
            id = msg.id,
            chatId = msg.chatId,
            senderName = senderNameOf(msg),
            text = text,
            time = msg.date.toLong(),
            isOutgoing = msg.isOutgoing,
            photoFileId = photoFileId,
            // 0.2.46：相册分组 id（msg.mediaAlbumId）——显示端按它把同相册的图拼成一个气泡。
            mediaAlbumId = msg.mediaAlbumId,
            // 1.8.71 的 TdApi.Message 没有赞助标记字段（javap 全字段核对过）；
            // 本版不做去广告过滤，该字段恒为 false，留给以后扩展。
            isSponsored = false,
            replyToChatId = replyTo?.chatId ?: 0L,
            replyToMessageId = replyTo?.messageId ?: 0L,
            viewCount = msg.interactionInfo?.viewCount ?: 0,
            senderUserId = (msg.senderId as? TdApi.MessageSenderUser)?.userId ?: 0L,
            linkPreview = toLinkPreview(content),
            reactions = toReactions(msg.interactionInfo),
            replyCount = msg.interactionInfo?.replyInfo?.replyCount ?: 0,
            recentReplierUserIds = msg.interactionInfo?.replyInfo?.recentReplierIds
                ?.mapNotNull { (it as? TdApi.MessageSenderUser)?.userId }
                ?.take(3) ?: emptyList(),
            isChannelPost = msg.isChannelPost,
            voiceDurationSec = voiceNote?.duration ?: 0,
            voiceFileId = voiceNote?.voice?.id ?: 0,
            voiceWaveform = voiceNote?.waveform ?: byteArrayOf(),
            videoFileId = video?.video?.id ?: 0,
            videoDurationSec = video?.duration ?: 0,
            videoThumbFileId = video?.thumbnail?.file?.id ?: 0,
            animationFileId = animation?.animation?.id ?: 0,
            animationDurationSec = animation?.duration ?: 0,
            animationThumbFileId = animation?.thumbnail?.file?.id ?: 0,
            stickerFileId = sticker?.sticker?.id ?: animatedEmojiSticker?.sticker?.id ?: 0,
            isAnimatedSticker = sticker?.format is TdApi.StickerFormatTgs ||
                animatedEmojiSticker?.format is TdApi.StickerFormatTgs,
            isVideoSticker = sticker?.format is TdApi.StickerFormatWebm ||
                animatedEmojiSticker?.format is TdApi.StickerFormatWebm,
            stickerThumbFileId = sticker?.thumbnail?.file?.id
                ?: animatedEmojiSticker?.thumbnail?.file?.id ?: 0,
            // 0.2.79：区分动态表情与普通动态贴纸，省电页两个开关分别管。
            isAnimatedEmoji = content is TdApi.MessageAnimatedEmoji,
            // 0.2.73：文件消息字段。
            documentFileId = document?.document?.id ?: 0,
            documentFileName = document?.fileName ?: "",
            documentFileSize = document?.document?.size ?: 0,
            documentMimeType = document?.mimeType ?: "",
            // 0.2.74：投票 / 位置 / 联系人名片字段。
            poll = poll,
            location = location,
            contact = contact,
            inlineKeyboard = toInlineKeyboard(msg.replyMarkup),
        )
    }

    /** MessagePoll → PollData（0.2.74）：问题、选项（id/票数/百分比/已选）、总票数、匿名/多选/重投/关闭/测验/能不能看结果。 */
    private fun toPollData(messagePoll: TdApi.MessagePoll): PollData? {
        val poll = messagePoll.poll ?: return null
        return PollData(
            id = poll.id,
            question = poll.question?.text ?: "",
            options = poll.options?.map { opt ->
                PollOptionData(
                    id = opt?.id ?: "",
                    text = opt?.text?.text ?: "",
                    voterCount = opt?.voterCount ?: 0,
                    votePercentage = opt?.votePercentage ?: 0,
                    isChosen = opt?.isChosen ?: false,
                )
            } ?: emptyList(),
            totalVoterCount = poll.totalVoterCount,
            isAnonymous = poll.isAnonymous,
            allowsMultipleAnswers = poll.allowsMultipleAnswers,
            allowsRevoting = poll.allowsRevoting,
            isClosed = poll.isClosed,
            isQuiz = poll.type is TdApi.PollTypeQuiz,
            canSeeResults = poll.canSeeResults,
        )
    }

    /** msg.replyMarkup → 内联键盘（0.2.33/0.2.34）：映射 Url / LoginUrl /
     * Callback 三种可点开的按钮（777000 登录确认的 Confirm 是 LoginUrl、
     * Decline 是 Callback）；其他类型（SwitchInline 等）不渲染、避免点了没反应；
     * 空行（整行都被滤掉）直接丢掉，没有键盘返回空列表。
     * 0.2.34：0.2.33 时 777000 的确认消息两个按钮都没出来——markup 非空时记一行
     * 诊断日志（类名、行数、各按钮 text 与 type 的运行时类名），在诊断日志页
     * 能看到这条消息的真实按钮类型。只记有 markup 的消息，不刷屏。 */
    private fun toInlineKeyboard(markup: TdApi.ReplyMarkup?): List<List<InlineKeyboardButtonData>> {
        if (markup == null) return emptyList()
        val keyboard = markup as? TdApi.ReplyMarkupInlineKeyboard
        if (keyboard == null) {
            CrashLogger.log("InlineKeyboard markup=${markup::class.simpleName} not inline")
            return emptyList()
        }
        val rows = keyboard.rows
        if (rows == null) {
            CrashLogger.log("InlineKeyboard markup=ReplyMarkupInlineKeyboard rows=null")
            return emptyList()
        }
        CrashLogger.log(
            "InlineKeyboard rows=${rows.size} " +
                rows.joinToString(" | ") { row ->
                    row.joinToString(",") { b ->
                        val typeName = b?.type?.let { it::class.simpleName } ?: "null"
                        "${b?.text ?: ""}:$typeName"
                    }
                },
        )
        return rows.mapNotNull { row ->
            val buttons = row.mapNotNull { button ->
                when (val type = button.type) {
                    is TdApi.InlineKeyboardButtonTypeUrl ->
                        InlineKeyboardButtonData(
                            text = button.text ?: "",
                            kind = "url",
                            url = type.url ?: "",
                        )
                    is TdApi.InlineKeyboardButtonTypeLoginUrl ->
                        InlineKeyboardButtonData(
                            text = button.text ?: "",
                            kind = "login_url",
                            buttonId = type.id,
                        )
                    is TdApi.InlineKeyboardButtonTypeCallback ->
                        InlineKeyboardButtonData(
                            text = button.text ?: "",
                            kind = "callback",
                            callbackData = type.data ?: byteArrayOf(),
                        )
                    else -> null
                }
            }
            if (buttons.isEmpty()) null else buttons
        }
    }

    /** MessageText.linkPreview → 预览卡片数据（0.2.7）：没有预览返回 null。 */
    private fun toLinkPreview(content: TdApi.MessageContent?): LinkPreviewData? {
        val messageText = content as? TdApi.MessageText ?: return null
        val preview = messageText.linkPreview ?: return null
        // 0.2.14：大图取最大尺寸的 file id + 宽高（显示比例用）；Video 类型用封面图，
        // 没有封面再用视频缩略图。showLargeMedia / showMediaAboveDescription
        // 是服务端给的展示指令（javap 核过 TdApi.LinkPreview 的字段，1.8.71 有）。
        var thumbFileId = 0
        var thumbWidth = 0
        var thumbHeight = 0
        when (val type = preview.type) {
            is TdApi.LinkPreviewTypePhoto -> {
                val size = type.photo?.sizes?.maxByOrNull { it.width }
                thumbFileId = size?.photo?.id ?: 0
                thumbWidth = size?.width ?: 0
                thumbHeight = size?.height ?: 0
            }
            is TdApi.LinkPreviewTypeVideo -> {
                val size = type.cover?.sizes?.maxByOrNull { it.width }
                thumbFileId = size?.photo?.id ?: type.video?.thumbnail?.file?.id ?: 0
                thumbWidth = size?.width ?: 0
                thumbHeight = size?.height ?: 0
            }
            else -> { /* 其他类型没有图 */ }
        }
        return LinkPreviewData(
            url = preview.url ?: "",
            siteName = preview.siteName ?: "",
            title = preview.title ?: "",
            description = preview.description?.text ?: "",
            thumbFileId = thumbFileId,
            showLargeMedia = preview.showLargeMedia,
            showMediaAboveDescription = preview.showMediaAboveDescription,
            thumbWidth = thumbWidth,
            thumbHeight = thumbHeight,
        )
    }

    /** interactionInfo.reactions → 表情回应列表（0.2.7）：只取 Emoji 类回应。 */
    private fun toReactions(info: TdApi.MessageInteractionInfo?): List<MessageReactionData> {
        val reactions = info?.reactions?.reactions ?: return emptyList()
        return reactions.mapNotNull { reaction ->
            val emoji = (reaction.type as? TdApi.ReactionTypeEmoji)?.emoji ?: return@mapNotNull null
            MessageReactionData(
                emoji = emoji,
                count = reaction.totalCount,
                isChosen = reaction.isChosen,
            )
        }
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
    // 0.2.42：“?”占位聊天的另一半——原来没进分支的一律落到 else “[消息]”，
    // 老聊天的最后一条常常是服务消息（加群/退群/改名）或视频消息/骰子这类，
    // 预览只剩 “[消息]” 等于没信息。按类型给正常文案（服务消息不带人名，
    // 只说事；类名全部在 1.8.71 AAR 类表里核对过，MessageDice.emoji 字段
    // javap 核过），实在认不出的才落 “[消息]”。
    private fun contentPreview(content: TdApi.MessageContent?): String = when (content) {
        is TdApi.MessageText -> content.text?.text ?: ""
        is TdApi.MessagePhoto -> content.caption?.text?.takeIf { it.isNotEmpty() } ?: "[图片]"
        is TdApi.MessageVideo -> "[视频]"
        is TdApi.MessageAnimation -> "[动图]"
        is TdApi.MessageVoiceNote -> "[语音]"
        is TdApi.MessageVideoNote -> "[视频消息]"
        is TdApi.MessageAudio -> "[音频]"
        is TdApi.MessageDocument -> "[文件]"
        is TdApi.MessageSticker -> "[贴纸]"
        is TdApi.MessageAnimatedEmoji -> "[动态表情]"
        is TdApi.MessageLocation -> "[位置]"
        is TdApi.MessageLiveLocation -> "[实时位置]"
        is TdApi.MessageVenue -> "[地点]"
        is TdApi.MessageContact -> {
            val c = content.contact
            val name = listOf(c?.firstName ?: "", c?.lastName ?: "")
                .filter { it.isNotEmpty() }.joinToString(" ")
            if (name.isNotEmpty()) "[联系人] $name" else "[联系人]"
        }
        is TdApi.MessagePoll -> {
            val q = content.poll?.question?.text?.takeIf { it.isNotEmpty() }
            if (q != null) "[投票] $q" else "[投票]"
        }
        is TdApi.MessageCall -> "[通话]"
        is TdApi.MessageGame -> "[游戏]"
        is TdApi.MessageGameScore -> "[游戏得分]"
        is TdApi.MessageDice -> "[骰子 ${content.emoji}]"
        is TdApi.MessageInvoice -> "[账单]"
        is TdApi.MessagePaymentSuccessful -> "[支付成功]"
        is TdApi.MessagePaymentSuccessfulBot -> "[支付成功]"
        is TdApi.MessageContactRegistered -> "[加入了 Telegram]"
        is TdApi.MessageStory -> "[动态]"
        is TdApi.MessageGiveaway -> "[抽奖]"
        is TdApi.MessageGiveawayCreated -> "[抽奖]"
        is TdApi.MessageGiveawayCompleted -> "[抽奖]"
        is TdApi.MessageGiveawayWinners -> "[抽奖结果]"
        is TdApi.MessageUsersShared -> "[已分享用户]"
        is TdApi.MessageChatShared -> "[已分享群组]"
        is TdApi.MessageWebAppDataReceived -> "[小程序消息]"
        is TdApi.MessageWebAppDataSent -> "[小程序消息]"
        is TdApi.MessageExpiredPhoto -> "[已过期的照片]"
        is TdApi.MessageExpiredVideo -> "[已过期的视频]"
        is TdApi.MessageExpiredVideoNote -> "[已过期的视频消息]"
        is TdApi.MessageExpiredVoiceNote -> "[已过期的语音消息]"
        is TdApi.MessagePaidMedia -> "[付费媒体]"
        is TdApi.MessageGift -> "[礼物]"
        is TdApi.MessageGiftedPremium -> "[礼物]"
        is TdApi.MessageGiftedStars -> "[礼物]"
        is TdApi.MessageGiftedGrams -> "[礼物]"
        is TdApi.MessagePremiumGiftCode -> "[礼品码]"
        is TdApi.MessageProximityAlertTriggered -> "[位置提醒]"
        is TdApi.MessageUnsupported -> "[不支持的消息]"
        // 服务消息（群组事件）：只说事，不带人名。
        is TdApi.MessageChatAddMembers -> "加入了群组"
        is TdApi.MessageChatJoinByLink -> "通过邀请链接加入了群组"
        is TdApi.MessageChatJoinByRequest -> "申请加入了群组"
        is TdApi.MessageChatDeleteMember -> "离开了群组"
        is TdApi.MessageChatChangeTitle -> "更改了群组名称"
        is TdApi.MessageChatChangePhoto -> "更改了群组头像"
        is TdApi.MessageChatDeletePhoto -> "删除了群组头像"
        is TdApi.MessageChatSetMessageAutoDeleteTime -> "更改了自动删除消息时间"
        is TdApi.MessageBasicGroupChatCreate -> "创建了群组"
        is TdApi.MessageSupergroupChatCreate -> "创建了超级群组"
        is TdApi.MessageChatUpgradeFrom -> "群组已升级"
        is TdApi.MessageChatUpgradeTo -> "群组已升级"
        is TdApi.MessagePinMessage -> "置顶了一条消息"
        is TdApi.MessageScreenshotTaken -> "截屏了对话"
        is TdApi.MessageChatSetTheme -> "更改了聊天主题"
        is TdApi.MessageChatSetBackground -> "设置了聊天背景"
        is TdApi.MessageVideoChatScheduled -> "安排了视频聊天"
        is TdApi.MessageVideoChatStarted -> "开始了视频聊天"
        is TdApi.MessageVideoChatEnded -> "结束了视频聊天"
        is TdApi.MessageInviteVideoChatParticipants -> "邀请加入视频聊天"
        is TdApi.MessageForumTopicCreated -> "创建了话题"
        is TdApi.MessageForumTopicEdited -> "编辑了话题"
        is TdApi.MessageForumTopicIsClosedToggled -> "更改了话题状态"
        is TdApi.MessageForumTopicIsHiddenToggled -> "更改了话题状态"
        is TdApi.MessageChatBoost -> "提升了群组"
        is TdApi.MessageChecklist -> "[清单]"
        is TdApi.MessageChecklistTasksAdded -> "[清单]"
        is TdApi.MessageChecklistTasksDone -> "[清单]"
        is TdApi.MessageChatOwnerChanged -> "群主已更换"
        is TdApi.MessageChatOwnerLeft -> "群主离开了群组"
        is TdApi.MessageBotWriteAccessAllowed -> "允许机器人发送消息"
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
            is TdApi.UpdateMessageEdited ->
                onMessageEdited(update.chatId, update.messageId, update.replyMarkup)
            is TdApi.UpdateMessageInteractionInfo ->
                onMessageInteractionChanged(
                    update.chatId,
                    update.messageId,
                    update.interactionInfo,
                )
            is TdApi.UpdateDeleteMessages -> onMessagesDeleted(update.chatId, update.messageIds)
            is TdApi.UpdateMessageSendSucceeded -> onSendSucceeded(update)
            is TdApi.UpdateMessageSendFailed -> onSendFailed(update)
            is TdApi.UpdateFile -> {
                val file = update.file
                // 0.2.75：下载管理——进度与完成都推给跟踪器（只含注册过的下载）。
                // 0.2.75.1：包 try/catch——它在 TDLib 更新热路径上，启动同步
                // 文件时就会跑，绝不能抛。
                try {
                    DownloadTracker.onFileUpdate(client.accountId, file)
                } catch (e: Exception) {
                    CrashLogger.log("DownloadTracker.onFileUpdate 失败：${e.message}")
                }
                val local = file.local
                if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
                    completedFilePaths[file.id] = local.path
                    fileUpdates.tryEmit(file)
                }
            }
            is TdApi.UpdateChatFolders -> {
                // 0.2.5：文件夹列表只靠这个更新推（1.8.71 没有 GetChatFolders）。
                _folders.value = update.chatFolders?.toList() ?: emptyList()
                // 0.2.8：主列表位置与标签启用态一起记下来（排序与标签行用）。
                _foldersMainPosition.value = update.mainChatListPosition
                _foldersTagsEnabled.value = update.areTagsEnabled
            }
            is TdApi.UpdateReactionNotificationSettings -> {
                // 0.2.8：回应通知设置只有推送、没有 getter，收到就记下来。
                _reactionNotificationSettings.value = update.notificationSettings
            }
            is TdApi.UpdateUserPrivacySettingRules -> {
                // 0.2.16：隐私规则推送——TDLib 的 Get 读的是本地缓存，缓存刷新
                // 只靠这个推送（或 Set 成功后的回写）。之前 onUpdate 直接忽略它，
                // 推送到了都不知道。记下来才能判断：Set Ok 后推送到没到、官方改
                // 了设置后推送到没到。只记类型 + 名单人数，不记具体 id。
                val settingName = update.setting?.let { it::class.simpleName } ?: "?"
                val rulesText = privacyRulesText(update.rules)
                Log.d("ChatRepository", "privacy push $settingName: [$rulesText]")
                CrashLogger.log("privacy push $settingName: [$rulesText]")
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
        val wasEmpty = flow.value.isEmpty()
        val mapped = toChatMessage(msg)
        stateMutex.withLock {
            val current = flow.value.toMutableList()
            val idx = current.indexOfFirst { it.id == mapped.id }
            if (idx >= 0) current[idx] = mapped else current.add(mapped)
            current.sortBy { it.id }
            flow.value = current
        }
        // 0.2.31：首载曾因连续 0 新放弃时 flow 还是空的，新消息到达说明
        // 同步已推进，趁机再拉一次历史（loadHistory 自带防重入）。
        if (wasEmpty) loadHistory(msg.chatId)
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
                    msg.copy(
                        text = newText,
                        photoFileId = newPhotoId,
                        linkPreview = toLinkPreview(newContent) ?: msg.linkPreview,
                        // 0.2.74：投票结果变化走 UpdateMessageContent 推过来（投完票、
                        // 别人投票、投票关闭都到这里）；只刷新投票字段，其他原样保留。
                        poll = if (newContent is TdApi.MessagePoll) {
                            toPollData(newContent) ?: msg.poll
                        } else {
                            msg.poll
                        },
                    )
                }
            }
        }
    }

    /**
     * 机器人改键盘了（0.2.52）：机器人点对按钮后编辑消息换键盘（去掉已点的、
     * 换上下一个），TDLib 只发 UpdateMessageEdited 带新 replyMarkup，不发
     * UpdateMessageContent——以前 onUpdate 没接这个更新，键盘永远停在旧的，
     * 点一次看着什么都没变、按键还在。只改键盘字段，其他原样保留；
     * markup 为 null 表示键盘被撤掉，键盘变空。
     */
    private suspend fun onMessageEdited(
        chatId: Long,
        messageId: Long,
        replyMarkup: TdApi.ReplyMarkup?,
    ) {
        val flow = messageFlows[chatId] ?: return
        stateMutex.withLock {
            flow.value = flow.value.map { msg ->
                if (msg.id != messageId) {
                    msg
                } else {
                    msg.copy(inlineKeyboard = toInlineKeyboard(replyMarkup))
                }
            }
        }
    }

    /**
     * 互动信息变了（0.2.7）：浏览数/回应/评论数实时更新（点赞后 TDLib 推这个更新，
     * 不经过 UpdateMessageContent，所以以前回应数永远不变）。
     * 只改互动字段，文本/翻译/预览原样保留。
     */
    private suspend fun onMessageInteractionChanged(
        chatId: Long,
        messageId: Long,
        info: TdApi.MessageInteractionInfo?,
    ) {
        val flow = messageFlows[chatId] ?: return
        stateMutex.withLock {
            flow.value = flow.value.map { msg ->
                if (msg.id != messageId) {
                    msg
                } else {
                    msg.copy(
                        viewCount = info?.viewCount ?: msg.viewCount,
                        reactions = if (info == null) msg.reactions else toReactions(info),
                        replyCount = info?.replyInfo?.replyCount ?: msg.replyCount,
                    )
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

    /** 文件夹改名（取现有定义 → 只改 name → EditChatFolder）。 */
    suspend fun renameFolder(folderId: Int, newName: String): Boolean {
        val folder = getFolder(folderId) ?: return false
        folder.name = TdApi.ChatFolderName().apply {
            text = TdApi.FormattedText().apply {
                this.text = newName
                entities = arrayOf<TdApi.TextEntity>()
            }
            animateCustomEmoji = false
        }
        return editFolder(folderId, folder)
    }

    /** 当前账号是不是 Telegram Premium（User.isPremium）。 */
    suspend fun loadIsPremium(): Boolean {
        val result = sendAwait(TdApi.GetMe())
        return (result as? TdApi.User)?.isPremium == true
    }

    // ------------------------------------------------------------ 隐私与安全（0.2.5）

    /**
     * 最后上线时间可见性：GetUserPrivacySettingRules(UserPrivacySettingShowStatus)。
     * 返回 "all"（所有人）/ "contacts"（联系人）/ "nobody"（没人）/ "custom"
     * （规则混杂，页面上按“自定义”显示但不提供编辑入口）/ ""（取不到）。
     * 映射见 loadPrivacyVisibility（0.2.12 按整表判断，不再只看第一条）。
     */
    suspend fun loadStatusVisibility(): String =
        loadPrivacyVisibility(TdApi.UserPrivacySettingShowStatus())

    /** 设最后上线时间可见性：单条规则（AllowAll / AllowContacts / RestrictAll）。成功返回 null，失败返回服务端原话。 */
    suspend fun setStatusVisibility(mode: String): String? =
        setPrivacyVisibility(TdApi.UserPrivacySettingShowStatus(), mode)

    /**
     * 通用隐私可见性读（0.2.7；0.2.12 按官方整表判断重写；0.2.15 包一层缓存）：
     * setting 换成电话号码/转发/群组邀请/头像/简介就能复用同一套三档映射。
     * 返回 all / contacts / nobody / custom / ""。
     * 读到有效值立刻写缓存（内存 + 按账号持久化），进隐私页先显示缓存、
     * 再后台静默刷新；读失败（""）不写缓存，页面保留上次已知值。
     *
     * 0.2.12 之前只看 rules[0] 是错的：服务端对单条 RestrictAll（关闭）
     * 经常会补一条空名单规则（如空 AllowUsers），第一条就不是 RestrictAll，
     * 于是重进页面全部掉进 custom。修法是按整条规则列表判断：
     * 空名单的 AllowUsers / RestrictUsers / AllowChatMembers /
     * RestrictChatMembers 不产生任何效果，先过滤掉；剩下恰好一条
     * AllowAll / AllowContacts / RestrictAll 才对应 all / contacts / nobody；
     * 两条以上有效规则（基线 + 例外名单）一律 custom；规则为空按默认 all。
     */

    suspend fun loadPrivacyVisibility(setting: TdApi.UserPrivacySetting): String {
        val mode = loadPrivacyVisibilityFromServer(setting)
        if (mode.isNotEmpty()) updatePrivacyCache(setting, mode)
        return mode
    }

    /** 规则列表摘要（只记类型名 + 每个带名单规则的人数/群数，不记具体 id），
     * 供诊断日志比对用（读/推两处共用，格式一致才能对照）。 */
    private fun privacyRulesText(rules: TdApi.UserPrivacySettingRules?): String {
        val list = rules?.rules?.toList().orEmpty()
        return list.joinToString(", ") { rule ->
            when (rule) {
                is TdApi.UserPrivacySettingRuleAllowUsers ->
                    "AllowUsers(${rule.userIds?.size ?: 0})"
                is TdApi.UserPrivacySettingRuleRestrictUsers ->
                    "RestrictUsers(${rule.userIds?.size ?: 0})"
                is TdApi.UserPrivacySettingRuleAllowChatMembers ->
                    "AllowChatMembers(${rule.chatIds?.size ?: 0})"
                is TdApi.UserPrivacySettingRuleRestrictChatMembers ->
                    "RestrictChatMembers(${rule.chatIds?.size ?: 0})"
                else -> rule::class.simpleName ?: "?"
            }
        }
    }

    /** 服务端直读（不走缓存；原始规则行记进诊断日志，供根因实证）。 */
    private suspend fun loadPrivacyVisibilityFromServer(
        setting: TdApi.UserPrivacySetting,
    ): String {
        val targetSetting = setting
        val result = sendAwait(
            TdApi.GetUserPrivacySettingRules().apply {
                this.setting = targetSetting
            },
        )
        val rules = result as? TdApi.UserPrivacySettingRules
        if (rules == null) {
            val error = result as? TdApi.Error
            val detail = error?.let { "Error code=${it.code} message=${it.message}" }
                ?: "timeout/no response"
            Log.d("ChatRepository", "loadPrivacyVisibility failed: $detail")
            // 0.2.15：读失败也记进诊断日志（读不到时页面一直显示“正在加载…”）。
            CrashLogger.log("privacy load ${targetSetting::class.simpleName} failed: $detail")
            return ""
        }
        val list = rules.rules?.toList().orEmpty()
        // 只打规则类型名 + 每个带名单规则的人数/群数，不打具体 userId/chatId。
        val rulesText = privacyRulesText(rules)
        Log.d(
            "ChatRepository",
            "loadPrivacyVisibility ${targetSetting::class.simpleName}: [$rulesText]",
        )
        // 0.2.15：原始规则行记进诊断日志——这是隐私读写根因的实证：写回 Ok 但
        // 重读还是“所有人”时，靠这行定位是读错了（规则明明是 RestrictAll 却
        // 判成 all）还是写没进去（规则真是 AllowAll）。
        CrashLogger.log("privacy load ${targetSetting::class.simpleName}: [$rulesText]")
        // 空名单的规则不产生任何效果，先过滤掉。
        // 注意：LongArray? 没有 isNullOrEmpty（0.2.0 CI 实证），用 == null || isEmpty()。
        val effective = list.filterNot { rule ->
            when (rule) {
                is TdApi.UserPrivacySettingRuleAllowUsers ->
                    rule.userIds == null || rule.userIds.isEmpty()
                is TdApi.UserPrivacySettingRuleRestrictUsers ->
                    rule.userIds == null || rule.userIds.isEmpty()
                is TdApi.UserPrivacySettingRuleAllowChatMembers ->
                    rule.chatIds == null || rule.chatIds.isEmpty()
                is TdApi.UserPrivacySettingRuleRestrictChatMembers ->
                    rule.chatIds == null || rule.chatIds.isEmpty()
                else -> false
            }
        }
        // 0.2.17 根因（TDLib 源码实证，见 UserPrivacySettingRule.cpp）：
        // TDLib 在“服务端规则 → td_api”转换时把末尾的 RestrictAll 删掉
        // （get_user_privacy_setting_rules 末尾 pop_back），因为按
        // td_api.tl 的语义“没有规则匹配时动作不被允许”，末尾的 RestrictAll
        // 是冗余的。所以服务端是 [DisallowAll]（关闭）时，App 读到的是 []。
        // 空规则 = 关闭，不是所有人：服务端把“所有人”存成显式的 [AllowAll]，
        // 从不存裸 []（官方客户端 PrivacySettingsActivity.formatRulesString
        // 同样把空规则判为 Nobody）。但音乐/礼物/语音/消息/通过电话号码找到我
        // 这几项是新版设置，服务端未设时就是 []（默认所有人），空规则仍按
        // 所有人处理。
        if (effective.isEmpty()) {
            return if (isClassicPrivacySetting(targetSetting)) "nobody" else "all"
        }
        // 首条是 RestrictAll = 先匹配到“拒绝所有人”，后面的规则够不着，
        // 就是关闭（防御分支：TDLib 读转换只剥末尾的 RestrictAll，非末尾
        // 的 RestrictAll 会原样回来；写侧 0.2.18 起不再产生这种组合）。
        if (effective[0] is TdApi.UserPrivacySettingRuleRestrictAll) return "nobody"
        if (effective.size == 1) {
            return when (effective[0]) {
                is TdApi.UserPrivacySettingRuleAllowAll -> "all"
                is TdApi.UserPrivacySettingRuleAllowContacts -> "contacts"
                else -> "custom"
            }
        }
        // 两条以上有效规则 = 混杂（AllowContacts + 非空 RestrictUsers、
        // AllowAll + 非空 RestrictUsers 或其他组合），一律 custom。
        return "custom"
    }

    /** 0.2.17：经典隐私项（服务端把“所有人”存成显式 [AllowAll]，空规则
     * 只能是 TDLib 剥掉末尾 RestrictAll 后的 [DisallowAll]，即“关闭”）。
     * 新版设置（音乐/礼物/语音/消息/通过电话号码找到我）服务端未设时
     * 就是 []，空规则按默认所有人处理。 */
    private fun isClassicPrivacySetting(setting: TdApi.UserPrivacySetting): Boolean {
        return setting is TdApi.UserPrivacySettingShowStatus ||
            setting is TdApi.UserPrivacySettingShowPhoneNumber ||
            setting is TdApi.UserPrivacySettingShowProfilePhoto ||
            setting is TdApi.UserPrivacySettingShowBio ||
            setting is TdApi.UserPrivacySettingShowBirthdate ||
            setting is TdApi.UserPrivacySettingShowLinkInForwardedMessages ||
            setting is TdApi.UserPrivacySettingAllowChatInvites ||
            setting is TdApi.UserPrivacySettingAllowCalls
    }

    /**
     * 通用隐私可见性写（0.2.7；0.2.8 改返回服务端原话）：
     * contacts 发单条 AllowContacts，all 发单条 AllowAll；
     * nobody 发空规则 []（0.2.18，TDLib 的 canonical 形式）：
     * td_api.tl 写明“没有规则匹配时动作不被允许”，空规则 = 关闭；服务端
     * 把“所有人”存成显式 [AllowAll]、从不存裸 []，所以 [] 只能是关闭。
     * TDLib 源码实证（UserPrivacySettingRule.cpp）：
     * 写转换 get_input_privacy_rules 只剥末尾的 DisallowAll，空数组原样
     * 发出；入参校验只判 rules 对象非空、不判数组非空，空数组不会被拒。
     * 0.2.17 的 [RestrictAll, AllowAll] 是错的：写转换见末尾是 AllowAll
     * 就不剥，[DisallowAll, AllowAll] 原样到服务端，服务端把它归一成
     * [AllowAll]（17:46-17:47 诊断日志实证：三次 set Ok 后 push/load 全
     * 是 [AllowAll]），点“关闭”反而把该项打开成“所有人”。单发
     * [RestrictAll] 也行不通：写转换把它剥成 []，和直接发 [] 是一回事，
     * 直接发空最干净。
     * 成功返回 null；失败返回 TDLib 的错误文案（页面直接显示在 Toast 里），
     * 并记 Log（code + message），不再只回 Boolean。
     * 注意：不是所有 setting 都接受三档——UserPrivacySettingAllowFindingByPhoneNumber
     * （通过电话号码找到我）官方文档只允许 AllowAll / AllowContacts，
     * 发 RestrictAll（没人）服务端直接拒掉（0.2.7 的 bug：这项点“没人”必弹失败）。
     * 页面侧对这项不提供“没人”选项；这里不拦，只透传错误。
     */
    suspend fun setPrivacyVisibility(
        setting: TdApi.UserPrivacySetting,
        mode: String,
    ): String? {
        val targetSetting = setting
        val ruleArray: Array<TdApi.UserPrivacySettingRule> = when (mode) {
            "contacts" -> arrayOf(TdApi.UserPrivacySettingRuleAllowContacts())
            "nobody" -> emptyArray()
            else -> arrayOf(TdApi.UserPrivacySettingRuleAllowAll())
        }
        val rulesText = ruleArray.joinToString(", ") { it::class.simpleName ?: "?" }
        val result = sendAwait(
            TdApi.SetUserPrivacySettingRules().apply {
                this.setting = targetSetting
                rules = TdApi.UserPrivacySettingRules().apply {
                    this.rules = ruleArray
                }
            },
        )
        if (result is TdApi.Ok) {
            // 0.2.13：写成功也记一行。重读比对时靠它区分“写成功但服务端没变”
            // （写/读路径之一在撒谎）和“写失败”（下面那行 failed 日志）。
            // 0.2.16：把实际发出去的规则类型也记下来（之前只记了 intended mode，
            // 没法实证写路径到底拼了什么）——H1 验证就靠这行。
            Log.d(
                "ChatRepository",
                "setPrivacyVisibility ${targetSetting::class.simpleName}: Ok, mode=$mode, " +
                    "rules=[$rulesText]",
            )
            CrashLogger.log(
                "privacy set ${targetSetting::class.simpleName}: Ok mode=$mode " +
                    "rules=[$rulesText]",
            )
            // 0.2.15：写成功先按新值更新缓存（子页随后的重读比对会再纠正一次，
            // 万一重读超时，列表也不会把刚设好的值丢回旧值）。
            updatePrivacyCache(setting, mode)
            return null
        }
        val error = result as? TdApi.Error
        val detail = error?.let { "code=${it.code} message=${it.message}" }
            ?: "timeout/no response"
        Log.d("ChatRepository", "setPrivacyVisibility failed: $detail")
        CrashLogger.log(
            "privacy set ${targetSetting::class.simpleName} failed: $detail " +
                "rules=[$rulesText]",
        )
        return error?.message ?: "未知错误"
    }

    // ------------------------------------------------------------ 两步验证（0.2.7）

    /** 两步验证当前状态：GetPasswordState。取不到返回 null。 */
    suspend fun loadPasswordState(): PasswordStateInfo? {
        val result = sendAwait(TdApi.GetPasswordState())
        val state = result as? TdApi.PasswordState ?: return null
        return PasswordStateInfo(
            hasPassword = state.hasPassword,
            hint = state.passwordHint ?: "",
            hasRecoveryEmail = state.hasRecoveryEmailAddress,
            recoveryEmailPending = state.recoveryEmailAddressCodeInfo != null,
            // 0.2.8：登录邮箱掩码（未设为空串）。
            loginEmailAddressPattern = state.loginEmailAddressPattern ?: "",
        )
    }

    /**
     * 设/改两步验证密码（0.2.7，SetPassword）。
     * 成功返回 null；失败返回 TDLib 的错误文案（页面直接显示）。
     * 注意：1.8.71 没有 RemovePassword——取消密码就是 SetPassword 时
     * newPassword 传空串（TDLib 文档语义，javap 核对过 SetPassword 5 参）。
     * 新密码 + 恢复邮箱一起提交时，若邮箱未验证，TDLib 回 EMAIL_UNCONFIRMED
     * 且改动暂缓，需走 confirmRecoveryEmailCode 完成验证。
     */
    suspend fun setPassword(
        oldPassword: String,
        newPassword: String,
        hint: String,
    ): String? {
        val result = sendAwait(
            TdApi.SetPassword().apply {
                this.oldPassword = oldPassword
                this.newPassword = newPassword
                this.newHint = hint
                setRecoveryEmailAddress = false
                this.newRecoveryEmailAddress = ""
            },
        )
        val error = result as? TdApi.Error
        return error?.let { "${it.message} (${it.code})" }
    }

    /**
     * 设恢复邮箱（0.2.7，SetRecoveryEmailAddress）。
     * 返回 null = 已确认生效；"code_sent" = 验证码已发到邮箱，需输码确认；
     * 其他 = TDLib 错误文案。
     */
    suspend fun setRecoveryEmail(password: String, email: String): String? {
        val result = sendAwait(
            TdApi.SetRecoveryEmailAddress().apply {
                this.password = password
                this.newRecoveryEmailAddress = email
            },
        )
        val error = result as? TdApi.Error
        if (error != null) {
            return if (error.message == "EMAIL_UNCONFIRMED") {
                "code_sent"
            } else {
                "${error.message} (${error.code})"
            }
        }
        return null
    }

    /** 确认恢复邮箱验证码（0.2.7，CheckRecoveryEmailAddressCode）。成功返回 null。 */
    suspend fun confirmRecoveryEmailCode(code: String): String? {
        val result = sendAwait(
            TdApi.CheckRecoveryEmailAddressCode().apply { this.code = code },
        )
        val error = result as? TdApi.Error
        return error?.let { "${it.message} (${it.code})" }
    }

    /** 查已绑定的恢复邮箱（0.2.7，GetRecoveryEmailAddress）。失败返回 null。 */
    suspend fun loadRecoveryEmail(password: String): String? {
        val result = sendAwait(
            TdApi.GetRecoveryEmailAddress().apply { this.password = password },
        )
        return (result as? TdApi.RecoveryEmailAddress)?.recoveryEmailAddress
    }

    // ------------------------------------------------------------ 已阻止用户（0.2.7）

    /**
     * 已阻止的发送者（0.2.7，GetBlockedMessageSenders + BlockListMain）。
     * 1.8.71 没有 GetBlockedUsers/BlockUser/UnblockUser，黑名单走
     * GetBlockedMessageSenders / SetMessageSenderBlockList。
     * 名字逐个补查（GetUser / GetChat，本地库，失败留空名）。
     */
    suspend fun loadBlockedSenders(): List<BlockedSender> {
        val result = sendAwait(
            TdApi.GetBlockedMessageSenders().apply {
                blockList = TdApi.BlockListMain()
                offset = 0
                limit = 100
            },
        )
        val senders = result as? TdApi.MessageSenders ?: return emptyList()
        return (senders.senders ?: emptyArray()).mapNotNull { sender ->
            when (sender) {
                is TdApi.MessageSenderUser -> {
                    val userId = sender.userId
                    val userResult = sendAwait(
                        TdApi.GetUser().apply { this.userId = userId },
                    )
                    val user = userResult as? TdApi.User
                    val name = listOf(user?.firstName ?: "", user?.lastName ?: "")
                        .filter { it.isNotEmpty() }.joinToString(" ")
                    BlockedSender(userId = userId, name = name.ifEmpty { "用户 $userId" })
                }
                is TdApi.MessageSenderChat -> {
                    val chatId = sender.chatId
                    val chat = fetchChat(chatId)
                    BlockedSender(chatId = chatId, name = chat?.title ?: "频道/群组 $chatId")
                }
                else -> null
            }
        }
    }

    /** 取消阻止（0.2.7，SetMessageSenderBlockList + blockList=null 即解除）。 */
    suspend fun unblockSender(sender: BlockedSender): Boolean {
        val targetSender: TdApi.MessageSender = if (sender.userId != 0L) {
            TdApi.MessageSenderUser(sender.userId)
        } else {
            TdApi.MessageSenderChat(sender.chatId)
        }
        val result = sendAwait(
            TdApi.SetMessageSenderBlockList().apply {
                senderId = targetSender
                blockList = null
            },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 对话静音 / 讨论串 / 本聊天搜索（0.2.7）

    /** 该对话当前是不是静音（GetChat.notificationSettings.muteFor > 0）。 */
    suspend fun isChatMuted(chatId: Long): Boolean {
        val chat = fetchChat(chatId) ?: return false
        return (chat.notificationSettings?.muteFor ?: 0) > 0
    }

    /**
     * 设对话静音（0.2.7，SetChatNotificationSettings）。
     * 先取现有设置只改 muteFor（其他字段原样带回），静音 = muteFor 31536000 秒
     * （一年，沿用 0.2.5 通知页的做法），取消 = 0。
     */
    suspend fun setChatMuted(chatId: Long, muted: Boolean): Boolean {
        val targetChatId = chatId
        val chat = fetchChat(targetChatId) ?: return false
        val updated = (chat.notificationSettings ?: TdApi.ChatNotificationSettings()).apply {
            useDefaultMuteFor = false
            muteFor = if (muted) 31536000 else 0
        }
        val result = sendAwait(
            TdApi.SetChatNotificationSettings().apply {
                this.chatId = targetChatId
                notificationSettings = updated
            },
        )
        return result is TdApi.Ok
    }

    /** 讨论串加载结果（0.2.35）：成功与失败分开，别再静默回空列表。 */
    sealed interface MessageThreadResult {
        data class Ok(val messages: List<ChatMessage>) : MessageThreadResult
        data class Failed(val error: String) : MessageThreadResult
    }

    /**
     * 讨论串（0.2.35，GetMessageThreadHistory）：某条频道消息的全部回复，按 id 升序。
     * 0.2.7–0.2.34 用的 GetMessageThread 是错的：官方文档明确说 MessageThreadInfo.messages
     * 只是「The messages from which the thread starts」（讨论串起始的消息），不是回复列表；
     * 真正的回复必须调 GetMessageThreadHistory 拿，之前从来没调过，所以评论页永远只能显示
     * 「还没有评论」或卡在「正在加载评论…」。
     */
    suspend fun loadMessageThread(chatId: Long, messageId: Long): MessageThreadResult {
        val targetChatId = chatId
        val targetMessageId = messageId
        CrashLogger.log("Thread load start chat=$targetChatId msg=$targetMessageId")
        val result = sendAwait(
            TdApi.GetMessageThreadHistory().apply {
                this.chatId = targetChatId
                this.messageId = targetMessageId
                fromMessageId = 0
                offset = 0
                limit = 50
            },
        )
        val found = result as? TdApi.Messages
        if (found == null) {
            val error = when (result) {
                is TdApi.Error -> "code=${result.code} ${result.message}"
                null -> "timeout 30s"
                else -> "unexpected ${result.javaClass.simpleName}"
            }
            CrashLogger.log("Thread load failed chat=$targetChatId msg=$targetMessageId err=$error")
            return MessageThreadResult.Failed(error)
        }
        val list = found.messages?.map { toChatMessage(it) }?.sortedBy { it.id } ?: emptyList()
        CrashLogger.log("Thread load ok chat=$targetChatId msg=$targetMessageId count=${list.size}")
        return MessageThreadResult.Ok(list)
    }

    /** 本聊天搜索（0.2.7，SearchChatMessages）：按时间升序回，前 50 条。 */
    suspend fun searchChatMessages(chatId: Long, keyword: String): List<ChatMessage> {
        val targetChatId = chatId
        val query = keyword.trim()
        if (query.isEmpty()) return emptyList()
        val result = sendAwait(
            TdApi.SearchChatMessages().apply {
                this.chatId = targetChatId
                topicId = null
                this.query = query
                senderId = null
                fromMessageId = 0
                offset = 0
                limit = 50
                filter = TdApi.SearchMessagesFilterEmpty()
            },
        )
        val found = result as? TdApi.FoundChatMessages ?: return emptyList()
        return found.messages?.map { toChatMessage(it) }?.sortedBy { it.id } ?: emptyList()
    }

    /**
     * 0.2.75：只看某人发言——SearchChatMessages 按发送人过滤（javap 核过 1.8.71：
     * senderId: MessageSender；query 为空 + senderId 是官方“看某人消息”的组合，
     * TDLib 文档原话是 query/senderId/filter 的组合按官方实现需要支持）。
     * filter 选媒体类型（全部/图片/视频/文件），前 50 条，按时间升序回。
     */
    suspend fun searchChatMessagesBySender(
        chatId: Long,
        senderUserId: Long,
        query: String = "",
        filter: TdApi.SearchMessagesFilter = TdApi.SearchMessagesFilterEmpty(),
    ): List<ChatMessage> {
        val result = sendAwait(
            TdApi.SearchChatMessages().apply {
                this.chatId = chatId
                topicId = null
                this.query = query.trim()
                senderId = TdApi.MessageSenderUser(senderUserId)
                fromMessageId = 0
                offset = 0
                limit = 50
                this.filter = filter
            },
        )
        val found = result as? TdApi.FoundChatMessages ?: return emptyList()
        return found.messages?.map { toChatMessage(it) }?.sortedBy { it.id } ?: emptyList()
    }

    /**
     * 0.2.75：一键删掉自己在这个群的消息——DeleteChatMessagesBySender（javap 核过
     * 1.8.71：DeleteChatMessagesFromUser 不存在，正确函数是 BySender(chatId, senderId)）。
     * 只删自己的（senderId = 自己）；超大群组可用，普通群组服务端可能拒绝，失败返回 false。
     */
    suspend fun deleteOwnMessagesInChat(chatId: Long): Boolean {
        val me = myId()
        if (me == 0L) return false
        val result = sendAwait(
            TdApi.DeleteChatMessagesBySender().apply {
                this.chatId = chatId
                senderId = TdApi.MessageSenderUser(me)
            },
        )
        if (result is TdApi.Error) {
            CrashLogger.log(
                "DeleteOwnMessages failed chat=$chatId code=${result.code} msg=${result.message}",
            )
            return false
        }
        return result is TdApi.Ok
    }

    /** 频道/群组简介（0.2.7）：超大群组/频道走 GetSupergroupFullInfo，普通群组走 GetBasicGroupFullInfo。 */
    suspend fun loadChatDescription(chatId: Long): String {
        val targetChatId = chatId
        val chat = fetchChat(targetChatId) ?: return ""
        return when (val type = chat.type) {
            is TdApi.ChatTypeSupergroup -> {
                val targetSupergroupId = type.supergroupId
                val result = sendAwait(
                    TdApi.GetSupergroupFullInfo().apply {
                        this.supergroupId = targetSupergroupId
                    },
                )
                (result as? TdApi.SupergroupFullInfo)?.description ?: ""
            }
            is TdApi.ChatTypeBasicGroup -> {
                val targetBasicGroupId = type.basicGroupId
                val result = sendAwait(
                    TdApi.GetBasicGroupFullInfo().apply {
                        this.basicGroupId = targetBasicGroupId
                    },
                )
                (result as? TdApi.BasicGroupFullInfo)?.description ?: ""
            }
            else -> ""
        }
    }

    /** 给消息加/取消回应（0.2.7，AddMessageReaction）：reactionType 传 null 即取消已有回应。 */
    suspend fun addMessageReaction(
        chatId: Long,
        messageId: Long,
        emoji: String?,
    ): Boolean {
        val targetChatId = chatId
        val targetMessageId = messageId
        val result = sendAwait(
            TdApi.AddMessageReaction().apply {
                this.chatId = targetChatId
                this.messageId = targetMessageId
                reactionType = emoji?.let { TdApi.ReactionTypeEmoji(it) }
                isBig = false
                updateRecentReactions = true
            },
        )
        return result is TdApi.Ok
    }

    /** 该消息可选的回应（0.2.7，GetMessageAvailableReactions）：只取 Emoji 类。 */
    suspend fun loadAvailableReactions(chatId: Long, messageId: Long): List<String> {
        val targetChatId = chatId
        val targetMessageId = messageId
        val result = sendAwait(
            TdApi.GetMessageAvailableReactions().apply {
                this.chatId = targetChatId
                this.messageId = targetMessageId
                rowSize = 8
            },
        )
        val available = result as? TdApi.AvailableReactions ?: return emptyList()
        val all = (available.topReactions ?: emptyArray()) +
            (available.recentReactions ?: emptyArray()) +
            (available.popularReactions ?: emptyArray())
        return all.mapNotNull { (it.type as? TdApi.ReactionTypeEmoji)?.emoji }
            .distinct()
    }

    // ------------------------------------------------------------ 名称颜色（0.2.7）

    /** 我自己的名称颜色信息（GetMe）：名称色 id + 自定义表情背景 id + 资料色 id。 */
    suspend fun loadMyAccentInfo(): MyAccentInfo? {
        val result = sendAwait(TdApi.GetMe())
        val me = result as? TdApi.User ?: return null
        return MyAccentInfo(
            accentColorId = me.accentColorId,
            backgroundCustomEmojiId = me.backgroundCustomEmojiId,
            profileAccentColorId = me.profileAccentColorId,
            profileBackgroundCustomEmojiId = me.profileBackgroundCustomEmojiId,
        )
    }

    /**
     * 设我自己的名称颜色（0.2.7，SetAccentColor）。
     * 成功返回 null；失败返回 TDLib 错误文案（需要助推/ Premium 的颜色会失败，
     * 页面直接显示原因）。自定义表情背景沿用现有的，不清掉。
     */
    suspend fun setMyAccentColor(colorId: Int): String? {
        val current = loadMyAccentInfo()
        val result = sendAwait(
            TdApi.SetAccentColor().apply {
                this.accentColorId = colorId
                backgroundCustomEmojiId = current?.backgroundCustomEmojiId ?: 0
            },
        )
        val error = result as? TdApi.Error
        return error?.let { "${it.message} (${it.code})" }
    }

    /** 设我自己的资料颜色（0.2.7，SetProfileAccentColor）。成功返回 null。 */
    suspend fun setMyProfileAccentColor(colorId: Int): String? {
        val current = loadMyAccentInfo()
        val result = sendAwait(
            TdApi.SetProfileAccentColor().apply {
                this.profileAccentColorId = colorId
                profileBackgroundCustomEmojiId = current?.profileBackgroundCustomEmojiId ?: 0
            },
        )
        val error = result as? TdApi.Error
        return error?.let { "${it.message} (${it.code})" }
    }

    // ------------------------------------------------------------ 贴纸与表情管理（0.2.7）

    /** 已安装的贴纸包（0.2.7，GetInstalledStickerSets + StickerTypeRegular）。 */
    suspend fun loadInstalledStickerSets(): List<StickerSetItem> {
        val result = sendAwait(
            TdApi.GetInstalledStickerSets().apply {
                stickerType = TdApi.StickerTypeRegular()
            },
        )
        val sets = result as? TdApi.StickerSets ?: return emptyList()
        return (sets.sets ?: emptyArray()).map { toStickerSetItem(it) }
    }

    /** 已归档的贴纸包（0.2.7，GetArchivedStickerSets）。 */
    suspend fun loadArchivedStickerSets(): List<StickerSetItem> {
        val result = sendAwait(
            TdApi.GetArchivedStickerSets().apply {
                stickerType = TdApi.StickerTypeRegular()
                offsetStickerSetId = 0
                limit = 100
            },
        )
        val sets = result as? TdApi.StickerSets ?: return emptyList()
        return (sets.sets ?: emptyArray()).map { toStickerSetItem(it) }
    }

    private fun toStickerSetItem(info: TdApi.StickerSetInfo): StickerSetItem =
        StickerSetItem(
            id = info.id,
            title = info.title ?: "",
            name = info.name ?: "",
            size = info.size,
            isOfficial = info.isOfficial,
            isArchived = info.isArchived,
        )

    /** 贴纸包安装/归档/取消归档（0.2.7，ChangeStickerSet）。 */
    suspend fun changeStickerSet(setId: Long, installed: Boolean, archived: Boolean): Boolean {
        val targetSetId = setId
        val result = sendAwait(
            TdApi.ChangeStickerSet().apply {
                this.setId = targetSetId
                this.isInstalled = installed
                this.isArchived = archived
            },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 显示 18+ 内容（0.2.7）

    /**
     * 显示 18+ 内容开关（0.2.7，SetOption ignore_sensitive_content_restrictions）。
     * 这是 TDLib 官方选项（官方客户端同款）：开着时含敏感内容的频道/消息正常显示。
     */
    suspend fun setSensitiveContentVisible(visible: Boolean): Boolean {
        val result = sendAwait(
            TdApi.SetOption().apply {
                name = "ignore_sensitive_content_restrictions"
                value = TdApi.OptionValueBoolean(visible)
            },
        )
        return result is TdApi.Ok
    }

    /** 读当前 18+ 内容开关（GetOption）。失败返回 false。 */
    suspend fun isSensitiveContentVisible(): Boolean {
        val result = sendAwait(
            TdApi.GetOption().apply {
                name = "ignore_sensitive_content_restrictions"
            },
        )
        return (result as? TdApi.OptionValueBoolean)?.value ?: false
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

    // ============================================================ 0.2.8 新增

    /** fileId -> 本地文件的公开入口（头像大图、动态封面、贴纸等用）。 */
    suspend fun downloadFile(fileId: Int): File? = downloadFileById(fileId)

    /**
     * 0.2.75：下载管理——注册并下载（文档消息点按下载走这里，进度进跟踪器）。
     * 30 秒超时/失败时记 Failed，下载页里可重试。
     */
    suspend fun downloadFileTracked(fileId: Int, fileName: String, totalBytes: Long): File? {
        DownloadTracker.register(client.accountId, fileId, fileName, totalBytes)
        val file = downloadFileById(fileId)
        if (file == null) DownloadTracker.markFailed(client.accountId, fileId)
        return file
    }

    /**
     * 0.2.75：暂停下载——CancelDownloadFile（onlyIfPending=false，连进行中的也停；
     * javap 核过 1.8.71）。TDLib 保留已下载的部分，继续时从断点续下。
     */
    fun cancelDownload(fileId: Int) {
        client.send(
            TdApi.CancelDownloadFile().apply {
                this.fileId = fileId
                onlyIfPending = false
            },
        ) { }
        DownloadTracker.markPaused(client.accountId, fileId)
    }

    /**
     * 0.2.75：继续下载——再发一次 DownloadFile（不等待），TDLib 从已下载部分续下；
     * 完成经 UpdateFile 推回跟踪器。
     */
    fun resumeDownload(fileId: Int) {
        DownloadTracker.markDownloading(client.accountId, fileId)
        client.send(
            TdApi.DownloadFile().apply {
                this.fileId = fileId
                priority = 1
                offset = 0
                limit = 0
                synchronous = false
            },
        ) { }
    }

    /** 自己 userId（GetMe）。 */
    private suspend fun myUserId(): Long {
        val result = sendAwait(TdApi.GetMe())
        return (result as? TdApi.User)?.id ?: 0L
    }

    /** 自己的在线状态文案（GetMe.status）：在线 / 最近上线 / 最后上线 HH:mm 等。 */
    suspend fun loadMyOnlineStatus(): String {
        val result = sendAwait(TdApi.GetMe())
        val me = result as? TdApi.User ?: return ""
        return when (val status = me.status) {
            is TdApi.UserStatusOnline -> "在线"
            is TdApi.UserStatusRecently -> "最近上线"
            is TdApi.UserStatusLastWeek -> "一周内上线过"
            is TdApi.UserStatusLastMonth -> "一月内上线过"
            is TdApi.UserStatusOffline -> {
                val was = status.wasOnline.toLong()
                if (was <= 0) return "离线"
                val date = java.util.Date(was * 1000)
                val cal = java.util.Calendar.getInstance().apply { time = date }
                val today = java.util.Calendar.getInstance()
                val fmt = if (cal.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR) &&
                    cal.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR)
                ) {
                    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                } else {
                    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                }
                "最后上线 ${fmt.format(date)}"
            }
            else -> ""
        }
    }

    // ------------------------------------------------------------ 对话列表操作（0.2.8）

    /** 一次性拉某个列表的对话（已归档列表页用，不进 chats 流）。 */
    suspend fun loadChatListOnce(list: TdApi.ChatList = TdApi.ChatListMain()): List<ChatItem> {
        val targetList = list
        val result = sendAwait(
            TdApi.GetChats().apply {
                chatList = targetList
                limit = 100
            },
        )
        val chatsResult = result as? TdApi.Chats ?: return emptyList()
        val items = ArrayList<ChatItem>()
        for (id in chatsResult.chatIds) {
            fetchChat(id)?.let { items.add(toChatItem(it)) }
        }
        return items.sortedForList()
    }

    /** 置顶/取消置顶（ToggleChatIsPinned，主列表）。成功返回 true。 */
    suspend fun toggleChatPin(chatId: Long, pinned: Boolean): Boolean {
        val targetChatId = chatId
        val result = sendAwait(
            TdApi.ToggleChatIsPinned().apply {
                chatList = TdApi.ChatListMain()
                this.chatId = targetChatId
                isPinned = pinned
            },
        )
        return result is TdApi.Ok
    }

    /** 归档/取消归档（AddChatToList：归档列表 <-> 主列表）。成功返回 true。 */
    suspend fun setChatArchived(chatId: Long, archived: Boolean): Boolean {
        val targetChatId = chatId
        val result = sendAwait(
            TdApi.AddChatToList().apply {
                this.chatId = targetChatId
                chatList = if (archived) TdApi.ChatListArchive() else TdApi.ChatListMain()
            },
        )
        return result is TdApi.Ok
    }

    /** 删除对话（DeleteChatHistory：从列表移除，revoke=true 同时为对方删除）。 */
    suspend fun deleteChat(chatId: Long, revoke: Boolean): Boolean {
        val targetChatId = chatId
        val result = sendAwait(
            TdApi.DeleteChatHistory().apply {
                this.chatId = targetChatId
                removeFromChatList = true
                this.revoke = revoke
            },
        )
        return result is TdApi.Ok
    }

    /** 标为未读/已读（ToggleChatIsMarkedAsUnread）。 */
    suspend fun markChatUnread(chatId: Long, unread: Boolean): Boolean {
        val targetChatId = chatId
        val result = sendAwait(
            TdApi.ToggleChatIsMarkedAsUnread().apply {
                this.chatId = targetChatId
                isMarkedAsUnread = unread
            },
        )
        return result is TdApi.Ok
    }

    /** 全局搜索（SearchChats + SearchPublicChats 合并去重，各取前 20）。 */
    suspend fun searchChatsGlobal(query: String): List<ChatItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val ids = LinkedHashSet<Long>()
        val local = sendAwait(
            TdApi.SearchChats().apply {
                this.query = q
                typeFilter = null
                limit = 20
            },
        )
        (local as? TdApi.Chats)?.chatIds?.forEach { ids.add(it) }
        val public = sendAwait(
            TdApi.SearchPublicChats().apply {
                this.query = q
                typeFilter = null
            },
        )
        (public as? TdApi.Chats)?.chatIds?.forEach { ids.add(it) }
        val items = ArrayList<ChatItem>()
        for (id in ids) {
            fetchChat(id)?.let { items.add(toChatItem(it)) }
        }
        return items.sortedForList()
    }

    // ------------------------------------------------------------ 消息操作（0.2.8）

    /** 转发（ForwardMessages）。成功返回 null，失败返回服务端原话。 */
    suspend fun forwardMessages(
        toChatId: Long,
        fromChatId: Long,
        messageIds: LongArray,
        sendCopy: Boolean,
    ): String? {
        val result = sendAwait(
            TdApi.ForwardMessages().apply {
                chatId = toChatId
                topicId = null
                this.fromChatId = fromChatId
                this.messageIds = messageIds
                options = TdApi.MessageSendOptions()
                this.sendCopy = sendCopy
                removeCaption = false
            },
        )
        return if (result is TdApi.Messages) null
        else (result as? TdApi.Error)?.message ?: "转发失败"
    }

    /** 删除消息（DeleteMessages，revoke=true 为所有人删除）。 */
    suspend fun deleteMessages(chatId: Long, messageIds: LongArray, revoke: Boolean): Boolean {
        val result = sendAwait(
            TdApi.DeleteMessages().apply {
                this.chatId = chatId
                this.messageIds = messageIds
                this.revoke = revoke
            },
        )
        return result is TdApi.Ok
    }

    /** 编辑自己的文本消息（EditMessageText）。成功返回 null，失败返回服务端原话。 */
    suspend fun editMessageText(chatId: Long, messageId: Long, text: String): String? {
        val body = text.trim()
        if (body.isEmpty()) return "内容不能为空"
        val result = sendAwait(
            TdApi.EditMessageText().apply {
                this.chatId = chatId
                this.messageId = messageId
                replyMarkup = null
                inputMessageContent = TdApi.InputMessageText().apply {
                    this.text = TdApi.FormattedText().apply { this.text = body }
                    linkPreviewOptions = null
                    clearDraft = false
                }
            },
        )
        return if (result is TdApi.Message) null
        else (result as? TdApi.Error)?.message ?: "编辑失败"
    }

    /** 内联键盘 LoginUrl 按钮（0.2.33）：GetLoginUrl 拿回可打开的确认链接
     * （777000 登录确认就是这么确认的）；失败/超时返回 null。allowWriteAccess
     * 传 false——确认登录不需要让对方给用户发消息。 */
    suspend fun getLoginUrl(chatId: Long, messageId: Long, buttonId: Long): String? {
        val result = sendAwait(
            TdApi.GetLoginUrl().apply {
                this.chatId = chatId
                this.messageId = messageId
                this.buttonId = buttonId
                allowWriteAccess = false
            },
        )
        return (result as? TdApi.HttpUrl)?.url
    }

    /** 内联键盘 Callback 按钮（0.2.34）：GetCallbackQueryAnswer 把按钮的
     * data 发给服务端（如 777000 登录确认的 Decline）；回包有 url 就打开、
     * 有 text 就 Toast，都没有就算发送成功。失败/超时返回 null。 */
    suspend fun getCallbackQueryAnswer(
        chatId: Long,
        messageId: Long,
        data: ByteArray,
    ): TdApi.CallbackQueryAnswer? {
        val result = sendAwait(
            TdApi.GetCallbackQueryAnswer().apply {
                this.chatId = chatId
                this.messageId = messageId
                payload = TdApi.CallbackQueryPayloadData().apply {
                    this.data = data
                }
            },
        )
        return result as? TdApi.CallbackQueryAnswer
    }

    /** 置顶消息（PinChatMessage）。 */
    suspend fun pinMessage(chatId: Long, messageId: Long, disableNotification: Boolean): Boolean {
        val result = sendAwait(
            TdApi.PinChatMessage().apply {
                this.chatId = chatId
                this.messageId = messageId
                this.disableNotification = disableNotification
                onlyForSelf = false
            },
        )
        return result is TdApi.Ok
    }

    /** 取消置顶（UnpinChatMessage）。 */
    suspend fun unpinMessage(chatId: Long, messageId: Long): Boolean {
        val result = sendAwait(
            TdApi.UnpinChatMessage().apply {
                this.chatId = chatId
                this.messageId = messageId
            },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 草稿（0.2.8）

    /** 读草稿（GetChat.draftMessage，只读纯文本草稿；没有返回 ""）。 */
    suspend fun loadDraft(chatId: Long): String {
        val chat = fetchChat(chatId) ?: return ""
        return (chat.draftMessage?.content as? TdApi.DraftMessageContentText)
            ?.text?.text ?: ""
    }

    /** 写草稿（SetChatDraftMessage；空串即清除）。 */
    suspend fun saveDraft(chatId: Long, text: String): Boolean {
        val body = text
        val draft = if (body.isBlank()) {
            null
        } else {
            TdApi.DraftMessage().apply {
                replyTo = null
                date = (System.currentTimeMillis() / 1000).toInt()
                content = TdApi.DraftMessageContentText().apply {
                    this.text = TdApi.FormattedText().apply { this.text = body }
                    linkPreviewOptions = null
                }
                effectId = 0L
                suggestedPostInfo = null
            }
        }
        val result = sendAwait(
            TdApi.SetChatDraftMessage().apply {
                this.chatId = chatId
                topicId = null
                draftMessage = draft
            },
        )
        return result is TdApi.Ok
    }

    /** 清除所有云草稿（ClearAllDraftMessages，数据与存储页用）。 */
    suspend fun clearAllDrafts(): Boolean {
        val result = sendAwait(TdApi.ClearAllDraftMessages())
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 头像与动态（0.2.8）

    /** 换头像（SetProfilePhoto，isPublic=false 改主头像；true 会被 TDLib 当成
     * fallback（备用头像）发给服务器，主头像永远不动、但回 Ok——0.2.23 根因）。
     * 成功返回 null，失败返回服务端原话。
     * 0.2.22：sendAwait 30 秒没回包回 null，原来会被当成成功（误报“头像已更新”）；
     * 现在 null 明确按失败算。 */
    suspend fun setMyProfilePhoto(filePath: String): String? {
        // 0.2.23：isPublic 必须为 false（改主头像）。true 会被 TDLib 当成
        // fallback（备用头像），主头像不动但回 Ok，之前四次全是这么白跑的。
        val asPublic = false
        val result = sendAwait(
            TdApi.SetProfilePhoto().apply {
                photo = TdApi.InputChatPhotoStatic().apply {
                    this.photo = TdApi.InputFileLocal().apply { this.path = filePath }
                }
                isPublic = asPublic
            },
        )
        CrashLogger.log(
            "avatar set result=" +
                (result?.javaClass?.simpleName ?: "null(timeout)") +
                " isPublic=$asPublic",
        )
        if (result == null) return "服务器没回包，请重试"
        return (result as? TdApi.Error)?.message
    }

    /** 自己头像大图（GetMe.profilePhoto.big）。 */
    suspend fun loadMyBigAvatarFile(): File? {
        val result = sendAwait(TdApi.GetMe())
        val me = result as? TdApi.User ?: return null
        val fileId = me.profilePhoto?.big?.id ?: 0
        if (fileId == 0) return null
        return downloadFileById(fileId)
    }

    /** 自己的进行中动态（GetChatActiveStories -> GetStory 取封面）。 */
    suspend fun loadMyStories(): List<StoryItem> {
        val me = myUserId()
        if (me == 0L) return emptyList()
        val result = sendAwait(TdApi.GetChatActiveStories().apply { chatId = me })
        val active = result as? TdApi.ChatActiveStories ?: return emptyList()
        val items = ArrayList<StoryItem>()
        // 修正：ChatActiveStories 的列表字段是 stories: StoryInfo[]；
        // list 是 StoryList（枚举对象），不能 for 循环。
        for (info in active.stories ?: emptyArray()) {
            val storyResult = sendAwait(
                TdApi.GetStory().apply {
                    storyPosterChatId = me
                    storyId = info.storyId
                    onlyLocal = false
                },
            )
            val story = storyResult as? TdApi.Story ?: continue
            val thumbId = (story.content as? TdApi.StoryContentPhoto)
                ?.photo?.sizes?.maxByOrNull { it.width }?.photo?.id ?: 0
            items.add(
                StoryItem(
                    storyId = info.storyId,
                    date = info.date.toLong(),
                    thumbFileId = thumbId,
                    isForCloseFriends = info.isForCloseFriends,
                ),
            )
        }
        return items
    }

    /** 自己的已归档动态（GetChatArchivedStories，前 20 条）。 */
    suspend fun loadMyArchivedStories(): List<StoryItem> {
        val me = myUserId()
        if (me == 0L) return emptyList()
        val result = sendAwait(
            TdApi.GetChatArchivedStories().apply {
                chatId = me
                fromStoryId = 0
                limit = 20
            },
        )
        val stories = result as? TdApi.Stories ?: return emptyList()
        return (stories.stories ?: emptyArray()).map { story ->
            val thumbId = (story.content as? TdApi.StoryContentPhoto)
                ?.photo?.sizes?.maxByOrNull { it.width }?.photo?.id ?: 0
            StoryItem(
                storyId = story.id,
                date = story.date.toLong(),
                thumbFileId = thumbId,
                isForCloseFriends = false,
            )
        }
    }

    // ------------------------------------------------------------ 账号资料扩展（0.2.8）

    /** 全局默认自动删除（GetDefaultMessageAutoDeleteTime，单位秒；0 = 关闭）。 */
    suspend fun loadAutoDeleteDefault(): Int {
        val result = sendAwait(TdApi.GetDefaultMessageAutoDeleteTime())
        return (result as? TdApi.MessageAutoDeleteTime)?.time ?: 0
    }

    /** 设全局默认自动删除（SetDefaultMessageAutoDeleteTime）。 */
    suspend fun setAutoDeleteDefault(seconds: Int): Boolean {
        val result = sendAwait(
            TdApi.SetDefaultMessageAutoDeleteTime().apply {
                messageAutoDeleteTime = TdApi.MessageAutoDeleteTime().apply { time = seconds }
            },
        )
        return result is TdApi.Ok
    }

    /** 生日（GetUserFullInfo.birthdate）。返回 (日, 月, 年)，年 0 表示不显示年份；没有返回 null。 */
    suspend fun loadBirthdate(): Triple<Int, Int, Int>? {
        val me = myUserId()
        if (me == 0L) return null
        val result = sendAwait(TdApi.GetUserFullInfo().apply { userId = me })
        val info = result as? TdApi.UserFullInfo ?: return null
        val birthdate = info.birthdate ?: return null
        return Triple(birthdate.day, birthdate.month, birthdate.year)
    }

    /** 设生日（SetBirthdate；day=0 即清除）。成功返回 null，失败返回服务端原话。 */
    suspend fun setBirthdate(day: Int, month: Int, year: Int): String? {
        val result = sendAwait(
            TdApi.SetBirthdate().apply {
                birthdate = if (day == 0) {
                    null
                } else {
                    TdApi.Birthdate().apply {
                        this.day = day
                        this.month = month
                        this.year = year
                    }
                }
            },
        )
        return (result as? TdApi.Error)?.message
    }

    /** 个人频道（GetUserFullInfo.personalChatId）。返回 (chatId, 标题)，没有返回 null。 */
    suspend fun loadPersonalChat(): Pair<Long, String>? {
        val me = myUserId()
        if (me == 0L) return null
        val result = sendAwait(TdApi.GetUserFullInfo().apply { userId = me })
        val info = result as? TdApi.UserFullInfo ?: return null
        val chatId = info.personalChatId
        if (chatId == 0L) return null
        val chat = fetchChat(chatId) ?: return Pair(chatId, "")
        return Pair(chatId, chat.title ?: "")
    }

    /** 个人频道候选（GetSuitablePersonalChats）。 */
    suspend fun loadSuitablePersonalChats(): List<PersonalChatOption> {
        val result = sendAwait(TdApi.GetSuitablePersonalChats())
        val chats = result as? TdApi.Chats ?: return emptyList()
        val options = ArrayList<PersonalChatOption>()
        for (id in chats.chatIds) {
            val chat = fetchChat(id) ?: continue
            options.add(PersonalChatOption(chatId = id, title = chat.title ?: ""))
        }
        return options
    }

    /** 设个人频道（SetPersonalChat；0 = 取消）。成功返回 null，失败返回服务端原话。 */
    suspend fun setPersonalChat(chatId: Long): String? {
        val result = sendAwait(
            TdApi.SetPersonalChat().apply { this.chatId = chatId },
        )
        return (result as? TdApi.Error)?.message
    }

    /** 商业信息（GetUserFullInfo.businessInfo）。没有开通返回全 0 的空对象。 */
    suspend fun loadBusinessInfo(): BusinessInfoData? {
        val me = myUserId()
        if (me == 0L) return null
        val result = sendAwait(TdApi.GetUserFullInfo().apply { userId = me })
        val info = result as? TdApi.UserFullInfo ?: return null
        val business = info.businessInfo ?: return BusinessInfoData()
        return BusinessInfoData(
            greetingShortcutId = business.greetingMessageSettings?.shortcutId ?: 0,
            awayShortcutId = business.awayMessageSettings?.shortcutId ?: 0,
            hasLocation = business.location != null,
            hasOpeningHours = business.openingHours != null,
            hasStartPage = business.startPage != null,
        )
    }

    /**
     * 问候语开关（SetBusinessGreetingMessageSettings）。
     * 只有账号上已有问候语设置时才能开关（shortcutId 置 0 = 关，恢复备份 id = 开）；
     * 从没设过问候语时返回提示——快捷回复须在官方客户端创建，TDLib 没有新建接口。
     */
    suspend fun setGreetingEnabled(enabled: Boolean, backupShortcutId: Int): String? {
        val me = myUserId()
        if (me == 0L) return "取不到账号信息"
        val result = sendAwait(TdApi.GetUserFullInfo().apply { userId = me })
        val info = result as? TdApi.UserFullInfo ?: return "取不到商业信息"
        val current = info.businessInfo?.greetingMessageSettings
            ?: return "尚未设置问候语，请先在官方客户端创建"
        val shortcutId = if (enabled) {
            if (current.shortcutId != 0) current.shortcutId
            else if (backupShortcutId != 0) backupShortcutId
            else return "没有可用的问候语快捷回复"
        } else {
            0
        }
        val settings = TdApi.BusinessGreetingMessageSettings().apply {
            this.shortcutId = shortcutId
            recipients = current.recipients
            inactivityDays = current.inactivityDays
        }
        val setResult = sendAwait(
            TdApi.SetBusinessGreetingMessageSettings().apply {
                greetingMessageSettings = settings
            },
        )
        return (setResult as? TdApi.Error)?.message
    }

    /** 离开消息开关（SetBusinessAwayMessageSettings），与问候语同理。 */
    suspend fun setAwayEnabled(enabled: Boolean, backupShortcutId: Int): String? {
        val me = myUserId()
        if (me == 0L) return "取不到账号信息"
        val result = sendAwait(TdApi.GetUserFullInfo().apply { userId = me })
        val info = result as? TdApi.UserFullInfo ?: return "取不到商业信息"
        val current = info.businessInfo?.awayMessageSettings
            ?: return "尚未设置离开消息，请先在官方客户端创建"
        val shortcutId = if (enabled) {
            if (current.shortcutId != 0) current.shortcutId
            else if (backupShortcutId != 0) backupShortcutId
            else return "没有可用的离开消息快捷回复"
        } else {
            0
        }
        val settings = TdApi.BusinessAwayMessageSettings().apply {
            this.shortcutId = shortcutId
            recipients = current.recipients
            schedule = current.schedule
            offlineOnly = current.offlineOnly
        }
        val setResult = sendAwait(
            TdApi.SetBusinessAwayMessageSettings().apply {
                awayMessageSettings = settings
            },
        )
        return (setResult as? TdApi.Error)?.message
    }

    /** 商业功能列表（GetBusinessFeatures，返回功能名，如 GreetingMessage / AwayMessage）。 */
    suspend fun loadBusinessFeatures(): List<String> {
        val result = sendAwait(TdApi.GetBusinessFeatures())
        val features = result as? TdApi.BusinessFeatures ?: return emptyList()
        return (features.features ?: emptyArray()).map {
            it.javaClass.simpleName.removePrefix("BusinessFeature")
        }
    }

    /** 已连接的商业机器人（GetBusinessConnectedBot）。返回 (botUserId, 名字, 连接日期秒)，没连返回 null。 */
    suspend fun loadConnectedBot(): Triple<Long, String, Long>? {
        val result = sendAwait(TdApi.GetBusinessConnectedBot())
        val info = result as? TdApi.BusinessConnectedBotInfo ?: return null
        val botUserId = info.bot?.botUserId ?: 0L
        if (botUserId == 0L) return null
        val userResult = sendAwait(TdApi.GetUser().apply { userId = botUserId })
        val user = userResult as? TdApi.User
        val name = listOf(user?.firstName ?: "", user?.lastName ?: "")
            .filter { it.isNotEmpty() }.joinToString(" ")
        return Triple(botUserId, name.ifEmpty { "机器人 $botUserId" }, info.connectionDate.toLong())
    }

    // ------------------------------------------------------------ 邮箱登录与换号（0.2.8）

    /** 设登录邮箱（SetLoginEmailAddress）。成功返回验证码信息（掩码 + 长度），失败返回 null。 */
    suspend fun setLoginEmail(email: String): TdApi.EmailAddressAuthenticationCodeInfo? {
        val result = sendAwait(
            TdApi.SetLoginEmailAddress().apply { newLoginEmailAddress = email },
        )
        return result as? TdApi.EmailAddressAuthenticationCodeInfo
    }

    /** 校验登录邮箱验证码（CheckEmailAddressVerificationCode）。 */
    suspend fun checkLoginEmailCode(code: String): Boolean {
        val result = sendAwait(
            TdApi.CheckEmailAddressVerificationCode().apply { this.code = code },
        )
        return result is TdApi.Ok
    }

    /** 重发登录邮箱验证码（SendEmailAddressVerificationCode）。 */
    suspend fun sendLoginEmailCode(): Boolean {
        val result = sendAwait(TdApi.SendEmailAddressVerificationCode())
        return result is TdApi.Ok
    }

    /** 换号发码（SendPhoneNumberCode + PhoneNumberCodeTypeChange）。失败返回 null。 */
    suspend fun sendChangePhoneCode(phone: String): TdApi.AuthenticationCodeInfo? {
        val authSettings = TdApi.PhoneNumberAuthenticationSettings().apply {
            allowFlashCall = false
            allowMissedCall = false
            isCurrentPhoneNumber = false
            hasUnknownPhoneNumber = false
            allowSmsRetrieverApi = false
            firebaseAuthenticationSettings = null
            authenticationTokens = emptyArray()
        }
        val result = sendAwait(
            TdApi.SendPhoneNumberCode().apply {
                phoneNumber = phone
                settings = authSettings
                type = TdApi.PhoneNumberCodeTypeChange()
            },
        )
        return result as? TdApi.AuthenticationCodeInfo
    }

    /** 换号验码（CheckPhoneNumberCode）。 */
    suspend fun checkChangePhoneCode(code: String): Boolean {
        val result = sendAwait(
            TdApi.CheckPhoneNumberCode().apply { this.code = code },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 设备扩展（0.2.8）

    /** 自动终止旧会话（SetInactiveSessionTtl，天数）。 */
    suspend fun setInactiveSessionTtl(days: Int): Boolean {
        val result = sendAwait(
            TdApi.SetInactiveSessionTtl().apply { inactiveSessionTtlDays = days },
        )
        return result is TdApi.Ok
    }

    /** 二维码登录（ConfirmQrCodeAuthentication）。成功返回 null，失败返回服务端原话。 */
    suspend fun confirmQrCodeLogin(link: String): String? {
        val result = sendAwait(
            TdApi.ConfirmQrCodeAuthentication().apply { this.link = link },
        )
        return (result as? TdApi.Error)?.message
    }

    /** 已屏蔽用户数（隐私页行右边显示）。 */
    suspend fun loadBlockedCount(): Int = loadBlockedSenders().size

    /** 已登录设备数（隐私页行右边显示）。 */
    suspend fun loadDevicesCount(): Int = loadActiveSessions().size

    // ------------------------------------------------------------ 文件夹扩展（0.2.8）

    /** 推荐文件夹（GetRecommendedChatFolders）。 */
    suspend fun loadRecommendedFolders(): List<TdApi.RecommendedChatFolder> {
        val result = sendAwait(TdApi.GetRecommendedChatFolders())
        val recommended = result as? TdApi.RecommendedChatFolders ?: return emptyList()
        // 修正：字段名是 chatFolders，不是 folders。
        return recommended.chatFolders?.toList() ?: emptyList()
    }

    /** 按推荐定义建文件夹（CreateChatFolder）。 */
    suspend fun createFolderFromRecommended(folder: TdApi.ChatFolder): Boolean {
        val result = sendAwait(
            TdApi.CreateChatFolder().apply { this.folder = folder },
        )
        return result is TdApi.ChatFolderInfo
    }

    /** 文件夹排序（ReorderChatFolders；主列表位置走 UpdateChatFolders 推来的值）。 */
    suspend fun reorderFolders(folderIds: IntArray): Boolean {
        val result = sendAwait(
            TdApi.ReorderChatFolders().apply {
                chatFolderIds = folderIds
                mainChatListPosition = _foldersMainPosition.value
            },
        )
        return result is TdApi.Ok
    }

    /** 文件夹标签开关（ToggleChatFolderTags；Premium 门，失败返回 false）。 */
    suspend fun toggleFolderTags(enabled: Boolean): Boolean {
        val result = sendAwait(
            TdApi.ToggleChatFolderTags().apply { areTagsEnabled = enabled },
        )
        val ok = result is TdApi.Ok
        if (ok) _foldersTagsEnabled.value = enabled
        return ok
    }

    // ------------------------------------------------------------ 流量与代理（0.2.8）

    /** 流量统计（GetNetworkStatistics，全部网络）。 */
    suspend fun loadNetworkStatistics(): NetworkUsageData? {
        val result = sendAwait(TdApi.GetNetworkStatistics().apply { onlyCurrent = false })
        val stats = result as? TdApi.NetworkStatistics ?: return null
        var sent = 0L
        var received = 0L
        val byType = LinkedHashMap<String, Long>()
        for (entry in stats.entries ?: emptyArray()) {
            when (entry) {
                is TdApi.NetworkStatisticsEntryFile -> {
                    sent += entry.sentBytes
                    received += entry.receivedBytes
                    val label = when (entry.fileType) {
                        is TdApi.FileTypePhoto -> "图片"
                        is TdApi.FileTypeVideo -> "视频"
                        is TdApi.FileTypeDocument -> "文件"
                        is TdApi.FileTypeAudio -> "音频"
                        is TdApi.FileTypeAnimation -> "动图"
                        is TdApi.FileTypeVoiceNote -> "语音"
                        is TdApi.FileTypeVideoNote -> "视频消息"
                        is TdApi.FileTypeSticker -> "贴纸"
                        is TdApi.FileTypeProfilePhoto -> "头像"
                        is TdApi.FileTypeThumbnail -> "缩略图"
                        else -> "其他"
                    }
                    byType[label] = (byType[label] ?: 0L) + entry.receivedBytes
                }
                is TdApi.NetworkStatisticsEntryCall -> {
                    sent += entry.sentBytes
                    received += entry.receivedBytes
                    byType["通话"] = (byType["通话"] ?: 0L) + entry.receivedBytes
                }
                else -> { /* 其他类型不计 */ }
            }
        }
        return NetworkUsageData(
            sentBytes = sent,
            receivedBytes = received,
            receivedByType = byType,
        )
    }

    /** 重置流量统计（ResetNetworkStatistics）。 */
    suspend fun resetNetworkStatistics(): Boolean {
        val result = sendAwait(TdApi.ResetNetworkStatistics())
        return result is TdApi.Ok
    }

    /** 代理列表（GetProxies）。 */
    suspend fun loadProxies(): List<ProxyItem> {
        val result = sendAwait(TdApi.GetProxies())
        val proxies = result as? TdApi.AddedProxies ?: return emptyList()
        return (proxies.proxies ?: emptyArray()).map { added ->
            val proxy = added.proxy
            val type = proxy?.type
            ProxyItem(
                id = added.id,
                server = proxy?.server ?: "",
                port = proxy?.port ?: 0,
                type = when (type) {
                    is TdApi.ProxyTypeSocks5 -> "socks5"
                    is TdApi.ProxyTypeHttp -> "http"
                    is TdApi.ProxyTypeMtproto -> "mtproto"
                    else -> "proxy"
                },
                username = (type as? TdApi.ProxyTypeSocks5)?.username
                    ?: (type as? TdApi.ProxyTypeHttp)?.username ?: "",
                isEnabled = added.isEnabled,
                comment = added.comment ?: "",
            )
        }
    }

    /**
     * 加代理（AddProxy）。type: socks5 / http / mtproto。
     * 成功返回 null，失败返回服务端原话。
     */
    suspend fun addProxy(
        server: String,
        port: Int,
        type: String,
        username: String,
        password: String,
        secret: String,
        enable: Boolean,
        comment: String,
    ): String? {
        val proxyType: TdApi.ProxyType = when (type) {
            "http" -> TdApi.ProxyTypeHttp().apply {
                this.username = username
                this.password = password
                httpOnly = false
            }
            "mtproto" -> TdApi.ProxyTypeMtproto().apply { this.secret = secret }
            else -> TdApi.ProxyTypeSocks5().apply {
                this.username = username
                this.password = password
            }
        }
        val result = sendAwait(
            TdApi.AddProxy().apply {
                proxy = TdApi.Proxy().apply {
                    this.server = server
                    this.port = port
                    this.type = proxyType
                }
                this.enable = enable
                this.comment = comment
            },
        )
        return if (result is TdApi.AddedProxy) null
        else (result as? TdApi.Error)?.message ?: "添加失败"
    }

    /** 启用代理（EnableProxy）。 */
    suspend fun enableProxy(proxyId: Int): Boolean {
        val result = sendAwait(
            TdApi.EnableProxy().apply { this.proxyId = proxyId },
        )
        return result is TdApi.Ok
    }

    /** 停用代理（DisableProxy）。 */
    suspend fun disableProxy(): Boolean {
        val result = sendAwait(TdApi.DisableProxy())
        return result is TdApi.Ok
    }

    /** 删除代理（RemoveProxy）。 */
    suspend fun removeProxy(proxyId: Int): Boolean {
        val result = sendAwait(
            TdApi.RemoveProxy().apply { this.proxyId = proxyId },
        )
        return result is TdApi.Ok
    }

    // ------------------------------------------------------------ 通知扩展（0.2.8）

    /** 某范围的通知例外数（GetChatNotificationSettingsExceptions；用于“开启，N 个例外”）。 */
    suspend fun loadChatNotificationExceptions(
        scope: TdApi.NotificationSettingsScope,
    ): Int {
        val targetScope = scope
        val result = sendAwait(
            TdApi.GetChatNotificationSettingsExceptions().apply {
                this.scope = targetScope
                compareSound = false
            },
        )
        return (result as? TdApi.Chats)?.totalCount ?: 0
    }

    /** 动态通知例外数（GetStoryNotificationSettingsExceptions）。 */
    suspend fun loadStoryNotificationExceptions(): Int {
        val result = sendAwait(TdApi.GetStoryNotificationSettingsExceptions())
        return (result as? TdApi.Chats)?.totalCount ?: 0
    }

    /** ScopeNotificationSettings 的全字段复制（只改指定项，其余原样带回）。
     * 修正：TDLib 1.8.71 的 ScopeNotificationSettings 只有 9 个字段，没有
     * useDefaultMuteFor / useDefaultSound / useDefaultShowPreview 等
     * “useDefault*”字段（javap 核过 AAR）；只有 muteStories 有
     * useDefaultMuteStories，改它时要把 useDefault 关掉。 */
    private fun copyScopeSettings(
        s: TdApi.ScopeNotificationSettings,
        muteStories: Boolean? = null,
        disablePinned: Boolean? = null,
    ): TdApi.ScopeNotificationSettings = TdApi.ScopeNotificationSettings().apply {
        muteFor = s.muteFor
        soundId = s.soundId
        showPreview = s.showPreview
        useDefaultMuteStories = if (muteStories != null) false else s.useDefaultMuteStories
        this.muteStories = muteStories ?: s.muteStories
        storySoundId = s.storySoundId
        showStoryPoster = s.showStoryPoster
        disablePinnedMessageNotifications = disablePinned ?: s.disablePinnedMessageNotifications
        disableMentionNotifications = s.disableMentionNotifications
    }

    /** 某范围的动态静音（muteStories）。 */
    suspend fun setScopeStoryMute(
        scope: TdApi.NotificationSettingsScope,
        muted: Boolean,
    ): Boolean {
        val current = scopeSettings(scope) ?: return false
        return setScopeSettings(scope, copyScopeSettings(current, muteStories = muted))
    }

    /** 某范围的置顶消息通知（disablePinnedMessageNotifications = !enabled）。 */
    suspend fun setScopePinnedNotifications(
        scope: TdApi.NotificationSettingsScope,
        enabled: Boolean,
    ): Boolean {
        val current = scopeSettings(scope) ?: return false
        return setScopeSettings(scope, copyScopeSettings(current, disablePinned = !enabled))
    }

    /** 某范围的置顶消息通知当前是不是开着。 */
    suspend fun isScopePinnedNotificationsEnabled(
        scope: TdApi.NotificationSettingsScope,
    ): Boolean {
        val current = scopeSettings(scope) ?: return true
        return !current.disablePinnedMessageNotifications
    }

    /** 某范围的动态当前是不是静音。 */
    suspend fun isScopeStoryMuted(scope: TdApi.NotificationSettingsScope): Boolean {
        val current = scopeSettings(scope) ?: return false
        return current.muteStories
    }

    /**
     * 回应通知设置（SetReactionNotificationSettings）。
     * soundId：用服务端下发过的最后一个值（_reactionNotificationSettings），
     * 没下发过时传 0（TDLib 里 0 = 不响；没有“默认音”的公开取值，不猜 id）。
     */
    suspend fun setReactionNotificationSettings(
        msgSource: String,
        storySource: String,
        pollSource: String,
        soundOn: Boolean,
        showPreview: Boolean,
    ): Boolean {
        val knownSoundId = _reactionNotificationSettings.value?.soundId ?: 0L
        val settings = TdApi.ReactionNotificationSettings().apply {
            messageReactionSource = reactionSourceFor(msgSource)
            storyReactionSource = reactionSourceFor(storySource)
            pollVoteSource = reactionSourceFor(pollSource)
            soundId = if (soundOn) knownSoundId else 0L
            this.showPreview = showPreview
        }
        val result = sendAwait(
            TdApi.SetReactionNotificationSettings().apply {
                notificationSettings = settings
            },
        )
        return result is TdApi.Ok
    }

    private fun reactionSourceFor(key: String): TdApi.ReactionNotificationSource = when (key) {
        "contacts" -> TdApi.ReactionNotificationSourceContacts()
        "none" -> TdApi.ReactionNotificationSourceNone()
        else -> TdApi.ReactionNotificationSourceAll()
    }

    /** 重置所有通知策略（ResetAllNotificationSettings）。 */
    suspend fun resetAllNotificationSettings(): Boolean {
        val result = sendAwait(TdApi.ResetAllNotificationSettings())
        return result is TdApi.Ok
    }

    /** 登出（LogOut）：服务端注销当前会话。之后须再调 TdLibManager.removeAccount 清本地数据。 */
    suspend fun logOut(): Boolean {
        val result = sendAwait(TdApi.LogOut())
        return result is TdApi.Ok
    }

    /**
     * 新聊天自动归档设置（Get/SetArchiveChatListSettings）。
     * 修正：TDLib 1.8.71 的 ArchiveChatListSettings 只有三个字段，没有
     * autoArchive/autoMute（javap 核过 AAR）：
     * archiveAndMuteNewChatsFromUnknownUsers（归档并静音陌生人新聊天）、
     * keepUnmutedChatsArchived、keepChatsFromFoldersArchived。
     * 直接返回整个对象，页面三开关各自改一个字段、整体写回。
     */
    suspend fun loadArchiveSettings(): TdApi.ArchiveChatListSettings? {
        val result = sendAwait(TdApi.GetArchiveChatListSettings())
        return result as? TdApi.ArchiveChatListSettings
    }

    /** 设置新聊天自动归档（整体写回，调用方先改好要改的字段）。 */
    suspend fun setArchiveSettings(settings: TdApi.ArchiveChatListSettings): Boolean {
        val result = sendAwait(
            TdApi.SetArchiveChatListSettings().apply {
                this.settings = settings
            },
        )
        return result is TdApi.Ok
    }
}
