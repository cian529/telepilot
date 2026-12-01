package com.chan.telepilot.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.tdlib.MediaRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.ChatBodyStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 图片消息内容：ChatMessage.photoFileId 已是 B 模块映射好的最大尺寸 file id，
 * 这里直接用它取图，不再解析 content。
 *
 * 加载中显示占位灰块，失败显示“图片加载失败”；点图打开全屏看图。
 */
@Composable
fun PhotoMessageContent(message: ChatMessage, client: TdLibClient, modifier: Modifier = Modifier) {
    val repository = remember { MediaRepository(client) }
    var bitmap by remember(message.photoFileId) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(message.photoFileId) { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }

    LaunchedEffect(message.photoFileId) {
        bitmap = null
        failed = false
        if (message.photoFileId == 0) {
            failed = true
            return@LaunchedEffect
        }
        val file = repository.localPhotoFile(message.photoFileId)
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
                        .clickable { fullscreen = true },
                    contentScale = ContentScale.FillWidth,
                )
                // 图片的说明文字（caption 存在 ChatMessage.text 里）。
                if (message.text.isNotEmpty()) {
                    Text(
                        text = message.text,
                        style = ChatBodyStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (fullscreen) {
                FullscreenPhotoViewer(
                    bitmap = shownBitmap,
                    onDismiss = { fullscreen = false },
                )
            }
        }
        failed -> {
            Box(
                modifier = modifier
                    .width(240.dp)
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "图片加载失败",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        else -> {
            // 加载中：占位灰块。
            Box(
                modifier = modifier
                    .width(240.dp)
                    .height(180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

/**
 * 全屏看图：Dialog 全屏显示原图，点空白处关闭（点图本身不关闭）。
 */
@Composable
private fun FullscreenPhotoViewer(
    bitmap: android.graphics.Bitmap,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "图片（全屏）",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    // 点图本身不关闭：吃掉点击，不透传到外层空白关闭。
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                    ) { },
                contentScale = ContentScale.Fit,
            )
        }
    }
}
