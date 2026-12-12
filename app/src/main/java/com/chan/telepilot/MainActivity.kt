package com.chan.telepilot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.ui.AccountsScreen
import com.chan.telepilot.ui.AgentScreen
import com.chan.telepilot.ui.AiAssistantScreen
import com.chan.telepilot.ui.ChatListScreen
import com.chan.telepilot.ui.ChatScreen
import com.chan.telepilot.ui.DirectShareHelper
import com.chan.telepilot.ui.LocaleHelper
import com.chan.telepilot.ui.LoginCodeScreen
import com.chan.telepilot.ui.LoginEmailCodeScreen
import com.chan.telepilot.ui.LoginEmailScreen
import com.chan.telepilot.ui.LoginPasswordScreen
import com.chan.telepilot.ui.LoginPhoneScreen
import com.chan.telepilot.ui.NotificationHelper
import com.chan.telepilot.ui.openLink
import com.chan.telepilot.ui.PasscodeLockScreen
import com.chan.telepilot.ui.ProfileScreen
import com.chan.telepilot.ui.SettingsScreen
import com.chan.telepilot.ui.SettingsSubPage
import com.chan.telepilot.ui.ShareTargetScreen
import com.chan.telepilot.ui.SplashScreen
import com.chan.telepilot.ui.rememberAppText
import org.drinkless.tdlib.TdApi
import com.chan.telepilot.ui.theme.AccentColors
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.HomeBadgeStyle
import com.chan.telepilot.ui.theme.HomeNavLabelStyle
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.TelePilotTheme
import com.chan.telepilot.ui.theme.appBackground
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * v1 导航脚手架：手写路由，不引 navigation-compose。
 *
 * - 根路由按当前账号的 authState 在登录页与聊天列表之间切换；
 *   WaitCode → 验证码屏，WaitPassword → 两步验证密码屏。
 * - 登录三屏不进返回栈，由 authState 派生；系统返回键在登录流程内
 *   用 loginOverride 回退一层（验证码→手机号，密码→验证码），
 *   手机号屏有已登录账号可回时回旧账号（删掉没登上的空账号），
 *   没有可回的账号（首登）时再按返回就退出应用。
 *   登录页的“切换账号”打开账号列表（独立于返回栈），任选账号切回。
 * - 返回栈只放登录后的屏：Chat / Settings / Accounts。
 * - 主题按 settings.themeMode 传 darkTheme（system→跟随系统，light→false，
 *   dark→true，pureblack→true + pureBlack=true 纯黑）。
 * - 底部导航（0.2.2）：官方 Telegram 浮动胶囊样式——悬浮圆角胶囊条
 *   （两侧 16dp、底部 12dp 留边距，28dp 大圆角，深色实底 + 8dp 阴影），
 *   四个 tab 聊天/智能体/设置/个人资料；选中项是蓝色胶囊底 + 白色图标文字
 *   （蓝底上白字才看得清，官方也是这个做法），未选中是灰色；
 *   聊天 tab 有未读角标（未选中时蓝底白字，选中时白底蓝字，蓝胶囊上才看得清）。
 */
sealed class Screen {
    object LoginPhone : Screen()
    object LoginCode : Screen()
    object LoginPassword : Screen()
    // 0.2.72：邮箱登录验证（服务器要求验证登录邮箱时才出现）。
    object LoginEmail : Screen()
    object LoginEmailCode : Screen()
    object ChatList : Screen()
    data class Chat(
        val chatId: Long,
        val title: String,
        // 0.2.41：加群——从 t.me/+xxx 邀请链接进来时带原始链接，
        // 对话页加入时走 JoinChatByInviteLink。
        val inviteLink: String? = null,
        // 0.2.55：链接是否只创建加入申请（ChatInviteLinkInfo.createsJoinRequest），
        // 对话页靠它决定加入栏文案是“加入”还是“申请加入”。
        val createsJoinRequest: Boolean = false,
    ) : Screen()
    // 0.2.8：Settings 可带初始子页（ProfileScreen“编辑信息”直进账号页）。
    data class Settings(val initialSubPage: SettingsSubPage? = null) : Screen()
    object Accounts : Screen()
    // 0.2.40：AI 助手对话页（独立 backStack 页，历史存本地、按账号分开）。
    // initialPrompt：搜索框“问 AI”带进来的第一条消息，进页就发给 AI；平时为空。
    data class AiAssistant(val initialPrompt: String? = null) : Screen()
}

/** 777000 登录提示的两种形态（0.2.52 带按钮 / 0.2.53 纯文字 New login）。 */
enum class LoginAlertKind { ConfirmButtons, NewLoginText }

/**
 * 777000 登录确认弹窗的数据（0.2.52 / 0.2.53）：对话 id + 对话标题 + 形态。
 * NewLoginText 时 deviceInfo / locationInfo 是消息里解析出的设备与地点，
 * messageDate 是消息时间（秒），[不是我] 靠它定位刚登录的会话。
 * 须是 public：TelePilotApp.pendingLoginAlert（public 属性）存的就是它，
 * internal 会让编译报“public property exposes its internal type”。
 */
data class LoginAlert(
    val chatId: Long,
    val title: String,
    val kind: LoginAlertKind = LoginAlertKind.ConfirmButtons,
    val deviceInfo: String = "",
    val locationInfo: String = "",
    val messageDate: Int = 0,
)

/** 检测到的登录提示（0.2.53）：形态 + 纯文字 New login 里解析出的信息。 */
private data class LoginAlertInfo(
    val kind: LoginAlertKind,
    val deviceInfo: String = "",
    val locationInfo: String = "",
    val messageDate: Int = 0,
)

/**
 * 是不是 777000 发来的登录提示（0.2.52 / 0.2.53）：别的设备登录时，
 * Telegram 发一条消息到 777000 对话——发件人是 777000。分两种：
 * (a) 带 Confirm / Decline 内联按钮的登录确认（键盘里有 LoginUrl 或
 *     Callback 按钮，javap 核过 1.8.71）；
 * (b) 纯文字“New login”提醒（0.2.53 实测：2026-12-05 09:29 那条就是
 *     纯文字、无按钮，0.2.52 只认 (a) 所以没弹）。按发件人 + 文本特征
 *     匹配（以 "New login." 开头、含 "we detected a login into your
 *     account from a new device"），同时把 Device / Location 行解析出来
 *     供弹框展示。验证码消息（"Login code: ..."）不匹配，不会误弹。
 * 收到就弹“是你本人吗”，而不是只在列表里多一条未读。
 */
private fun detectLoginAlert(msg: TdApi.Message): LoginAlertInfo? {
    val sender = msg.senderId as? TdApi.MessageSenderUser ?: return null
    if (sender.userId != 777000L) return null
    val markup = msg.replyMarkup as? TdApi.ReplyMarkupInlineKeyboard
    val rows = markup?.rows
    if (rows != null && rows.any { row ->
        row.any { button ->
            val type = button?.type
            type is TdApi.InlineKeyboardButtonTypeLoginUrl ||
                type is TdApi.InlineKeyboardButtonTypeCallback
        }
    }) {
        return LoginAlertInfo(LoginAlertKind.ConfirmButtons)
    }
    val content = msg.content as? TdApi.MessageText ?: return null
    val text = content.text?.text ?: return null
    if (text.startsWith("New login.") &&
        text.contains("we detected a login into your account from a new device")
    ) {
        val device = text.lineSequence()
            .firstOrNull { it.trimStart().startsWith("Device:") }
            ?.substringAfter("Device:")?.trim() ?: ""
        val location = text.lineSequence()
            .firstOrNull { it.trimStart().startsWith("Location:") }
            ?.substringAfter("Location:")?.trim() ?: ""
        return LoginAlertInfo(LoginAlertKind.NewLoginText, device, location, msg.date)
    }
    return null
}

