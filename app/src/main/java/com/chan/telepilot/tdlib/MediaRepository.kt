package com.chan.telepilot.tdlib

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.os.SystemClock
import android.util.Log
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
 * - DownloadFile 只设 fileId + priority（offset / limit / synchronous 留默认值）
 *   是单线用法；并行用法见 [tryParallelDownload]。
 *
 * 注意：按 [TdLibClient] 的约定，出错时 send 的回调收到的是 TdApi.Error
 * （不是“回调永远不来”），所以下面三个请求都在回调里先判 Error；
 * 超时只是兜底（Client 被 close 等情况），超时按失败处理。
 *
 * 0.2.5 第二批：
 * - 自动下载开关（数据与存储页 6 个开关 + 省电模式）卡在 [localPhotoFile] 入口：
 *   不允许自动下就返回 null，UI 给“点按下载”手动触发（forceDownload=true 绕过）。
 *   头像下载不走这里（ChatRepository.downloadFileById，量小不卡）。
 * - 并行下载（D）：文件按 offset 分段、4 段同时下（DownloadFile 的 offset/limit），
 *   下完由 TDLib 拼成完整本地文件；并行失败回退单线。进度与实时速度经
 *   [downloadProgress] 暴露，UI 显示“下载中 42% · 1.8 MB/s”，速度也记 Log。
 *   官方限速是服务端按账号走的，客户端改不了；并行只在“限速按连接算”时提速，
 *   按账号算就没用——真机拿同一文件跟官方比速度验证。
 */
