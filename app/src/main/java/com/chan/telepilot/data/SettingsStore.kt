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
 * - chatBackground：default（紫渐变）| green | blue | purple | image:<content uri>，
 *   默认 default。聊天背景模块负责解释这个值。
 * - translateEnabled：翻译总开关，默认开。
 * - autoTranslate：自动翻译开关（0.2.2），默认开；开着时外语消息进聊天自动翻。
 * - translateTargetLang：翻译目标语言，默认 zh-CN。
 * - translateApiKey：用户自己的翻译 key，默认空（空时走免 key 免费端点）。
 * - adBlockEnabled：去广告开关，默认开。
 * - showUnreadBadge：显示未读角标（0.2.2，通知-标记），默认开；关了聊天列表、
 *   分类标签与底部导航的未读角标都不显示。
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("telepilot_settings", Context.MODE_PRIVATE)

    private fun stringFlow(key: String, default: String): MutableStateFlow<String> =
        MutableStateFlow(prefs.getString(key, default) ?: default)

    private fun booleanFlow(key: String, default: Boolean): MutableStateFlow<Boolean> =
        MutableStateFlow(prefs.getBoolean(key, default))

    private fun putString(key: String, value: String, flow: MutableStateFlow<String>) {
        prefs.edit().putString(key, value).apply()
        flow.value = value
    }

    private fun putBoolean(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        prefs.edit().putBoolean(key, value).apply()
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
}
