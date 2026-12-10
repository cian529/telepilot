package com.chan.telepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.SectionLabelStyle
import com.chan.telepilot.ui.theme.appBackground
import com.chan.telepilot.ui.theme.liquidGlassCard
import dev.chrisbanes.haze.haze

/**
 * 设置页（0.2.5，官方 Telegram 样式 + 9 项全真功能）。
 * 扁平单列：顶部账号卡（头像 + 名字 + 电话 + @用户名 + 简介，点进账号页），
 * 下面 9 项各一行（彩色圆角方块图标 + 标题 + 灰色副标题），关于放底部：
 * 账号（蓝）、聊天设置（橙）、隐私与安全（绿）、通知（#E91E63 粉）、
 * 数据与存储（#5288C1 蓝）、聊天文件夹（#7048E8 紫）、设备（#5288C1 蓝）、
 * 省电（#4CAF50 绿）、语言（#F44336 红）、关于（灰蓝）。
 * 每项点进去都是真的功能页（账号可改名/用户名/简介、聊天设置含主题/壁纸/
 * 夜间模式/动画开关/自动翻译、隐私含最后上线时间/设备/通行密钥说明、
 * 通知含三范围真设置、数据与存储含缓存清理/自动下载、文件夹可建可删可加聊、
 * 设备可终止会话、省电真关三件事、语言真切换、关于真版本号）。
 * 只有确实无接口的子项才诚实标“即将推出”：通行密钥（TDLib 1.8.71 无接口）、
 * 通话提醒（通话功能本身未接入）。
 * 子页面用本地 subPage 状态路由（返回键先关子页面，再走 onBack）。
 * 0.2.8：SettingsSubPage 不再 private——MainActivity 要传 initialSubPage
 *（ProfileScreen“编辑信息”直接进账号页）。
 */
sealed interface SettingsSubPage {
    data object Account : SettingsSubPage
    data object ChatSettings : SettingsSubPage
    data object NameColor : SettingsSubPage
    data object Stickers : SettingsSubPage
    data object Privacy : SettingsSubPage
    data object TwoStep : SettingsSubPage
    data object Blocked : SettingsSubPage
    data object Devices : SettingsSubPage
    data object Notifications : SettingsSubPage
    data object Storage : SettingsSubPage
    data object Folders : SettingsSubPage
    data object PowerSaver : SettingsSubPage
    data object Language : SettingsSubPage
    data object About : SettingsSubPage
    data object Diagnostics : SettingsSubPage
    data object Proxy : SettingsSubPage
    data object Ai : SettingsSubPage
    // 0.2.75：下载管理 + 关键词过滤。
    data object Downloads : SettingsSubPage
    data object KeywordFilter : SettingsSubPage
}

