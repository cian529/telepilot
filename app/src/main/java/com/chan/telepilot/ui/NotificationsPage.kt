package com.chan.telepilot.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 通知页（0.2.5，设置 → 通知，真功能）。
 *
 * 每范围（私聊 / 群组 / 频道）三档开关，接 GetScopeNotificationSettings /
 * SetScopeNotificationSettings（javap 核过 1.8.71 的 ScopeNotificationSettings
 * 是九字段：muteFor / soundId / showPreview / useDefaultMuteStories /
 * muteStories / storySoundId / showStoryPoster / disablePinnedMessageNotifications /
 * disableMentionNotifications；改的时候只动要改的那几个字段，其余原样写回）：
 * - 通知开关：muteFor 0（不静音）与 31536000 秒（静音一年）切换——服务端静音，真实；
 * - 声音开关：soundId 0 = 禁用声音；再打开时恢复关之前保存的 soundId
 *   （TDLib 没有“默认音”的公开取值，不猜 id；声音开关同时作用到本地
 *   通知渠道，渠道声音立即生效）；
 * - 预览开关：showPreview。
 * 震动开关只作用于本地通知渠道（TDLib 范围设置里没有震动字段）。
 * 改完立刻写 TDLib + 本地偏好 + 重建渠道，三处一致。
 *
 * API 33+ 运行时申请 POST_NOTIFICATIONS：在通知页点开某范围的通知开关时
 * 申请；被拒就 Toast 提示去系统设置里开（不反复弹）。
 * 标记（showUnreadBadge）仍是真开关：关了聊天列表、分类标签与底部导航的
 * 未读角标都不显示。
 * 通话：通话功能本身尚未接入，诚实标“即将推出”，不做假开关。
 */
