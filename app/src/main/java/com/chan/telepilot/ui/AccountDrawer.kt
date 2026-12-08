package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import java.io.File
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 0.2.65：主页侧边抽屉切号（ModalNavigationDrawer 的 drawerContent）。
 *
 * - 全部账号竖排：头像 + 名字 + 未读角标，当前账号置顶高亮（secondaryContainer 底 + ✓）。
 * - 点别的账号：manager.switchAccount(id) 直接切（MainActivity 按
 *   activeAccountId 重取 client，主页整体重组到新账号），再关抽屉。
 * - 未读角标与真实头像照 AccountsScreen 的模式（0.2.8 / 0.2.29 / 0.2.33）：
 *   进抽屉时对每个账号起 Client（startAccountClient，幂等、常驻），
 *   未读是 loadChatListOnce 求和，头像是 ownAvatarFile（GetMe → 小图下载）。
 * - 抽屉里不用任何 Haze / LiquidGlassBox：抽屉是覆盖在主页上的层，
 *   不进列表的 Haze 源，也不在里面画 hazeChild（Haze 1.1.0 禁止同 state
 *   源后代）。玻璃开关关着时抽屉就是标准 Material 抽屉，与原来一模一样。
 * - 底部“管理账号”进原有 AccountsScreen（增删账号仍在那里做）。
 */
@Composable
fun AccountDrawerContent(
    manager: TdLibManager,
    onOpenAccounts: () -> Unit,
    onCloseDrawer: () -> Unit,
) {
    val accounts by manager.accounts.collectAsState()
    val activeAccountId by manager.activeAccountId.collectAsState()
    // 0.2.8：每账号未读角标——对每个已有 Client 的账号拉一次主列表求未读总数。
    var unreadByAccount by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(accounts) {
        val map = mutableMapOf<String, Int>()
        for (account in accounts) {
            val client = manager.clientFor(account.id) ?: continue
            val repo = ChatRepository(client)
            try {
                val chats = repo.loadChatListOnce()
                map[account.id] = chats.sumOf { it.unreadCount }
            } catch (_: Exception) {
                // 拉不到就不显示角标，不阻塞抽屉。
            } finally {
                repo.close()
            }
        }
        unreadByAccount = map
    }
    // 0.2.29 / 0.2.33：每账号真实头像——先给每个账号起 Client 再取自己的头像小图。
    var avatarByAccount by remember { mutableStateOf<Map<String, File?>>(emptyMap()) }
    LaunchedEffect(accounts) {
        val map = mutableMapOf<String, File?>()
        for (account in accounts) {
            manager.startAccountClient(account.id)
            val client = manager.clientFor(account.id) ?: continue
            val repo = ChatRepository(client)
            try {
                map[account.id] = withTimeoutOrNull(20_000) { repo.ownAvatarFile() }
            } catch (_: Exception) {
                // 下不到就不显示头像，不阻塞抽屉。
            } finally {
                repo.close()
            }
        }
        avatarByAccount = map
    }
    // 当前账号置顶、其余按原顺序。
    val ordered = remember(accounts, activeAccountId) {
        val active = accounts.firstOrNull { it.id == activeAccountId }
        listOfNotNull(active) + accounts.filter { it.id != activeAccountId }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 12.dp),
    ) {
        Text(
            text = "切换账号",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(ordered, key = { it.id }) { account ->
                val isActive = account.id == activeAccountId
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isActive) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent,
                        )
                        .clickable {
                            if (!isActive) manager.switchAccount(account.id)
                            onCloseDrawer()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarImage(
                        file = avatarByAccount[account.id],
                        name = account.displayName.ifBlank { account.phone },
                        size = 48.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.displayName.ifBlank { account.phone },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (account.displayName.isNotBlank()) {
                            Text(
                                text = account.phone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "当前账号",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    val unread = unreadByAccount[account.id] ?: 0
                    if (unread > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(if (unread > 99) "99+" else unread.toString())
                        }
                    }
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
        Row(
            modifier = Modifier.fillMaxWidth()
                .clickable {
                    onCloseDrawer()
                    onOpenAccounts()
                }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "管理账号",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
