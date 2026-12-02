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

    /**
     * 启动指定账号的 Client（0.2.33：账号页头像用）。
     * 幂等：已有 Client 直接调 start()（TdLibClientImpl.start 有 started 守卫），
     * 没有就新建（ensureClient）再启动；启动后常驻 clients map，与“切换账号
     * 不关闭旧实例”一致。调用方在后台线程调，别在主线程等它回来。
     */
    fun startAccountClient(accountId: String) {
        ensureClient(accountId).start()
    }

    /** 新建账号（生成 id、持久化、创建并启动它的 Client），返回新账号。 */
    fun addAccount(): TdLibAccount {
        val account = TdLibAccount(
            id = UUID.randomUUID().toString(),
            phone = "",
            displayName = "新账号",
        )
        // 0.2.18：切走之前记下正在用的账号——新账号登录页要有回退路。
        // 记在 AccountStore 里（不只放内存）：用户在登录页杀掉 App 重进，
        // start() 也能靠它/靠手机号判断回到已登录账号，而不是死在登录页。
        accountStore.setReturnToId(_activeAccountId.value)
        accountStore.add(account)
        _accounts.value = accountStore.load()
        _activeAccountId.value = account.id
        accountStore.setActive(account.id)
        ensureClient(account.id).start()
        return account
    }

    /**
     * 从登录页逃生（0.2.18）：切到另一个已登录过的账号。
     * 适用：添加账号后停在登录页、点返回/取消，或重进 App 时当前账号
     * 是个从没登上过的空账号；也适用当前账号自己被登出（会话过期）
     * 但还有别的已登录账号。成功返回 true（已切走，调用方直接走人）；
     * 没有可切的账号返回 false（首登：调用方放行系统返回，退出应用）。
     * 当前账号要是个从没登上过的空账号，回去后把它删掉（删它的
     * tdlib-<id> 数据库目录，免得账号列表里一直挂个“新账号”幽灵）；
     * 当前账号登上过（只是被登出了），留着不删——用户以后还可能登回来。
     * 删的时候当前账号已经切走，removeAccount 不会再乱切指针。
     */
    fun escapeFromLogin(): Boolean {
        val currentId = _activeAccountId.value ?: return false
        val accounts = accountStore.load()
        val current = accounts.firstOrNull { it.id == currentId }
        val targetId = accountStore.loadReturnToId()
            ?.takeIf { id -> id != currentId && accounts.any { it.id == id } }
            ?: accounts.firstOrNull { it.id != currentId && it.phone.isNotBlank() }?.id
            ?: return false
        accountStore.setReturnToId(null)
        switchAccount(targetId)
        if (current == null || current.phone.isBlank()) {
            // 先切走再删空账号：removeAccount 见删的不是当前账号就不动指针。
            removeAccount(currentId)
        }
        return true
    }

    /** 登录页能不能逃生（MainActivity 据此决定要不要拦截系统返回键）。 */
    fun canEscapeFromLogin(): Boolean {
        val currentId = _activeAccountId.value ?: return false
        val accounts = accountStore.load()
        return accountStore.loadReturnToId()
            ?.takeIf { id -> id != currentId && accounts.any { it.id == id } } != null ||
            accounts.any { it.id != currentId && it.phone.isNotBlank() }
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
        val storedActive = accountStore.loadActiveId()
            ?.takeIf { id -> stored.any { it.id == id } }
        // 0.2.18：启动恢复——当前指针要是个从没登上过的空账号（手机号为空），
        // 而列表里有已登录过的账号（手机号非空），优先回到已登录账号。
        // 覆盖“在登录页杀掉 App 重进死在登录页”：旧会话的 tdlib-<id>
        // 数据库目录还在（只有 removeAccount 会删），切回去即 Ready，不用重登。
        // 空账号留在列表里不删：用户可能还想接着加它，点它会再进登录页，
        // 那时返回键已能逃生（escapeFromLogin）。
        val active = if (storedActive != null &&
            stored.firstOrNull { it.id == storedActive }?.phone.isNullOrBlank() == true
        ) {
            // 当前指针是个从没登上过的空账号：先回 addAccount 时记下的
            // 那个账号（须还在列表里且登上过），没有再取第一个已登录账号。
            accountStore.loadReturnToId()
                ?.takeIf { id ->
                    id != storedActive &&
                        stored.any { it.id == id && it.phone.isNotBlank() }
                }
                ?: stored.firstOrNull { it.phone.isNotBlank() }?.id
                ?: storedActive
        } else {
            storedActive ?: stored.firstOrNull()?.id
        }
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
