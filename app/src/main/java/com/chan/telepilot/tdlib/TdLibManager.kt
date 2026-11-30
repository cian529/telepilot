package com.chan.telepilot.tdlib

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * TDLib 骨架接入：只初始化 + 上报版本与授权状态，不做登录/聊天。
 *
 * api_id / api_hash 目前是 Telegram 公开的测试凭证（走 test DC），
 * chan 从 my.telegram.org 申请到自己的正式凭证后再替换。
 */
object TdLibConfig {
    const val API_ID = 94575
    const val API_HASH = "a3406de8d171bb422bb6ddf3bbd800e2"
    const val USE_TEST_DC = true
    const val APP_VERSION = "0.1.0"
}

class TdLibManager(private val context: Context) {

    private val _version = MutableStateFlow("加载中…")
    val version: StateFlow<String> = _version.asStateFlow()

    private val _authState = MutableStateFlow("未初始化")
    val authState: StateFlow<String> = _authState.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    @Volatile
    private var client: Client? = null

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        try {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
            val versionResult = Client.execute(TdApi.GetOption("version"))
            val versionValue = versionResult as? TdApi.OptionValueString
            if (versionValue != null) {
                _version.value = versionValue.value
            } else {
                _version.value = "未知"
            }
            appendLog("TDLib 已加载")
            client = Client.create({ update -> onUpdate(update) }, null, null)
            _authState.value = "等待参数…"
        } catch (t: Throwable) {
            _version.value = "加载失败"
            _authState.value = "TDLib 加载失败"
            appendLog("加载失败：" + (t.message ?: t.javaClass.simpleName))
        }
    }

    private fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> onAuthorizationState(update.authorizationState)
            is TdApi.UpdateConnectionState -> appendLog("连接：" + connectionLabel(update.state))
            else -> { /* 骨架阶段忽略其他更新 */ }
        }
    }

    private fun onAuthorizationState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authState.value = "等待参数…"
                sendTdlibParameters()
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authState.value = "未登录（等待手机号）"
                appendLog("等待手机号：未登录")
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _authState.value = "等待验证码"
                appendLog("等待验证码")
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                _authState.value = "等待其他设备确认"
                appendLog("等待其他设备确认")
            }
            is TdApi.AuthorizationStateWaitRegistration -> {
                _authState.value = "等待注册"
                appendLog("等待注册")
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = "等待两步验证密码"
                appendLog("等待两步验证密码")
            }
            is TdApi.AuthorizationStateReady -> {
                _authState.value = "已登录"
                appendLog("已登录")
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = "正在退出登录"
            }
            is TdApi.AuthorizationStateClosing -> {
                _authState.value = "正在关闭"
            }
            is TdApi.AuthorizationStateClosed -> {
                _authState.value = "已关闭"
            }
            else -> {
                _authState.value = "未知状态"
            }
        }
    }

    private fun sendTdlibParameters() {
        val dir = File(context.filesDir, "tdlib").apply { mkdirs() }
        // 1.8.71 的 SetTdlibParameters 只有无参和 14 参两个构造，没有 TdlibParameters
        // 嵌套类，也没有 enableStorageOptimizer / ignoreBackgroundUpdates 字段
        // （CI 报错原文 + core.telegram.org 的 setTdlibParameters 文档核对过）。
        // 用无参构造 + 逐字段赋值，只写 1.8.71 真实存在的 14 个字段。
        val params = TdApi.SetTdlibParameters().apply {
            useTestDc = TdLibConfig.USE_TEST_DC
            databaseDirectory = dir.absolutePath
            filesDirectory = dir.absolutePath
            databaseEncryptionKey = ByteArray(0)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = true
            apiId = TdLibConfig.API_ID
            apiHash = TdLibConfig.API_HASH
            systemLanguageCode = "zh-CN"
            deviceModel = "Redmi K70"
            systemVersion = "Android 14"
            applicationVersion = TdLibConfig.APP_VERSION
        }
        client?.send(params) { result ->
            if (result is TdApi.Error) {
                appendLog("参数被拒：" + result.message)
                _authState.value = "参数错误"
            }
        }
    }

    private fun connectionLabel(state: TdApi.ConnectionState): String {
        return when (state) {
            is TdApi.ConnectionStateWaitingForNetwork -> "等待网络"
            is TdApi.ConnectionStateConnectingToProxy -> "正在连接代理"
            is TdApi.ConnectionStateConnecting -> "正在连接"
            is TdApi.ConnectionStateUpdating -> "正在同步"
            is TdApi.ConnectionStateReady -> "已连接"
            else -> state.javaClass.simpleName
        }
    }

    private fun appendLog(line: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val next = _log.value + "$time $line"
        _log.value = next.takeLast(30)
    }
}
