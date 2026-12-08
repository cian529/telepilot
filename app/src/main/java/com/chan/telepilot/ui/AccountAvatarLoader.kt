package com.chan.telepilot.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.data.TdLibAccount
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 多账号真实头像共享加载器（0.2.66，抽屉头像 bug 的根因修复）。
 *
 * 根因（0.2.65 抽屉真机验证：只有当前号出照片，其余 3 个号全是首字母占位）：
 * 1. ModalNavigationDrawer 的 drawerContent 在主页组合时就 eager 组合，
 *    不是打开抽屉时才组合；头像 LaunchedEffect(accounts) 只在那时跑一次。
 * 2. startAccountClient() 是异步的：TdLibClientImpl.start() 只
 *    Client.create(...) 就返回，AuthorizationStateReady 几秒后才到；代码
 *    紧接着调 ownAvatarFile() → GetMe()，未就绪的 Client 上 TDLib 直接回
 *    TdApi.Error → null 入 map。当前号的 Client 早已启动并就绪，所以只有
 *    它出头像；其余 3 个号全是快失败的 null。
 * 3. 再也没有重触发：effect 只 key 了 accounts；fillAccountInfo() 给早就
 *    登好的号回填的手机号/名字与 store 里已有的完全一样，MutableStateFlow
 *    判等不发射 → effect 永不重跑；抽屉反复开关也不重组，null 永久残留。
 * 4. 未读角标能出来是时序运气：未读循环慢（每号一次 loadChatListOnce
 *    网络往返），轮到后 3 个号时它们的 Client 刚好已就绪。账号页 0.2.33
 *    能出头像也是同理：进页时组合是新鲜的、Client 早已就绪；账号页在
 *    启动后立刻打开时同样会撞上这个竞态，所以两处共用这一个加载器。
 *
 * 修法（缺一不可）：
 * - 每号先等 authState 到 Ready（30 秒超时）再调 ownAvatarFile()，不等
 *   就绪绝不取头像；
 * - 每号并发加载、逐个增量写入 map（已加载的头像不闪回占位、不等整轮跑完）；
 * - 调用方传 refreshKey：抽屉每次打开都重跑一轮（enabled = isOpen，
 *   关着不跑），之前失败的这次能补回来；账号页每次进页组合新鲜，本来就会跑。
 */
@Composable
fun rememberAccountAvatars(
    manager: TdLibManager,
    accounts: List<TdLibAccount>,
    enabled: Boolean = true,
    refreshKey: Any? = null,
): Map<String, File?> {
    var avatarByAccount by remember { mutableStateOf<Map<String, File?>>(emptyMap()) }
    LaunchedEffect(accounts, refreshKey) {
        if (!enabled) return@LaunchedEffect
        for (account in accounts) {
            // 已加载过的跳过（重跑只补没出来的，不闪回占位）。
            if (avatarByAccount[account.id] != null) continue
            launch {
                manager.startAccountClient(account.id)
                val client = manager.clientFor(account.id)
                if (client == null) {
                    Log.d("AccountAvatar", "no client for ${account.phone}")
                    return@launch
                }
                val repo = ChatRepository(client)
                try {
                    // start() 是异步的：必须等 Ready 再 GetMe，否则直接报 Error。
                    val ready = withTimeoutOrNull(30_000) {
                        client.authState.first { it is AuthState.Ready }
                    } != null
                    if (!ready) {
                        Log.d("AccountAvatar", "not ready in 30s: ${account.phone}")
                        return@launch
                    }
                    val file = withTimeoutOrNull(20_000) { repo.ownAvatarFile() }
                    if (file != null) {
                        avatarByAccount = avatarByAccount + (account.id to file)
                    } else {
                        Log.d("AccountAvatar", "avatar null after ready: ${account.phone}")
                    }
                } catch (_: Exception) {
                    // 下不到就不显示头像，不阻塞其他账号。
                } finally {
                    repo.close()
                }
            }
        }
    }
    return avatarByAccount
}
