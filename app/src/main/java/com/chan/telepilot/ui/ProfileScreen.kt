package com.chan.telepilot.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.data.StoryItem
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.liquidGlassCard
import com.chan.telepilot.ui.theme.appBackground
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 个人资料页（0.2.8 重写，官方结构）。
 * 顶栏：左上角二维码、右上角 ⋮ 菜单（分享名片、复制用户名）；
 * 大圆形头像（点开菜单：设置照片 / 查看大图）；名字 + 在线状态；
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
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；
    // 没传时玻璃全关、界面与原来一模一样。
    settings: SettingsStore? = null,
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
    var showAvatarMenu by remember { mutableStateOf(false) }
    // 0.2.61：Liquid Glass——顶栏变玻璃胶囊、电话卡片与动态页签变玻璃卡片、
    // 大头像弹窗变玻璃弹窗；滚动内容是 Haze 的背景层。
    // 0.2.62：兜底 flow 必须无条件 remember——0.2.61 的
    // `settings?.liquidGlassEnabled ?: remember { ... }` 是条件调用 hooks，
    // settings 一旦在 null / 非 null 之间翻一次，Compose 槽位就错位闪退。
    val fallbackLiquidGlass = remember { MutableStateFlow(false) }
    val fallbackPowerSaver = remember { MutableStateFlow(false) }
    val liquidGlass by (settings?.liquidGlassEnabled ?: fallbackLiquidGlass)
        .collectAsState()
    val powerSaver by (settings?.powerSaver ?: fallbackPowerSaver)
        .collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hazeState = remember { HazeState() }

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

    // 选图换头像（0.2.22 共用流程，见 ProfilePhotoPicker：每步都 Toast +
    // 记诊断日志，失败必吭声；成功后核对头像 fileId 真变了才报已更新）。
    val photoPicker = rememberProfilePhotoPicker(repository) { reloadMe() }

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
        // 0.2.61：开玻璃时变通栏胶囊（56dp 高、28dp 圆角、左右各 12dp 边距，
        // 与主页顶栏胶囊同款）；关着时 LiquidGlassBox 只剩一个普通 Box，
        // 里面的 Row 与原来一模一样。
        LiquidGlassBox(
            hazeState = hazeState,
            enabled = liquidGlass,
            blurEnabled = !powerSaver,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
                .then(
                    if (liquidGlass) Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    else Modifier,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .then(
                        if (liquidGlass) Modifier.height(56.dp).padding(horizontal = 8.dp)
                        else Modifier.padding(horizontal = 4.dp),
                    ),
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
        }

        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .then(if (liquidGlass) Modifier.haze(hazeState) else Modifier)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            // —— 大头像（点开菜单：设置照片 / 查看大图，0.2.22 照官方） ——
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier.clickable { showAvatarMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    AvatarImage(file = avatarFile, name = displayName, size = 120.dp)
                }
                DropdownMenu(
                    expanded = showAvatarMenu,
                    onDismissRequest = { showAvatarMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("设置照片") },
                        onClick = {
                            showAvatarMenu = false
                            photoPicker.launch()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("查看大图") },
                        onClick = {
                            showAvatarMenu = false
                            showBigAvatar = true
                        },
                    )
                }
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
                    onClick = { photoPicker.launch() },
                    enabled = !photoPicker.uploading,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (photoPicker.uploading) "上传中…" else "设置照片")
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
                // 0.2.61：电话卡片变玻璃卡片（开着时包 LiquidGlassBox、Surface 底色透明；
                // 关着时 LiquidGlassBox 只剩普通 Box，Surface 与原来一样）。
                // 0.2.62：LiquidGlassBox 改轻量玻璃卡片（liquidGlassCard，不走 hazeChild）——
                // Haze 1.1.0 禁止 hazeChild 落在同 HazeState 的 haze 源里面，0.2.61 的
                // 电话卡片是滚动列 haze 源里的同 state hazeChild，点个人资料首帧就闪退；
                // 轻量卡片是聊天行同款配方，外观一致、永不触发那条 require。
                // 顶栏的真模糊不受影响（顶栏是滚动列的兄弟，采滚动内容做模糊源）。
                val phoneCardContent: @Composable () -> Unit = {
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
                if (liquidGlass) {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .liquidGlassCard(
                                isDark = isDark,
                                enabled = true,
                                shape = RoundedCornerShape(16.dp),
                            ),
                    ) {
                        phoneCardContent()
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        phoneCardContent()
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            // —— 动态页签 ——
            // 0.2.61：页签行变玻璃胶囊（开着时包 LiquidGlassBox；关着时只剩普通 Box，
            // 里面的 StoryTab 与原来一样）。
            // 0.2.62：同电话卡片，LiquidGlassBox 改轻量玻璃卡片（28dp 胶囊造型）。
            val storyTabsContent: @Composable () -> Unit = {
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
            }
            if (liquidGlass) {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .liquidGlassCard(
                            isDark = isDark,
                            enabled = true,
                            shape = RoundedCornerShape(28.dp),
                        ),
                ) {
                    storyTabsContent()
                }
            } else {
                storyTabsContent()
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
        AvatarDialog(
            file = avatarFile,
            name = displayName,
            onDismiss = { showBigAvatar = false },
            // 0.2.61：大头像弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            liquidGlass = liquidGlass,
            isDark = isDark,
        )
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

/** 大头像弹窗（方形原图，不是圆形裁剪）。0.2.22 起账号页共用，不再 private。 */
@Composable
fun AvatarDialog(
    file: File?,
    name: String,
    onDismiss: () -> Unit,
    // 0.2.61：玻璃开关 + 深浅（ProfileScreen 传下来；账号页等老调用方不传，
    // 默认关、弹窗与原来一样）。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    var bitmap by remember(file?.absolutePath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(file?.absolutePath) {
        bitmap = withContext(Dispatchers.IO) {
            file?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        if (liquidGlass) DialogBlurBehindEffect()
        Surface(
            color = if (liquidGlass) glassDialogContainerColor(isDark)
            else MaterialTheme.colorScheme.surface,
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