class MediaRepository(
    private val client: TdLibClient,
    private val settings: SettingsStore? = null,
    private val appContext: Context? = null,
) {

    companion object {
        private const val TAG = "MediaRepository"
        /** 单次 send / GetFile / DownloadFile 请求的等待上限。 */
        private const val REQUEST_TIMEOUT_MS = 30_000L
        /** 相册发送的等待上限（一次注册多张，比单张放宽）。 */
        private const val ALBUM_TIMEOUT_MS = 60_000L
        /** localPhotoFile 从触发下载到等下载完成的总上限（并行大文件要放宽）。 */
        private const val DOWNLOAD_TIMEOUT_MS = 180_000L
        /** 并行下载的等待上限（单段 30s 请求 + 等拼完）。 */
        private const val PARALLEL_TIMEOUT_MS = 120_000L
        /** 并行下载的门槛：文件大于 1MB 才分段；段大小 1MB 起，最多 4 段。 */
        private const val PARALLEL_MIN_BYTES = 1_048_576L
        private const val MAX_SEGMENTS = 4
    }

    /** 媒体种类（自动下载开关按种类 × 网络类型分档）。 */
    enum class MediaKind { PHOTO, VIDEO, FILE }

    /** 一次下载的实时进度：已下字节 / 总字节 / 实时速度（字节/秒，平滑过）。 */
    data class DownloadProgress(
        val fileId: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Double,
    )

    private val _downloadProgress = MutableStateFlow<DownloadProgress?>(null)
    val downloadProgress: StateFlow<DownloadProgress?> = _downloadProgress.asStateFlow()

    /**
     * 选图 Uri → 拷到应用 files 目录（文件名：时间戳 + .jpg），
     * 再用 InputMessagePhoto + SendMessage 发出。成功返回 true，失败返回 false。
     * 发送失败时删掉刚拷过去的临时文件。
     */
    suspend fun sendPhoto(chatId: Long, uri: Uri, caption: String, context: Context): Boolean {
        val dest = copyUriToFile(uri, context, "photo") ?: return false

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

    /** 通用：一个 InputMessageContent 走 SendMessage 发出，等回包（30 秒上限）。 */
    private suspend fun sendContentAwait(chatId: Long, content: TdApi.InputMessageContent): Boolean {
        val request = TdApi.SendMessage()
        request.chatId = chatId
        request.topicId = null
        request.replyTo = null
        request.options = TdApi.MessageSendOptions()
        request.replyMarkup = null
        request.inputMessageContent = content
        return try {
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        client.send(request) { result ->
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
    }

    /**
     * 选图 Uri → 拷到应用 files 目录，保留原文件名与扩展名（原图发送用；
     * 扩展名拿不到时按 MIME 猜，猜不到回落 .jpg）。拿不到名字返回 null。
     */
    private fun copyUriToFilePreservingName(uri: Uri, context: Context, prefix: String): File? {
        var displayName: String? = null
        try {
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) displayName = cursor.getString(0)
            }
        } catch (_: Exception) {
        }
        val rawExt = displayName?.substringAfterLast('.', "")?.takeIf {
            it.isNotEmpty() && it.length <= 5 && '/' !in it
        }
        val mimeExt = rawExt ?: try {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(uri))
        } catch (_: Exception) {
            null
        }
        val safeExt = (mimeExt ?: "jpg").replace(Regex("[^A-Za-z0-9]"), "").ifEmpty { "jpg" }
        val base = displayName?.substringBeforeLast('.')
            ?.replace(Regex("""[^A-Za-z0-9_\-\u4e00-\u9fa5]"""), "_")
            ?.takeIf { it.isNotEmpty() } ?: prefix
        val dest = File(
            context.filesDir,
            "${prefix}_${base}_${System.currentTimeMillis()}_${(0..9999).random()}.$safeExt",
        )
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: run {
                dest.delete()
                return null
            }
        } catch (e: Exception) {
            dest.delete()
            return null
        }
        return dest
    }

    /**
     * 原图发送（0.2.70）：不走 InputMessagePhoto（服务端会压缩），走
     * InputMessageDocument + InputDocument(InputFileLocal) 按文件发，服务端
     * 不压缩。javap 核过 1.8.71：InputDocument(inputFile, thumbnail,
     * disableContentTypeDetection)。发送失败时删掉刚拷过去的临时文件。
     */
    suspend fun sendPhotoOriginal(chatId: Long, uri: Uri, caption: String, context: Context): Boolean {
        val dest = copyUriToFilePreservingName(uri, context, "orig") ?: return false
        val inputFile = TdApi.InputFileLocal()
        inputFile.path = dest.absolutePath
        val captionText = TdApi.FormattedText()
        captionText.text = caption
        captionText.entities = arrayOf<TdApi.TextEntity>()
        val content = TdApi.InputMessageDocument().apply {
            document = TdApi.InputDocument().apply {
                document = inputFile
                thumbnail = null
                disableContentTypeDetection = false
            }
            this.caption = captionText
        }
        val ok = sendContentAwait(chatId, content)
        if (!ok) dest.delete()
        return ok
    }

    /** 多图原图发送（0.2.70）：文件不拼相册，一张一张按文件发，配文只放第一张上。 */
    suspend fun sendPhotoAlbumOriginal(
        chatId: Long,
        uris: List<Uri>,
        caption: String,
        context: Context,
    ): Boolean {
        if (uris.isEmpty()) return false
        var allOk = true
        uris.forEachIndexed { index, uri ->
            val ok = sendPhotoOriginal(chatId, uri, if (index == 0) caption else "", context)
            if (!ok) allOk = false
        }
        return allOk
    }

    /**
     * 通用文件发送（0.2.73）：任意文件按文档发，保留原文件名与扩展名，说明可空。
     * 与 sendPhotoOriginal 同一路（InputMessageDocument + InputFileLocal），
     * 只是前缀改 "doc"；发送失败时删掉刚拷过去的临时文件。
     */
    suspend fun sendDocument(chatId: Long, uri: Uri, caption: String, context: Context): Boolean {
        val dest = copyUriToFilePreservingName(uri, context, "doc") ?: return false
        val inputFile = TdApi.InputFileLocal()
        inputFile.path = dest.absolutePath
        val captionText = TdApi.FormattedText()
        captionText.text = caption
        captionText.entities = arrayOf<TdApi.TextEntity>()
        val content = TdApi.InputMessageDocument().apply {
            document = TdApi.InputDocument().apply {
                document = inputFile
                thumbnail = null
                disableContentTypeDetection = false
            }
            this.caption = captionText
        }
        val ok = sendContentAwait(chatId, content)
        if (!ok) dest.delete()
        return ok
    }

    /**
     * 选图 Uri → 拷到应用 files 目录（文件名：前缀 + 时间戳 + .jpg），
     * 拷失败返回 null（调用方删已拷的、按失败处理）。
     */
    private fun copyUriToFile(uri: Uri, context: Context, prefix: String): File? {
        val dest = File(context.filesDir, "${prefix}_${System.currentTimeMillis()}_${(0..9999).random()}.jpg")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                dest.delete()
                return null
            }
        } catch (e: Exception) {
            dest.delete()
            return null
        }
        return dest
    }

    /**
     * 多图相册发送（0.2.41）。
     *
     * javap 核对过 1.8.71：SendMessageAlbum(chatId, topicId, replyTo, options,
     * inputMessageContents) 返回 Messages；inputMessageContents 是
     * InputMessageContent[]，每张图一个 InputMessagePhoto。配文只放第一张上
     * （照官方相册做法），其余配文为空。一次发完是一个相册，不是散开的一张张。
     *
     * 成功返回 true（只表示服务端已收下 Messages，上传仍在后台跑——成功时
     * 临时文件不删，跟 sendPhoto 一致；失败时删掉刚拷的全部临时文件）。
     * 一张时不调这个（调用方走 sendPhoto，行为跟现在完全一样）。
     */
    suspend fun sendPhotoAlbum(chatId: Long, uris: List<Uri>, caption: String, context: Context): Boolean {
        if (uris.isEmpty()) return false
        val files = mutableListOf<File>()
        for (uri in uris) {
            val f = copyUriToFile(uri, context, "album") ?: run {
                files.forEach { it.delete() }
                return false
            }
            files.add(f)
        }
        val contents = files.mapIndexed { index, file ->
            val inputFile = TdApi.InputFileLocal()
            inputFile.path = file.absolutePath
            val inputPhoto = TdApi.InputPhoto()
            inputPhoto.photo = inputFile
            inputPhoto.thumbnail = null
            inputPhoto.video = null
            inputPhoto.addedStickerFileIds = intArrayOf()
            inputPhoto.width = 0
            inputPhoto.height = 0
            val captionText = TdApi.FormattedText()
            captionText.text = if (index == 0) caption else ""
            captionText.entities = arrayOf<TdApi.TextEntity>()
            TdApi.InputMessagePhoto().apply {
                photo = inputPhoto
                this.caption = captionText
                showCaptionAboveMedia = false
                selfDestructType = null
                hasSpoiler = false
            }
        }.toTypedArray<TdApi.InputMessageContent>()

        val request = TdApi.SendMessageAlbum().apply {
            this.chatId = chatId
            topicId = null
            replyTo = null
            options = TdApi.MessageSendOptions()
            inputMessageContents = contents
        }
        // 相册一次注册多张，等待上限比单张放宽到 60 秒（回调不到按失败处理，
        // 但不删临时文件——上传可能还在后台跑，删了会断传）。
        val ok = try {
            withTimeoutOrNull(ALBUM_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        client.send(request) { result ->
                            // 0.2.46：相册诊断——服务端回的 Messages 里每条都有 mediaAlbumId，
                            // 同一相册的 id 应该相同；显示端按它分组，诊断日志页能看到这次
                            // 到底发成一个相册没有（0.2.45 之前只凭“发出去”看不出来）。
                            if (result is TdApi.Messages) {
                                val albumIds = result.messages
                                    ?.map { it.mediaAlbumId }?.distinct() ?: emptyList()
                                CrashLogger.log(
                                    "Album sent n=${result.messages?.size} " +
                                        "albumIds=$albumIds",
                                )
                            }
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
        if (!ok) files.forEach { it.delete() }
        return ok
    }

    /**
     * 这类媒体在当前网络下允不允许自动下载（数据与存储页的 6 个开关 + 省电模式）。
     * settings/context 没传（老调用点）时默认允许，不破坏已有行为。
     * 0.2.8：漫游时走单独的漫游开关（默认全关）。
     */
    fun isAutoDownloadAllowed(kind: MediaKind): Boolean {
        val store = settings ?: return true
        if (store.powerSaver.value) return false
        if (isRoaming()) {
            return when (kind) {
                MediaKind.PHOTO -> store.autoDownloadPhotoRoaming.value
                MediaKind.VIDEO -> store.autoDownloadVideoRoaming.value
                MediaKind.FILE -> store.autoDownloadFileRoaming.value
            }
        }
        val wifi = isWifi()
        return when (kind) {
            MediaKind.PHOTO ->
                if (wifi) store.autoDownloadPhotoWifi.value
                else store.autoDownloadPhotoCellular.value
            MediaKind.VIDEO ->
                if (wifi) store.autoDownloadVideoWifi.value
                else store.autoDownloadVideoCellular.value
            MediaKind.FILE ->
                if (wifi) store.autoDownloadFileWifi.value
                else store.autoDownloadFileCellular.value
        }
    }

    /** 当前是不是漫游（拿不到网络信息时按不漫游算）。 */
    private fun isRoaming(): Boolean {
        val context = appContext ?: return false
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return false
            val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
                ?: return false
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING)
        } catch (_: Exception) {
            false
        }
    }

    /** 该种类的自动下载大小上限（字节；settings 没传时不设限）。 */
    private fun autoDownloadSizeLimitBytes(kind: MediaKind): Long {
        val store = settings ?: return Long.MAX_VALUE
        val mb = when (kind) {
            MediaKind.PHOTO -> store.autoDownloadMaxPhotoMb.value
            MediaKind.VIDEO -> store.autoDownloadMaxVideoMb.value
            MediaKind.FILE -> store.autoDownloadMaxFileMb.value
        }
        return mb.toLong() * 1_048_576L
    }

    /**
     * 下载完顺手存一份到系统相册（数据与存储页“保存到相册”开关，按对话范围）。
     * scope：private / group / channel。存失败返回 false，不影响主流程。
     */
    fun saveToGallery(file: File, isVideo: Boolean, scope: String): Boolean {
        val store = settings ?: return false
        val enabled = when (scope) {
            "group" -> store.saveGalleryGroups.value
            "channel" -> store.saveGalleryChannels.value
            else -> store.saveGalleryPrivate.value
        }
        if (!enabled) return false
        val context = appContext ?: return false
        return try {
            val values = android.content.ContentValues().apply {
                put(
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                    file.name,
                )
                put(
                    android.provider.MediaStore.MediaColumns.MIME_TYPE,
                    if (isVideo) "video/mp4" else "image/jpeg",
                )
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(
                        android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isVideo) "Movies/CianGram" else "Pictures/CianGram",
                    )
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val collection = if (isVideo) {
                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val uri = context.contentResolver.insert(collection, values) ?: return false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val done = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, done, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 当前是不是 WiFi（拿不到网络信息时按 WiFi 算——不确定的时候不断用户下载）。 */
    private fun isWifi(): Boolean {
        val context = appContext ?: return true
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return true
            val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
                ?: return true
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) {
            true
        }
    }

    /**
     * fileId → 本地文件。已下载好直接返回；没有就下载并等 UpdateFile 回调到
     * 下载完成再返回。超时返回 null。
     * 自动下载开关卡在这里（forceDownload=true 时手动点按下载，绕过开关）。
     */
    suspend fun localPhotoFile(
        fileId: Int,
        kind: MediaKind = MediaKind.PHOTO,
        forceDownload: Boolean = false,
        /** 对话范围（private/group/channel）：下完后按“保存到相册”开关另存一份。null 表示不存。 */
        galleryScope: String? = null,
    ): File? {
        if (fileId == 0) return null
        if (!forceDownload && !isAutoDownloadAllowed(kind)) return null
        // 0.2.8：超过自动下载大小上限的不自动下（点按下载 forceDownload=true 时绕过）。
        if (!forceDownload) {
            val info = getFile(fileId)
            val total = info?.let { if (it.expectedSize > 0) it.expectedSize else it.size } ?: 0L
            if (total > 0 && total > autoDownloadSizeLimitBytes(kind)) return null
        }
        val downloaded = withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
            downloadParallelOrSingle(fileId)
        }
        if (downloaded != null && galleryScope != null) {
            saveToGallery(downloaded, kind == MediaKind.VIDEO, galleryScope)
        }
        return downloaded
    }

    /**
     * 先查本地：已下好直接回；没下好且文件够大（>1MB）先试并行，失败回退单线；
     * 小文件直接单线。
     */
    private suspend fun downloadParallelOrSingle(fileId: Int): File? {
        val first = getFile(fileId)
        if (first != null && isDownloaded(first)) {
            return File(first.local.path)
        }
        val total = first?.let { if (it.expectedSize > 0) it.expectedSize else it.size } ?: 0L
        if (total > PARALLEL_MIN_BYTES) {
            val parallel = tryParallelDownload(fileId, total)
            if (parallel != null) return parallel
            Log.d(TAG, "parallel download fileId=$fileId failed, falling back to single-thread")
        }
        return downloadSingle(fileId)
    }

    /**
     * 并行下载：文件按 offset 切成最多 4 段（每段 1MB 起）、同时发 DownloadFile，
     * 等 UpdateFile 报 isDownloadingCompleted 再返回。
     * 任一段请求出错 / 超时 → 返回 null（调用方回退单线）。
     * 进度与速度在等完成的过程中实时写 [downloadProgress] 并记 Log。
     */
    private suspend fun tryParallelDownload(fileId: Int, totalBytes: Long): File? {
        val segmentCount = minOf(MAX_SEGMENTS, (totalBytes / PARALLEL_MIN_BYTES).toInt())
            .coerceAtLeast(1)
        if (segmentCount < 2) return null
        val segmentSize = (totalBytes + segmentCount - 1) / segmentCount
        val startedAt = SystemClock.elapsedRealtime()
        Log.d(
            TAG,
            "parallel download start fileId=$fileId total=${totalBytes / 1048576.0}MB " +
                "segments=$segmentCount segmentSize=${segmentSize / 1048576.0}MB",
        )
        return try {
            coroutineScope {
                // 先订阅完成与进度，再发分段请求，避免漏掉完成的回调。
                val progressJob = launch { trackProgress(fileId, totalBytes, startedAt) }
                try {
                    val completion = async {
                        withTimeoutOrNull(PARALLEL_TIMEOUT_MS) {
                            client.updates.first { update ->
                                update is TdApi.UpdateFile &&
                                    update.file.id == fileId &&
                                    isDownloaded(update.file)
                            } as TdApi.UpdateFile
                        }
                    }
                    val segments = (0 until segmentCount).map { index ->
                        val offset = index * segmentSize
                        val limit = minOf(segmentSize, totalBytes - offset)
                        async { downloadFileRange(fileId, offset, limit) }
                    }
                    val results = segments.map { it.await() }
                    if (results.any { it == null }) {
                        completion.cancel()
                        Log.d(TAG, "parallel download fileId=$fileId: a segment request failed")
                        return@coroutineScope null
                    }
                    // 分段请求都发成功了，再查一次本地（可能已经下完）。
                    val again = getFile(fileId)
                    if (again != null && isDownloaded(again)) {
                        completion.cancel()
                        return@coroutineScope finishParallel(
                            fileId, again, totalBytes, startedAt,
                        )
                    }
                    val done = completion.await()
                    if (done != null) {
                        finishParallel(fileId, done.file, totalBytes, startedAt)
                    } else {
                        Log.d(TAG, "parallel download fileId=$fileId: timed out waiting for completion")
                        null
                    }
                } finally {
                    progressJob.cancel()
                    _downloadProgress.value = null
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "parallel download fileId=$fileId exception: ${e.message}")
            null
        }
    }

    /** 并行下载收尾：记一条速度日志，清进度，返回文件。 */
    private fun finishParallel(
        fileId: Int,
        file: TdApi.File,
        totalBytes: Long,
        startedAt: Long,
    ): File? {
        val local = file.local
        if (local?.isDownloadingCompleted != true || local.path.isNullOrEmpty()) return null
        val elapsedSec = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1) / 1000.0
        val avgSpeed = totalBytes / elapsedSec
        Log.d(
            TAG,
            "parallel download done fileId=$fileId " +
                "size=${"%.2f".format(totalBytes / 1048576.0)}MB " +
                "elapsed=${"%.1f".format(elapsedSec)}s " +
                "avgSpeed=${"%.2f".format(avgSpeed / 1048576.0)}MB/s",
        )
        return File(local.path)
    }

    /**
     * 等完成过程中订阅 UpdateFile 写实时进度：downloadedSize 是 TDLib 累计
     * 已下字节，速度用指数平滑（0.7 旧 + 0.3 新），避免一跳一跳。
     */
    private suspend fun trackProgress(fileId: Int, totalBytes: Long, startedAt: Long) {
        var lastBytes = 0L
        var lastTime = SystemClock.elapsedRealtime()
        var smoothSpeed = 0.0
        try {
            client.updates.collect { update ->
                if (update !is TdApi.UpdateFile || update.file.id != fileId) return@collect
                val downloaded = update.file.local?.downloadedSize ?: 0L
                val now = SystemClock.elapsedRealtime()
                val dtMs = (now - lastTime).coerceAtLeast(1)
                val delta = (downloaded - lastBytes).coerceAtLeast(0L)
                if (delta > 0) {
                    val instant = delta * 1000.0 / dtMs
                    smoothSpeed = if (smoothSpeed == 0.0) instant else smoothSpeed * 0.7 + instant * 0.3
                    lastBytes = downloaded
                    lastTime = now
                }
                val total = if (totalBytes > 0) totalBytes else update.file.size
                _downloadProgress.value = DownloadProgress(
                    fileId = fileId,
                    downloadedBytes = downloaded,
                    totalBytes = total,
                    speedBytesPerSec = smoothSpeed,
                )
            }
        } catch (_: Exception) {
            // 协程取消（下载完成/失败）时正常退出。
        }
    }

    /** 单线下载（原逻辑）：先订阅 UpdateFile，再触发下载，等完成。 */
    private suspend fun downloadSingle(fileId: Int): File? {
        return coroutineScope {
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
        return downloadFileRange(fileId, 0L, 0L)
    }

    /** 发一段 DownloadFile（offset/limit；limit=0 表示从 offset 下到文件尾）。 */
    private suspend fun downloadFileRange(fileId: Int, offset: Long, limit: Long): TdApi.File? {
        return try {
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    try {
                        val request = TdApi.DownloadFile()
                        request.fileId = fileId
                        request.priority = 1
                        request.offset = offset
                        request.limit = limit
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
