package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.chan.telepilot.data.NetworkUsageData
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 数据与存储页（0.2.8 重写，官方结构）。
 * 存储使用情况（GetStorageStatistics + 清理缓存）；
 * 流量使用情况（GetNetworkStatistics 累计发送/接收 + 按类型分 + 重置）；
 * 自动下载媒体文件（移动数据 / Wi-Fi / 漫游 × 图片/视频/文件 + 每类型大小上限）；
 * 保存到相册（私聊/群组/频道：下载时经 MediaStore 另存一份）；
 * 在线播放（启用流式/缓存流式/全部流式——接视频点按用系统播放器打开；
 * MKV 无播放器支持，标即将推出）；
 * 通话（节省通话时的数据流量——只存偏好，通话功能即将推出）；
 * 代理（代理设置页）；删除所有的云草稿（ClearAllDraftMessages）。
 */
@Composable
fun StoragePage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenProxy: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stats by remember { mutableStateOf<TdApi.StorageStatistics?>(null) }
    var network by remember { mutableStateOf<NetworkUsageData?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var resettingNetwork by remember { mutableStateOf(false) }
    var clearDraftsConfirm by remember { mutableStateOf(false) }
    var limitTarget by remember { mutableStateOf<String?>(null) }
    var lastCleared by remember { mutableStateOf<Pair<Long, Int>?>(null) }

    val powerSaver by settings.powerSaver.collectAsState()
    val photoWifi by settings.autoDownloadPhotoWifi.collectAsState()
    val photoCellular by settings.autoDownloadPhotoCellular.collectAsState()
    val photoRoaming by settings.autoDownloadPhotoRoaming.collectAsState()
    val videoWifi by settings.autoDownloadVideoWifi.collectAsState()
    val videoCellular by settings.autoDownloadVideoCellular.collectAsState()
    val videoRoaming by settings.autoDownloadVideoRoaming.collectAsState()
    val fileWifi by settings.autoDownloadFileWifi.collectAsState()
    val fileCellular by settings.autoDownloadFileCellular.collectAsState()
    val fileRoaming by settings.autoDownloadFileRoaming.collectAsState()
    val maxPhotoMb by settings.autoDownloadMaxPhotoMb.collectAsState()
    val maxVideoMb by settings.autoDownloadMaxVideoMb.collectAsState()
    val maxFileMb by settings.autoDownloadMaxFileMb.collectAsState()
    val savePrivate by settings.saveGalleryPrivate.collectAsState()
    val saveGroups by settings.saveGalleryGroups.collectAsState()
    val saveChannels by settings.saveGalleryChannels.collectAsState()
    val streamEnabled by settings.streamEnabled.collectAsState()
    val streamAll by settings.streamAll.collectAsState()
    val streamCache by settings.streamCache.collectAsState()
    val callsSaveData by settings.callsSaveData.collectAsState()

    fun reload() {
        scope.launch {
            repository?.loadChats()
            stats = repository?.loadStorageStatistics()
            network = repository?.loadNetworkStatistics()
        }
    }

    LaunchedEffect(repository) { reload() }

    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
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
        // —— 存储使用情况 ——
        when (val current = stats) {
            null -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            else -> {
                SettingsGroup(title = "存储使用情况") {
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
        // —— 流量使用情况 ——
        SettingsGroup(title = "流量使用情况") {
            val net = network
            if (net == null) {
                SettingsRow(title = "正在加载…")
            } else {
                SettingsRow(
                    title = "已发送",
                    trailing = {
                        Text(
                            text = formatBytes(net.sentBytes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                SettingsDivider()
                SettingsRow(
                    title = "已接收",
                    trailing = {
                        Text(
                            text = formatBytes(net.receivedBytes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                val byType = net.receivedByType.entries
                    .sortedByDescending { it.value }
                    .filter { it.value > 0 }
                for ((type, bytes) in byType) {
                    SettingsDivider()
                    SettingsRow(
                        title = type,
                        trailing = {
                            Text(
                                text = formatBytes(bytes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                resettingNetwork = true
                scope.launch {
                    val ok = repository.resetNetworkStatistics()
                    resettingNetwork = false
                    if (ok) {
                        Toast.makeText(context, "流量统计已重置", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "重置失败", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            enabled = !resettingNetwork,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (resettingNetwork) "正在重置…" else "重置流量统计")
        }
        Spacer(modifier = Modifier.height(24.dp))
        // —— 自动下载媒体文件 ——
        SettingsGroup(title = "自动下载媒体文件") {
            if (powerSaver) {
                SettingsRow(
                    title = "省电模式已开启",
                    subtitle = "自动下载已暂停，关掉省电模式恢复",
                )
                SettingsDivider()
            }
            AutoDownloadGroup(
                title = "使用移动数据时",
                photo = photoCellular,
                video = videoCellular,
                file = fileCellular,
                enabled = !powerSaver,
                onPhoto = { settings.setAutoDownloadPhotoCellular(it) },
                onVideo = { settings.setAutoDownloadVideoCellular(it) },
                onFile = { settings.setAutoDownloadFileCellular(it) },
            )
            SettingsDivider()
            AutoDownloadGroup(
                title = "接入 Wi-Fi 时",
                photo = photoWifi,
                video = videoWifi,
                file = fileWifi,
                enabled = !powerSaver,
                onPhoto = { settings.setAutoDownloadPhotoWifi(it) },
                onVideo = { settings.setAutoDownloadVideoWifi(it) },
                onFile = { settings.setAutoDownloadFileWifi(it) },
            )
            SettingsDivider()
            AutoDownloadGroup(
                title = "漫游时",
                photo = photoRoaming,
                video = videoRoaming,
                file = fileRoaming,
                enabled = !powerSaver,
                onPhoto = { settings.setAutoDownloadPhotoRoaming(it) },
                onVideo = { settings.setAutoDownloadVideoRoaming(it) },
                onFile = { settings.setAutoDownloadFileRoaming(it) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "自动下载大小上限") {
            SettingsRow(
                title = "图片",
                subtitle = "超过 $maxPhotoMb MB 的图片不自动下载",
                onClick = { limitTarget = "photo" },
            )
            SettingsDivider()
            SettingsRow(
                title = "视频",
                subtitle = "超过 $maxVideoMb MB 的视频不自动下载",
                onClick = { limitTarget = "video" },
            )
            SettingsDivider()
            SettingsRow(
                title = "文件",
                subtitle = "超过 $maxFileMb MB 的文件不自动下载",
                onClick = { limitTarget = "file" },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // —— 保存到相册 ——
        SettingsGroup(title = "保存到相册") {
            SettingsRow(
                title = "私聊",
                subtitle = "私聊里下载的图片/视频另存一份到相册",
                trailing = {
                    Switch(
                        checked = savePrivate,
                        onCheckedChange = { settings.setSaveGalleryPrivate(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "群组",
                subtitle = "群组里下载的图片/视频另存一份到相册",
                trailing = {
                    Switch(
                        checked = saveGroups,
                        onCheckedChange = { settings.setSaveGalleryGroups(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "频道",
                subtitle = "频道里下载的图片/视频另存一份到相册",
                trailing = {
                    Switch(
                        checked = saveChannels,
                        onCheckedChange = { settings.setSaveGalleryChannels(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // —— 在线播放 ——
        SettingsGroup(title = "在线播放") {
            SettingsRow(
                title = "在线播放音/视频文件",
                subtitle = "点视频时用系统播放器打开（边下边播或下完再播）",
                trailing = {
                    Switch(
                        checked = streamEnabled,
                        onCheckedChange = { settings.setStreamEnabled(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "全部流式播放",
                subtitle = "所有视频都边下边播",
                enabled = streamEnabled,
                trailing = {
                    Switch(
                        checked = streamAll,
                        enabled = streamEnabled,
                        onCheckedChange = { settings.setStreamAll(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "缓存流式播放",
                subtitle = "边播边把已播部分存到缓存",
                enabled = streamEnabled,
                trailing = {
                    Switch(
                        checked = streamCache,
                        enabled = streamEnabled,
                        onCheckedChange = { settings.setStreamCache(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "MKV",
                subtitle = "即将推出（无 MKV 播放器支持）",
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // —— 通话 ——
        SettingsGroup(title = "通话") {
            SettingsRow(
                title = "节省通话时的数据流量",
                subtitle = "仅保存偏好，通话功能即将推出",
                trailing = {
                    Switch(
                        checked = callsSaveData,
                        onCheckedChange = { settings.setCallsSaveData(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // —— 代理 ——
        SettingsGroup(title = "代理") {
            SettingsRow(
                title = "代理设置",
                subtitle = "SOCKS5 / HTTP / MTProto",
                onClick = onOpenProxy,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        // —— 删除云草稿 ——
        Button(
            onClick = { clearDraftsConfirm = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("删除所有的云草稿")
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    // —— 大小上限选择器 ——
    val target = limitTarget
    if (target != null) {
        val (title, current, options, onSelect) = when (target) {
            "photo" -> Quadruple(
                "图片大小上限",
                maxPhotoMb,
                listOf(1, 5, 10, 50),
            ) { settings.setAutoDownloadMaxPhotoMb(it) }
            "video" -> Quadruple(
                "视频大小上限",
                maxVideoMb,
                listOf(10, 50, 100, 500),
            ) { settings.setAutoDownloadMaxVideoMb(it) }
            else -> Quadruple(
                "文件大小上限",
                maxFileMb,
                listOf(10, 50, 100, 500, 1000),
            ) { settings.setAutoDownloadMaxFileMb(it) }
        }
        AlertDialog(
            onDismissRequest = { limitTarget = null },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(title) },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                SettingsGroup(title = "") {
                    options.forEach { mb ->
                        SettingsRow(
                            title = "$mb MB",
                            onClick = { onSelect(mb); limitTarget = null },
                            trailing = {
                                RadioButton(
                                    selected = current == mb,
                                    onClick = { onSelect(mb); limitTarget = null },
                                )
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { limitTarget = null }) { Text("取消") }
            },
        )
    }

    // —— 删除云草稿确认 ——
    if (clearDraftsConfirm && repository != null) {
        AlertDialog(
            onDismissRequest = { clearDraftsConfirm = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("删除所有的云草稿？") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                Text("所有聊天里还没发出去的草稿都会删掉，云端同步的草稿也一起删。")
            },
            confirmButton = {
                Button(onClick = {
                    clearDraftsConfirm = false
                    scope.launch {
                        val ok = repository.clearAllDrafts()
                        Toast.makeText(
                            context,
                            if (ok) "云草稿已删除" else "删除失败",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { clearDraftsConfirm = false }) { Text("取消") }
            },
        )
    }
    }
}

private data class Quadruple(
    val title: String,
    val current: Int,
    val options: List<Int>,
    val onSelect: (Int) -> Unit,
)

/** 自动下载的一组（一个网络下的图片/视频/文件三开关）。 */
@Composable
private fun AutoDownloadGroup(
    title: String,
    photo: Boolean,
    video: Boolean,
    file: Boolean,
    enabled: Boolean,
    onPhoto: (Boolean) -> Unit,
    onVideo: (Boolean) -> Unit,
    onFile: (Boolean) -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    AutoDownloadRow(
        title = "图片",
        checked = photo,
        enabled = enabled,
        onCheckedChange = onPhoto,
    )
    SettingsDivider()
    AutoDownloadRow(
        title = "视频",
        checked = video,
        enabled = enabled,
        onCheckedChange = onVideo,
    )
    SettingsDivider()
    AutoDownloadRow(
        title = "文件",
        checked = file,
        enabled = enabled,
        onCheckedChange = onFile,
    )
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