/** 底部导航四项（0.2.1；0.2.77：第二项由联系人换成智能体）：聊天 / 智能体 / 设置 / 个人资料。 */
private enum class MainTab {
    Chats, Agent, Settings, Profile,
}

/**
 * 0.2.5：转场动画的目标（AnimatedContent 按这个值切屏）。
 * kind：chat（对话）/ settings / accounts / tab（底部导航某 tab）/ login（登录某屏）。
 */
private data class ScreenTarget(
    val kind: String,
    val chatId: Long = 0L,
    val title: String = "",
    val tab: MainTab = MainTab.Chats,
    val loginKind: String = "",
    // 0.2.8：Settings 子页直达（ProfileScreen“编辑信息”用）。
    val settingsSubPage: SettingsSubPage? = null,
    // 0.2.40：AI 助手首条消息（搜索框“问 AI”带进来）。
    val aiPrompt: String? = null,
    // 0.2.41：加群——t.me/+xxx 邀请链接的原始链接（对话页加入时用）。
    val inviteLink: String? = null,
    // 0.2.55：链接是否只创建加入申请（对话页加入栏文案用）。
    val createsJoinRequest: Boolean = false,
)

/** 0.2.55：点 t.me 邀请链接时非成员的加入确认——CheckChatInviteLink 回 chatId=0 */
private data class PendingInviteJoin(
    val link: String,
    val title: String,
    val memberCount: Int,
    val isChannel: Boolean,
    val createsJoinRequest: Boolean,
)

class MainActivity : ComponentActivity() {

    // 0.2.5 语言切换：attachBaseContext 里用传进来的 base Context 读语言偏好
    // 并包一层 Locale（applicationContext 在这里还是 null，别碰它）。
    override fun attachBaseContext(newBase: Context) {
        val langMode = newBase.getSharedPreferences("telepilot_settings", Context.MODE_PRIVATE)
            .getString("language", "system") ?: "system"
        super.attachBaseContext(LocaleHelper.wrap(newBase, langMode))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 0.2.7：冷启动也可能带着分享进来（别的应用点分享 → TelePilot）。
        handleShareIntent(intent)
        // 0.2.41：冷启动也可能带着 t.me 链接进来（浏览器点链接 → 选 CianGram）。
        handleViewIntent(intent)
        // 0.2.52：冷启动也可能带着通知进来（点后台新消息通知直达那个对话）。
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            val app = LocalContext.current.applicationContext as TelePilotApp
            val manager = app.tdLib
            val settings = app.settings

            val themeMode by settings.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                "light" -> false
                "dark" -> true
                // 0.2.8：纯黑也是深色（背景 #000000），pureBlack 单独传。
                "pureblack" -> true
                else -> systemDark
            }
            val pureBlack = themeMode == "pureblack"
            // 0.2.7：主题强调色五档可切（settings.accentColor），改了整站 primary 跟着变。
            val accentKey by settings.accentColor.collectAsState()

            TelePilotTheme(darkTheme = darkTheme, accent = AccentColors.colorFor(accentKey), pureBlack = pureBlack) {
                // 0.2.3：状态栏/导航栏图标跟随 App 自己的主题走（深色浅字、浅色深字），
                // 别跟系统走——用户在 App 里切了浅色、系统还是深色时图标会糊。
                // 栏本身是透明的，颜色就是底下的 App 背景，整屏一个色。
                // 0.2.63：冷启动开屏动画——已定版的玻璃纸飞机播一次就进主界面。
                // 只在进程冷启动播一次（remember，跟锁屏码同一层级）；点跳过/
                // 播完/播失败/12 秒超时都进主界面，绝不堵住入口。
                // 0.2.64：开屏动画有关才播（默认开；关了冷启动直接进主界面）。
                val splashEnabled by settings.splashEnabled.collectAsState()
                var showSplash by remember { mutableStateOf(splashEnabled) }
                val view = LocalView.current
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    WindowCompat.getInsetsController(window, view).apply {
                        // 开屏是白底，状态栏/导航栏图标要深色才看得见；
                        // 进主界面后再按 App 主题走。
                        isAppearanceLightStatusBars = !darkTheme || showSplash
                        isAppearanceLightNavigationBars = !darkTheme || showSplash
                    }
                }
                // 0.2.8：锁屏码——设了 PIN 且本进程还没解锁，先锁屏再进 App
                //（只在进程内记 unlocked，杀掉重进要重新输）。
                val hasPasscode = settings.hasPasscode()
                var passcodeUnlocked by remember { mutableStateOf(false) }
                if (showSplash && splashEnabled) {
                    SplashScreen(onFinished = { showSplash = false })
                } else if (hasPasscode && !passcodeUnlocked) {
                    PasscodeLockScreen(
                        settings = settings,
                        onUnlocked = { passcodeUnlocked = true },
                    )
                } else {
                    MainContent(app)
                }
            }
        }
    }

    // 0.2.8：回前台时重算省电模式（自动档按当前电量决定开/关）。
    override fun onResume() {
        super.onResume()
        (application as? TelePilotApp)?.settings?.refreshPowerSaverState()
    }

    // 0.2.7：singleTop 下 App 已在运行时分享进来走 onNewIntent（不走 onCreate）。
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
        // 0.2.41：singleTop 下 App 已在运行时点 t.me 链接走这里。
        handleViewIntent(intent)
        // 0.2.52：singleTop 下 App 已在运行时点后台新消息通知走这里。
        handleNotificationIntent(intent)
    }

    /**
     * 系统分享入口（0.2.7）：ACTION_SEND 的文字/图片存到 TelePilotApp.pendingShare，
     * MainContent 在登录就绪后处理。直接分享带 extra "telepilot_share_chat_id"。
     */
    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
        val imageUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (text == null && imageUri == null) return
        val directChatId = intent.getLongExtra(DirectShareHelper.EXTRA_SHARE_CHAT_ID, 0L)
        val app = application as TelePilotApp
        app.pendingShare.value = PendingShare(text, imageUri, directChatId)
    }

    /**
     * t.me 链接入口（0.2.41）：浏览器/别的 App 里点 t.me 链接、选 CianGram 打开时
     * 走这里（Manifest 里 MainActivity 的 VIEW intent-filter，singleTop 下
     * App 已在运行时走 onNewIntent）。
     * 只收下链接存到 TelePilotApp.pendingLink，解析与导航由 MainContent
     * 在登录就绪后做（解析要走 TDLib，冷启动时 client 还没好）。
     * 不是 t.me/telegram.me 的链接直接忽略，让系统按原样处理。
     */
    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val host = uri.host ?: return
        if (host != "t.me" && host != "telegram.me") return
        val app = application as TelePilotApp
        app.pendingLink.value = uri.toString()
    }

    /**
     * 通知入口（0.2.52）：点后台新消息通知进来时，通知里带了对话 id + 标题
     * （NotificationHelper.postNewMessage 写的 extra），存在 pendingOpenChat，
     * MainContent 在登录就绪后直接打开那个对话。以前点通知只回聊天列表。
     */
    private fun handleNotificationIntent(intent: Intent?) {
        val chatId = intent?.getLongExtra(NotificationHelper.EXTRA_OPEN_CHAT_ID, 0L) ?: 0L
        if (chatId == 0L) return
        val title = intent?.getStringExtra(NotificationHelper.EXTRA_OPEN_CHAT_TITLE) ?: ""
        val app = application as TelePilotApp
        app.pendingOpenChat.value = chatId to title
    }
}

