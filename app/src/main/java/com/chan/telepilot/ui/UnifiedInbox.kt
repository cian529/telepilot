package com.chan.telepilot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.TdLibAccount
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 0.2.67：四号统一收件箱。
 *
 * - 开关开着时，每个账号一个 ChatRepository（与主页当前号的仓库、底部导航
 *   的 navRepository 同款做法，各自订阅自己 Client 的 updates，互不干扰），
 *   各号的 chats 流 combine 后按最后消息时间倒序合并成一个列表。
 * - 每个账号的色点按它在账号列表里的顺序取（蓝/绿/紫/橙），顺序是
 *   AccountStore 的存入顺序，重启不变；抽屉里账号的排列是“当前号置顶+
 *   其余原顺序”，色点与抽屉顺序对不上时以行上的小头像为准。
 * - 未就绪的号：startAccountClient（幂等、常驻，与抽屉/头像加载器同口径）
 *   后立刻拉一次（已就绪的号一次就出列表）；没就绪时 GetChats 直接回
 *   Error、仓库不写列表，等 authState 到 Ready（30 秒超时）再补拉一次。
 *   补拉之后新消息靠仓库自己的 updates 流（UpdateNewChat /
 *   UpdateChatLastMessage 都会刷新列表），不用轮询。
 * - 开关关掉 / 账号删掉 / 离开列表页时仓库全部 close（取消各自的 scope，
 *   不留后台订阅）。合并不在 UI 线程调 TDLib 请求，只读各仓库已有的流。
 */

/** 账号色点调色板（按账号在列表里的顺序取，4 个号正好一色一个）。 */
private val AccountPalette = listOf(
    Color(0xFF5288C1), // 蓝：CianGram 主色
    Color(0xFF43A047), // 绿
    Color(0xFF7E57C2), // 紫
    Color(0xFFEF6C00), // 橙
)

/** 账号的色点颜色（accountId 不在列表里时按第一个算，绝不崩）。 */
fun accountColorFor(accounts: List<TdLibAccount>, accountId: String): Color {
    val index = accounts.indexOfFirst { it.id == accountId }.takeIf { it >= 0 } ?: 0
    return AccountPalette[index % AccountPalette.size]
}

/** 统一收件箱的状态：合并后的对话 + 每号的仓库（行头像/长按操作按号取）。 */
data class UnifiedInboxState(
    val chats: List<ChatItem>,
    val repositories: Map<String, ChatRepository>,
)

@Composable
fun rememberUnifiedInbox(
    manager: TdLibManager,
    enabled: Boolean,
): UnifiedInboxState {
    val accounts by manager.accounts.collectAsState()
    // 只按 id 列表作 effect 的 key：fillAccountInfo 回填名字/手机号会换
    // 账号对象（新实例），但 id 不变，不应因此重建全部仓库。
    val accountIds = remember(accounts) { accounts.map { it.id } }
    val scope = rememberCoroutineScope()
    // 每号一个仓库（remember 存着，composition 换 client 时不丢）。
    val repos = remember { mutableMapOf<String, ChatRepository>() }
    // 仓库集合变了就重算 combine（DisposableEffect 里改完 bump 一下）。
    var repoVersion by remember { mutableStateOf(0) }

    DisposableEffect(accountIds, enabled) {
        if (enabled) {
            for (account in accounts) {
                // 没 Client 的号先启动（幂等、常驻）；建完 clientFor 一定非空。
                manager.startAccountClient(account.id)
                val client = manager.clientFor(account.id) ?: continue
                if (account.id !in repos) {
                    val repo = ChatRepository(client)
                    repos[account.id] = repo
                    repo.loadChats()
                    if (client.authState.value !is AuthState.Ready) {
                        // 未就绪：首拉已失败（列表还是空的），等 Ready 再补拉一次。
                        scope.launch {
                            val ready = withTimeoutOrNull(30_000) {
                                client.authState.first { it is AuthState.Ready }
                            } != null
                            if (ready) repo.loadChats()
                        }
                    }
                }
            }
            // 删掉的号清掉它的仓库（不留后台订阅）。
            val stale = repos.keys - accountIds.toSet()
            for (id in stale) repos.remove(id)?.close()
            repoVersion++
        }
        onDispose {
            repos.values.forEach { it.close() }
            repos.clear()
            repoVersion++
        }
    }

    val mergedChats by remember(repoVersion) {
        val flows = repos.values.map { it.chats }
        if (flows.isEmpty()) {
            MutableStateFlow(emptyList())
        } else {
            combine(flows) { lists ->
                lists.flatMap { it }
                    .sortedWith(
                        compareByDescending<ChatItem> { it.lastMessageTime }
                            .thenByDescending { it.id },
                    )
            }
        }
    }.collectAsState(initial = emptyList())

    return UnifiedInboxState(
        chats = mergedChats,
        repositories = repos.toMap(),
    )
}

/** 0.2.68 一键已读的结果。 */
data class MarkAllReadResult(
    val marked: Int,
    val failed: Int,
    /** 未就绪被跳过的账号数（用户可等就绪后再次点按）。 */
    val skippedAccounts: Int,
)

/**
 * 0.2.68：一键已读——逐号逐会话清未读。
 * 未就绪的号跳过（不卡死、不重试，等就绪后用户再点一次）；就绪的号走
 * 各号仓库的 markAllChatsRead。调用方在后台协程里跑，不要在 UI 线程调。
 */
suspend fun markAllUnifiedRead(
    manager: TdLibManager,
    repositories: Map<String, ChatRepository>,
): MarkAllReadResult {
    var marked = 0
    var failed = 0
    var skipped = 0
    for ((accountId, repo) in repositories) {
        val client = manager.clientFor(accountId)
        if (client == null || client.authState.value !is AuthState.Ready) {
            skipped++
            CrashLogger.log("MarkAllRead skip account=$accountId not ready")
            continue
        }
        val (m, f) = repo.markAllChatsRead()
        marked += m
        failed += f
    }
    CrashLogger.log(
        "MarkAllRead unified marked=$marked failed=$failed skippedAccounts=$skipped",
    )
    return MarkAllReadResult(marked, failed, skipped)
}
