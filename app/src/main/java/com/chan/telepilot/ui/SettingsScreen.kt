package com.chan.telepilot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.chan.telepilot.ui.theme.SectionLabelStyle
import com.chan.telepilot.ui.theme.appBackground

/**
 * 设置页（0.2.2，官方 Telegram 样式菜单）。
 * 顶部是账号头（头像 + 名字 + 电话 + @用户名 + 简介，点进账号管理），
 * 下面是分组菜单，每行一个彩色圆角方块图标 + 标题 + 灰色副标题：
 * 聊天设置（壁纸、夜间模式、动画效果、自动翻译）、隐私与安全
 * （最后上线时间、登录设备、通行密钥）、通知、数据与存储、聊天文件夹、
 * 设备、省电、语言、关于。
 * 已有的功能接现成页面（账号/语言/主题/翻译开关/壁纸）；设备列表与
 * 缓存大小/清理是真功能（GetActiveSessions / GetStorageStatistics /
 * OptimizeStorage）；一时接不上的项（动画效果、最后上线时间、通行密钥、
 * 声音、通话、聊天文件夹、省电、英文）是“即将推出”占位页，
 * 不做点了没反应的假开关。
 * 子页面用本地 subPage 状态路由（返回键先关子页面，再走 onBack）。
 */
private sealed interface SettingsSubPage {
    data object Theme : SettingsSubPage
    data object Background : SettingsSubPage
    data object Translate : SettingsSubPage
    data object Devices : SettingsSubPage
    data object Notifications : SettingsSubPage
    data object Storage : SettingsSubPage
    data object Language : SettingsSubPage
    data class ComingSoon(val title: String, val description: String) : SettingsSubPage
}

