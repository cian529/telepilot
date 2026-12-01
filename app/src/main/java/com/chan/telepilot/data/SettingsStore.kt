package com.chan.telepilot.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v1 设置（SharedPreferences + StateFlow，供各模块读）。
 * 键名写死在这里，各模块不许自己另开偏好文件。
 *
 * - themeMode：system（跟随系统）| light（浅色）| dark（深色），默认 system。
 * - chatBackground：default（紫渐变）| green | blue | purple |
 *   builtin:plane|aurora|geo（0.2.7 内置图）| image:<content uri>，
 *   默认 default。聊天背景模块负责解释这个值。
 * - translateEnabled：翻译总开关，默认开。
 * - autoTranslate：自动翻译开关（0.2.2），默认开；开着时外语消息进聊天自动翻。
 * - translateTargetLang：翻译目标语言，默认 zh-CN。
 * - translateApiKey：用户自己的翻译 key，默认空（空时走免 key 免费端点）。
 * - adBlockEnabled：去广告开关，默认开（0.2.5 第二批不动它，去广告不做）。
 * - showUnreadBadge：显示未读角标（0.2.2，通知-标记），默认开；关了聊天列表、
 *   分类标签与底部导航的未读角标都不显示。
 * - animationsEnabled（0.2.5）：界面与消息动效总开关，默认开；省电模式开着时
 *   视为关（见 [animationsEffective]）。
 * - powerSaver（0.2.5）：省电模式，默认关；开着时动画视为关、自动下载全停、
 *   自动翻译不自动预取（只手动点才翻）。
 * - language（0.2.5）：system（跟随系统）| zh（简体中文）| en（English），默认 system。
 * - 通知本地偏好（0.2.5）：每个范围（private/group/channel）各 4 项——
 *   enabled（通知总开关，对应 TDLib muteFor）、sound（声音开关）、
 *   vibration（震动开关，只作用于本地通知渠道）、preview（预览开关，
 *   对应 TDLib showPreview）。soundIdBackup 存关声音前服务端的 soundId，
 *   再打开时恢复它（TDLib 的 soundId 没有“默认音”的公开取值，不猜 id）。
 * - 自动下载（0.2.5）：photo/video/file × wifi/cellular 共 6 项，默认
 *   photoWifi=true、photoCellular=true、videoWifi=true，其余 false。
 *   省电模式开着时全部视为关。
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("telepilot_settings", Context.MODE_PRIVATE)

    private fun stringFlow(key: String, default: String): MutableStateFlow<String> =
        MutableStateFlow(prefs.getString(key, default) ?: default)

    private fun booleanFlow(key: String, default: Boolean): MutableStateFlow<Boolean> =
        MutableStateFlow(prefs.getBoolean(key, default))

    private fun longFlow(key: String, default: Long): MutableStateFlow<Long> =
        MutableStateFlow(prefs.getLong(key, default))

    private fun intFlow(key: String, default: Int): MutableStateFlow<Int> =
        MutableStateFlow(prefs.getInt(key, default))

    private fun putString(key: String, value: String, flow: MutableStateFlow<String>) {
        prefs.edit().putString(key, value).apply()
        flow.value = value
    }

    private fun putBoolean(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        prefs.edit().putBoolean(key, value).apply()
        flow.value = value
    }

    private fun putLong(key: String, value: Long, flow: MutableStateFlow<Long>) {
        prefs.edit().putLong(key, value).apply()
        flow.value = value
    }

    private fun putInt(key: String, value: Int, flow: MutableStateFlow<Int>) {
        prefs.edit().putInt(key, value).apply()
        flow.value = value
    }

    private val _themeMode = stringFlow("theme_mode", "system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()
    fun setThemeMode(mode: String) = putString("theme_mode", mode, _themeMode)

    private val _chatBackground = stringFlow("chat_background", "default")
    val chatBackground: StateFlow<String> = _chatBackground.asStateFlow()
    fun setChatBackground(value: String) = putString("chat_background", value, _chatBackground)

    private val _translateEnabled = booleanFlow("translate_enabled", true)
    val translateEnabled: StateFlow<Boolean> = _translateEnabled.asStateFlow()
    fun setTranslateEnabled(value: Boolean) = putBoolean("translate_enabled", value, _translateEnabled)

    private val _autoTranslate = booleanFlow("auto_translate", true)
    val autoTranslate: StateFlow<Boolean> = _autoTranslate.asStateFlow()
    fun setAutoTranslate(value: Boolean) = putBoolean("auto_translate", value, _autoTranslate)

    private val _translateTargetLang = stringFlow("translate_target_lang", "zh-CN")
    val translateTargetLang: StateFlow<String> = _translateTargetLang.asStateFlow()
    fun setTranslateTargetLang(lang: String) = putString("translate_target_lang", lang, _translateTargetLang)

    private val _translateApiKey = stringFlow("translate_api_key", "")
    val translateApiKey: StateFlow<String> = _translateApiKey.asStateFlow()
    fun setTranslateApiKey(key: String) = putString("translate_api_key", key, _translateApiKey)

    private val _adBlockEnabled = booleanFlow("ad_block_enabled", true)
    val adBlockEnabled: StateFlow<Boolean> = _adBlockEnabled.asStateFlow()
    fun setAdBlockEnabled(value: Boolean) = putBoolean("ad_block_enabled", value, _adBlockEnabled)

    private val _showUnreadBadge = booleanFlow("show_unread_badge", true)
    val showUnreadBadge: StateFlow<Boolean> = _showUnreadBadge.asStateFlow()
    fun setShowUnreadBadge(value: Boolean) = putBoolean("show_unread_badge", value, _showUnreadBadge)

    // ---- 0.2.5 第二批：动画 / 省电 / 语言 ----

    private val _animationsEnabled = booleanFlow("animations_enabled", true)
    val animationsEnabled: StateFlow<Boolean> = _animationsEnabled.asStateFlow()
    fun setAnimationsEnabled(value: Boolean) = putBoolean("animations_enabled", value, _animationsEnabled)

    private val _powerSaver = booleanFlow("power_saver", false)
    val powerSaver: StateFlow<Boolean> = _powerSaver.asStateFlow()
    fun setPowerSaver(value: Boolean) = putBoolean("power_saver", value, _powerSaver)

    /** 动画实际是否生效（快照版，供非 Compose 代码用）：省电开着时一律视为关。 */
    fun animationsEffective(): Boolean = _animationsEnabled.value && !_powerSaver.value

    private val _language = stringFlow("language", "system")
    val language: StateFlow<String> = _language.asStateFlow()
    fun setLanguage(mode: String) = putString("language", mode, _language)

    // ---- 0.2.7 聊天设置 ----
    /** 主题强调色：blue（默认，Telegram 蓝 #5288C1）| green | purple | pink | orange。 */
    private val _accentColor = stringFlow("accent_color", "blue")
    val accentColor: StateFlow<String> = _accentColor.asStateFlow()
    fun setAccentColor(color: String) = putString("accent_color", color, _accentColor)

    /** 消息气泡圆角（dp，默认 16，可调 4~24，聊天设置滑条改，改了立刻生效）。 */
    private val _bubbleRadius = intFlow("bubble_radius", 16)
    val bubbleRadius: StateFlow<Int> = _bubbleRadius.asStateFlow()
    fun setBubbleRadius(radiusDp: Int) =
        putInt("bubble_radius", radiusDp.coerceIn(4, 24), _bubbleRadius)

    /** 聊天列表预览行数：2 或 3（默认 2，官方“预览聊天列表”同款切换）。 */
    private val _chatListPreviewLines = intFlow("chat_list_preview_lines", 2)
    val chatListPreviewLines: StateFlow<Int> = _chatListPreviewLines.asStateFlow()
    fun setChatListPreviewLines(lines: Int) =
        putInt("chat_list_preview_lines", if (lines == 3) 3 else 2, _chatListPreviewLines)

    /** 应用图标：default（当前纸飞机）| alt1 | alt2（activity-alias 切换）。 */
    private val _appIcon = stringFlow("app_icon", "default")
    val appIcon: StateFlow<String> = _appIcon.asStateFlow()
    fun setAppIcon(icon: String) = putString("app_icon", icon, _appIcon)

    /** 应用内浏览器：开着链接在应用内（Custom Tab）打开，关了走系统浏览器。默认开。 */
    private val _inAppBrowser = booleanFlow("in_app_browser", true)
    val inAppBrowser: StateFlow<Boolean> = _inAppBrowser.asStateFlow()
    fun setInAppBrowser(enabled: Boolean) = putBoolean("in_app_browser", enabled, _inAppBrowser)

    /** 回车键发送消息：开着输入框按回车直接发，关着回车换行。默认关（沿用现习惯）。 */
    private val _sendOnEnter = booleanFlow("send_on_enter", false)
    val sendOnEnter: StateFlow<Boolean> = _sendOnEnter.asStateFlow()
    fun setSendOnEnter(enabled: Boolean) = putBoolean("send_on_enter", enabled, _sendOnEnter)

    /** 直接分享：开着把最近对话发到系统分享菜单（长效快捷方式），关了撤掉。默认开。 */
    private val _directShare = booleanFlow("direct_share", true)
    val directShare: StateFlow<Boolean> = _directShare.asStateFlow()
    fun setDirectShare(enabled: Boolean) = putBoolean("direct_share", enabled, _directShare)

    // ---- 0.2.5 第二批：通知本地偏好（private / group / channel 各 4 项） ----

    private fun notifKey(scope: String, field: String) = "notif_${scope}_$field"

    private val notifEnabledFlows = mapOf(
        "private" to booleanFlow(notifKey("private", "enabled"), true),
        "group" to booleanFlow(notifKey("group", "enabled"), true),
        "channel" to booleanFlow(notifKey("channel", "enabled"), true),
    )
    private val notifSoundFlows = mapOf(
        "private" to booleanFlow(notifKey("private", "sound"), true),
        "group" to booleanFlow(notifKey("group", "sound"), true),
        "channel" to booleanFlow(notifKey("channel", "sound"), true),
    )
    private val notifVibrationFlows = mapOf(
        "private" to booleanFlow(notifKey("private", "vibration"), true),
        "group" to booleanFlow(notifKey("group", "vibration"), true),
        "channel" to booleanFlow(notifKey("channel", "vibration"), true),
    )
    private val notifPreviewFlows = mapOf(
        "private" to booleanFlow(notifKey("private", "preview"), true),
        "group" to booleanFlow(notifKey("group", "preview"), true),
        "channel" to booleanFlow(notifKey("channel", "preview"), true),
    )
    private val notifSoundIdBackupFlows = mapOf(
        "private" to longFlow(notifKey("private", "sound_id_backup"), 0L),
        "group" to longFlow(notifKey("group", "sound_id_backup"), 0L),
        "channel" to longFlow(notifKey("channel", "sound_id_backup"), 0L),
    )

    fun notifEnabled(scope: String): StateFlow<Boolean> =
        notifEnabledFlows[scope] ?: notifEnabledFlows.getValue("private")

    fun notifSound(scope: String): StateFlow<Boolean> =
        notifSoundFlows[scope] ?: notifSoundFlows.getValue("private")

    fun notifVibration(scope: String): StateFlow<Boolean> =
        notifVibrationFlows[scope] ?: notifVibrationFlows.getValue("private")

    fun notifPreview(scope: String): StateFlow<Boolean> =
        notifPreviewFlows[scope] ?: notifPreviewFlows.getValue("private")

    fun setNotifEnabled(scope: String, value: Boolean) {
        val flow = notifEnabledFlows[scope] ?: return
        putBoolean(notifKey(scope, "enabled"), value, flow)
    }

    fun setNotifSound(scope: String, value: Boolean) {
        val flow = notifSoundFlows[scope] ?: return
        putBoolean(notifKey(scope, "sound"), value, flow)
    }

    fun setNotifVibration(scope: String, value: Boolean) {
        val flow = notifVibrationFlows[scope] ?: return
        putBoolean(notifKey(scope, "vibration"), value, flow)
    }

    fun setNotifPreview(scope: String, value: Boolean) {
        val flow = notifPreviewFlows[scope] ?: return
        putBoolean(notifKey(scope, "preview"), value, flow)
    }

    /** 关声音前服务端 soundId 的备份（快照，供通知页恢复用）。 */
    fun notifSoundIdBackup(scope: String): Long =
        notifSoundIdBackupFlows[scope]?.value ?: 0L

    fun setNotifSoundIdBackup(scope: String, soundId: Long) {
        val flow = notifSoundIdBackupFlows[scope] ?: return
        putLong(notifKey(scope, "sound_id_backup"), soundId, flow)
    }

    /** 后台新消息要不要弹通知（快照版，供 MainActivity 的后台通知收集器用）。 */
    fun isNotifEnabled(scope: String): Boolean =
        notifEnabledFlows[scope]?.value ?: true

    fun isNotifPreview(scope: String): Boolean =
        notifPreviewFlows[scope]?.value ?: true

    // ---- 0.2.5 第二批：自动下载（photo / video / file × wifi / cellular） ----

    private val _autoDownloadPhotoWifi = booleanFlow("autodl_photo_wifi", true)
    val autoDownloadPhotoWifi: StateFlow<Boolean> = _autoDownloadPhotoWifi.asStateFlow()
    fun setAutoDownloadPhotoWifi(value: Boolean) =
        putBoolean("autodl_photo_wifi", value, _autoDownloadPhotoWifi)

    private val _autoDownloadPhotoCellular = booleanFlow("autodl_photo_cellular", true)
    val autoDownloadPhotoCellular: StateFlow<Boolean> = _autoDownloadPhotoCellular.asStateFlow()
    fun setAutoDownloadPhotoCellular(value: Boolean) =
        putBoolean("autodl_photo_cellular", value, _autoDownloadPhotoCellular)

    private val _autoDownloadVideoWifi = booleanFlow("autodl_video_wifi", true)
    val autoDownloadVideoWifi: StateFlow<Boolean> = _autoDownloadVideoWifi.asStateFlow()
    fun setAutoDownloadVideoWifi(value: Boolean) =
        putBoolean("autodl_video_wifi", value, _autoDownloadVideoWifi)

    private val _autoDownloadVideoCellular = booleanFlow("autodl_video_cellular", false)
    val autoDownloadVideoCellular: StateFlow<Boolean> = _autoDownloadVideoCellular.asStateFlow()
    fun setAutoDownloadVideoCellular(value: Boolean) =
        putBoolean("autodl_video_cellular", value, _autoDownloadVideoCellular)

    private val _autoDownloadFileWifi = booleanFlow("autodl_file_wifi", false)
    val autoDownloadFileWifi: StateFlow<Boolean> = _autoDownloadFileWifi.asStateFlow()
    fun setAutoDownloadFileWifi(value: Boolean) =
        putBoolean("autodl_file_wifi", value, _autoDownloadFileWifi)

    private val _autoDownloadFileCellular = booleanFlow("autodl_file_cellular", false)
    val autoDownloadFileCellular: StateFlow<Boolean> = _autoDownloadFileCellular.asStateFlow()
    fun setAutoDownloadFileCellular(value: Boolean) =
        putBoolean("autodl_file_cellular", value, _autoDownloadFileCellular)
}
