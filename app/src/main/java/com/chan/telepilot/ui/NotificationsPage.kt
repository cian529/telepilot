package com.chan.telepilot.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 通知和声音页（0.2.8 重写，官方结构）。
 * 显示通知：所有账号（目前只有当前账号会推送，其他账号即将支持）；
 * 聊天通知：私聊 / 群组 / 频道 / 动态 / 回应——每行点进去改，
 * 副标题“开启”/“关闭”/“开启，N 个例外”（GetChatNotificationSettingsExceptions
 * 计数；0.2.5 的分范围开关保留在子页里）；
 * 通话：振动、铃声——无通话功能，只存偏好（不做假开关）；
 * 未读消息数量提示：显示角标（通知渠道 setShowBadge + setNumber）、
 * 包含已静音的聊天、统计未读消息（消息数/对话数）；
 * 应用内通知：应用内提示音/振动/消息预览/发送提示音/应用内在屏幕上弹出；
 * 事件：联系人已加入 Telegram、置顶消息（三范围各设）；
 * 其它：后台服务常驻（KeepAliveService 前台服务保活）、后台网络连接
 * （无干净接口，即将推出）、重复通知（AlarmManager 定时重推摘要）；
 * 重置：重置所有通知策略（ResetAllNotificationSettings）。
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

    val allAccounts by settings.notifAllAccounts.collectAsState()
    val keepAlive by settings.notifKeepAlive.collectAsState()
    val repeatMinutes by settings.notifRepeatMinutes.collectAsState()
    val badgeLauncher by settings.notifBadgeLauncher.collectAsState()
    val badgeIncludeMuted by settings.notifBadgeIncludeMuted.collectAsState()
    val badgeCountMessages by settings.notifBadgeCountMessages.collectAsState()
    val inAppSound by settings.notifInAppSound.collectAsState()
    val inAppVibrate by settings.notifInAppVibrate.collectAsState()
    val inAppPreview by settings.notifInAppPreview.collectAsState()
    val inAppSendSound by settings.notifInAppSendSound.collectAsState()
    val inAppPopup by settings.notifInAppPopup.collectAsState()
    val eventContactJoined by settings.notifEventContactJoined.collectAsState()
    val callVibrate by settings.callVibrate.collectAsState()
    val callRingtone by settings.callRingtone.collectAsState()

    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃；子页早退分支各有自己的壳）。
    val glass = rememberSettingsGlass(settings)

    var sub by remember { mutableStateOf<NotifSub?>(null) }
    var bgNetworkSoon by remember { mutableStateOf(false) }
    var vibrateDialog by remember { mutableStateOf(false) }
    var repeatDialog by remember { mutableStateOf(false) }
    var resetConfirm by remember { mutableStateOf(false) }

    // 各范围开关状态与例外数（列表副标题用）。
    var scopeEnabled by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var scopeExceptions by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var storyExceptions by remember { mutableStateOf(-1) }

    fun loadSummaries() {
        scope.launch {
            if (repository == null) return@launch
            val scopes = mapOf(
                NotificationHelper.SCOPE_PRIVATE to TdApi.NotificationSettingsScopePrivateChats(),
                NotificationHelper.SCOPE_GROUP to TdApi.NotificationSettingsScopeGroupChats(),
                NotificationHelper.SCOPE_CHANNEL to TdApi.NotificationSettingsScopeChannelChats(),
            )
            val enabledMap = mutableMapOf<String, Boolean>()
            val excMap = mutableMapOf<String, Int>()
            for ((key, obj) in scopes) {
                val current = repository.scopeSettings(obj)
                if (current != null) enabledMap[key] = current.muteFor == 0
                excMap[key] = repository.loadChatNotificationExceptions(obj)
            }
            scopeEnabled = enabledMap
            scopeExceptions = excMap
            storyExceptions = repository.loadStoryNotificationExceptions()
        }
    }

    LaunchedEffect(repository) { loadSummaries() }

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

    // 铃声选择器（系统铃声列表，存 Uri 字符串）。
    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) {
            settings.setCallRingtone(uri.toString())
            Toast.makeText(context, "来电铃声已保存", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = sub != null) { sub = null; loadSummaries() }
    BackHandler(enabled = bgNetworkSoon) { bgNetworkSoon = false }

    val currentSub = sub
    if (currentSub != null && repository != null) {
        when (currentSub) {
            NotifSub.Private -> ScopeSubPage(
                title = "私聊通知",
                scopeKey = NotificationHelper.SCOPE_PRIVATE,
                scopeObject = TdApi.NotificationSettingsScopePrivateChats(),
                repository = repository,
                settings = settings,
                onEnable = { ensurePermission() },
                onBack = { sub = null; loadSummaries() },
            )
            NotifSub.Group -> ScopeSubPage(
                title = "群组通知",
                scopeKey = NotificationHelper.SCOPE_GROUP,
                scopeObject = TdApi.NotificationSettingsScopeGroupChats(),
                repository = repository,
                settings = settings,
                onEnable = { ensurePermission() },
                onBack = { sub = null; loadSummaries() },
            )
            NotifSub.Channel -> ScopeSubPage(
                title = "频道通知",
                scopeKey = NotificationHelper.SCOPE_CHANNEL,
                scopeObject = TdApi.NotificationSettingsScopeChannelChats(),
                repository = repository,
                settings = settings,
                onEnable = { ensurePermission() },
                onBack = { sub = null; loadSummaries() },
            )
            NotifSub.Stories -> StoryNotificationsPage(
                repository = repository,
                settings = settings,
                onBack = { sub = null; loadSummaries() },
            )
            NotifSub.Reactions -> ReactionNotificationsPage(
                repository = repository,
                settings = settings,
                onBack = { sub = null },
            )
            NotifSub.Pinned -> PinnedEventsPage(
                repository = repository,
                settings = settings,
                onBack = { sub = null },
            )
        }
        return
    }
    if (bgNetworkSoon) {
        ComingSoonPage(
            title = "后台网络连接",
            description = "后台保持网络连接的功能暂未接入，敬请期待后续版本。",
            onBack = { bgNetworkSoon = false },
        )
        return
    }

    fun scopeSubtitle(key: String): String {
        val enabled = scopeEnabled[key]
        val exceptions = scopeExceptions[key] ?: 0
        return when {
            enabled == null -> "正在加载…"
            !enabled -> "关闭"
            exceptions > 0 -> "开启，$exceptions 个例外"
            else -> "开启"
        }
    }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "通知和声音", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        // —— 显示通知 ——
        SettingsGroup(title = "显示通知") {
            SettingsRow(
                title = "所有账号",
                subtitle = "目前只有当前登录的账号会推送，其他账号即将支持",
                trailing = {
                    Switch(
                        checked = allAccounts,
                        onCheckedChange = { settings.setNotifAllAccounts(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 聊天通知 ——
        SettingsGroup(title = "聊天通知") {
            SettingsRow(
                title = "私聊",
                subtitle = scopeSubtitle(NotificationHelper.SCOPE_PRIVATE),
                onClick = { sub = NotifSub.Private },
            )
            SettingsDivider()
            SettingsRow(
                title = "群组",
                subtitle = scopeSubtitle(NotificationHelper.SCOPE_GROUP),
                onClick = { sub = NotifSub.Group },
            )
            SettingsDivider()
            SettingsRow(
                title = "频道",
                subtitle = scopeSubtitle(NotificationHelper.SCOPE_CHANNEL),
                onClick = { sub = NotifSub.Channel },
            )
            SettingsDivider()
            SettingsRow(
                title = "动态",
                subtitle = if (storyExceptions < 0) "正在加载…"
                else if (storyExceptions > 0) "$storyExceptions 个例外" else "点进去设置",
                onClick = { sub = NotifSub.Stories },
            )
            SettingsDivider()
            SettingsRow(
                title = "回应",
                subtitle = "谁回应消息时提醒我",
                onClick = { sub = NotifSub.Reactions },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 通话（只存偏好，无通话功能） ——
        SettingsGroup(title = "通话") {
            SettingsRow(
                title = "振动",
                subtitle = when (callVibrate) {
                    "short" -> "短振动"
                    "long" -> "长振动"
                    "off" -> "关闭"
                    else -> "默认"
                } + "（仅保存偏好，通话功能即将推出）",
                onClick = { vibrateDialog = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "铃声",
                subtitle = ringtoneDisplayName(context, callRingtone) +
                    "（仅保存偏好，通话功能即将推出）",
                onClick = {
                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "选择来电铃声")
                        putExtra(
                            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                            if (callRingtone == "default") null
                            else runCatching { Uri.parse(callRingtone) }.getOrNull(),
                        )
                    }
                    ringtoneLauncher.launch(intent)
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 未读消息数量提示 ——
        SettingsGroup(title = "未读消息数量提示") {
            SettingsRow(
                title = "显示角标",
                subtitle = "在启动器图标与聊天列表显示未读数（部分桌面不支持）",
                trailing = {
                    Switch(
                        checked = badgeLauncher,
                        onCheckedChange = {
                            settings.setNotifBadgeLauncher(it)
                            scope.launch {
                                // 重建渠道让 setShowBadge 立即生效。
                                NotificationHelper.createChannels(context, settings)
                            }
                        },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "包含已静音的聊天",
                subtitle = "角标里算上已静音聊天的未读数",
                trailing = {
                    Switch(
                        checked = badgeIncludeMuted,
                        onCheckedChange = { settings.setNotifBadgeIncludeMuted(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "统计未读消息",
                subtitle = if (badgeCountMessages) "按未读消息数" else "按未读对话数",
                trailing = {
                    Switch(
                        checked = badgeCountMessages,
                        onCheckedChange = { settings.setNotifBadgeCountMessages(it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 应用内通知 ——
        SettingsGroup(title = "应用内通知") {
            SettingsRow(
                title = "应用内提示音",
                subtitle = "在 App 内收到消息时响一声",
                trailing = {
                    Switch(checked = inAppSound, onCheckedChange = { settings.setNotifInAppSound(it) })
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "应用内振动",
                subtitle = "在 App 内收到消息时振动",
                trailing = {
                    Switch(checked = inAppVibrate, onCheckedChange = { settings.setNotifInAppVibrate(it) })
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "应用内消息预览",
                subtitle = "在 App 内弹出消息内容预览",
                trailing = {
                    Switch(checked = inAppPreview, onCheckedChange = { settings.setNotifInAppPreview(it) })
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "发送提示音",
                subtitle = "消息发送成功时响一声",
                trailing = {
                    Switch(checked = inAppSendSound, onCheckedChange = { settings.setNotifInAppSendSound(it) })
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "应用内在屏幕上弹出",
                subtitle = "在 App 内收到消息时顶部弹出横幅",
                trailing = {
                    Switch(checked = inAppPopup, onCheckedChange = { settings.setNotifInAppPopup(it) })
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 事件 ——
        SettingsGroup(title = "事件") {
            SettingsRow(
                title = "联系人已加入 Telegram",
                subtitle = "有联系人注册 Telegram 时提醒我",
                trailing = {
                    Switch(
                        checked = eventContactJoined,
                        onCheckedChange = { settings.setNotifEventContactJoined(it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "置顶消息",
                subtitle = "聊天置顶新消息时提醒我",
                onClick = { sub = NotifSub.Pinned },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 其它 ——
        SettingsGroup(title = "其它") {
            SettingsRow(
                title = "后台服务常驻",
                subtitle = "前台服务保活，后台不容易被系统杀掉",
                trailing = {
                    Switch(
                        checked = keepAlive,
                        onCheckedChange = {
                            settings.setNotifKeepAlive(it)
                            NotificationHelper.setKeepAlive(context, it)
                        },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "后台网络连接",
                subtitle = "后台保持网络连接（即将推出）",
                onClick = { bgNetworkSoon = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "重复通知",
                subtitle = when (repeatMinutes) {
                    0 -> "关闭"
                    30 -> "每 30 分钟"
                    60 -> "每 1 小时"
                    120 -> "每 2 小时"
                    240 -> "每 4 小时"
                    else -> "每 $repeatMinutes 分钟"
                } + "（有未读消息时重推一次摘要）",
                onClick = { repeatDialog = true },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 重置 ——
        SettingsGroup(title = "重置") {
            SettingsRow(
                title = "重置所有通知策略",
                subtitle = "恢复全部通知设置为默认",
                onClick = { resetConfirm = true },
                trailing = {
                    Text(
                        text = "重置",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (vibrateDialog) {
        AlertDialog(
            onDismissRequest = { vibrateDialog = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("来电振动") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                SettingsGroup(title = "") {
                    for ((value, label) in listOf(
                        "default" to "默认",
                        "short" to "短振动",
                        "long" to "长振动",
                        "off" to "关闭",
                    )) {
                        SettingsRow(
                            title = label,
                            onClick = {
                                settings.setCallVibrate(value)
                                vibrateDialog = false
                            },
                            trailing = {
                                RadioButton(
                                    selected = callVibrate == value,
                                    onClick = {
                                        settings.setCallVibrate(value)
                                        vibrateDialog = false
                                    },
                                )
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { vibrateDialog = false }) { Text("取消") }
            },
        )
    }
    if (repeatDialog) {
        AlertDialog(
            onDismissRequest = { repeatDialog = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("重复通知") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                SettingsGroup(title = "") {
                    for ((minutes, label) in listOf(
                        0 to "关闭",
                        30 to "每 30 分钟",
                        60 to "每 1 小时",
                        120 to "每 2 小时",
                        240 to "每 4 小时",
                    )) {
                        SettingsRow(
                            title = label,
                            onClick = {
                                settings.setNotifRepeatMinutes(minutes)
                                NotificationHelper.scheduleRepeat(context, settings)
                                repeatDialog = false
                            },
                            trailing = {
                                RadioButton(
                                    selected = repeatMinutes == minutes,
                                    onClick = {
                                        settings.setNotifRepeatMinutes(minutes)
                                        NotificationHelper.scheduleRepeat(context, settings)
                                        repeatDialog = false
                                    },
                                )
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { repeatDialog = false }) { Text("取消") }
            },
        )
    }
    if (resetConfirm && repository != null) {
        AlertDialog(
            onDismissRequest = { resetConfirm = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("重置所有通知策略？") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                Text("全部通知设置（私聊/群组/频道/动态/回应）恢复默认，本地偏好也一起重置。")
            },
            confirmButton = {
                Button(onClick = {
                    resetConfirm = false
                    scope.launch {
                        val ok = repository.resetAllNotificationSettings()
                        if (ok) {
                            Toast.makeText(context, "通知策略已重置", Toast.LENGTH_SHORT).show()
                            loadSummaries()
                        } else {
                            Toast.makeText(context, "重置失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text("重置")
                }
            },
            dismissButton = {
                TextButton(onClick = { resetConfirm = false }) { Text("取消") }
            },
        )
    }
    }
}

private enum class NotifSub {
    Private, Group, Channel, Stories, Reactions, Pinned,
}

/** 铃声 Uri 存的值 → 显示名（"default" 显示“默认”）。 */
private fun ringtoneDisplayName(context: android.content.Context, stored: String): String {
    if (stored == "default" || stored.isBlank()) return "默认"
    return runCatching {
        val uri = Uri.parse(stored)
        RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "已选择"
    }.getOrDefault("已选择")
}

/** 一个范围（私聊/群组/频道）的通知子页：0.2.5 的四开关 + 置顶消息开关。 */
@Composable
private fun ScopeSubPage(
    title: String,
    scopeKey: String,
    scopeObject: TdApi.NotificationSettingsScope,
    repository: ChatRepository,
    settings: SettingsStore,
    onEnable: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val enabled by settings.notifEnabled(scopeKey).collectAsState()
    val sound by settings.notifSound(scopeKey).collectAsState()
    val vibration by settings.notifVibration(scopeKey).collectAsState()
    val preview by settings.notifPreview(scopeKey).collectAsState()
    var pinnedEnabled by remember { mutableStateOf(true) }
    var exceptions by remember { mutableStateOf(-1) }

    LaunchedEffect(repository, scopeKey) {
        val current = repository.scopeSettings(scopeObject) ?: return@LaunchedEffect
        settings.setNotifEnabled(scopeKey, current.muteFor == 0)
        settings.setNotifSound(scopeKey, current.soundId != 0L)
        if (current.soundId != 0L) {
            settings.setNotifSoundIdBackup(scopeKey, current.soundId)
        }
        settings.setNotifPreview(scopeKey, current.showPreview)
        pinnedEnabled = repository.isScopePinnedNotificationsEnabled(scopeObject)
        exceptions = repository.loadChatNotificationExceptions(scopeObject)
    }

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

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = title, onBack = onBack) {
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
            SettingsDivider()
            SettingsRow(
                title = "置顶消息提醒",
                subtitle = "该范围聊天置顶新消息时提醒我",
                trailing = {
                    Switch(
                        checked = pinnedEnabled,
                        onCheckedChange = { next ->
                            pinnedEnabled = next
                            scope.launch {
                                if (!repository.setScopePinnedNotifications(scopeObject, next)) {
                                    pinnedEnabled = !next
                                    Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (exceptions < 0) "正在加载例外…" else "例外：$exceptions 个聊天单独设置了通知（在各聊天里改静音/取消静音）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

/** 动态通知子页：每范围的动态静音开关 + 动态例外数。 */
@Composable
private fun StoryNotificationsPage(
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var muted by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var exceptions by remember { mutableStateOf(-1) }

    val scopes = remember {
        listOf(
            NotificationHelper.SCOPE_PRIVATE to TdApi.NotificationSettingsScopePrivateChats(),
            NotificationHelper.SCOPE_GROUP to TdApi.NotificationSettingsScopeGroupChats(),
            NotificationHelper.SCOPE_CHANNEL to TdApi.NotificationSettingsScopeChannelChats(),
        )
    }
    val titles = mapOf(
        NotificationHelper.SCOPE_PRIVATE to "私聊",
        NotificationHelper.SCOPE_GROUP to "群组",
        NotificationHelper.SCOPE_CHANNEL to "频道",
    )

    LaunchedEffect(repository) {
        val map = mutableMapOf<String, Boolean>()
        for ((key, obj) in scopes) {
            map[key] = repository.isScopeStoryMuted(obj)
        }
        muted = map
        exceptions = repository.loadStoryNotificationExceptions()
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "动态通知", onBack = onBack) {
        SettingsGroup(title = "动态通知") {
            scopes.forEachIndexed { index, (key, obj) ->
                val isMuted = muted[key] ?: false
                SettingsRow(
                    title = titles[key] ?: key,
                    subtitle = if (isMuted) "动态通知已静音" else "动态通知开启",
                    trailing = {
                        Switch(
                            checked = !isMuted,
                            onCheckedChange = { next ->
                                muted = muted + (key to !next)
                                scope.launch {
                                    if (!repository.setScopeStoryMute(obj, !next)) {
                                        muted = muted + (key to isMuted)
                                        Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )
                    },
                )
                if (index < scopes.size - 1) SettingsDivider()
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (exceptions < 0) "正在加载例外…" else "例外：$exceptions 个聊天单独设置了动态通知",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

/** 回应通知子页（SetReactionNotificationSettings；无 getter，显示值以本地偏好为准）。 */
@Composable
private fun ReactionNotificationsPage(
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgSource by settings.reactionMsgSource.collectAsState()
    val storySource by settings.reactionStorySource.collectAsState()
    val pollSource by settings.reactionPollSource.collectAsState()
    val sound by settings.reactionSound.collectAsState()
    val preview by settings.reactionPreview.collectAsState()

    fun save(msg: String, story: String, poll: String, soundOn: Boolean, previewOn: Boolean) {
        scope.launch {
            if (repository.setReactionNotificationSettings(msg, story, poll, soundOn, previewOn)) {
                settings.setReactionMsgSource(msg)
                settings.setReactionStorySource(story)
                settings.setReactionPollSource(poll)
                settings.setReactionSound(soundOn)
                settings.setReactionPreview(previewOn)
            } else {
                Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "回应通知", onBack = onBack) {
        SettingsGroup(title = "谁回应时提醒我") {
            ReactionSourceRow(
                title = "消息回应",
                current = msgSource,
                onSelect = { save(it, storySource, pollSource, sound, preview) },
            )
            SettingsDivider()
            ReactionSourceRow(
                title = "动态回应",
                current = storySource,
                onSelect = { save(msgSource, it, pollSource, sound, preview) },
            )
            SettingsDivider()
            ReactionSourceRow(
                title = "投票回应",
                current = pollSource,
                onSelect = { save(msgSource, storySource, it, sound, preview) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "提醒方式") {
            SettingsRow(
                title = "声音",
                trailing = {
                    Switch(
                        checked = sound,
                        onCheckedChange = { save(msgSource, storySource, pollSource, it, preview) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "预览",
                subtitle = "通知里显示回应内容",
                trailing = {
                    Switch(
                        checked = preview,
                        onCheckedChange = { save(msgSource, storySource, pollSource, sound, it) },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

@Composable
private fun ReactionSourceRow(
    title: String,
    current: String,
    onSelect: (String) -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    var dialog by remember { mutableStateOf(false) }
    SettingsRow(
        title = title,
        subtitle = when (current) {
            "contacts" -> "我的联系人"
            "none" -> "关闭"
            else -> "所有人"
        },
        onClick = { dialog = true },
    )
    if (dialog) {
        AlertDialog(
            onDismissRequest = { dialog = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(title) },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                SettingsGroup(title = "") {
                    for ((value, label) in listOf(
                        "all" to "所有人",
                        "contacts" to "我的联系人",
                        "none" to "关闭",
                    )) {
                        SettingsRow(
                            title = label,
                            onClick = { onSelect(value); dialog = false },
                            trailing = {
                                RadioButton(
                                    selected = current == value,
                                    onClick = { onSelect(value); dialog = false },
                                )
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { dialog = false }) { Text("取消") }
            },
        )
    }
}

/** 置顶消息事件子页：三范围各一个开关（disablePinnedMessageNotifications）。 */
@Composable
private fun PinnedEventsPage(
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    val scopes = remember {
        listOf(
            NotificationHelper.SCOPE_PRIVATE to TdApi.NotificationSettingsScopePrivateChats(),
            NotificationHelper.SCOPE_GROUP to TdApi.NotificationSettingsScopeGroupChats(),
            NotificationHelper.SCOPE_CHANNEL to TdApi.NotificationSettingsScopeChannelChats(),
        )
    }
    val titles = mapOf(
        NotificationHelper.SCOPE_PRIVATE to "私聊",
        NotificationHelper.SCOPE_GROUP to "群组",
        NotificationHelper.SCOPE_CHANNEL to "频道",
    )

    LaunchedEffect(repository) {
        val map = mutableMapOf<String, Boolean>()
        for ((key, obj) in scopes) {
            map[key] = repository.isScopePinnedNotificationsEnabled(obj)
        }
        enabled = map
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "置顶消息提醒", onBack = onBack) {
        SettingsGroup(title = "置顶消息") {
            scopes.forEachIndexed { index, (key, obj) ->
                val isEnabled = enabled[key] ?: true
                SettingsRow(
                    title = titles[key] ?: key,
                    subtitle = "该范围聊天置顶新消息时提醒我",
                    trailing = {
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { next ->
                                enabled = enabled + (key to next)
                                scope.launch {
                                    if (!repository.setScopePinnedNotifications(obj, next)) {
                                        enabled = enabled + (key to !next)
                                        Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )
                    },
                )
                if (index < scopes.size - 1) SettingsDivider()
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "对应 TDLib 的 disablePinnedMessageNotifications；关了则该范围聊天置顶消息时不提醒。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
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