@Composable
fun NotificationsPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val showUnreadBadge by settings.showUnreadBadge.collectAsState()
    var callSoon by remember { mutableStateOf(false) }
    BackHandler(enabled = callSoon) { callSoon = false }

    // 申请通知权限的 launcher：点开通知开关时用，被拒只提示一次。
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "通知权限被拒，去系统设置里打开才能收到提醒", Toast.LENGTH_LONG).show()
        }
    }
    fun ensurePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (callSoon) {
        ComingSoonPage(
            title = "通话",
            description = "通话提醒设置即将推出，通话功能本身也尚未接入。",
            onBack = { callSoon = false },
        )
        return
    }

    SettingsSubPageScaffold(title = "通知", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        ScopeSection(
            title = "私聊",
            scopeKey = NotificationHelper.SCOPE_PRIVATE,
            scopeObject = TdApi.NotificationSettingsScopePrivateChats(),
            repository = repository,
            settings = settings,
            onEnable = { ensurePermission() },
        )
        Spacer(modifier = Modifier.height(24.dp))
        ScopeSection(
            title = "群组",
            scopeKey = NotificationHelper.SCOPE_GROUP,
            scopeObject = TdApi.NotificationSettingsScopeGroupChats(),
            repository = repository,
            settings = settings,
            onEnable = { ensurePermission() },
        )
        Spacer(modifier = Modifier.height(24.dp))
        ScopeSection(
            title = "频道",
            scopeKey = NotificationHelper.SCOPE_CHANNEL,
            scopeObject = TdApi.NotificationSettingsScopeChannelChats(),
            repository = repository,
            settings = settings,
            onEnable = { ensurePermission() },
        )
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "标记") {
            SettingsRow(
                title = "标记",
                subtitle = "在聊天列表与底部导航显示未读角标",
                icon = Icons.Default.Badge,
                onClick = { settings.setShowUnreadBadge(!showUnreadBadge) },
                trailing = {
                    Switch(
                        checked = showUnreadBadge,
                        onCheckedChange = { settings.setShowUnreadBadge(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "通话") {
            SettingsMenuRow(
                title = "通话",
                subtitle = "来电提醒与铃声（即将推出）",
                icon = Icons.Default.Call,
                iconBackground = Color(0xFF4CAF50),
                onClick = { callSoon = true },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** 一个范围（私聊/群组/频道）的三档开关：通知 / 声音 / 震动 / 预览。 */
@Composable
private fun ScopeSection(
    title: String,
    scopeKey: String,
    scopeObject: TdApi.NotificationSettingsScope,
    repository: ChatRepository,
    settings: SettingsStore,
    onEnable: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val enabled by settings.notifEnabled(scopeKey).collectAsState()
    val sound by settings.notifSound(scopeKey).collectAsState()
    val vibration by settings.notifVibration(scopeKey).collectAsState()
    val preview by settings.notifPreview(scopeKey).collectAsState()

    // 进页拉一次服务端当前值，和本地偏好对齐（服务端说了算，本地是镜像）。
    LaunchedEffect(repository, scopeKey) {
        val current = repository.scopeSettings(scopeObject) ?: return@LaunchedEffect
        settings.setNotifEnabled(scopeKey, current.muteFor == 0)
        settings.setNotifSound(scopeKey, current.soundId != 0L)
        if (current.soundId != 0L) {
            settings.setNotifSoundIdBackup(scopeKey, current.soundId)
        }
        settings.setNotifPreview(scopeKey, current.showPreview)
    }

    /** 把改动写回 TDLib（只动指定字段，其余按服务端当前值原样写回）。 */
    fun writeBack(
        muteFor: Int? = null,
        soundId: Long? = null,
        showPreview: Boolean? = null,
    ) {
        scope.launch {
            val current = repository.scopeSettings(scopeObject)
            if (current == null) {
                Toast.makeText(context, "读取当前设置失败", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val updated = copyScopeSettings(current, muteFor, soundId, showPreview)
            val ok = repository.setScopeSettings(scopeObject, updated)
            if (ok) {
                NotificationHelper.applyScope(context, settings, scopeKey)
            } else {
                Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    SettingsGroup(title = title) {
        SettingsRow(
            title = "通知",
            subtitle = "新消息提醒",
            icon = Icons.Default.Notifications,
            onClick = {
                val next = !enabled
                settings.setNotifEnabled(scopeKey, next)
                if (next) onEnable()
                writeBack(muteFor = if (next) 0 else 31536000)
            },
            trailing = {
                Switch(
                    checked = enabled,
                    onCheckedChange = { next ->
                        settings.setNotifEnabled(scopeKey, next)
                        if (next) onEnable()
                        writeBack(muteFor = if (next) 0 else 31536000)
                    },
                )
            },
        )
        SettingsDivider()
        SettingsRow(
            title = "声音",
            subtitle = "新消息提示音",
            icon = Icons.Default.VolumeUp,
            enabled = enabled,
            onClick = {
                val next = !sound
                settings.setNotifSound(scopeKey, next)
                if (!next) {
                    // 关声音：先把当前 soundId 存起来，再写 0（禁用）。
                    scope.launch {
                        val current = repository.scopeSettings(scopeObject)
                        if (current != null && current.soundId != 0L) {
                            settings.setNotifSoundIdBackup(scopeKey, current.soundId)
                        }
                        writeBack(soundId = 0L)
                    }
                } else {
                    // 开声音：恢复之前保存的 soundId；没有保存值时不猜 id，
                    // 只靠本地通知渠道发声（TDLib 那侧保持 0 不写错值）。
                    val backup = settings.notifSoundIdBackup(scopeKey)
                    if (backup != 0L) writeBack(soundId = backup)
                    NotificationHelper.applyScope(context, settings, scopeKey)
                }
            },
            trailing = {
                Switch(
                    checked = sound,
                    enabled = enabled,
                    onCheckedChange = { next ->
                        settings.setNotifSound(scopeKey, next)
                        if (!next) {
                            scope.launch {
                                val current = repository.scopeSettings(scopeObject)
                                if (current != null && current.soundId != 0L) {
                                    settings.setNotifSoundIdBackup(scopeKey, current.soundId)
                                }
                                writeBack(soundId = 0L)
                            }
                        } else {
                            val backup = settings.notifSoundIdBackup(scopeKey)
                            if (backup != 0L) writeBack(soundId = backup)
                            NotificationHelper.applyScope(context, settings, scopeKey)
                        }
                    },
                )
            },
        )
        SettingsDivider()
        SettingsRow(
            title = "震动",
            subtitle = "收到消息时震动（只作用于本机通知渠道）",
            enabled = enabled,
            onClick = {
                settings.setNotifVibration(scopeKey, !vibration)
                NotificationHelper.applyScope(context, settings, scopeKey)
            },
            trailing = {
                Switch(
                    checked = vibration,
                    enabled = enabled,
                    onCheckedChange = {
                        settings.setNotifVibration(scopeKey, it)
                        NotificationHelper.applyScope(context, settings, scopeKey)
                    },
                )
            },
        )
        SettingsDivider()
        SettingsRow(
            title = "预览",
            subtitle = "通知里显示消息内容",
            enabled = enabled,
            onClick = {
                val next = !preview
                settings.setNotifPreview(scopeKey, next)
                writeBack(showPreview = next)
            },
            trailing = {
                Switch(
                    checked = preview,
                    enabled = enabled,
                    onCheckedChange = { next ->
                        settings.setNotifPreview(scopeKey, next)
                        writeBack(showPreview = next)
                    },
                )
            },
        )
    }
}

/** 复制一份 ScopeNotificationSettings，只改指定字段（其余按原值写回）。 */
private fun copyScopeSettings(
    current: TdApi.ScopeNotificationSettings,
    muteFor: Int?,
    soundId: Long?,
    showPreview: Boolean?,
): TdApi.ScopeNotificationSettings {
    return TdApi.ScopeNotificationSettings().apply {
        this.muteFor = muteFor ?: current.muteFor
        this.soundId = soundId ?: current.soundId
        this.showPreview = showPreview ?: current.showPreview
        useDefaultMuteStories = current.useDefaultMuteStories
        muteStories = current.muteStories
        storySoundId = current.storySoundId
        showStoryPoster = current.showStoryPoster
        disablePinnedMessageNotifications = current.disablePinnedMessageNotifications
        disableMentionNotifications = current.disableMentionNotifications
    }
}
