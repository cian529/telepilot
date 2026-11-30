package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.ui.theme.SectionLabelStyle

/**
 * 设置页里的账号分区（SettingsScreen 内部调用）。
 *
 * 当前账号行：手机号 + 显示名，点整行（或“切换账号”）调 onOpenAccounts
 * 打开账号管理页；“添加账号”按钮调 onAddAccount（由 MainActivity
 * 接管：新建账号并进登录流程）。
 * 尚无账号时显示“未登录”，只留添加账号按钮。
 */
@Composable
fun AccountsSection(
    manager: TdLibManager,
    onAddAccount: () -> Unit,
    onOpenAccounts: () -> Unit,
) {
    val accounts by manager.accounts.collectAsState()
    val activeAccountId by manager.activeAccountId.collectAsState()
    val activeAccount = accounts.firstOrNull { it.id == activeAccountId }
        ?: accounts.firstOrNull()

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "账号",
            style = SectionLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAccounts)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeAccount?.phone ?: "未登录",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (activeAccount != null && activeAccount.displayName.isNotBlank()) {
                        Text(
                            text = activeAccount.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (activeAccount == null) {
                        Text(
                            text = "添加一个 Telegram 账号开始使用",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = "切换账号",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "切换账号",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onAddAccount,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = "添加账号")
        }
    }
}
