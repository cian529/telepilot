package com.chan.telepilot.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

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
    private val appContext = context.applicationContext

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

    /**
     * 同步落盘版（0.2.15）：主题四项（模式/夜间模式/背景/强调色）点完立刻写盘，
     * 不用 apply() 的异步——0.2.14 上用户点颜色后闪退，apply() 还没落盘，
     * 重启后读回旧值，看着像“点颜色不生效”。commit() 在主线程是毫秒级小写，
     * 只给这四项用，其他偏好仍走 apply()。
     */
    private fun putStringSync(key: String, value: String, flow: MutableStateFlow<String>) {
        prefs.edit().putString(key, value).commit()
        flow.value = value
    }

    private val _themeMode = stringFlow("theme_mode", "system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()
    fun setThemeMode(mode: String) = putStringSync("theme_mode", mode, _themeMode)

    /** 0.2.11：日间/夜间切换时记住上一次的夜间模式（dark/pureblack，默认 dark），切回夜间时恢复它。 */
    private val _themeNightMode = stringFlow("theme_night_mode", "dark")
    val themeNightMode: StateFlow<String> = _themeNightMode.asStateFlow()
    fun setThemeNightMode(mode: String) = putStringSync("theme_night_mode", mode, _themeNightMode)

    private val _chatBackground = stringFlow("chat_background", "default")
    val chatBackground: StateFlow<String> = _chatBackground.asStateFlow()
    fun setChatBackground(value: String) = putStringSync("chat_background", value, _chatBackground)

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
    // 0.2.40：AI 供应商（groq / gemini，默认 groq）。Key 另存 AiKeyStore（加密），不在此处。
    private val _aiProvider = stringFlow("ai_provider", "groq")
    val aiProvider: StateFlow<String> = _aiProvider.asStateFlow()
    fun setAiProvider(id: String) = putString("ai_provider", id, _aiProvider)
    // 0.2.77：Cloudflare Workers AI 的 Account ID（智能体第三备用；
    // 不是密钥，放普通偏好，与 TerShell 同口径；Token 另存 AiKeyStore）。
    private val _cloudflareAccountId = stringFlow("cloudflare_account_id", "")
    val cloudflareAccountId: StateFlow<String> = _cloudflareAccountId.asStateFlow()
    fun setCloudflareAccountId(id: String) =
        putString("cloudflare_account_id", id.trim(), _cloudflareAccountId)

    private val _adBlockEnabled = booleanFlow("ad_block_enabled", true)
    val adBlockEnabled: StateFlow<Boolean> = _adBlockEnabled.asStateFlow()
    fun setAdBlockEnabled(value: Boolean) = putBoolean("ad_block_enabled", value, _adBlockEnabled)

    private val _showUnreadBadge = booleanFlow("show_unread_badge", true)
    val showUnreadBadge: StateFlow<Boolean> = _showUnreadBadge.asStateFlow()
    fun setShowUnreadBadge(value: Boolean) = putBoolean("show_unread_badge", value, _showUnreadBadge)
    // 0.2.74：主页只看未读——开着只显示有未读消息的对话（ChatListScreen 过滤用），默认关。
    private val _unreadOnly = booleanFlow("home_unread_only", false)
    val unreadOnly: StateFlow<Boolean> = _unreadOnly.asStateFlow()
    fun setUnreadOnly(value: Boolean) = putBoolean("home_unread_only", value, _unreadOnly)

    // ---- 0.2.5 第二批：动画 / 省电 / 语言 ----

    private val _animationsEnabled = booleanFlow("animations_enabled", true)
    val animationsEnabled: StateFlow<Boolean> = _animationsEnabled.asStateFlow()
    fun setAnimationsEnabled(value: Boolean) = putBoolean("animations_enabled", value, _animationsEnabled)

    // 0.2.64：开屏动画开关，默认开；关了冷启动直接进主界面，不播玻璃纸飞机。
    private val _splashEnabled = booleanFlow("splash_enabled", true)
    val splashEnabled: StateFlow<Boolean> = _splashEnabled.asStateFlow()
    fun setSplashEnabled(value: Boolean) = putBoolean("splash_enabled", value, _splashEnabled)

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
    fun setAccentColor(color: String) = putStringSync("accent_color", color, _accentColor)

    // 0.2.15：主题配壁纸整个拿掉（用户：主题颜色不应该有壁纸）——换主题模式
    // 只换模式，换颜色只换颜色，壁纸只在聊天背景页里手动换。
    // 旧的 theme_follow_wallpaper 偏好键不再读写，留在磁盘上无害。

    /** 消息气泡圆角（dp，默认 16，可调 4~24，聊天设置滑条改，改了立刻生效）。 */
    private val _bubbleRadius = intFlow("bubble_radius", 16)
    val bubbleRadius: StateFlow<Int> = _bubbleRadius.asStateFlow()
    fun setBubbleRadius(radiusDp: Int) =
        putInt("bubble_radius", radiusDp.coerceIn(4, 24), _bubbleRadius)

    /** 0.2.21：消息气泡不透明度（0~100，默认 75；0 全透明、100 现在的不透明）。 */
    private val _bubbleOpacity = intFlow("bubble_opacity", 75)
    val bubbleOpacity: StateFlow<Int> = _bubbleOpacity.asStateFlow()
    fun setBubbleOpacity(opacity: Int) =
        putInt("bubble_opacity", opacity.coerceIn(0, 100), _bubbleOpacity)

    /**
     * 0.2.29：消息字体大小（sp，默认 19 = 现在气泡正文 ChatBodyStyle 的字号，
     * 可调 14~22，只作用于聊天消息气泡正文——正文、译文、发图配文、引用块、
     * 链接预览正文；主页列表（名字 19/预览 17/时间 15）与设置页等其他页面不动。
     * 聊天设置滑条改，改了立刻生效（MessageBubble 经参数读这个流重组）。
     */
    private val _messageFontSize = intFlow("message_font_size", 19)
    val messageFontSize: StateFlow<Int> = _messageFontSize.asStateFlow()
    fun setMessageFontSize(sizeSp: Int) =
        putInt("message_font_size", sizeSp.coerceIn(14, 22), _messageFontSize)

    /**
     * 0.2.29：某对话上次看到的消息 id（回弹修法的兜底水位）。
     * 键是动态的（last_viewed_<chatId>），仍走同一个偏好文件，不另开文件。
     * 读到的是用户实际滚过去看到的最大 id（不是服务端已读水位）；进对话时
     * 若未读分割线严格小于它，说明那条分割线早已看过、是旧的，直接当无未读处理。
     * 注意必须是严格小于：等于时用户只看到水位那条，水位之后的消息确实没看过，
     * 分割线是新鲜的，不能清（否则第一次进有未读的群会直接到底，坏了 0.2.25 的
     * “打开跳未读”）。
     */
    fun getLastViewedMessageId(chatId: Long): Long =
        prefs.getLong("last_viewed_$chatId", 0L)

    fun setLastViewedMessageId(chatId: Long, messageId: Long) {
        prefs.edit().putLong("last_viewed_$chatId", messageId).apply()
    }

    /** 聊天列表预览行数：2 或 3（默认 2，官方“预览聊天列表”同款切换）。 */
    private val _chatListPreviewLines = intFlow("chat_list_preview_lines", 2)
    val chatListPreviewLines: StateFlow<Int> = _chatListPreviewLines.asStateFlow()
    fun setChatListPreviewLines(lines: Int) =
        putInt("chat_list_preview_lines", if (lines == 3) 3 else 2, _chatListPreviewLines)

    /** 应用图标：default（纸飞机，0.2.29 起默认，官方版）| alt1 | alt2 | alt3（雷达）（activity-alias 切换）。 */
    private val _appIcon = stringFlow("app_icon", "default")
    val appIcon: StateFlow<String> = _appIcon.asStateFlow()
    fun setAppIcon(icon: String) = putString("app_icon", icon, _appIcon)

    /** 应用内浏览器：开着链接在应用内（Custom Tab）打开，关了走系统浏览器。默认开。 */
    private val _inAppBrowser = booleanFlow("in_app_browser", true)
    val inAppBrowser: StateFlow<Boolean> = _inAppBrowser.asStateFlow()
    fun setInAppBrowser(enabled: Boolean) = putBoolean("in_app_browser", enabled, _inAppBrowser)

    /**
     * Liquid Glass（0.2.56，实验功能，默认关）：顶栏、底部导航、悬浮按钮、弹窗变
     * 玻璃（Haze 实时模糊 + AGSL 折射 + 边缘高光），聊天列表每行变轻量玻璃。
     * 关着时界面与原来一模一样；省电模式开着时模糊自动降级成半透明底（不费电）。
     */
    private val _liquidGlassEnabled = booleanFlow("liquid_glass_enabled", false)
    val liquidGlassEnabled: StateFlow<Boolean> = _liquidGlassEnabled.asStateFlow()
    fun setLiquidGlassEnabled(enabled: Boolean) =
        putBoolean("liquid_glass_enabled", enabled, _liquidGlassEnabled)

    /**
     * 0.2.67：统一收件箱开关（主页聊天列表顶部“全部账号”）。默认关：
     * 关着只看当前账号，与原来一模一样；开着 4 个账号的对话合并到
     * 同一个列表、按最后消息时间排序。开关持久化，重启后保持。
     */
    private val _unifiedInboxEnabled = booleanFlow("unified_inbox_enabled", false)
    val unifiedInboxEnabled: StateFlow<Boolean> = _unifiedInboxEnabled.asStateFlow()
    fun setUnifiedInboxEnabled(enabled: Boolean) =
        putBoolean("unified_inbox_enabled", enabled, _unifiedInboxEnabled)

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

    // ---- 0.2.8：锁定码（本机 PIN，SHA-256 存） ----

    private val _passcodeHash = stringFlow("passcode_hash", "")
    val passcodeHash: StateFlow<String> = _passcodeHash.asStateFlow()

    /** 有没有设锁定码（hash 非空即已设）。 */
    fun hasPasscode(): Boolean = _passcodeHash.value.isNotEmpty()

    /** 设/改锁定码（4~8 位数字，存 SHA-256 hex）。 */
    fun setPasscode(pin: String) {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(pin.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        putString("passcode_hash", hash, _passcodeHash)
    }

    /** 校验锁定码。 */
    fun verifyPasscode(pin: String): Boolean {
        if (_passcodeHash.value.isEmpty()) return false
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(pin.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return hash == _passcodeHash.value
    }

    /** 清掉锁定码。 */
    fun clearPasscode() = putString("passcode_hash", "", _passcodeHash)

    // ---- 0.2.8：省电模式（off 关闭 / auto 低于阈值自动开 / on 开启） ----

    private val _powerSaverMode = stringFlow("power_saver_mode", "off")
    val powerSaverMode: StateFlow<String> = _powerSaverMode.asStateFlow()
    fun setPowerSaverMode(mode: String) =
        putString("power_saver_mode", mode, _powerSaverMode)

    private val _powerSaverThreshold = intFlow("power_saver_threshold", 10)
    val powerSaverThreshold: StateFlow<Int> = _powerSaverThreshold.asStateFlow()
    fun setPowerSaverThreshold(percent: Int) =
        putInt("power_saver_threshold", percent.coerceIn(5, 50), _powerSaverThreshold)

    /** 当前电量（0~100，读不到返回 -1）。 */
    fun batteryLevel(): Int = try {
        val manager = appContext.getSystemService(Context.BATTERY_SERVICE)
            as? android.os.BatteryManager ?: return -1
        manager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
    } catch (_: Exception) {
        -1
    }

    /**
     * 按模式/阈值刷新省电生效态（0.2.8，App 启动与回到前台时调）。
     * on：强制开；auto：电量 <= 阈值才开；off：关。写回 _powerSaver，
     * 动画/自动下载/自动翻译等老消费点不用改。
     */
    fun refreshPowerSaverState() {
        val effective = when (_powerSaverMode.value) {
            "on" -> true
            "auto" -> {
                val level = batteryLevel()
                level >= 0 && level <= _powerSaverThreshold.value
            }
            else -> false
        }
        if (_powerSaver.value != effective) {
            prefs.edit().putBoolean("power_saver", effective).apply()
            _powerSaver.value = effective
        }
    }

    /** 平滑过渡开关（0.2.8，省电页）：关了转场动画全静止（消息淡入仍走动画总开关）。 */
    private val _smoothTransitions = booleanFlow("ps_smooth_transitions", true)
    val smoothTransitions: StateFlow<Boolean> = _smoothTransitions.asStateFlow()
    fun setSmoothTransitions(value: Boolean) =
        putBoolean("ps_smooth_transitions", value, _smoothTransitions)

    /** 转场动画实际是否生效：动画总开关开 + 省电没生效 + 平滑过渡开。 */
    fun transitionsEffective(): Boolean =
        _animationsEnabled.value && !_powerSaver.value && _smoothTransitions.value

    /** 自动播放视频（0.2.8，省电页）：省电生效时视为关。 */
    private val _autoplayVideo = booleanFlow("ps_autoplay_video", true)
    val autoplayVideo: StateFlow<Boolean> = _autoplayVideo.asStateFlow()
    fun setAutoplayVideo(value: Boolean) =
        putBoolean("ps_autoplay_video", value, _autoplayVideo)

    /** 自动播放 GIF（0.2.8，省电页）：省电生效时视为关。 */
    private val _autoplayGif = booleanFlow("ps_autoplay_gif", true)
    val autoplayGif: StateFlow<Boolean> = _autoplayGif.asStateFlow()
    fun setAutoplayGif(value: Boolean) =
        putBoolean("ps_autoplay_gif", value, _autoplayGif)

    /** 自动播放实际是否生效（快照版）。 */
    fun autoplayVideoEffective(): Boolean = _autoplayVideo.value && !_powerSaver.value
    fun autoplayGifEffective(): Boolean = _autoplayGif.value && !_powerSaver.value

    /** 播放动态贴纸（0.2.79，省电页）：关了 .tgs 动态贴纸只显示静态缩略图；省电生效时视为关。 */
    private val _animateStickers = booleanFlow("ps_animate_stickers", true)
    val animateStickers: StateFlow<Boolean> = _animateStickers.asStateFlow()
    fun setAnimateStickers(value: Boolean) =
        putBoolean("ps_animate_stickers", value, _animateStickers)

    /** 播放动态表情（0.2.79，省电页）：关了动态表情只显示静态缩略图；省电生效时视为关。 */
    private val _animateEmoji = booleanFlow("ps_animate_emoji", true)
    val animateEmoji: StateFlow<Boolean> = _animateEmoji.asStateFlow()
    fun setAnimateEmoji(value: Boolean) =
        putBoolean("ps_animate_emoji", value, _animateEmoji)

    /** 动态贴纸/动态表情实际是否播放（快照版）：开关开且省电未生效才播。 */
    fun animateStickersEffective(): Boolean = _animateStickers.value && !_powerSaver.value
    fun animateEmojiEffective(): Boolean = _animateEmoji.value && !_powerSaver.value

    // ---- 0.2.8：通知与声音（官方页新增项） ----

    /** 显示通知：所有账号（0.2.8；当前只有登录中的账号会推送，其他账号即将支持）。 */
    private val _notifAllAccounts = booleanFlow("notif_all_accounts", true)
    val notifAllAccounts: StateFlow<Boolean> = _notifAllAccounts.asStateFlow()
    fun setNotifAllAccounts(value: Boolean) =
        putBoolean("notif_all_accounts", value, _notifAllAccounts)

    /** 后台服务常驻（0.2.8，前台服务保活，默认关）。 */
    private val _notifKeepAlive = booleanFlow("notif_keepalive", false)
    val notifKeepAlive: StateFlow<Boolean> = _notifKeepAlive.asStateFlow()
    fun setNotifKeepAlive(value: Boolean) =
        putBoolean("notif_keepalive", value, _notifKeepAlive)

    /** 重复通知间隔（分钟，0.2.8；0 = 关闭，默认 60）。 */
    private val _notifRepeatMinutes = intFlow("notif_repeat_minutes", 60)
    val notifRepeatMinutes: StateFlow<Int> = _notifRepeatMinutes.asStateFlow()
    fun setNotifRepeatMinutes(minutes: Int) =
        putInt("notif_repeat_minutes", minutes.coerceIn(0, 240), _notifRepeatMinutes)

    /** 未读角标：显示启动器角标（0.2.8，默认开；部分桌面不支持）。 */
    private val _notifBadgeLauncher = booleanFlow("notif_badge_launcher", true)
    val notifBadgeLauncher: StateFlow<Boolean> = _notifBadgeLauncher.asStateFlow()
    fun setNotifBadgeLauncher(value: Boolean) =
        putBoolean("notif_badge_launcher", value, _notifBadgeLauncher)

    /** 未读角标：包含已静音的聊天（0.2.8，默认关）。 */
    private val _notifBadgeIncludeMuted = booleanFlow("notif_badge_include_muted", false)
    val notifBadgeIncludeMuted: StateFlow<Boolean> = _notifBadgeIncludeMuted.asStateFlow()
    fun setNotifBadgeIncludeMuted(value: Boolean) =
        putBoolean("notif_badge_include_muted", value, _notifBadgeIncludeMuted)

    /** 未读角标：统计未读消息数（开）还是未读对话数（关）（0.2.8，默认开）。 */
    private val _notifBadgeCountMessages = booleanFlow("notif_badge_count_messages", true)
    val notifBadgeCountMessages: StateFlow<Boolean> = _notifBadgeCountMessages.asStateFlow()
    fun setNotifBadgeCountMessages(value: Boolean) =
        putBoolean("notif_badge_count_messages", value, _notifBadgeCountMessages)

    /** 应用内提示音 / 振动 / 消息预览 / 发送提示音 / 屏幕上弹出（0.2.8）。 */
    private val _notifInAppSound = booleanFlow("notif_inapp_sound", true)
    val notifInAppSound: StateFlow<Boolean> = _notifInAppSound.asStateFlow()
    fun setNotifInAppSound(value: Boolean) =
        putBoolean("notif_inapp_sound", value, _notifInAppSound)

    private val _notifInAppVibrate = booleanFlow("notif_inapp_vibrate", true)
    val notifInAppVibrate: StateFlow<Boolean> = _notifInAppVibrate.asStateFlow()
    fun setNotifInAppVibrate(value: Boolean) =
        putBoolean("notif_inapp_vibrate", value, _notifInAppVibrate)

    private val _notifInAppPreview = booleanFlow("notif_inapp_preview", true)
    val notifInAppPreview: StateFlow<Boolean> = _notifInAppPreview.asStateFlow()
    fun setNotifInAppPreview(value: Boolean) =
        putBoolean("notif_inapp_preview", value, _notifInAppPreview)

    private val _notifInAppSendSound = booleanFlow("notif_inapp_send_sound", true)
    val notifInAppSendSound: StateFlow<Boolean> = _notifInAppSendSound.asStateFlow()
    fun setNotifInAppSendSound(value: Boolean) =
        putBoolean("notif_inapp_send_sound", value, _notifInAppSendSound)

    private val _notifInAppPopup = booleanFlow("notif_inapp_popup", false)
    val notifInAppPopup: StateFlow<Boolean> = _notifInAppPopup.asStateFlow()
    fun setNotifInAppPopup(value: Boolean) =
        putBoolean("notif_inapp_popup", value, _notifInAppPopup)

    /** 事件：联系人已加入 Telegram 时通知（0.2.8，默认开）。 */
    private val _notifEventContactJoined = booleanFlow("notif_event_contact_joined", true)
    val notifEventContactJoined: StateFlow<Boolean> = _notifEventContactJoined.asStateFlow()
    fun setNotifEventContactJoined(value: Boolean) =
        putBoolean("notif_event_contact_joined", value, _notifEventContactJoined)

    /** 事件：置顶消息通知（0.2.8，默认开；按私聊/群组/频道三范围各设）。 */
    private val _notifEventPinned = booleanFlow("notif_event_pinned", true)
    val notifEventPinned: StateFlow<Boolean> = _notifEventPinned.asStateFlow()
    fun setNotifEventPinned(value: Boolean) =
        putBoolean("notif_event_pinned", value, _notifEventPinned)

    /** 通话振动（0.2.8，存偏好：default/short/long/off；通话功能未接入，接通后生效）。 */
    private val _callVibrate = stringFlow("call_vibrate", "default")
    val callVibrate: StateFlow<String> = _callVibrate.asStateFlow()
    fun setCallVibrate(mode: String) = putString("call_vibrate", mode, _callVibrate)

    /** 通话铃声（0.2.8，存偏好：default 或 ringtone uri；通话功能未接入，接通后生效）。 */
    private val _callRingtone = stringFlow("call_ringtone", "default")
    val callRingtone: StateFlow<String> = _callRingtone.asStateFlow()
    fun setCallRingtone(uri: String) = putString("call_ringtone", uri, _callRingtone)

    /** 回应通知来源（0.2.8，all/contacts/none；TDLib 无 getter，以此处为准）。 */
    private val _reactionMsgSource = stringFlow("reaction_msg_source", "all")
    val reactionMsgSource: StateFlow<String> = _reactionMsgSource.asStateFlow()
    fun setReactionMsgSource(v: String) = putString("reaction_msg_source", v, _reactionMsgSource)

    private val _reactionStorySource = stringFlow("reaction_story_source", "all")
    val reactionStorySource: StateFlow<String> = _reactionStorySource.asStateFlow()
    fun setReactionStorySource(v: String) =
        putString("reaction_story_source", v, _reactionStorySource)

    private val _reactionPollSource = stringFlow("reaction_poll_source", "all")
    val reactionPollSource: StateFlow<String> = _reactionPollSource.asStateFlow()
    fun setReactionPollSource(v: String) =
        putString("reaction_poll_source", v, _reactionPollSource)

    private val _reactionSound = booleanFlow("reaction_sound", true)
    val reactionSound: StateFlow<Boolean> = _reactionSound.asStateFlow()
    fun setReactionSound(v: Boolean) = putBoolean("reaction_sound", v, _reactionSound)

    private val _reactionPreview = booleanFlow("reaction_preview", true)
    val reactionPreview: StateFlow<Boolean> = _reactionPreview.asStateFlow()
    fun setReactionPreview(v: Boolean) = putBoolean("reaction_preview", v, _reactionPreview)

    /** 重复通知用的未读快照（MainActivity 通知收集器维护）。 */
    private val _lastUnreadTotal = intFlow("last_unread_total", 0)
    val lastUnreadTotal: StateFlow<Int> = _lastUnreadTotal.asStateFlow()
    fun setLastUnreadTotal(v: Int) = putInt("last_unread_total", v, _lastUnreadTotal)

    private val _lastUnreadChats = intFlow("last_unread_chats", 0)
    val lastUnreadChats: StateFlow<Int> = _lastUnreadChats.asStateFlow()
    fun setLastUnreadChats(v: Int) = putInt("last_unread_chats", v, _lastUnreadChats)

    // ---- 0.2.8：数据与存储新增项 ----

    /** 自动下载：漫游时（默认全关）。 */
    private val _autoDownloadPhotoRoaming = booleanFlow("autodl_photo_roaming", false)
    val autoDownloadPhotoRoaming: StateFlow<Boolean> = _autoDownloadPhotoRoaming.asStateFlow()
    fun setAutoDownloadPhotoRoaming(value: Boolean) =
        putBoolean("autodl_photo_roaming", value, _autoDownloadPhotoRoaming)

    private val _autoDownloadVideoRoaming = booleanFlow("autodl_video_roaming", false)
    val autoDownloadVideoRoaming: StateFlow<Boolean> = _autoDownloadVideoRoaming.asStateFlow()
    fun setAutoDownloadVideoRoaming(value: Boolean) =
        putBoolean("autodl_video_roaming", value, _autoDownloadVideoRoaming)

    private val _autoDownloadFileRoaming = booleanFlow("autodl_file_roaming", false)
    val autoDownloadFileRoaming: StateFlow<Boolean> = _autoDownloadFileRoaming.asStateFlow()
    fun setAutoDownloadFileRoaming(value: Boolean) =
        putBoolean("autodl_file_roaming", value, _autoDownloadFileRoaming)

    /** 自动下载大小上限（MB，0.2.8；照片 10 / 视频 50 / 文件 100）。 */
    private val _autoDownloadMaxPhotoMb = intFlow("autodl_max_photo_mb", 10)
    val autoDownloadMaxPhotoMb: StateFlow<Int> = _autoDownloadMaxPhotoMb.asStateFlow()
    fun setAutoDownloadMaxPhotoMb(v: Int) =
        putInt("autodl_max_photo_mb", v.coerceIn(1, 100), _autoDownloadMaxPhotoMb)

    private val _autoDownloadMaxVideoMb = intFlow("autodl_max_video_mb", 50)
    val autoDownloadMaxVideoMb: StateFlow<Int> = _autoDownloadMaxVideoMb.asStateFlow()
    fun setAutoDownloadMaxVideoMb(v: Int) =
        putInt("autodl_max_video_mb", v.coerceIn(1, 500), _autoDownloadMaxVideoMb)

    private val _autoDownloadMaxFileMb = intFlow("autodl_max_file_mb", 100)
    val autoDownloadMaxFileMb: StateFlow<Int> = _autoDownloadMaxFileMb.asStateFlow()
    fun setAutoDownloadMaxFileMb(v: Int) =
        putInt("autodl_max_file_mb", v.coerceIn(1, 1000), _autoDownloadMaxFileMb)

    /** 保存到相册：私聊 / 群组 / 频道（0.2.8，默认全关）。 */
    private val _saveGalleryPrivate = booleanFlow("save_gallery_private", false)
    val saveGalleryPrivate: StateFlow<Boolean> = _saveGalleryPrivate.asStateFlow()
    fun setSaveGalleryPrivate(value: Boolean) =
        putBoolean("save_gallery_private", value, _saveGalleryPrivate)

    private val _saveGalleryGroups = booleanFlow("save_gallery_groups", false)
    val saveGalleryGroups: StateFlow<Boolean> = _saveGalleryGroups.asStateFlow()
    fun setSaveGalleryGroups(value: Boolean) =
        putBoolean("save_gallery_groups", value, _saveGalleryGroups)

    private val _saveGalleryChannels = booleanFlow("save_gallery_channels", false)
    val saveGalleryChannels: StateFlow<Boolean> = _saveGalleryChannels.asStateFlow()
    fun setSaveGalleryChannels(value: Boolean) =
        putBoolean("save_gallery_channels", value, _saveGalleryChannels)

    /** 在线播放（0.2.8）：流式播放总开关 / 全部流式（移动数据也流式）/ 缓存流式。 */
    private val _streamEnabled = booleanFlow("stream_enabled", true)
    val streamEnabled: StateFlow<Boolean> = _streamEnabled.asStateFlow()
    fun setStreamEnabled(value: Boolean) =
        putBoolean("stream_enabled", value, _streamEnabled)

    private val _streamAll = booleanFlow("stream_all", false)
    val streamAll: StateFlow<Boolean> = _streamAll.asStateFlow()
    fun setStreamAll(value: Boolean) = putBoolean("stream_all", value, _streamAll)

    private val _streamCache = booleanFlow("stream_cache", true)
    val streamCache: StateFlow<Boolean> = _streamCache.asStateFlow()
    fun setStreamCache(value: Boolean) = putBoolean("stream_cache", value, _streamCache)

    /** 通话时节省流量（0.2.8，存偏好；通话功能未接入，接通后生效）。 */
    private val _callsSaveData = booleanFlow("calls_save_data", false)
    val callsSaveData: StateFlow<Boolean> = _callsSaveData.asStateFlow()
    fun setCallsSaveData(value: Boolean) =
        putBoolean("calls_save_data", value, _callsSaveData)

    /** 自动终止旧会话（0.2.8，天数；TDLib 无 getter，以上次设置值为准，默认 180 天）。 */
    private val _sessionTtlDays = intFlow("session_ttl_days", 180)
    val sessionTtlDays: StateFlow<Int> = _sessionTtlDays.asStateFlow()
    fun setSessionTtlDays(days: Int) =
        putInt("session_ttl_days", days.coerceIn(7, 365), _sessionTtlDays)

    /** 聊天自动化：问候语/离开消息的 shortcutId 备份（0.2.8；关 = shortcutId 置 0，原值存这里备恢复）。 */
    private val _bizGreetShortcut = intFlow("biz_greet_shortcut", 0)
    val bizGreetShortcut: StateFlow<Int> = _bizGreetShortcut.asStateFlow()
    fun setBizGreetShortcut(v: Int) = putInt("biz_greet_shortcut", v, _bizGreetShortcut)

    private val _bizAwayShortcut = intFlow("biz_away_shortcut", 0)
    val bizAwayShortcut: StateFlow<Int> = _bizAwayShortcut.asStateFlow()
    fun setBizAwayShortcut(v: Int) = putInt("biz_away_shortcut", v, _bizAwayShortcut)

    // ---- 0.2.15：隐私可见性缓存（按账号持久化上次已知值） ----

    /**
     * 隐私缓存：key 是 TDLib setting 类名（如 UserPrivacySettingShowStatus），
     * value 是 all / contacts / nobody / custom。进隐私页先显示这份缓存，
     * 再后台静默刷新；保存后立刻更新缓存（见 ChatRepository）。
     * 序列化成 "类名=档位;类名=档位"，存在 "privacy_cache_<accountId>" 里。
     */
    fun getPrivacyCache(accountId: String): Map<String, String> {
        val raw = prefs.getString("privacy_cache_$accountId", "") ?: ""
        if (raw.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (part in raw.split(";")) {
            val eq = part.indexOf('=')
            if (eq > 0) map[part.substring(0, eq)] = part.substring(eq + 1)
        }
        return map
    }

    fun setPrivacyCache(accountId: String, cache: Map<String, String>) {
        val raw = cache.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString("privacy_cache_$accountId", raw).apply()
    }

    // ---- 0.2.75：关键词过滤（本地折叠） ----

    /** 关键词过滤总开关，默认关；只影响本地显示，不动服务器数据。 */
    private val _keywordFilterEnabled = booleanFlow("keyword_filter_enabled", false)
    val keywordFilterEnabled: StateFlow<Boolean> = _keywordFilterEnabled.asStateFlow()
    fun setKeywordFilterEnabled(value: Boolean) =
        putBoolean("keyword_filter_enabled", value, _keywordFilterEnabled)

    /**
     * 过滤词列表（换行分隔存 "keyword_filter_words"，最多 50 个、
     * 每个最多 30 字；空串与重复词丢掉）。
     */
    private val _keywordFilterWords =
        MutableStateFlow(loadKeywordFilterWords())
    val keywordFilterWords: StateFlow<List<String>> = _keywordFilterWords.asStateFlow()

    private fun loadKeywordFilterWords(): List<String> =
        // 0.2.75.1：读数包 try/catch——SettingsStore 构造在启动路径上，读不到回默认。
        try {
            (prefs.getString("keyword_filter_words", "") ?: "")
                .split("\n").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(50)
        } catch (_: Exception) {
            emptyList()
        }

    fun addKeywordFilterWord(word: String) {
        val clean = word.trim()
        if (clean.isEmpty() || clean.length > 30) return
        val next = (_keywordFilterWords.value + clean).distinct().take(50)
        prefs.edit().putString("keyword_filter_words", next.joinToString("\n")).apply()
        _keywordFilterWords.value = next
    }

    fun removeKeywordFilterWord(word: String) {
        val next = _keywordFilterWords.value - word
        prefs.edit().putString("keyword_filter_words", next.joinToString("\n")).apply()
        _keywordFilterWords.value = next
    }

    // ---- 0.2.75：本地别名（仅自己看得到的名字） ----

    /**
     * 对话别名：key 是 "账号 id:对话 id"，value 是别名（空表示没设）。
     * 整个 map 以 JSONObject 字符串存在 "chat_aliases" 里；只在本地生效，
     * 不上传服务器。注意：这里的别名与应用图标的 activity-alias 无关。
     */
    private val _chatAliases = MutableStateFlow(loadChatAliases())
    val chatAliases: StateFlow<Map<String, String>> = _chatAliases.asStateFlow()

    private fun loadChatAliases(): Map<String, String> {
        // 0.2.75.1：读数包 try/catch——SettingsStore 构造在启动路径上，读不到回默认。
        val raw = try {
            prefs.getString("chat_aliases", "") ?: ""
        } catch (_: Exception) {
            return emptyMap()
        }
        if (raw.isBlank()) return emptyMap()
        return try {
            val json = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = json.optString(k, "")
                if (v.isNotBlank()) map[k] = v
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /** 取某对话的别名，没设返回 null。 */
    fun chatAlias(accountId: String, chatId: Long): String? =
        _chatAliases.value["$accountId:$chatId"]

    /** 设别名；名字空白表示清除（恢复原名）。 */
    fun setChatAlias(accountId: String, chatId: Long, name: String) {
        val key = "$accountId:$chatId"
        val next = _chatAliases.value.toMutableMap()
        if (name.isBlank()) next.remove(key) else next[key] = name.trim().take(30)
        val json = JSONObject()
        for ((k, v) in next) json.put(k, v)
        prefs.edit().putString("chat_aliases", json.toString()).apply()
        _chatAliases.value = next
    }
}
