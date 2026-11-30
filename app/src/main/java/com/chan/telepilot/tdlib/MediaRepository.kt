package com.chan.telepilot.tdlib

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import kotlin.coroutines.resume

/**
 * 媒体模块（C）：发图、取图。
 *
 * 只通过 [TdLibClient] 与 TDLib 打交道。所有 TdApi 请求一律无参构造 + 逐字段赋值，
 * 字段均已用 javap 对 io.github.tdlib-android:core:0.1.3（TDLib 1.8.71）核对过：
 *
 * - 1.8.71 的 InputMessagePhoto.photo 是 InputPhoto（不是 InputFile），
 *   InputFileLocal 挂在 InputPhoto.photo 上；InputPhoto.thumbnail / video 留空。
 * - InputMessagePhoto.selfDestructType 留 null 表示不自毁（1.8.71 官方用法）。
 * - SendMessage 的 topicId / replyTo / replyMarkup 留 null（无话题、不回复、无键盘），
 *   options 用无参构造的 MessageSendOptions（即默认选项）。
 * - DownloadFile 只设 fileId + priority（offset / limit / synchronous 留默认值）。
 *
 * 注意：按 [TdLibClient] 的约定，出错时 send 的回调收到的是 TdApi.Error
 * （不是“回调永远不来”），所以下面三个请求都在回调里先判 Error；
 * 超时只是兜底（Client 被 close 等情况），超时按失败处理。
 */
class MediaRepository(private val client: TdLibClient) {

    companion object {
        /** 单次 send / GetFile / DownloadFile 请求的等待上限。 */
        private const val REQUEST_TIMEOUT_MS = 30_000L
        /** localPhotoFile 从触发下载到等下载完成的总上限（契约：60 秒）。 */
        private const val DOWNLOAD_TIMEOUT_MS = 60_000L
    }

    /**
     * 选图 Uri → 拷到应用 files 目录（文件名：时间戳 + .jpg），
     * 再用 InputMessagePhoto + SendMessage 发出。成功返回 true，失败返回 false。
     * 发送失败时删掉刚拷过去的临时文件。
     */
    suspend fun sendPhoto(chatId: Long, uri: Uri, caption: String, context: Context): Boolean {
        val dest = File(context.filesDir, "photo_${System.currentTimeMillis()}.jpg")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return false
        } catch (e: Exception) {
            dest.delete()
            return false
        }

        val inputFile = TdApi.InputFileLocal()
        inputFile.path = dest.absolutePath

        val inputPhoto = TdApi.InputPhoto()
        inputPhoto.photo = inputFile
        inputPhoto.thumbnail = null
        inputPhoto.video = null
        inputPhoto.addedStickerFileIds = intArrayOf()
        inputPhoto.width = 0
        inputPhoto.height = 0

        val captionText = TdApi.FormattedText()
        captionText.text = caption
        captionText.entities = arrayOf<TdApi.TextEntity>()

        val content = TdApi.InputMessagePhoto()
        content.photo = inputPhoto
        content.caption = captionText
        content.showCaptionAboveMedia = false
        content.selfDestructType = null
        content.hasSpoiler = false

        val request = TdApi.SendMessage()
        request.chatId = chatId
        request.topicId = null
        request.replyTo = null
        request.options = TdApi.MessageSendOptions()
        request.replyMarkup = null
        request.inputMessageContent = content

        val ok = try {
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        client.send(request) { result ->
                            // 按约定，出错时回调收到 TdApi.Error：只有收到真正的
                            // Message 才算发送成功，否则按失败处理。
                            if (cont.isActive) cont.resume(result !is TdApi.Error)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resume(false)
                    }
                }
            } ?: false
        } catch (e: Exception) {
            false
        }
        if (!ok) dest.delete()
        return ok
    }

    /**
     * fileId → 本地文件。已下载好直接返回；没有就 DownloadFile（priority 1）
     * 并等 UpdateFile 回调到下载完成再返回。60 秒超时返回 null。
     */
    suspend fun localPhotoFile(fileId: Int): File? {
        if (fileId == 0) return null
        return withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
            val first = getFile(fileId)
            if (first != null && isDownloaded(first)) {
                return@withTimeoutOrNull File(first.local.path)
            }
            coroutineScope {
                // 先订阅 UpdateFile，再触发下载，避免漏掉下载完成的回调。
                val waiter = async {
                    client.updates.first { update ->
                        update is TdApi.UpdateFile &&
                            update.file.id == fileId &&
                            isDownloaded(update.file)
                    } as TdApi.UpdateFile
                }
                try {
                    val downloaded = downloadFile(fileId)
                    if (downloaded != null && isDownloaded(downloaded)) {
                        waiter.cancel()
                        return@coroutineScope File(downloaded.local.path)
                    }
                    // 下载可能在 DownloadFile 返回前就已完成，再查一次本地状态。
                    val again = getFile(fileId)
                    if (again != null && isDownloaded(again)) {
                        waiter.cancel()
                        return@coroutineScope File(again.local.path)
                    }
                    val done = waiter.await()
                    File(done.file.local.path)
                } finally {
                    waiter.cancel()
                }
            }
        }
    }

    private fun isDownloaded(file: TdApi.File): Boolean =
        file.local != null &&
            file.local.isDownloadingCompleted &&
            file.local.path.isNotEmpty()

    private suspend fun getFile(fileId: Int): TdApi.File? {
        return try {
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        val request = TdApi.GetFile()
                        request.fileId = fileId
                        client.send(request) { result ->
                            if (cont.isActive) cont.resume(if (result is TdApi.Error) null else result)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun downloadFile(fileId: Int): TdApi.File? {
        return try {
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        val request = TdApi.DownloadFile()
                        request.fileId = fileId
                        request.priority = 1
                        request.offset = 0
                        request.limit = 0
                        request.synchronous = false
                        client.send(request) { result ->
                            if (cont.isActive) cont.resume(if (result is TdApi.Error) null else result)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}
