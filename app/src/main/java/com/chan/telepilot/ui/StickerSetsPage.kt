package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.data.StickerSetItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch

/**
 * 贴纸与表情管理页（0.2.7）：已安装的贴纸包（可归档/卸载）+ 已归档的贴纸包（可恢复）。
 * 走 GetInstalledStickerSets / GetArchivedStickerSets / ChangeStickerSet（1.8.71 均有）。
 * .tgs 动画贴纸自 0.2.44 起用 Lottie 真渲染（0.2.79 起省电页可关）；
 * 这里管贴纸包的安装与归档。原“暂不支持播放”的过期说明已改（同批漏网处）。
 */
@Composable
fun StickerSetsPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<List<StickerSetItem>?>(null) }
    var archived by remember { mutableStateOf<List<StickerSetItem>?>(null) }

    fun reload() {
        scope.launch {
            installed = repository?.loadInstalledStickerSets()
            archived = repository?.loadArchivedStickerSets()
        }
    }
    LaunchedEffect(repository) { reload() }

    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "贴纸与表情", onBack = onBack) {
        if (installed == null) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            // 0.2.15：installed 是 var，取本地 val 再用，不用 !!。
            val installedSets = installed.orEmpty()
            SettingsGroup(title = "已安装（${installedSets.size}）") {
                if (installedSets.isEmpty()) {
                    Text(
                        text = "没有已安装的贴纸包。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                for (set in installedSets) {
                    StickerSetRow(
                        item = set,
                        actions = listOf(
                            "归档" to {
                                scope.launch {
                                    repository?.changeStickerSet(set.id, installed = true, archived = true)
                                    reload()
                                }
                            },
                            "卸载" to {
                                scope.launch {
                                    repository?.changeStickerSet(set.id, installed = false, archived = false)
                                    reload()
                                }
                            },
                        ),
                    )
                    SettingsDivider()
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            val archivedList = archived ?: emptyList()
            SettingsGroup(title = "已归档（${archivedList.size}）") {
                if (archivedList.isEmpty()) {
                    Text(
                        text = "没有已归档的贴纸包。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                for (set in archivedList) {
                    StickerSetRow(
                        item = set,
                        actions = listOf(
                            "恢复" to {
                                scope.launch {
                                    repository?.changeStickerSet(set.id, installed = true, archived = false)
                                    reload()
                                }
                            },
                            "卸载" to {
                                scope.launch {
                                    repository?.changeStickerSet(set.id, installed = false, archived = false)
                                    reload()
                                }
                            },
                        ),
                    )
                    SettingsDivider()
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "这里管理贴纸包的安装与归档；.tgs 动画贴纸在聊天里可直接播放，省电页里可关。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

@Composable
private fun StickerSetRow(
    item: StickerSetItem,
    actions: List<Pair<String, () -> Unit>>,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title.ifEmpty { item.name },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${item.size} 张" + if (item.isOfficial) " · 官方" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        for ((label, onClick) in actions) {
            TextButton(onClick = onClick) {
                Text(label)
            }
        }
    }
}