@Composable
fun SettingsScreen(
    manager: TdLibManager,
    settings: SettingsStore,
    @Suppress("UNUSED_PARAMETER") translator: Translator,
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onAddAccount: () -> Unit,
) {
    var subPage by remember { mutableStateOf<SettingsSubPage?>(null) }
    BackHandler(enabled = subPage != null) { subPage = null }

    val client = manager.activeClient()
    val themeMode by settings.themeMode.collectAsState()
    val accounts by manager.accounts.collectAsState()
    val activeId by manager.activeAccountId.collectAsState()
    val account = accounts.firstOrNull { it.id == activeId } ?: accounts.firstOrNull()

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
            SettingsSubPage.Theme -> SettingsSubPageScaffold(
                title = "夜间模式",
                onBack = { subPage = null },
            ) { ThemeModeSettings(settings) }
            SettingsSubPage.Background -> SettingsSubPageScaffold(
                title = "壁纸",
                onBack = { subPage = null },
            ) { ChatBackgroundSettings(settings) }
            SettingsSubPage.Translate -> SettingsSubPageScaffold(
                title = "自动翻译",
                onBack = { subPage = null },
            ) { TranslateSettingsSection(settings) }
            SettingsSubPage.Devices -> DevicesPage(
                client = client,
                onBack = { subPage = null },
            )
            SettingsSubPage.Notifications -> NotificationsPage(
                settings = settings,
                onBack = { subPage = null },
            )
            SettingsSubPage.Storage -> StoragePage(
                client = client,
                onBack = { subPage = null },
            )
            SettingsSubPage.Language -> LanguagePage(
                onBack = { subPage = null },
            )
            is SettingsSubPage.ComingSoon -> ComingSoonPage(
                title = page.title,
                description = page.description,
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
    val themeModeLabel = when (themeMode) {
        "light" -> "浅色"
        "dark" -> "深色"
        else -> "跟随系统"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding(),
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
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "设置",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // 账号头：头像 + 名字 + 电话 + @用户名 + 简介，点进账号管理。
            Text(
                text = "账号",
                style = SectionLabelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAccounts)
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
                        contentDescription = "账号管理",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "聊天设置") {
                SettingsMenuRow(
                    title = "壁纸",
                    subtitle = "聊天背景",
                    icon = Icons.Default.Wallpaper,
                    iconBackground = Color(0xFF009688),
                    onClick = { subPage = SettingsSubPage.Background },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = "夜间模式",
                    subtitle = "深色 / 浅色 / 跟随系统",
                    icon = Icons.Default.DarkMode,
                    iconBackground = Color(0xFF5C6BC0),
                    onClick = { subPage = SettingsSubPage.Theme },
                    trailingText = themeModeLabel,
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = "动画效果",
                    subtitle = "界面动画效果",
                    icon = Icons.Default.Animation,
                    iconBackground = Color(0xFFFF9800),
                    onClick = {
                        subPage = SettingsSubPage.ComingSoon(
                            "动画效果",
                            "界面动画效果设置即将推出。",
                        )
                    },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = "自动翻译",
                    subtitle = "外语消息自动翻译",
                    icon = Icons.Default.Translate,
                    iconBackground = Color(0xFF4CAF50),
                    onClick = { subPage = SettingsSubPage.Translate },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "隐私与安全") {
                SettingsMenuRow(
                    title = "最后上线时间",
                    subtitle = "谁能看到你的上线时间",
                    icon = Icons.Default.AccessTime,
                    iconBackground = Color(0xFF4CAF50),
                    onClick = {
                        subPage = SettingsSubPage.ComingSoon(
                            "最后上线时间",
                            "上线时间隐私设置即将推出。",
                        )
                    },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = "登录设备",
                    subtitle = "查看已登录的设备",
                    icon = Icons.Default.Devices,
                    iconBackground = Color(0xFF5288C1),
                    onClick = { subPage = SettingsSubPage.Devices },
                )
                SettingsDivider()
                SettingsMenuRow(
                    title = "通行密钥",
                    subtitle = "免密登录",
                    icon = Icons.Default.Key,
                    iconBackground = Color(0xFF7048E8),
                    onClick = {
                        subPage = SettingsSubPage.ComingSoon(
                            "通行密钥",
                            "通行密钥（Passkey）即将推出，暂不支持免密登录。",
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "通知") {
                SettingsMenuRow(
                    title = "通知",
                    subtitle = "声音、通话、标记",
                    icon = Icons.Default.Notifications,
                    iconBackground = Color(0xFFE91E63),
                    onClick = { subPage = SettingsSubPage.Notifications },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "数据与存储") {
                SettingsMenuRow(
                    title = "数据与存储",
                    subtitle = "缓存、媒体自动下载",
                    icon = Icons.Default.Storage,
                    iconBackground = Color(0xFF5288C1),
                    onClick = { subPage = SettingsSubPage.Storage },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "聊天文件夹") {
                SettingsMenuRow(
                    title = "聊天文件夹",
                    subtitle = "将聊天分类到文件夹中",
                    icon = Icons.Default.Folder,
                    iconBackground = Color(0xFF7048E8),
                    onClick = {
                        subPage = SettingsSubPage.ComingSoon(
                            "聊天文件夹",
                            "将聊天分类到文件夹中，即将推出。",
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "设备") {
                SettingsMenuRow(
                    title = "设备",
                    subtitle = "管理已连接的设备",
                    icon = Icons.Default.Devices,
                    iconBackground = Color(0xFF5288C1),
                    onClick = { subPage = SettingsSubPage.Devices },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "省电") {
                SettingsMenuRow(
                    title = "省电",
                    subtitle = "低电量时降低功耗",
                    icon = Icons.Default.BatterySaver,
                    iconBackground = Color(0xFF4CAF50),
                    onClick = {
                        subPage = SettingsSubPage.ComingSoon(
                            "省电",
                            "低电量时降低功耗，即将推出。",
                        )
                    },
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "语言") {
                SettingsMenuRow(
                    title = "语言",
                    subtitle = "界面语言",
                    icon = Icons.Default.Language,
                    iconBackground = Color(0xFFF44336),
                    onClick = { subPage = SettingsSubPage.Language },
                    trailingText = "简体中文",
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "关于") {
                SettingsRow(
                    title = "版本",
                    trailing = {
                        Text(
                            text = "TelePilot 0.2.2",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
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
