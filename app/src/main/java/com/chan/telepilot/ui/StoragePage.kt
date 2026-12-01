package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 数据与存储页（0.2.5，设置 → 数据与存储，真功能）。
 * 真功能：GetStorageStatistics 显示缓存总大小/文件数/占用最多的对话
 * （分聊名从 loadChats 的缓存里查）；“清理缓存”调 OptimizeStorage
 * （size=0 删到 0 字节为止，缩略图/头像/贴纸/壁纸不删），成功 Toast
 * 告诉他清了多少、并重拉统计。
 * 媒体自动下载（0.2.5）：照片/视频/文件 × WiFi/流量 6 个开关，存 SettingsStore，
 * 真正卡在 MediaRepository.localPhotoFile 下载入口（不允许就返回 null，
 * UI 给“点按下载”手动触发）；省电模式开着时全部视为关。
 */
@Composable
fun StoragePage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stats by remember { mutableStateOf<TdApi.StorageStatistics?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var lastCleared by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    val powerSaver by settings.powerSaver.collectAsState()
    val photoWifi by settings.autoDownloadPhotoWifi.collectAsState()
    val photoCellular by settings.autoDownloadPhotoCellular.collectAsState()
    val videoWifi by settings.autoDownloadVideoWifi.collectAsState()
    val videoCellular by settings.autoDownloadVideoCellular.collectAsState()
    val fileWifi by settings.autoDownloadFileWifi.collectAsState()
    val fileCellular by settings.autoDownloadFileCellular.collectAsState()

    fun reload() {
        scope.launch {
            repository?.loadChats()
            stats = repository?.loadStorageStatistics()
        }
    }

    LaunchedEffect(repository) { reload() }

    SettingsSubPageScaffold(title = "数据与存储", onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        when (val current = stats) {
            null -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            else -> {
                SettingsGroup(title = "缓存") {
                    SettingsRow(
                        title = "缓存大小",
                        trailing = {
                            Text(
                                text = formatBytes(current.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "文件数量",
                        trailing = {
                            Text(
                                text = "${current.count} 个",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        clearing = true
                        scope.launch {
                            val result = repository.clearCache()
                            clearing = false
                            if (result != null) {
                                lastCleared = result
                                Toast.makeText(
                                    context,
                                    "已清理 ${formatBytes(result.first)}" +
                                        "（${result.second} 个文件）",
                                    Toast.LENGTH_LONG,
                                ).show()
                                reload()
                            } else {
                                Toast.makeText(context, "清理失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !clearing && current.size > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = if (clearing) "正在清理…" else "清理缓存")
                }
                val cleared = lastCleared
                if (cleared != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "上次清理：${formatBytes(cleared.first)}（${cleared.second} 个文件）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val byChat = current.byChat
                    ?.sortedByDescending { it.size }
                    ?.take(5)
                    .orEmpty()
                if (byChat.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    SettingsGroup(title = "占用最多的对话") {
                        byChat.forEachIndexed { index, entry ->
                            val title = repository.chatTitle(entry.chatId)
                                .ifEmpty { "未知对话" }
                            SettingsRow(
                                title = title,
                                subtitle = "${entry.count} 个文件",
                                trailing = {
                                    Text(
                                        text = formatBytes(entry.size),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                            if (index < byChat.size - 1) SettingsDivider()
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "媒体自动下载") {
            if (powerSaver) {
                SettingsRow(
                    title = "省电模式已开启",
                    subtitle = "自动下载已暂停，关掉省电模式恢复",
                )
                SettingsDivider()
            }
            AutoDownloadRow(
                title = "照片 · WiFi",
                checked = photoWifi,
                enabled = !powerSaver,
                onCheckedChange = { settings.setAutoDownloadPhotoWifi(it) },
            )
            SettingsDivider()
            AutoDownloadRow(
                title = "照片 · 移动数据",
                checked = photoCellular,
                enabled = !powerSaver,
                onCheckedChange = { settings.setAutoDownloadPhotoCellular(it) },
            )
            SettingsDivider()
            AutoDownloadRow(
                title = "视频 · WiFi",
                checked = videoWifi,
                enabled = !powerSaver,
                onCheckedChange = { settings.setAutoDownloadVideoWifi(it) },
            )
            SettingsDivider()
            AutoDownloadRow(
                title = "视频 · 移动数据",
                checked = videoCellular,
                enabled = !powerSaver,
                onCheckedChange = { settings.setAutoDownloadVideoCellular(it) },
            )
            SettingsDivider()
            AutoDownloadRow(
                title = "文件 · WiFi",
                checked = fileWifi,
                enabled = !powerSaver,
                onCheckedChange = { settings.setAutoDownloadFileWifi(it) },
            )
            SettingsDivider()
            AutoDownloadRow(
                title = "文件 · 移动数据",
                checked = fileCellular,
                enabled = !powerSaver,
                onCheckedChange = { settings.setAutoDownloadFileCellular(it) },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 自动下载的一行开关。 */
@Composable
private fun AutoDownloadRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingsRow(
        title = title,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
            )
        },
    )
}

/** 字节数格式化：B / KB / MB / GB，保留一位小数（GB 两位）。 */
private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    val gb = mb / 1024.0
    return "%.2f GB".format(gb)
}
