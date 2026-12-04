package com.chan.telepilot.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.ChatBodyStyle
import com.chan.telepilot.ui.theme.chatBodyStyle

/**
 * 图片消息内容：ChatMessage.photoFileId 已是 B 模块映射好的最大尺寸 file id，
 * 这里直接用它取图，不再解析 content。
 *
 * 加载中显示占位灰块（0.2.5：并行下载时显示实时进度“下载中 42% · 1.8 MB/s”，
 * 速度来自 MediaRepository.downloadProgress）；
 * 自动下载开关拦住了（省电模式 / 该网络下照片自动下载关了）显示“点按下载”，
 * 点了手动下载（绕过开关）；失败显示“图片加载失败”，点它重试。
 * 点图打开全屏看图。
 * 0.2.48：跟 AlbumPhotoCell 同一套——点按进全屏、长按出操作菜单
 * （combinedClickable）。之前这里是 plain .clickable，点按把手势吃掉了，
 * 气泡外层的 combinedClickable 收不到长按：相册剩一张变回单张气泡后，
 * 长按这张图不出菜单、没有删除入口。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun PhotoMessageContent(
    message: ChatMessage,
    client: TdLibClient,
    settings: SettingsStore? = null,
    modifier: Modifier = Modifier,
    /** 0.2.29：配文字号（默认 19sp = ChatBodyStyle），由 MessageBubble 按设置传进来。 */
    messageFontSize: Int = 19,
    /** 同一对话里的全部图片消息（0.2.7，全屏看图翻页用；空时只看当前这一张）。 */
    photoMessages: List<ChatMessage> = emptyList(),
    /** 0.2.48：长按回调（父级 MessageBubble 传气泡的长按菜单入口）。 */
    onLongPress: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val repository = remember(client, settings) {
        MediaRepository(client, settings, context.applicationContext)
    }
    var bitmap by remember(message.photoFileId) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(message.photoFileId) { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    // 手动点按下载（绕过自动下载开关）时置 true，重新触发一次下载。
    var manualDownload by remember(message.photoFileId) { mutableStateOf(false) }
    // 重试点按的计数（手动下载失败后再次点重试要能重新触发下载）。
    var retryTick by remember(message.photoFileId) { mutableStateOf(0) }
    val progress by repository.downloadProgress.collectAsState()
    val myProgress = progress?.takeIf { it.fileId == message.photoFileId }

    // 自动下载允不允许（settings 没传时默认允许，不破坏老行为）。
    val autoAllowed = repository.isAutoDownloadAllowed(MediaRepository.MediaKind.PHOTO)
    val blocked = !autoAllowed && !manualDownload

    LaunchedEffect(message.photoFileId, manualDownload, retryTick) {
        bitmap = null
        failed = false
        if (message.photoFileId == 0) {
            failed = true
            return@LaunchedEffect
        }
        if (blocked) return@LaunchedEffect
        val file = repository.localPhotoFile(
            message.photoFileId,
            MediaRepository.MediaKind.PHOTO,
            forceDownload = manualDownload,
        )
        val decoded = withContext(Dispatchers.IO) {
            file?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            failed = true
        }
    }

    val shownBitmap = bitmap
    when {
        shownBitmap != null -> {
            Column(modifier = modifier.widthIn(max = 240.dp)) {
                Image(
                    bitmap = shownBitmap.asImageBitmap(),
                    contentDescription = "图片",
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = { fullscreen = true },
                            onLongClick = onLongPress,
                        ),
                    contentScale = ContentScale.FillWidth,
                )
                // 图片的说明文字（caption 存在 ChatMessage.text 里）。
                if (message.text.isNotEmpty()) {
                    Text(
                        text = message.text,
                        style = chatBodyStyle(messageFontSize),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (fullscreen) {
                // 0.2.7：全屏看图可翻页——传整组图片 + 当前下标。
                val photos = photoMessages.ifEmpty { listOf(message) }
                val startIndex = photos.indexOfFirst { it.id == message.id }
                    .takeIf { it >= 0 } ?: 0
                FullscreenPhotoViewer(
                    photos = photos,
                    startIndex = startIndex,
                    repository = repository,
                    onDismiss = { fullscreen = false },
                )
            }
        }
        blocked -> {
            // 自动下载开关拦住了：显示“点按下载”，点了手动下（绕过开关）。
            // 0.2.48：占位块也接长按（按钮外的区域），图没出来也能出菜单删掉。
            Box(
                modifier = modifier
                    .width(240.dp)
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress),
                contentAlignment = Alignment.Center,
            ) {
                Button(onClick = { manualDownload = true }) {
                    Text("点按下载")
                }
            }
        }
        failed -> {
            Box(
                modifier = modifier
                    .width(240.dp)
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress),
                contentAlignment = Alignment.Center,
            ) {
                Button(onClick = {
                    failed = false
                    manualDownload = true
                    retryTick++
                }) {
                    Text("图片加载失败，点按重试")
                }
            }
        }
        else -> {
            // 加载中：占位灰块 + 并行下载实时进度（百分比与 MB/s）。
            val currentProgress = myProgress
            Box(
                modifier = modifier
                    .width(240.dp)
                    .height(180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress),
                contentAlignment = Alignment.Center,
            ) {
                if (currentProgress != null && currentProgress.totalBytes > 0) {
                    val percent = (currentProgress.downloadedBytes * 100 /
                        currentProgress.totalBytes).toInt()
                    Text(
                        text = "下载中 $percent% · " +
                            "%.1f MB/s".format(currentProgress.speedBytesPerSec / 1048576.0),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "加载中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 相册宫格里的一格（0.2.46）：跟 PhotoMessageContent 同一套下载逻辑
 * （自动下载开关、手动点按下载、失败重试、实时进度），但按格子尺寸裁切
 * （ContentScale.Crop、父级给的宽高比），不显示配文（配文只在相册气泡
 * 底部显示一次）。点按进全屏看图（翻页列表是整组图片消息，起始下标按
 * 当前这张算）；长按走父级传进来的操作菜单（对这一张回复/转发/删除）。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun AlbumPhotoCell(
    message: ChatMessage,
    client: TdLibClient,
    settings: SettingsStore? = null,
    modifier: Modifier = Modifier,
    /** 同一对话里的全部图片消息（0.2.7，全屏看图翻页用；空时只看当前这一张）。 */
    photoMessages: List<ChatMessage> = emptyList(),
    onLongPress: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val repository = remember(client, settings) {
        MediaRepository(client, settings, context.applicationContext)
    }
    var bitmap by remember(message.photoFileId) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(message.photoFileId) { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var manualDownload by remember(message.photoFileId) { mutableStateOf(false) }
    var retryTick by remember(message.photoFileId) { mutableStateOf(0) }
    val progress by repository.downloadProgress.collectAsState()
    val myProgress = progress?.takeIf { it.fileId == message.photoFileId }

    val autoAllowed = repository.isAutoDownloadAllowed(MediaRepository.MediaKind.PHOTO)
    val blocked = !autoAllowed && !manualDownload

    LaunchedEffect(message.photoFileId, manualDownload, retryTick) {
        bitmap = null
        failed = false
        if (message.photoFileId == 0) {
            failed = true
            return@LaunchedEffect
        }
        if (blocked) return@LaunchedEffect
        val file = repository.localPhotoFile(
            message.photoFileId,
            MediaRepository.MediaKind.PHOTO,
            forceDownload = manualDownload,
        )
        val decoded = withContext(Dispatchers.IO) {
            file?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            failed = true
        }
    }

    val shownBitmap = bitmap
    when {
        shownBitmap != null -> {
            Image(
                bitmap = shownBitmap.asImageBitmap(),
                contentDescription = "图片",
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(
                        onClick = { fullscreen = true },
                        onLongClick = onLongPress,
                    ),
                contentScale = ContentScale.Crop,
            )
            if (fullscreen) {
                val photos = photoMessages.ifEmpty { listOf(message) }
                val startIndex = photos.indexOfFirst { it.id == message.id }
                    .takeIf { it >= 0 } ?: 0
                FullscreenPhotoViewer(
                    photos = photos,
                    startIndex = startIndex,
                    repository = repository,
                    onDismiss = { fullscreen = false },
                )
            }
        }
        blocked -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Button(onClick = { manualDownload = true }) {
                    Text("点按下载", fontSize = 12.sp)
                }
            }
        }
        failed -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Button(onClick = {
                    failed = false
                    manualDownload = true
                    retryTick++
                }) {
                    Text("重试", fontSize = 12.sp)
                }
            }
        }
        else -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val currentProgress = myProgress
                if (currentProgress != null && currentProgress.totalBytes > 0) {
                    val percent = (currentProgress.downloadedBytes * 100 /
                        currentProgress.totalBytes).toInt()
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "加载中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 全屏看图（0.2.7）：Dialog 全屏显示原图。
 * - 点图片中部关闭；点屏幕左右边缘切上一张/下一张（‹ › 提示，只在有多张时显示）；
 * - 顶部显示“第 i / 共 n 张”；切图时按需下载（用户主动看图，绕过自动下载开关）。
 * - 0.2.43：双指捏合自由缩放（1–5 倍）+ 单指拖动平移；双击在 1 倍与 3 倍之间切换；
 *   放大后单点不关闭（防误关）、左右切图区只在 1 倍时出现（放大时滑动用来平移图片）。
 */
@Composable
private fun FullscreenPhotoViewer(
    photos: List<ChatMessage>,
    startIndex: Int,
    repository: MediaRepository,
    onDismiss: () -> Unit,
) {
    var index by remember {
        mutableStateOf(startIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0)))
    }
    val current = photos.getOrNull(index) ?: return
    var bitmap by remember(current.photoFileId) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    var failed by remember(current.photoFileId) { mutableStateOf(false) }
    // 0.2.43：缩放状态（切图就重置，跟着当前照片走；放这里是让切图区也能读到）。
    var scale by remember(current.photoFileId) { mutableStateOf(1f) }
    var offset by remember(current.photoFileId) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(current.photoFileId) {
        bitmap = null
        failed = false
        val file = repository.localPhotoFile(
            current.photoFileId,
            MediaRepository.MediaKind.PHOTO,
            forceDownload = true,
        )
        val decoded = withContext(Dispatchers.IO) {
            file?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            failed = true
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val shown = bitmap
            when {
                shown != null -> {
                    // 0.2.43：捏合缩放 + 拖动平移 + 双击切换。
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val maxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                        // 图按宽铺满后的显示高度（Fit，宽 = 屏宽），用来限平移范围。
                        val shownH = maxWidthPx * shown.height / shown.width.toFloat()
                        val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                            if (newScale == 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val maxX = maxWidthPx * (newScale - 1f) / 2f
                                val maxY = shownH * (newScale - 1f) / 2f
                                scale = newScale
                                offset = Offset(
                                    (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    (offset.y + panChange.y).coerceIn(-maxY, maxY),
                                )
                            }
                        }
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = "图片（全屏）",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                                .transformable(state = transformState)
                                .pointerInput(scale) {
                                    detectTapGestures(
                                        // 1 倍时单点关闭；放大后单点不关闭，防误关。
                                        onTap = { if (scale == 1f) onDismiss() },
                                        onDoubleTap = {
                                            if (scale == 1f) {
                                                scale = 3f
                                                offset = Offset.Zero
                                            } else {
                                                scale = 1f
                                                offset = Offset.Zero
                                            }
                                        },
                                    )
                                },
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
                failed -> {
                    Text(
                        text = "图片加载失败，点按关闭",
                        color = Color.White,
                        modifier = Modifier.clickable { onDismiss() },
                    )
                }
                else -> {
                    Text(text = "加载中…", color = Color.White)
                }
            }
            if (photos.size > 1) {
                // 顶部计数。
                Text(
                    text = "${index + 1} / ${photos.size}",
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                )
                // 左右边缘切图区（72dp 宽、整高；盖在图片上方，点中部不受影响）。
                // 0.2.43：放大后不显示（滑动用来平移图片，不切图）。
                if (scale == 1f) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxHeight().width(72.dp)
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { if (index > 0) index-- },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (index > 0) {
                                Text(
                                    text = "‹",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 36.sp,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.fillMaxHeight().width(72.dp)
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { if (index < photos.size - 1) index++ },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (index < photos.size - 1) {
                                Text(
                                    text = "›",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 36.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
