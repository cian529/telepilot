package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.TdLibAccount
import com.chan.telepilot.tdlib.TdLibManager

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
) {
    val accounts by manager.accounts.collectAsState()
    val activeAccountId by manager.activeAccountId.collectAsState()
    var accountToDelete by remember { mutableStateOf<TdLibAccount?>(null) }

    Scaffold(
        topBar = {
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
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!isActive) manager.switchAccount(account.id)
                            // 切换后回聊天列表（已是当前账号也直接回去）。
                            onBack()
                        }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 头像占位：显示名首字，名字空时用手机号末 2 位。
                    val initial = account.displayName.firstOrNull()?.toString()
                        ?: account.phone.takeLast(2)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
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
            title = { Text(text = "删除账号") },
            text = {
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
