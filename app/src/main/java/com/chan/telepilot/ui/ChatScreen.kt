package com.chan.telepilot.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.drinkless.tdlib.TdApi
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.chan.telepilot.ai.AiChatClient
import com.chan.telepilot.ai.AiChatMessage
import com.chan.telepilot.ai.AiKeyStore
import com.chan.telepilot.ai.AiOutcome
import com.chan.telepilot.ai.AiProvider
import com.chan.telepilot.ai.CloudflareClient
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactData
import com.chan.telepilot.data.LinkPreviewData
import com.chan.telepilot.data.LocationData
import com.chan.telepilot.data.PollData
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.tdlib.ChatRepository.MemberRole
import com.chan.telepilot.tdlib.ChatRepository.SupergroupMember
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.theme.BubbleColors
import com.chan.telepilot.ui.theme.ChatBodyStyle
import com.chan.telepilot.ui.theme.chatBodyStyle
import com.chan.telepilot.ui.theme.chatQuotePreviewStyle
import com.chan.telepilot.ui.theme.ChatDateCapsuleStyle
import com.chan.telepilot.ui.theme.ChatPinnedPreviewStyle
import com.chan.telepilot.ui.theme.ChatQuoteNameStyle
import com.chan.telepilot.ui.theme.ChatQuotePreviewStyle
import com.chan.telepilot.ui.theme.ChatSenderNameStyle
import com.chan.telepilot.ui.theme.ChatTimeStyle
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.GlassCircleButton
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.ui.theme.liquidGlassRow
import com.chan.telepilot.ui.theme.SenderNameColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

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
 * 附件按钮用 GetMultipleContents 多选图 -> MediaRepository.sendPhoto（单张）/
 * sendPhotoAlbum（多张相册）。
 */
/** 0.2.41：录音中的界面态——秒数 + 手指是否已上滑到取消区。 */
private data class VoiceRecordingUiState(
    val seconds: Int,
    val cancelArmed: Boolean,
)

