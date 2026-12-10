package com.chan.telepilot.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.DownloadItem
import com.chan.telepilot.tdlib.DownloadState
import com.chan.telepilot.tdlib.DownloadTracker
import com.chan.telepilot.tdlib.TdLibClient
import java.io.File
import java.net.URLConnection

/**
 * 下载管理页（0.2.75）：应用内主动下载的文件（目前是文档消息点按下载）
 * 集中列表：文件名 + 已下载/总量 + 状态（下载中/已暂停/已完成/下载失败）。
 * 下载中可暂停，已暂停/失败可继续（断点续下），下载中/已暂停可取消
 * （取消后从列表移除）；已完成的点“打开”，用系统应用打开。
 * 注意：多账号时只显示当前账号的任务——DownloadTracker 是全局单例，
 * 各号的 fileId 可能重叠，accountId 是区分键。
 * 列表只保留最近 30 项（完成/失败的也留着，方便打开；重启后清空）。
 */
@Composable
fun DownloadsPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val text = rememberAppText(settings)
    val accountId = client?.accountId ?: ""
    val items by DownloadTracker.items.collectAsState()
    val myItems = remember(items, accountId) {
        items.filter { it.accountId == accountId }
    }

    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = text.downloadsTitle, onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        if (myItems.isEmpty()) {
            Text(
                text = text.downloadsEmpty,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        myItems.forEach { item ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = downloadStatusLine(text, item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.state == DownloadState.Downloading ||
                    item.state == DownloadState.Paused
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val progress = if (item.totalBytes > 0) {
                        (item.downloadedBytes.toFloat() / item.totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (item.state) {
                        DownloadState.Downloading -> {
                            TextButton(onClick = { repository.cancelDownload(item.fileId) }) {
                                Text(text.downloadsPause)
                            }
                        }
                        DownloadState.Paused -> {
                            TextButton(onClick = { repository.resumeDownload(item.fileId) }) {
                                Text(text.downloadsResume)
                            }
                        }
                        DownloadState.Failed -> {
                            TextButton(onClick = { repository.resumeDownload(item.fileId) }) {
                                Text(text.downloadsResume)
                            }
                        }
                        DownloadState.Completed -> {}
                    }
                    if (item.state == DownloadState.Downloading ||
                        item.state == DownloadState.Paused
                    ) {
                        TextButton(onClick = {
                            // 取消 = 先停掉下载，再从列表移除。
                            repository.cancelDownload(item.fileId)
                            DownloadTracker.remove(accountId, item.fileId)
                        }) {
                            Text(text.downloadsCancel, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (item.state == DownloadState.Completed) {
                        val path = item.localPath
                        if (!path.isNullOrBlank()) {
                            TextButton(onClick = {
                                if (!openDownloadedFile(context, path)) {
                                    Toast.makeText(
                                        context,
                                        text.fileOpenFailed,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }) {
                                Text(text.downloadsOpen)
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text.downloadsSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}

private fun downloadStatusLine(text: AppText, item: DownloadItem): String {
    val size = "${formatDownloadSize(item.downloadedBytes)} / ${formatDownloadSize(item.totalBytes)}"
    return when (item.state) {
        DownloadState.Downloading -> "${text.downloadsDownloading} · $size"
        DownloadState.Paused -> "${text.downloadsPaused} · $size"
        DownloadState.Completed -> "${text.downloadsCompleted} · ${formatDownloadSize(item.totalBytes)}"
        DownloadState.Failed -> "${text.downloadsFailed} · $size"
    }
}

private fun formatDownloadSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.1f GB".format(mb / 1024.0)
}

/** 用 FileProvider 把已下载文件交给系统应用打开（ACTION_VIEW）。 */
private fun openDownloadedFile(context: android.content.Context, path: String): Boolean {
    return try {
        val file = File(path)
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val mime = URLConnection.guessContentTypeFromName(path) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
