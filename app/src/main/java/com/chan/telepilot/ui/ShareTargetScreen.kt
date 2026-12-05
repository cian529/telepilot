package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chan.telepilot.PendingShare
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.ui.theme.HomeChatNameStyle
import com.chan.telepilot.ui.theme.HomePreviewStyle
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.liquidGlassRow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 分享目标选择页（0.2.7）：别的 App 分享文字/图片到 TelePilot、未指定目标聊天时，
 * 顶部显示要分享的内容摘要，下面列出聊天，点一个就发过去。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareTargetScreen(
    chats: List<ChatItem>,
    repository: ChatRepository?,
    pendingShare: PendingShare,
    onPick: (Long) -> Unit,
    onCancel: () -> Unit,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；
    // 没传时玻璃全关、界面与原来一模一样。
    settings: SettingsStore? = null,
) {
    // 0.2.61：Liquid Glass——顶栏变玻璃胶囊、聊天行变轻量玻璃行；
    // 列表是 Haze 的背景层。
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
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            // 0.2.61：顶栏变玻璃胶囊（28dp 圆角、左右各 12dp 边距，与主页顶栏
            // 胶囊同款；TopAppBar 底色开玻璃时透明、关着时原来 surface 色）。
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
                    title = { Text("分享到…") },
                    navigationIcon = {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Default.Close, contentDescription = "取消")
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
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val summary = when {
                pendingShare.text != null && pendingShare.imageUri != null ->
                    "图片 + 文字：${pendingShare.text}"
                pendingShare.text != null -> pendingShare.text
                else -> "图片"
            }
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize().then(
                    if (liquidGlass) Modifier.haze(hazeState) else Modifier,
                ),
            ) {
                items(chats, key = { it.id }) { chat ->
                    // 0.2.61：聊天行变轻量玻璃行（外 padding 12dp/4dp + 内 padding
                    // 12dp/8dp，与主页聊天行同款口径）；关着时 modifier 与原来一模一样。
                    Row(
                        modifier = if (liquidGlass) {
                            Modifier.fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .liquidGlassRow(isDark, enabled = true)
                                .clickable { onPick(chat.id) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        } else {
                            Modifier.fillMaxWidth()
                                .clickable { onPick(chat.id) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (repository != null) {
                            AvatarImage(chat = chat, repository = repository, size = 48.dp)
                        } else {
                            AvatarImage(
                                file = null,
                                name = chat.title,
                                isDeleted = chat.isDeletedAccount,
                                size = 48.dp,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                // 0.2.42：已删号的对话显示“已删除账号”（本页无 AppText，
                                // 与本页其他文案一样用中文硬编码）。
                                text = if (chat.isDeletedAccount) "已删除账号" else chat.title,
                                style = HomeChatNameStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (chat.lastMessageText.isNotEmpty()) {
                                Text(
                                    text = chat.lastMessageText,
                                    style = HomePreviewStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