// 0.2.42：守卫机器人私聊自动跳转守卫——每个群的每次申请只自动跳一次。
// 对话页切走再回来会重组（remember 的状态全丢），所以记在组合外；验证完按
// 返回回群页时不再跳，否则来回弹；新申请时 reset 重算。
private object GuardBotAutoJump {
    private val jumped = mutableSetOf<Long>()
    fun shouldJump(chatId: Long) = chatId !in jumped
    fun markJumped(chatId: Long) {
        jumped.add(chatId)
    }
    fun reset(chatId: Long) {
        jumped.remove(chatId)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    chatId: Long,
    title: String,
    client: TdLibClient,
    manager: TdLibManager,
    settings: SettingsStore,
    translator: Translator,
    onBack: () -> Unit,
    // 0.2.41：加群——从 t.me/+xxx 邀请链接进来时带上原始链接，
    // 加入时走 JoinChatByInviteLink（公开群/频道走 JoinChat）。
    inviteLink: String? = null,
    // 0.2.55：链接是否只创建加入申请（ChatInviteLinkInfo.createsJoinRequest）。
    // 没加过的私密频道/群组 GetChatMember 常直接报错，对话页靠它决定加入栏
    // 文案是“加入”还是“申请加入”（见 getJoinState 的 invite 提示）。
    createsJoinRequest: Boolean = false,
    // 0.2.42：申请页验证横条——点开守卫机器人私聊（MainActivity 里压栈进该对话，
    // 打开就跳未读、落在验证消息上）。
    onOpenChat: (chatId: Long, title: String) -> Unit = { _, _ -> },
) {
    // 0.2.41：context 提前声明——VoiceRecorder 在 repository 块后就声明，
    // 要用到它（原来在下面的 context 声明移到这里，删掉后面那行）。
    val context = LocalContext.current
    val repository = remember(client) { ChatRepository(client) }
    val mediaRepository = remember(client) { MediaRepository(client) }
    // 0.2.41：发送语音——按住麦克风录音（Opus/OGG）+ 语音气泡点按播放。
    // VoiceRecorder/VoicePlayer 是 remember 的对象，录音态与播放态活在对话页。
    // 放这里：下面的 DisposableEffect(repository) 离开时要停录音、停播放，
    // 必须先声明才能在 onDispose 里引用。
    val voiceRecorder = remember { VoiceRecorder(context) }
    val voicePlayer = remember { VoicePlayer() }
    var voiceRecording by remember { mutableStateOf<VoiceRecordingUiState?>(null) }
    // 0.2.69：同群换号发言——只在群组/频道显示，私聊不显示。
    // sendAsAccountId == null 表示用当前号发；选了别的号后，发完自动
    // 回到当前号（下次默认仍是当前号）；当前账号本身绝不切走。
    // 声明放 DisposableEffect 前面：onDispose 里要关 sendAsRepos 的仓库，
    // 声明在后面会报 Unresolved reference（0.2.69 首版 CI 即因此失败）。
    val accounts by manager.accounts.collectAsState()
    val currentAccountId = client.accountId
    var sendAsAccountId by remember(chatId) { mutableStateOf<String?>(null) }
    var showSendAsPicker by remember { mutableStateOf(false) }
    var sendAsCheckingId by remember { mutableStateOf<String?>(null) }
    // 其他账号的仓库（按需建；离页时随当前仓库一起 close，不留后台订阅）。
    val sendAsRepos = remember { mutableMapOf<String, ChatRepository>() }
    DisposableEffect(repository) {
        onDispose {
            // 先告诉 TDLib 对话关了，再停仓库（closeChat 是 fire-and-forget，不等结果）。
            repository.closeChat(chatId)
            repository.close()
            // 0.2.69：换号仓库一起停（各号的订阅不留到对话页之外）。
            sendAsRepos.values.forEach { it.close() }
            sendAsRepos.clear()
            // 0.2.41：退聊天时正在录的丢掉、正在播的停掉。
            voiceRecorder.discard()
            voicePlayer.stop()
        }
    }

    val messages by repository.messagesFor(chatId).collectAsState()
    val failedIds by repository.failedIds.collectAsState()
    val loadingMoreIds by repository.loadingMoreIds.collectAsState()
    val loadingHistoryIds by repository.loadingHistoryIds.collectAsState()
    val readOutboxIds by repository.readOutboxIds.collectAsState()
    val onlineMemberCounts by repository.onlineMemberCounts.collectAsState()
    val background by settings.chatBackground.collectAsState()
    val text = rememberAppText(settings)
    // 0.2.75：本地别名——设了别名的对话，顶栏/搜索标题显示别名（仅自己可见）。
    val aliases by settings.chatAliases.collectAsState()
    val effectiveTitle = aliases["$currentAccountId:$chatId"]?.takeIf { it.isNotBlank() } ?: title
    // 0.2.5：动画实际开关（聊天设置里的开关 + 省电模式视为关）。
    val animationsEnabled by settings.animationsEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val animEnabled = animationsEnabled && !powerSaver
    // 0.2.56：Liquid Glass（实验功能，默认关）——聊天顶栏变玻璃，消息列表变
    // 背景层（chatHazeState 挂在消息 LazyColumn 上；列表从顶栏下面滑过时，
    // 顶栏玻璃里能看到模糊的消息）。省电模式开着时模糊降级成半透明底。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val chatHazeState = remember { HazeState() }
    // 0.2.61：Liquid Glass 全面开铺——isDark 与 LiquidGlassBox 同口径
    //（背景亮度 < 0.5），各玻璃面共用。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    // 0.2.8：纯黑主题（themeMode == "pureblack" 时对方气泡提亮，见 MessageBubble）。
    val themeMode by settings.themeMode.collectAsState()
    val pureBlack = themeMode == "pureblack"
    // 0.2.8：长按消息菜单的状态（回复/复制/转发/删除/编辑/置顶）。
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var longPressMessage by remember { mutableStateOf<ChatMessage?>(null) }
    // 0.2.76：合并发送——长按菜单进选择模式，点消息加入/取消，底部栏合并一次发出。
    // 非空即在选择模式；换对话时清掉，别把上一个对话的选中带过来。
    var combineSelected by remember(chatId) { mutableStateOf<Set<Long>>(emptySet()) }
    // 可合并的文字：纯文字消息的正文，或图片/文件消息的配文（无配文时 text
    // 是空串）；其余类型返回 null。音频/视频消息等在 toChatMessage 里
    // text 是 "[音频]" 这类占位，以 "[" 开头的一律不算正文。
    fun mergeableText(message: ChatMessage): String? {
        if (message.photoFileId != 0 || message.documentFileId != 0) {
            return message.text.takeIf { it.isNotBlank() }
        }
        if (message.videoFileId != 0 || message.voiceDurationSec > 0 ||
            message.animationFileId != 0 || message.stickerFileId != 0 ||
            message.poll != null || message.location != null || message.contact != null
        ) {
            return null
        }
        return message.text.takeIf { it.isNotBlank() && !it.startsWith("[") }
    }
    fun toggleCombine(message: ChatMessage) {
        if (mergeableText(message) == null) {
            Toast.makeText(context, text.combineOnlyText, Toast.LENGTH_SHORT).show()
            return
        }
        combineSelected = if (message.id in combineSelected) {
            combineSelected - message.id
        } else {
            combineSelected + message.id
        }
    }
    fun sendCombined() {
        val picked = combineSelected.mapNotNull { id ->
            messages.firstOrNull { it.id == id }?.let { msg ->
                mergeableText(msg)?.let { msg to it }
            }
        }.sortedWith(compareBy({ it.first.time }, { it.first.id }))
        if (picked.size < 2) return
        val merged = picked.joinToString("\n\n") { it.second }
        scope.launch {
            val sent = repository.sendTextAwait(chatId, merged)
            if (sent != null) {
                combineSelected = emptySet()
            } else {
                Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                CrashLogger.log("CombineSend failed chat=$chatId count=${picked.size}")
            }
        }
    }
    // 0.2.76：选择模式下系统返回键先退模式，不直接退对话（官方同款）。
    BackHandler(enabled = combineSelected.isNotEmpty()) {
        combineSelected = emptySet()
    }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var deleteMessageTarget by remember { mutableStateOf<ChatMessage?>(null) }
    // 0.2.48：删除整个相册的目标（同 mediaAlbumId 的一组消息，确认框里一次删完）。
    var deleteAlbumTarget by remember { mutableStateOf<List<ChatMessage>?>(null) }
    // 0.2.8：草稿——进对话读云草稿填入输入框；输入变化防抖保存；发出去/返回时清掉。
    var draftLoaded by remember { mutableStateOf(false) }
    var showEmoji by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // 0.2.14：未读分割线——水位（lastReadInboxMessageId）+ 是否已取到 + 首次滚动守卫。
    // remember(chatId)：换对话时清掉，别把上一个对话的水位带过来。
    var unreadDividerId by remember(chatId) { mutableStateOf(0L) }
    var dividerLoaded by remember(chatId) { mutableStateOf(false) }
    // 0.2.26：一键到底按钮角标的右边界——进对话时最后一条消息的 id。
    // remember(chatId)：换对话时清掉。首次 messages 非空时记一次，之后不再变——
    // 进对话后新到的消息由 markChatRead 清掉，不算未读。
    var entryLatestId by remember(chatId) { mutableStateOf(0L) }
    // 0.2.27：单调已读水位——滚过去的消息就是读了，往回滚不能复活。
    // 初始值 = unreadDividerId（进对话时取完水位后一起赋）。角标只数
    // id 在 (readUpToId, entryLatestId] 内的消息；水位只往前推，不回退。
    var readUpToId by remember(chatId) { mutableStateOf(0L) }
    var initialScrollDone by remember(chatId) { mutableStateOf(false) }
    // 0.2.32：初始落地确认——视口确认落在“首载已完的窗口”底部。只在
    // divider==0 的对话里用：首载还在跑时窗口还在往上摞，1 条消息的“到底”
    // 是假的（下一页一到就被顶回顶部），不能算落地；没确认前跟随分支不看
    // nearBottom，每进来一页就按 id 重 assert 到底。
    var initialLanded by remember(chatId) { mutableStateOf(false) }
    // 0.2.25：初次滚动往上翻页时的防空转计数——连续 3 次翻页没带来新消息
    // （报错/超时）就先滚到分割线，不再刷服务器。
    var initialPagingStall by remember(chatId) { mutableStateOf(0) }
    var initialPagedSize by remember(chatId) { mutableStateOf(-1) }
    // 列表项 = 消息 +（有未读时）第一条未读消息前的分割线。
    // 0.2.46：相册分组——连续的、mediaAlbumId 相同且非 0 的图片消息拼成一个
    // Album 项（显示端拼宫格）；其余消息各成一项。未读分割线插在第一个
    // id > unreadDividerId 的组之前（分割线若落在相册中间，就放整个相册前面）。
    val displayItems: List<DisplayItem> = remember(messages, unreadDividerId) {
        val groups = mutableListOf<DisplayItem>()
        var i = 0
        while (i < messages.size) {
            val m = messages[i]
            if (m.photoFileId != 0 && m.mediaAlbumId != 0L) {
                var j = i + 1
                while (j < messages.size &&
                    messages[j].photoFileId != 0 &&
                    messages[j].mediaAlbumId == m.mediaAlbumId
                ) {
                    j++
                }
                val run = messages.subList(i, j)
                groups += if (run.size > 1) DisplayItem.Album(run.toList())
                else DisplayItem.Message(m)
                i = j
            } else {
                groups += DisplayItem.Message(m)
                i++
            }
        }
        if (unreadDividerId == 0L) return@remember groups
        val items = mutableListOf<DisplayItem>()
        var inserted = false
        for (g in groups) {
            val firstId = g.firstMessage()?.id ?: 0L
            if (!inserted && firstId > unreadDividerId) {
                items += DisplayItem.UnreadDivider
                inserted = true
            }
            items += g
        }
        items
    }
    // 0.2.4：顶栏信息（头像/type/成员数）与置顶消息，进对话时一次取好。
    var headerItem by remember { mutableStateOf<ChatItem?>(null) }
    var memberCount by remember { mutableStateOf(0) }
    var pinned by remember { mutableStateOf<ChatMessage?>(null) }
    // 引用原消息的补查缓存（不在已加载列表里的引用，按 id 取一次放这里）。
    val quotedCache = remember { mutableStateMapOf<Long, ChatMessage>() }
    val isGroup = headerItem?.type == ChatType.Group
    val isChannel = headerItem?.type == ChatType.Channel
    // 0.2.69：换号头像——进群组/频道对话时加载各号头像（refreshKey 跟着
    // isGroup/isChannel 走：headerItem 到达后才变 true，effect 才启动；
    // 私聊不加载）。输入框旁的头像钮与选号弹窗共用这份 map。
    val senderAvatars = rememberAccountAvatars(
        manager = manager,
        accounts = accounts,
        enabled = isGroup || isChannel,
        refreshKey = isGroup || isChannel,
    )
    // 0.2.7：⋮ 菜单 / 静音 / 本聊天搜索 / 频道信息 / 讨论串。
    var showOverflowMenu by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    // 0.2.75：只看某人发言——成员行点进来的人（userId + 名字），非空时显示按人筛选的搜索页。
    var senderFilter by remember { mutableStateOf<Pair<Long, String>?>(null) }
    // 0.2.75：长按发送键打开的发送选项（定时发送 / 静默发送）。
    var showSendOptions by remember { mutableStateOf(false) }
    var showChannelInfo by remember { mutableStateOf(false) }
    // 0.2.70：定时发送——长按发送键打开日期/时间选择；已定时消息在 ⋮ 菜单里查看/取消。
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showScheduledList by remember { mutableStateOf(false) }
    var threadMessage by remember { mutableStateOf<ChatMessage?>(null) }
    // 0.2.40：AI 四项——写回复（语气选择器目标）、聊天总结、语音转文字。
    // Key 存 AiKeyStore（本机加密），四项共用一套供应商与 Key。
    val keyStore = remember { AiKeyStore(context) }
    val aiProviderId by settings.aiProvider.collectAsState()
    val aiProvider = AiProvider.fromId(aiProviderId)
    val clipboard = LocalClipboardManager.current
    var aiDraftTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var aiDraftWorking by remember { mutableStateOf(false) }
    var aiSummarizing by remember { mutableStateOf(false) }
    var aiSummary by remember { mutableStateOf<String?>(null) }
    val transcriptions = remember { mutableStateMapOf<Long, String>() }
    var transcribingId by remember { mutableStateOf<Long?>(null) }
    // 0.2.7：回车发送开关、气泡圆角（改了立刻生效）。
    val sendOnEnter by settings.sendOnEnter.collectAsState()
    val bubbleRadius by settings.bubbleRadius.collectAsState()
    // 0.2.21：气泡不透明度（默认 75%，改了立刻生效）。
    val bubbleOpacity by settings.bubbleOpacity.collectAsState()
    // 0.2.29：消息字体大小（默认 19sp，聊天设置滑条改，改了立刻生效）。
    val messageFontSize by settings.messageFontSize.collectAsState()
    // 0.2.7：看图翻页用的全部图片消息（按 id 升序，即时间顺序）。
    // 0.2.27：包进 remember——原来是组合里直接 filter，ChatScreen 每次重组
    // 都跑一遍（0.2.26 之前每滚一像素就重组一次，白白烧主线程）。
    val photoMessages = remember(messages) { messages.filter { it.photoFileId != 0 } }

    // 0.2.25：发图配文字——选完图先出预览+配文框，点发送才发（之前是选完直接发，
    // 配文写死 ""，没地方输文字）。
    // 0.2.41：多图相册——GetMultipleContents 一次可选多张；一张时走老路
    // （单张预览+配文+sendPhoto），多张时预览缩略图排一排、配文共用一个、
    // 点发送走 sendPhotoAlbum（一次发完是一个相册）。
    var photosToSend by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var photoCaption by remember { mutableStateOf("") }
    var sendingPhoto by remember { mutableStateOf(false) }
    // 0.2.70：原图发送开关（发图预览框里），开着按文件发、不压缩。
    var sendOriginal by remember { mutableStateOf(false) }

    // 0.2.48：发图前编辑——正在编辑的图（Uri + 解出来的 Bitmap），
    // 编辑器确认后把改好的图存临时文件、替换 photosToSend 里的原 Uri 再发。
    var editingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var editingPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val openPhotoEditor: (Uri) -> Unit = { uri ->
        scope.launch(Dispatchers.IO) {
            val bmp = decodeSampledBitmap(context, uri, 2048)
            withContext(Dispatchers.Main) {
                if (bmp != null) {
                    editingPhotoUri = uri
                    editingPhotoBitmap = bmp
                } else {
                    Toast.makeText(context, text.editLoadFailed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) {
            // 取消选择也算一次空选择：Toast 一下，不静默（0.2.41 约定）。
            Toast.makeText(context, text.photoNoSelection, Toast.LENGTH_SHORT).show()
        } else {
            photosToSend = uris
            photoCaption = ""
        }
    }

    // 0.2.73：发送文件——系统文件选择器（任意类型单文件），选完出文件发送框
    // （文件名 + 大小 + 说明），点发送按文档发。
    var fileToSend by remember { mutableStateOf<Uri?>(null) }
    var fileCaption by remember { mutableStateOf("") }
    var sendingFile by remember { mutableStateOf(false) }
    // 0.2.73：附件菜单（图片 / 文件）——点附件按钮弹出，不再直进相册。
    var showAttachMenu by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            Toast.makeText(context, text.fileNoSelection, Toast.LENGTH_SHORT).show()
        } else {
            fileToSend = uri
            fileCaption = ""
        }
    }

    // 0.2.74：发起投票——问题 + 选项（2~10 个）+ 匿名/多选两个开关，弹窗里填完发送。
    var showPollDialog by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptions by remember { mutableStateOf(listOf("", "")) }
    var pollAnonymous by remember { mutableStateOf(true) }
    var pollMultiple by remember { mutableStateOf(false) }
    var sendingPoll by remember { mutableStateOf(false) }

    // 0.2.74：发送位置——定位权限（精细/粗略任一即可）+ 取当前位置。
    // 权限在 Manifest 里已声明，运行时在这里申请；没权限就不发，Toast 说明。
    var locating by remember { mutableStateOf(false) }
    val sendCurrentLocation: () -> Unit = {
        if (!locating) {
            locating = true
            scope.launch {
                val loc = fetchCurrentLocation(context)
                locating = false
                if (loc == null) {
                    Toast.makeText(context, text.locationFailed, Toast.LENGTH_SHORT).show()
                } else {
                    val ok = repository.sendLocationAwait(
                        chatId,
                        loc.latitude,
                        loc.longitude,
                        loc.accuracy.toDouble(),
                    )
                    Toast.makeText(
                        context,
                        if (ok) text.locationSent else text.locationSendFailed,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            sendCurrentLocation()
        } else {
            Toast.makeText(context, text.locationFailed, Toast.LENGTH_SHORT).show()
        }
    }
    val requestLocationAndSend: () -> Unit = {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            sendCurrentLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    // 0.2.74：分享联系人——系统联系人选择器（ACTION_PICK），选完读名片发过去。
    // 选择器会给返回的 Uri 临时授权，读那一条不需要再单独申请 READ_CONTACTS。
    val contactPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        if (uri == null) {
            Toast.makeText(context, text.contactNoSelection, Toast.LENGTH_SHORT).show()
        } else {
            scope.launch(Dispatchers.IO) {
                val picked = readPickedContact(context, uri)
                withContext(Dispatchers.Main) {
                    if (picked == null) {
                        Toast.makeText(context, text.contactNoSelection, Toast.LENGTH_SHORT).show()
                    } else if (picked.phone.isBlank()) {
                        Toast.makeText(context, text.contactNoPhone, Toast.LENGTH_SHORT).show()
                    } else {
                        val ok = repository.sendContactAwait(
                            chatId, picked.phone, picked.firstName, picked.lastName,
                        )
                        if (!ok) {
                            Toast.makeText(context, text.contactSendFailed, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    // 0.2.74：机器人命令菜单——进对话拉一次该聊天机器人可用命令（GetCommands，
    // 私聊机器人返回该机器人命令，群组返回适用该群的命令；空了输入 / 时不弹菜单）。
    var botCommands by remember(chatId) {
        mutableStateOf<List<ChatRepository.BotCommandData>>(emptyList())
    }
    LaunchedEffect(chatId) {
        botCommands = repository.getBotCommands(chatId)
    }

    // 0.2.41：加群——打开对话时查自己是不是成员（GetChatMember + actionBar），
    // 非成员时底部不显示输入框、改显示加入栏（直接加 / 申请加入 / 已申请三态）。
    // JoinState 在 ChatRepository 里（UNKNOWN=查不到，放行显示输入框）。
    var joinState by remember(chatId) { mutableStateOf(ChatRepository.JoinState.UNKNOWN) }
    // 0.2.55：邀请链接带来的“须批准”提示——只在从邀请链接进来时传给
    // getJoinState（不是链接进来的传 null，行为与原来一致）。
    val inviteJoinHint: Boolean? = if (inviteLink != null) createsJoinRequest else null
    // 0.2.47：频道发帖权——创建者/有发帖权的管理员才显示输入框，纯订阅者
    // 只显示静音开关。默认 false（没查到也不放行，见 canPostToChannel）。
    var canPostToChannel by remember(chatId) { mutableStateOf(false) }
    var joining by remember(chatId) { mutableStateOf(false) }
    // 0.2.42：退群——⋮ 菜单里的退出入口（只对群组/频道成员显示），点后二次确认。
    var showLeaveConfirm by remember(chatId) { mutableStateOf(false) }
    var leaving by remember(chatId) { mutableStateOf(false) }
    // 0.2.42：申请页验证横条——REQUEST_SENT 期间找守卫机器人私聊。
    // requestSentAtSec：申请发出的时间（秒）；重进页面时按“近 10 分钟”回溯找。
    // 找到就常驻横条（点开即机器人私聊），找不到显示等待态 + 刷新。
    var requestSentAtSec by remember(chatId) { mutableStateOf(0L) }
    var guardBotChat by remember(chatId) { mutableStateOf<ChatRepository.GuardBotChat?>(null) }
    var guardBotSearching by remember(chatId) { mutableStateOf(false) }
    val refreshGuardBot: (autoJump: Boolean) -> Unit = { autoJump ->
        // 已找到就不用再找（机器人又发消息也还是同一个对话）；申请时间没记就别找，
        // 否则 since=0 会把任何旧机器人私聊都当成验证消息。
        if (!guardBotSearching && guardBotChat == null && requestSentAtSec > 0) {
            guardBotSearching = true
            scope.launch {
                val found = repository.findGuardBotChat(requestSentAtSec)
                guardBotChat = found
                guardBotSearching = false
                // 0.2.42：照官方行为——验证消息一到就主动跳机器人私聊，别只干等。
                // 每申请只跳一次（验证完按返回回群页时不再跳，否则来回弹）。
                if (autoJump && found != null && GuardBotAutoJump.shouldJump(chatId)) {
                    GuardBotAutoJump.markJumped(chatId)
                    onOpenChat(found.chatId, found.title)
                }
            }
        }
    }
    // 0.2.42：“验证没来”时的重新申请冷却（60 秒），每秒减一、到点重组开按钮。
    var reapplyCooldownSec by remember(chatId) { mutableStateOf(0) }
    LaunchedEffect(reapplyCooldownSec) {
        if (reapplyCooldownSec > 0) {
            delay(1000)
            reapplyCooldownSec--
        }
    }
    // 守卫机器人验证：验证页 URL + 本次验证的 queryId（UpdateChatJoinResult
    // 按 queryId 对上才处理；验证页打开期间一直收 update，收到就关页）。
    var guardBotUrl by remember(chatId) { mutableStateOf<String?>(null) }
    var guardBotQueryId by remember(chatId) { mutableStateOf(0L) }
    // 守卫机器人验证页的主题色（WebAppOpenParameters 要 15 个 ARGB 颜色，
    // 从当前 Material 配色取；lambda 创建时读的 colorScheme 是组合期的值，
    // 点按时再调用不触 CompositionLocal，安全）。
    val colorScheme = MaterialTheme.colorScheme
    val guardBotThemeParams: () -> TdApi.ThemeParameters = {
        TdApi.ThemeParameters(
            colorScheme.surface.toArgb(),
            colorScheme.surfaceContainer.toArgb(),
            colorScheme.surface.toArgb(),
            colorScheme.surface.toArgb(),
            colorScheme.surfaceContainerHigh.toArgb(),
            colorScheme.outlineVariant.toArgb(),
            colorScheme.onSurface.toArgb(),
            colorScheme.primary.toArgb(),
            colorScheme.primary.toArgb(),
            colorScheme.onSurfaceVariant.toArgb(),
            colorScheme.error.toArgb(),
            colorScheme.onSurfaceVariant.toArgb(),
            colorScheme.primary.toArgb(),
            colorScheme.primary.toArgb(),
            colorScheme.onPrimary.toArgb(),
        )
    }
    // 0.2.41：加群——点加入栏按钮。inviteLink 非空时走 JoinChatByInviteLink，
    // 否则 JoinChat；四种结果各有反馈（成功进群 / 申请已发 / 被拒 / 机器人验证）。
    val onJoinClick: () -> Unit = joinClick@{
        if (joining) return@joinClick
        joining = true
        scope.launch {
            when (val outcome = repository.joinChat(chatId, inviteLink)) {
                is ChatRepository.JoinOutcome.Done -> when (val r = outcome.result) {
                    is TdApi.ChatJoinResultSuccess -> {
                        Toast.makeText(context, text.joinSuccess, Toast.LENGTH_SHORT).show()
                        joinState = repository.getJoinState(chatId, inviteJoinHint)
                        repository.loadHistory(chatId)
                    }
                    is TdApi.ChatJoinResultRequestSent -> {
                        joinState = ChatRepository.JoinState.REQUEST_SENT
                        Toast.makeText(context, text.joinRequestSent, Toast.LENGTH_SHORT).show()
                        // 0.2.42：申请已发——记下时间，立刻找守卫机器人私聊
                        // （验证消息几秒内就到，找到就主动跳过去，跟官方一样）。
                        requestSentAtSec = System.currentTimeMillis() / 1000
                        GuardBotAutoJump.reset(chatId)
                        refreshGuardBot(true)
                    }
                    is TdApi.ChatJoinResultDeclined -> {
                        Toast.makeText(context, text.joinDeclined, Toast.LENGTH_SHORT).show()
                    }
                    is TdApi.ChatJoinResultGuardBotApprovalRequired -> {
                        guardBotQueryId = r.queryId
                        val url = repository.getGuardBotWebAppUrl(r.queryId, guardBotThemeParams())
                        if (url != null) {
                            guardBotUrl = url
                        } else {
                            // 0.2.42：WebApp 打不开也别只 Toast——退到机器人私聊去验证
                            // （官方就是申请后跳机器人私聊；botUserId 是结果里直接给的）。
                            val bot = repository.openGuardBotChat(r.botUserId)
                            if (bot != null) {
                                onOpenChat(bot.chatId, bot.title)
                            } else {
                                Toast.makeText(context, text.guardBotOpenFailed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                is ChatRepository.JoinOutcome.Failed -> {
                    // 服务端返回的错误原文（比如被封禁、链接过期），别静默。
                    // 0.2.42：失败后重查加入态——封禁 120 秒期间再点就是这个
                    // 分支，状态要立刻反映出来，别让用户连点触发“不要频繁请求”。
                    Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                    joinState = repository.getJoinState(chatId, inviteJoinHint)
                }
            }
            joining = false
        }
    }

    // 0.2.41：录音权限 + 切后台停录音（VoiceRecorder/VoicePlayer 在上面已声明）。
    val density = LocalDensity.current
    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        Toast.makeText(
            context,
            if (granted) text.voicePermissionOk else text.voiceNeedPermission,
            Toast.LENGTH_SHORT,
        ).show()
    }
    // 0.2.41：录音中切后台（来电、按 Home、锁屏）立刻停录音并丢弃，不许后台偷录。
    // 注意：录音权限弹窗本身也会触发 ON_PAUSE，但那时还没开始录，discard 是空操作。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                voiceRecorder.discard()
                voicePlayer.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 0.2.29：离开对话时把已读水位（实际看到的最大 id）落盘，供下次进对话
    // 判断分割线是否过期（回弹兜底）。readUpToId 是 remember 的态，onDispose
    // 里读到的是离开那一刻的最新值。
    DisposableEffect(chatId) {
        onDispose {
            // 0.2.30：离开时落盘“实际见过的最大 id”——readUpToId 与当前最新取大，
            // 不再只写 readUpToId（它可能被旧 entryLatestId 卡住）；同时补一次
            // 标读（走 markScope，活过本页销毁），入口/拉到底/离开三处标读至少
            // 有一处能把服务端水位推到最新。messages 是 State，dispose 时读到
            // 的是离开那一刻的最新值（与 readUpToId 同理）。
            val liveNewest = messages.lastOrNull()?.id ?: 0L
            val seen = maxOf(readUpToId, liveNewest)
            if (seen > 0L) {
                val stored = settings.getLastViewedMessageId(chatId)
                if (seen > stored) {
                    settings.setLastViewedMessageId(chatId, seen)
                }
                Log.d("ChatRead", "leave chat=$chatId persist lastViewed=$seen stored=$stored")
                CrashLogger.log("ChatRead leave chat=$chatId lastViewed=$seen stored=$stored")
                repository.markChatRead(chatId, seen)
            }
        }
    }

    LaunchedEffect(chatId) {
        repository.openChat(chatId)
        // 0.2.14：先取未读水位（GetChat 的 lastReadInboxMessageId），再 markChatRead——
        // 反过来水位变最新，分割线没处放。取完立刻记 dividerLoaded，首次滚动等它。
        unreadDividerId = repository.loadUnreadDividerId(chatId)
        // 0.2.29：回弹兜底——若分割线严格小于上次实际看到的最大 id，说明这条
        // 分割线早已看过、是旧的（第一次的 mark 没把服务端水位推过去），直接当
        // 无未读处理，初始滚动到底，绝不跳回旧分割线。必须是严格小于：等于时
        // 用户只看到水位那条，水位之后的消息确实没看过，分割线是新鲜的，留着
        // 落到第一条未读（0.2.25 的“打开跳未读”不能坏）。
        val lastViewed = settings.getLastViewedMessageId(chatId)
        Log.d(
            "ChatRead",
            "enter chat=$chatId divider=$unreadDividerId lastViewed=$lastViewed",
        )
        CrashLogger.log("ChatRead enter chat=$chatId divider=$unreadDividerId lastViewed=$lastViewed")
        if (unreadDividerId != 0L && unreadDividerId < lastViewed) {
            Log.d(
                "ChatRead",
                "enter chat=$chatId stale divider $unreadDividerId < $lastViewed, clear to 0",
            )
            CrashLogger.log("ChatRead enter chat=$chatId stale divider $unreadDividerId < $lastViewed, clear to 0")
            unreadDividerId = 0L
        }
        // 0.2.27：已读水位从进对话时的水位开始（没未读就是 0，角标恒 0）。
        readUpToId = unreadDividerId
        dividerLoaded = true
        repository.loadHistory(chatId)
        repository.loadReadState(chatId)
        repository.markChatRead(chatId)
        headerItem = repository.chatItem(chatId)
        memberCount = repository.loadGroupMemberCount(chatId)
        pinned = repository.loadPinnedMessage(chatId)
        muted = repository.isChatMuted(chatId)
        // 0.2.41：加群——headerItem 已取好（isChannel 已知），再查成员状态，
        // 非成员时底部换成加入栏；查不到（UNKNOWN）时保持原样（输入框），不挡路。
        joinState = repository.getJoinState(chatId, inviteJoinHint)
        // 0.2.47：频道——查自己有没有发帖权（创建者/有发帖权的管理员），有就
        // 显示输入框，没有（纯订阅者）才显示静音开关。headerItem 刚取好，这里
        // 读的是当前值（isChannel 是组合时快照，不能用）。非频道不查。
        canPostToChannel = if (headerItem?.type == ChatType.Channel) {
            repository.canPostToChannel(chatId)
        } else {
            false
        }
        // 0.2.42：重进已申请的群——申请页直接找守卫机器人私聊（近 10 分钟内的），
        // 横条不用等新消息，自己先找一遍；只摆横条不自动跳（回来的人是看状态的）。
        if (joinState == ChatRepository.JoinState.REQUEST_SENT) {
            requestSentAtSec = System.currentTimeMillis() / 1000 - 600
            refreshGuardBot(false)
        }
        // 0.2.8：进对话读云草稿填入输入框（没有草稿返回 ""）。
        input = repository.loadDraft(chatId)
        draftLoaded = true
    }
    // 0.2.41：守卫机器人验证结果（UpdateChatJoinResult）——对话页打开期间
    // 一直收着（验证页打开前收到的不算：按本次 queryId 对上才处理）。
    // update 明确要求：验证页还开着就必须关掉，所以先关页再按结果处理。
    // 0.2.42：同一个 collector 顺带盯两件事——新消息到了重找守卫机器人私聊
    // （验证消息一到，横条立刻可点）；本群成员变了重查加入态（机器人通过
    // 申请后，输入框要自己出来，不用退出重进）。
    LaunchedEffect(chatId) {
        client.updates.collect { update ->
            when (update) {
                is TdApi.UpdateChatJoinResult -> {
                    val result = update
                    if (result.chatId != chatId || result.queryId != guardBotQueryId) return@collect
                    guardBotUrl = null
                    when (result.result) {
                        is TdApi.ChatJoinRequestResultApproved -> {
                            Toast.makeText(context, text.guardBotApproved, Toast.LENGTH_SHORT).show()
                            joinState = repository.getJoinState(chatId, inviteJoinHint)
                            repository.loadHistory(chatId)
                        }
                        is TdApi.ChatJoinRequestResultDeclined -> {
                            Toast.makeText(context, text.guardBotDeclined, Toast.LENGTH_SHORT).show()
                        }
                        is TdApi.ChatJoinRequestResultQueued -> {
                            joinState = ChatRepository.JoinState.REQUEST_SENT
                            Toast.makeText(context, text.guardBotQueued, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                is TdApi.UpdateNewMessage -> {
                    if (joinState != ChatRepository.JoinState.REQUEST_SENT) return@collect
                    val msg = update.message
                    if (msg.chatId == chatId) {
                        // 本群有新消息：可能是“已加入”的服务消息，重查加入态。
                        joinState = repository.getJoinState(chatId, inviteJoinHint)
                        if (joinState == ChatRepository.JoinState.MEMBER) {
                            repository.loadHistory(chatId)
                        }
                    } else {
                        // 别的对话有新消息：可能是守卫机器人发来验证，重找私聊，
                        // 找到就主动跳过去（照官方行为）。
                        refreshGuardBot(true)
                    }
                }
                is TdApi.UpdateChatMember -> {
                    if (update.chatId != chatId) return@collect
                    if (joinState == ChatRepository.JoinState.REQUEST_SENT) {
                        // 成员变了（机器人通过/拒绝申请都走这里）：重查加入态。
                        joinState = repository.getJoinState(chatId, inviteJoinHint)
                        if (joinState == ChatRepository.JoinState.MEMBER) {
                            repository.loadHistory(chatId)
                        }
                    }
                    // 0.2.47：频道——自己被提拔成管理员（或被降级）后，发帖权要
                    // 自己更新，输入框出现/消失不用退出重进。只关心自己的变化
                    // （update.newChatMember 的 memberId 是自己），别人的加入/
                    // 退出不用重查。headerItem 是 state，这里读的是当前值
                    // （isChannel 是组合时快照，进 collector 闭包会是旧值）。
                    val changed = update.newChatMember.memberId as? TdApi.MessageSenderUser
                    if (changed != null && changed.userId == repository.myId() &&
                        headerItem?.type == ChatType.Channel &&
                        joinState == ChatRepository.JoinState.MEMBER
                    ) {
                        canPostToChannel = repository.canPostToChannel(chatId)
                    }
                }
                else -> {}
            }
        }
    }
    // 0.2.8：输入变化防抖 500ms 保存草稿（draftLoaded 守卫：初始空输入
    // 不保存，避免还没读到云草稿就把云端草稿清掉）。
    LaunchedEffect(input) {
        if (!draftLoaded) return@LaunchedEffect
        delay(500)
        repository.saveDraft(chatId, input)
    }
    // 跳到指定消息（置顶栏/引用块点按）：已加载直接滚；没加载就向上翻页找，
    // 最多翻 6 页，到头或 6 页都没找到就停。
    val scrollToMessage: (Long) -> Unit = { targetId ->
        scope.launch {
            // 0.2.14：按 displayItems 的下标滚（列表里插了未读分割线，messages 的
            // 下标会偏一位），没加载就向上翻页找，最多翻 6 页。0.2.46：相册项里
            // 的消息也要能定位到（按相册下标滚）。
            fun indexOf(id: Long) = displayItems.indexOfFirst { item ->
                when (item) {
                    is DisplayItem.Message -> item.message.id == id
                    is DisplayItem.Album -> item.messages.any { it.id == id }
                    DisplayItem.UnreadDivider -> false
                }
            }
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
    // 0.2.25：首次打开跳到第一条未读（照官方）。
    // 初次滚动要等首载窗口真正盖住分割线再滚：最老一条已加载消息的 id <=
    // unreadDividerId（分割线前后都有消息，第一条未读是真在窗口里），或
    // 首载已到 50 条/已到头；窗口盖不住就继续往上翻页，直到第一条未读进
    // 了窗口再停。0.2.14-0.2.24 的 bug：第一页刚到就滚，之后摞上来的旧
    // 消息把分割线往下顶，视口留在窗口顶，落不到分割线那儿；未读超 50 条
    // 时第一条未读根本不在窗口里。
    // 新消息到达时：只有用户已在底部附近（最后可见项离末尾 ≤3 项）或刚发
    // 的是自己的消息才跟到底；停在上面看历史时不拽走，回到底用一键到底按钮。
    val lastMessageId = messages.lastOrNull()?.id
    val oldestLoadedId = messages.firstOrNull()?.id
    LaunchedEffect(lastMessageId, oldestLoadedId, dividerLoaded, loadingHistoryIds, loadingMoreIds) {
        // 0.2.32：每次 effect 入口记一行，下次再跳回直接看它跑没跑、停在哪。
        CrashLogger.log(
            "ChatRead scroll run done=$initialScrollDone divider=$unreadDividerId " +
                "dividerLoaded=$dividerLoaded msgs=${messages.size} loadingHist=$loadingHistoryIds",
        )
        if (messages.isEmpty() || !dividerLoaded) return@LaunchedEffect
        // 0.2.31：到底锚点按消息 id，不按下标——前插刚到那一刻 layoutInfo
        // 还是旧布局，按下标算 nearBottom 恒为 false；动画目标下标也会过期，
        // 动画还会被批量到达反复取消、落半路。id 稳定，前插不误判。
        fun indexOfMessage(id: Long) = displayItems.indexOfFirst { item ->
            when (item) {
                is DisplayItem.Message -> item.message.id == id
                is DisplayItem.Album -> item.messages.any { it.id == id }
                DisplayItem.UnreadDivider -> false
            }
        }
        if (initialScrollDone) {
            val newestId = lastMessageId ?: return@LaunchedEffect
            // 最后可见项的 key 就是消息 id（items 按 message.id 设 key，
            // 分割线是 -1L）：布局值再旧，key 对应的 id 也是准的。
            // 0.2.46：相册项的 key 是第一张的 id；“最后可见”要按相册的
            // 最后一张算，不然相册里后面的图会被误数成“更新的消息”。
            val lastVisibleId =
                (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.key as? Long)
                    ?.takeIf { it != -1L }
                    ?.let { key ->
                        val item = displayItems.firstOrNull {
                            it.firstMessage()?.id == key
                        }
                        (item as? DisplayItem.Album)?.messages?.lastOrNull()?.id ?: key
                    }
            val newerCount = if (lastVisibleId == null) Int.MAX_VALUE
            else displayItems.sumOf { item ->
                when (item) {
                    is DisplayItem.Message -> if (item.message.id > lastVisibleId) 1 else 0
                    is DisplayItem.Album -> item.messages.count { it.id > lastVisibleId }
                    DisplayItem.UnreadDivider -> 0
                }
            }
            val newestOutgoing = messages.lastOrNull()?.isOutgoing == true
            val nearBottom = newestOutgoing || newerCount <= 3
            // 0.2.32：初始落地还没确认时不看 nearBottom——首载还在跑、旧消息
            // 还在往上摞，视口会被前插顶回顶部；每进来一页就按 id 重 assert
            // 到底。只针对没未读（divider==0）的对话：有分割线时落点是分割线，
            // 不归这条管（分割线分支一字不动）。
            val initialLandingPending = unreadDividerId == 0L && !initialLanded
            CrashLogger.log(
                "ChatRead follow nearBottom=$nearBottom newerCount=$newerCount " +
                    "lastVisibleId=$lastVisibleId newestId=$newestId",
            )
            if (initialLandingPending || nearBottom) {
                val targetIndex = indexOfMessage(newestId)
                if (targetIndex >= 0) {
                    if (chatId in loadingHistoryIds) {
                        // 首载还在跑：瞬时重 assert——动画会被批量到达反复取消。
                        listState.scrollToItem(targetIndex)
                    } else {
                        listState.animateScrollToItem(targetIndex)
                    }
                    // 首载已完、落点确认后才算真正落地，之后新消息到达再按
                    // nearBottom 决定跟不跟（别把正在看历史的用户拽到底）。
                    if (chatId !in loadingHistoryIds) {
                        delay(50)
                        val lastVisible =
                            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                        if (displayItems.isNotEmpty() && lastVisible >= displayItems.size - 2) {
                            initialLanded = true
                        }
                    }
                }
            }
            return@LaunchedEffect
        }
        if (unreadDividerId == 0L) {
            // 没未读：滚到底，完事（按 id 找最新一条，不按末尾下标）。
            val newestId = lastMessageId
            val targetIndex = if (newestId != null) indexOfMessage(newestId) else -1
            CrashLogger.log("ChatRead scroll bottom target newestId=$newestId targetIndex=$targetIndex")
            if (targetIndex >= 0) {
                listState.scrollToItem(targetIndex)
                // 0.2.32：确认落点——scrollToItem 可能在首个 layout 前发出、
                // 或被 effect 重启取消，单次滚完不代表落到底。等一帧让 layout
                // 落定再读可见范围，确认最新一条已可见才算落地；没落地不置
                // initialScrollDone，effect 下次重跑时再滚一次。
                // targetIndex < 0 同样不置真。
                delay(50)
                val lastVisible =
                    listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val atBottom = displayItems.isNotEmpty() && lastVisible >= displayItems.size - 2
                CrashLogger.log(
                    "ChatRead scroll after scroll firstVisible=${listState.firstVisibleItemIndex} " +
                        "lastVisible=$lastVisible isAtBottom=$atBottom",
                )
                if (atBottom) {
                    initialScrollDone = true
                    if (chatId !in loadingHistoryIds) {
                        initialLanded = true
                    }
                }
            }
            return@LaunchedEffect
        }
        val oldestId = messages.firstOrNull()?.id ?: return@LaunchedEffect
        if (oldestId <= unreadDividerId) {
            // 窗口盖住了分割线：滚到分割线，完事。
            // 0.2.16：下标必须 >= 0 才能传给 scrollToItem——displayItems 为空时
            // size - 1 = -1，Compose 直接抛 IllegalArgumentException。
            val dividerIndex = displayItems.indexOfFirst { it is DisplayItem.UnreadDivider }
            if (dividerIndex >= 0) {
                listState.scrollToItem(dividerIndex)
                initialScrollDone = true
            }
            return@LaunchedEffect
        }
        // 窗口还没盖住分割线（未读太多，第一条未读在窗口上面）：继续往上翻页。
        // 首载循环或翻页还在跑就等它；停了就主动拉一页；到头时最老一条就是
        // 全对话第一条，一定盖得住，走到上面那个分支就滚了。
        if (chatId in loadingHistoryIds || chatId in loadingMoreIds) return@LaunchedEffect
        if (repository.isHistoryExhausted(chatId)) {
            val dividerIndex = displayItems.indexOfFirst { it is DisplayItem.UnreadDivider }
            val targetIndex = if (dividerIndex >= 0) dividerIndex else displayItems.size - 1
            if (targetIndex >= 0) {
                listState.scrollToItem(targetIndex)
            }
            initialScrollDone = true
            return@LaunchedEffect
        }
        // 0.2.30：翻页受挫（报错/超时/同步未完成）时绝不提前落点——旧逻辑连续 3 次
        // 没进展就滚到“已加载窗口的底部”（分割线不在窗口里时就是 displayItems
        // 末尾），那是随机中间位置：每次加载时序不同，第二次进来落点每次都不一样，
        // 且 initialScrollDone=true 后再也不重试。改成退避重试：3 次以内等 1 秒
        // 再拉下一页（effect 重启会取消这次 delay，不会卡死）；连续 6 次仍无进展
        // （服务器/同步确实卡住）才兜底滚一次并记诊断日志。真到头由上面的
        // isHistoryExhausted 分支处理（全量已加载，落点是确定的）。
        if (messages.size == initialPagedSize) {
            initialPagingStall++
        } else {
            initialPagingStall = 0
            initialPagedSize = messages.size
        }
        if (initialPagingStall >= 6) {
            val dividerIndex = displayItems.indexOfFirst { it is DisplayItem.UnreadDivider }
            val targetIndex = if (dividerIndex >= 0) dividerIndex else displayItems.size - 1
            if (targetIndex >= 0) {
                listState.scrollToItem(targetIndex)
            }
            initialScrollDone = true
            CrashLogger.log(
                "ChatRead scroll chat=$chatId STALL fallback dividerIdx=$dividerIndex " +
                    "size=${displayItems.size} stall=$initialPagingStall",
            )
            return@LaunchedEffect
        }
        if (initialPagingStall >= 3) {
            delay(1_000L)
        }
        repository.loadMoreHistory(chatId)
    }
    // 0.2.26：角标右边界——进对话时最后一条消息的 id。
    // 0.2.30：原来只在 messages 首次非空记一次、之后不再变；首载页的最新 id
    // 反映的是 TDLib 当时已同步到的最新，群正同步/新消息陆续到达时锁存值偏旧
    // （可等于甚至小于分割线），拉到底写 lastViewed、入口兜底严格 < 都被它卡住。
    // 改成单调取大：新消息到达就跟上去，只增不减（往上翻页只 prepend 更旧的
    // 消息，lastOrNull 不变，不会回退）。
    LaunchedEffect(lastMessageId) {
        if (lastMessageId != null && lastMessageId > entryLatestId) {
            entryLatestId = lastMessageId
        }
    }
    // 0.2.27：已读水位推进——视口顶边上面最后一条消息就是刚滚过去的，
    // 它的 id 就是新的水位（只取 max，不回退）。往上翻页 prepend 会整体
    // 移下标，但水位只认消息 id，不认下标，所以仍正确；上面那项是分割线
    // 或下标不存在时不推进。
    LaunchedEffect(listState.firstVisibleItemIndex, displayItems) {
        val aboveIndex = listState.firstVisibleItemIndex - 1
        if (aboveIndex < 0) return@LaunchedEffect
        val item = displayItems.getOrNull(aboveIndex) ?: return@LaunchedEffect
        if (item is DisplayItem.Message && item.message.id > readUpToId) {
            readUpToId = item.message.id
            // 0.2.29：滚过去就是看到了，lastViewed 跟着走（进程被杀也不丢，
            // 下次进对话分割线过期判断才准）。只在变大时写盘。
            if (item.message.id > settings.getLastViewedMessageId(chatId)) {
                settings.setLastViewedMessageId(chatId, item.message.id)
            }
        }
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

    // 0.2.40：AI 四项共用的 Key 与失败提示——没填 Key 时 Toast 去设置里填，
    // 别静默失败；AI 失败只 Toast 一句话（HTTP 码已由 AiChatClient 记诊断日志）。
    val showAiError: (AiOutcome.Err) -> Unit = { outcome ->
        Toast.makeText(context, aiErrorText(text, outcome), Toast.LENGTH_LONG).show()
    }
    suspend fun aiKeyOrNull(provider: AiProvider = aiProvider): String? =
        withContext(Dispatchers.IO) { keyStore.get(provider) }

    // 0.2.77.1：按选中供应商调 AI——CF 不走 OpenAI 兼容端点，改走
    // CloudflareClient.agentChat（原生端点，整条消息列表直发）；其余走
    // AiChatClient.chat。凭证缺失（CF 缺 Token 或 Account ID 任一项）
    // 返回 null，调用方按现有的“未设置”提示处理。
    suspend fun aiChat(
        systemPrompt: String,
        history: List<AiChatMessage>,
        userText: String,
        maxTokens: Int,
    ): AiOutcome? {
        if (aiProvider == AiProvider.Cloudflare) {
            val token = withContext(Dispatchers.IO) { keyStore.getCloudflareToken() }
            val accountId = settings.cloudflareAccountId.value
            if (token == null || accountId.isBlank()) return null
            val msgs = listOf(AiChatMessage("system", systemPrompt, 0L)) + history +
                AiChatMessage("user", userText, System.currentTimeMillis())
            return CloudflareClient.agentChat(token, accountId, msgs, maxTokens = maxTokens)
        }
        val key = aiKeyOrNull()
        if (key == null) return null
        return AiChatClient.chat(aiProvider, key, systemPrompt, history, userText, maxTokens)
    }

    // 0.2.40：写回复——取被长按那条 + 它前面 5 条同聊文本消息作上下文，
    // 按选的语气起草，起草好的文字直接填进输入框（用户自己检查再点发送，不自动发）。
    val generateDraft: (ChatMessage, String) -> Unit = { target, toneZh ->
        if (!aiDraftWorking) {
            aiDraftWorking = true
            scope.launch {
                val contextLines = messages
                    .filter { it.id < target.id && it.text.isNotBlank() }
                    .takeLast(5)
                    .map { "${it.senderName}：${it.text}" } +
                    "${target.senderName}：${target.text}"
                val userText = "对话上下文（按时间顺序，最后一条是要回复的消息）：\n" +
                    contextLines.joinToString("\n") +
                    "\n\n请为最后这条消息起草一条回复。"
                val outcome = aiChat(
                    systemPrompt = AiChatClient.draftSystemPrompt(toneZh),
                    history = emptyList(),
                    userText = userText,
                    maxTokens = 512,
                )
                aiDraftWorking = false
                if (outcome == null) {
                    Toast.makeText(context, text.aiNoKeyHint, Toast.LENGTH_LONG).show()
                    return@launch
                }
                when (outcome) {
                    is AiOutcome.Ok -> { input = outcome.text }
                    is AiOutcome.Err -> showAiError(outcome)
                }
            }
        }
    }

    // 0.2.40：聊天总结——取最近约 100 条文本消息发给 AI，对话框里显示中文要点式总结。
    // 消息太少（不到 10 条）直接 Toast，不调 AI。
    val summarizeChat: () -> Unit = {
        scope.launch {
            if (aiSummarizing) return@launch
            val texts = repository.loadRecentTexts(chatId, 100)
            if (texts.size < 10) {
                Toast.makeText(context, text.aiTooFewMessages, Toast.LENGTH_SHORT).show()
                return@launch
            }
            aiSummarizing = true
            val body = texts.joinToString("\n") { (sender, msg) -> "$sender：$msg" }.take(12_000)
            val outcome = aiChat(
                systemPrompt = AiChatClient.SYSTEM_PROMPT_SUMMARY,
                history = emptyList(),
                userText = body,
                maxTokens = 1024,
            )
            aiSummarizing = false
            if (outcome == null) {
                Toast.makeText(context, text.aiNoKeyHint, Toast.LENGTH_LONG).show()
                return@launch
            }
            when (outcome) {
                is AiOutcome.Ok -> { aiSummary = outcome.text }
                is AiOutcome.Err -> showAiError(outcome)
            }
        }
    }

    // 0.2.40：语音转文字——只走 Groq Whisper。语音文件先经 TDLib 下到本地，
    // 拷一份 .ogg 后缀的临时文件再上传（Telegram 语音是 Opus/OGG 容器，
    // Groq 按扩展名识别格式）。转出的文字显示在气泡下方，点一下可复制。
    val transcribeVoice: (ChatMessage) -> Unit = { message ->
        scope.launch {
            if (transcribingId != null) return@launch
            val key = aiKeyOrNull(AiProvider.Groq)
            if (key == null) {
                Toast.makeText(context, text.aiTranscribeNeedGroq, Toast.LENGTH_LONG).show()
                return@launch
            }
            val fileId = message.voiceFileId
            if (fileId == 0) {
                Toast.makeText(context, text.aiTranscribeFailed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            transcribingId = message.id
            val downloaded = repository.downloadFile(fileId)
            if (downloaded == null) {
                transcribingId = null
                Toast.makeText(context, text.aiTranscribeFailed, Toast.LENGTH_SHORT).show()
                CrashLogger.log("AI transcribe download failed chat=$chatId msg=${message.id} file=$fileId")
                return@launch
            }
            val oggFile = File(context.cacheDir, "voice_${message.id}.ogg")
            try {
                downloaded.copyTo(oggFile, overwrite = true)
            } catch (_: Exception) {
                // 拷失败就直接传原文件（扩展名可能不对，Groq 会报格式错，Toast 可见）。
            }
            val uploadFile = if (oggFile.exists()) oggFile else downloaded
            val outcome = AiChatClient.transcribe(key, uploadFile)
            transcribingId = null
            when (outcome) {
                is AiOutcome.Ok -> { transcriptions[message.id] = outcome.text }
                is AiOutcome.Err -> showAiError(outcome)
            }
        }
    }

    // 0.2.41：语音播放——点按气泡切换播放/暂停；先经 TDLib 下到本地再播
    // （downloadFile 有缓存，同一条反复点不会重复下载）。暂停保留进度，
    // 再点继续播；下载失败 Toast，不静默。
    val toggleVoicePlay: (ChatMessage) -> Unit = { message ->
        scope.launch {
            if (voicePlayer.isPlaying(message.id)) {
                voicePlayer.pause()
                return@launch
            }
            if (voicePlayer.isPaused(message.id)) {
                voicePlayer.resume(scope)
                return@launch
            }
            val fileId = message.voiceFileId
            if (fileId == 0) {
                Toast.makeText(context, text.voicePlayFailed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val file = repository.downloadFile(fileId)
            if (file == null) {
                Toast.makeText(context, text.voicePlayFailed, Toast.LENGTH_SHORT).show()
                CrashLogger.log("Voice play download failed chat=$chatId msg=${message.id} file=$fileId")
                return@launch
            }
            voicePlayer.play(file, message.id, scope)
        }
    }

    // 0.2.75：静默发送——send(true) 走 disableNotification，对方收到但不响铃。
    val send: (Boolean) -> Unit = { silent ->
        val body = input.trim()
        if (body.isNotEmpty()) {
            val asId = sendAsAccountId
            if (asId != null && asId != currentAccountId) {
                // 0.2.69：换号发——走所选号的仓库调 SendMessage，不切当前
                // 账号、不动主页状态；该号发的消息随后经 UpdateNewMessage
                // 回到本号视图（显示为对方成员的消息，约 1 秒）。
                // 成功后回到当前号（下次默认仍是当前号）；失败 Toast，不静默。
                val asRepo = sendAsRepos[asId]
                if (asRepo == null) {
                    Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                    CrashLogger.log("SendAs no repo chat=$chatId account=$asId")
                } else {
                    val replyId = replyingTo?.id ?: 0L
                    scope.launch {
                        val sent = asRepo.sendTextAwait(chatId, body, replyToMessageId = replyId, silent = silent)
                        if (sent != null) {
                            input = ""
                            replyingTo = null
                            sendAsAccountId = null
                            repository.saveDraft(chatId, "")
                            NotificationHelper.playSendSound(context, settings)
                        } else {
                            Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                            CrashLogger.log("SendAs failed chat=$chatId account=$asId")
                        }
                    }
                }
            } else {
                // 0.2.8：带着回复发（replyingTo != null 时）；发完清草稿、响发送提示音。
                repository.sendText(chatId, body, replyToMessageId = replyingTo?.id ?: 0L, silent = silent)
                input = ""
                replyingTo = null
                scope.launch { repository.saveDraft(chatId, "") }
                NotificationHelper.playSendSound(context, settings)
            }
        }
    }
    // 0.2.70：定时发送——长按发送键选时间后走这里。当前号用 sendTextAwait
    // 带 sendDate；换号时同样走所选号的仓库（sendTextAwait 同款参数）。
    // 定时消息不进 onNewMessage 补位（服务端还没发出来，塞进列表会错位），
    // 成功只清输入框 + Toast，失败 Toast。
    val sendScheduled: (Int) -> Unit = { sendDateSec ->
        val body = input.trim()
        if (body.isNotEmpty()) {
            val asId = sendAsAccountId
            val replyId = replyingTo?.id ?: 0L
            scope.launch {
                val sent = if (asId != null && asId != currentAccountId) {
                    sendAsRepos[asId]?.sendTextAwait(
                        chatId, body, replyToMessageId = replyId, sendDate = sendDateSec,
                    )
                } else {
                    repository.sendTextAwait(
                        chatId, body, replyToMessageId = replyId, sendDate = sendDateSec,
                    )
                }
                if (sent != null) {
                    input = ""
                    replyingTo = null
                    sendAsAccountId = null
                    repository.saveDraft(chatId, "")
                    Toast.makeText(context, text.scheduledDone, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                    CrashLogger.log("ScheduleSend failed chat=$chatId date=$sendDateSec")
                }
            }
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
                // 0.2.42：已删号的对话标题显示“已删除账号”。
                // 0.2.75：设了本地别名时标题显示别名。
                title = headerItem?.displayTitle(text.deletedAccount) ?: effectiveTitle,
                repository = repository,
                settings = settings,
                onBack = { showSearch = false },
                onJumpToMessage = { targetId ->
                    showSearch = false
                    scrollToMessage(targetId)
                },
            )
        }
        return
    }
    // 0.2.75：只看某人发言——成员行点进来的人，按人筛选的搜索页
    //（可再按关键字/媒体类型筛；点一条消息跳回原位置）。
    val sender = senderFilter
    if (sender != null) {
        LinkUriHandlerProvider(settings) {
            ChatSearchScreen(
                chatId = chatId,
                title = headerItem?.displayTitle(text.deletedAccount) ?: effectiveTitle,
                repository = repository,
                settings = settings,
                senderId = sender.first,
                senderName = sender.second,
                onBack = { senderFilter = null },
                onJumpToMessage = { targetId ->
                    senderFilter = null
                    scrollToMessage(targetId)
                },
            )
        }
        return
    }
    // 0.2.15：headerItem 是 var，取本地 val 再判空，不用 !!。
    val channelItem = headerItem
    if (showChannelInfo && channelItem != null) {
        val item = channelItem
        LinkUriHandlerProvider(settings) {
            ChannelInfoScreen(
                item = item,
                memberCount = memberCount,
                repository = repository,
                settings = settings,
                muted = muted,
                onToggleMute = toggleMute,
                onOpenSearch = {
                    showChannelInfo = false
                    showSearch = true
                },
                // 0.2.75：只看某人发言——成员行点进来的人，进按人筛选的搜索页。
                onViewMemberMessages = { userId, name ->
                    senderFilter = userId to name
                    showChannelInfo = false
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
                bubbleOpacity = bubbleOpacity,
                // 0.2.41：讨论串里的语音气泡也能点按播放（播放态与回调复用主对话页的）。
                voicePlayer = voicePlayer,
                onVoicePlayToggle = toggleVoicePlay,
                onBack = { threadMessage = null },
            )
        }
        return
    }

    // 0.2.28：壁纸改回静态（用户定：取消壁纸动态）——背景直接画在 Scaffold 上，
    // 不再另起一层、不再动；Scaffold 保持透明。
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding().chatBackground(background),
        containerColor = Color.Transparent,
        topBar = {
            // 0.2.3：顶栏透明，露出聊天背景——整屏一个色，别像 0.2.2 那样顶上一块纯黑。
            // 0.2.4：群聊顶栏加头像 + 成员数/在线数（官方样式），别只有光秃秃一个标题。
            // 0.2.56：顶栏变玻璃（LiquidGlassBox：Haze 模糊 + AGSL 折射 + 边缘高光）。
            // 壁纸是照片、有纹理，折射在这里最看得出来；消息从顶栏下面滑过时，
            // 玻璃里能看到模糊的气泡。子页（频道信息等）的顶栏这次不动。
            LiquidGlassBox(
                hazeState = chatHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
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
                                    // 0.2.42：已删号的对话顶栏显示“已删除账号”。
                                    // 0.2.75：设了本地别名时顶栏显示别名，否则显示对话原标题
                                    //（用 headerItem 的实时标题，不用导航时传入的 title 参数）。
                                    text = aliases["$currentAccountId:$chatId"]?.takeIf { it.isNotBlank() }
                                        ?: item.displayTitle(text.deletedAccount),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = when (item.type) {
                                    ChatType.Group -> {
                                        val online = onlineMemberCounts[chatId]
                                        when {
                                            // 0.2.14：成员数走官方紧缩格式（93.3K 式）。
                                            memberCount > 0 && online != null ->
                                                "${formatShortNumber(memberCount)} 位成员，${formatShortNumber(online)} 人在线"
                                            memberCount > 0 -> "${formatShortNumber(memberCount)} 位成员"
                                            else -> null
                                        }
                                    }
                                    ChatType.Channel -> {
                                        // 0.2.14：订阅数走官方紧缩格式（93.3K 式）。
                                        if (memberCount > 0) "${formatShortNumber(memberCount)} 位订阅者" else null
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
                        Text(effectiveTitle)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        // 0.2.8：返回时把输入框里的内容存成草稿（下次进对话接着写）。
                        scope.launch { repository.saveDraft(chatId, input) }
                        onBack()
                    }) {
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
                        // 0.2.40：总结聊天——取最近约 100 条文本消息发给 AI，对话框里显示。
                        DropdownMenuItem(
                            text = { Text(text.aiSummarize) },
                            onClick = {
                                showOverflowMenu = false
                                summarizeChat()
                            },
                            leadingIcon = {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            },
                        )
                        // 0.2.70：已定时消息——看本聊天已定时未发的消息，可取消。
                        DropdownMenuItem(
                            text = { Text(text.scheduledList) },
                            onClick = {
                                showOverflowMenu = false
                                showScheduledList = true
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Schedule, contentDescription = null)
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
                        // 0.2.42：退群——只对群组/频道显示；非成员（可加入/已申请）不显示，
                        // 加入栏才是他们的入口。UNKNOWN（成员状态还没查到）先显示，不挡路。
                        if ((isGroup || isChannel) &&
                            joinState != ChatRepository.JoinState.JOINABLE &&
                            joinState != ChatRepository.JoinState.REQUEST_NEEDED &&
                            joinState != ChatRepository.JoinState.REQUEST_SENT
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isChannel) text.leaveChannel else text.leaveGroup,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showLeaveConfirm = true
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.ExitToApp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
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
            }
        },
        bottomBar = {
            // 0.2.76：合并发送选择模式——底部栏变“已选 N 条 + 取消 + 合并发送”，
            // 顶掉加入栏/静音行/输入框；退出模式后恢复原样。
            if (combineSelected.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { combineSelected = emptySet() }) {
                        Text(text.cancel)
                    }
                    Text(
                        text = text.combineSelected.format(combineSelected.size),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = ChatBodyStyle,
                    )
                    Button(
                        onClick = { sendCombined() },
                        enabled = combineSelected.size >= 2,
                    ) {
                        Text(text.combineSend)
                    }
                }
            } else if (joinState == ChatRepository.JoinState.JOINABLE ||
                joinState == ChatRepository.JoinState.REQUEST_NEEDED ||
                joinState == ChatRepository.JoinState.REQUEST_SENT
            ) {
                // 0.2.41：非成员群组/频道——底部加入栏（官方样式：蓝色满宽按钮），
                // 代替输入框（群组）与静音行（频道）。已申请时按钮禁用，防重复点。
                val joinLabel = when (joinState) {
                    ChatRepository.JoinState.REQUEST_SENT -> text.joinRequested
                    ChatRepository.JoinState.REQUEST_NEEDED ->
                        if (isChannel) text.requestJoinChannel else text.requestJoinGroup
                    else -> if (isChannel) text.joinChannel else text.joinGroup
                }
                val joinEnabled = joinState != ChatRepository.JoinState.REQUEST_SENT && !joining
                // 0.2.61：加入栏变玻璃胶囊（LiquidGlassBox；关着开关时只剩外层
                // Box，内 padding 为 0，布局与原来一模一样）。
                LiquidGlassBox(
                    hazeState = chatHazeState,
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                    enabled = liquidGlass,
                    blurEnabled = !powerSaver,
                    shape = RoundedCornerShape(24.dp),
                ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .padding(if (liquidGlass) 12.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 0.2.42：申请页验证横条——REQUEST_SENT 期间常驻在加入栏上方。
                    // 验证在守卫机器人私聊里（验证码图片，约 120 秒过期）：横条要显眼，
                    // 找到就点开进机器人私聊（打开跳未读、落在验证消息上），没找到显示
                    // 等待态 + 刷新。
                    if (joinState == ChatRepository.JoinState.REQUEST_SENT) {
                        val foundBot = guardBotChat
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                .clickable(enabled = foundBot != null) {
                                    val bot = foundBot ?: return@clickable
                                    onOpenChat(bot.chatId, bot.title)
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (foundBot != null) {
                                                "${text.guardBotArrived}（${foundBot.title}）"
                                            } else {
                                                text.guardBotWaiting
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (foundBot != null) {
                                                text.guardBotExpiry
                                            } else {
                                                text.guardBotNoVerifyHint
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (foundBot != null) {
                                        TextButton(onClick = { onOpenChat(foundBot.chatId, foundBot.title) }) {
                                            Text(text.guardBotGoVerify)
                                        }
                                    } else {
                                        if (guardBotSearching) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        } else {
                                            TextButton(onClick = { refreshGuardBot(false) }) {
                                                Text(text.guardBotRefresh)
                                            }
                                        }
                                        // 0.2.42：“验证没来”也是正常状态——给明确的下一步：
                                        // 重新申请（再调一次 JoinChat，服务端重发验证或给明确
                                        // 错误），60 秒冷却防连点（封禁期内再点也是服务端
                                        // 报错，别刷屏）。
                                        val cooling = reapplyCooldownSec > 0
                                        TextButton(
                                            onClick = {
                                                if (joining || cooling) return@TextButton
                                                reapplyCooldownSec = 60
                                                onJoinClick()
                                            },
                                            enabled = !joining && !cooling,
                                        ) {
                                            Text(
                                                if (cooling) {
                                                    "${text.guardBotReapply}（${reapplyCooldownSec}s）"
                                                } else {
                                                    text.guardBotReapply
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                    Button(
                        onClick = onJoinClick,
                        enabled = joinEnabled,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        if (joining) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (joining) text.joining else joinLabel,
                            style = ChatBodyStyle,
                        )
                    }
                    }
                }
                }
            } else if (isChannel && !canPostToChannel) {
                // 0.2.47：频道底部是静音开关——只针对纯订阅者（官方样式）。
                // 自己管理的频道（创建者/有发帖权的管理员）走正常输入框
                // （canPostToChannel）：管理员发消息就是以频道身份发帖。
                // 0.2.7 的“一律不能发消息”是错的。
                // 0.2.61：频道静音行变玻璃胶囊（关着开关时只剩外层 Box，
                // 内 padding 为 0，布局与原来一模一样）。
                LiquidGlassBox(
                    hazeState = chatHazeState,
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                    enabled = liquidGlass,
                    blurEnabled = !powerSaver,
                    shape = RoundedCornerShape(24.dp),
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(if (liquidGlass) 8.dp else 0.dp),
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
                }
            } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showEmoji) {
                    EmojiPanel(onPick = { emoji -> input += emoji })
                }
                // 0.2.8：回复栏（长按消息 → 回复）：显示被回复人的名字 + 内容预览，
                // 点 ✕ 取消；发出去就是对原帖的回复（sendText 的 replyTo）。
                val replyTarget = replyingTo
                if (replyTarget != null) {
                    // 0.2.61：回复栏变玻璃条（LiquidGlassBox；关着开关时只剩外层
                    // Box，内 padding 为 0，布局与原来一模一样）。
                    LiquidGlassBox(
                        hazeState = chatHazeState,
                        modifier = Modifier.fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp),
                        enabled = liquidGlass,
                        blurEnabled = !powerSaver,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .padding(
                                horizontal = if (liquidGlass) 12.dp else 0.dp,
                                vertical = if (liquidGlass) 8.dp else 0.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.width(2.dp).height(32.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(1.dp),
                                ),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "回复 ${replyTarget.senderName.ifEmpty { "消息" }}",
                                style = ChatQuoteNameStyle,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val replyPreview = replyTarget.text.ifEmpty {
                                when {
                                    replyTarget.photoFileId != 0 -> "[图片]"
                                    replyTarget.videoFileId != 0 -> "[视频]"
                                    replyTarget.voiceDurationSec > 0 -> "[语音]"
                                    replyTarget.stickerFileId != 0 -> "[贴纸]"
                                    else -> ""
                                }
                            }
                            if (replyPreview.isNotEmpty()) {
                                Text(
                                    text = replyPreview,
                                    style = ChatQuotePreviewStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { replyingTo = null }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "取消回复",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    }
                }
                // 0.2.74：机器人命令菜单——输入框以 / 开头时，在输入框上方列出该聊天
                // 机器人可用命令（按已输前缀过滤）；点一下直接发出去（带换号发也走
                // 同一条 send，行为与手动输完点发送一致）。输了空格（开始写参数）
                // 就收起来，不挡输入。
                if (botCommands.isNotEmpty() && input.startsWith("/") && !input.contains(" ")) {
                    val prefix = input.drop(1)
                    val matched = botCommands.filter {
                        it.command.startsWith(prefix, ignoreCase = true)
                    }
                    if (matched.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 4.dp)
                                .heightIn(max = 216.dp)
                                .verticalScroll(rememberScrollState())
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                    RoundedCornerShape(16.dp),
                                )
                                .padding(vertical = 4.dp),
                        ) {
                            matched.forEach { cmd ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable {
                                            input = "/${cmd.command}"
                                            send(false)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "/${cmd.command}",
                                        style = ChatBodyStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    if (cmd.description.isNotEmpty()) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = cmd.description,
                                            style = ChatBodyStyle,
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
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // 0.2.69：同群换号发言——输入框最左的发消息账号头像（只在
                    // 群组/频道显示，私聊没有意义）；点开选号弹窗。选了别的号
                    // 时头像换成那个号，右下角带该号色点，一眼能看出来。
                    if (isGroup || isChannel) {
                        val senderId = sendAsAccountId ?: currentAccountId
                        val senderAccount = accounts.firstOrNull { it.id == senderId }
                        val senderName = senderAccount?.let {
                            it.displayName.ifBlank { it.phone }
                        } ?: ""
                        Box(
                            modifier = Modifier.size(40.dp)
                                .clip(CircleShape)
                                .clickable { showSendAsPicker = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            AvatarImage(
                                file = senderAvatars[senderId],
                                name = senderName,
                                size = 40.dp,
                            )
                            if (sendAsAccountId != null) {
                                Box(
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(accountColorFor(accounts, senderId))
                                        .border(
                                            2.dp,
                                            MaterialTheme.colorScheme.surface,
                                            CircleShape,
                                        ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    // 0.2.4：表情按钮（0.2.69 起换号头像在它左边），点开表情面板。
                    // 0.2.61：开玻璃时是玻璃圆钮（GlassCircleButton，40dp），
                    // 关着时还是原来的 IconButton（48dp），位置与功能不变。
                    if (liquidGlass) {
                        GlassCircleButton(
                            onClick = { showEmoji = !showEmoji },
                            isDark = isDark,
                            enabled = true,
                        ) {
                            Icon(
                                Icons.Default.Mood,
                                contentDescription = text.emoji,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    } else {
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
                    }
                    // 0.2.41：录音中输入框换成录音状态条（红点 + 计时 + 提示），
                    // 麦克风按钮留在原位（手指正按着它，换掉会断掉按住手势）。
                    val recordingState = voiceRecording
                    if (recordingState != null) {
                        Row(
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color.Red),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatDuration(recordingState.seconds),
                                style = ChatBodyStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (recordingState.cancelArmed) text.voiceRecordCancel else text.voiceRecordHint,
                                style = ChatBodyStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                    // 0.2.61：输入框变玻璃胶囊（LiquidGlassBox，圆角 24dp；开着时
                    // TextField 容器色改透明、玻璃透出来；关着时只剩外层 Box，
                    // 颜色与原来一模一样）。录音状态条不包玻璃（瞬时态）。
                    LiquidGlassBox(
                        hazeState = chatHazeState,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        enabled = liquidGlass,
                        blurEnabled = !powerSaver,
                        shape = RoundedCornerShape(24.dp),
                    ) {
                    TextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                            onSend = { send(false) },
                        ),
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            // 0.2.61：开玻璃时容器透明（玻璃底透出来），关着时原色。
                            focusedContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        textStyle = ChatBodyStyle,
                    )
                    }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    // 0.2.61：开玻璃时是玻璃圆钮（GlassCircleButton），关着时
                    // 还是原来的 IconButton，位置与功能不变。
                    if (liquidGlass) {
                        GlassCircleButton(
                            onClick = { showAttachMenu = true },
                            isDark = isDark,
                            enabled = true,
                        ) {
                            Icon(
                                Icons.Default.AttachFile,
                                contentDescription = text.attach,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Default.AttachFile,
                                contentDescription = text.attach,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    // 0.2.73：附件菜单（图片 / 文件）——照 ⋮ 菜单的 DropdownMenu 做法。
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(text.attachPhoto) },
                            onClick = {
                                showAttachMenu = false
                                photoPicker.launch("image/*")
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Image, contentDescription = null)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text.attachFile) },
                            onClick = {
                                showAttachMenu = false
                                filePicker.launch(arrayOf("*/*"))
                            },
                            leadingIcon = {
                                Icon(Icons.Default.AttachFile, contentDescription = null)
                            },
                        )
                        // 0.2.74：附件菜单加三项——投票（弹窗填问题+选项）、位置（取当前位置发出去）、联系人（系统选择器选名片）。
                        DropdownMenuItem(
                            text = { Text(text.attachPoll) },
                            onClick = {
                                showAttachMenu = false
                                pollQuestion = ""
                                pollOptions = listOf("", "")
                                pollAnonymous = true
                                pollMultiple = false
                                showPollDialog = true
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Poll, contentDescription = null)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (locating) text.locationSending else text.attachLocation) },
                            onClick = {
                                showAttachMenu = false
                                requestLocationAndSend()
                            },
                            leadingIcon = {
                                Icon(Icons.Default.LocationOn, contentDescription = null)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(text.attachContact) },
                            onClick = {
                                showAttachMenu = false
                                contactPicker.launch(
                                    Intent(
                                        Intent.ACTION_PICK,
                                        ContactsContract.Contacts.CONTENT_URI,
                                    ),
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Person, contentDescription = null)
                            },
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    // 0.2.4：有文字时实心强调蓝圆 + 白纸飞机；没文字时蓝色圆形语音按钮（官方样式）。
                    if (input.isNotBlank()) {
                        Box(
                            modifier = Modifier.size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                // 0.2.70：长按发送键打开定时发送（点按仍是直接发）。
                                .combinedClickable(
                                    onClick = { send(false) },
                                    onLongClick = { showSendOptions = true },
                                ),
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
                        // 0.2.41：按住麦克风录音（官方用法：按住录、松开发、上滑取消）。
                        // 注意：按钮在录音全程必须留在组合里（换掉会断掉按住手势），
                        // 所以录音时只变红、不替换；输入框那格才换成录音状态条。
                        // pointerInput(Unit) 不随重组重启，块里读的 voiceRecording
                        // 等态都是 by 委托，每次执行都读最新值。
                        val recordingNow = voiceRecording != null
                        Box(
                            modifier = Modifier.size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (recordingNow) Color.Red
                                    else MaterialTheme.colorScheme.primary,
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown()
                                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                                            // OPUS/OGG 录音是 API 29 才有的：低版本机器
                                            // 保持老样子（诚实说即将推出），别硬开。
                                            Toast.makeText(context, "语音消息即将推出", Toast.LENGTH_SHORT).show()
                                        } else if (ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO,
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else {
                                            voiceRecording = VoiceRecordingUiState(seconds = 0, cancelArmed = false)
                                            val started = voiceRecorder.start(scope) { sec ->
                                                voiceRecording = voiceRecording?.copy(seconds = sec)
                                            }
                                            if (!started) {
                                                voiceRecording = null
                                                Toast.makeText(context, text.voiceRecordFailed, Toast.LENGTH_SHORT).show()
                                            } else {
                                                // 跟踪手指：上滑超过 80dp 就进入取消态，
                                                // 滑回来就解除（每帧重算，不锁死）。
                                                var cancel = false
                                                val cancelThresholdPx = with(density) { 80.dp.toPx() }
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val y = event.changes.firstOrNull()?.position?.y
                                                    val up = if (y != null) {
                                                        down.position.y - y > cancelThresholdPx
                                                    } else {
                                                        cancel
                                                    }
                                                    if (up != cancel) {
                                                        cancel = up
                                                        voiceRecording = voiceRecording?.copy(cancelArmed = cancel)
                                                    }
                                                    if (event.changes.all { it.changedToUpIgnoreConsumed() }) break
                                                }
                                                voiceRecording = null
                                                if (cancel) {
                                                    voiceRecorder.cancel()
                                                } else {
                                                    val result = voiceRecorder.stop()
                                                    if (result == null) {
                                                        Toast.makeText(context, text.voiceTooShort, Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        scope.launch {
                                                            val ok = repository.sendVoiceNoteAwait(
                                                                chatId,
                                                                result.file,
                                                                result.durationSec,
                                                                result.waveform,
                                                                replyToMessageId = replyingTo?.id ?: 0L,
                                                            )
                                                            if (ok) {
                                                                replyingTo = null
                                                                NotificationHelper.playSendSound(context, settings)
                                                            } else {
                                                                Toast.makeText(context, text.voiceSendFailed, Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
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
        // 0.2.19：内容区外层改 Box——一键到底按钮贴内容区右下角（输入框上方，照官方），
        // 须放在 Column 之外：按钮的 AnimatedVisibility 不能处在 ColumnScope 里，
        // 否则 Kotlin 把它解析成 ColumnScope 扩展、在 Box/LazyColumn 嵌套里编不过
        // （0.2.19 首版 CI 失败实证）；消息列仍在 Column 里，0.2.5 的进场动画不受影响。
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 0.2.4：置顶消息栏（顶栏下面一条，点它跳到那条消息）。
            val pinnedMessage = pinned
            if (pinnedMessage != null) {
                PinnedMessageBar(
                    message = pinnedMessage,
                    label = text.pinnedMessage,
                    onClick = { scrollToMessage(pinnedMessage.id) },
                    liquidGlass = liquidGlass,
                    hazeState = chatHazeState,
                    powerSaver = powerSaver,
                )
            }
            // 0.2.7：链接点按走“应用内浏览器”开关（见 LinkHelper），包住整个消息列。
            LinkUriHandlerProvider(settings) {
            LazyColumn(
                state = listState,
                // 0.2.4：消息列左右留边、整体往中间收（官方样式），气泡不贴屏幕边。
                // 0.2.56：消息列是 Haze 的背景层（Modifier.haze(chatHazeState)）——
                // 顶栏的 hazeChild 采的就是它。消息从顶栏下面滑过时，顶栏玻璃里
                // 能看到模糊的气泡。开关关着时 haze 不画东西。
                modifier = Modifier.weight(1f).fillMaxWidth().then(
                    if (liquidGlass) Modifier.haze(chatHazeState) else Modifier,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                itemsIndexed(displayItems, key = { _, item ->
                    when (item) {
                        is DisplayItem.Message -> item.message.id
                        // 0.2.46：相册项的 key 用第一张的 id（稳定，前插不误判）。
                        is DisplayItem.Album -> item.messages.first().id
                        DisplayItem.UnreadDivider -> -1L
                    }
                }) { index, item ->
                    if (item is DisplayItem.UnreadDivider) {
                        // 0.2.14：未读分割线（全宽一行，插在第一条未读消息之前）。
                        UnreadDivider()
                        return@itemsIndexed
                    }
                    // 0.2.46：相册项——整组拼一个气泡（宫格），一张时间戳、配文只显示
                    // 一次；点其中一张进全屏看图，长按其中一张出那张的操作菜单。
                    // 长按不包在外层（单条的 combinedClickable 只认一条消息），
                    // 每格自己处理长按，见 AlbumPhotoCell 的 onLongPress。
                    if (item is DisplayItem.Album) {
                        val album = item.messages
                        val firstMessage = album.first()
                        val prevMessage: ChatMessage? = when {
                            index == 0 -> null
                            displayItems[index - 1] is DisplayItem.Message ->
                                (displayItems[index - 1] as DisplayItem.Message).message
                            displayItems[index - 1] is DisplayItem.Album ->
                                (displayItems[index - 1] as DisplayItem.Album).messages.last()
                            index >= 2 -> displayItems[index - 2].lastMessage()
                            else -> null
                        }
                        val showDate = prevMessage == null ||
                            messageDateKey(firstMessage.time) != messageDateKey(prevMessage.time)
                        // 引用原消息：只看第一张的引用（配文也在第一张上）。
                        val quotedFromList = if (firstMessage.replyToMessageId != 0L) {
                            messages.firstOrNull { it.id == firstMessage.replyToMessageId }
                        } else {
                            null
                        }
                        val quoted = quotedFromList ?: quotedCache[firstMessage.replyToMessageId]
                        LaunchedEffect(firstMessage.replyToMessageId) {
                            if (firstMessage.replyToMessageId != 0L && quotedFromList == null &&
                                !quotedCache.containsKey(firstMessage.replyToMessageId)
                            ) {
                                val targetChat =
                                    if (firstMessage.replyToChatId != 0L) firstMessage.replyToChatId
                                    else chatId
                                repository.getMessage(targetChat, firstMessage.replyToMessageId)?.let {
                                    quotedCache[firstMessage.replyToMessageId] = it
                                }
                            }
                        }
                        // 0.2.5：消息进场动画（新消息淡入+上滑），只给最新一条加。
                        val isNewest = album.last().id == messages.lastOrNull()?.id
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
                                    DateSeparator(label = formatMessageDate(firstMessage.time))
                                }
                                val albumBubble: @Composable () -> Unit = {
                                    AlbumBubble(
                                        messages = album,
                                        isRead = firstMessage.isOutgoing &&
                                            album.last().id <= readWaterline,
                                        client = client,
                                        settings = settings,
                                        quotedMessage = quoted,
                                        onQuoteClick = {
                                            if (firstMessage.replyToMessageId != 0L) {
                                                scrollToMessage(firstMessage.replyToMessageId)
                                            }
                                        },
                                        repository = repository,
                                        photoMessages = photoMessages,
                                        bubbleRadius = bubbleRadius,
                                        bubbleOpacity = bubbleOpacity,
                                        pureBlack = pureBlack,
                                        messageFontSize = messageFontSize,
                                        onLongPressMessage = {
                                            if (combineSelected.isNotEmpty()) toggleCombine(it) else longPressMessage = it
                                        },
                                    )
                                }
                                if (isGroup) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Bottom,
                                    ) {
                                        if (firstMessage.isOutgoing) {
                                            Box(modifier = Modifier.weight(1f)) { albumBubble() }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            SenderAvatar(message = firstMessage, repository = repository)
                                        } else {
                                            SenderAvatar(message = firstMessage, repository = repository)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(modifier = Modifier.weight(1f)) { albumBubble() }
                                        }
                                    }
                                } else {
                                    albumBubble()
                                }
                            }
                        }
                        return@itemsIndexed
                    }
                    val message = (item as DisplayItem.Message).message
                    // 同一天的第一条消息前放一个日期胶囊（今天/昨天/月日/年月日）。
                    // 前一条按“上一条消息”算——分割线不算消息，往前再取一条。
                    // 0.2.46：上一项是相册时取相册的最后一张。
                    val prevMessage: ChatMessage? = when {
                        index == 0 -> null
                        displayItems[index - 1] is DisplayItem.Message ->
                            (displayItems[index - 1] as DisplayItem.Message).message
                        displayItems[index - 1] is DisplayItem.Album ->
                            (displayItems[index - 1] as DisplayItem.Album).messages.last()
                        index >= 2 ->
                            displayItems[index - 2].lastMessage()
                        else -> null
                    }
                    val showDate = prevMessage == null ||
                        messageDateKey(message.time) != messageDateKey(prevMessage.time)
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
                        // 0.2.8：长按消息出操作菜单（回复/复制/转发/删除/编辑/置顶）。
                        // 0.2.76：合并发送选择模式——点按/长按切换选中（选中行淡蓝底），
                        // 长按不再出菜单；退出模式后恢复原样。
                        val isCombineSelected = message.id in combineSelected
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .background(
                                    if (isCombineSelected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (combineSelected.isNotEmpty()) {
                                            toggleCombine(message)
                                        }
                                    },
                                    onLongClick = {
                                        if (combineSelected.isNotEmpty()) {
                                            toggleCombine(message)
                                        } else {
                                            longPressMessage = message
                                        }
                                    },
                                ),
                        ) {
                        if (showDate) {
                            DateSeparator(label = formatMessageDate(message.time))
                        }
                        if (isGroup) {
                            // 0.2.4：群聊每条消息左侧显示发送者头像（官方样式），头像列也给了左留边。
                            // 0.2.37：自己发的消息头像放气泡右边（官方同款），别人发的保持左边。
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                if (message.isOutgoing) {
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
                                            onOpenThread = {
                                                CrashLogger.log("Thread open tap chat=$chatId msg=${it.id} replyCount=${it.replyCount}")
                                                threadMessage = it
                                            },
                                            // 0.2.14：评论行右侧分享按钮——走已有的转发选择器。
                                            onShare = { forwardMessage = it },
                                            photoMessages = photoMessages,
                                            bubbleRadius = bubbleRadius,
                                            bubbleOpacity = bubbleOpacity,
                                            pureBlack = pureBlack,
                                            messageFontSize = messageFontSize,
                                            // 0.2.40：语音转文字——转写文字与进行中状态由父级传下来。
                                            transcription = transcriptions[message.id],
                                            transcribing = transcribingId == message.id,
                                            onTranscriptionClick = { t ->
                                                clipboard.setText(AnnotatedString(t))
                                                Toast.makeText(context, text.aiCopied, Toast.LENGTH_SHORT).show()
                                            },
                                            // 0.2.41：语音播放——播放态由父级传下来。
                                            voicePlaying = voicePlayer.isPlaying(message.id),
                                            voicePositionSec = if (voicePlayer.isPlaying(message.id)) voicePlayer.positionSec else 0,
                                            onVoicePlayToggle = { toggleVoicePlay(message) },
                                            // 0.2.70：语音倍速——倍速态与切换回调由父级传下来。
                                            voiceSpeed = voicePlayer.speed,
                                            onVoiceSpeedCycle = { voicePlayer.cycleSpeed() },
                                            // 0.2.48：单张图的长按回调（图上点按吃手势，不传就没菜单）。
                                            onLongPressMessage = {
                                            if (combineSelected.isNotEmpty()) toggleCombine(it) else longPressMessage = it
                                        },
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    SenderAvatar(message = message, repository = repository)
                                } else {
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
                                            onOpenThread = {
                                                CrashLogger.log("Thread open tap chat=$chatId msg=${it.id} replyCount=${it.replyCount}")
                                                threadMessage = it
                                            },
                                            // 0.2.14：评论行右侧分享按钮——走已有的转发选择器。
                                            onShare = { forwardMessage = it },
                                            photoMessages = photoMessages,
                                            bubbleRadius = bubbleRadius,
                                            bubbleOpacity = bubbleOpacity,
                                            pureBlack = pureBlack,
                                            messageFontSize = messageFontSize,
                                            // 0.2.40：语音转文字——转写文字与进行中状态由父级传下来。
                                            transcription = transcriptions[message.id],
                                            transcribing = transcribingId == message.id,
                                            onTranscriptionClick = { t ->
                                                clipboard.setText(AnnotatedString(t))
                                                Toast.makeText(context, text.aiCopied, Toast.LENGTH_SHORT).show()
                                            },
                                            // 0.2.41：语音播放——播放态由父级传下来。
                                            voicePlaying = voicePlayer.isPlaying(message.id),
                                            voicePositionSec = if (voicePlayer.isPlaying(message.id)) voicePlayer.positionSec else 0,
                                            onVoicePlayToggle = { toggleVoicePlay(message) },
                                            // 0.2.70：语音倍速——倍速态与切换回调由父级传下来。
                                            voiceSpeed = voicePlayer.speed,
                                            onVoiceSpeedCycle = { voicePlayer.cycleSpeed() },
                                            // 0.2.48：单张图的长按回调（图上点按吃手势，不传就没菜单）。
                                            onLongPressMessage = {
                                            if (combineSelected.isNotEmpty()) toggleCombine(it) else longPressMessage = it
                                        },
                                        )
                                    }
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
                                onOpenThread = {
                                    CrashLogger.log("Thread open tap chat=$chatId msg=${it.id} replyCount=${it.replyCount}")
                                    threadMessage = it
                                },
                                // 0.2.14：评论行右侧分享按钮——走已有的转发选择器。
                                onShare = { forwardMessage = it },
                                photoMessages = photoMessages,
                                bubbleRadius = bubbleRadius,
                                bubbleOpacity = bubbleOpacity,
                                pureBlack = pureBlack,
                                messageFontSize = messageFontSize,
                                // 0.2.40：语音转文字——转写文字与进行中状态由父级传下来。
                                transcription = transcriptions[message.id],
                                transcribing = transcribingId == message.id,
                                onTranscriptionClick = { t ->
                                    clipboard.setText(AnnotatedString(t))
                                    Toast.makeText(context, text.aiCopied, Toast.LENGTH_SHORT).show()
                                },
                                // 0.2.41：语音播放——播放态由父级传下来。
                                voicePlaying = voicePlayer.isPlaying(message.id),
                                voicePositionSec = if (voicePlayer.isPlaying(message.id)) voicePlayer.positionSec else 0,
                                onVoicePlayToggle = { toggleVoicePlay(message) },
                                // 0.2.70：语音倍速——倍速态与切换回调由父级传下来。
                                voiceSpeed = voicePlayer.speed,
                                onVoiceSpeedCycle = { voicePlayer.cycleSpeed() },
                                // 0.2.48：单张图的长按回调（图上点按吃手势，不传就没菜单）。
                                onLongPressMessage = {
                                            if (combineSelected.isNotEmpty()) toggleCombine(it) else longPressMessage = it
                                        },
                            )
                        }
                        } // Column（0.2.8 长按包装）
                    } // AnimatedVisibility（0.2.5 消息进场动画）
                }
            }
            } // LinkUriHandlerProvider（0.2.7）
        } // Column（消息列）
        // 0.2.19：一键到底按钮（照官方）：没滚到底时出现，点一下滚到最后一条；
        // 未读数 >0 时顶上挂蓝色角标。
        // 0.2.27：角标改单调水位——只数 id 在 (readUpToId, entryLatestId] 内的
        // 消息；滚过去的水位就推上去，往回滚不再复活。0.2.26 的视口相对算法
        // （下标 >= firstVisibleItemIndex）一往上滚就把同一批消息重新数进来，
        // 角标复活，就是这次要修的 bug。
        // 到底判断包进 derivedStateOf：最后可见项下标 >= size - 2 算到底
        // （与 0.2.25 的 nearBottom 口径一致，留 1 项容差）。layoutInfo 每滚
        // 一像素就变，直接在组合里读（0.2.26 的写法）等于让整个 ChatScreen
        // 每帧重组，是上下滚卡顿的主因之一；derivedStateOf 只有布尔值翻转时
        // 才触发重组。canScrollForward 也一样（它同样读 layoutInfo），一起
        // 包进来；保留它是为首帧 layoutInfo 还没出来时不闪一下按钮。
        // 下标守卫同 0.2.16：列表为空（size - 1 = -1）时不滚。
        // 注意：它必须是外层 Box 的直接子项（ColumnScope 之外），否则
        // AnimatedVisibility 会被解析成 ColumnScope 扩展、编不过（首版 CI 失败）。
        val liveUnreadCount = remember(displayItems, unreadDividerId, readUpToId, entryLatestId) {
            if (unreadDividerId == 0L || entryLatestId == 0L) 0
            else displayItems.sumOf { item ->
                when (item) {
                    is DisplayItem.Message -> if (item.message.id > readUpToId &&
                        item.message.id <= entryLatestId
                    ) 1 else 0
                    // 0.2.46：相册里的每张图都单独计数。
                    is DisplayItem.Album -> item.messages.count {
                        it.id > readUpToId && it.id <= entryLatestId
                    }
                    DisplayItem.UnreadDivider -> 0
                }
            }
        }
        // 0.2.28：isAtBottom 抽成单独的 derivedStateOf——到底判断（最后可见项
        // 下标 >= size - 2）按钮和“拉到底默认全部已读”两处共用。
        val isAtBottom by remember(displayItems) {
            derivedStateOf {
                val lastVisible =
                    listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                displayItems.isNotEmpty() && lastVisible >= displayItems.size - 2
            }
        }
        // 0.2.41：非成员群/频道首载历史时消息区还是空的——居中显示“加载中…”
        // （官方截图里骨架占位 + 顶部“加载中...”的意思），别一片空白卡死；
        // 首载放弃/取完后 loadingHistoryIds 里没这个对话，提示自动消失。
        if (messages.isEmpty() && chatId in loadingHistoryIds) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = text.loadingHistory,
                    style = ChatBodyStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val jumpButtonVisible by remember(displayItems) {
            derivedStateOf { listState.canScrollForward && !isAtBottom }
        }
        // 0.2.28：拉到底默认全部已读——0.2.27 的水位只按视口顶边上面那条消息推进，
        // 拉到底时视口里还看得见的几条未读没被推进去（它们在顶边之下、还没滚过去），
        // 往回一滚角标又把它们数出来。所以到底时水位直接拉满到 entryLatestId，
        // 角标归零且不再回来。列表很短、一屏能放下时到底一开始就为真，水位直接
        // 拉满、角标 0，是对的（都看得见就是都读了）；落在分割线时没到底，
        // 不会提前清零。
        LaunchedEffect(isAtBottom) {
            if (!isAtBottom) return@LaunchedEffect
            // 0.2.32：到底被观测到、且首载已完时，初始落地确认（只针对
            // divider==0 的对话；手动拉到底同样算落地）。
            if (unreadDividerId == 0L && chatId !in loadingHistoryIds) {
                initialLanded = true
            }
            // 0.2.30：拉到底 = 实际看到了最新一条，立刻落盘 lastViewed（不等
            // onDispose，进程被杀也不丢）；同时再调一次 markChatRead——这时
            // flow 里已有最新消息，服务端水位也推到最新，第二次进来直接无未读。
            // 目标 id 取当时最新（lastMessageId）、锁存值与水位的三者最大，
            // 不再只信 entryLatestId（它可能锁存在同步滞后的旧值上）；写盘只增
            // 不减；mark 带上已见最新 id 作下限（见 markChatReadAwait）。
            val newestId = maxOf(lastMessageId ?: 0L, entryLatestId, readUpToId)
            if (newestId == 0L) return@LaunchedEffect
            if (newestId > readUpToId) {
                readUpToId = newestId
            }
            val stored = settings.getLastViewedMessageId(chatId)
            if (newestId > stored) {
                settings.setLastViewedMessageId(chatId, newestId)
            }
            CrashLogger.log("ChatRead bottom chat=$chatId lastViewed=$newestId stored=$stored")
            repository.markChatRead(chatId, newestId)
        }
        AnimatedVisibility(
            visible = jumpButtonVisible,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(200)),
        ) {
            // 外层 Box 不裁剪：角标要探出按钮顶边（官方样式），不能放在 clip 里面。
            // 点按放在内层圆形按钮上，水波纹才是圆的；角标只是信息展示，不用点。
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.size(56.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable {
                            scope.launch {
                                val lastIndex = displayItems.size - 1
                                if (lastIndex >= 0) {
                                    listState.animateScrollToItem(lastIndex)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = "到底部",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(28.dp),
                    )
                }
                if (liveUnreadCount > 0) {
                    Box(
                        modifier = Modifier.align(Alignment.TopCenter)
                            .offset(y = (-10).dp)
                            .background(
                                MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (liveUnreadCount > 999) "999+" else liveUnreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
        } // Box（0.2.19：内容区外层，一键到底按钮的定位容器）
    }

    // 0.2.8：长按消息的操作菜单（回复/复制/转发/删除/编辑/置顶）。
    // 0.2.48：相册整删——长按的图属于一个相册（同 mediaAlbumId 且本对话
    // 里不止一张）时，菜单多一行「删除整个相册」，确认后整组一起删。
    val pressed = longPressMessage
    if (pressed != null) {
        val pressedAlbum = if (pressed.mediaAlbumId != 0L) {
            messages.filter { it.mediaAlbumId == pressed.mediaAlbumId }
        } else {
            emptyList()
        }
        MessageLongPressMenu(
            message = pressed,
            text = text,
            isPinned = pinned?.id == pressed.id,
            liquidGlass = liquidGlass,
            isDark = isDark,
            onDismiss = { longPressMessage = null },
            onReply = {
                replyingTo = pressed
                longPressMessage = null
            },
            onEdit = {
                editingMessage = pressed
                longPressMessage = null
            },
            onForward = {
                forwardMessage = pressed
                longPressMessage = null
            },
            onCombine = {
                if (mergeableText(pressed) == null) {
                    Toast.makeText(context, text.combineOnlyText, Toast.LENGTH_SHORT).show()
                } else {
                    combineSelected = setOf(pressed.id)
                }
                longPressMessage = null
            },
            onDelete = {
                deleteMessageTarget = pressed
                longPressMessage = null
            },
            deleteAlbumLabel = if (pressedAlbum.size > 1) {
                text.deleteAlbum + "（${pressedAlbum.size} 张）"
            } else {
                null
            },
            onDeleteAlbum = if (pressedAlbum.size > 1) {
                {
                    deleteAlbumTarget = pressedAlbum
                    longPressMessage = null
                }
            } else {
                null
            },
            onAiDraft = {
                aiDraftTarget = pressed
                longPressMessage = null
            },
            onTranscribe = {
                longPressMessage = null
                transcribeVoice(pressed)
            },
            onTogglePin = {
                longPressMessage = null
                scope.launch {
                    val ok = if (pinned?.id == pressed.id) {
                        repository.unpinMessage(chatId, pressed.id)
                    } else {
                        repository.pinMessage(chatId, pressed.id, false)
                    }
                    if (ok) {
                        pinned = repository.loadPinnedMessage(chatId)
                        Toast.makeText(
                            context,
                            if (pinned?.id == pressed.id) "已置顶" else "已取消置顶",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        Toast.makeText(context, "操作失败", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // 0.2.40：写回复——先选语气，再起草填进输入框（不自动发，用户自己检查再发送）。
    val draftTarget = aiDraftTarget
    if (draftTarget != null) {
        AlertDialog(
            onDismissRequest = { aiDraftTarget = null },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(text.aiDraftReply) },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Column {
                    for ((toneZh, toneLabel) in listOf(
                        "中性" to text.aiToneNeutral,
                        "友好" to text.aiToneFriendly,
                        "正式" to text.aiToneFormal,
                    )) {
                        ChatMenuRow(label = toneLabel, onClick = {
                            aiDraftTarget = null
                            generateDraft(draftTarget, toneZh)
                        })
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { aiDraftTarget = null }) { Text(text.cancel) }
            },
        )
    }

    // 0.2.69：同群换号发言——输入框旁头像点开的账号选择。
    // 点别的号：先等该号 Client 就绪，再查它能不能在这个对话发消息
    //（群组成员 / 频道发帖权）；不在群里或没权限就 Toast，不静默失败，
    // 弹窗不关、可以再选别的号。点当前号直接回到当前号发。
    if (showSendAsPicker) {
        AlertDialog(
            onDismissRequest = { showSendAsPicker = false },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(text.sendAsTitle) },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Column {
                    for (account in accounts) {
                        val isCurrent = account.id == currentAccountId
                        val isSelected = (sendAsAccountId ?: currentAccountId) == account.id
                        val checking = sendAsCheckingId == account.id
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                    else Color.Transparent,
                                )
                                .clickable(enabled = sendAsCheckingId == null) {
                                    if (isCurrent) {
                                        sendAsAccountId = null
                                        showSendAsPicker = false
                                        return@clickable
                                    }
                                    sendAsCheckingId = account.id
                                    scope.launch {
                                        manager.startAccountClient(account.id)
                                        val otherClient = manager.clientFor(account.id)
                                        if (otherClient == null) {
                                            Toast.makeText(context, text.sendAsNotReady, Toast.LENGTH_SHORT).show()
                                            sendAsCheckingId = null
                                            return@launch
                                        }
                                        val ready = withTimeoutOrNull(30_000) {
                                            otherClient.authState.first { it is AuthState.Ready }
                                        } != null
                                        if (!ready) {
                                            Toast.makeText(context, text.sendAsNotReady, Toast.LENGTH_SHORT).show()
                                            CrashLogger.log("SendAs not ready account=${account.id}")
                                            sendAsCheckingId = null
                                            return@launch
                                        }
                                        val otherRepo = sendAsRepos.getOrPut(account.id) {
                                            ChatRepository(otherClient)
                                        }
                                        val canSend = otherRepo.canSendAs(chatId, isChannel)
                                        if (canSend) {
                                            sendAsAccountId = account.id
                                            showSendAsPicker = false
                                        } else {
                                            Toast.makeText(
                                                context,
                                                if (isChannel) text.sendAsCannotPost else text.sendAsNotMember,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            CrashLogger.log(
                                                "SendAs cannot send chat=$chatId account=${account.id} isChannel=$isChannel",
                                            )
                                        }
                                        sendAsCheckingId = null
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarImage(
                                file = senderAvatars[account.id],
                                name = account.displayName.ifBlank { account.phone },
                                size = 40.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.displayName.ifBlank { account.phone },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (account.displayName.isNotBlank()) {
                                    Text(
                                        text = account.phone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else if (isCurrent) {
                                Text(
                                    text = text.sendAsCurrent,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSendAsPicker = false }) { Text(text.cancel) }
            },
        )
    }

    // 0.2.40：聊天总结——进行中转圈，完成后对话框显示（中文要点式），可复制。
    if (aiSummarizing) {
        AlertDialog(
            onDismissRequest = {},
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(text.aiSummaryTitle) },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text.aiSummarizing)
                }
            },
            confirmButton = {},
        )
    }
    val summaryText = aiSummary
    if (summaryText != null) {
        AlertDialog(
            onDismissRequest = { aiSummary = null },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(text.aiSummaryTitle) },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Text(summaryText)
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(summaryText))
                    Toast.makeText(context, text.aiCopied, Toast.LENGTH_SHORT).show()
                    aiSummary = null
                }) { Text("复制") }
            },
            dismissButton = {
                TextButton(onClick = { aiSummary = null }) { Text(text.cancel) }
            },
        )
    }

    // 0.2.41：守卫机器人验证页——GetGuardBotWebAppUrl 取到的地址，WebView
    // 在应用内全屏打开（官方版跳出来的那个验证页）；用户在页里完成验证后，
    // 结果经 UpdateChatJoinResult 回来（上面那个 collector 收），收到就关页。
    // 关掉对话框 = 放弃本次验证（加入状态不变，可再点加入栏重新走一遍）。
    val guardUrl = guardBotUrl
    if (guardUrl != null) {
        Dialog(
            onDismissRequest = { guardBotUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { guardBotUrl = null }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = text.cancel,
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = text.guardBotTitle,
                            style = ChatBodyStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                // 注意：这里的 settings 必须写 this.settings——
                                // ChatScreen 有个同名参数 settings: SettingsStore，
                                // 参数会遮住 WebView 的成员，不写 this 就解析到
                                // SettingsStore 上、javaScriptEnabled 编不过
                                // （0.2.41 第二条流水线即因此失败）。
                                this.settings.javaScriptEnabled = true
                                this.settings.domStorageEnabled = true
                                // 链接留在页里打开，不跳系统浏览器。
                                webViewClient = WebViewClient()
                                loadUrl(guardUrl)
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        // 对话框关掉时销毁 WebView，省得漏 native 资源。
                        onRelease = { it.destroy() },
                    )
                }
            }
        }
    }

    // 0.2.25：发图配文字预览。
    // 0.2.41：一张时走老路（单张预览 + sendPhoto），多张时缩略图排一排、
    // 配文共用一个、点发送走 sendPhotoAlbum（一次发完是一个相册）。
    val pendingPhotos = photosToSend
    if (pendingPhotos.isNotEmpty()) {
        PhotoCaptionDialog(
            uris = pendingPhotos,
            caption = photoCaption,
            onCaptionChange = { photoCaption = it },
            sendOriginal = sendOriginal,
            onSendOriginalChange = { sendOriginal = it },
            onRemoveUri = { uri ->
                photosToSend = photosToSend.filter { it != uri }
                if (photosToSend.isEmpty()) photoCaption = ""
            },
            sending = sendingPhoto,
            onSend = {
                sendingPhoto = true
                scope.launch {
                    // 0.2.70：原图开关开着按文件发、不压缩；关着走老路（相册/单张）。
                    val ok = if (sendOriginal) {
                        if (pendingPhotos.size == 1) {
                            mediaRepository.sendPhotoOriginal(chatId, pendingPhotos[0], photoCaption.trim(), context)
                        } else {
                            mediaRepository.sendPhotoAlbumOriginal(chatId, pendingPhotos, photoCaption.trim(), context)
                        }
                    } else if (pendingPhotos.size == 1) {
                        mediaRepository.sendPhoto(chatId, pendingPhotos[0], photoCaption.trim(), context)
                    } else {
                        mediaRepository.sendPhotoAlbum(chatId, pendingPhotos, photoCaption.trim(), context)
                    }
                    sendingPhoto = false
                    if (ok) {
                        photosToSend = emptyList()
                        photoCaption = ""
                        sendOriginal = false
                    } else {
                        Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = {
                photosToSend = emptyList()
                photoCaption = ""
                sendOriginal = false
            },
            // 0.2.48：发图前编辑入口（单张/多张都能逐张编辑）。
            onEditUri = openPhotoEditor,
            liquidGlass = liquidGlass,
            isDark = isDark,
            text = text,
        )
    }

    // 0.2.73：发送文件框——文件名 + 大小 + 说明，点发送按文档发（说明可空）。
    val pendingFile = fileToSend
    if (pendingFile != null) {
        FileSendDialog(
            uri = pendingFile,
            caption = fileCaption,
            onCaptionChange = { fileCaption = it },
            sending = sendingFile,
            onSend = {
                sendingFile = true
                scope.launch {
                    val ok = mediaRepository.sendDocument(chatId, pendingFile, fileCaption.trim(), context)
                    sendingFile = false
                    if (ok) {
                        fileToSend = null
                        fileCaption = ""
                    } else {
                        Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = {
                fileToSend = null
                fileCaption = ""
            },
            text = text,
        )
    }

    // 0.2.75：发送选项（长按发送键打开）：定时发送 / 静默发送。
    if (showSendOptions) {
        SendOptionsDialog(
            text = text,
            onDismiss = { showSendOptions = false },
            onSchedule = {
                showSendOptions = false
                showScheduleDialog = true
            },
            onSilentSend = {
                showSendOptions = false
                send(true)
            },
        )
    }
    // 0.2.70：定时发送对话框（长按发送键打开）。
    if (showScheduleDialog) {
        ScheduleSendDialog(
            text = text,
            onDismiss = { showScheduleDialog = false },
            onConfirm = { epochSec ->
                showScheduleDialog = false
                sendScheduled(epochSec)
            },
        )
    }
    // 0.2.70：已定时消息列表（⋮ 菜单打开）。
    if (showScheduledList) {
        ScheduledMessagesDialog(
            repository = repository,
            chatId = chatId,
            text = text,
            onDismiss = { showScheduledList = false },
        )
    }
    // 0.2.74：发起投票弹窗（附件菜单“投票”打开；问题 + 2~10 个选项 + 匿名/多选开关）。
    if (showPollDialog) {
        PollCreateDialog(
            text = text,
            question = pollQuestion,
            onQuestionChange = { pollQuestion = it },
            options = pollOptions,
            onOptionsChange = { pollOptions = it },
            isAnonymous = pollAnonymous,
            onAnonymousChange = { pollAnonymous = it },
            allowsMultiple = pollMultiple,
            onMultipleChange = { pollMultiple = it },
            sending = sendingPoll,
            onDismiss = { if (!sendingPoll) showPollDialog = false },
            onConfirm = {
                val q = pollQuestion.trim()
                val opts = pollOptions.map { it.trim() }.filter { it.isNotEmpty() }
                if (q.isEmpty()) {
                    Toast.makeText(context, text.pollNeedQuestion, Toast.LENGTH_SHORT).show()
                } else if (opts.size < 2) {
                    Toast.makeText(context, text.pollNeedOptions, Toast.LENGTH_SHORT).show()
                } else {
                    sendingPoll = true
                    scope.launch {
                        val ok = repository.sendPollAwait(
                            chatId, q, opts, pollAnonymous, pollMultiple,
                        )
                        sendingPoll = false
                        if (ok) {
                            showPollDialog = false
                            NotificationHelper.playSendSound(context, settings)
                        } else {
                            Toast.makeText(context, text.pollSendFailed, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
        )
    }

    // 0.2.48：发图前编辑器——全屏页，确认后把改好的图存临时文件、
    // 替换 photosToSend 里的原 Uri（原图不动）；取消发原图。
    val editUri = editingPhotoUri
    val editBitmap = editingPhotoBitmap
    if (editUri != null && editBitmap != null) {
        PhotoEditorScreen(
            bitmap = editBitmap,
            text = text,
            onConfirm = { edited ->
                scope.launch(Dispatchers.IO) {
                    val file = File(
                        context.filesDir,
                        "edited_${System.currentTimeMillis()}_${(0..9999).random()}.jpg",
                    )
                    var saved: Uri? = null
                    try {
                        FileOutputStream(file).use { out ->
                            edited.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        }
                        saved = Uri.fromFile(file)
                    } catch (_: Exception) {
                        file.delete()
                    }
                    withContext(Dispatchers.Main) {
                        if (saved != null) {
                            photosToSend = photosToSend.map { if (it == editUri) saved else it }
                        } else {
                            Toast.makeText(context, text.sendFailed, Toast.LENGTH_SHORT).show()
                        }
                        editingPhotoUri = null
                        editingPhotoBitmap = null
                    }
                }
            },
            onCancel = {
                editingPhotoUri = null
                editingPhotoBitmap = null
            },
        )
    }

    // 0.2.8：编辑自己的文本消息（EditMessageText）。
    val toEdit = editingMessage
    if (toEdit != null) {
        EditMessageDialog(
            message = toEdit,
            onDismiss = { editingMessage = null },
            liquidGlass = liquidGlass,
            isDark = isDark,
            onSave = { newText ->
                editingMessage = null
                scope.launch {
                    val error = repository.editMessageText(chatId, toEdit.id, newText)
                    Toast.makeText(
                        context,
                        if (error == null) "已编辑" else "编辑失败：$error",
                        if (error == null) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    // 0.2.8：转发目标选择（ForwardMessages，sendCopy=true 转一份副本）。
    val toForward = forwardMessage
    if (toForward != null) {
        ForwardPickerDialog(
            repository = repository,
            message = toForward,
            text = text,
            onDismiss = { forwardMessage = null },
            liquidGlass = liquidGlass,
            isDark = isDark,
            onPicked = { targetChat ->
                forwardMessage = null
                scope.launch {
                    val error = repository.forwardMessages(
                        targetChat.id,
                        chatId,
                        longArrayOf(toForward.id),
                        sendCopy = true,
                    )
                    Toast.makeText(
                        context,
                        if (error == null) "已转发到“${targetChat.displayTitle(text.deletedAccount)}”" else "转发失败：$error",
                        if (error == null) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    // 0.2.8：删除消息二次确认（DeleteMessages；勾“为所有人删除”才撤回）。
    val toDeleteMessage = deleteMessageTarget
    if (toDeleteMessage != null) {
        var revoke by remember(toDeleteMessage.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleteMessageTarget = null },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("删除消息？") },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Column {
                    Text(
                        text = toDeleteMessage.text.ifEmpty {
                            when {
                                toDeleteMessage.photoFileId != 0 -> "[图片]"
                                toDeleteMessage.videoFileId != 0 -> "[视频]"
                                toDeleteMessage.voiceDurationSec > 0 -> "[语音]"
                                toDeleteMessage.stickerFileId != 0 -> "[贴纸]"
                                else -> "这条消息"
                            }
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = revoke,
                            onCheckedChange = { revoke = it },
                        )
                        Text(
                            text = "为所有人删除（撤回）",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteMessageTarget = null
                    scope.launch {
                        val ok = repository.deleteMessages(
                            chatId,
                            longArrayOf(toDeleteMessage.id),
                            revoke,
                        )
                        Toast.makeText(
                            context,
                            if (ok) "已删除" else "删除失败",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteMessageTarget = null }) { Text("取消") }
            },
        )
    }

    // 0.2.48：删除整个相册二次确认——沿用单条的框（标题带张数 +「为所有人
    // 删除」勾选），确认后 DeleteMessages 传整组 id，一次删完。
    val toDeleteAlbum = deleteAlbumTarget
    if (toDeleteAlbum != null) {
        var revokeAlbum by remember(toDeleteAlbum) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleteAlbumTarget = null },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(String.format(text.deleteAlbumTitle, toDeleteAlbum.size)) },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Column {
                    Text(
                        text = "[图片] × ${toDeleteAlbum.size}",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(
                            checked = revokeAlbum,
                            onCheckedChange = { revokeAlbum = it },
                        )
                        Text(
                            text = "为所有人删除（撤回）",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteAlbumTarget = null
                    scope.launch {
                        val ok = repository.deleteMessages(
                            chatId,
                            toDeleteAlbum.map { it.id }.toLongArray(),
                            revokeAlbum,
                        )
                        Toast.makeText(
                            context,
                            if (ok) "已删除" else "删除失败",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteAlbumTarget = null }) { Text("取消") }
            },
        )
    }

    // 0.2.42：退群二次确认（LeaveChat；群主退群会被服务端拒绝，Toast 透传错误原文）。
    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { if (!leaving) showLeaveConfirm = false },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(if (isChannel) text.leaveChannelTitle else text.leaveGroupTitle) },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
                Text(if (isChannel) text.leaveChannelBody else text.leaveGroupBody)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (leaving) return@TextButton
                        leaving = true
                        scope.launch {
                            when (val outcome = repository.leaveChat(chatId)) {
                                is ChatRepository.LeaveOutcome.Done -> {
                                    Toast.makeText(context, text.leaveSuccess, Toast.LENGTH_SHORT).show()
                                    showLeaveConfirm = false
                                    leaving = false
                                    // 退群成功回聊天列表：该聊天从列表消失是正常结果。
                                    onBack()
                                }
                                is ChatRepository.LeaveOutcome.Failed -> {
                                    // 服务端返回的错误原文（比如群主不能退群），别静默。
                                    Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                                    showLeaveConfirm = false
                                    leaving = false
                                }
                            }
                        }
                    },
                    enabled = !leaving,
                ) { Text(text.leaveConfirm, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!leaving) showLeaveConfirm = false },
                    enabled = !leaving,
                ) { Text(text.cancel) }
            },
        )
    }
}

/** 长按消息的操作菜单（0.2.8，Dialog 形式）。 */
@Composable
private fun MessageLongPressMenu(
    message: ChatMessage,
    // 0.2.76：合并发送行文案走 AppStrings（本函数是顶层函数，ChatScreen 的 text 传进来）。
    text: AppText,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onForward: () -> Unit,
    // 0.2.76：合并发送——进选择模式。
    onCombine: () -> Unit,
    onDelete: () -> Unit,
    onTogglePin: () -> Unit,
    onAiDraft: () -> Unit,
    onTranscribe: () -> Unit,
    // 0.2.48：相册整删——长按的是相册里的图时传整组标签 + 回调，菜单多一行。
    deleteAlbumLabel: String? = null,
    onDeleteAlbum: (() -> Unit)? = null,
    // 0.2.61：Liquid Glass 全面开铺——调用方传开关与深色判断（默认关 = 原样）。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = message.text.ifEmpty {
                    when {
                        message.photoFileId != 0 -> "[图片]"
                        message.videoFileId != 0 -> "[视频]"
                        message.voiceDurationSec > 0 -> "[语音]"
                        message.stickerFileId != 0 -> "[贴纸]"
                        else -> "消息"
                    }
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
            if (liquidGlass) DialogBlurBehindEffect()
            Column {
                ChatMenuRow(label = "回复", onClick = onReply)
                if (message.text.isNotBlank()) {
                    ChatMenuRow(
                        label = "复制",
                        onClick = {
                            clipboard.setText(AnnotatedString(message.text))
                            Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                    )
                }
                ChatMenuRow(label = "转发", onClick = onForward)
                // 0.2.76：合并发送——进选择模式（非文字消息点按会 Toast，不进模式）。
                ChatMenuRow(label = text.combineSend, onClick = onCombine)
                // 0.2.40：AI 写回复（文本消息）/ 转文字（语音消息）。
                if (message.text.isNotBlank()) {
                    ChatMenuRow(label = "AI 写回复", onClick = onAiDraft)
                }
                if (message.voiceDurationSec > 0) {
                    ChatMenuRow(label = "转文字", onClick = onTranscribe)
                }
                if (message.isOutgoing && message.text.isNotBlank() &&
                    message.photoFileId == 0 && message.videoFileId == 0 &&
                    message.stickerFileId == 0 && message.voiceDurationSec == 0
                ) {
                    ChatMenuRow(label = "编辑", onClick = onEdit)
                }
                ChatMenuRow(
                    label = if (isPinned) "取消置顶" else "置顶",
                    onClick = onTogglePin,
                )
                ChatMenuRow(label = "删除", danger = true, onClick = onDelete)
                // 0.2.48：相册整删（只对相册里的图显示）。
                if (deleteAlbumLabel != null && onDeleteAlbum != null) {
                    ChatMenuRow(label = deleteAlbumLabel, danger = true, onClick = onDeleteAlbum)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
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

/** 编辑消息对话框（0.2.8，EditMessageText；只允许改自己的纯文本消息）。 */
@Composable
private fun EditMessageDialog(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    // 0.2.61：Liquid Glass 全面开铺——调用方传开关与深色判断（默认关 = 原样）。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    var text by remember { mutableStateOf(message.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("编辑消息") },
        text = {
            // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
            if (liquidGlass) DialogBlurBehindEffect()
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 8,
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.trim().isNotEmpty() && text != message.text,
                onClick = { onSave(text.trim()) },
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 转发目标选择（0.2.8）：当前对话列表，点一个就转发过去。 */
@Composable
private fun ForwardPickerDialog(
    repository: ChatRepository,
    message: ChatMessage,
    text: AppText,
    onDismiss: () -> Unit,
    onPicked: (ChatItem) -> Unit,
    // 0.2.61：Liquid Glass 全面开铺——调用方传开关与深色判断（默认关 = 原样）。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    val chats by repository.chats.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
        containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("转发到…") },
        text = {
            // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
            if (liquidGlass) DialogBlurBehindEffect()
            if (chats.isEmpty()) {
                Text("暂无对话")
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                ) {
                    items(chats, key = { it.id }) { chat ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onPicked(chat) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarImage(chat = chat, repository = repository, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                // 0.2.42：已删号的对话显示“已删除账号”。
                                text = chat.displayTitle(text.deletedAccount),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
 * 未读分割线（0.2.14，照官方 ChatUnreadCell.java 移植）：
 * 全宽 32dp 的一行、强调色 12% 的底带、居中加粗 14sp“未读消息”、右侧下箭头。
 * 插在第一条未读消息之前（ChatActivity 里以虚拟消息对象插在首条未读之前，
 * 这里用 DisplayItem.UnreadDivider 同样做法）。不是分隔线组件，是列表里的一项，
 * 所以左右留边与消息列一致（contentPadding 已给）。
 */
@Composable
private fun UnreadDivider() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "未读消息",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 置顶消息栏（0.2.4，官方样式）：顶栏下面一条，左侧竖线 + “置顶消息”标题 +
 * 内容预览，点它跳到那条消息。
 */
@Composable
private fun PinnedMessageBar(
    message: ChatMessage,
    label: String,
    onClick: () -> Unit,
    // 0.2.61：Liquid Glass 全面开铺——开着时是玻璃条（LiquidGlassBox，
    // 背后是挂了 haze 的消息列），关着时走原来那行，布局一模一样。
    liquidGlass: Boolean = false,
    hazeState: HazeState? = null,
    powerSaver: Boolean = false,
) {
    // 内层内容两处共用（RowScope lambda，玻璃分支与原样分支都调它）。
    val barContent: @Composable RowScope.() -> Unit = {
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
    if (liquidGlass && hazeState != null) {
        LiquidGlassBox(
            hazeState = hazeState,
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            enabled = true,
            blurEnabled = !powerSaver,
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable { onClick() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                barContent()
            }
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        barContent()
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
    // 0.2.29：被引内容字号跟消息字号走（默认 ChatQuotePreviewStyle）。
    previewStyle: TextStyle = ChatQuotePreviewStyle,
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
                    style = previewStyle,
                    color = secondaryColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 相册气泡（0.2.46）：同一 mediaAlbumId 的图片拼成一个气泡、宫格排布。
 *
 * 0.2.41 只做了发送端（SendMessageAlbum），显示端从来没读 mediaAlbumId，
 * 相册到界面上还是散成单张——这就是 0.2.46 要修的 bug。
 *
 * 布局：每行 2 张、宽高比 0.75（竖图裁得少）；最后一行剩 1 张时通栏。
 * 一张时间戳（按最后一张的已读态）、配文只显示一次（第一张的 text）、
 * 每张图的表情回应各显示一行。点其中一张进全屏看图（翻页列表是整组
 * 图片消息），长按其中一张出那张的操作菜单。视频混进相册时不参与分组
 * （只按 photoFileId 分组），单张视频仍走老路——以后再说。
 * 气泡外层 chrome（颜色/圆角/85% 宽）照 MessageBubble 的同一套。
 */
@Composable
private fun AlbumBubble(
    messages: List<ChatMessage>,
    isRead: Boolean,
    client: TdLibClient,
    settings: SettingsStore,
    quotedMessage: ChatMessage? = null,
    onQuoteClick: (() -> Unit)? = null,
    repository: ChatRepository? = null,
    photoMessages: List<ChatMessage> = emptyList(),
    bubbleRadius: Int = 16,
    bubbleOpacity: Int = 75,
    messageFontSize: Int = 19,
    pureBlack: Boolean = false,
    onLongPressMessage: (ChatMessage) -> Unit,
) {
    val first = messages.first()
    val own = first.isOutgoing
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // 0.2.61：回应选择器弹窗的玻璃开关（MessageBubble 同款，见下）。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val bubbleColor = (if (own) {
        if (isDark) BubbleColors.OwnDark else BubbleColors.OwnLight
    } else {
        if (pureBlack) BubbleColors.OtherPureBlack
        else if (isDark) BubbleColors.OtherDark else BubbleColors.OtherLight
    }).copy(alpha = (bubbleOpacity / 100f).coerceIn(0f, 1f))
    val bubbleSecondary = if (own) {
        if (isDark) Color(0xFFD8D3F5) else Color(0xFF1F4E79)
    } else {
        if (isDark) BubbleColors.OtherDarkTime else BubbleColors.OtherLightTime
    }
    val bodyStyle = remember(messageFontSize) { chatBodyStyle(messageFontSize) }
    val quotePreviewStyle = remember(messageFontSize) { chatQuotePreviewStyle(messageFontSize) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.92f
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
        ) {
            Column(modifier = Modifier.widthIn(max = maxBubbleWidth)) {
                Column(
                    modifier = Modifier
                        .background(color = bubbleColor, shape = bubbleShape(own, bubbleRadius))
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
                ) {
                    if (quotedMessage != null) {
                        QuoteBlock(
                            quoted = quotedMessage,
                            isDark = isDark,
                            secondaryColor = bubbleSecondary,
                            onClick = onQuoteClick,
                            previewStyle = quotePreviewStyle,
                        )
                    }
                    if (!own && first.senderName.isNotEmpty()) {
                        Text(
                            text = first.senderName,
                            style = ChatSenderNameStyle,
                            color = SenderNameColors.colorFor(first.senderName, isDark),
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }
                    // 宫格：每行 2 张；最后一行剩 1 张时通栏（weight 占满）。
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (row in messages.chunked(2)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                for (photo in row) {
                                    AlbumPhotoCell(
                                        message = photo,
                                        client = client,
                                        settings = settings,
                                        modifier = Modifier.weight(1f).aspectRatio(0.75f),
                                        photoMessages = photoMessages,
                                        onLongPress = { onLongPressMessage(photo) },
                                    )
                                }
                            }
                        }
                    }
                    // 配文只显示一次（第一张的 text；发送端只把配文放第一张上）。
                    MediaCaption(message = first, own = own, isDark = isDark, bodyStyle = bodyStyle)
                    // 每张图的表情回应各显示一行（没有就不显示）。
                    for (photo in messages) {
                        if (photo.reactions.isNotEmpty()) {
                            ReactionsRow(
                                message = photo,
                                repository = repository,
                                bubbleSecondary = bubbleSecondary,
                                liquidGlass = liquidGlass,
                                isDark = isDark,
                            )
                        }
                    }
                    BubbleTimestampRow(
                        message = messages.last(),
                        own = own,
                        isRead = isRead,
                        color = bubbleSecondary,
                    )
                }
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
    // 0.2.14：评论行右侧分享按钮（频道帖子才传，点开转发选择器）。
    onShare: ((ChatMessage) -> Unit)? = null,
    photoMessages: List<ChatMessage> = emptyList(),
    bubbleRadius: Int = 16,
    // 0.2.21：气泡不透明度（0~100，默认 75；只作用于气泡背景色）。
    bubbleOpacity: Int = 75,
    // 0.2.29：消息字体大小（sp，默认 19 = ChatBodyStyle；14~22，只作用于
    // 气泡正文、译文、配文、引用、链接预览正文；发送者名/时间戳/按钮不动）。
    messageFontSize: Int = 19,
    // 0.2.8：纯黑主题——对方气泡用提亮的 #25364A（#182533 在纯黑底上太暗），
    // 自己气泡蓝紫不变；时间戳色不变。
    pureBlack: Boolean = false,
    // 0.2.40：语音转文字——转写文字与进行中状态由父级 ChatScreen 传下来
    //（transcriptions / transcribingId 是 ChatScreen 的态，气泡里读不到），
    // 点转写文字的复制动作也由父级回调做，气泡只管显示。
    transcription: String? = null,
    transcribing: Boolean = false,
    onTranscriptionClick: ((String) -> Unit)? = null,
    // 0.2.41：语音播放——播放态由父级 ChatScreen 传下来（VoicePlayer 是
    // ChatScreen 的态，气泡里读不到），点按切换播放/暂停也由父级回调做。
    // 讨论串里的气泡用默认值（不播，跟 0.2.40 转文字的讨论串处理一致）。
    voicePlaying: Boolean = false,
    voicePositionSec: Int = 0,
    onVoicePlayToggle: (() -> Unit)? = null,
    // 0.2.70：语音倍速——倍速态由父级 ChatScreen 传下来（VoicePlayer 的 speed），
    // 点倍速 chip 的切换也由父级回调做；讨论串里的气泡用默认值（不播、不显示倍速）。
    voiceSpeed: Float = 1f,
    onVoiceSpeedCycle: (() -> Unit)? = null,
    // 0.2.48：长按回调——传给单张图的 PhotoMessageContent（图里的点按全屏
    // 会吃掉外层气泡的长按，不传进去图上就长按不出菜单）。主列表三处传，
    // 讨论串里不传（默认 null，那里没有菜单态，不回退）。
    onLongPressMessage: ((ChatMessage) -> Unit)? = null,
) {
    val own = message.isOutgoing
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    // 0.2.61：回应选择器弹窗的玻璃开关（AlbumBubble 同款，见上）。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val text = rememberAppText(settings)
    // 0.2.75：关键词过滤——开关开着且正文含过滤词时，气泡折叠成占位行，
    // 点一下展开看原文（只影响本条本次显示；展开态按消息 id 记在气泡里，
    // 滚出列表重组后恢复折叠。相册消息不折叠，只看单条气泡）。
    val keywordFilterEnabled by settings.keywordFilterEnabled.collectAsState()
    val keywordFilterWords by settings.keywordFilterWords.collectAsState()
    var filteredExpanded by remember(message.id) { mutableStateOf(false) }
    // 0.2.75.1：下面这几个 hook 必须放在关键词过滤判断之前——early return
    // 会跳过它们，折叠/展开时同一个气泡的 hook 顺序会变，违反 Compose 规则。
    // 0.2.29：可调字号——正文样式与引用/预览样式按 messageFontSize 现算，
    // 只影响本气泡内的正文类文字（发送者名、时间戳、翻译按钮不动）。
    val bodyStyle = remember(messageFontSize) { chatBodyStyle(messageFontSize) }
    val quotePreviewStyle = remember(messageFontSize) { chatQuotePreviewStyle(messageFontSize) }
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
    if (keywordFilterEnabled && !filteredExpanded &&
        keywordFilterWords.any { w -> w.isNotBlank() && message.text.contains(w, ignoreCase = true) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bubbleRadius.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable { filteredExpanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text.keywordFilterCollapsed,
                style = ChatBodyStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    // 0.2.21：气泡透明度——只改气泡背景的 alpha，文字/时间/翻译/已读色一律不动；
    // 深浅主题、纯黑、渐变/照片壁纸都走这一个 bubbleColor，全部覆盖。
    val bubbleColor = (if (own) {
        if (isDark) BubbleColors.OwnDark else BubbleColors.OwnLight
    } else {
        if (pureBlack) BubbleColors.OtherPureBlack
        else if (isDark) BubbleColors.OtherDark else BubbleColors.OtherLight
    }).copy(alpha = (bubbleOpacity / 100f).coerceIn(0f, 1f))
    // 气泡内次级文字色（时间戳、已读勾、译文）：在气泡底色上要看得清，
    // 不能直接用主题的 onSurfaceVariant（深色己方气泡是蓝紫底，蓝灰字会糊）。
    val bubbleSecondary = if (own) {
        if (isDark) Color(0xFFD8D3F5) else Color(0xFF1F4E79)
    } else {
        if (isDark) BubbleColors.OtherDarkTime else BubbleColors.OtherLightTime
    }
    val showTranslateButton = message.photoFileId == 0 &&
        translationState.canTranslate(translateEnabled)

    // 0.2.14：大图预览（官方样式）——showLargeMedia 且有图时，大图放正文下方
    // （全宽、按原图比例、高 ≤280dp），时间戳+浏览数不 inline，改放气泡底部一行。
    // 只对纯文本消息生效（图片/视频消息本身已有图，不再叠一张大图）。
    val preview = message.linkPreview
    val isTextMessage = message.photoFileId == 0 && message.videoFileId == 0 &&
        message.animationFileId == 0 && message.stickerFileId == 0 &&
        message.voiceDurationSec <= 0
    val largePreview = isTextMessage && preview != null &&
        preview.showLargeMedia && preview.thumbFileId != 0

    // 0.2.3：气泡最宽从 75% 收到 65%，按内容收紧，不再通栏宽。
    // 0.2.6：又放宽到 85%（照官方——官方的长消息气泡几乎占满宽），
    // 让 https://github.com/2dust/v2rayNG/releases/tag/2.2.0 这类链接消息排两行而不是三行；
    // 短消息按内容收紧，不受影响。气泡里仍不留满宽元素（翻译按钮在气泡下方）。
    // 0.2.49：85% 对照官方还是窄（频道欢迎帖的链接在官方排 3 行、在 CianGram 排 5~6 行），
    // 放宽到 92%，长消息更接近官方的通栏效果；短消息仍按内容收紧。
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.92f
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
                            previewStyle = quotePreviewStyle,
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
                        // 0.2.48：把长按回调传进去（图上点按全屏吃手势，外层气泡
                        // 的 combinedClickable 在图区收不到长按，不传就没菜单）。
                        PhotoMessageContent(
                            message = message,
                            client = client,
                            settings = settings,
                            photoMessages = photoMessages,
                            messageFontSize = messageFontSize,
                            onLongPress = if (onLongPressMessage != null) {
                                { onLongPressMessage(message) }
                            } else {
                                null
                            },
                        )
                        // 图片消息：时间戳仍在气泡内右下角单独一行——图片宽度固定，
                        // 这行不撑宽气泡；只有纯文本才用 inline 时间戳。
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.videoFileId != 0) {
                        // 0.2.8：视频消息——缩略图 + 时长 + 播放按钮；点按下载后用
                        // 系统播放器打开（“在线播放”开关开着才打开，关着只下载到本地）。
                        VideoLikeMessageContent(
                            message = message,
                            fileId = message.videoFileId,
                            thumbFileId = message.videoThumbFileId,
                            durationSec = message.videoDurationSec,
                            label = "视频",
                            mimeType = "video/*",
                            client = client,
                            settings = settings,
                            repository = repository,
                        )
                        MediaCaption(message = message, own = own, isDark = isDark, bodyStyle = bodyStyle)
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.animationFileId != 0) {
                        // 0.2.8：动图消息（GIF/MP4）——和视频同一套打开方式。
                        VideoLikeMessageContent(
                            message = message,
                            fileId = message.animationFileId,
                            thumbFileId = message.animationThumbFileId,
                            durationSec = message.animationDurationSec,
                            label = "动图",
                            mimeType = "video/*",
                            client = client,
                            settings = settings,
                            repository = repository,
                        )
                        MediaCaption(message = message, own = own, isDark = isDark, bodyStyle = bodyStyle)
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.stickerFileId != 0) {
                        // 0.2.8：贴纸消息——静态 webp 下载后显示。
                        // 0.2.44：.tgs 动态贴纸/动态表情用 Lottie 循环播放
                        // （0.2.79 起受省电页动态贴纸/动态表情开关与省电模式控制，
                        // 关掉只显示静态缩略图）。
                        // 0.2.36：视频贴纸（.webm）显示缩略图/首帧，点按用系统播放器打开。
                        StickerMessageContent(
                            message = message,
                            repository = repository,
                            settings = settings,
                        )
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.voiceDurationSec > 0) {
                        // 0.2.41：语音消息——点按播放/暂停（VoicePlayer 在父级），
                        // 波形条 + 已播进度 + 时长；转文字入口不变。
                        VoiceMessageContent(
                            message = message,
                            color = bubbleSecondary,
                            playing = voicePlaying,
                            positionSec = voicePositionSec,
                            onPlayToggle = onVoicePlayToggle,
                            speed = voiceSpeed,
                            onSpeedCycle = onVoiceSpeedCycle,
                        )
                        // 0.2.40：语音转文字——转出的文字显示在气泡下方，点一下复制；
                        // 转的过程中显示“转文字中…”。文字与状态由父级传参进来。
                        if (transcribing) {
                            Text(
                                text.aiTranscribing,
                                style = ChatTimeStyle,
                                color = bubbleSecondary,
                            )
                        } else if (transcription != null) {
                            Text(
                                transcription,
                                style = bodyStyle,
                                color = bubbleSecondary,
                                modifier = Modifier.clickable {
                                    onTranscriptionClick?.invoke(transcription)
                                },
                            )
                        }
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.documentFileId != 0) {
                        // 0.2.73：文件消息——文件名 + 大小 + 点按下载/打开；说明文字
                        // 在文件行下方（MediaCaption，走 text 里的 caption）。
                        DocumentMessageContent(
                            message = message,
                            repository = repository,
                            text = text,
                        )
                        MediaCaption(message = message, own = own, isDark = isDark, bodyStyle = bodyStyle)
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.poll != null) {
                        // 0.2.74：投票消息——问题 + 选项 + 票数，点选投票；结果变化
                        // 经 UpdateMessageContent 推回来（见 onMessageContentChanged）。
                        PollMessageContent(
                            message = message,
                            repository = repository,
                            text = text,
                            bubbleSecondary = bubbleSecondary,
                            bodyStyle = bodyStyle,
                        )
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.location != null) {
                        // 0.2.74：位置消息——经纬度 + 在地图中打开（系统地图应用）。
                        LocationMessageContent(
                            message = message,
                            text = text,
                        )
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else if (message.contact != null) {
                        // 0.2.74：联系人名片——姓名 + 电话，点按拨号。
                        ContactMessageContent(
                            message = message,
                        )
                        BubbleTimestampRow(
                            message = message,
                            own = own,
                            isRead = isRead,
                            color = bubbleSecondary,
                        )
                    } else {
                        // 0.2.3：时间戳 inline——跟在正文最后一行末尾，不单独占一行。
                        // 内容右侧预留时间戳宽度，时间戳行贴在 Box 右下角。
                        // 0.2.14：大图预览时不预留也不 inline——时间戳+浏览数改放
                        // 气泡底部一行（ReactionsRow 的 footer），和官方一样。
                        Box {
                            MessageTextWithTranslation(
                                state = translationState,
                                textStyle = bodyStyle,
                                secondaryColor = bubbleSecondary,
                                // 0.2.7：链接颜色——己方蓝紫底用白字链接，别方用主题强调色。
                                linkColor = if (own) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier,
                                // 0.2.50：正文不再整段右缩进留时间戳位（那是文字不铺开的根因）；时间戳位只占末行，见 timeReserve。
                                timeReserve = if (largePreview) {
                                    0.dp
                                } else {
                                    timeReserveWidth(own, message.viewCount > 0)
                                },
                            )
                            if (!largePreview) {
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
                    }
                    // 0.2.7：链接预览卡片（带链接的消息下面，官方同款；只有文本消息有预览）。
                    if (preview != null) {
                        LinkPreviewCard(
                            preview = preview,
                            client = client,
                            settings = settings,
                            isDark = isDark,
                            previewStyle = quotePreviewStyle,
                        )
                    }
                    // 0.2.7：表情回应行（点表情切换自己的回应，+ 号打开选择器）。
                    // 0.2.14：大图预览时时间戳+浏览数放这行右端（footer），没回应也
                    // 显示这行（只放时间戳+浏览数），和官方一样。
                    if (message.reactions.isNotEmpty() || largePreview) {
                        ReactionsRow(
                            message = message,
                            repository = repository,
                            bubbleSecondary = bubbleSecondary,
                            liquidGlass = liquidGlass,
                            isDark = isDark,
                            footer = if (largePreview) {
                                {
                                    BubbleFooterContent(
                                        message = message,
                                        own = own,
                                        isRead = isRead,
                                        color = bubbleSecondary,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                    // 0.2.7：频道帖子评论行（点进讨论串）。
                    if (message.isChannelPost && message.replyCount > 0) {
                        CommentsRow(
                            message = message,
                            repository = repository,
                            bubbleSecondary = bubbleSecondary,
                            onClick = { onOpenThread?.invoke(message) },
                            onShare = onShare?.let { share -> { share(message) } },
                        )
                    }
                    // 0.2.33：内联键盘（777000 登录确认这类消息的按钮）——Url 直接打开，
                    // LoginUrl 先调 GetLoginUrl 拿确认链接再打开；其他类型不渲染。
                    if (message.inlineKeyboard.isNotEmpty()) {
                        InlineKeyboardButtons(
                            message = message,
                            repository = repository,
                            dividerColor = bubbleSecondary.copy(alpha = 0.35f),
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

/**
 * 内联键盘按钮行（0.2.33，官方样式：满宽按钮行、行间与按钮间细分隔线、居中强调色文字）。
 * - Url：直接按“应用内浏览器”开关打开（走 LocalUriHandler，和气泡内链接同一路）；
 * - LoginUrl：调 GetLoginUrl 拿回确认链接再打开（777000 登录确认就靠这一步完成确认），
 *   拿不到链接 Toast 提示；请求在途时忽略重复点击。
 * repository 为 null（调用方没传）时 LoginUrl 点了没反应，不崩。
 * 0.2.52：以前整个键盘共用一个 busy——第一下点的请求还在飞（回包最长等
 * 30 秒），其余按钮全被禁掉，点的几次全被吞掉，看着像点一次没反应；改成
 * 每个按钮自己的在途 key，只禁正在等回包的那一个，其他按钮照常能点，
 * 点几下就触发几下；另把点按区抬到至少 48dp 高（以前约 37dp）。
 */
@Composable
private fun InlineKeyboardButtons(
    message: ChatMessage,
    repository: ChatRepository?,
    dividerColor: Color,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 0.2.52：在途按钮的 key 集合（同一按钮重复点只发一次，不同按钮互不影响）。
    var inFlight by remember { mutableStateOf<Set<String>>(emptySet()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        message.inlineKeyboard.forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(dividerColor),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                row.forEachIndexed { buttonIndex, button ->
                    if (buttonIndex > 0) {
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .fillMaxHeight()
                                .background(dividerColor),
                        )
                    }
                    // 0.2.52：在途 key 按按钮内容算（键盘被机器人换掉后新按钮
                    // 的 key 不同，不会错禁；同一按钮重复点只发一次）。
                    val busyKey = when (button.kind) {
                        "callback" -> "cb:${button.text}:${button.callbackData.contentHashCode()}"
                        "login_url" -> "login:${button.buttonId}"
                        else -> null
                    }
                    val isBusy = busyKey != null && busyKey in inFlight
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            // 0.2.52：点按区至少 48dp 高（以前约 37dp）。
                            .heightIn(min = 48.dp)
                            .clickable(enabled = !isBusy) {
                                when (button.kind) {
                                    "url" -> {
                                        if (button.url.isNotBlank()) {
                                            uriHandler.openUri(button.url)
                                        }
                                    }
                                    "login_url" -> {
                                        val repo = repository ?: return@clickable
                                        val key = busyKey ?: return@clickable
                                        if (key in inFlight) return@clickable
                                        inFlight = inFlight + key
                                        scope.launch {
                                            try {
                                                val url = repo.getLoginUrl(
                                                    message.chatId,
                                                    message.id,
                                                    button.buttonId,
                                                )
                                                if (url.isNullOrBlank()) {
                                                    Toast.makeText(
                                                        context,
                                                        "打开确认链接失败",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                } else {
                                                    uriHandler.openUri(url)
                                                }
                                            } catch (_: Exception) {
                                                Toast.makeText(
                                                    context,
                                                    "打开确认链接失败",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            } finally {
                                                inFlight = inFlight - key
                                            }
                                        }
                                    }
                                    // 0.2.34：Callback 按钮（如 777000 登录确认的
                                    // Decline）——把 data 发给服务端，照回包处理：
                                    // 有 url 就打开、有 text 就 Toast、都没有 Toast
                                    // “已发送”；失败/超时 Toast“发送失败”。
                                    "callback" -> {
                                        val repo = repository ?: return@clickable
                                        val key = busyKey ?: return@clickable
                                        if (key in inFlight) return@clickable
                                        inFlight = inFlight + key
                                        scope.launch {
                                            try {
                                                val answer = repo.getCallbackQueryAnswer(
                                                    message.chatId,
                                                    message.id,
                                                    button.callbackData,
                                                )
                                                when {
                                                    answer == null -> {
                                                        Toast.makeText(
                                                            context,
                                                            "发送失败",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                    !answer.url.isNullOrBlank() -> {
                                                        uriHandler.openUri(answer.url)
                                                    }
                                                    !answer.text.isNullOrBlank() -> {
                                                        Toast.makeText(
                                                            context,
                                                            answer.text,
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                    else -> {
                                                        Toast.makeText(
                                                            context,
                                                            "已发送",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                }
                                            } catch (_: Exception) {
                                                Toast.makeText(
                                                    context,
                                                    "发送失败",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            } finally {
                                                inFlight = inFlight - key
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = button.text,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** 浏览数（0.2.4，官方样式）：👁 158，跟在时间戳旁边。0.2.14：数字走官方紧缩格式（55.1K 式）。 */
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
            text = formatShortNumber(viewCount),
            style = ChatTimeStyle,
            color = color,
        )
    }
}

/**
 * 气泡底部的时间戳块（0.2.14）：浏览数 + 时间 + 已读双勾。
 * 大图预览时放回应行右端；媒体消息放气泡内右下角单独一行（BubbleTimestampRow），
 * 两处共用这一份，别各写一套。
 */
@Composable
private fun BubbleFooterContent(
    message: ChatMessage,
    own: Boolean,
    isRead: Boolean,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (message.viewCount > 0) {
            ViewCount(viewCount = message.viewCount, color = color)
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = formatMessageTime(message.time),
            style = ChatTimeStyle,
            color = color,
        )
        if (own) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (isRead) Icons.Default.DoneAll else Icons.Default.Done,
                contentDescription = if (isRead) "已读" else "已发送",
                tint = color,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * 媒体消息（图片/视频/动图/贴纸/语音）的时间戳行：气泡内右下角单独一行
 * （浏览数 + 时间 + 已读双勾），不撑宽气泡。
 */
@Composable
private fun BubbleTimestampRow(
    message: ChatMessage,
    own: Boolean,
    isRead: Boolean,
    color: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BubbleFooterContent(message = message, own = own, isRead = isRead, color = color)
    }
}

/**
 * 发图配文字预览（0.2.25 单张；0.2.41 多图相册；0.2.71 改全屏，照官方）：
 * 全屏预览，底部说明输入框 + 发送按钮；多张时左右滑切换（HorizontalPager），
 * 顶栏显示“第 x / 共 n 张”；配文共用一个，只发到第一张上（照官方相册做法）。
 * 预览图长按用 combinedClickable 空实现吃掉，不再弹出系统菜单（截长屏 /
 * 发送 / 小爱识屏）；点按不做任何事（不关闭预览，防误关）。
 * 编辑图片入口放顶栏右上角（当前这张，顺手位置），原图开关放底部说明栏上方一行；
 * 预览图按最长边 1600 解码，防大图 OOM；预览解不出来也不拦发送
 * （发图走原图 Uri，不走这张预览位图）。发送中禁用按钮，
 * 失败 Toast 后留在预览里可重试。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun PhotoCaptionDialog(
    uris: List<Uri>,
    caption: String,
    onCaptionChange: (String) -> Unit,
    onRemoveUri: (Uri) -> Unit,
    sending: Boolean,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
    // 0.2.48：发图前编辑入口（单张/多张都能逐张编辑），不传就不显示编辑按钮。
    onEditUri: ((Uri) -> Unit)? = null,
    // 0.2.70：原图开关（发图预览里），开着按文件发、不压缩。
    sendOriginal: Boolean = false,
    onSendOriginalChange: ((Boolean) -> Unit)? = null,
    text: AppText,
    // 0.2.61：Liquid Glass 全面开铺——调用方传开关与深色判断（默认关 = 原样）。
    // 0.2.71：全屏预览固定黑底（照官方），玻璃参数保留只为签名兼容，不再使用。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    val context = LocalContext.current
    // 全屏预览按最长边 1600 解码，够清晰又防大图 OOM。
    val maxSide = 1600
    var bitmaps by remember(uris) { mutableStateOf<List<Bitmap?>>(emptyList()) }
    LaunchedEffect(uris) {
        bitmaps = withContext(Dispatchers.IO) {
            uris.map { uri -> decodeSampledBitmap(context, uri, maxSide) }
        }
    }
    // 多张左右滑切换；删图后当前页越界就拉回最后一页。
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { uris.size })
    LaunchedEffect(uris.size) {
        if (uris.isNotEmpty()) {
            val last = (uris.size - 1).coerceAtLeast(0)
            if (pagerState.currentPage > last) pagerState.scrollToPage(last)
        }
    }
    // 长按吃掉：空实现消费长按手势，不再弹出系统菜单（截长屏 / 发送 /
    // 小爱识屏）；点按也不做事（不关闭预览，防误关）。指示器关掉，图上不闪波纹。
    val previewClick = Modifier.combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
        onLongClick = {},
    )
    Dialog(
        onDismissRequest = { if (!sending) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 顶栏：关闭 | 第 x / 共 n 张 | 编辑图片（当前这张，右上角顺手位置）。
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { if (!sending) onDismiss() }, enabled = !sending) {
                        Icon(Icons.Default.Close, contentDescription = text.cancel, tint = Color.White)
                    }
                    if (uris.size > 1) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${uris.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (onEditUri != null && !sending) {
                        IconButton(onClick = { onEditUri(uris[pagerState.currentPage]) }) {
                            Icon(Icons.Default.Edit, contentDescription = text.editPhoto, tint = Color.White)
                        }
                    }
                }
                // 预览区：单张直接放图；多张左右滑切换。
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { page ->
                    val uri = uris[page]
                    val bmp = bitmaps.getOrNull(page)
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize().then(previewClick),
                                contentScale = ContentScale.Fit,
                            )
                        } else {
                            PhotoLoadingPlaceholder()
                        }
                        // 多张时每页右上角 ✕：去掉这张（删光就关，调用方处理）。
                        if (uris.size > 1 && !sending) {
                            Box(
                                modifier = Modifier.align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .clickable { onRemoveUri(uri) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "去掉这张",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                // 底部：原图开关一行 + 说明输入框 + 发送按钮（照官方）。
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color.Black)
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    // 0.2.70：原图开关——开着按文件发、不压缩。
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text.originalPhoto,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                            )
                            Text(
                                text.originalPhotoHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f),
                            )
                        }
                        Switch(
                            checked = sendOriginal,
                            onCheckedChange = { onSendOriginalChange?.invoke(it) },
                            enabled = !sending,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = caption,
                            onValueChange = onCaptionChange,
                            placeholder = { Text(text.addCaption) },
                            modifier = Modifier.weight(1f),
                            maxLines = 4,
                            enabled = !sending,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                disabledTextColor = Color.White.copy(alpha = 0.5f),
                                focusedPlaceholderColor = Color.White.copy(alpha = 0.6f),
                                unfocusedPlaceholderColor = Color.White.copy(alpha = 0.6f),
                                focusedBorderColor = Color.White.copy(alpha = 0.5f),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                cursorColor = Color.White,
                            ),
                        )
                        IconButton(
                            onClick = onSend,
                            enabled = !sending,
                        ) {
                            Icon(
                                Icons.Default.Send,
                                contentDescription = text.send,
                                tint = if (sending) Color.White.copy(alpha = 0.4f) else Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}


/**
 * 发送文件框（0.2.73）：文件名 + 大小 + 说明输入框 + 发送按钮；
 * 说明可空，点发送按文档发。文件名/大小从 Uri 的 OpenableColumns 查。
 */
@Composable
private fun FileSendDialog(
    uri: Uri,
    caption: String,
    onCaptionChange: (String) -> Unit,
    sending: Boolean,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
    text: AppText,
) {
    val context = LocalContext.current
    var fileName by remember(uri) { mutableStateOf("") }
    var fileSize by remember(uri) { mutableStateOf(0L) }
    LaunchedEffect(uri) {
        val info = withContext(Dispatchers.IO) { queryFileInfo(context, uri) }
        fileName = info.first
        fileSize = info.second
    }
    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = {
            Text(
                text = fileName.ifEmpty { text.attachFile },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column {
                Text(
                    text = formatFileSize(fileSize),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = caption,
                    onValueChange = onCaptionChange,
                    placeholder = { Text(text.addCaption) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                    enabled = !sending,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSend, enabled = !sending) {
                Text(if (sending) text.sending else text.send)
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!sending) onDismiss() }, enabled = !sending) {
                Text(text.cancel)
            }
        },
    )
}

/** Uri →（显示名，大小字节）：查 OpenableColumns，查不到给空名/0（0.2.73）。 */
private fun queryFileInfo(context: android.content.Context, uri: Uri): Pair<String, Long> {
    var name = ""
    var size = 0L
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: ""
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
    } catch (_: Exception) {
    }
    return name to size
}

/**
 * 发送选项对话框（0.2.75）：长按发送键打开。两个并列动作都放正文里
 *（AlertDialog 只有确认/取消两个槽位，取消走确认按钮，跟 0.2.74 的
 * 管理对话框同款做法）。静默发送直接发当前输入框内容，不改输入框。
 */
@Composable
private fun SendOptionsDialog(
    text: AppText,
    onDismiss: () -> Unit,
    onSchedule: () -> Unit,
    onSilentSend: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text.send) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = onSchedule,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(text.scheduleSend) }
                TextButton(
                    onClick = onSilentSend,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(text.silentSend) }
                Text(
                    text = text.silentSendHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text.cancel) }
        },
        dismissButton = {},
    )
}

/**
 * 定时发送对话框（0.2.70）：长按发送键打开。两步：先选日期（DatePickerDialog），
 * 再选时间（TimePicker）；确认时把本地时间转成 Unix 秒回给调用方。
 * 过去的时间不让确认（服务端会拒，提前 Toast）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSendDialog(
    text: AppText,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(0) } // 0 日期，1 时间
    val nowCal = remember { Calendar.getInstance() }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = nowCal.timeInMillis,
    )
    val timeState = rememberTimePickerState(
        initialHour = (nowCal.get(Calendar.HOUR_OF_DAY) + 1) % 24,
        initialMinute = nowCal.get(Calendar.MINUTE),
        is24Hour = true,
    )
    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { step = 1 }) { Text(text.scheduleNext) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(text.cancel) }
            },
        ) {
            DatePicker(state = dateState)
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(text.scheduleTime) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val dateMillis = dateState.selectedDateMillis ?: return@TextButton
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = dateMillis
                        set(Calendar.HOUR_OF_DAY, timeState.hour)
                        set(Calendar.MINUTE, timeState.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    val epochSec = (cal.timeInMillis / 1000).toInt()
                    if (epochSec <= System.currentTimeMillis() / 1000 + 30) {
                        Toast.makeText(context, text.scheduledPast, Toast.LENGTH_SHORT).show()
                    } else {
                        onConfirm(epochSec)
                    }
                }) {
                    Text(text.scheduleSend)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text(text.cancel) }
            },
        )
    }
}

/**
 * 已定时消息列表（0.2.70）：⋮ 菜单打开，拉 GetChatScheduledMessages；
 * 每条显示内容预览 + 定时时间，可逐条取消（DeleteMessages revoke=true）。
 */
@Composable
private fun ScheduledMessagesDialog(
    repository: ChatRepository,
    chatId: Long,
    text: AppText,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ChatRepository.ScheduledMessage>?>(null) }
    var cancellingId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(chatId) {
        items = repository.getScheduledMessages(chatId)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text.scheduledList) },
        text = {
            val list = items
            when {
                list == null -> {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                list.isEmpty() -> Text(text.scheduledEmpty)
                else -> Column {
                    list.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatScheduledTime(item.sendDate),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    cancellingId = item.id
                                    scope.launch {
                                        repository.deleteScheduledMessage(chatId, item.id)
                                        cancellingId = null
                                        items = repository.getScheduledMessages(chatId)
                                    }
                                },
                                enabled = cancellingId != item.id,
                            ) {
                                Text(text.scheduledCancel)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text.cancel) }
        },
    )
}

/** 已定时消息的时间文案（0.2.70）："12-10 18:30"。 */
private fun formatScheduledTime(epochSec: Int): String =
    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(epochSec * 1000L))

/** 图片还没解出来时的占位块（160dp 高 + 回形针图标）。 */
@Composable
private fun PhotoLoadingPlaceholder() {
    Box(
        modifier = Modifier.fillMaxWidth().height(160.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.AttachFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
    }
}

/** Uri → 按最大边采样的 Bitmap（解不出来返回 null，调用方显示占位块）。 */
private fun decodeSampledBitmap(context: android.content.Context, uri: Uri, maxSide: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        val max = maxOf(bounds.outWidth, bounds.outHeight)
        while (max / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    } catch (_: Exception) {
        null
    }
}

/** 媒体消息的说明文字（caption，不翻译，和图片消息一致）。 */
@Composable
private fun MediaCaption(
    message: ChatMessage,
    own: Boolean,
    isDark: Boolean,
    // 0.2.29：配文字号跟消息字号走（默认 ChatBodyStyle）。
    bodyStyle: TextStyle = ChatBodyStyle,
) {
    if (message.text.isBlank()) return
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = message.text,
        style = bodyStyle,
        color = if (own && isDark) Color.White else MaterialTheme.colorScheme.onSurface,
    )
}

/** 秒数 → m:ss（视频/语音时长用）。 */
/** 倍速 chip 文案（0.2.70）：1 → "1x"，1.5 → "1.5x"，2 → "2x"。 */
private fun speedLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x"

private fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/** 用 FileProvider 把本地文件交给系统播放器打开（ACTION_VIEW）。 */
private fun openMediaFile(context: android.content.Context, file: File, mimeType: String): Boolean {
    return try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

/**
 * 视频/动图消息（0.2.8）：缩略图 + 居中播放按钮 + 时长角标。
 * 点按：下载文件；“在线播放”开关开着 → 下完用系统播放器打开；
 * 关着 → 只下载到本地（Toast 告诉用户），不打开。
 */
@Composable
private fun VideoLikeMessageContent(
    message: ChatMessage,
    fileId: Int,
    thumbFileId: Int,
    durationSec: Int,
    label: String,
    mimeType: String,
    client: TdLibClient,
    settings: SettingsStore,
    repository: ChatRepository?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val streamEnabled by settings.streamEnabled.collectAsState()
    var thumbBitmap by remember(thumbFileId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    var downloading by remember { mutableStateOf(false) }
    var downloaded by remember { mutableStateOf(false) }
    // 0.2.70：应用内视频播放——下完不直接调系统播放器，改开应用内播放器
    //（带倍速）；播放器里的“用其他应用打开”仍走老路。
    var playingVideo by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(thumbFileId) {
        if (thumbFileId != 0 && repository != null) {
            val file = repository.downloadFile(thumbFileId)
            thumbBitmap = withContext(Dispatchers.IO) {
                file?.let { BitmapFactory.decodeFile(it.absolutePath) }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable {
                if (repository == null || downloading) return@clickable
                downloading = true
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        repository.downloadFile(fileId)
                    }
                    downloading = false
                    if (file == null) {
                        Toast.makeText(context, "下载失败", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    downloaded = true
                    if (streamEnabled) {
                        // 0.2.70：开应用内播放器（带倍速）。
                        playingVideo = file
                    } else {
                        Toast.makeText(context, "$label 已下载到本地", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumbBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.fillMaxWidth().height(180.dp),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "[$label]",
                    style = ChatBodyStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // 播放按钮（下载中显示进度）。
        if (downloading) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "正在下载…",
                    style = ChatTimeStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        } else {
            Box(
                modifier = Modifier.size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "播放",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        // 时长角标（右下角）。
        Box(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Text(
                text = formatDuration(durationSec),
                style = ChatTimeStyle,
                color = Color.White,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
    // 0.2.70：应用内视频播放器（带倍速 + 进度条 + 用其他应用打开）。
    val videoFile = playingVideo
    if (videoFile != null) {
        VideoPlayerDialog(
            file = videoFile,
            onDismiss = { playingVideo = null },
            onOpenExternal = {
                playingVideo = null
                if (!openMediaFile(context, videoFile, mimeType)) {
                    Toast.makeText(context, "没有能打开这个文件的应用", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

/**
 * 文件消息（0.2.73）：文件名 + 大小一行，点按下载（DownloadFile）后用系统
 * 应用打开（openMediaFile，照视频消息的打开方式）；下完再点直接打开。
 * 下载中显示进度条，失败 Toast。
 */
@Composable
private fun DocumentMessageContent(
    message: ChatMessage,
    repository: ChatRepository?,
    text: AppText,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable {
                if (repository == null || downloading) return@clickable
                val done = downloadedFile
                if (done != null) {
                    if (!openMediaFile(context, done, message.documentMimeType)) {
                        Toast.makeText(context, text.fileOpenFailed, Toast.LENGTH_SHORT).show()
                    }
                    return@clickable
                }
                downloading = true
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        // 0.2.75：文件走下载跟踪器——下载管理页能看到进度、暂停/继续/取消。
                repository.downloadFileTracked(
                    message.documentFileId,
                    message.documentFileName.ifEmpty { text.attachFile },
                    message.documentFileSize,
                )
                    }
                    downloading = false
                    if (file == null) {
                        Toast.makeText(context, text.fileDownloadFailed, Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    downloadedFile = file
                    Toast.makeText(context, text.fileDownloaded, Toast.LENGTH_SHORT).show()
                }
            }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.InsertDriveFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = message.documentFileName.ifEmpty { text.attachFile },
                style = ChatBodyStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatFileSize(message.documentFileSize),
                style = ChatTimeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (downloading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** 文件大小格式化（0.2.73）：B / KB / MB / GB，一位小数。 */
private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.1f GB".format(mb / 1024.0)
}

/**
 * 投票消息（0.2.74）：问题 + 选项 + 票数。
 * - 单选点一下即投；已选的再点一次：允许重投就撤回，不允许就忽略。
 * - 多选先点选、再点底部“投票”提交；没选时按钮不可点。
 * - 结果条只在能看结果时显示（canSeeResults / 已结束 / 自己已投）；没投过
 *   的匿名投票服务端可能不让看，只显示选项、不显示票数。
 * - 投完靠 UpdateMessageContent 推回来的新 Poll 刷新（见
 *   onMessageContentChanged）；这里也先乐观更新已选态，点下去立刻有反馈。
 */
@Composable
private fun PollMessageContent(
    message: ChatMessage,
    repository: ChatRepository?,
    text: AppText,
    bubbleSecondary: Color,
    bodyStyle: TextStyle,
) {
    val poll = message.poll ?: return
    val scope = rememberCoroutineScope()
    var voting by remember(message.id) { mutableStateOf(false) }
    var selectedIds by remember(message.id, poll) {
        mutableStateOf(poll.options.filter { it.isChosen }.map { it.id }.toSet())
    }
    // 选项 id 转 SetPollAnswer 要的 IntArray（javap：PollOption.id 是 String，
    // SetPollAnswer 要 IntArray；id 一般是 "0"/"1" 这种数字串，转不出就按下标兜底）。
    fun toIntIds(ids: Set<String>): IntArray =
        ids.map { id ->
            id.toIntOrNull()
                ?: poll.options.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                ?: -1
        }.filter { it >= 0 }.toIntArray()

    fun submit(ids: Set<String>) {
        val repo = repository ?: return
        if (voting) return
        voting = true
        scope.launch {
            val ok = repo.setPollAnswerAwait(message.chatId, message.id, toIntIds(ids))
            voting = false
            if (ok) selectedIds = ids
        }
    }
    val showResults = poll.canSeeResults || poll.isClosed || selectedIds.isNotEmpty()
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = poll.question.ifEmpty { text.attachPoll },
            style = bodyStyle,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        poll.options.forEach { opt ->
            val chosen = opt.id in selectedIds
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !poll.isClosed && repository != null && !voting) {
                        if (poll.allowsMultipleAnswers) {
                            selectedIds = if (chosen) selectedIds - opt.id else selectedIds + opt.id
                        } else if (chosen) {
                            if (poll.allowsRevoting) submit(emptySet())
                        } else {
                            submit(setOf(opt.id))
                        }
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 选中态圆点（多选画方框感的勾选圆、单选画实心圆；未选画空心圆）。
                Box(
                    modifier = Modifier.size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (chosen) MaterialTheme.colorScheme.primary
                            else Color.Transparent,
                        )
                        .border(
                            2.dp,
                            if (chosen) MaterialTheme.colorScheme.primary
                            else bubbleSecondary,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (chosen) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = opt.text,
                        style = bodyStyle,
                    )
                    if (showResults) {
                        Spacer(modifier = Modifier.height(4.dp))
                        // 票数条（不用 LinearProgressIndicator 的 progress 入参，
                        // material3 各版本签名不一；手动两层 Box 画，更稳）。
                        Box(
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((opt.votePercentage / 100f).coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = text.pollVotes.format(opt.voterCount) +
                                " · ${opt.votePercentage}%",
                            style = ChatTimeStyle,
                            color = bubbleSecondary,
                        )
                    }
                }
            }
        }
        if (poll.allowsMultipleAnswers && !poll.isClosed && repository != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = { submit(selectedIds) },
                enabled = selectedIds.isNotEmpty() && !voting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (voting) text.sending else text.pollVote)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = buildString {
                append(text.pollVotes.format(poll.totalVoterCount))
                if (poll.isAnonymous) append(" · 匿名")
                if (poll.allowsMultipleAnswers) append(" · 多选")
                if (poll.isQuiz) append(" · ${text.pollQuiz}")
                if (poll.isClosed) append(" · ${text.pollClosed}")
            },
            style = ChatTimeStyle,
            color = bubbleSecondary,
        )
    }
}

/** 位置消息（0.2.74）：图钉 + 经纬度 + “在地图中打开”（geo: 唤起系统地图应用；没有地图应用就 Toast，不静默失败）。 */
@Composable
private fun LocationMessageContent(
    message: ChatMessage,
    text: AppText,
) {
    val loc = message.location ?: return
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = text.attachLocation,
                    style = ChatBodyStyle,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "%.6f, %.6f".format(loc.latitude, loc.longitude),
                    style = ChatTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = {
                val uri = Uri.parse("geo:${loc.latitude},${loc.longitude}?q=${loc.latitude},${loc.longitude}")
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, text.locationNoMapApp, Toast.LENGTH_SHORT).show()
                }
            },
        ) {
            Text(text.locationOpenMap)
        }
    }
}

/** 联系人名片（0.2.74）：首字头像 + 姓名 + 电话，点按拨号（ACTION_DIAL，不用打电话权限）。 */
@Composable
private fun ContactMessageContent(
    message: ChatMessage,
) {
    val contact = message.contact ?: return
    val context = LocalContext.current
    val name = listOf(contact.firstName, contact.lastName)
        .filter { it.isNotEmpty() }.joinToString(" ")
        .ifEmpty { contact.phoneNumber }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                if (contact.phoneNumber.isNotBlank()) {
                    context.startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phoneNumber}")),
                    )
                }
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.firstOrNull()?.toString() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = ChatBodyStyle,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = contact.phoneNumber,
                style = ChatTimeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Default.Person,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 发起投票弹窗（0.2.74）：问题 + 选项（默认 2 个，最多 10 个，2 个以上可删）
 * + 匿名投票（默认开）/ 允许多选（默认关）两个开关。校验在调用方做（问题非空、
 * 至少 2 个非空选项），这里只管填。
 */
@Composable
private fun PollCreateDialog(
    text: AppText,
    question: String,
    onQuestionChange: (String) -> Unit,
    options: List<String>,
    onOptionsChange: (List<String>) -> Unit,
    isAnonymous: Boolean,
    onAnonymousChange: (Boolean) -> Unit,
    allowsMultiple: Boolean,
    onMultipleChange: (Boolean) -> Unit,
    sending: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text.pollCreate) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = onQuestionChange,
                    label = { Text(text.pollQuestionHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                options.forEachIndexed { index, opt ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = opt,
                            onValueChange = { v ->
                                onOptionsChange(
                                    options.toMutableList().also { it[index] = v },
                                )
                            },
                            label = { Text(text.pollOptionHint.format(index + 1)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (options.size > 2) {
                            IconButton(
                                onClick = {
                                    onOptionsChange(
                                        options.toMutableList().also { it.removeAt(index) },
                                    )
                                },
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (options.size < 10) {
                    TextButton(
                        onClick = { onOptionsChange(options + "") },
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text.pollAddOption)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isAnonymous, onCheckedChange = onAnonymousChange)
                    Text(text.pollAnonymous, style = ChatBodyStyle)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowsMultiple, onCheckedChange = onMultipleChange)
                    Text(text.pollMultiple, style = ChatBodyStyle)
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !sending) {
                Text(if (sending) text.sending else text.pollCreate)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !sending) { Text(text.cancel) }
        },
    )
}

/**
 * 取当前位置（0.2.74）：先用 5 分钟内的最后一次定位（GPS 优先、网络兜底），
 * 没有新鲜的就单次请求（GPS + 网络双通道，谁先回用谁），10 秒超时返回 null。
 * 调用方已确认定位权限；这里仍接 SecurityException（权限中途被收回也不崩）。
 */
private suspend fun fetchCurrentLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return null
    val freshEnough: (Location?) -> Boolean = { loc ->
        loc != null && System.currentTimeMillis() - loc.time < 5 * 60 * 1000
    }
    val last = try {
        lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
    } catch (e: SecurityException) {
        null
    }
    if (freshEnough(last)) return last
    val single = withTimeoutOrNull(10_000) {
        suspendCancellableCoroutine { cont ->
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (cont.isActive) {
                        cont.resume(location)
                    }
                    try {
                        lm.removeUpdates(this)
                    } catch (_: Exception) {
                    }
                }
            }
            try {
                lm.requestSingleUpdate(
                    LocationManager.GPS_PROVIDER, listener, Looper.getMainLooper(),
                )
                lm.requestSingleUpdate(
                    LocationManager.NETWORK_PROVIDER, listener, Looper.getMainLooper(),
                )
            } catch (e: SecurityException) {
                if (cont.isActive) cont.resume(null)
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
            cont.invokeOnCancellation {
                try {
                    lm.removeUpdates(listener)
                } catch (_: Exception) {
                }
            }
        }
    }
    return single ?: last
}

/** 系统联系人选择器选中的一条（0.2.74）：名字按第一个空格拆姓/名（中文名没空格就全进 firstName）。 */
private data class PickedContact(
    val firstName: String,
    val lastName: String,
    val phone: String,
)

/**
 * 读选择器返回的联系人 Uri（0.2.74）：先取 _ID + DISPLAY_NAME，再按 CONTACT_ID
 * 取第一个电话号码。读不到 / 没号码返回 null（调用方 Toast），不抛异常。
 */
private fun readPickedContact(context: Context, uri: Uri): PickedContact? {
    val cr = context.contentResolver
    return try {
        var contactId = ""
        var displayName = ""
        cr.query(
            uri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            contactId = cursor.getString(0) ?: ""
            displayName = cursor.getString(1) ?: ""
        }
        if (contactId.isEmpty()) return null
        var phone = ""
        cr.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
            arrayOf(contactId),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) phone = cursor.getString(0) ?: ""
        }
        val parts = displayName.trim().split(" ").filter { it.isNotEmpty() }
        PickedContact(
            firstName = parts.firstOrNull() ?: "",
            lastName = parts.drop(1).joinToString(" "),
            phone = phone.trim(),
        )
    } catch (e: Exception) {
        CrashLogger.log("PickContact failed: ${e.message}")
        null
    }
}

/**
 * 贴纸消息（0.2.8/0.2.36/0.2.44）：静态 webp 下载后按原比例显示（最宽 160dp）；
 * .tgs 动态贴纸 / 动态表情（MessageAnimatedEmoji）0.2.44 起用 Lottie 循环播放
 * （TGS 是 gzip 压过的 Lottie JSON，解压后播；加载中显示缩略图，都失败才显示占位文案）；
 * 0.2.79：普通动态贴纸归省电页“动态贴纸”开关、动态表情归“动态表情符号”开关，
 * 省电生效时两者都不播——关/省电时只显示静态缩略图，不下载 .tgs；
 * 0.2.36：视频贴纸（.webm）显示缩略图/首帧 + 播放角标，点按用系统播放器打开
 * （无 media3 依赖，不做内联播放；和视频消息同一套“在线播放”开关）。
 */
@Composable
private fun StickerMessageContent(
    message: ChatMessage,
    repository: ChatRepository?,
    settings: SettingsStore,
) {
    val animateStickers by settings.animateStickers.collectAsState()
    val animateEmoji by settings.animateEmoji.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    if (message.isAnimatedSticker) {
        // 动态表情与普通动态贴纸各归一个开关；省电生效时都不播。
        val animate = (if (message.isAnimatedEmoji) animateEmoji else animateStickers) &&
            !powerSaver
        TgsStickerContent(
            message = message,
            repository = repository,
            animate = animate,
        )
        return
    }
    if (message.isVideoSticker) {
        VideoStickerContent(
            message = message,
            repository = repository,
            settings = settings,
        )
        return
    }
    var bitmap by remember(message.stickerFileId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(message.stickerFileId) {
        if (repository != null) {
            val file = repository.downloadFile(message.stickerFileId)
            val bmp = withContext(Dispatchers.IO) {
                file?.let { BitmapFactory.decodeFile(it.absolutePath) }
            }
            bitmap = bmp
            CrashLogger.log(
                "Sticker msg=${message.id} format=webp download=${if (file != null) "ok" else "fail"} decode=${if (bmp != null) "ok" else "fail"}",
            )
        } else {
            CrashLogger.log("Sticker msg=${message.id} format=webp download=skip repo=null")
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "贴纸",
            modifier = Modifier.size(160.dp),
            contentScale = ContentScale.Fit,
        )
    } else {
        Text(
            text = "[贴纸]",
            style = ChatBodyStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}

/**
 * .tgs 动态贴纸 / 动态表情（0.2.44）：.tgs 是 gzip 压过的 Lottie JSON，下载后解压、
 * 用 lottie-compose 循环播放；加载中显示缩略图静态图，动画和缩略图都拿不到才显示占位文案。
 * 0.2.79：animate=false（对应开关关或省电生效）时只下载并显示静态缩略图，
 * 绝不下载 .tgs、不解压、不创建 Lottie 播放；无缩略图显示占位文案。
 * 开关/省电状态进 remember 与 LaunchedEffect 的 key：关→开能开始下载播放，
 * 开→关能停掉动画回到缩略图（旧 tgsJson 随 key 变化清掉，不会残留播放）。
 */
@Composable
private fun TgsStickerContent(
    message: ChatMessage,
    repository: ChatRepository?,
    animate: Boolean,
) {
    var tgsJson by remember(message.stickerFileId, animate) {
        mutableStateOf<String?>(null)
    }
    var loadFailed by remember(message.stickerFileId, animate) { mutableStateOf(false) }
    var thumbBitmap by remember(message.stickerThumbFileId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }

    LaunchedEffect(message.stickerFileId, message.stickerThumbFileId, animate) {
        if (repository == null) {
            CrashLogger.log("Sticker msg=${message.id} format=tgs repo=null")
            loadFailed = true
            return@LaunchedEffect
        }
        // 缩略图先行（拿不到也不阻塞动画加载）。
        var thumbBmp: android.graphics.Bitmap? = null
        if (message.stickerThumbFileId != 0) {
            val thumbFile = repository.downloadFile(message.stickerThumbFileId)
            thumbBmp = withContext(Dispatchers.IO) {
                thumbFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
            }
            thumbBitmap = thumbBmp
        }
        if (!animate) {
            // 关/省电：只留静态缩略图，没有缩略图就显示占位文案；不碰 .tgs 文件。
            if (thumbBmp == null) loadFailed = true
            return@LaunchedEffect
        }
        val tgsFile = repository.downloadFile(message.stickerFileId)
        if (tgsFile == null) {
            CrashLogger.log("Sticker msg=${message.id} format=tgs download=fail")
            loadFailed = true
            return@LaunchedEffect
        }
        val json = withContext(Dispatchers.IO) {
            runCatching {
                GZIPInputStream(FileInputStream(tgsFile)).bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            }.getOrNull()
        }
        if (json.isNullOrBlank()) {
            CrashLogger.log("Sticker msg=${message.id} format=tgs gunzip=fail")
            loadFailed = true
            return@LaunchedEffect
        }
        tgsJson = json
        CrashLogger.log("Sticker msg=${message.id} format=tgs json=ok bytes=${json.length}")
    }

    val json = tgsJson
    val thumb = thumbBitmap
    when {
        animate && json != null -> {
            TgsLottiePlayer(json = json)
        }
        thumb != null -> {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = if (message.isAnimatedEmoji) "动态表情" else "动态贴纸",
                modifier = Modifier.size(160.dp),
                contentScale = ContentScale.Fit,
            )
        }
        loadFailed -> {
            Text(
                text = if (message.isAnimatedEmoji) "[动态表情]" else "[动态贴纸]",
                style = ChatBodyStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        else -> {
            Box(
                modifier = Modifier.size(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "加载中…",
                    style = ChatBodyStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Lottie 播放器（0.2.44）：json 已解压好，这里只负责播，循环播放。 */
@Composable
private fun TgsLottiePlayer(json: String) {
    val composition by rememberLottieComposition(LottieCompositionSpec.JsonString(json))
    LottieAnimation(
        composition = composition,
        iterations = LottieConstants.IterateForever,
        modifier = Modifier.size(160.dp),
    )
}

/**
 * 视频贴纸（0.2.36，StickerFormatWebm/.webm）：先下缩略图显示，
 * 没有缩略图就用 MediaMetadataRetriever 取 .webm 首帧；点按下载原文件，
 * “在线播放”开着 → 系统播放器打开，关着 → 只下载到本地（和视频消息同一套）。
 */
@Composable
private fun VideoStickerContent(
    message: ChatMessage,
    repository: ChatRepository?,
    settings: SettingsStore,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val streamEnabled by settings.streamEnabled.collectAsState()
    var bitmap by remember(message.stickerFileId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    var downloading by remember { mutableStateOf(false) }

    LaunchedEffect(message.stickerFileId) {
        if (repository == null) {
            CrashLogger.log("Sticker msg=${message.id} format=webm thumb=skip repo=null")
            return@LaunchedEffect
        }
        // 1. 缩略图优先（TDLib 给的 jpeg 小图，下得快）。
        var bmp: android.graphics.Bitmap? = null
        if (message.stickerThumbFileId != 0) {
            val thumbFile = repository.downloadFile(message.stickerThumbFileId)
            bmp = withContext(Dispatchers.IO) {
                thumbFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
            }
        }
        if (bmp != null) {
            CrashLogger.log("Sticker msg=${message.id} format=webm thumb=ok")
        } else {
            // 2. 没有缩略图：下 .webm 取首帧。
            val videoFile = repository.downloadFile(message.stickerFileId)
            bmp = withContext(Dispatchers.IO) {
                videoFile?.let { firstFrame(it) }
            }
            CrashLogger.log(
                "Sticker msg=${message.id} format=webm thumb=fail firstFrame=${if (bmp != null) "ok" else "fail"}",
            )
        }
        bitmap = bmp
    }

    val bmp = bitmap
    Box(
        modifier = Modifier.size(160.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable {
                if (repository == null || downloading) return@clickable
                downloading = true
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        repository.downloadFile(message.stickerFileId)
                    }
                    downloading = false
                    if (file == null) {
                        Toast.makeText(context, "下载失败", Toast.LENGTH_SHORT).show()
                        CrashLogger.log("Sticker msg=${message.id} format=webm tap download=fail")
                        return@launch
                    }
                    if (streamEnabled) {
                        if (!openMediaFile(context, file, "video/webm")) {
                            Toast.makeText(context, "没有能打开这个文件的应用", Toast.LENGTH_SHORT).show()
                        }
                        CrashLogger.log("Sticker msg=${message.id} format=webm tap open=system-player")
                    } else {
                        Toast.makeText(context, "视频贴纸已下载到本地", Toast.LENGTH_SHORT).show()
                        CrashLogger.log("Sticker msg=${message.id} format=webm tap download=ok stream=off")
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "视频贴纸",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(
                text = "[贴纸]",
                style = ChatBodyStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 播放角标（下载中显示进度条）。
        if (downloading) {
            LinearProgressIndicator(modifier = Modifier.width(96.dp))
        } else {
            Box(
                modifier = Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "播放",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** .webm 首帧（MediaMetadataRetriever，失败返回 null）。 */
private fun firstFrame(file: File): android.graphics.Bitmap? {
    return try {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(0)
        } finally {
            retriever.release()
        }
    } catch (_: Exception) {
        null
    }
}

/**
 * 语音消息气泡（0.2.41：点按播放/暂停）。
 *
 * 播放按钮 + 波形条 + 时长：波形用 VoiceNote.waveform（5-bit 值 0~31，
 * 最多 100 字节）降采样画成条，已播部分实色、未播部分半透明；没波形
 * （老消息或服务端没给）就只显示时长。播的时候时长显示“已播 / 总长”。
 * 点按动作由父级传（VoicePlayer 在 ChatScreen），这里只管显示。
 */
@Composable
private fun VoiceMessageContent(
    message: ChatMessage,
    color: Color,
    playing: Boolean = false,
    positionSec: Int = 0,
    onPlayToggle: (() -> Unit)? = null,
    // 0.2.70：语音倍速——倍速值与切换回调由父级传；不传就不显示倍速 chip。
    speed: Float = 1f,
    onSpeedCycle: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(enabled = onPlayToggle != null) { onPlayToggle?.invoke() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = "播放语音",
            tint = color,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        val waveform = message.voiceWaveform
        if (waveform.isNotEmpty()) {
            val playedFraction = if (message.voiceDurationSec > 0) {
                (positionSec.toFloat() / message.voiceDurationSec).coerceIn(0f, 1f)
            } else {
                0f
            }
            VoiceWaveformBars(
                waveform = waveform,
                playedFraction = playedFraction,
                color = color,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (playing) {
                "${formatDuration(positionSec)} / ${formatDuration(message.voiceDurationSec)}"
            } else {
                formatDuration(message.voiceDurationSec)
            },
            style = ChatBodyStyle,
            color = color,
        )
        // 0.2.70：倍速 chip——点按 1x → 1.5x → 2x 循环；内层 clickable
        // 吃掉点按，不触发外层 Row 的播放/暂停切换。
        if (onSpeedCycle != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.15f))
                    .clickable { onSpeedCycle() }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = speedLabel(speed),
                    style = ChatTimeStyle,
                    color = color,
                )
            }
        }
    }
}

/** 波形条：5-bit 波形值画成竖条（降采样到最多 36 条，气泡放不下 100 条）。 */
@Composable
private fun VoiceWaveformBars(
    waveform: ByteArray,
    playedFraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    // 降采样：每条取对应位置的原始值（值 0~31，Byte 存的是非负数，and 0xFF 兜底）。
    val bars = remember(waveform) {
        val target = 36
        if (waveform.size <= target) {
            waveform.map { (it.toInt() and 0xFF).coerceIn(0, 31) }
        } else {
            val step = waveform.size.toFloat() / target
            (0 until target).map { i ->
                val idx = (i * step).toInt().coerceIn(0, waveform.size - 1)
                (waveform[idx].toInt() and 0xFF).coerceIn(0, 31)
            }
        }
    }
    Row(
        modifier = modifier.height(28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        bars.forEachIndexed { index, v ->
            val played = bars.isNotEmpty() && index.toFloat() / bars.size < playedFraction
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((4 + v * 24 / 31).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color.copy(alpha = if (played) 1f else 0.45f)),
            )
        }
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

/**
 * 数字紧缩格式（0.2.14，照官方 Telegram Android 的 LocaleController.formatShortNumber
 * 移植，/tmp/tg-ref/LocaleController.java 约 3000 行附近；ChatMessageCell 用它显示
 * 浏览数与评论数，频道顶栏用它显示订阅数）。
 * 规则：<1000 原样；≥1000 除以 1000 保留一位小数（55100 → "55.1K"、
 * 20920 → "20.9K"、93377 → "93.3K"），≥1,000,000 除以一百万（"1.2M"）。
 * 小数部分为 0 时不带小数（1000 → "1K"）。负数按 0 算。
 */
private fun formatShortNumber(number: Int): String {
    if (number < 1000) return number.toString()
    val value: Double
    val suffix: String
    if (number < 1_000_000) {
        value = number / 1000.0
        suffix = "K"
    } else {
        value = number / 1_000_000.0
        suffix = "M"
    }
    val rounded = (value * 10).toInt() / 10.0
    return if (rounded == rounded.toInt().toDouble()) {
        "${rounded.toInt()}$suffix"
    } else {
        "$rounded$suffix"
    }
}

/** 对话列表项：一条消息，或未读分割线（0.2.14，插在第一条未读消息之前），
 * 或一个相册（0.2.46，同一 mediaAlbumId 的图片拼成一组）。 */
private sealed interface DisplayItem {
    data class Message(val message: ChatMessage) : DisplayItem
    data class Album(val messages: List<ChatMessage>) : DisplayItem
    data object UnreadDivider : DisplayItem

    /** 该项的首条消息（日期胶囊、滚动定位、未读计数用）；分割线没有，返回 null。 */
    fun firstMessage(): ChatMessage? = when (this) {
        is Message -> message
        is Album -> messages.firstOrNull()
        UnreadDivider -> null
    }

    /** 该项的末条消息（日期胶囊“上一条”用；相册取最后一张）。 */
    fun lastMessage(): ChatMessage? = when (this) {
        is Message -> message
        is Album -> messages.lastOrNull()
        UnreadDivider -> null
    }
}

// ================================================================== 0.2.7 新增

/**
 * 链接预览卡片（0.2.7，官方样式）：气泡里链接消息下面一张小卡——
 * 站名（强调色小字）+ 标题 + 简介 + 右侧缩略图（有图才显示）。
 * 点卡片走 LocalUriHandler 打开链接（按“应用内浏览器”开关）。
 * 预览是 TDLib 随消息给的（MessageText.linkPreview），不是现查的；
 * TDLib 没给预览的链接只显示裸链接，不做假卡片。
 * 0.2.14（照官方 ChatMessageCell）：卡片左侧加 3dp 强调色竖条；
 * showLargeMedia 且有图时大图放正文下方（全宽、按原图比例、高 ≤280dp、
 * 圆角 10dp），showMediaAboveDescription 时放描述上面、否则放描述下面；
 * 其余情况保持右边 56dp 小缩略图。
 */
@Composable
private fun LinkPreviewCard(
    preview: LinkPreviewData,
    client: TdLibClient,
    settings: SettingsStore,
    isDark: Boolean,
    // 0.2.29：描述字号跟消息字号走（默认 ChatQuotePreviewStyle；站名/标题不动）。
    previewStyle: TextStyle = ChatQuotePreviewStyle,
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
    // 大图分支：服务端让大图展示（showLargeMedia）且图已到手。
    val largeMedia = preview.showLargeMedia && thumbBitmap != null
    val headContent: @Composable () -> Unit = {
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
    }
    val descriptionContent: @Composable () -> Unit = {
        if (preview.description.isNotEmpty()) {
            Text(
                text = preview.description,
                style = previewStyle,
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
                style = previewStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val largeImage: @Composable () -> Unit = {
        val bitmap = thumbBitmap
        if (bitmap != null) {
            // 按原图比例（取的那个尺寸的宽高，未知按 16:9），高封顶 280dp。
            val ratio = if (preview.thumbWidth > 0 && preview.thumbHeight > 0) {
                preview.thumbWidth.toFloat() / preview.thumbHeight
            } else {
                16f / 9f
            }
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "预览图",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .aspectRatio(ratio)
                    .heightIn(max = 280.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
            )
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
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // 左侧 3dp 强调色竖条（官方样式，Surface 会按圆角裁掉它两端）。
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
            )
            if (largeMedia) {
                Column(modifier = Modifier.weight(1f).padding(8.dp)) {
                    headContent()
                    if (preview.showMediaAboveDescription) largeImage()
                    descriptionContent()
                    if (!preview.showMediaAboveDescription) largeImage()
                }
            } else {
                Row(
                    modifier = Modifier.weight(1f).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        headContent()
                        descriptionContent()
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
    }
}

/**
 * 表情回应行（0.2.7，官方样式）：表情 + 数量，点自己点过的取消、点别人的加上；
 * 末尾 + 号打开选择器（GetMessageAvailableReactions 取可选表情）。
 * 点完不本地改数——等 TDLib 推 UpdateMessageInteractionInfo 回来刷新。
 * 0.2.14：footer（大图预览时用）——放行右端的时间戳块（浏览数 + 时间 + 已读勾），
 * 和官方一样；没回应也显示这行（只放时间戳块）。
 */
@Composable
private fun ReactionsRow(
    message: ChatMessage,
    repository: ChatRepository?,
    bubbleSecondary: Color,
    footer: (@Composable () -> Unit)? = null,
    // 0.2.61：Liquid Glass 全面开铺——调用方传开关与深色判断（默认关 = 原样）。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(showPicker) {
        if (showPicker && repository != null) {
            available = repository.loadAvailableReactions(message.chatId, message.id)
        }
    }

    // 0.2.14：footer 在行右端（回应 pills 在左、时间戳在右），行须占满气泡宽，
    // 否则 weight Spacer 拿不到剩余空间、footer 贴不到右边缘。
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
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
        // 0.2.14：大图预览的时间戳块放行右端（回应 pills 在左，时间戳在右）。
        if (footer != null) {
            Spacer(modifier = Modifier.weight(1f))
            footer()
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            // 0.2.61：玻璃弹窗——开着时半透明玻璃容器色，关着时默认色。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("选择回应") },
            text = {
                // 0.2.61：玻璃弹窗——开着时窗口背后模糊，关着时不调。
                if (liquidGlass) DialogBlurBehindEffect()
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

/**
 * 频道帖子评论行（0.2.7，官方样式）：“N 条评论 · 留言”，点进讨论串。
 * 0.2.14（照官方截图）：左半 = 最近 3 个回帖人的头像叠堆 + “N 条评论”（紧缩格式）
 * + “留言” + chevron，点进讨论串；右侧分享按钮（点开转发选择器），和评论区点按分开。
 * 头像拿不到（没头像/没下到）回落评论图标。
 */
@Composable
private fun CommentsRow(
    message: ChatMessage,
    repository: ChatRepository?,
    bubbleSecondary: Color,
    onClick: () -> Unit,
    onShare: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReplierAvatarStack(message = message, repository = repository)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${formatShortNumber(message.replyCount)} 条评论",
                style = ChatTimeStyle,
                color = bubbleSecondary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "留言",
                style = ChatTimeStyle,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        // 右侧分享按钮（点开转发选择器），和评论区点按分开。
        if (onShare != null) {
            IconButton(
                onClick = onShare,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "分享",
                    tint = bubbleSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** 最近 3 个回帖人的头像叠堆（0.2.14，replyInfo.recentReplierIds 前 3 个）。 */
@Composable
private fun ReplierAvatarStack(
    message: ChatMessage,
    repository: ChatRepository?,
) {
    val replierIds = message.recentReplierUserIds.take(3)
    if (replierIds.isEmpty() || repository == null) {
        // 没有回帖人（或拿不到仓库）回落评论图标。
        Icon(
            imageVector = Icons.Default.Comment,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
        return
    }
    // 每个头像 20dp，相邻重叠 6dp（间距 14dp），固定宽不撑布局。
    Box(
        modifier = Modifier
            .width((20 + (replierIds.size - 1) * 14).dp)
            .height(20.dp),
    ) {
        for ((index, userId) in replierIds.withIndex()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (index * 14).dp),
            ) {
                ReplierAvatar(userId = userId, repository = repository)
            }
        }
    }
}

/** 一个回帖人的头像（0.2.14）：GetUser 取小头像下载显示，没头像/失败显示灰色占位圆。 */
@Composable
private fun ReplierAvatar(userId: Long, repository: ChatRepository) {
    var bitmap by remember(userId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(userId) {
        val file = repository.userAvatarFile(userId)
        bitmap = withContext(Dispatchers.IO) {
            file?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
        )
    } else {
        // 头像还没下到：灰色占位圆（别留空白）。
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))
                .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
        )
    }
}

/**
 * 讨论串页（0.2.7）：频道消息的评论——顶部是原帖子，下面是回复列表，
 * 底部输入框发出去就是对原帖的回复（sendText 的 replyTo）。
 * 回复列表 = GetMessageThreadHistory 拉到的 + 主消息流里 replyTo 指向原帖的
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
    bubbleOpacity: Int,
    // 0.2.41：语音播放——播放器与切换回调由主对话页传下来（讨论串自己不建播放器）。
    voicePlayer: VoicePlayer,
    onVoicePlayToggle: (ChatMessage) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val background by settings.chatBackground.collectAsState()
    // 0.2.8：纯黑主题透传给气泡（和主对话页一致）。
    val themeMode by settings.themeMode.collectAsState()
    val pureBlack = themeMode == "pureblack"
    // 0.2.29：消息字体大小（和主对话页一致，讨论串里的气泡也跟设置走）。
    val messageFontSize by settings.messageFontSize.collectAsState()
    // 0.2.61：Liquid Glass 全面开铺——讨论串顶栏与输入框也变玻璃。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val threadHazeState = remember { HazeState() }
    val messages by repository.messagesFor(chatId).collectAsState()
    var threadResult by remember { mutableStateOf<ChatRepository.MessageThreadResult?>(null) }
    var loadAttempt by remember { mutableStateOf(0) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(root.id, loadAttempt) {
        threadResult = repository.loadMessageThread(chatId, root.id)
    }
    // 活的回复：主消息流里 replyTo 指向原帖的消息（新回复实时进来）。
    val liveReplies = messages.filter { it.replyToMessageId == root.id }
    val loaded = (threadResult as? ChatRepository.MessageThreadResult.Ok)?.messages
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

    // 0.2.28：壁纸改回静态（同主对话页）——背景直接画在 Scaffold 上。
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding().chatBackground(background),
        containerColor = Color.Transparent,
        topBar = {
            // 0.2.61：讨论串顶栏变玻璃胶囊（与主对话页顶栏同款）。
            LiquidGlassBox(
                hazeState = threadHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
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
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // 0.2.61：讨论串输入框变玻璃胶囊（与主输入框同款；开着时
                // TextField 容器色改透明，关着时只剩外层 Box、颜色与原来一致）。
                LiquidGlassBox(
                    hazeState = threadHazeState,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    enabled = liquidGlass,
                    blurEnabled = !powerSaver,
                    shape = RoundedCornerShape(24.dp),
                ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                        // 0.2.61：开玻璃时容器透明（玻璃底透出来），关着时原色。
                        focusedContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    textStyle = ChatBodyStyle,
                )
                }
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
                    bubbleOpacity = bubbleOpacity,
                    pureBlack = pureBlack,
                    messageFontSize = messageFontSize,
                    // 0.2.41：语音播放（讨论串原帖）。
                    voicePlaying = voicePlayer.isPlaying(root.id),
                    voicePositionSec = if (voicePlayer.isPlaying(root.id)) voicePlayer.positionSec else 0,
                    onVoicePlayToggle = { onVoicePlayToggle(root) },
                )
            }
            LinkUriHandlerProvider(settings) {
                LazyColumn(
                    state = listState,
                    // 0.2.61：讨论串列表是顶栏玻璃的背景层（与主对话页同款）。
                    modifier = Modifier.weight(1f).fillMaxWidth().then(
                        if (liquidGlass) Modifier.haze(threadHazeState) else Modifier,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    when (val result = threadResult) {
                        null -> {
                            item {
                                Text(
                                    text = "正在加载评论…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                        is ChatRepository.MessageThreadResult.Failed -> {
                            item {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "评论加载失败",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = result.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                    Button(
                                        onClick = {
                                            threadResult = null
                                            loadAttempt++
                                        },
                                        modifier = Modifier.padding(top = 12.dp),
                                    ) {
                                        Text("重试")
                                    }
                                }
                            }
                        }
                        is ChatRepository.MessageThreadResult.Ok -> {
                            if (replies.isEmpty()) {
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
                                        bubbleOpacity = bubbleOpacity,
                                        pureBlack = pureBlack,
                                        messageFontSize = messageFontSize,
                                        // 0.2.41：语音播放（讨论串回复）。
                                        voicePlaying = voicePlayer.isPlaying(reply.id),
                                        voicePositionSec = if (voicePlayer.isPlaying(reply.id)) voicePlayer.positionSec else 0,
                                        onVoicePlayToggle = { onVoicePlayToggle(reply) },
                                    )
                                }
                            }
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
 * 0.2.75：只看某人发言——senderId 非空时按发送人筛选（SearchChatMessages
 * 的 senderId 字段），关键字可空；媒体类型 chips 再筛图片/视频/文件。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatSearchScreen(
    chatId: Long,
    title: String,
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
    onJumpToMessage: (Long) -> Unit,
    // 0.2.75：只看某人发言——传了 senderId 就按人筛选，senderName 只做显示。
    senderId: Long? = null,
    senderName: String? = null,
) {
    val scope = rememberCoroutineScope()
    // 0.2.61：Liquid Glass 全面开铺——搜索顶栏变玻璃胶囊，结果行变玻璃行。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val text = rememberAppText(settings)
    val searchHazeState = remember { HazeState() }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var searching by remember { mutableStateOf(false) }
    // 0.2.75：媒体类型筛选——0 全部、1 图片、2 视频、3 文件。
    var mediaFilter by remember { mutableStateOf(0) }

    LaunchedEffect(query, mediaFilter, senderId) {
        val sender = senderId
        // 没传人、又没关键字时不查；传了人时关键字可空（查此人全部消息）。
        if (sender == null && query.isBlank()) {
            results = null
            searching = false
            return@LaunchedEffect
        }
        searching = true
        kotlinx.coroutines.delay(400L)
        val filter = when (mediaFilter) {
            1 -> TdApi.SearchMessagesFilterPhoto()
            2 -> TdApi.SearchMessagesFilterVideo()
            3 -> TdApi.SearchMessagesFilterDocument()
            else -> TdApi.SearchMessagesFilterEmpty()
        }
        results = if (sender != null) {
            repository.searchChatMessagesBySender(chatId, sender, query, filter)
        } else {
            repository.searchChatMessages(chatId, query)
        }
        searching = false
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            // 0.2.61：搜索顶栏变玻璃胶囊（搜索框坐在玻璃上，容器本来就是透明的）。
            LiquidGlassBox(
                hazeState = searchHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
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
                // 0.2.61：开玻璃时顶栏底透明（玻璃透出来），关着时默认 surface 色。
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                ),
            )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            // 0.2.75：只看某人发言——标题行 + 媒体类型 chips（全部/图片/视频/文件）。
            if (senderId != null) {
                Text(
                    text = "${text.senderMessagesTitle}：${senderName ?: ""}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val chipLabels = listOf(
                        text.senderFilterAll,
                        text.senderFilterPhoto,
                        text.senderFilterVideo,
                        text.senderFilterFile,
                    )
                    chipLabels.forEachIndexed { idx, label ->
                        val selected = mediaFilter == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                                .clickable { mediaFilter = idx }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            val list = results
            when {
                senderId == null && query.isBlank() -> {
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
                        // 0.2.75：按人筛选时没结果，说明此人没发过这类消息。
                        text = if (senderId != null) text.senderMessagesEmpty else "没有找到相关消息。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                else -> {
                    // 0.2.61：结果列表是顶栏玻璃的背景层；每行是轻量玻璃行
                    //（不走 Haze/着色器，滑动不卡；关着开关时 padding 与原来一致）。
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().then(
                            if (liquidGlass) Modifier.haze(searchHazeState) else Modifier,
                        ),
                    ) {
                        items(list, key = { it.id }) { message ->
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .padding(
                                        horizontal = if (liquidGlass) 12.dp else 16.dp,
                                        vertical = if (liquidGlass) 4.dp else 10.dp,
                                    )
                                    .liquidGlassRow(isDark, liquidGlass)
                                    .clickable { onJumpToMessage(message.id) }
                                    .padding(
                                        horizontal = if (liquidGlass) 12.dp else 0.dp,
                                        vertical = if (liquidGlass) 8.dp else 0.dp,
                                    ),
                            ) {
                                Text(
                                    text = message.senderName.ifEmpty { "我" },
                                    style = ChatSenderNameStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                                Text(
                                    // 0.2.75：媒体消息没文字时显示类型（按人筛选看媒体时
                                    // 否则整行是空的）；语音/视频/文件同理。
                                    text = message.text.ifBlank {
                                        when {
                                            message.photoFileId != 0 -> "[图片]"
                                            message.videoFileId != 0 -> "[视频]"
                                            message.documentFileId != 0 -> "[文件]"
                                            message.voiceFileId != 0 -> "[语音]"
                                            else -> "[消息]"
                                        }
                                    },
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
    settings: SettingsStore,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onOpenSearch: () -> Unit,
    onBack: () -> Unit,
    // 0.2.75：只看某人发言——成员行点进来的人（userId + 名字），由 ChatScreen
    // 接去按人筛选的搜索页；频道不传（订阅者不发言）。
    onViewMemberMessages: ((Long, String) -> Unit)? = null,
) {
    var description by remember { mutableStateOf<String?>(null) }
    // 0.2.52：邀请链接（群主/管理员才有，普通成员返回 null、不显示这一行）。
    var inviteLink by remember { mutableStateOf<String?>(null) }
    // 0.2.54：订阅者列表页开关（本页内叠加，返回回到频道信息页）。
    var showSubscribers by remember { mutableStateOf(false) }
    // 0.2.75：一键删自己消息——确认弹窗态 + 正在删。
    var showDeleteOwnConfirm by remember { mutableStateOf(false) }
    var deletingOwn by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    // 0.2.61：Liquid Glass 全面开铺——顶栏变玻璃胶囊，三行变玻璃行。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val channelHazeState = remember { HazeState() }
    val text = rememberAppText(settings)
    LaunchedEffect(item.id) {
        description = repository.loadChatDescription(item.id)
        inviteLink = repository.loadInviteLink(item.id)
    }
    val isChannel = item.type == ChatType.Channel
    if (showSubscribers) {
        SubscribersScreen(
            item = item,
            repository = repository,
            settings = settings,
            onBack = { showSubscribers = false },
            onViewMemberMessages = onViewMemberMessages,
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            // 0.2.61：频道信息顶栏变玻璃胶囊（与主对话页顶栏同款）。
            LiquidGlassBox(
                hazeState = channelHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
            TopAppBar(
                title = { Text(if (isChannel) "频道信息" else "群组信息") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                // 0.2.61：开玻璃时顶栏底透明（玻璃透出来），关着时默认 surface 色。
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                ),
            )
            }
        },
    ) { padding ->
        Column(
            // 0.2.61：内容是顶栏玻璃的背景层（静态内容，玻璃感主要靠 tint 与高光）。
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).then(
                if (liquidGlass) Modifier.haze(channelHazeState) else Modifier,
            ),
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
                // 0.2.14：订阅数/成员数走官方紧缩格式（93.3K 式）。
                text = when {
                    isChannel && memberCount > 0 -> "频道 · ${formatShortNumber(memberCount)} 位订阅者"
                    isChannel -> "频道"
                    memberCount > 0 -> "群组 · ${formatShortNumber(memberCount)} 位成员"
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
            // 0.2.52：邀请链接（只有群主/管理员能取到才显示，点一下复制；
            // 私密频道没有公开用户名，别的号全靠这条链接进来）。
            val link = inviteLink
            if (!link.isNullOrBlank()) {
                Column(
                    modifier = Modifier.fillMaxWidth().clickable {
                        clipboard.setText(AnnotatedString(link))
                        Toast.makeText(context, "邀请链接已复制", Toast.LENGTH_SHORT).show()
                    },
                    horizontalAlignment = Alignment.Start,
                ) {
                    Text(
                        text = "邀请链接",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = link,
                        style = ChatBodyStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    // 0.2.61：三行变轻量玻璃行（不走 Haze/着色器；关着开关时
                    // liquidGlassRow 返回原修饰、内 padding 为 0，与原来一致）。
                    modifier = Modifier.fillMaxWidth()
                        .liquidGlassRow(isDark, liquidGlass)
                        .padding(
                            horizontal = if (liquidGlass) 12.dp else 0.dp,
                            vertical = 8.dp,
                        ),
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
                    modifier = Modifier.fillMaxWidth()
                        .liquidGlassRow(isDark, liquidGlass)
                        .clickable(onClick = onOpenSearch)
                        .padding(
                            horizontal = if (liquidGlass) 12.dp else 0.dp,
                            vertical = 8.dp,
                        ),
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
                // 0.2.54：订阅者 / 成员行（点进去看名单；人数走服务端，行内只显示已知数）。
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .liquidGlassRow(isDark, liquidGlass)
                        .clickable { showSubscribers = true }
                        .padding(
                            horizontal = if (liquidGlass) 12.dp else 0.dp,
                            vertical = 8.dp,
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isChannel) "订阅者" else "成员",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (memberCount > 0) {
                            Text(
                                text = formatShortNumber(memberCount),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // 0.2.75：一键删掉自己在这个群的消息（仅群组；频道里发帖走消息长按删）。
                // 删前二次确认，只删自己的消息（DeleteChatMessagesBySender，
                // senderId = MessageSenderUser(自己)）。
                if (!isChannel) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .liquidGlassRow(isDark, liquidGlass)
                            .clickable { showDeleteOwnConfirm = true }
                            .padding(
                                horizontal = if (liquidGlass) 12.dp else 0.dp,
                                vertical = 8.dp,
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = text.deleteOwnMessages,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
    // 0.2.75：一键删自己消息的二次确认（删完 Toast 报结果，不自动退页）。
    if (showDeleteOwnConfirm) {
        AlertDialog(
            onDismissRequest = { if (!deletingOwn) showDeleteOwnConfirm = false },
            title = { Text(text.deleteOwnMessages) },
            text = { Text(text.deleteOwnMessagesConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteOwnConfirm = false
                        if (deletingOwn) return@TextButton
                        deletingOwn = true
                        scope.launch {
                            val ok = repository.deleteOwnMessagesInChat(item.id)
                            deletingOwn = false
                            Toast.makeText(
                                context,
                                if (ok) text.deleteOwnMessagesDone else text.deleteOwnMessagesFailed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    enabled = !deletingOwn,
                ) { Text(text.delete, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteOwnConfirm = false }) { Text(text.cancel) }
            },
        )
    }
}

/**
 * 0.2.54：频道 / 群组成员列表（GetSupergroupMembers 分页，50 条一页，滑到底自动加载）。
 * 只显示 TDLib 返回的成员；身份按 status 显示创建者 / 管理员 / 订阅者（群组叫“成员”）。
 * 0.2.74：群管理——有管理权的号（创建者 / 有 canRestrictMembers 的管理员）长按
 * 成员行弹出管理菜单（踢出 / 禁言 / 解禁）；没权限的号长按没反应，不显示入口。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SubscribersScreen(
    item: ChatItem,
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
    // 0.2.75：只看某人发言——点成员行进按人筛选的搜索页；频道不传。
    onViewMemberMessages: ((Long, String) -> Unit)? = null,
) {
    val isChannel = item.type == ChatType.Channel
    val text = rememberAppText(settings)
    val context = LocalContext.current
    var members by remember { mutableStateOf<List<SupergroupMember>>(emptyList()) }
    var totalCount by remember { mutableStateOf<Int?>(null) }
    var nextOffset by remember { mutableStateOf(0) }
    var hasMore by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 0.2.74：群管理态——canManage（我能不能管人）与 myUserId 进页查一次；
    // manageTarget 是长按选中的成员，managing 是正在执行管理操作。
    var canManage by remember { mutableStateOf(false) }
    var myUserId by remember { mutableStateOf(0L) }
    var manageTarget by remember { mutableStateOf<SupergroupMember?>(null) }
    var managing by remember { mutableStateOf(false) }
    LaunchedEffect(item.id) {
        canManage = repository.canRestrictMembers(item.id)
        myUserId = repository.myId()
    }
    fun doManage(action: ChatRepository.MemberAction) {
        val target = manageTarget ?: return
        if (managing) return
        managing = true
        scope.launch {
            val ok = repository.setMemberStatus(item.id, target.userId, action)
            managing = false
            manageTarget = null
            Toast.makeText(
                context,
                if (ok) text.manageDone else text.manageFailed,
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) {
                when (action) {
                    // 踢出后人就不在列表里了，直接去掉这一行。
                    ChatRepository.MemberAction.Kick ->
                        members = members.filter { it.userId != target.userId }
                    // 禁言/解禁就地改态，下次长按菜单跟着变。
                    ChatRepository.MemberAction.Mute ->
                        members = members.map {
                            if (it.userId == target.userId) it.copy(isRestricted = true) else it
                        }
                    ChatRepository.MemberAction.Unmute ->
                        members = members.map {
                            if (it.userId == target.userId) it.copy(isRestricted = false) else it
                        }
                }
            }
        }
    }
    // 0.2.61：Liquid Glass 全面开铺——顶栏变玻璃胶囊，成员行变玻璃行。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val subscribersHazeState = remember { HazeState() }

    fun loadMore() {
        if (loading || !hasMore) return
        loading = true
        error = false
        val offset = nextOffset
        scope.launch {
            val page = repository.loadSupergroupMembers(item.id, offset, 50)
            loading = false
            if (page == null) {
                error = true
            } else {
                totalCount = page.totalCount
                members = members + page.members
                nextOffset = offset + page.fetched
                hasMore = page.fetched > 0 && nextOffset < page.totalCount
            }
        }
    }
    LaunchedEffect(item.id) { loadMore() }
    // 滑到底自动加载下一页（layoutInfo 读数包进 derivedStateOf，别直接读，会每帧重组）。
    val nearEnd by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            layout.totalItemsCount > 0 && lastVisible >= layout.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd) { if (nearEnd) loadMore() }

    // 0.2.74：群管理弹窗——长按成员行打开。踢出与禁言/解禁是两个并列动作，
    // 都放正文里（AlertDialog 只有确认/取消两个槽位）；取消走确认按钮。
    // 创建者与自己进不了菜单（长按条件已拦），这里不再重复判断。
    val target = manageTarget
    if (target != null) {
        val targetName = target.displayName.ifEmpty { "未知用户" }
        AlertDialog(
            onDismissRequest = { if (!managing) manageTarget = null },
            title = { Text(targetName) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val roleText = when (target.role) {
                        MemberRole.Creator -> "创建者"
                        MemberRole.Admin -> "管理员"
                        MemberRole.Member -> if (isChannel) "订阅者" else "成员"
                    }
                    Text(
                        text = roleText +
                            (target.username?.let { " · @$it" } ?: "") +
                            if (target.isRestricted) " · 已禁言" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { doManage(ChatRepository.MemberAction.Kick) },
                        enabled = !managing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text.manageKick,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(
                        onClick = {
                            doManage(
                                if (target.isRestricted) ChatRepository.MemberAction.Unmute
                                else ChatRepository.MemberAction.Mute,
                            )
                        },
                        enabled = !managing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (target.isRestricted) text.manageUnmute else text.manageMute,
                        )
                    }
                    if (managing) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { manageTarget = null },
                    enabled = !managing,
                ) { Text(text.cancel) }
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            // 0.2.61：订阅者顶栏变玻璃胶囊（与主对话页顶栏同款）。
            LiquidGlassBox(
                hazeState = subscribersHazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
            TopAppBar(
                title = {
                    Text(
                        (if (isChannel) "订阅者" else "成员") +
                            (totalCount?.let { "（${formatShortNumber(it)}）" } ?: ""),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "返回")
                    }
                },
                // 0.2.61：开玻璃时顶栏底透明（玻璃透出来），关着时默认 surface 色。
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = if (liquidGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                ),
            )
            }
        },
    ) { padding ->
        when {
            members.isEmpty() && error -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("加载失败", color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { loadMore() }) { Text("重试") }
                }
            }
            members.isEmpty() && (loading || totalCount == null) -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            }
            members.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (isChannel) "暂无订阅者" else "暂无成员",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    // 0.2.61：成员列表是顶栏玻璃的背景层；每行是轻量玻璃行
                    //（不走 Haze/着色器，滑动不卡；关着开关时 padding 与原来一致）。
                    modifier = Modifier.fillMaxSize().padding(padding).then(
                        if (liquidGlass) Modifier.haze(subscribersHazeState) else Modifier,
                    ),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(members, key = { it.userId to it.displayName }) { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .padding(
                                    horizontal = if (liquidGlass) 12.dp else 16.dp,
                                    vertical = if (liquidGlass) 4.dp else 8.dp,
                                )
                                .liquidGlassRow(isDark, liquidGlass)
                                .padding(
                                    horizontal = if (liquidGlass) 12.dp else 0.dp,
                                    vertical = if (liquidGlass) 8.dp else 0.dp,
                                )
                                // 0.2.74：群管理入口——有管理权的号长按成员行弹管理菜单；
                                // 创建者、自己、频道机器人（userId=0 的 MessageSenderChat
                                // 行）不进菜单；没权限的号长按没反应。
                                // 0.2.75：只看某人发言——点成员行看他在这个群发过的消息
                                //（仅群组；频道里订阅者不发言，userId=0 的行也不进）。
                                .combinedClickable(
                                    onClick = {
                                        if (!isChannel && member.userId != 0L) {
                                            onViewMemberMessages?.invoke(
                                                member.userId,
                                                member.displayName.ifEmpty { "未知用户" },
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        if (canManage && member.userId != 0L &&
                                            member.userId != myUserId &&
                                            member.role != MemberRole.Creator
                                        ) {
                                            manageTarget = member
                                        }
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarImage(
                                file = member.avatarFile,
                                name = member.displayName,
                                isDeleted = member.isDeleted,
                                size = 48.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.displayName.ifEmpty { "未知用户" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val username = member.username
                                if (!username.isNullOrBlank()) {
                                    Text(
                                        text = "@$username",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val roleText = when (member.role) {
                                MemberRole.Creator -> "创建者"
                                MemberRole.Admin -> "管理员"
                                MemberRole.Member -> if (isChannel) "订阅者" else "成员"
                            }
                            Text(
                                text = roleText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (member.role == MemberRole.Member) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                    if (loading) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                        }
                    }
                    if (error) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable { loadMore() }.padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "加载失败，点按重试",
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
