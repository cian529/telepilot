package com.chan.telepilot.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.GlassCircleButton
import com.chan.telepilot.ui.theme.HomeBadgeStyle
import com.chan.telepilot.ui.theme.HomeChatNameStyle
import com.chan.telepilot.ui.theme.HomeFilterTabSelectedStyle
import com.chan.telepilot.ui.theme.HomeFilterTabStyle
import com.chan.telepilot.ui.theme.HomePreviewStyle
import com.chan.telepilot.ui.theme.HomeTimeStyle
import com.chan.telepilot.ui.theme.HomeTopTitleStyle
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.appBackground
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.ui.theme.liquidGlassRow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 聊天列表（0.2.2，Turrit 干净感：行与行之间没有分隔线，只用留白区分）。
 * 顶栏：CianGram 标题（0.2.8 收紧：48dp 贴顶标题，照官方紧凑度）；
 * 标题下方是搜索框（本地过滤 + 全局搜索 SearchChats/SearchPublicChats）；
 * 再下方是分类标签行（所有 / 联系人 / 群组 / 机器人 / 频道 / 陌生人，带未读角标）；
 * 右下角新建消息悬浮按钮，点开联系人选择对话框。
 * 设置和账号入口改走底部导航（设置 tab / 个人资料页），本屏不再放。
 * settings 目前只按签名保留（主题由 MainActivity 按 settings.themeMode 统一套）。
 * 0.2.8：长按对话出操作菜单（置顶/静音/归档/标已读/标未读/删除）；
 * 已归档入口（归档列表屏）；列表行显示置顶/静音图标与草稿预览。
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

/** 搜索框解析出的 t.me 链接（0.2.53）：频道/群组预览，点开带加入栏。 */
private data class LinkSearchResult(
    val chatId: Long,
    val title: String,
    /** 预览副标题：邀请链接是“ N 位成员”或简介，公开用户名为空。 */
    val subtitle: String,
    /** 邀请链接才有（进对话页点加入时走 JoinChatByInviteLink）；公开用户名为 null。 */
    val inviteLink: String?,
    val isChannel: Boolean,
    val type: ChatType,
    /**
     * 0.2.55：链接是否只创建加入申请（ChatInviteLinkInfo.createsJoinRequest）。
     * chatId == 0 的非成员预览行点开先加入，按钮文案靠它定“加入/申请加入”；
     * 公开用户名固定 false。
     */
    val createsJoinRequest: Boolean,
)

/**
 * 搜索框里是不是 t.me / telegram.me 链接，返回可解析的完整链接，否则 null。
 * 收：https://t.me/+xxx、t.me/+xxx、t.me/joinchat/xxx、t.me/<用户名>、
 * t.me/s/<用户名>（带不带 https:// 都行，末尾 ?# 参数去掉）。
 */
private fun extractTelegramLink(query: String): String? {
    val noScheme = query.trim().removePrefix("https://").removePrefix("http://")
    val host = noScheme.substringBefore("/", "")
    if (host != "t.me" && host != "telegram.me" && host != "www.t.me") return null
    val path = noScheme.substringAfter("/", "")
        .substringBefore("?").substringBefore("#").trim('/')
    if (path.isEmpty()) return null
    val first = path.substringBefore("/")
    if (first.isEmpty()) return null
    return "https://t.me/$path"
}

/**
 * 解析搜索框里的 t.me 链接（0.2.53）：邀请链接走 CheckChatInviteLink，
 * 公开用户名走 SearchPublicChat；解不开返回 null。TDLib 口径 javap 核过
 * 1.8.71：CheckChatInviteLink(inviteLink) / ChatInviteLinkInfo{chatId,
 * title, memberCount, description, type, createsJoinRequest} /
 * SearchPublicChat(username)。
 * 0.2.55：chatId == 0 不是解不开——非成员加入前拿不到 chatId（TDLib 文档
 * 原话 + 原生核实），但标题/成员数/createsJoinRequest 都在，预览行照常出；
 * 0.2.53 在这里 return null，是 0.2.54 搜不到的根因。成员（比如自己频道
 * 的创建者）chatId 正常返回，同样出预览行。
 */
