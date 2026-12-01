package com.chan.telepilot.tdlib

import android.content.Context
import com.chan.telepilot.data.AccountStore
import com.chan.telepilot.data.TdLibAccount
import com.chan.telepilot.diagnostics.CrashLogger
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi

/**
 * TDLib 多账号管理（契约里的公开 API，签名不许改）。
 *
 * - 一个账号一个 [TdLibClientImpl] 实例，数据库目录 filesDir/tdlib-<accountId>。
 * - 切换账号不关闭旧实例，只切 activeAccountId；removeAccount 时 close 对应
 *   Client 并删它的数据库目录。
 * - 登录成功（Ready）后用 GetMe 回填账号的手机号/显示名到 AccountStore。
 *
 * api_id / api_hash 只留在这里，不写进其他文件、日志或回报。
 */
object TdLibConfig {
    const val API_ID = 38067533
    const val API_HASH = "a85686e9682a3b10405c4650f1de21f9"
    const val USE_TEST_DC = false
    const val APP_VERSION = "0.2.8"
}

class TdLibManager(context: Context) {

    private val appContext = context.applicationContext
    private val accountStore = AccountStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val clients = mutableMapOf<String, TdLibClientImpl>()

    private val _accounts = MutableStateFlow(accountStore.load())
    val accounts: StateFlow<List<TdLibAccount>> = _accounts.asStateFlow()

    /**
     * 名称颜色候选（0.2.7，UpdateAccentColors / UpdateProfileAccentColors）。
     * TDLib 没有 GetAccentColors 这类拉取函数，颜色表只能靠登录后推来的更新；
     * 这里在全局更新订阅里缓存（只收当前激活账号的），名称颜色页直接读，
     * 不用等页面打开时再碰运气。登录前为空，页面显示“正在加载…”。
     */
    private val _accentColors = MutableStateFlow<List<TdApi.AccentColor>>(emptyList())
    val accentColors: StateFlow<List<TdApi.AccentColor>> = _accentColors.asStateFlow()
    private val _profileAccentColors =
        MutableStateFlow<List<TdApi.ProfileAccentColor>>(emptyList())
    val profileAccentColors: StateFlow<List<TdApi.ProfileAccentColor>> =
        _profileAccentColors.asStateFlow()

    private val _activeAccountId = MutableStateFlow<String?>(accountStore.loadActiveId())
    val activeAccountId: StateFlow<String?> = _activeAccountId.asStateFlow()

    @Volatile
    private var started = false

    fun activeClient(): TdLibClient? {
        val id = _activeAccountId.value ?: return null
        return clientFor(id)
    }

    fun clientFor(accountId: String): TdLibClient? {
        synchronized(clients) {
            return clients[accountId]
        }
    }

    /** 新建账号（生成 id、持久化、创建并启动它的 Client），返回新账号。 */
    fun addAccount(): TdLibAccount {
        val account = TdLibAccount(
            id = UUID.randomUUID().toString(),
            phone = "",
            displayName = "新账号",
        )
        accountStore.add(account)
        _accounts.value = accountStore.load()
        _activeAccountId.value = account.id
        accountStore.setActive(account.id)
        ensureClient(account.id).start()
        return account
    }

    fun switchAccount(id: String) {
        if (id == _activeAccountId.value) return
        if (_accounts.value.none { it.id == id }) return
        _activeAccountId.value = id
        accountStore.setActive(id)
        ensureClient(id).start()
    }

    fun removeAccount(id: String) {
        val impl = synchronized(clients) { clients.remove(id) }
        impl?.close()
        File(appContext.filesDir, "tdlib-$id").deleteRecursively()
        accountStore.remove(id)
        val remaining = accountStore.load()
        _accounts.value = remaining
        if (_activeAccountId.value == id) {
            if (remaining.isNotEmpty()) {
                val next = remaining.first().id
                _activeAccountId.value = next
                accountStore.setActive(next)
                ensureClient(next).start()
            } else {
                // 删光了：新建一个空账号回到登录页（登录页总要有一个 Client 可用）。
                addAccount()
            }
        }
    }

    /** 启动当前账号的 Client（Application.onCreate 调一次）。 */
    fun start() {
        if (started) return
        started = true
        try {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
        } catch (e: Exception) {
            // 日志级别设不上不影响登录流程。
        }
        val stored = accountStore.load()
        _accounts.value = stored
        val active = accountStore.loadActiveId()
            ?.takeIf { id -> stored.any { it.id == id } }
            ?: stored.firstOrNull()?.id
        if (active == null) {
            addAccount()
        } else {
            _activeAccountId.value = active
            accountStore.setActive(active)
            ensureClient(active).start()
        }
    }

    /** 取到已有的 Client，没有就新建一个（并订阅它的更新，等 Ready 后回填账号信息）。 */
    private fun ensureClient(accountId: String): TdLibClientImpl {
        synchronized(clients) {
            return clients.getOrPut(accountId) {
                val impl = TdLibClientImpl(
                    accountId = accountId,
                    databaseDir = File(appContext.filesDir, "tdlib-$accountId"),
                )
                scope.launch {
                    // 0.2.15：更新处理里抛异常不能悄悄杀掉这个收集器（SupervisorJob
                    // 下只死这一个协程，账号信息/名称颜色表再也不更新），逐条接住记日志。
                    impl.updates.collect { update ->
                        try {
                            if (update is TdApi.UpdateAuthorizationState &&
                                update.authorizationState is TdApi.AuthorizationStateReady
                            ) {
                                fillAccountInfo(accountId, impl)
                            }
                            // 0.2.7：名称颜色表只收激活账号的（多账号切换时别串）。
                            if (accountId == _activeAccountId.value) {
                                if (update is TdApi.UpdateAccentColors) {
                                    _accentColors.value = update.colors?.toList() ?: emptyList()
                                }
                                if (update is TdApi.UpdateProfileAccentColors) {
                                    _profileAccentColors.value =
                                        update.colors?.toList() ?: emptyList()
                                }
                            }
                        } catch (e: CancellationException) {
                            // 0.2.16：正常取消不记日志、不吞掉。
                            throw e
                        } catch (e: Exception) {
                            CrashLogger.log(
                                "TdLibManager updates threw: ${e::class.simpleName}: ${e.message}",
                            )
                        }
                    }
                }
                impl
            }
        }
    }

    /** Ready 后用 GetMe 回填该账号的手机号与显示名（只写非空值）。 */
    private fun fillAccountInfo(accountId: String, client: TdLibClient) {
        client.send(TdApi.GetMe()) { user ->
            val obj = user as TdApi.Object
            if (obj is TdApi.Error) return@send
            val me = obj as TdApi.User
            val name = listOf(me.firstName, me.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .trim()
            accountStore.update(
                id = accountId,
                phone = me.phoneNumber.ifBlank { null },
                displayName = name.ifBlank { null },
            )
            _accounts.value = accountStore.load()
        }
    }
}
