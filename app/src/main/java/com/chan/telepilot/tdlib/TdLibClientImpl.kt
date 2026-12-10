package com.chan.telepilot.tdlib

import com.chan.telepilot.data.AuthState
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * 一个账号的 TDLib 实例实现。
 *
 * - 一个账号一个 [Client] 实例，数据库目录由调用方按账号传入
 *  （TdLibManager 传 filesDir/tdlib-<accountId>）。
 * - UpdateAuthorizationState 翻译成 [AuthState]；WaitTdlibParameters 时
 *   发 SetTdlibParameters。
 * - 全部更新经 [updates] 广播（聊天仓库等订阅它）。
 * - 登录发送函数出错时（TdApi.Error），把 [AuthState.Error] 写进 authState，
 *   登录屏据此显示错误文案；下一次发送前先把状态复位回对应的等待态。
 *
 * 全部 TdApi 构造/字段均用 javap 对 io.github.tdlib-android:core:0.1.3
 * （TDLib 1.8.71）的 classes.jar 核对过，无参构造 + 逐字段赋值。
 * 注意：1.8.71 里没有 SetPhoneNumber，发手机号用 SetAuthenticationPhoneNumber。
 */
class TdLibClientImpl(
    override val accountId: String,
    private val databaseDir: File,
) : TdLibClient {

    private val _authState = MutableStateFlow<AuthState>(AuthState.WaitingParameters)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _connectionState = MutableStateFlow("连接中...")
    override val connectionState: StateFlow<String> = _connectionState.asStateFlow()

    private val _updates = MutableSharedFlow<TdApi.Object>(extraBufferCapacity = 64)
    override val updates: SharedFlow<TdApi.Object> = _updates.asSharedFlow()

    @Volatile
    private var client: Client? = null

    @Volatile
    private var started = false

    // 0.2.72：最近一次的等邮箱验证码态（带脱敏邮箱与验证码长度）。验证码输错
    // 后 authState 会变成 Error，重试前要靠它把 WaitEmailCode 的数据找回来，
    // 不能复位成空值（Error 里不带这些数据）。
    @Volatile
    private var lastWaitEmailCode: AuthState.WaitEmailCode? = null

    override fun start() {
        if (started) return
        started = true
        databaseDir.mkdirs()
        client = Client.create({ update -> onUpdate(update) }, null, null)
    }

    private fun onUpdate(update: TdApi.Object) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> onAuthorizationState(update.authorizationState)
            is TdApi.UpdateConnectionState -> _connectionState.value = connectionLabel(update.state)
        }
        _updates.tryEmit(update)
    }

    private fun onAuthorizationState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                _authState.value = AuthState.WaitingParameters
                sendTdlibParameters()
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authState.value = AuthState.WaitPhoneNumber
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _authState.value = AuthState.WaitCode
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authState.value = AuthState.WaitPassword
            }
            is TdApi.AuthorizationStateWaitRegistration -> {
                _authState.value = AuthState.WaitRegistration
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                // 本客户端不提供扫码/其他设备确认入口，出现即当错误处理。
                _authState.value = AuthState.Error("请在另一台设备上确认登录，或返回重输手机号")
            }
            // 0.2.72：邮箱登录验证——服务器要求先验证登录邮箱时进这两个状态
            // （输手机号后由服务器决定；之前当错误处理，设了登录邮箱的号登不上去）。
            // AppleId / GoogleId 变体不做，只走邮箱验证码。
            is TdApi.AuthorizationStateWaitEmailAddress -> {
                _authState.value = AuthState.WaitEmailAddress
            }
            is TdApi.AuthorizationStateWaitEmailCode -> {
                // codeInfo 字段名经 javap 核对（emailAddressPattern / length）。
                val info = state.codeInfo
                val waitEmailCode = AuthState.WaitEmailCode(
                    emailPattern = info?.emailAddressPattern ?: "",
                    codeLength = info?.length ?: 0,
                )
                lastWaitEmailCode = waitEmailCode
                _authState.value = waitEmailCode
            }
            is TdApi.AuthorizationStateWaitPremiumPurchase -> {
                // Premium 购买流程不在 v1 登录入口里，出现即当错误处理。
                _authState.value = AuthState.Error("当前登录方式不受支持，请返回重输手机号")
            }
            is TdApi.AuthorizationStateReady -> {
                _authState.value = AuthState.Ready
            }
            is TdApi.AuthorizationStateLoggingOut -> {
                _authState.value = AuthState.LoggingOut
            }
            is TdApi.AuthorizationStateClosing -> {
                _authState.value = AuthState.LoggingOut
            }
            is TdApi.AuthorizationStateClosed -> {
                _authState.value = AuthState.Closed
            }
            else -> {
                _authState.value = AuthState.Error("未知授权状态")
            }
        }
    }

    private fun sendTdlibParameters() {
        // 1.8.71 的 SetTdlibParameters 只有无参和 14 参两个构造，没有 TdlibParameters
        // 嵌套类，也没有 enableStorageOptimizer / ignoreBackgroundUpdates 字段
        // （骨架期 CI 报错原文核对过，本次又用 javap 对 core:0.1.3 复核）。
        // 用无参构造 + 逐字段赋值，只写 1.8.71 真实存在的 14 个字段。
        val params = TdApi.SetTdlibParameters().apply {
            useTestDc = TdLibConfig.USE_TEST_DC
            databaseDirectory = databaseDir.absolutePath
            filesDirectory = databaseDir.absolutePath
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
                _authState.value = AuthState.Error(result.message)
            }
        }
    }

    override fun sendPhoneNumber(phone: String) {
        if (_authState.value is AuthState.Error) {
            _authState.value = AuthState.WaitPhoneNumber
        }
        // 1.8.71 没有 SetPhoneNumber：发手机号是 SetAuthenticationPhoneNumber，
        // 字段 phoneNumber + settings（PhoneNumberAuthenticationSettings）。
        // 不走闪电呼叫/未接来电验证，不用 Firebase，settings 全取默认关闭值。
        val authSettings = TdApi.PhoneNumberAuthenticationSettings().apply {
            allowFlashCall = false
            allowMissedCall = false
            isCurrentPhoneNumber = false
            hasUnknownPhoneNumber = false
            allowSmsRetrieverApi = false
            firebaseAuthenticationSettings = null
            authenticationTokens = emptyArray()
        }
        val request = TdApi.SetAuthenticationPhoneNumber()
        request.phoneNumber = phone
        request.settings = authSettings
        client?.send(request) { result ->
            if (result is TdApi.Error) {
                _authState.value = AuthState.Error(result.message)
            }
        }
    }

    override fun sendCode(code: String) {
        if (_authState.value is AuthState.Error) {
            _authState.value = AuthState.WaitCode
        }
        val request = TdApi.CheckAuthenticationCode()
        request.code = code
        client?.send(request) { result ->
            if (result is TdApi.Error) {
                _authState.value = AuthState.Error(result.message)
            }
        }
    }

    override fun sendPassword(password: String) {
        if (_authState.value is AuthState.Error) {
            _authState.value = AuthState.WaitPassword
        }
        val request = TdApi.CheckAuthenticationPassword()
        request.password = password
        client?.send(request) { result ->
            if (result is TdApi.Error) {
                _authState.value = AuthState.Error(result.message)
            }
        }
    }

    override fun sendEmailAddress(email: String) {
        // 0.2.72：只在 WaitEmailAddress 时调。SetAuthenticationEmailAddress
        // 的 emailAddress 字段经 javap 核对（1.8.71）。
        // 服务端报错里带 email 字样时，基本是该账号没设登录邮箱或邮箱对不上，
        // 直接给明确提示，别只扔服务端原文。
        if (_authState.value is AuthState.Error) {
            _authState.value = AuthState.WaitEmailAddress
        }
        val request = TdApi.SetAuthenticationEmailAddress()
        request.emailAddress = email
        client?.send(request) { result ->
            if (result is TdApi.Error) {
                val msg = result.message ?: ""
                _authState.value = AuthState.Error(
                    if (msg.contains("mail", ignoreCase = true)) {
                        "该账号未设置登录邮箱，请用手机号登录"
                    } else {
                        msg.ifBlank { "发送验证码失败，请重试" }
                    },
                )
            }
        }
    }

    override fun sendEmailCode(code: String) {
        // 0.2.72：只在 WaitEmailCode 时调。CheckAuthenticationEmailCode 的
        // code 是 EmailAddressAuthentication，验证码变体是
        // EmailAddressAuthenticationCode（code 字段），均经 javap 核对。
        // 出错后重试要回到等邮箱验证码态，且留住脱敏邮箱与验证码长度
        // （WaitEmailCode 带数据，不能像 WaitCode 那样复位成空对象；
        // Error 里不带这些数据，靠 lastWaitEmailCode 找回来）。
        if (_authState.value is AuthState.Error) {
            _authState.value = lastWaitEmailCode ?: AuthState.WaitEmailCode("", 0)
        }
        val request = TdApi.CheckAuthenticationEmailCode()
        request.code = TdApi.EmailAddressAuthenticationCode(code)
        client?.send(request) { result ->
            if (result is TdApi.Error) {
                _authState.value = AuthState.Error(
                    (result.message ?: "").ifBlank { "验证码不正确，请重试" },
                )
            }
        }
    }

    override fun logout() {
        client?.send(TdApi.LogOut()) { }
    }

    override fun close() {
        val current = client
        client = null
        started = false
        current?.send(TdApi.Close()) { }
    }

    override fun <T : TdApi.Object> send(request: TdApi.Function<T>, onResult: (T) -> Unit) {
        val current = client ?: return
        current.send(request) { result ->
            // T 在运行时擦除为 TdApi.Object，出错时收到的 TdApi.Error 也能经此回调
            // 交给调用方（接口约定：出错时 onResult 收到 TdApi.Error）。
            @Suppress("UNCHECKED_CAST")
            onResult(result as T)
        }
    }

    override fun <T : TdApi.Object> execute(request: TdApi.Function<T>): T? {
        return try {
            Client.execute(request)
        } catch (e: Client.ExecutionException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun connectionLabel(state: TdApi.ConnectionState): String {
        return when (state) {
            is TdApi.ConnectionStateWaitingForNetwork -> "等待网络..."
            is TdApi.ConnectionStateConnectingToProxy -> "正在连接代理..."
            is TdApi.ConnectionStateConnecting -> "连接中..."
            is TdApi.ConnectionStateUpdating -> "正在刷新..."
            is TdApi.ConnectionStateReady -> ""
            else -> state.javaClass.simpleName
        }
    }
}
