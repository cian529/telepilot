package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
        modifier = Modifier.fillMaxSize().appBackground().padding(horizontal = 16.dp),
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
        // 0.2.2：分组卡片样式（与设置页一致），行内用细线分隔。
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                SettingsRow(
                    title = "切换账号",
                    onClick = onOpenAccounts,
                    trailing = {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                SettingsDivider()
                SettingsRow(
                    title = "关于",
                    trailing = {
                        Text(
                            text = "TelePilot ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "第三方 Telegram 客户端，全功能免费、无广告。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}
