package com.chan.telepilot.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.tdlib.ChatRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 头像位图内存缓存：key 是本地文件绝对路径（头像换了 fileId 也会变，不会串）。 */
private val avatarBitmapCache = ConcurrentHashMap<String, Bitmap>()

/** 清掉全部头像位图缓存（换头像成功后强制刷新用，旧图再也不会被误画出来）。 */
fun clearAvatarBitmapCache() {
    avatarBitmapCache.clear()
}

private val avatarColors = listOf(
    Color(0xFF00897B),
    Color(0xFF7B1FA2),
    Color(0xFF1565C0),
    Color(0xFFEF6C00),
    Color(0xFF2E7D32),
    Color(0xFFC62828),
    Color(0xFF6A1B9A),
    Color(0xFF0277BD),
)

/**
 * 对话头像：有头像时解本地文件显示，没有（或还没下下来）时画名字首字母圆块。
 * 头像文件经 [ChatRepository.avatarFile] 取（内部 DownloadFile + 等 UpdateFile 完成）。
 */
@Composable
fun AvatarImage(
    chat: ChatItem,
    repository: ChatRepository,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    var file by remember(chat.id, chat.avatarFileId) { mutableStateOf<File?>(null) }
    LaunchedEffect(chat.id, chat.avatarFileId) {
        file = null
        if (chat.avatarFileId != 0) {
            file = repository.avatarFile(chat)
        }
    }
    AvatarImage(
        file = file,
        name = chat.title,
        isDeleted = chat.isDeletedAccount,
        modifier = modifier,
        size = size,
    )
}

/**
 * 直接给本地文件 + 名字画头像；没有文件时画首字母圆块。
 * 0.2.42：isDeleted=true（对方已删号）时画灰底“?”，不按空名哈希颜色
 * （空名哈希固定出绿色，跟正常头像撞色还误导人）。
 */
@Composable
fun AvatarImage(
    file: File?,
    name: String,
    isDeleted: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    var bitmap by remember(file?.absolutePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file?.absolutePath) {
        bitmap = withContext(Dispatchers.IO) { file?.let { decodeAvatar(it) } }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = name,
            modifier = modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(
            modifier = modifier.size(size).clip(CircleShape).background(
                if (isDeleted) Color(0xFF9E9E9E) else colorForName(name),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isDeleted) "?" else initialOf(name),
                color = Color.White,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun decodeAvatar(file: File): Bitmap? {
    val path = file.absolutePath
    avatarBitmapCache[path]?.let { return it }
    val bmp = BitmapFactory.decodeFile(path) ?: return null
    if (avatarBitmapCache.size > 200) avatarBitmapCache.clear()
    avatarBitmapCache[path] = bmp
    return bmp
}

private fun colorForName(name: String): Color {
    val index = (name.hashCode() and Int.MAX_VALUE) % avatarColors.size
    return avatarColors[index]
}

private fun initialOf(name: String): String {
    val first = name.trim().firstOrNull() ?: return "?"
    return first.uppercaseChar().toString()
}