private suspend fun resolveTelegramLink(
    repository: ChatRepository,
    link: String,
): LinkSearchResult? {
    val uri = Uri.parse(link)
    val segments = (uri.path ?: "").trim('/').split("/").filter { it.isNotEmpty() }
    if (segments.isEmpty()) return null
    val first = segments[0]
    return if (first.startsWith("+") || first == "joinchat") {
        val info = repository.checkInviteLink(link) ?: return null
        val subtitle = when {
            info.memberCount > 0 -> "${info.memberCount} 位成员"
            !info.description.isNullOrBlank() -> info.description ?: ""
            else -> ""
        }
        val isChannel = info.type is TdApi.InviteLinkChatTypeChannel
        LinkSearchResult(
            chatId = info.chatId,
            title = info.title ?: "",
            subtitle = subtitle,
            inviteLink = link,
            isChannel = isChannel,
            type = if (isChannel) ChatType.Channel else ChatType.Group,
            createsJoinRequest = info.createsJoinRequest,
        )
    } else {
        val username = if (first == "s" && segments.size > 1) segments[1] else first
        val chat = repository.searchPublicChat(username) ?: return null
        val type = when (val chatType = chat.type) {
            is TdApi.ChatTypeSupergroup ->
                if (chatType.isChannel) ChatType.Channel else ChatType.Group
            is TdApi.ChatTypeBasicGroup -> ChatType.Group
            is TdApi.ChatTypePrivate -> ChatType.Private
            else -> ChatType.Unknown
        }
        LinkSearchResult(
            chatId = chat.id,
            title = chat.title ?: username,
            subtitle = "",
            inviteLink = null,
            isChannel = type == ChatType.Channel,
            type = type,
            createsJoinRequest = false,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(
    client: TdLibClient,
    // 0.2.65：侧边抽屉切号用——点头像直接 manager.switchAccount(id)。
    manager: TdLibManager,
    settings: SettingsStore,
    onOpenChat: (ChatItem) -> Unit,
    // 0.2.11：右上角 ⋮ 菜单用——切换账号进账号管理页。
    onOpenAccounts: () -> Unit = {},
    // 0.2.40：顶栏 AI 图标 / + 号菜单“AI 助手”——都进同一个 AI 对话。
    onOpenAiAssistant: () -> Unit = {},
    // 0.2.40：搜索 + AI 二合一——搜索框里“问 AI：<输入>”那行点的回调，
    // 打开 AI 助手对话并把这句作为第一条消息发给 AI。
    onAskAi: (String) -> Unit = {},
    // 0.2.53：搜索框解析出的 t.me 链接结果——点开带邀请链接进对话页
    // （非成员时底部显示加入栏，点加入走 JoinChatByInviteLink）。
    // 0.2.55：第四个参数是链接的 createsJoinRequest，对话页靠它决定加入栏
    // 文案是“加入”还是“申请加入”。
    onOpenInviteLink: (chatId: Long, title: String, inviteLink: String?, createsJoinRequest: Boolean) -> Unit = { _, _, _, _ -> },
) {
    val repository = remember(client) { ChatRepository(client) }
    DisposableEffect(repository) { onDispose { repository.close() } }
    val chats by repository.chats.collectAsState()
    // 0.2.67：统一收件箱——开关（持久化，默认关）、合并列表、各号仓库、
    // 各号小头像。开着时列表用合并后的 unifiedInbox.chats；关着与原来
    // 一模一样（只读当前号的 chats）。
    val unified by settings.unifiedInboxEnabled.collectAsState()
    val accounts by manager.accounts.collectAsState()
    val unifiedInbox = rememberUnifiedInbox(manager, unified)
    val accountAvatars = rememberAccountAvatars(
        manager = manager,
        accounts = accounts,
        enabled = unified,
        refreshKey = unified,
    )
    /** 行所属账号的仓库（统一模式下按 chat.accountId 取，取不到回落当前号）。 */
    fun repoFor(chat: ChatItem): ChatRepository =
        if (unified) unifiedInbox.repositories[chat.accountId] ?: repository else repository
    // 统一模式下的基列表（过滤/角标/空状态都以它为准）。
    val displayChats = if (unified) unifiedInbox.chats else chats
    // 0.2.37：连接状态副标题——TdLibClientImpl 跟的 connectionState，之前没任何 UI 消费。
    val connectionState by client.connectionState.collectAsState()
    // 0.2.37：副标题出现/消失记一行诊断（StateFlow 只在值变化时发射，不刷屏）。
    LaunchedEffect(connectionState) {
        CrashLogger.log("ConnState subtitle: '$connectionState'")
    }
    val showUnreadBadge by settings.showUnreadBadge.collectAsState()
    // 0.2.74：只看未读——持久化开关（SettingsStore.unreadOnly），开着只显示有未读消息的对话。
    val unreadOnly by settings.unreadOnly.collectAsState()
    // 0.2.7：列表预览行数（聊天设置 2 行/3 行切换，实时生效）。
    val previewLines by settings.chatListPreviewLines.collectAsState()
    val text = rememberAppText(settings)
    // 0.2.75：本地别名——行所属号的别名（仅自己可见）；没设别名显示原标题。
    // 统一模式下行有自己的 accountId，单号模式行 accountId 为空、回落当前号。
    val aliases by settings.chatAliases.collectAsState()
    fun aliasTitle(chat: ChatItem): String {
        val owner = chat.accountId.ifEmpty { client.accountId }
        return aliases["$owner:${chat.id}"]?.takeIf { it.isNotBlank() }
            ?: chat.displayTitle(text.deletedAccount)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 0.2.65：侧边抽屉切号——ModalNavigationDrawer 包住主页 Scaffold；
    // 左边缘右滑打开，顶栏汉堡也开；点别的账号直接切（manager.switchAccount，
    // MainActivity 按 activeAccountId 重取 client，主页整体重组到新账号）。
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ChatFilter.All) }
    var showNewMessage by remember { mutableStateOf(false) }
    var longPressChat by remember { mutableStateOf<ChatItem?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ChatItem?>(null) }
    // 0.2.75：重命名对话——长按菜单“重命名”打开的对话（只改本地别名）。
    var renameTarget by remember { mutableStateOf<ChatItem?>(null) }
    // 0.2.11：右上角 ⋮ 弹出菜单（日间模式/通话/我的收藏）。
    // 0.2.66：“切换账号”已去掉——抽屉里点头像就能切，菜单里重复了。
    // 0.2.39：新建入口移到右下角 + 号弹出菜单，⋮ 菜单不再放新建项；联系人项
    // 也去掉（底部导航本来就有联系人 tab，菜单里重复了）。
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showNewGroup by remember { mutableStateOf(false) }
    // 0.2.39：新建频道 + 新联系人（右下角 + 弹出菜单、新建消息对话框里都有入口）。
    var showNewChannel by remember { mutableStateOf(false) }
    var showNewContact by remember { mutableStateOf(false) }
    // 0.2.39：右下角 + 号弹出新建菜单（新建消息/群组/频道/联系人）。
    var showNewMenu by remember { mutableStateOf(false) }
    // 0.2.68：一键已读进行中（按钮变“标读中…”、防连点）。
    var markingAll by remember { mutableStateOf(false) }
    // 0.2.11：日间/夜间切换——当前是不是深色（system 跟系统走）与上一次的夜间模式。
    val themeMode by settings.themeMode.collectAsState()
    val nightMode by settings.themeNightMode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        "light" -> false
        "dark", "pureblack" -> true
        else -> systemDark
    }
    // 0.2.56：Liquid Glass（实验功能，默认关）——顶栏 + FAB 变玻璃，列表变
    // 背景层（listHazeState 挂在 LazyColumn 上，顶栏/FAB 的 hazeChild 采它；
    // 列表内容从 FAB 下面滑过时才看得出实时模糊）。省电模式开着时模糊降级
    // 成半透明底（blurEnabled=false，Haze 画 fallbackTint）。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val listHazeState = remember { HazeState() }
    // 0.2.59：搜索入口收进顶部胶囊——独立搜索框不要了，点放大镜才进搜索。
    // searchActive 为 true 时搜索框出现并自动聚焦、弹键盘；返回键/× 先清
    // 输入、再退搜索；“问 AI”与 t.me 链接解析都在搜索结果里，不动。
    var searchActive by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(searchActive) {
        if (searchActive) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }
    BackHandler(enabled = searchActive) {
        if (query.isNotEmpty()) {
            query = ""
        } else {
            searchActive = false
            keyboardController?.hide()
        }
    }
    // 0.2.65：抽屉开着时返回键先关抽屉（后注册的 BackHandler 优先）。
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    // 全局搜索结果（SearchChats + SearchPublicChats，防抖 300ms）。
    var globalResults by remember { mutableStateOf<List<ChatItem>?>(null) }
    // 0.2.53：搜索框里的 t.me 链接解析结果（邀请链接 / 公开用户名）。
    // 私密频道没有公开用户名，普通全局搜索永远搜不到，只能走这条路。
    var linkResult by remember { mutableStateOf<LinkSearchResult?>(null) }
    // 0.2.55：chatId == 0 的预览行点开正在走 JoinChatByInviteLink 时防连点。
    var linkJoining by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            globalResults = null
            linkResult = null
            return@LaunchedEffect
        }
        delay(300)
        val link = extractTelegramLink(q)
        if (link != null) {
            // 是链接就只解析链接，不跑普通全局搜索（免得多余结果干扰）。
            linkResult = resolveTelegramLink(repository, link)
            globalResults = emptyList()
        } else {
            linkResult = null
            globalResults = repository.searchChatsGlobal(q)
        }
    }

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
    LaunchedEffect(repository, selectedFolderId, unified) {
        // 0.2.67：统一模式下文件夹是分号的、不跨号，忽略选中文件夹、只拉主列表。
        val folderId = if (unified) null else selectedFolderId
        repository.loadChats(
            if (folderId == null) TdApi.ChatListMain()
            else TdApi.ChatListFolder().apply { chatFolderId = folderId },
        )
    }

    val filtered = remember(displayChats, query, filter, unreadOnly, aliases) {
        val q = query.trim()
        displayChats.filter { chat ->
            filter.matches(chat) &&
                (!unreadOnly || chat.unreadCount > 0) &&
                (q.isEmpty() ||
                    chat.title.contains(q, ignoreCase = true) ||
                    // 0.2.75：按别名也能搜到（原名、别名都匹配）。
                    aliasTitle(chat).contains(q, ignoreCase = true) ||
                    // 0.2.42：已删号的对话按显示标题“已删除账号”也能搜到。
                    chat.displayTitle(text.deletedAccount).contains(q, ignoreCase = true) ||
                    chat.lastMessageText.contains(q, ignoreCase = true))
        }
    }
    val unreadByFilter = remember(displayChats) {
        ChatFilter.entries.associateWith { f -> displayChats.filter { f.matches(it) }.sumOf { it.unreadCount } }
    }

    // 0.2.65：抽屉包在 Scaffold 外面——抽屉是覆盖层，不进列表的 Haze 源，
    // 抽屉里不画任何 hazeChild（Haze 1.1.0 禁止同 state 源后代）。
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                AccountDrawerContent(
                    manager = manager,
                    onOpenAccounts = onOpenAccounts,
                    onCloseDrawer = { scope.launch { drawerState.close() } },
                    // 0.2.66：头像/未读只在抽屉打开时加载，每次打开都重跑一轮。
                    isOpen = drawerState.isOpen,
                )
            }
        },
    ) {
    Scaffold(
        // 0.2.60：不要底图（用户 14:40 实测：霓虹城壁纸太亮太花，亮背景透过
        // 玻璃把名字/预览的字衬花了、看不清）。背景恢复原来的深蓝灰渐变
        // appBackground（#17212B→#0E1621→#0A0F16），开玻璃/关玻璃都一样；
        // 深色底上玻璃本来就没那么显，玻璃感改靠玻璃本身做强（见 LiquidGlass.kt
        // 的 0.2.60：高光更亮更粗、折射更强、光斑更多、底色更透），不靠背景透。
        // 字体：名字已是纯白 onSurface、预览/时间是原来的次要色 onSurfaceVariant
        //（#7F91A4），在深色渐变上就是 0.2.58 已验过看得清的那套，不用改色、
        // 不用加阴影——字糊的根因是亮底图，不是字色。只换列表页，聊天页壁纸不动。
        // containerColor 本来就是透明，渐变底直接透进顶栏/底栏胶囊。
        modifier = Modifier.fillMaxSize().appBackground(),
        containerColor = Color.Transparent,
        topBar = {
            if (liquidGlass) {
                // 0.2.59：顶部玻璃胶囊（只在 Liquid Glass 开着时生效；关着保持原来顶栏）。
                // 通栏药丸（56dp 高、28dp 圆角、左右各 12dp 边距），对照片：汉堡菜单
                // （蓝三横线）+ CianGram 白字标题 + 右侧两个圆形玻璃钮（搜索放大镜、
                // 新建方框笔）。玻璃强度与 0.2.58 同款 LiquidGlassBox（强折射 + 明亮
                // 边缘高光），圆钮是轻量玻璃（不嵌套 hazeChild，见 GlassCircleButton）。
                // 汉堡开主菜单（原来 ⋮ 菜单的同一套逻辑）；搜索钮进搜索（聚焦搜索框、
                // 弹键盘）；新建钮直接开新建消息对话框。
                LiquidGlassBox(
                    hazeState = listHazeState,
                    enabled = true,
                    blurEnabled = !powerSaver,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                            .padding(start = 8.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 0.2.65：汉堡开侧边抽屉切号；⋮ 菜单挪到右侧圆钮。
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "菜单",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        // 标题 + 连接状态副标题（同原来顶栏）。
                        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(
                                "CianGram",
                                style = HomeTopTitleStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (connectionState.isNotEmpty()) {
                                Text(
                                    connectionState,
                                    style = TextStyle(fontSize = 13.sp, lineHeight = 16.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // 搜索圆钮：进搜索模式（搜索框出现、自动聚焦、弹键盘）。
                        GlassCircleButton(
                            onClick = { searchActive = true },
                            isDark = isDark,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜索",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // 新建圆钮：直接开新建消息对话框（同 + 号菜单的第一项）。
                        GlassCircleButton(
                            onClick = { showNewMessage = true },
                            isDark = isDark,
                        ) {
                            Icon(
                                imageVector = Icons.Default.BorderColor,
                                contentDescription = "新建",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // 0.2.65：⋮ 菜单（原来汉堡的位置）：锚在它外面的 Box 上
                        // （DropdownMenu 找父级 Box 定位）。
                        Box {
                            GlassCircleButton(
                                onClick = { showOverflowMenu = true },
                                isDark = isDark,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "更多",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                OverflowMenuContent(
                                    repository = repository,
                                    settings = settings,
                                    text = text,
                                    isDark = isDark,
                                    themeMode = themeMode,
                                    nightMode = nightMode,
                                    onOpenChat = onOpenChat,
                                    onDismiss = { showOverflowMenu = false },
                                )
                            }
                        }
                    }
                }
            } else {
            // 0.2.8：顶栏收紧——48dp 贴顶标题（照官方紧凑度），不用默认 64dp 的 TopAppBar。
            // 0.2.11：右上角加 ⋮ 弹出菜单（官方 5 项 + 切换账号），标题占满剩余宽度。
            // 0.2.40：顶栏贴顶——这里原来加了 statusBarsPadding()，但 Scaffold 本身已
            // 给 topBar 加过状态栏 inset，等于状态栏高度被算了两次，标题比聊天页的
            // TopAppBar 标题低约一个状态栏高度（用户 19:43 两张截图实测：聊天页标题
            // 贴着状态栏，主页标题多出一截黑空）。去掉它，只剩状态栏本身的高度。
            // 0.2.56：顶栏变玻璃（LiquidGlassBox：Haze 模糊 + AGSL 折射 + 边缘高光）。
            // 诚实说明：顶栏是固定头，列表不会从它下面滑过，背景又是静态渐变，
            // Haze 在这里几乎看不出动；玻璃感主要靠 tint 与高光。真正“列表从玻璃下
            // 模糊滑过”要把列表改成 edge-to-edge（内容顶进栏下，栏悬浮在列表上），
            // 那是下一版的活。
            LiquidGlassBox(
                hazeState = listHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
                Column(modifier = Modifier) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                        .padding(start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 0.2.65：汉堡开侧边抽屉切号。
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "菜单",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    // 0.2.9：标题必须写死颜色。0.2.8 换成自定义顶栏后不再经过 TopAppBar，
                    // TopAppBar 原来会把标题的 LocalContentColor 置成 onSurface；现在没有它，
                    // TextStyle 里又没写 color，LocalContentColor 默认是黑色，黑字落在深色底
                    // 上直接看不见（用户 0.2.8 真机反馈：只剩黑底、名字没了）。显式用 onSurface。
                    // 0.2.37：标题下加连接状态副标题（照官方：连接中.../正在刷新.../等待网络...，
                    // 连上后副标题为空、只显示标题）。标题 22sp/28dp + 副标题 13sp/16dp = 44dp，
                    // 48dp 顶栏放得下，不用改顶栏高度；⋮ 菜单照旧垂直居中。
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "CianGram",
                            style = HomeTopTitleStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (connectionState.isNotEmpty()) {
                            Text(
                                connectionState,
                                style = TextStyle(fontSize = 13.sp, lineHeight = 16.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // 0.2.40：AI 助手入口——顶栏中间空位（标题与 ⋮ 菜单之间）的星星按钮，
                    // 点开就是 AI 对话；+ 号菜单里那项也进同一个对话。
                    IconButton(onClick = onOpenAiAssistant) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = text.aiAssistant,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    // 0.2.11：⋮ 菜单锚在按钮外的 Box 上（DropdownMenu 要找父级 Box 定位）。
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "更多",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            OverflowMenuContent(
                                repository = repository,
                                settings = settings,
                                text = text,
                                isDark = isDark,
                                themeMode = themeMode,
                                nightMode = nightMode,
                                onOpenChat = onOpenChat,
                                onDismiss = { showOverflowMenu = false },
                            )
                        }
                    }
                }
            }
            }
            }
        },
        floatingActionButton = {
            // 0.2.39：右下角 + 号是新建入口，点开弹出菜单（新建消息/群组/频道/
            // 联系人）。菜单锚在 FAB 外的 Box 上（DropdownMenu 要找父级 Box 定位，
            // 与 0.2.11 的 ⋮ 菜单同款写法；FAB 在底部，菜单没有下方空间时自动弹在上方）。
            // 0.2.58：FAB 位置——Scaffold 的 floatingActionButton 槽默认就是
            // 右边距 16dp、底部 16dp；内层 Scaffold 的底边 = 外层内容底边（导航
            // 胶囊上面），所以 FAB 天然就在导航胶囊上方、与胶囊留 16dp 缝，别再
            // 挪它。用户报的“错位”真正原因是列表滑到底时最后一行顶到 FAB 下面
            // 去了（FAB 盖住行右侧的时间/角标），修在 LazyColumn 的 contentPadding
            //（底 88dp = 56dp FAB + 16dp 缝 + 16dp 呼吸），开玻璃/关玻璃都生效
            //（标准 FAB 也是 56dp）。
            Box {
                // 0.2.56：FAB 变玻璃——开着时 56dp 玻璃圆钮（Haze 模糊 + AGSL 折射
                // + 边缘高光），列表从它下面滑过、头像/文字从底下透出来，折射最
                // 看得出来；关着时原样 FloatingActionButton。
                if (liquidGlass) {
                    LiquidGlassBox(
                        hazeState = listHazeState,
                        enabled = true,
                        blurEnabled = !powerSaver,
                        shape = CircleShape,
                        modifier = Modifier.size(56.dp).clickable { showNewMenu = true },
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "新建",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                } else {
                    FloatingActionButton(onClick = { showNewMenu = true }) {
                        Icon(Icons.Default.Add, contentDescription = "新建")
                    }
                }
                DropdownMenu(
                    expanded = showNewMenu,
                    onDismissRequest = { showNewMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(text.newMessage) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Message,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showNewMenu = false
                            showNewMessage = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text.newGroup) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.GroupAdd,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showNewMenu = false
                            showNewGroup = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text.newChannel) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Campaign,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showNewMenu = false
                            showNewChannel = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text.newContact) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showNewMenu = false
                            showNewContact = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text.aiAssistant) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showNewMenu = false
                            onOpenAiAssistant()
                        },
                    )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 0.2.67：统一收件箱开关（列表顶部常驻）——开着 4 个账号的对话
            // 合并到同一个列表、按最后消息时间排序，每行带账号标识；关着
            // 只看当前账号，与原来一模一样。开关持久化，重启后保持。
            // 开着时右边显示合并后的未读总数。
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text.allAccounts,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (unified) {
                    val totalUnifiedUnread = displayChats.sumOf { it.unreadCount }
                    if (totalUnifiedUnread > 0) {
                        Text(
                            text = "$totalUnifiedUnread 条未读",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    // 0.2.68：一键已读——把 4 个账号所有会话的未读一次清掉；
                    // 后台逐号逐会话标（markAllUnifiedRead），未就绪的号跳过；
                    // 标完 Toast 报结果，顶部合并未读数随列表流自动归零。
                    TextButton(
                        onClick = {
                            scope.launch {
                                markingAll = true
                                try {
                                    val result = markAllUnifiedRead(
                                        manager,
                                        unifiedInbox.repositories,
                                    )
                                    val message = when {
                                        result.marked == 0 && result.failed == 0 &&
                                            result.skippedAccounts == 0 -> "没有未读消息"
                                        result.failed == 0 && result.skippedAccounts == 0 ->
                                            "已全部标为已读"
                                        result.failed == 0 ->
                                            "已标 ${result.marked} 个，" +
                                                "${result.skippedAccounts} 个号未就绪（可再点一次）"
                                        result.skippedAccounts == 0 ->
                                            "已标 ${result.marked} 个，${result.failed} 个失败"
                                        else ->
                                            "已标 ${result.marked} 个，${result.failed} 个失败，" +
                                                "${result.skippedAccounts} 个号未就绪"
                                    }
                                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                } finally {
                                    markingAll = false
                                }
                            }
                        },
                        enabled = !markingAll && totalUnifiedUnread > 0,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = if (markingAll) "标读中…" else text.markAllRead,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Switch(
                    checked = unified,
                    onCheckedChange = { settings.setUnifiedInboxEnabled(it) },
                )
            }
            // 0.2.59：独立搜索框不要了——只在搜索模式下出现（点顶部胶囊的放大镜），
            // 平时主页没有这条框；“问 AI”与 t.me 链接解析都在搜索结果里，不动。
            if (searchActive || query.isNotEmpty()) {
            // 0.2.2：搜索框是无边框圆角胶囊（官方样式），不要 OutlinedTextField 的描边方框。
            // 0.2.58：搜索框变玻璃——开着时包 LiquidGlassBox、容器色透明，背后的
            // 渐变透出来；关着时原样 surfaceContainerHigh。
            LiquidGlassBox(
                hazeState = listHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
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
                        focusedContainerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContainerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    // 0.2.40：搜索 + AI 二合一——收窄不做了，宽度保持原样（用户改定二合一）；
                    // 提示文字改成“搜索聊天或问 AI”（AppStrings.searchChats），有输入时
                    // 搜索结果顶部出“问 AI：<输入>”一行（见下面全局搜索块之前）。
                    modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
                    trailingIcon = {
                        // 0.2.59：搜索模式的关闭钮——先清输入、再退搜索（隐藏搜索框）。
                        if (searchActive) {
                            IconButton(onClick = {
                                query = ""
                                searchActive = false
                                keyboardController?.hide()
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "关闭搜索",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                )
            }
            }
            // 0.2.4：分类标签装进大圆角胶囊容器（官方样式）：整条深色胶囊，
            // 选中项是蓝色胶囊底 + 白字；有未读的标签带角标（选中项角标融在蓝胶囊里，
            // 未选中项角标是浅色小圆点）。角标数复用 0.2.1 的各分类未读统计（unreadByFilter）。
            // 0.2.58：筛选项容器变玻璃（同搜索框：包 LiquidGlassBox、底色透明）。
            LiquidGlassBox(
                hazeState = listHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            ) {
            Box(
                modifier = Modifier.fillMaxWidth()
                    .background(
                        if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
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
                    // 0.2.74：只看未读开关（分类胶囊条末尾；开关持久化，关着与原来一模一样）。
                    FolderChip(
                        label = text.unreadOnly,
                        selected = unreadOnly,
                        onClick = { settings.setUnreadOnly(!unreadOnly) },
                    )
                }
            }
            }
            // 0.2.5：文件夹 chips（分类胶囊条下面一行）：全部 + 各文件夹名，
            // 点了切该文件夹的对话列表（ChatListFolder），再点“全部”回主列表。
            // 0.2.67：统一模式下文件夹是分号的、不跨号，隐藏这行。
            if (!unified && folders.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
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
            // 0.2.8：已归档入口（归档列表屏，ChatListArchive）。
            // 0.2.58：开玻璃时也变卡片（与聊天行同款轻量玻璃）。
            // 0.2.59：外 padding 横向改 12dp（与聊天行同款边距）。
            Row(
                modifier = if (liquidGlass) {
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .liquidGlassRow(isDark, enabled = true)
                        .clickable { showArchived = true }
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                } else {
                    Modifier.fillMaxWidth()
                        .clickable { showArchived = true }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "已归档",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            // 0.2.40：搜索 + AI 二合一——有输入时在搜索结果顶部加一行“问 AI：<输入>”
            //（带 AI 星星图标），点开 AI 助手对话并把这句作为第一条消息发给 AI；
            // 没输入时不显示，就是现在的样子。
            val trimmedQuery = query.trim()
            if (trimmedQuery.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { onAskAi(trimmedQuery) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "${text.aiAskPrefix}$trimmedQuery",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 0.2.53：搜索框解析出的 t.me 链接（频道/群组预览），在全局搜索上面。
            // 点开进对话页，非成员时底部显示加入栏（邀请链接走 JoinChatByInviteLink）。
            val link = linkResult
            if (query.trim().isNotEmpty() && link != null) {
                // 0.2.55：chatId == 0 的预览行（非成员，加入前拿不到 chatId）——
                // 点开先走 JoinChatByInviteLink，成功拿到 chatId 再进对话；
                // 申请/被拒/机器人验证都给反馈，别静默。成员（chatId 非 0）直接进对话。
                val onLinkClick: () -> Unit = {
                    if (link.chatId != 0L) {
                        onOpenInviteLink(link.chatId, link.title, link.inviteLink, link.createsJoinRequest)
                    } else {
                        val invite = link.inviteLink
                        if (invite != null && !linkJoining) {
                            linkJoining = true
                            scope.launch {
                                when (val outcome = repository.joinChatByInviteLink(invite)) {
                                    is ChatRepository.JoinOutcome.Done -> when (val r = outcome.result) {
                                        is TdApi.ChatJoinResultSuccess -> {
                                            Toast.makeText(context, text.joinSuccess, Toast.LENGTH_SHORT).show()
                                            onOpenInviteLink(r.chatId, link.title, invite, link.createsJoinRequest)
                                        }
                                        is TdApi.ChatJoinResultRequestSent -> {
                                            Toast.makeText(context, text.joinRequestSent, Toast.LENGTH_SHORT).show()
                                        }
                                        is TdApi.ChatJoinResultDeclined -> {
                                            Toast.makeText(context, text.joinDeclined, Toast.LENGTH_SHORT).show()
                                        }
                                        is TdApi.ChatJoinResultGuardBotApprovalRequired -> {
                                            val bot = repository.openGuardBotChat(r.botUserId)
                                            if (bot != null) {
                                                onOpenChat(
                                                    ChatItem(
                                                        id = bot.chatId,
                                                        title = bot.title,
                                                        lastMessageText = "",
                                                        lastMessageTime = 0L,
                                                        unreadCount = 0,
                                                        avatarFileId = 0,
                                                        isChannel = false,
                                                    ),
                                                )
                                            } else {
                                                Toast.makeText(context, text.guardBotOpenFailed, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                    is ChatRepository.JoinOutcome.Failed -> {
                                        Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                                linkJoining = false
                            }
                        }
                    }
                }
                Text(
                    text = "链接",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                ChatRow(
                    chat = ChatItem(
                        id = link.chatId,
                        title = link.title,
                        lastMessageText = link.subtitle,
                        lastMessageTime = 0L,
                        unreadCount = 0,
                        avatarFileId = 0,
                        isChannel = link.isChannel,
                        type = link.type,
                    ),
                    repository = repository,
                    showUnreadBadge = showUnreadBadge,
                    previewLines = previewLines,
                    text = text,
                    onClick = onLinkClick,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            // 0.2.8：全局搜索结果（搜标题 + 公开用户名），在本地结果上面。
            val global = globalResults
            if (query.trim().isNotEmpty() && global != null) {
                if (global.isNotEmpty()) {
                    Text(
                        text = "全局搜索",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    for (chat in global) {
                        ChatRow(
                            chat = chat,
                            repository = repository,
                            showUnreadBadge = showUnreadBadge,
                            previewLines = previewLines,
                            text = text,
                            onClick = { onOpenChat(chat) },
                            aliasTitle = aliasTitle(chat),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (displayChats.isEmpty()) text.noChats else text.noMatchingChats,
                        // 0.2.6：空状态文案跟预览一样 15sp。
                        style = HomePreviewStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // 0.2.56：列表是 Haze 的背景层（Modifier.haze(listHazeState)）——
                // 顶栏/FAB 的 hazeChild 采的就是它。列表内容从 FAB 下面滑过时，
                // FAB 的玻璃里能看到模糊的头像/文字。开关关着时 haze 不画东西，
                // 列表与原来一模一样。
                LazyColumn(
                    modifier = Modifier.fillMaxSize().then(
                        if (liquidGlass) Modifier.haze(listHazeState) else Modifier,
                    ),
                    // 0.2.58：底部留 88dp 给悬浮 + 号（56dp FAB + 16dp 与导航胶囊的
                    // 缝 + 16dp 呼吸）——滑到底时最后一行停在 FAB 上面，不再被盖住。
                    // 开玻璃/关玻璃都生效（标准 FAB 也是 56dp）。
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    // 0.2.67：key 带上账号——两个号可能有相同 chatId（各号独立编号），
                    // 只按 id 作 key 会在合并列表里撞 key。
                    items(filtered, key = { "${it.accountId}:${it.id}" }) { chat ->
                        ChatRow(
                            chat = chat,
                            // 0.2.67：行头像按行所属号的仓库解析（头像 fileId 是分号的）。
                            repository = repoFor(chat),
                            showUnreadBadge = showUnreadBadge,
                            previewLines = previewLines,
                            text = text,
                            onClick = { onOpenChat(chat) },
                            onLongClick = { longPressChat = chat },
                            // 0.2.75：设了本地别名时行标题显示别名。
                            aliasTitle = aliasTitle(chat),
                            // 0.2.56：每行轻量玻璃（半透明底 + 细高光，不走 Haze）。
                            liquidGlass = liquidGlass,
                            isDark = isDark,
                            // 0.2.67：统一收件箱——行上的账号标识（小头像/色点），
                            // 单号模式不传、不画。
                            accountColor = if (unified) {
                                accountColorFor(accounts, chat.accountId)
                            } else {
                                null
                            },
                            accountAvatarFile = if (unified) {
                                accountAvatars[chat.accountId]
                            } else {
                                null
                            },
                        )
                    }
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
            // 0.2.39：对话框里也有新建频道/新联系人入口（空状态不再是死胡同）。
            onNewChannel = {
                showNewMessage = false
                showNewChannel = true
            },
            onNewContact = {
                showNewMessage = false
                showNewContact = true
            },
            // 0.2.61：新建弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            liquidGlass = liquidGlass,
            isDark = isDark,
        )
    }

    // 0.2.11：新建群组（选联系人 + 起名字，真 CreateNewBasicGroupChat）。
    if (showNewGroup) {
        NewGroupDialog(
            repository = repository,
            text = text,
            onDismiss = { showNewGroup = false },
            onOpenChat = { chat ->
                showNewGroup = false
                onOpenChat(chat)
            },
            // 0.2.61：新建弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            liquidGlass = liquidGlass,
            isDark = isDark,
        )
    }

    // 0.2.39：新建频道（频道名 + 简介，真 CreateNewSupergroupChat）。
    if (showNewChannel) {
        NewChannelDialog(
            repository = repository,
            text = text,
            onDismiss = { showNewChannel = false },
            onOpenChat = { chat ->
                showNewChannel = false
                onOpenChat(chat)
            },
            // 0.2.61：新建弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            liquidGlass = liquidGlass,
            isDark = isDark,
        )
    }

    // 0.2.39：新联系人（名字 + 手机号，真 ImportContacts）。
    if (showNewContact) {
        NewContactDialog(
            repository = repository,
            text = text,
            onDismiss = { showNewContact = false },
            onOpenChat = { chat ->
                showNewContact = false
                onOpenChat(chat)
            },
            // 0.2.61：新建弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            liquidGlass = liquidGlass,
            isDark = isDark,
        )
    }

    // 0.2.8：长按对话的操作菜单。
    val pressed = longPressChat
    if (pressed != null) {
        ChatLongPressMenu(
            chat = pressed,
            // 0.2.67：置顶/静音/归档/标已读/删除都要走行所属号的仓库。
            repository = repoFor(pressed),
            text = text,
            onDismiss = { longPressChat = null },
            onDelete = { deleteTarget = it },
            // 0.2.75：菜单标题显示别名；重命名走重命名弹窗。
            displayTitle = aliasTitle(pressed),
            onRename = { renameTarget = it; longPressChat = null },
        )
    }

    // 0.2.75：重命名对话——只改本地别名（SettingsStore.setChatAlias），
    // 留空恢复原名；保存后 Toast 报结果。
    val toRename = renameTarget
    if (toRename != null) {
        val renameOwner = toRename.accountId.ifEmpty { client.accountId }
        RenameChatDialog(
            chat = toRename,
            currentAlias = aliases["$renameOwner:${toRename.id}"] ?: "",
            text = text,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                settings.setChatAlias(renameOwner, toRename.id, name)
                renameTarget = null
                Toast.makeText(context, text.renameDone, Toast.LENGTH_SHORT).show()
            },
        )
    }

    // 0.2.8：删除对话二次确认（DeleteChatHistory；删了本地记录，勾“同时删除对方的”才撤回）。
    val toDelete = deleteTarget
    if (toDelete != null) {
        var revoke by remember(toDelete.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除对话？") },
            text = {
                Column {
                    // 0.2.42：已删号的对话标题显示“已删除账号”，不用空名。
                    // 0.2.75：设了别名时按别名显示。
                    Text("删除与“${aliasTitle(toDelete)}”的对话记录？")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = revoke,
                            onCheckedChange = { revoke = it },
                        )
                        Text(
                            text = "同时删除对方的记录（撤回）",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    longPressChat = null
                    scope.launch {
                        // 0.2.67：删除走行所属号的仓库（repoFor 按 accountId 取）。
                        val ok = repoFor(toDelete).deleteChat(toDelete.id, revoke)
                        Toast.makeText(
                            context,
                            if (ok) "已删除" else "删除失败",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    // 0.2.8：已归档列表屏。
    if (showArchived) {
        ArchivedChatsScreen(
            repository = repository,
            text = text,
            onBack = { showArchived = false },
            onOpenChat = { chat ->
                showArchived = false
                onOpenChat(chat)
            },
        )
    }
}

/** 长按对话的操作菜单（Dialog 形式，比锚定 DropdownMenu 稳妥）。 */
@Composable
private fun ChatLongPressMenu(
    chat: ChatItem,
    repository: ChatRepository,
    text: AppText,
    onDismiss: () -> Unit,
    onDelete: (ChatItem) -> Unit,
    // 0.2.75：显示标题（设了别名就是别名，调用方算好）；重命名打开重命名弹窗。
    displayTitle: String,
    onRename: (ChatItem) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun act(label: String, block: suspend () -> Boolean) {
        scope.launch {
            val ok = block()
            Toast.makeText(
                context,
                if (ok) "$label 成功" else "$label 失败",
                Toast.LENGTH_SHORT,
            ).show()
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(displayTitle) },
        text = {
            Column {
                ChatMenuRow(
                    label = if (chat.isPinned) "取消置顶" else "置顶",
                    onClick = { act(if (chat.isPinned) "取消置顶" else "置顶") {
                        repository.toggleChatPin(chat.id, !chat.isPinned)
                    } },
                )
                ChatMenuRow(
                    label = if (chat.isMuted) "取消静音" else "静音",
                    onClick = { act(if (chat.isMuted) "取消静音" else "静音") {
                        repository.setChatMuted(chat.id, !chat.isMuted)
                    } },
                )
                ChatMenuRow(
                    label = if (chat.isArchived) "取消归档" else "归档",
                    onClick = { act(if (chat.isArchived) "取消归档" else "归档") {
                        repository.setChatArchived(chat.id, !chat.isArchived)
                    } },
                )
                ChatMenuRow(
                    label = "标为已读",
                    onClick = {
                        repository.markChatRead(chat.id)
                        Toast.makeText(context, "已标为已读", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                )
                ChatMenuRow(
                    label = "标为未读",
                    onClick = { act("标为未读") { repository.markChatUnread(chat.id, true) } },
                )
                // 0.2.75：重命名——只改本地别名（仅自己可见），留空恢复原名。
                ChatMenuRow(
                    label = text.renameChat,
                    onClick = { onRename(chat) },
                )
                ChatMenuRow(
                    label = "删除对话",
                    danger = true,
                    onClick = { onDelete(chat) },
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 重命名对话（0.2.75）：只改本地别名，仅自己可见；留空恢复原名。 */
@Composable
private fun RenameChatDialog(
    chat: ChatItem,
    currentAlias: String,
    text: AppText,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(chat.id) { mutableStateOf(currentAlias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text.renameChatTitle) },
        text = {
            Column {
                Text(
                    text = text.renameChatHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(chat.displayTitle(text.deletedAccount)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }) { Text(text.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text.cancel) }
        },
    )
}

@Composable
private fun ChatMenuRow(
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (danger) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}

/** 已归档列表屏（ChatListArchive 一次性拉取）。 */
@Composable
private fun ArchivedChatsScreen(
    repository: ChatRepository,
    text: AppText,
    onBack: () -> Unit,
    onOpenChat: (ChatItem) -> Unit,
) {
    var archived by remember { mutableStateOf<List<ChatItem>?>(null) }
    LaunchedEffect(repository) {
        archived = repository.loadChatListOnce(TdApi.ChatListArchive())
    }
    SettingsSubPageScaffold(title = "已归档", onBack = onBack) {
        when (val list = archived) {
            null -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            else -> {
                if (list.isEmpty()) {
                    Text(
                        text = "没有已归档的对话",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    for (chat in list) {
                        ChatRow(
                            chat = chat,
                            repository = repository,
                            showUnreadBadge = true,
                            previewLines = 2,
                            text = text,
                            onClick = { onOpenChat(chat) },
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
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

/**
 * 新建消息：联系人选择对话框。点一人 → openPrivateChat，成功进对话，失败 Toast。
 * 0.2.39：顶部常驻新建频道 / 新联系人两个入口——没联系人时也不再是死胡同
 * （用户 0.2.38 反馈：空状态只有“暂无联系人”+ 取消，哪也去不了）。
 */
/**
 * 主菜单内容（0.2.59：从顶栏抽出来——玻璃胶囊的汉堡与原来顶栏的 ⋮ 共用同一套菜单）。
 * 调用方自己包 DropdownMenu（锚点不同：汉堡在左、⋮ 在右）。
 */
@Composable
private fun OverflowMenuContent(
    repository: ChatRepository,
    settings: SettingsStore,
    text: AppText,
    isDark: Boolean,
    themeMode: String,
    nightMode: String,
    onOpenChat: (ChatItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 1. 日间/夜间：深色时显示“日间模式”（切过去），浅色时显示“夜间模式”。
    // 切到夜间恢复上一次的夜间模式（dark/pureblack，默认 dark）；切到日间
    // 前先把当前夜间模式记下来，下次切回不用重新选。
    // 0.2.15：只换模式，不换壁纸（主题配壁纸已整个拿掉）。
    DropdownMenuItem(
        text = {
            Text(if (isDark) text.dayMode else text.nightMode)
        },
        leadingIcon = {
            Icon(
                imageVector = if (isDark) {
                    Icons.Default.WbSunny
                } else {
                    Icons.Default.DarkMode
                },
                contentDescription = null,
            )
        },
        onClick = {
            onDismiss()
            if (isDark) {
                if (themeMode == "dark" || themeMode == "pureblack") {
                    settings.setThemeNightMode(themeMode)
                }
                settings.setThemeMode("light")
            } else {
                settings.setThemeMode(nightMode)
            }
        },
    )
    // 2. 通话：还没做（以后再做的大件），如实说即将推出，不做假入口。
    DropdownMenuItem(
        text = { Text(text.calls) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = null,
            )
        },
        onClick = {
            onDismiss()
            Toast.makeText(
                context,
                "通话功能${text.comingSoon}",
                Toast.LENGTH_SHORT,
            ).show()
        },
    )
    // 3. 我的收藏：打开自己的收藏对话（Saved Messages = 和自己的私聊）。
    DropdownMenuItem(
        text = { Text(text.savedMessages) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = null,
            )
        },
        onClick = {
            onDismiss()
            scope.launch {
                val me = repository.loadMe()
                if (me == null) {
                    Toast.makeText(
                        context,
                        text.openSavedFailed,
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@launch
                }
                val chatId = repository.openPrivateChat(me.userId)
                if (chatId == null) {
                    Toast.makeText(
                        context,
                        text.openSavedFailed,
                        Toast.LENGTH_SHORT,
                    ).show()
                    return@launch
                }
                // 正常应从服务端拿到真 ChatItem；拿不到才用兜底项进对话。
                val item = repository.chatItem(chatId) ?: ChatItem(
                    id = chatId,
                    title = text.savedMessages,
                    lastMessageText = "",
                    lastMessageTime = 0,
                    unreadCount = 0,
                    avatarFileId = 0,
                    isChannel = false,
                    type = ChatType.Private,
                    isContact = true,
                )
                onOpenChat(item)
            }
        },
    )
}

@Composable
private fun NewMessageDialog(
    repository: ChatRepository,
    text: AppText,
    onDismiss: () -> Unit,
    onOpenChat: (ChatItem) -> Unit,
    onNewChannel: () -> Unit,
    onNewContact: () -> Unit,
    // 0.2.61：玻璃开关 + 深浅（调用方 ChatListScreen 传下来）。
    liquidGlass: Boolean,
    isDark: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<ContactItem>?>(null) }

    LaunchedEffect(repository) {
        contacts = repository.loadContacts()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(text.newMessage) },
        text = {
            if (liquidGlass) DialogBlurBehindEffect()
            val list = contacts
            when {
                list == null -> Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                list.isEmpty() -> Column(modifier = Modifier.fillMaxWidth()) {
                    Text("暂无联系人")
                    Spacer(modifier = Modifier.height(16.dp))
                    NewMessageEntryRow(
                        icon = Icons.Default.Campaign,
                        label = text.newChannel,
                        onClick = onNewChannel,
                    )
                    NewMessageEntryRow(
                        icon = Icons.Default.PersonAdd,
                        label = text.newContact,
                        onClick = onNewContact,
                    )
                }
                else -> LazyColumn {
                    item {
                        NewMessageEntryRow(
                            icon = Icons.Default.Campaign,
                            label = text.newChannel,
                            onClick = onNewChannel,
                        )
                    }
                    item {
                        NewMessageEntryRow(
                            icon = Icons.Default.PersonAdd,
                            label = text.newContact,
                            onClick = onNewContact,
                        )
                    }
                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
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

/** 新建消息对话框里的入口行（新建频道 / 新联系人）：图标 + 文字，点进对应流程。 */
@Composable
private fun NewMessageEntryRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(
    chat: ChatItem,
    repository: ChatRepository,
    showUnreadBadge: Boolean,
    previewLines: Int = 2,
    text: AppText,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    // 0.2.75：本地别名——调用方算好的显示标题（设了别名就是别名）；不传显示原标题。
    aliasTitle: String? = null,
    // 0.2.56：轻量玻璃——开着时每行半透明底 + 细高光（不走 Haze、不走着色器，
    // 滑动不卡）；关着时下面 modifier 与原来一模一样。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
    // 0.2.67：统一收件箱——行上的账号标识（小头像/色点），只在统一模式下传；
    // 单号模式两个都是 null，不画。accountAvatarFile 是该号自己的头像文件
    //（rememberAccountAvatars 取的），有就画小头像，没有画色点。
    accountColor: Color? = null,
    accountAvatarFile: File? = null,
) {
    // 0.2.2：行与行之间没有分隔线（官方/Turrit 样式），只用 12dp 纵向留白区分。
    // 0.2.56：开玻璃时改成卡片——外 padding 留出行与行的 8dp 缝，内 padding 放内容。
    // 0.2.59：按效果图，行左右各留 12dp 边距（与顶栏胶囊、底栏胶囊同款），
    // 外 padding（12dp, 4dp）+ 内 padding（16dp, 8dp）；内容比原来靠里 16dp，
    // 正好是胶囊的内边距，头像不再贴胶囊边。
    Row(
        modifier = if (liquidGlass) {
            Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .liquidGlassRow(isDark, enabled = true)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp)
        } else {
            Modifier.fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 0.2.67：头像右下角的账号标识（统一模式才有）：有小头像画 14dp
        // 小头像（没解出来画首字母圆块兜底），没有画 12dp 色点；描边用
        // surface 色把角标和大头像隔开。单号模式不画，与原来一模一样。
        Box(modifier = Modifier.size(48.dp)) {
            AvatarImage(chat = chat, repository = repository, size = 48.dp)
            if (accountAvatarFile != null || accountColor != null) {
                // 外圈 18dp、内图 14dp：2dp 描边环露在外面，小头像/色点在里面。
                Box(
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        .background(
                            accountColor ?: MaterialTheme.colorScheme.surface,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val avatarFile = accountAvatarFile
                    if (avatarFile != null) {
                        AvatarImage(
                            file = avatarFile,
                            name = "",
                            size = 14.dp,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            // 0.2.10：名字行改左对齐——之前用 SpaceBetween，置顶/静音图标和 4dp
            // Spacer 也算一个孩子，空闲空间被均分到图标与名字之间的缝里，名字就被
            // 顶到了中间、离头像老远（无图标的行反而是贴左的）。改 Start 后图标紧贴
            // 名字前面，名字 Text 用 weight(1f) 占满剩余宽度把时间顶到最右，文字
            // 从 Text 左边缘起、和下面预览同一起始位置，和官方 Telegram 一样。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 0.2.8：置顶/静音图标（名字前面）。
                if (chat.isPinned) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "已置顶",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                if (chat.isMuted) {
                    Icon(
                        imageVector = Icons.Default.VolumeOff,
                        contentDescription = "已静音",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    // 0.2.42：已删号的对话显示“已删除账号”，不用空标题。
                    // 0.2.75：设了本地别名时显示别名。
                    text = aliasTitle ?: chat.displayTitle(text.deletedAccount),
                    // 0.2.6：聊天名字放大到 17sp（加粗不变）。
                    style = HomeChatNameStyle,
                    // 0.2.2：名字显式白色（深色底上要看得清），预览显式浅灰。
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // 0.2.10：占满剩余宽度（fill=true）+ 显式左对齐，名字贴头像。
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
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
                // 0.2.8：有草稿时预览显示“草稿：…”（蓝色字）。
                val hasDraft = chat.draftText.isNotBlank()
                Text(
                    text = if (hasDraft) "草稿：${chat.draftText}" else chat.lastMessageText,
                    // 0.2.6：最后一条消息预览放大到 15sp。
                    // 0.2.7：预览行数走聊天设置（2 行/3 行），行数少时一行也行。
                    style = HomePreviewStyle,
                    color = if (hasDraft) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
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

/**
 * 新建群组对话框（0.2.11）：上面填群组名，下面多选联系人，点“创建”调真接口
 * CreateNewBasicGroupChat（TDLib 1.8.71，AAR + javap 核对过：userIds + title +
 * messageAutoDeleteTime，返回 CreatedBasicGroupChat.chatId）。成功进新群组对话，
 * 失败 Toast 服务端原话以外的“创建群组失败”（仓库层已打日志）。不升级超级群组——
 * 官方也是先建普通群组，需要再升级。
 */
@Composable
private fun NewGroupDialog(
    repository: ChatRepository,
    text: AppText,
    onDismiss: () -> Unit,
    onOpenChat: (ChatItem) -> Unit,
    // 0.2.61：玻璃开关 + 深浅（调用方 ChatListScreen 传下来）。
    liquidGlass: Boolean,
    isDark: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupName by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<ContactItem>?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var creating by remember { mutableStateOf(false) }

    LaunchedEffect(repository) {
        contacts = repository.loadContacts()
    }

    AlertDialog(
        onDismissRequest = { if (!creating) onDismiss() },
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(text.newGroup) },
        text = {
            if (liquidGlass) DialogBlurBehindEffect()
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    placeholder = { Text(text.groupNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = text.selectMembers,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                val list = contacts
                when {
                    list == null -> Box(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                    list.isEmpty() -> Text(
                        text = "暂无联系人",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                    else -> LazyColumn(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                        items(list, key = { it.userId }) { contact ->
                            val selected = contact.userId in selectedIds
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (selected) {
                                            selectedIds - contact.userId
                                        } else {
                                            selectedIds + contact.userId
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = {
                                        selectedIds = if (selected) {
                                            selectedIds - contact.userId
                                        } else {
                                            selectedIds + contact.userId
                                        }
                                    },
                                )
                                AvatarImage(
                                    chat = contact.toChatItem(contact.userId),
                                    repository = repository,
                                    size = 40.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = contact.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !creating,
                onClick = {
                    val name = groupName.trim()
                    if (name.isEmpty()) {
                        Toast.makeText(context, text.groupNameEmpty, Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    if (selectedIds.isEmpty()) {
                        Toast.makeText(context, text.noMembersSelected, Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    creating = true
                    scope.launch {
                        val chatId = repository.createBasicGroup(
                            selectedIds.toLongArray(),
                            name,
                        )
                        creating = false
                        if (chatId == null) {
                            Toast.makeText(context, text.groupCreateFailed, Toast.LENGTH_SHORT)
                                .show()
                            return@launch
                        }
                        val item = repository.chatItem(chatId) ?: ChatItem(
                            id = chatId,
                            title = name,
                            lastMessageText = "",
                            lastMessageTime = 0,
                            unreadCount = 0,
                            avatarFileId = 0,
                            isChannel = false,
                            type = ChatType.Group,
                        )
                        Toast.makeText(context, text.groupCreated, Toast.LENGTH_SHORT).show()
                        onOpenChat(item)
                    }
                },
            ) { Text("创建") }
        },
        dismissButton = {
            TextButton(
                enabled = !creating,
                onClick = onDismiss,
            ) { Text(text.cancel) }
        },
    )
}

/**
 * 新建频道对话框（0.2.39）：频道名 + 简介（可选），建私密频道
 * CreateNewSupergroupChat（TDLib 1.8.71，AAR + javap 核对过：title + isForum +
 * isChannel + description + location + messageAutoDeleteTime + forImport，
 * 直接返回 TdApi.Chat，没有 CreatedSupergroupChat 这个类）。成功进频道对话，
 * 失败 Toast。公开频道/用户名那套不做。
 */
@Composable
private fun NewChannelDialog(
    repository: ChatRepository,
    text: AppText,
    onDismiss: () -> Unit,
    onOpenChat: (ChatItem) -> Unit,
    // 0.2.61：玻璃开关 + 深浅（调用方 ChatListScreen 传下来）。
    liquidGlass: Boolean,
    isDark: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var channelName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!creating) onDismiss() },
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(text.newChannel) },
        text = {
            if (liquidGlass) DialogBlurBehindEffect()
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = channelName,
                    onValueChange = { channelName = it },
                    placeholder = { Text(text.channelNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = { Text(text.channelDescriptionHint) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !creating,
                onClick = {
                    val name = channelName.trim()
                    if (name.isEmpty()) {
                        Toast.makeText(context, text.channelNameEmpty, Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    creating = true
                    scope.launch {
                        val chatId = repository.createChannel(name, description.trim())
                        creating = false
                        if (chatId == null) {
                            Toast.makeText(context, text.channelCreateFailed, Toast.LENGTH_SHORT)
                                .show()
                            return@launch
                        }
                        val item = repository.chatItem(chatId) ?: ChatItem(
                            id = chatId,
                            title = name,
                            lastMessageText = "",
                            lastMessageTime = 0,
                            unreadCount = 0,
                            avatarFileId = 0,
                            isChannel = true,
                            type = ChatType.Channel,
                        )
                        Toast.makeText(context, text.channelCreated, Toast.LENGTH_SHORT).show()
                        onOpenChat(item)
                    }
                },
            ) { Text("创建") }
        },
        dismissButton = {
            TextButton(
                enabled = !creating,
                onClick = onDismiss,
            ) { Text(text.cancel) }
        },
    )
}

/**
 * 新联系人对话框（0.2.39）：名字 + 手机号（默认 +86 前缀，整串可改），调真接口
 * ImportContacts（TDLib 1.8.71，AAR + javap 核对过：入参是 ImportedContact，
 * 不是 Contact；返回 ImportedContacts.userIds）。成功清联系人缓存（仓库层已做，
 * 下次进新建消息/新建群组/联系人 tab 都能看到新人），然后进与新联系人的对话；
 * 开聊失败也只 Toast 已添加、不报错。失败 Toast。
 */
@Composable
private fun NewContactDialog(
    repository: ChatRepository,
    text: AppText,
    onDismiss: () -> Unit,
    onOpenChat: (ChatItem) -> Unit,
    // 0.2.61：玻璃开关 + 深浅（调用方 ChatListScreen 传下来）。
    liquidGlass: Boolean,
    isDark: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("+86 ") }
    var adding by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!adding) onDismiss() },
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(text.newContact) },
        text = {
            if (liquidGlass) DialogBlurBehindEffect()
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(text.contactNameHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    placeholder = { Text(text.contactPhoneHint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !adding,
                onClick = {
                    val contactName = name.trim()
                    if (contactName.isEmpty()) {
                        Toast.makeText(context, text.contactNameEmpty, Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    // 号码归一化：只留 + 与数字；空串、没 +、太短都算格式不对。
                    val normalized = phone.filter { it.isDigit() || it == '+' }
                    if (normalized.isEmpty()) {
                        Toast.makeText(context, text.contactPhoneEmpty, Toast.LENGTH_SHORT).show()
                        return@TextButton
                    }
                    if (!normalized.startsWith("+") || normalized.length < 8 ||
                        !normalized.drop(1).all { it.isDigit() }
                    ) {
                        Toast.makeText(context, text.contactPhoneInvalid, Toast.LENGTH_SHORT)
                            .show()
                        return@TextButton
                    }
                    adding = true
                    scope.launch {
                        val userId = repository.importContact(normalized, contactName, "")
                        adding = false
                        if (userId == null) {
                            Toast.makeText(context, text.contactAddFailed, Toast.LENGTH_SHORT)
                                .show()
                            return@launch
                        }
                        Toast.makeText(context, text.contactAdded, Toast.LENGTH_SHORT).show()
                        val chatId = repository.openPrivateChat(userId)
                        if (chatId == null) {
                            onDismiss()
                            return@launch
                        }
                        onOpenChat(
                            ContactItem(
                                userId = userId,
                                name = contactName,
                                phone = normalized,
                                avatarFileId = 0,
                                isBot = false,
                            ).toChatItem(chatId),
                        )
                    }
                },
            ) { Text("添加") }
        },
        dismissButton = {
            TextButton(
                enabled = !adding,
                onClick = onDismiss,
            ) { Text(text.cancel) }
        },
    )
}
