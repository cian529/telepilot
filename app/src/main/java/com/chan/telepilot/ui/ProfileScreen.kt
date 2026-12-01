package com.chan.telepilot.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.StoryItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.ui.theme.appBackground
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 个人资料页（0.2.8 重写，官方结构）。
 * 顶栏：左上角二维码、右上角 ⋮ 菜单（分享名片、复制用户名）；
 * 大圆形头像（点开看大图）；名字 + 在线状态；
 * 三按钮：设置照片（SetProfilePhoto 真换头像）、编辑信息（进账号页）、
 * 设置（进设置页）；电话卡片（真实手机号）；
 * “动态 / 已归档的动态”页签（GetChatActiveStories / GetChatArchivedStories
 * 只读；无动态显示官方同款“暂无贴文”空状态）；
 * 底部“添加贴文”——动态发布是本版明确不动的大件，这里诚实标即将推出。
 */
@Composable
fun ProfileScreen(
    manager: TdLibManager,
    onOpenAccountEdit: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val accounts by manager.accounts.collectAsState()
    val activeId by manager.activeAccountId.collectAsState()
    val account = accounts.firstOrNull { it.id == activeId } ?: accounts.firstOrNull()

    val client = manager.activeClient()
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var me by remember { mutableStateOf<ContactItem?>(null) }
    var avatarFile by remember { mutableStateOf<File?>(null) }
    var onlineStatus by remember { mutableStateOf("") }
    var stories by remember { mutableStateOf<List<StoryItem>?>(null) }
    var archivedStories by remember { mutableStateOf<List<StoryItem>?>(null) }
    var storyTab by remember { mutableStateOf(0) } // 0 = 动态，1 = 已归档的动态
    var showQr by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showBigAvatar by remember { mutableStateOf(false) }
    var uploadingPhoto by remember { mutableStateOf(false) }

    fun reloadMe() {
        scope.launch {
            val loadedMe = repository?.loadMe()
            me = loadedMe
            if (loadedMe != null) {
                if (loadedMe.avatarFileId != 0) {
                    avatarFile = repository.downloadFile(loadedMe.avatarFileId)
                }
                onlineStatus = repository.loadMyOnlineStatus()
            }
        }
    }

    fun reloadStories() {
        scope.launch {
            stories = repository?.loadMyStories()
            archivedStories = repository?.loadMyArchivedStories()
        }
    }

    LaunchedEffect(repository) {
        reloadMe()
        reloadStories()
    }

    // 选图 → 拷到 filesDir → SetProfilePhoto 真换头像。
    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null || repository == null) return@rememberLauncherForActivityResult
        uploadingPhoto = true
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val target = File(context.filesDir, "profile_photo.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    target
                } catch (_: Exception) {
                    null
                }
            }
            if (file == null || !file.exists()) {
                uploadingPhoto = false
                Toast.makeText(context, "读取图片失败", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val error = repository.setMyProfilePhoto(file.absolutePath)
            uploadingPhoto = false
            if (error == null) {
                Toast.makeText(context, "头像已更新", Toast.LENGTH_SHORT).show()
                reloadMe()
            } else {
                Toast.makeText(context, "设置头像失败：$error", Toast.LENGTH_LONG).show()
            }
        }
    }

    val displayName = me?.name?.takeIf { it.isNotBlank() }
        ?: account?.displayName?.takeIf { it.isNotBlank() }
        ?: "未登录"
    val phone = me?.phone?.takeIf { it.isNotBlank() }
        ?: account?.phone?.takeIf { it.isNotBlank() }
        ?: ""
    val username = me?.username ?: ""
    val profileLink = QrCodeHelper.profileLink(username, phone)

    Column(
        modifier = Modifier.fillMaxSize().appBackground().statusBarsPadding(),
    ) {
        // —— 顶栏：二维码（左）、⋮ 菜单（右） ——
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { showQr = true }) {
                Icon(
                    imageVector = Icons.Default.QrCode2,
                    contentDescription = "我的二维码",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "更多",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("分享名片") },
                        onClick = {
                            showMenu = false
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "$displayName\n$profileLink")
                            }
                            context.startActivity(
                                Intent.createChooser(intent, "分享名片"),
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制用户名") },
                        onClick = {
                            showMenu = false
                            if (username.isNotBlank()) {
                                clipboard.setText(AnnotatedString("@$username"))
                                Toast.makeText(context, "用户名已复制", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "你还没有设置用户名", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("复制个人链接") },
                        onClick = {
                            showMenu = false
                            clipboard.setText(AnnotatedString(profileLink))
                            Toast.makeText(context, "链接已复制", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            // —— 大头像（点开看大图） ——
            Box(
                modifier = Modifier.clickable { showBigAvatar = true },
                contentAlignment = Alignment.Center,
            ) {
                AvatarImage(file = avatarFile, name = displayName, size = 120.dp)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onlineStatus.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = onlineStatus,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            // —— 三按钮 ——
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { pickPhoto.launch("image/*") },
                    enabled = !uploadingPhoto,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (uploadingPhoto) "上传中…" else "设置照片")
                }
                Button(
                    onClick = onOpenAccountEdit,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("编辑信息")
                }
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("设置")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // —— 电话卡片 ——
            if (phone.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = phone,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "手机",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            // —— 动态页签 ——
            Row(modifier = Modifier.fillMaxWidth()) {
                StoryTab(
                    title = "动态",
                    selected = storyTab == 0,
                    onClick = { storyTab = 0 },
                    modifier = Modifier.weight(1f),
                )
                StoryTab(
                    title = "已归档的动态",
                    selected = storyTab == 1,
                    onClick = { storyTab = 1 },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            val list = if (storyTab == 0) stories else archivedStories
            when (list) {
                null -> {
                    Text(
                        text = "正在加载…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 32.dp),
                    )
                }
                else -> {
                    if (list.isEmpty()) {
                        // 官方同款空状态。
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "暂无贴文",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "发布照片和视频并显示在您的个人资料页上",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        // 动态封面九宫格（只读展示，点开看大图暂不支持）。
                        val rows = list.chunked(3)
                        for (row in rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (story in row) {
                                    StoryThumb(
                                        story = story,
                                        repository = repository,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                // 补齐最后一行空位。
                                repeat(3 - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // —— 添加贴文 ——
            Button(
                onClick = {
                    Toast.makeText(context, "动态发布即将推出", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("添加贴文")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showQr) {
        QrCodeDialog(link = profileLink, onDismiss = { showQr = false })
    }
    if (showBigAvatar) {
        AvatarDialog(file = avatarFile, name = displayName, onDismiss = { showBigAvatar = false })
    }
}

@Composable
private fun StoryTab(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(2.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
        )
    }
}

/** 动态封面缩略图（downloadFile 下图 + 解码；没图时显示占位块）。 */
@Composable
private fun StoryThumb(
    story: StoryItem,
    repository: ChatRepository?,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(story.storyId) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(story.storyId) {
        if (story.thumbFileId != 0 && repository != null) {
            val file = repository.downloadFile(story.thumbFileId)
            bitmap = withContext(Dispatchers.IO) {
                file?.let { BitmapFactory.decodeFile(it.absolutePath) }
            }
        }
    }
    val bmp = bitmap
    Box(
        modifier = modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "动态",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Icon(
                imageVector = Icons.Default.PhotoCamera,
                contentDescription = "动态",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
        if (story.isForCloseFriends) {
            Box(
                modifier = Modifier.fillMaxSize().padding(4.dp),
                contentAlignment = Alignment.TopEnd,
            ) {
                Text(
                    text = "密友",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** 大头像弹窗（方形原图，不是圆形裁剪）。 */
@Composable
private fun AvatarDialog(
    file: File?,
    name: String,
    onDismiss: () -> Unit,
) {
    var bitmap by remember(file?.absolutePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file?.absolutePath) {
        bitmap = withContext(Dispatchers.IO) {
            file?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(12.dp))
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = name,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    AvatarImage(file = null, name = name, size = 200.dp)
                }
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    }
}