@Composable
fun SettingsScreen(
    manager: TdLibManager,
    settings: SettingsStore,
    @Suppress("UNUSED_PARAMETER") translator: Translator,
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onAddAccount: () -> Unit,
    // 0.2.8：ProfileScreen“编辑信息”直接进账号页；onLogout 由 MainActivity
    // 接管（LogOut 后清本地账号 + 回登录页）。
    initialSubPage: SettingsSubPage? = null,
    onLogout: () -> Unit = {},
) {
    var subPage by remember { mutableStateOf(initialSubPage) }
    BackHandler(enabled = subPage != null) { subPage = null }

    val client = manager.activeClient()
    val accounts by manager.accounts.collectAsState()
    val activeId by manager.activeAccountId.collectAsState()
    val account = accounts.firstOrNull { it.id == activeId } ?: accounts.firstOrNull()
    val text = rememberAppText(settings)
    // 0.2.61：本页的玻璃状态（hooks，子页早退分支之前无条件调用）。
    val glass = rememberSettingsGlass(settings)

    // 账号头数据：loadMe 取名字/电话/@用户名/头像，GetUserFullInfo 取简介。
    val profileRepository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(profileRepository) { onDispose { profileRepository?.close() } }
    var me by remember { mutableStateOf<ContactItem?>(null) }
    var bio by remember { mutableStateOf("") }
    LaunchedEffect(profileRepository) {
        val loaded = profileRepository?.loadMe()
        me = loaded
        if (loaded != null) {
            bio = profileRepository?.loadUserBio(loaded.userId) ?: ""
        }
    }

    // 子页面（hooks 全部在上面无条件调用完，这里只按状态选子页面/菜单）。
    val page = subPage
    if (page != null) {
        when (page) {
            SettingsSubPage.Account -> AccountPage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
                onOpenAccounts = onOpenAccounts,
                onLogout = onLogout,
            )
            SettingsSubPage.ChatSettings -> ChatSettingsPage(
                settings = settings,
                client = client,
                onBack = { subPage = null },
                onOpenNameColor = { subPage = SettingsSubPage.NameColor },
                onOpenStickers = { subPage = SettingsSubPage.Stickers },
            )
            SettingsSubPage.NameColor -> NameColorPage(
                manager = manager,
                client = client,
                settings = settings,
                onBack = { subPage = SettingsSubPage.ChatSettings },
            )
            SettingsSubPage.Stickers -> StickerSetsPage(
                client = client,
                settings = settings,
                onBack = { subPage = SettingsSubPage.ChatSettings },
            )
            SettingsSubPage.Privacy -> PrivacyPage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
                onOpenDevices = { subPage = SettingsSubPage.Devices },
                onOpenTwoStep = { subPage = SettingsSubPage.TwoStep },
                onOpenBlocked = { subPage = SettingsSubPage.Blocked },
            )
            SettingsSubPage.TwoStep -> TwoStepVerificationPage(
                client = client,
                settings = settings,
                onBack = { subPage = SettingsSubPage.Privacy },
            )
            SettingsSubPage.Blocked -> BlockedUsersPage(
                client = client,
                settings = settings,
                onBack = { subPage = SettingsSubPage.Privacy },
            )
            SettingsSubPage.Devices -> DevicesPage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Notifications -> NotificationsPage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Storage -> StoragePage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
                onOpenProxy = { subPage = SettingsSubPage.Proxy },
            )
            // 0.2.75：下载管理 + 关键词过滤。
            SettingsSubPage.Downloads -> DownloadsPage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.KeywordFilter -> KeywordFilterPage(
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Proxy -> ProxyPage(
                client = client,
                settings = settings,
                onBack = { subPage = SettingsSubPage.Storage },
            )
            SettingsSubPage.Folders -> FoldersPage(
                client = client,
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.PowerSaver -> PowerSaverPage(
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Language -> LanguagePage(
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Ai -> AiSettingsPage(
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.About -> AboutPage(
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Diagnostics -> DiagnosticsPage(
                settings = settings,
                onBack = { subPage = null },
            )
        }
        return
    }

    val displayName = me?.name?.takeIf { it.isNotBlank() }
        ?: account?.displayName?.takeIf { it.isNotBlank() }
        ?: "未登录"
    val phone = me?.phone?.takeIf { it.isNotBlank() }
        ?: account?.phone?.takeIf { it.isNotBlank() }
        ?: ""
    val username = me?.username?.takeIf { it.isNotBlank() } ?: ""
    val avatarChat = me?.let {
        ChatItem(
            id = it.userId,
            title = it.name,
            lastMessageText = "",
            lastMessageTime = 0,
            unreadCount = 0,
            avatarFileId = it.avatarFileId,
            isChannel = false,
            type = if (it.isBot) ChatType.Bot else ChatType.Private,
            isContact = true,
        )
    }
    val languageMode by settings.language.collectAsState()
    val languageLabel = when (languageMode) {
        "zh" -> "简体中文"
        "en" -> "English"
        else -> "跟随系统"
    }

    // 0.2.61：主设置页也铺玻璃——顶栏变通宽玻璃带、滚动内容是模糊源、
    // 账号卡与两个 SettingsGroup（分组卡片自动变玻璃，见 SettingsGroup）。
    // 关着时：顶栏 LiquidGlassBox 只剩透明 Box、滚动列不挂 haze、账号卡
    // Surface 恢复原底色，全部与原来一模一样。
    CompositionLocalProvider(LocalSettingsGlass provides glass) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appBackground()
                .statusBarsPadding(),
        ) {
            LiquidGlassBox(
                hazeState = glass.hazeState,
                enabled = glass.enabled,
                blurEnabled = !glass.powerSaver,
                shape = RoundedCornerShape(0.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = text.back,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = text.settings,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .then(if (glass.enabled) Modifier.haze(glass.hazeState) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
            // 账号卡：头像 + 名字 + 电话 + @用户名 + 简介，点进账号页（可改资料）。
            Text(
                text = text.account,
                style = SectionLabelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            // 0.2.61：账号卡变玻璃——Surface 只留透明壳（关着时恢复原底色），
            // 玻璃层在里面；关着时 LiquidGlassBox 只剩透明 Box，布局与原来一样。
            // 0.2.62：LiquidGlassBox 改轻量玻璃卡片（liquidGlassCard，不走 hazeChild）——
            // Haze 1.1.0 禁止 hazeChild 落在同 HazeState 的 haze 源里面，0.2.61 的
            // 账号卡是滚动列 haze 源里的同 state hazeChild，点设置首帧就闪退；
            // 轻量卡片是聊天行同款配方，外观一致、永不触发那条 require。
            // 顶栏的真模糊不受影响（顶栏是滚动列的兄弟，采滚动内容做模糊源）。
            val accountCardContent: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { subPage = SettingsSubPage.Account }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    if (profileRepository != null && avatarChat != null) {
                        AvatarImage(
                            chat = avatarChat,
                            repository = profileRepository,
                            size = 64.dp,
                        )
                    } else {
                        AvatarImage(file = null, name = displayName, size = 64.dp)
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (phone.isNotBlank()) {
                            Text(
                                text = phone,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (username.isNotBlank()) {
                            Text(
                                text = "@$username",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (bio.isNotBlank()) {
                            Text(
                                text = bio,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = text.account,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    }
            }
            if (glass.enabled) {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .liquidGlassCard(
                            isDark = glass.isDark,
                            enabled = true,
                            shape = RoundedCornerShape(12.dp),
                        ),
                ) {
                    accountCardContent()
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    accountCardContent()
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            // 扁平单列 9 项（各一行，彩色圆角方块图标 + 标题 + 灰副标题）。
            SettingsGroup(title = text.settings) {
                SettingsMenuRow(
                    title = text.account,
                    subtitle = text.accountSubtitle,
                    icon = Icons.Default.Person,
                    iconBackground = Color(0xFF5288C1),
                    onClick = { subPage = SettingsSubPage.Account },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.chatSettings,
                    subtitle = text.chatSettingsSubtitle,
                    icon = Icons.Default.Chat,
                    iconBackground = Color(0xFFFF9800),
                    onClick = { subPage = SettingsSubPage.ChatSettings },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.privacy,
                    subtitle = text.privacySubtitle,
                    icon = Icons.Default.Lock,
                    iconBackground = Color(0xFF4CAF50),
                    onClick = { subPage = SettingsSubPage.Privacy },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.notifications,
                    subtitle = text.notificationsSubtitle,
                    icon = Icons.Default.Notifications,
                    iconBackground = Color(0xFFE91E63),
                    onClick = { subPage = SettingsSubPage.Notifications },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.storage,
                    subtitle = text.storageSubtitle,
                    icon = Icons.Default.Storage,
                    iconBackground = Color(0xFF5288C1),
                    onClick = { subPage = SettingsSubPage.Storage },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.folders,
                    subtitle = text.foldersSubtitle,
                    icon = Icons.Default.Folder,
                    iconBackground = Color(0xFF7048E8),
                    onClick = { subPage = SettingsSubPage.Folders },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.devices,
                    subtitle = text.devicesSubtitle,
                    icon = Icons.Default.Devices,
                    iconBackground = Color(0xFF5288C1),
                    onClick = { subPage = SettingsSubPage.Devices },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.powerSaver,
                    subtitle = text.powerSaverSubtitle,
                    icon = Icons.Default.BatterySaver,
                    iconBackground = Color(0xFF4CAF50),
                    onClick = { subPage = SettingsSubPage.PowerSaver },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.language,
                    subtitle = text.languageSubtitle,
                    icon = Icons.Default.Language,
                    iconBackground = Color(0xFFF44336),
                    onClick = { subPage = SettingsSubPage.Language },
                    trailingText = languageLabel,
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.aiAssistant,
                    subtitle = text.aiAssistantSubtitle,
                    icon = Icons.Default.AutoAwesome,
                    iconBackground = Color(0xFF9C27B0),
                    onClick = { subPage = SettingsSubPage.Ai },
                )
                SettingsDivider()
                // 0.2.75：下载管理（暂停/继续/取消/打开）+ 关键词过滤（折叠含词消息）。
                SettingsMenuRow(
                    title = text.downloadsTitle,
                    subtitle = text.downloadsSubtitle,
                    icon = Icons.Default.Storage,
                    iconBackground = Color(0xFF009688),
                    onClick = { subPage = SettingsSubPage.Downloads },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = text.keywordFilterTitle,
                    subtitle = text.keywordFilterSubtitle,
                    icon = Icons.Default.Chat,
                    iconBackground = Color(0xFF795548),
                    onClick = { subPage = SettingsSubPage.KeywordFilter },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = text.about) {
                SettingsMenuRow(
                    title = text.about,
                    subtitle = text.aboutSubtitle,
                    icon = Icons.Default.Info,
                    iconBackground = Color(0xFF607D8B),
                    onClick = { subPage = SettingsSubPage.About },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = "诊断日志",
                    subtitle = "闪退记录与隐私诊断，可复制/分享",
                    icon = Icons.Default.BugReport,
                    iconBackground = Color(0xFF795548),
                    onClick = { subPage = SettingsSubPage.Diagnostics },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "第三方 Telegram 客户端，全功能免费、无广告。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
        }
    }
}
