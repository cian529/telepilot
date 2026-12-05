package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.BlockedSender
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch

/**
 * 已阻止用户页（0.2.7，设置 → 隐私与安全 → 已阻止用户，真功能）。
 * - GetBlockedMessageSenders（BlockListMain）取黑名单，名字逐个补查；
 * - 点“取消阻止”走 SetMessageSenderBlockList（blockList=null 即解除），
 *   成功后本地去掉这一行。
 * 1.8.71 没有 GetBlockedUsers/BlockUser/UnblockUser，本页不做“添加阻止”
 * 入口（阻止操作在对话里做，v1 不接）。
 */
@Composable
fun BlockedUsersPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var senders by remember { mutableStateOf<List<BlockedSender>?>(null) }
    var unblocking by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(repository) {
        senders = repository?.loadBlockedSenders()
    }

    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "已阻止用户", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        val list = senders
        if (list == null) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SettingsSubPageScaffold
        }
        if (list.isEmpty()) {
            Text(
                text = "没有已阻止的用户或频道。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SettingsSubPageScaffold
        }
        SettingsGroup(title = "已阻止（${list.size}）") {
            list.forEachIndexed { index, sender ->
                val key = if (sender.userId != 0L) sender.userId else -sender.chatId
                SettingsRow(
                    title = sender.name,
                    subtitle = if (sender.userId != 0L) "用户" else "频道/群组",
                    trailing = {
                        Button(
                            onClick = {
                                unblocking = key
                                scope.launch {
                                    val ok = repository.unblockSender(sender)
                                    unblocking = null
                                    if (ok) {
                                        senders = list.filter { it != sender }
                                        Toast.makeText(
                                            context,
                                            "已取消阻止",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "取消阻止失败",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            enabled = unblocking != key,
                        ) {
                            Text(if (unblocking == key) "取消中…" else "取消阻止")
                        }
                    },
                )
                if (index < list.size - 1) SettingsDivider()
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}
