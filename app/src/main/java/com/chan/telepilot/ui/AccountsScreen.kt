package com.chan.telepilot.ui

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.data.TdLibAccount
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.ui.theme.liquidGlassRow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 账号管理页（MainActivity 的 Screen.Accounts）。
 *
 * - 点一行：manager.switchAccount(id)，切换后调 onBack() 回聊天列表。
 * - 每行右侧删除按钮：先弹二次确认对话框，确认后调
 *   manager.removeAccount(id)；去向按删除后的账号状态决定：
 *   · 删的是当前账号、还剩其他账号 → 切到剩余账号（若核心层还没切，
 *     这里补调 switchAccount(剩余第一个)），再 onBack() 回聊天列表；
 *   · 删后一个账号都不剩 → onBack()，根路由见无可用账号会进登录页；
 *   · 删的不是当前账号 → 留在本页。
 *   注意：removeAccount 可能是异步更新 accounts StateFlow，所以
 *   剩余列表用 `manager.accounts.value` 再滤掉刚删的 id 来算，
 *   不只依赖收集到的旧快照。
 * - “添加账号”按钮：调 onAddAccount（由 MainActivity 接管：
 *   新建账号并进登录流程），本页不直接调 manager.addAccount()。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    manager: TdLibManager,
    onBack: () -> Unit,
    onAddAccount: () -> Unit,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；
    // 没传时玻璃全关、界面与原来一模一样。
    settings: SettingsStore? = null,
) {
    val accounts by manager.accounts.collectAsState()
    val activeAccountId by manager.activeAccountId.collectAsState()
    var accountToDelete by remember { mutableStateOf<TdLibAccount?>(null) }
    // 0.2.61：Liquid Glass——顶栏变玻璃胶囊、账号行变轻量玻璃行、
    // 删除确认弹窗变玻璃弹窗；列表是 Haze 的背景层。
    // 0.2.62：兜底 flow 必须无条件 remember——0.2.61 的条件调用 hooks，
    // settings 一旦在 null / 非 null 之间翻一次，Compose 槽位就错位闪退。
    val fallbackLiquidGlass = remember { MutableStateFlow(false) }
    val fallbackPowerSaver = remember { MutableStateFlow(false) }
    val liquidGlass by (settings?.liquidGlassEnabled ?: fallbackLiquidGlass)
        .collectAsState()
    val powerSaver by (settings?.powerSaver ?: fallbackPowerSaver)
        .collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hazeState = remember { HazeState() }
    // 0.2.8：每账号未读角标——进页时对每个已有 Client 的账号拉一次主列表
    // 求未读总数（loadChatListOnce 一次性拉取，不挂流；没启动过的账号
    // 没有 Client，角标不显示——切过去启动后才有数）。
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
                // 拉不到就不显示角标，不阻塞页面。
            } finally {
                repo.close()
            }
        }
        unreadByAccount = map
    }
    // 0.2.29：每账号真实头像——进页时用各账号自己的 Client 取自己的头像小图
    // （ownAvatarFile：GetMe → profilePhoto.small → DownloadFile；没头像或
    // 下不到返回 null，不阻塞页面）。0.2.33：进页先给每个账号起 Client
    // （startAccountClient，幂等、常驻）——0.2.29 没启动过的账号没有 Client，
    // 直接跳过画占位，3 个号的头像才一直出不来。加载中先显示占位，下载完换真实头像。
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
                // 下不到就不显示头像，不阻塞页面。
            } finally {
                repo.close()
            }
        }
        avatarByAccount = map
    }

    Scaffold(
        topBar = {
            // 0.2.61：顶栏变玻璃胶囊（56dp 高、28dp 圆角、左右各 12dp 边距，
            // 与主页顶栏胶囊同款；TopAppBar 底色开玻璃时透明、关着时原来 surface 色）。
            LiquidGlassBox(
                hazeState = hazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
                    .then(
                        if (liquidGlass) Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        else Modifier,
                    ),
            ) {
                TopAppBar(
                    title = { Text(text = "账号管理") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surface,
                    ),
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .then(if (liquidGlass) Modifier.haze(hazeState) else Modifier),
        ) {
            if (accounts.isEmpty()) {
                item {
                    Text(
                        text = "暂无账号",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    )
                }
            }
            items(accounts, key = { it.id }) { account ->
                val isActive = account.id == activeAccountId
                // 0.2.61：账号行变轻量玻璃行（外 padding 12dp/4dp + 内 padding 12dp/8dp，
                // 与主页聊天行同款口径）；关着时 modifier 与原来一模一样。
                Row(
                    modifier = if (liquidGlass) {
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .liquidGlassRow(isDark, enabled = true)
                            .clickable {
                                if (!isActive) manager.switchAccount(account.id)
                                // 切换后回聊天列表（已是当前账号也直接回去）。
                                onBack()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    } else {
                        Modifier.fillMaxWidth()
                            .clickable {
                                if (!isActive) manager.switchAccount(account.id)
                                // 切换后回聊天列表（已是当前账号也直接回去）。
                                onBack()
                            }
                            .padding(vertical = 12.dp)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 0.2.29：真实头像（有图显示图；没图/加载中/下载失败时
                    // AvatarImage 画首字母占位）。名字空时用手机号当名字。
                    AvatarImage(
                        file = avatarByAccount[account.id],
                        name = account.displayName.ifBlank { account.phone },
                        size = 40.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = account.phone,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (account.displayName.isNotBlank()) {
                            Text(
                                text = account.displayName,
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
                    // 0.2.8：未读角标（有未读才显示）。
                    val unread = unreadByAccount[account.id] ?: 0
                    if (unread > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(if (unread > 99) "99+" else unread.toString())
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    IconButton(onClick = { accountToDelete = account }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "删除账号",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAddAccount,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "添加账号")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val deleting = accountToDelete
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            // 0.2.61：删除确认弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark)
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(text = "删除账号") },
            text = {
                if (liquidGlass) DialogBlurBehindEffect()
                Text(
                    text = "确定删除 ${deleting.phone} 吗？该账号的本地聊天数据也会一并删除。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val wasActive = deleting.id == activeAccountId
                        accountToDelete = null
                        manager.removeAccount(deleting.id)
                        // 按删除后的账号状态决定去向（见文件头注释）。
                        val remaining = manager.accounts.value
                            .filter { it.id != deleting.id }
                        if (remaining.isEmpty()) {
                            // 无账号了：回根，根路由见无可用账号会进登录页。
                            onBack()
                        } else if (wasActive) {
                            // 删的是当前账号：若核心层还没切到剩余账号，这里补切。
                            val newActive = manager.activeAccountId.value
                            if (newActive == null || newActive == deleting.id) {
                                manager.switchAccount(remaining.first().id)
                            }
                            onBack()
                        }
                        // 删的不是当前账号：留在本页。
                    },
                ) {
                    Text(text = "删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) {
                    Text(text = "取消")
                }
            },
        )
    }
}
