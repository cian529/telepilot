package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.BuildConfig
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.ChatType
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.ui.theme.appBackground

/**
 * 个人资料页（0.2.1，底部导航“个人资料”tab）。
 * 当前账号取自 manager.accounts + activeAccountId（手机号/显示名）；
 * 头像/名字/电话优先用 repository.loadMe()（需 activeClient，为空时只显示账号信息）。
 */
@Composable
fun ProfileScreen(
    manager: TdLibManager,
    onOpenAccounts: () -> Unit,
) {
    val accounts by manager.accounts.collectAsState()
    val activeId by manager.activeAccountId.collectAsState()
    val account = accounts.firstOrNull { it.id == activeId } ?: accounts.firstOrNull()

    val client = manager.activeClient()
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    var me by remember { mutableStateOf<ContactItem?>(null) }

    LaunchedEffect(repository) {
        me = repository?.loadMe()
    }

    val displayName = me?.name?.takeIf { it.isNotBlank() }
        ?: account?.displayName?.takeIf { it.isNotBlank() }
        ?: "未登录"
    val phone = me?.phone?.takeIf { it.isNotBlank() }
        ?: account?.phone?.takeIf { it.isNotBlank() }
        ?: ""
    val avatarChat = me?.let {
        ChatItem(
            id = it.userId,
            title = it.name,
            lastMessageText = "",
            lastMessageTime = 0,
            unreadCount = 0,
            avatarFileId = it.avatarFileId,
            isChannel = false,
            type = if (it.isBot) ChatType.Bot else ChatType.Private,
            isContact = true,
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().appBackground().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(48.dp))
        if (repository != null && avatarChat != null) {
            AvatarImage(chat = avatarChat, repository = repository, size = 96.dp)
        } else {
            AvatarImage(file = null, name = displayName, size = 96.dp)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = displayName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (phone.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = phone,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(32.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(onClick = onOpenAccounts)
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "切换账号",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "关于",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "TelePilot ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "第三方 Telegram 客户端，全功能免费、无广告。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