@Composable
private fun MainContent(app: TelePilotApp) {
    val manager = app.tdLib
    val settings = app.settings
    val translator = app.translator

    val activeId by manager.activeAccountId.collectAsState()
    val client = activeId?.let { manager.clientFor(it) }
    // 0.2.18：登录页逃生要看账号列表（有没有别的已登录账号可回）。
    val accounts by manager.accounts.collectAsState()

    // client 为空只可能发生在启动瞬间；给一个兜底流，保证 collectAsState 的调用点固定。
    val fallbackAuthState = remember { MutableStateFlow<AuthState>(AuthState.WaitingParameters) }
    val authState by (client?.authState ?: fallbackAuthState).collectAsState()

    // 返回栈：只放登录后的屏。
    val backStack = remember { mutableStateListOf<Screen>() }
    // 0.2.52 / 0.2.53：777000 登录提示弹窗——别的设备登录时直接在主页弹
    // “是你本人吗”，不用先进 777000 对话。带按钮的点“去确认”进对话点
    // Confirm / Decline；纯文字 New login 的点[是我本人]关掉、[不是我]
    // 终止刚登录的会话（找不到就进设置 > 设备手动终止）。
    var loginAlert by remember { mutableStateOf<LoginAlert?>(null) }
    val loginScope = rememberCoroutineScope()
    // 0.2.55：邀请链接加入确认框——非成员点链接时 chatId 拿不到，先弹框确认加入/
    // 申请加入，确认后走 JoinChatByInviteLink（见文末对话框）。
    var pendingInviteJoin by remember { mutableStateOf<PendingInviteJoin?>(null) }
    var pendingInviteJoining by remember { mutableStateOf(false) }
    val inviteJoinScope = rememberCoroutineScope()
    // 0.2.67：统一收件箱——点别的号的对话时先切号（manager.switchAccount），
    // 切号会清 backStack（下面的 LaunchedEffect(activeId)），所以进对话要
    // 等切完：这里只记下来，等新号 Ready 后再压栈。delay(100) 是保险——
    // 清栈的 effect 与本 effect 同一轮重组启动，先声明的先跑，但万一顺序
    // 颠倒，压栈也会被清掉；等一帧再压就稳了。
    // 底部导航当前 tab；Chat 从任何 tab 打开时都先切回聊天 tab，返回即回到聊天 tab。
    // 0.2.67：必须先于下面的跨号 effect 声明——effect 里要写它。
    var selectedTab by remember { mutableStateOf(MainTab.Chats) }
    var pendingCrossAccountChat by remember { mutableStateOf<ChatItem?>(null) }
    LaunchedEffect(pendingCrossAccountChat, authState, activeId) {
        val pending = pendingCrossAccountChat ?: return@LaunchedEffect
        if (pending.accountId.isBlank() || pending.accountId != activeId) return@LaunchedEffect
        if (authState !is AuthState.Ready) return@LaunchedEffect
        delay(100)
        pendingCrossAccountChat = null
        selectedTab = MainTab.Chats
        backStack.add(Screen.Chat(pending.id, pending.title))
    }
    // 登录流程内的返回覆盖：null 表示按 authState 派生，否则强制显示该登录屏。
    var loginOverride by remember { mutableStateOf<Screen?>(null) }
    // 0.2.18：登录页打开的账号列表（独立于 backStack——authState 非 Ready 时
    // backStack 会被清空，登录页的账号入口不能走它；Ready 后自动关掉）。
    var showLoginAccounts by remember { mutableStateOf(false) }

    // 浮动导航的未读角标：单独一个 ChatRepository 拉对话列表求未读总数
    // （ChatListScreen 内部也有自己的仓库实例，各自订阅更新，互不干扰）。
    val navRepository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(navRepository) { onDispose { navRepository?.close() } }
    // client 为空（启动瞬间）时的兜底空流：remember 必须无条件调用，不能放 ?: 分支里。
    val fallbackChats = remember { MutableStateFlow<List<ChatItem>>(emptyList()) }
    val navChats by (navRepository?.chats ?: fallbackChats).collectAsState()
    val totalUnread = navChats.sumOf { it.unreadCount }
    val showUnreadBadge by settings.showUnreadBadge.collectAsState()
    LaunchedEffect(navRepository) {
        navRepository?.loadChats()
    }
    // 0.2.8：未读快照写回偏好，供 RepeatReceiver 到点推重复通知用
    //（不写的话快照永远是 0，重复通知永远静默跳过）。
    LaunchedEffect(totalUnread, navChats) {
        settings.setLastUnreadTotal(totalUnread)
        settings.setLastUnreadChats(navChats.count { it.unreadCount > 0 })
    }

    val text = rememberAppText(settings)

    // 0.2.56：Liquid Glass（实验功能，默认关）——底部导航变玻璃。navHazeState
    // 是底栏的背景层（挂在 Scaffold 内容的 Box 上，列表/聊天内容从底栏下面
    // 滑过时才看得出实时模糊）。省电模式开着时模糊降级成半透明底
    // （powerSaver 是下面动画开关那段原有的定义，这里不重复声明）。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val navHazeState = remember { HazeState() }
    // 0.2.56：对话框玻璃底色按深浅取（与 LiquidGlassBox 同口径：背景亮度 < 0.5 判深色）。
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // 0.2.8：启动时重算省电模式 + 按偏好恢复重复通知定时（间隔改了/关了
    // 由通知页直接调 scheduleRepeat/cancelRepeat，这里只负责启动时恢复）。
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        settings.refreshPowerSaverState()
        NotificationHelper.scheduleRepeat(appContext, settings)
    }

    // 0.2.53：[不是我]——终止刚登录的那个会话。按消息时间找最新登入的
    // 非当前会话（刚登录的那个就是它）；新会话可能还没进列表，找不到
    // 就等 2 秒再拉一次；还找不到就不猜，直接打开设置 > 设备，让用户
    // 在列表里手动终止（按钮文字与 Toast 都说清楚，不静默失败）。
    fun handleNotMeLogin(alert: LoginAlert) {
        loginScope.launch {
            val repo = navRepository
            var targetId: Long? = null
            if (repo != null) {
                var attempt = 0
                while (targetId == null && attempt < 2) {
                    val sessions = repo.loadActiveSessions()
                    val nowSec = System.currentTimeMillis() / 1000
                    val candidates = sessions.filter { !it.isCurrent }
                    val byMsgTime = candidates
                        .filter {
                            kotlin.math.abs(it.logInDate - alert.messageDate.toLong()) <= 300
                        }
                        .maxByOrNull { it.logInDate }
                    val byNow = byMsgTime
                        ?: candidates.filter {
                            kotlin.math.abs(it.logInDate - nowSec) <= 600
                        }.maxByOrNull { it.logInDate }
                    targetId = byNow?.id
                    if (targetId == null && attempt == 0) delay(2000)
                    attempt++
                }
            }
            if (targetId != null) {
                val id = targetId
                val ok = repo?.terminateSession(id) ?: false
                Toast.makeText(
                    appContext,
                    if (ok) "已终止该设备会话" else "终止失败，请在设备页手动终止",
                    Toast.LENGTH_SHORT,
                ).show()
                if (!ok) backStack.add(Screen.Settings(SettingsSubPage.Devices))
            } else {
                Toast.makeText(
                    appContext,
                    "没找到刚登录的会话，请在设备页手动终止",
                    Toast.LENGTH_SHORT,
                ).show()
                backStack.add(Screen.Settings(SettingsSubPage.Devices))
            }
        }
    }

    // 0.2.5：后台新消息通知——应用不在前台时收到的对方新消息弹一条通知
    // （范围开关/预览开关按本地偏好先过滤，TDLib 侧 muteFor 也已同步）。
    // 前台时不弹（用户正看着 App）；自己的消息不弹。
    // 0.2.8：联系人加入事件（MessageContactRegistered）按事件开关过滤；
    // 前台时应用内弹窗偏好开着就 Toast 提示一声；角标数按“统计未读消息/聊天”偏好。
    LaunchedEffect(client) {
        client?.updates?.collect { update ->
            if (update !is TdApi.UpdateNewMessage) return@collect
            val msg = update.message
            if (msg.isOutgoing) return@collect
            val app = appContext as? TelePilotApp ?: return@collect
            val isContactJoined = msg.content is TdApi.MessageContactRegistered
            if (isContactJoined && !settings.notifEventContactJoined.value) return@collect
            val chat = navRepository?.chats?.value?.firstOrNull { it.id == msg.chatId }
            val scopeKey = when (chat?.type) {
                ChatType.Group -> NotificationHelper.SCOPE_GROUP
                ChatType.Channel -> NotificationHelper.SCOPE_CHANNEL
                else -> NotificationHelper.SCOPE_PRIVATE
            }
            if (!settings.isNotifEnabled(scopeKey)) return@collect
            // 0.2.52 / 0.2.53：777000 登录提示——带按钮的确认与纯文字 New login
            // 都要认出来。纯文字的通知预览给短摘要（设备 + 地点），别把整段
            // 英文原文塞进通知里。
            val alertInfo = detectLoginAlert(msg)
            val isLogin = alertInfo != null
            val preview = when {
                alertInfo?.kind == LoginAlertKind.NewLoginText -> {
                    val d = alertInfo.deviceInfo
                    val l = alertInfo.locationInfo
                    when {
                        d.isNotBlank() && l.isNotBlank() -> "新设备登录：$d（$l）"
                        d.isNotBlank() -> "新设备登录：$d"
                        else -> "新设备登录，请确认是不是你本人"
                    }
                }
                else -> when (val content = msg.content) {
                    is TdApi.MessageText -> content.text?.text ?: ""
                    is TdApi.MessagePhoto -> "[图片]"
                    is TdApi.MessageVideo -> "[视频]"
                    is TdApi.MessageVoiceNote -> "[语音]"
                    is TdApi.MessageAudio -> "[音频]"
                    is TdApi.MessageDocument -> "[文件]"
                    is TdApi.MessageSticker -> "[贴纸]"
                    is TdApi.MessageContactRegistered -> "${chat?.title ?: "联系人"} 已加入 Telegram"
                    else -> "[新消息]"
                }
            }
            val title = chat?.title ?: "CianGram"
            // 0.2.52 / 0.2.53：777000 登录提示——前台直接在主页弹“是你本人吗”，
            // 不用先进 777000 对话；后台走置顶横幅通知，并把提示存起来，
            // 回前台再弹框（光靠通知进对话看不见提示）。
            if (app.isInForeground()) {
                if (alertInfo != null) {
                    loginAlert = LoginAlert(
                        msg.chatId,
                        title,
                        alertInfo.kind,
                        alertInfo.deviceInfo,
                        alertInfo.locationInfo,
                        alertInfo.messageDate,
                    )
                    return@collect
                }
                if (settings.notifInAppPopup.value) {
                    Toast.makeText(appContext, "$title：$preview", Toast.LENGTH_SHORT).show()
                }
                return@collect
            }
            if (isLogin && alertInfo != null) {
                app.pendingLoginAlert.value = LoginAlert(
                    msg.chatId,
                    title,
                    alertInfo.kind,
                    alertInfo.deviceInfo,
                    alertInfo.locationInfo,
                    alertInfo.messageDate,
                )
            }
            // 角标数：新消息这条还没进 navChats，先 +1 估算。
            val chatsNow = navRepository?.chats?.value ?: emptyList()
            val badgeCount = if (settings.notifBadgeCountMessages.value) {
                chatsNow.sumOf { it.unreadCount } + 1
            } else {
                chatsNow.count { it.unreadCount > 0 } + 1
            }
            NotificationHelper.postNewMessage(
                appContext,
                settings,
                msg.chatId,
                title,
                preview,
                scopeKey,
                badgeCount = badgeCount,
                highPriority = isLogin,
            )
        }
    }

    // 0.2.7：直接分享开关——开着把最近 4 个聊天发布到系统分享面板，关了清空。
    val directShare by settings.directShare.collectAsState()
    LaunchedEffect(navChats, directShare) {
        if (directShare) {
            DirectShareHelper.publish(appContext, navChats)
        } else {
            DirectShareHelper.clear(appContext)
        }
    }

    // 0.2.7：把待分享内容发到指定聊天（图片带文字时文字只放图片说明里，不另发一条）。
    val sendPendingShare: suspend (Long) -> Unit = { chatId ->
        val share = app.pendingShare.value
        if (share != null) {
            if (share.imageUri != null && client != null) {
                MediaRepository(client, settings, appContext)
                    .sendPhoto(chatId, share.imageUri, share.text ?: "", appContext)
            } else if (share.text != null) {
                navRepository?.sendText(chatId, share.text)
            }
            app.pendingShare.value = null
        }
    }
    // 0.2.7：待分享内容——登录就绪后处理。带目标聊天的（直接分享点进来）直接发走；
    // 不带目标的留给分享选择页（screenTarget 的 "share" 分支），那里选完再清。
    val pendingShare by app.pendingShare.collectAsState()
    val shareScope = rememberCoroutineScope()
    LaunchedEffect(pendingShare, authState) {
        val share = pendingShare ?: return@LaunchedEffect
        if (authState !is AuthState.Ready) return@LaunchedEffect
        if (share.directChatId == 0L) return@LaunchedEffect
        sendPendingShare(share.directChatId)
        Toast.makeText(appContext, "已分享", Toast.LENGTH_SHORT).show()
    }

    // 0.2.41：t.me 链接入口——登录就绪后解析并打开对话页（带原始链接进对话，
    // 加入栏点加入时按链接类型走 JoinChat 或 JoinChatByInviteLink）。
    // - t.me/+xxx / t.me/joinchat/xxx：邀请链接 → CheckChatInviteLink；
    // - t.me/<用户名> / t.me/s/<用户名>：公开群/频道/用户 → SearchPublicChat；
    // - 解不开的：Toast + 回落应用内浏览器（openLink），不静默吞掉。
    val pendingLink by app.pendingLink.collectAsState()
    LaunchedEffect(pendingLink, authState, client) {
        val link = pendingLink ?: return@LaunchedEffect
        if (authState !is AuthState.Ready) return@LaunchedEffect
        val currentClient = client ?: return@LaunchedEffect
        // 先消费掉，避免解析失败/重组时反复进同一条链接。
        app.pendingLink.value = null
        val repo = ChatRepository(currentClient)
        try {
            val uri = Uri.parse(link)
            val segments = (uri.path ?: "").trim('/').split("/").filter { it.isNotEmpty() }
            if (segments.isEmpty()) return@LaunchedEffect
            val first = segments[0]
            if (first.startsWith("+") || first == "joinchat") {
                val info = repo.checkInviteLink(link)
                if (info != null) {
                    if (info.chatId != 0L) {
                        selectedTab = MainTab.Chats
                        backStack.add(
                            Screen.Chat(
                                info.chatId,
                                info.title ?: "",
                                inviteLink = link,
                                createsJoinRequest = info.createsJoinRequest,
                            ),
                        )
                    } else {
                        // 0.2.55：非成员——chatId 为 0 是正常返回（加入前拿不到
                        // chatId），不是链接无效；弹加入确认框，确认后走
                        // JoinChatByInviteLink，成功再进对话。
                        pendingInviteJoin = PendingInviteJoin(
                            link = link,
                            title = info.title ?: "",
                            memberCount = info.memberCount,
                            isChannel = info.type is TdApi.InviteLinkChatTypeChannel,
                            createsJoinRequest = info.createsJoinRequest,
                        )
                    }
                } else {
                    Toast.makeText(appContext, "打不开这个邀请链接", Toast.LENGTH_SHORT).show()
                    openLink(appContext, link, true)
                }
            } else {
                val username = if (first == "s" && segments.size > 1) segments[1] else first
                val chat = repo.searchPublicChat(username)
                if (chat != null) {
                    selectedTab = MainTab.Chats
                    backStack.add(Screen.Chat(chat.id, chat.title ?: username))
                } else {
                    Toast.makeText(appContext, "找不到这个群组或用户", Toast.LENGTH_SHORT).show()
                    openLink(appContext, link, true)
                }
            }
        } finally {
            repo.close()
        }
    }

    // 0.2.52：通知入口——点后台新消息通知进来时，登录就绪后直接打开那个对话
    // （以前点通知只回聊天列表，还得自己翻找；777000 登录确认就靠这一步直达）。
    val pendingOpenChat by app.pendingOpenChat.collectAsState()
    LaunchedEffect(pendingOpenChat, authState) {
        val target = pendingOpenChat ?: return@LaunchedEffect
        if (authState !is AuthState.Ready) return@LaunchedEffect
        app.pendingOpenChat.value = null
        val (chatId, title) = target
        val top = backStack.lastOrNull()
        if (top is Screen.Chat && top.chatId == chatId) return@LaunchedEffect
        selectedTab = MainTab.Chats
        backStack.add(Screen.Chat(chatId, title))
    }

    // 0.2.53：后台收到的登录提示——回前台时直接在主页弹“是你本人吗”。
    // 只靠通知进 777000 对话是看不见提示的（0.2.52 实测教训）。
    val pendingLoginAlert by app.pendingLoginAlert.collectAsState()
    LaunchedEffect(pendingLoginAlert, authState) {
        val pending = pendingLoginAlert ?: return@LaunchedEffect
        if (authState !is AuthState.Ready) return@LaunchedEffect
        app.pendingLoginAlert.value = null
        loginAlert = pending
    }

    LaunchedEffect(authState) {
        if (authState !is AuthState.Ready) {
            backStack.clear()
            selectedTab = MainTab.Chats
        }
        when (authState) {
            is AuthState.Ready -> {
                loginOverride = null
                // 0.2.18：切到已登录账号即 Ready，登录页的账号列表自动关掉回主页。
                showLoginAccounts = false
            }
            is AuthState.WaitPhoneNumber -> loginOverride = null
            // 0.2.72：进等邮箱态 / 等邮箱验证码态时也清掉返回覆盖（派生屏
            // 就是邮箱屏；否则从邮箱验证码屏按返回到邮箱屏后，邮箱验证一通过、
            // 状态变等手机号验证码，覆盖还指着邮箱屏就错屏了）。
            is AuthState.WaitEmailAddress,
            is AuthState.WaitEmailCode -> loginOverride = null
            else -> {}
        }
    }

    LaunchedEffect(activeId) {
        backStack.clear()
        selectedTab = MainTab.Chats
        loginOverride = null
        // 0.2.18：切账号后登录页账号列表也关掉（新账号的屏由它的 authState 派生）。
        showLoginAccounts = false
    }

    BackHandler(enabled = backStack.isNotEmpty()) {
        backStack.removeLast()
    }
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && authState is AuthState.WaitCode,
    ) {
        loginOverride = Screen.LoginPhone
    }
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && authState is AuthState.WaitPassword,
    ) {
        loginOverride = Screen.LoginCode
    }
    // 0.2.72：邮箱验证码屏返回 → 邮箱地址屏；邮箱地址屏返回 → 手机号屏。
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && authState is AuthState.WaitEmailCode,
    ) {
        loginOverride = Screen.LoginEmail
    }
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && authState is AuthState.WaitEmailAddress,
    ) {
        loginOverride = Screen.LoginPhone
    }
    // 0.2.18：手机号屏的系统返回——有已登录账号可回时，回旧账号并删掉
    // 这个没登上的空账号（escapeFromLogin）；没有可回的账号（首登）
    // 不拦截，系统返回直接退出应用。之前这里没有拦截器，登录页是个死页。
    val canEscapeLogin = authState is AuthState.WaitPhoneNumber &&
        manager.canEscapeFromLogin()
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && canEscapeLogin,
    ) {
        manager.escapeFromLogin()
    }

    val onAddAccount: () -> Unit = {
        manager.addAccount()
        backStack.clear()
        loginOverride = null
        showLoginAccounts = false
    }

    if (client == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .appBackground()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val top = backStack.lastOrNull()
    // 登录屏不进返回栈，不应出现；兜底回到根路由。
    if (top != null && top !is Screen.Chat && top !is Screen.Settings &&
        top !is Screen.Accounts && top !is Screen.AiAssistant
    ) {
        backStack.clear()
    }
    // 0.2.5：页面切换走 AnimatedContent——动画开关开着时淡入+右滑进场，
    // 关掉（或省电模式开着、平滑过渡关着）时瞬时切换，一眼能看出区别。
    // 0.2.15：主页（聊天列表）不带动画——进出聊天直接切换，不要转场动画。
    // 0.2.14 的淡入+右滑在从聊天返回列表时两屏重叠发花、随即闪退回桌面，
    // 转场是最大嫌疑；用户也明确主页不该有动画。其他页（设置等）仍按开关走动画。
    val animationsOn by settings.animationsEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val smoothTransitions by settings.smoothTransitions.collectAsState()
    // 0.2.8：平滑过渡开关也参与（动画开 + 省电没生效 + 平滑过渡开才有转场）。
    val animEnabled = animationsOn && !powerSaver && smoothTransitions
    val screenTarget = when {
        top is Screen.Chat -> ScreenTarget("chat", chatId = top.chatId, title = top.title, inviteLink = top.inviteLink, createsJoinRequest = top.createsJoinRequest)
        top is Screen.Settings -> ScreenTarget("settings", settingsSubPage = top.initialSubPage)
        top is Screen.Accounts -> ScreenTarget("accounts")
        top is Screen.AiAssistant -> ScreenTarget("ai", aiPrompt = top.initialPrompt)
        // 0.2.18：登录页打开的账号列表（未登录也能进，任选一个已登录账号
        // 切回去，或添加新账号；不进 backStack，见 showLoginAccounts 注释）。
        showLoginAccounts && authState !is AuthState.Ready -> ScreenTarget("loginAccounts")
        // 0.2.7：待分享内容（未指定目标聊天）——登录就绪且没有页面压在上面时弹出选择页。
        pendingShare != null && authState is AuthState.Ready -> ScreenTarget("share")
        authState is AuthState.Ready -> ScreenTarget("tab", tab = selectedTab)
        else -> {
            val loginScreen = loginOverride ?: when (authState) {
                is AuthState.WaitCode -> Screen.LoginCode
                is AuthState.WaitPassword -> Screen.LoginPassword
                // 0.2.72：服务器要求验证登录邮箱时进邮箱屏（输完手机号后
                // 由服务器决定，不是手机号屏的平行入口）。
                is AuthState.WaitEmailAddress -> Screen.LoginEmail
                is AuthState.WaitEmailCode -> Screen.LoginEmailCode
                else -> Screen.LoginPhone
            }
            ScreenTarget(
                "login",
                loginKind = when (loginScreen) {
                    is Screen.LoginPhone -> "phone"
                    is Screen.LoginCode -> "code"
                    is Screen.LoginEmail -> "email"
                    is Screen.LoginEmailCode -> "emailCode"
                    else -> "password"
                },
            )
        }
    }
    AnimatedContent(
        targetState = screenTarget,
        transitionSpec = {
            // 0.2.15：只要一边是主页（tab，聊天列表）或聊天（chat），就直接切换、
            // 不要转场动画（两屏同时合成 + 聊天销毁撞上列表刷新，是闪退最大嫌疑）。
            if (initialState.kind == "chat" || initialState.kind == "tab" ||
                targetState.kind == "chat" || targetState.kind == "tab"
            ) {
                EnterTransition.None togetherWith ExitTransition.None
            } else if (animEnabled) {
                (fadeIn(animationSpec = tween(220)) +
                    slideInHorizontally(animationSpec = tween(220)) { it / 5 }) togetherWith
                    (fadeOut(animationSpec = tween(220)) +
                        slideOutHorizontally(animationSpec = tween(220)) { -it / 5 })
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
        label = "screen",
    ) { target ->
        when (target.kind) {
            "chat" -> ChatScreen(
                chatId = target.chatId,
                title = target.title,
                client = client,
                // 0.2.69：同群换号发言——输入框旁选号要 manager（各号 Client/账号列表）。
                manager = manager,
                settings = settings,
                translator = translator,
                onBack = { backStack.removeLast() },
                inviteLink = target.inviteLink,
                createsJoinRequest = target.createsJoinRequest,
                // 0.2.42：申请页验证横条——点开守卫机器人私聊，压栈进该对话。
                onOpenChat = { id, t -> backStack.add(Screen.Chat(id, t)) },
            )
            "settings" -> SettingsScreen(
                manager = manager,
                settings = settings,
                translator = translator,
                onBack = { backStack.removeLast() },
                onOpenAccounts = { backStack.add(Screen.Accounts) },
                onAddAccount = onAddAccount,
                initialSubPage = target.settingsSubPage,
                // 0.2.8：登出——AccountPage 已先调 LogOut() 断服务端会话，
                // 这里清本地账号数据并回登录页（删光账号时 manager 自动建空账号）。
                onLogout = {
                    activeId?.let { manager.removeAccount(it) }
                    backStack.clear()
                    selectedTab = MainTab.Chats
                },
            )
            "accounts" -> AccountsScreen(
                manager = manager,
                settings = settings,
                onBack = { backStack.removeLast() },
                onAddAccount = onAddAccount,
            )
            // 0.2.40：AI 助手——没 Key 时“去设置”直接进设置 → AI 页。
            "ai" -> AiAssistantScreen(
                client = client,
                settings = settings,
                onBack = { backStack.removeLast() },
                onOpenAiSettings = { backStack.add(Screen.Settings(SettingsSubPage.Ai)) },
                initialPrompt = target.aiPrompt,
            )
            // 0.2.18：登录页的账号列表——点一行切账号（onBack 关掉本页，
            // 新账号的屏由它的 authState 派生：已登录回主页，未登录进登录页）。
            "loginAccounts" -> AccountsScreen(
                manager = manager,
                settings = settings,
                onBack = { showLoginAccounts = false },
                onAddAccount = onAddAccount,
            )
            // 0.2.7：分享目标选择页（别的应用分享文字/图片进来、未指定目标聊天时）。
            "share" -> {
                val share = pendingShare
                if (share != null) {
                    ShareTargetScreen(
                        chats = navChats,
                        repository = navRepository,
                        settings = settings,
                        pendingShare = share,
                        onPick = { chatId ->
                            shareScope.launch {
                                sendPendingShare(chatId)
                                Toast.makeText(appContext, "已分享", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onCancel = { app.pendingShare.value = null },
                    )
                }
            }
            "tab" -> {
            // 根路由：底部导航四 tab；Chat / Accounts 压进 backStack、盖在 tab 之上。
            // Scaffold 的 bottomBar 留出浮动胶囊条的空间，内容不会被胶囊盖住。
            Scaffold(
                modifier = Modifier.fillMaxSize().appBackground(),
                containerColor = Color.Transparent,
                bottomBar = {
                    FloatingNavBar(
                        selectedTab = target.tab,
                        unreadCount = totalUnread,
                        showBadge = showUnreadBadge,
                        text = text,
                        onSelect = { selectedTab = it },
                        // 0.2.56：底栏变玻璃（LiquidGlassBox：Haze 模糊 + AGSL 折射
                        // + 边缘高光；背景层是下面的 Box）。诚实说明：底栏是固定头尾，
                        // 内容不会从它下面滑过（Scaffold 的 padding 把内容顶在栏上），
                        // Haze 在这里几乎看不出动；玻璃感主要靠 tint 与高光。真正
                        // “内容从底栏下模糊滑过”要把内容改成 edge-to-edge（下一版）。
                        hazeState = navHazeState,
                        liquidGlass = liquidGlass,
                        powerSaver = powerSaver,
                    )
                },
            ) { padding ->
                // 0.2.56：底栏的 Haze 背景层——内容从这里滑过时，底栏玻璃里能
                // 看到模糊的内容。开关关着时 haze 不画东西。
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding).then(
                        if (liquidGlass) Modifier.haze(navHazeState) else Modifier,
                    ),
                ) {
                    when (target.tab) {
                        MainTab.Chats -> ChatListScreen(
                            client = client,
                            manager = manager,
                            settings = settings,
                            // 0.2.67：统一收件箱——别的号的对话：先切号，等新号
                            // Ready 后再进对话（pendingCrossAccountChat 的
                            // effect 负责压栈）；本号的直接进。
                            onOpenChat = { chat ->
                                val ownerId = chat.accountId
                                if (ownerId.isBlank() || ownerId == activeId) {
                                    selectedTab = MainTab.Chats
                                    backStack.add(Screen.Chat(chat.id, chat.title))
                                } else {
                                    pendingCrossAccountChat = chat
                                    manager.switchAccount(ownerId)
                                }
                            },
                            // 0.2.53：搜索框解析出的 t.me 链接——带邀请链接进对话页，
                            // 非成员时底部显示加入栏（邀请链接走 JoinChatByInviteLink）。
                            onOpenInviteLink = { chatId, title, inviteLink, createsJoinRequest ->
                                selectedTab = MainTab.Chats
                                backStack.add(
                                    Screen.Chat(
                                        chatId,
                                        title,
                                        inviteLink = inviteLink,
                                        createsJoinRequest = createsJoinRequest,
                                    ),
                                )
                            },
                            // 0.2.11：⋮ 菜单——切换账号进账号管理页。
                            onOpenAccounts = { backStack.add(Screen.Accounts) },
                            // 0.2.40：顶栏 AI 图标 / + 号菜单“AI 助手”都进同一个 AI 对话。
                            onOpenAiAssistant = { backStack.add(Screen.AiAssistant()) },
                            // 0.2.40：搜索框“问 AI”——带问题进 AI 对话，进页就发。
                            onAskAi = { prompt -> backStack.add(Screen.AiAssistant(prompt)) },
                        )
                        // 0.2.77：底部导航第二项由“联系人”换成“智能体”（用户定：
                        // 同一位置、同一排版，图标换星光、文字改“智能体”；
                        // 联系人入口不要了，ContactsScreen 文件留着备用）。
                        MainTab.Agent -> AgentScreen(
                            manager = manager,
                            settings = settings,
                            onBack = { selectedTab = MainTab.Chats },
                            onOpenAiSettings = {
                                backStack.add(Screen.Settings(SettingsSubPage.Ai))
                            },
                        )
                        MainTab.Settings -> SettingsScreen(
                            manager = manager,
                            settings = settings,
                            translator = translator,
                            onBack = { selectedTab = MainTab.Chats },
                            onOpenAccounts = { backStack.add(Screen.Accounts) },
                            onAddAccount = onAddAccount,
                            onLogout = {
                                activeId?.let { manager.removeAccount(it) }
                                backStack.clear()
                                selectedTab = MainTab.Chats
                            },
                        )
                        MainTab.Profile -> ProfileScreen(
                            manager = manager,
                            settings = settings,
                            // 0.2.8：编辑信息直进设置 → 账号页；设置进设置 tab。
                            onOpenAccountEdit = {
                                backStack.add(Screen.Settings(SettingsSubPage.Account))
                            },
                            onOpenSettings = { selectedTab = MainTab.Settings },
                        )
                    }
                }
            }
        }
            "login" -> when (target.loginKind) {
                "code" -> LoginCodeScreen(
                    client = client,
                    settings = settings,
                    onBack = { loginOverride = Screen.LoginPhone },
                )
                "password" -> LoginPasswordScreen(
                    client = client,
                    settings = settings,
                    onBack = { loginOverride = Screen.LoginCode },
                )
                // 0.2.72：邮箱登录验证两屏。邮箱地址屏返回回手机号屏
                // （重发手机号后服务器会再次要求验证邮箱）；邮箱验证码屏
                // 返回回邮箱地址屏（可改邮箱重发）。
                "email" -> LoginEmailScreen(
                    client = client,
                    settings = settings,
                    onEmailSent = { loginOverride = null },
                    onBack = { loginOverride = Screen.LoginPhone },
                )
                "emailCode" -> LoginEmailCodeScreen(
                    client = client,
                    settings = settings,
                    onBack = { loginOverride = Screen.LoginEmail },
                )
                else -> LoginPhoneScreen(
                    client = client,
                    settings = settings,
                    onPhoneSent = { loginOverride = null },
                    // 0.2.18：登录页回退——有已登录账号可回才给返回键（回旧账号，
                    // 删掉这个没登上的空账号）；有其他账号才给“切换账号”入口。
                    onCancel = if (canEscapeLogin) {
                        { manager.escapeFromLogin() }
                    } else {
                        null
                    },
                    onSwitchAccounts = if (accounts.any { it.id != activeId }) {
                        { showLoginAccounts = true }
                    } else {
                        null
                    },
                )
            }
            else -> {
                Text(
                    text = "正在启动…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    // 0.2.52 / 0.2.53：777000 登录提示弹窗——别的设备登录时像官方一样，
    // 直接在主页（当前屏之上）弹“是你本人吗”，不用先进 777000 对话。
    // 带按钮的点“去确认”进对话点 Confirm / Decline，“稍后”只关掉弹窗，
    // 消息还在对话里，随时能去确认；纯文字 New login 的点[是我本人]关掉、
    // [不是我]终止刚登录的会话（找不到就进设置 > 设备手动终止）。
    val alert = loginAlert
    if (alert != null && alert.kind == LoginAlertKind.NewLoginText) {
        AlertDialog(
            onDismissRequest = { loginAlert = null },
            // 0.2.56：开玻璃时弹窗半透明底 + 窗口背后模糊（DialogBlurBehindEffect，
            // API 31+ 才有，低版本什么都不做）；关着时容器色与 M3 默认一致。
            containerColor = if (liquidGlass) {
                glassDialogContainerColor(isDark)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            title = {
                if (liquidGlass) DialogBlurBehindEffect()
                Text("新设备登录")
            },
            text = {
                Text(
                    buildString {
                        if (alert.deviceInfo.isNotBlank()) append("设备：${alert.deviceInfo}\n")
                        if (alert.locationInfo.isNotBlank()) append("地点：${alert.locationInfo}\n")
                        if (alert.deviceInfo.isNotBlank() || alert.locationInfo.isNotBlank()) {
                            append("\n")
                        }
                        append("你的 Telegram 账号正在新设备上登录，是你本人吗？")
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { loginAlert = null }) { Text("是我本人") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        loginAlert = null
                        handleNotMeLogin(alert)
                    },
                ) { Text("不是我") }
            },
        )
    } else if (alert != null) {
        AlertDialog(
            onDismissRequest = { loginAlert = null },
            // 0.2.56：开玻璃时弹窗半透明底 + 窗口背后模糊；关着时与 M3 默认一致。
            containerColor = if (liquidGlass) {
                glassDialogContainerColor(isDark)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            title = {
                if (liquidGlass) DialogBlurBehindEffect()
                Text("新设备登录")
            },
            text = { Text("你的 Telegram 账号正在新设备上登录，是你本人吗？请去确认或拒绝。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        loginAlert = null
                        val top = backStack.lastOrNull()
                        if (top is Screen.Chat && top.chatId == alert.chatId) return@TextButton
                        selectedTab = MainTab.Chats
                        backStack.add(Screen.Chat(alert.chatId, alert.title))
                    },
                ) { Text("去确认") }
            },
            dismissButton = {
                TextButton(onClick = { loginAlert = null }) { Text("稍后") }
            },
        )
    }

    // 0.2.55：邀请链接加入确认——非成员点 t.me/+xxx 链接时 CheckChatInviteLink
    // 回 chatId=0（加入前拿不到），进不了对话页；先弹框给预览（标题 + N 位成员），
    // 点加入/申请加入走 JoinChatByInviteLink，成功再进对话；申请/被拒/机器人验证
    // 都给 Toast/跳机器人私聊，不静默。
    val pendingJoin = pendingInviteJoin
    if (pendingJoin != null) {
        AlertDialog(
            onDismissRequest = { if (!pendingInviteJoining) pendingInviteJoin = null },
            // 0.2.56：开玻璃时弹窗半透明底 + 窗口背后模糊；关着时与 M3 默认一致。
            containerColor = if (liquidGlass) {
                glassDialogContainerColor(isDark)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            title = {
                if (liquidGlass) DialogBlurBehindEffect()
                Text(pendingJoin.title)
            },
            text = {
                Text(
                    buildString {
                        if (pendingJoin.memberCount > 0) append("${pendingJoin.memberCount} 位成员")
                        if (pendingJoin.createsJoinRequest) {
                            if (isNotEmpty()) append("\n")
                            append("加入需要管理员批准")
                        }
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pendingInviteJoining) return@TextButton
                        val currentClient = client ?: return@TextButton
                        pendingInviteJoining = true
                        inviteJoinScope.launch {
                            val repo = ChatRepository(currentClient)
                            try {
                                when (val outcome = repo.joinChatByInviteLink(pendingJoin.link)) {
                                    is ChatRepository.JoinOutcome.Done -> when (val r = outcome.result) {
                                        is TdApi.ChatJoinResultSuccess -> {
                                            pendingInviteJoin = null
                                            Toast.makeText(appContext, text.joinSuccess, Toast.LENGTH_SHORT).show()
                                            selectedTab = MainTab.Chats
                                            backStack.add(
                                                Screen.Chat(
                                                    r.chatId,
                                                    pendingJoin.title,
                                                    inviteLink = pendingJoin.link,
                                                    createsJoinRequest = pendingJoin.createsJoinRequest,
                                                ),
                                            )
                                        }
                                        is TdApi.ChatJoinResultRequestSent -> {
                                            pendingInviteJoin = null
                                            Toast.makeText(appContext, text.joinRequestSent, Toast.LENGTH_SHORT).show()
                                        }
                                        is TdApi.ChatJoinResultDeclined -> {
                                            pendingInviteJoin = null
                                            Toast.makeText(appContext, text.joinDeclined, Toast.LENGTH_SHORT).show()
                                        }
                                        is TdApi.ChatJoinResultGuardBotApprovalRequired -> {
                                            pendingInviteJoin = null
                                            val bot = repo.openGuardBotChat(r.botUserId)
                                            if (bot != null) {
                                                selectedTab = MainTab.Chats
                                                backStack.add(Screen.Chat(bot.chatId, bot.title))
                                            } else {
                                                Toast.makeText(appContext, text.guardBotOpenFailed, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                    is ChatRepository.JoinOutcome.Failed -> {
                                        pendingInviteJoin = null
                                        Toast.makeText(appContext, outcome.message, Toast.LENGTH_LONG).show()
                                    }
                                }
                            } finally {
                                repo.close()
                                pendingInviteJoining = false
                            }
                        }
                    },
                    enabled = !pendingInviteJoining,
                ) {
                    if (pendingInviteJoining) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            if (pendingJoin.createsJoinRequest) {
                                if (pendingJoin.isChannel) text.requestJoinChannel else text.requestJoinGroup
                            } else {
                                if (pendingJoin.isChannel) text.joinChannel else text.joinGroup
                            },
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!pendingInviteJoining) pendingInviteJoin = null },
                    enabled = !pendingInviteJoining,
                ) { Text(text.cancel) }
            },
        )
    }
}

/**
 * 浮动胶囊导航条（0.2.2，官方 Telegram 样式）：
 * 悬浮圆角胶囊（两侧 16dp、底部 12dp 留边距，28dp 大圆角，
 * surfaceContainerHigh 实底 + 8dp 阴影），四个 tab 均分；
 * 选中项是蓝色胶囊底（图标+文字整个包进蓝胶囊）+ 白色图标文字，
 * 未选中是灰色图标文字；聊天 tab 有未读角标。
 */
@Composable
private fun FloatingNavBar(
    selectedTab: MainTab,
    unreadCount: Int,
    showBadge: Boolean,
    text: com.chan.telepilot.ui.AppText,
    onSelect: (MainTab) -> Unit,
    // 0.2.56：底栏变玻璃——hazeState 是背景层（MainContent 的 Scaffold 内容
    // Box 上挂着），liquidGlass 关着时原样 Surface；省电模式开着时模糊降级
    // 成半透明底。hazeState 为 null 时也原样（防别的调用点没传）。
    hazeState: HazeState? = null,
    liquidGlass: Boolean = false,
    powerSaver: Boolean = false,
) {
    val barModifier = Modifier.fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
    val barShape = RoundedCornerShape(28.dp)
    val barContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (tab in MainTab.entries) {
                FloatingNavTab(
                    tab = tab,
                    selected = selectedTab == tab,
                    unreadCount = if (tab == MainTab.Chats) unreadCount else 0,
                    showBadge = showBadge,
                    text = text,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (liquidGlass && hazeState != null) {
        LiquidGlassBox(
            hazeState = hazeState,
            modifier = barModifier,
            enabled = true,
            blurEnabled = !powerSaver,
            shape = barShape,
        ) { barContent() }
    } else {
        Surface(
            modifier = barModifier,
            shape = barShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
        ) { barContent() }
    }
}

@Composable
private fun FloatingNavTab(
    tab: MainTab,
    selected: Boolean,
    unreadCount: Int,
    showBadge: Boolean,
    text: com.chan.telepilot.ui.AppText,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon: ImageVector
    val label: String
    when (tab) {
        MainTab.Chats -> {
            icon = Icons.Default.Chat
            label = text.chats
        }
        // 0.2.77：底部导航第二项是智能体（原联系人位置，星光图标 + “智能体”文字）。
        MainTab.Agent -> {
            icon = Icons.Default.AutoAwesome
            label = text.agentTitle
        }
        MainTab.Settings -> {
            icon = Icons.Default.Settings
            label = text.settings
        }
        MainTab.Profile -> {
            icon = Icons.Default.Person
            label = text.profile
        }
    }
    val contentColor = if (selected) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BadgedBox(
                badge = {
                    if (showBadge && unreadCount > 0) {
                        Badge(
                            // 未选中时蓝底白字；选中时白底蓝字（蓝胶囊上要看得清）。
                            containerColor = if (selected) {
                                Color.White
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White
                            },
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                // 0.2.6：导航角标数字 11sp→12sp。
                                style = HomeBadgeStyle,
                            )
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                // 0.2.6：底部导航文字 12sp→13sp。
                style = HomeNavLabelStyle,
                color = contentColor,
            )
        }
    }
}
