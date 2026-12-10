package com.chan.telepilot.tdlib

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.TdApi

/** 下载项状态（0.2.75 下载管理）。 */
enum class DownloadState {
    Downloading,
    Paused,
    Completed,
    Failed,
}

data class DownloadItem(
    val accountId: String,
    val fileId: Int,
    val fileName: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val state: DownloadState,
    val localPath: String? = null,
)

/**
 * 0.2.75：下载管理——应用内用户主动下载的文件（目前是文档消息点按下载）
 * 集中到这里跟踪：进度靠 ChatRepository 的 UpdateFile 分发；取消/继续
 * 由 DownloadsPage 经 ChatRepository 调 CancelDownloadFile / DownloadFile。
 * 注意：头像、缩略图等内部下载不进这里，只有显式注册的才跟踪。
 * 列表只保留最近 30 项（完成/失败的也留着，方便打开；重启后清空）。
 */
object DownloadTracker {
    private const val MAX_ITEMS = 30
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    fun register(accountId: String, fileId: Int, fileName: String, totalBytes: Long) {
        val current = _items.value
        if (current.any {
                it.accountId == accountId && it.fileId == fileId &&
                    it.state == DownloadState.Downloading
            }
        ) return
        val item = DownloadItem(
            accountId = accountId,
            fileId = fileId,
            fileName = fileName,
            totalBytes = totalBytes,
            downloadedBytes = 0L,
            state = DownloadState.Downloading,
        )
        _items.value = (
            listOf(item) + current.filterNot {
                it.accountId == accountId && it.fileId == fileId
            }
            ).take(MAX_ITEMS)
    }

    /** UpdateFile 到达时更新进度/完成态（未注册的 fileId 直接忽略）。 */
    fun onFileUpdate(accountId: String, file: TdApi.File) {
        val local = file.local ?: return
        _items.value = _items.value.map { item ->
            if (item.accountId != accountId || item.fileId != file.id) return@map item
            // 已暂停的等用户点“继续”才动，更新不把它推回下载中。
            if (item.state == DownloadState.Paused) return@map item
            when {
                local.isDownloadingCompleted && !local.path.isNullOrEmpty() ->
                    item.copy(
                        downloadedBytes = local.downloadedSize,
                        state = DownloadState.Completed,
                        localPath = local.path,
                    )
                local.isDownloadingActive ->
                    item.copy(
                        downloadedBytes = local.downloadedSize,
                        totalBytes = if (file.expectedSize > 0) file.expectedSize else item.totalBytes,
                        state = DownloadState.Downloading,
                    )
                else -> item
            }
        }
    }

    fun markPaused(accountId: String, fileId: Int) {
        _items.value = _items.value.map {
            if (it.accountId == accountId && it.fileId == fileId &&
                it.state == DownloadState.Downloading
            ) {
                it.copy(state = DownloadState.Paused)
            } else {
                it
            }
        }
    }

    fun markDownloading(accountId: String, fileId: Int) {
        _items.value = _items.value.map {
            if (it.accountId == accountId && it.fileId == fileId) {
                it.copy(state = DownloadState.Downloading)
            } else {
                it
            }
        }
    }

    fun markFailed(accountId: String, fileId: Int) {
        _items.value = _items.value.map {
            if (it.accountId == accountId && it.fileId == fileId &&
                it.state == DownloadState.Downloading
            ) {
                it.copy(state = DownloadState.Failed)
            } else {
                it
            }
        }
    }

    fun remove(accountId: String, fileId: Int) {
        _items.value = _items.value.filterNot {
            it.accountId == accountId && it.fileId == fileId
        }
    }
}
