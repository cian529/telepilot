package com.chan.telepilot.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.chan.telepilot.data.SettingsStore
import java.util.Locale

/**
 * 语言切换（0.2.5，真功能，不用 appcompat）。
 *
 * - 模式存 settings.language：system（跟随系统）/ zh（简体中文）/ en（English）。
 * - MainActivity / TelePilotApp 的 attachBaseContext 用传进来的 base Context
 *   读偏好并包一层 Locale（0.11.0 教训：attachBaseContext 里 applicationContext
 *   还是 null，别碰它）。
 * - 界面文案全是 Compose 里硬编码的中文，这里做一张中/英对照表
 *   [AppText]，覆盖设置页、底部导航、聊天列表、对话页 chrome、通用按钮；
 *   消息内容是用户原文，不动。
 * - Manifest 引用的字符串不能随语言变化（values-zh 设中文值会让 Release
 *   lintVital 报 ManifestResource 致命错），所以只做应用内对照表，
 *   不往 values-zh 里加会被 Manifest 引用的字符串（strings.xml 仍只有 app_name）。
 */
object LocaleHelper {
    /** 按模式包一层 Locale：system 不动（跟随系统），zh/en 强制指定语言。 */
    fun wrap(base: Context, mode: String): Context {
        val locale = when (mode) {
            "zh" -> Locale.SIMPLIFIED_CHINESE
            "en" -> Locale.ENGLISH
            else -> return base
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    /** 模式 → 界面实际用的语言码（system 时系统中文用 zh，其余用 en）。 */
    fun effectiveLangCode(mode: String): String = when (mode) {
        "zh" -> "zh"
        "en" -> "en"
        else -> if (Locale.getDefault().language.startsWith("zh")) "zh" else "en"
    }
}

/** 界面主要文案的中/英对照（消息内容是用户原文，不在这里翻）。 */
data class AppText(
    val settings: String,
    val chats: String,
    val contacts: String,
    val profile: String,
    val searchChats: String,
    val noChats: String,
    val noMatchingChats: String,
    val newMessage: String,
    val all: String,
    val groups: String,
    val bots: String,
    val channels: String,
    val strangers: String,
    val yesterday: String,
    val sendMessageHint: String,
    val send: String,
    val addCaption: String,
    val sending: String,
    val emoji: String,
    val attach: String,
    val voice: String,
    val pinnedMessage: String,
    val sendFailed: String,
    val account: String,
    val accountSubtitle: String,
    val chatSettings: String,
    val chatSettingsSubtitle: String,
    val privacy: String,
    val privacySubtitle: String,
    val notifications: String,
    val notificationsSubtitle: String,
    val storage: String,
    val storageSubtitle: String,
    val folders: String,
    val foldersSubtitle: String,
    val devices: String,
    val devicesSubtitle: String,
    val powerSaver: String,
    val powerSaverSubtitle: String,
    val language: String,
    val languageSubtitle: String,
    val about: String,
    val aboutSubtitle: String,
    val cancel: String,
    val save: String,
    val delete: String,
    val back: String,
    // 0.2.11：主页右上角 ⋮ 菜单（日间模式/联系人/通话/新建群组/我的收藏/切换账号）+ 新建群组。
    val dayMode: String,
    val nightMode: String,
    val calls: String,
    val newGroup: String,
    val savedMessages: String,
    val switchAccount: String,
    val comingSoon: String,
    val groupNameHint: String,
    val selectMembers: String,
    val noMembersSelected: String,
    val groupNameEmpty: String,
    val groupCreated: String,
    val groupCreateFailed: String,
    val openSavedFailed: String,
    val addAccount: String,
    // 0.2.39：新建频道 + 新联系人。
    val newChannel: String,
    val channelNameHint: String,
    val channelDescriptionHint: String,
    val channelNameEmpty: String,
    val channelCreated: String,
    val channelCreateFailed: String,
    val newContact: String,
    val contactNameHint: String,
    val contactPhoneHint: String,
    val contactNameEmpty: String,
    val contactPhoneEmpty: String,
    val contactPhoneInvalid: String,
    val contactAdded: String,
    val contactAddFailed: String,
)

private val ZH = AppText(
    settings = "设置",
    chats = "聊天",
    contacts = "联系人",
    profile = "个人资料",
    searchChats = "搜索聊天",
    noChats = "暂无对话",
    noMatchingChats = "没有匹配的对话",
    newMessage = "新建消息",
    all = "所有",
    groups = "群组",
    bots = "机器人",
    channels = "频道",
    strangers = "陌生人",
    yesterday = "昨天",
    sendMessageHint = "发消息…",
    send = "发送",
    addCaption = "添加说明…",
    sending = "发送中…",
    emoji = "表情",
    attach = "附件",
    voice = "语音",
    pinnedMessage = "置顶消息",
    sendFailed = "发送失败",
    account = "账号",
    accountSubtitle = "电话、用户名与简介",
    chatSettings = "聊天设置",
    chatSettingsSubtitle = "壁纸、夜间模式与动画效果",
    privacy = "隐私与安全",
    privacySubtitle = "最后上线时间、登录设备、通行密钥",
    notifications = "通知",
    notificationsSubtitle = "消息、群组与频道提醒",
    storage = "数据与存储",
    storageSubtitle = "用量、缓存与自动下载",
    folders = "聊天文件夹",
    foldersSubtitle = "整理你的聊天列表",
    devices = "设备",
    devicesSubtitle = "当前登录的设备",
    powerSaver = "省电",
    powerSaverSubtitle = "降低耗电与后台活动",
    language = "语言",
    languageSubtitle = "中文 / English",
    about = "关于",
    aboutSubtitle = "版本与开源信息",
    cancel = "取消",
    save = "保存",
    delete = "删除",
    back = "返回",
    dayMode = "日间模式",
    nightMode = "夜间模式",
    calls = "通话",
    newGroup = "新建群组",
    savedMessages = "我的收藏",
    switchAccount = "切换账号",
    comingSoon = "即将推出",
    groupNameHint = "群组名称",
    selectMembers = "选择成员",
    noMembersSelected = "请至少选择一位成员",
    groupNameEmpty = "请填写群组名称",
    groupCreated = "群组已创建",
    groupCreateFailed = "创建群组失败",
    openSavedFailed = "打开我的收藏失败",
    addAccount = "添加账号",
    newChannel = "新建频道",
    channelNameHint = "频道名称",
    channelDescriptionHint = "频道简介（可选）",
    channelNameEmpty = "请填写频道名称",
    channelCreated = "频道已创建",
    channelCreateFailed = "创建频道失败",
    newContact = "新联系人",
    contactNameHint = "姓名",
    contactPhoneHint = "手机号码",
    contactNameEmpty = "请填写姓名",
    contactPhoneEmpty = "请填写手机号码",
    contactPhoneInvalid = "手机号码格式不对",
    contactAdded = "联系人已添加",
    contactAddFailed = "添加联系人失败",
)

private val EN = AppText(
    settings = "Settings",
    chats = "Chats",
    contacts = "Contacts",
    profile = "Profile",
    searchChats = "Search chats",
    noChats = "No chats yet",
    noMatchingChats = "No matching chats",
    newMessage = "New message",
    all = "All",
    groups = "Groups",
    bots = "Bots",
    channels = "Channels",
    strangers = "Strangers",
    yesterday = "Yesterday",
    sendMessageHint = "Message…",
    send = "Send",
    addCaption = "Add a caption…",
    sending = "Sending…",
    emoji = "Emoji",
    attach = "Attach",
    voice = "Voice",
    pinnedMessage = "Pinned message",
    sendFailed = "Failed to send",
    account = "Account",
    accountSubtitle = "Phone, username and bio",
    chatSettings = "Chat Settings",
    chatSettingsSubtitle = "Wallpaper, night mode and animations",
    privacy = "Privacy and Security",
    privacySubtitle = "Last seen, devices, passkeys",
    notifications = "Notifications",
    notificationsSubtitle = "Message, group and channel alerts",
    storage = "Data and Storage",
    storageSubtitle = "Usage, cache and auto-download",
    folders = "Chat Folders",
    foldersSubtitle = "Organize your chat list",
    devices = "Devices",
    devicesSubtitle = "Devices signed in now",
    powerSaver = "Power Saving",
    powerSaverSubtitle = "Reduce battery and background activity",
    language = "Language",
    languageSubtitle = "中文 / English",
    about = "About",
    aboutSubtitle = "Version and open source info",
    cancel = "Cancel",
    save = "Save",
    delete = "Delete",
    back = "Back",
    dayMode = "Day mode",
    nightMode = "Night mode",
    calls = "Calls",
    newGroup = "New Group",
    savedMessages = "Saved Messages",
    switchAccount = "Switch Account",
    comingSoon = "Coming soon",
    groupNameHint = "Group name",
    selectMembers = "Choose members",
    noMembersSelected = "Choose at least one member",
    groupNameEmpty = "Enter a group name",
    groupCreated = "Group created",
    groupCreateFailed = "Failed to create group",
    openSavedFailed = "Couldn't open Saved Messages",
    addAccount = "Add account",
    newChannel = "New Channel",
    channelNameHint = "Channel name",
    channelDescriptionHint = "Channel description (optional)",
    channelNameEmpty = "Enter a channel name",
    channelCreated = "Channel created",
    channelCreateFailed = "Failed to create channel",
    newContact = "New Contact",
    contactNameHint = "Name",
    contactPhoneHint = "Phone number",
    contactNameEmpty = "Enter a name",
    contactPhoneEmpty = "Enter a phone number",
    contactPhoneInvalid = "Invalid phone number",
    contactAdded = "Contact added",
    contactAddFailed = "Failed to add contact",
)

/** 当前语言的对照表（跟随 settings.language，改了立刻生效）。 */
@Composable
fun rememberAppText(settings: SettingsStore): AppText {
    val mode by settings.language.collectAsState()
    return if (LocaleHelper.effectiveLangCode(mode) == "en") EN else ZH
}

/** 非 Compose 代码用的快照版对照表。 */
fun appTextSnapshot(settings: SettingsStore): AppText =
    if (LocaleHelper.effectiveLangCode(settings.language.value) == "en") EN else ZH
