package com.chan.telepilot.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ActiveSessionInfo
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 设备页（0.2.8 重写，官方结构）。
 * 顶部：扫码连桌面版/网页版（CameraX + ZXing 扫码，扫到 tg://login 链接
 * 调 ConfirmQrCodeAuthentication）+ 添加设备（手动粘贴链接保底）；
 * 此设备（当前会话 + 在线）；注销所有其它设备上的会话；
 * 活跃会话列表（设备名/版本/地点/最后活跃时间，点行进详情/终止）；
 * 自动终止旧会话（SetInactiveSessionTtl；TDLib 没有 getter，显示上次设置值，
 * 默认 180 天 = 6 个月）。
 */
@Composable
fun DevicesPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sessions by remember { mutableStateOf<List<ActiveSessionInfo>?>(null) }
    var terminatingId by remember { mutableStateOf<Long?>(null) }
    var terminatingAll by remember { mutableStateOf(false) }
    var selectedSession by remember { mutableStateOf<ActiveSessionInfo?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    var showAddLink by remember { mutableStateOf(false) }
    var ttlDialog by remember { mutableStateOf(false) }
    val ttlDays by settings.sessionTtlDays.collectAsState()
    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃）。
    val glass = rememberSettingsGlass(settings)

    fun reload() {
        scope.launch { sessions = repository?.loadActiveSessions() }
    }

    LaunchedEffect(repository) { reload() }

    BackHandler(enabled = showScanner) { showScanner = false }

    if (showScanner && repository != null) {
        QrScannerScreen(
            settings = settings,
            onResult = { link ->
                showScanner = false
                scope.launch {
                    val error = repository.confirmQrCodeLogin(link)
                    if (error == null) {
                        Toast.makeText(context, "设备已关联", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "关联失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onBack = { showScanner = false },
        )
        return
    }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "设备", onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        // —— 扫码 / 添加设备 ——
        SettingsGroup(title = "关联新设备") {
            SettingsRow(
                title = "扫码连桌面版/网页版",
                subtitle = "扫桌面版或网页版 Telegram 里的二维码",
                onClick = { showScanner = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "添加设备",
                subtitle = "手动粘贴 tg://login 链接（扫码不方便时用）",
                onClick = { showAddLink = true },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        when (val list = sessions) {
            null -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            else -> {
                val current = list.firstOrNull { it.isCurrent }
                val others = list.filter { !it.isCurrent }
                // —— 此设备 ——
                if (current != null) {
                    SettingsGroup(title = "此设备") {
                        DeviceRow(
                            session = current,
                            terminating = false,
                            onTerminate = {},
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "当前设备在线。应用版本：${current.applicationVersion.ifBlank { "未知" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                // —— 注销其他 ——
                if (others.isNotEmpty()) {
                    Button(
                        onClick = {
                            terminatingAll = true
                            scope.launch {
                                val ok = repository.terminateAllOtherSessions()
                                terminatingAll = false
                                if (ok) {
                                    Toast.makeText(
                                        context, "其他会话已全部终止", Toast.LENGTH_SHORT,
                                    ).show()
                                    reload()
                                } else {
                                    Toast.makeText(context, "终止失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !terminatingAll,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (terminatingAll) "正在终止…" else "注销所有其它设备上的会话",
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
                // —— 活跃会话 ——
                if (others.isNotEmpty()) {
                    SettingsGroup(title = "活跃会话") {
                        others.forEachIndexed { index, session ->
                            DeviceRow(
                                session = session,
                                terminating = terminatingId == session.id,
                                onTerminate = { selectedSession = session },
                            )
                            if (index < others.size - 1) SettingsDivider()
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                } else if (current != null) {
                    Text(
                        text = "没有其他活跃会话。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Text(
                        text = "暂无已登录设备",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
        }
        // —— 自动终止旧会话 ——
        SettingsGroup(title = "自动终止旧会话") {
            SettingsRow(
                title = "如果我不上线",
                subtitle = when (ttlDays) {
                    30 -> "1 个月后自动终止旧会话"
                    90 -> "3 个月后自动终止旧会话"
                    180 -> "6 个月后自动终止旧会话"
                    365 -> "1 年后自动终止旧会话"
                    else -> "$ttlDays 天后自动终止旧会话"
                } + "（上次设置值）",
                onClick = { ttlDialog = true },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    // —— 会话详情 / 终止 ——
    val selected = selectedSession
    if (selected != null && repository != null) {
        AlertDialog(
            onDismissRequest = { selectedSession = null },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(selected.deviceModel.ifBlank { selected.applicationName }) },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                Column {
                    Text(
                        text = "应用：${selected.applicationName} ${selected.applicationVersion}\n" +
                            "平台：${selected.platform}\n" +
                            "IP：${selected.ipAddress.ifBlank { "未知" }}\n" +
                            "地点：${selected.location.ifBlank { "未知" }}\n" +
                            "登录时间：${formatSessionDate(selected.logInDate)}\n" +
                            "最后活跃：${formatSessionDate(selected.lastActiveDate)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = selected.id
                        selectedSession = null
                        terminatingId = id
                        scope.launch {
                            val ok = repository.terminateSession(id)
                            terminatingId = null
                            if (ok) {
                                Toast.makeText(context, "已终止该会话", Toast.LENGTH_SHORT).show()
                                reload()
                            } else {
                                Toast.makeText(context, "终止失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) {
                    Text("终止此会话")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedSession = null }) { Text("关闭") }
            },
        )
    }

    // —— 手动粘贴登录链接 ——
    if (showAddLink && repository != null) {
        AddDeviceLinkDialog(
            repository = repository,
            onDismiss = { showAddLink = false },
            onDone = {
                showAddLink = false
                reload()
            },
        )
    }

    // —— 自动终止旧会话选项 ——
    if (ttlDialog && repository != null) {
        AlertDialog(
            onDismissRequest = { ttlDialog = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("自动终止旧会话") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                SettingsGroup(title = "如果我不上线") {
                    for ((days, label) in listOf(
                        30 to "1 个月",
                        90 to "3 个月",
                        180 to "6 个月",
                        365 to "1 年",
                    )) {
                        SettingsRow(
                            title = label,
                            onClick = {
                                scope.launch {
                                    if (repository.setInactiveSessionTtl(days)) {
                                        settings.setSessionTtlDays(days)
                                        ttlDialog = false
                                        Toast.makeText(context, "已设置：$label", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            trailing = {
                                RadioButton(
                                    selected = ttlDays == days,
                                    onClick = {
                                        scope.launch {
                                            if (repository.setInactiveSessionTtl(days)) {
                                                settings.setSessionTtlDays(days)
                                                ttlDialog = false
                                            }
                                        }
                                    },
                                )
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { ttlDialog = false }) { Text("取消") }
            },
        )
    }
    }
}

/** 手动粘贴 tg://login 链接关联设备（扫码不方便时的保底）。 */
@Composable
private fun AddDeviceLinkDialog(
    repository: ChatRepository,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("添加设备") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            Column {
                Text(
                    text = "桌面版 / 网页版 Telegram → 设置 → 设备 → 关联桌面设备，" +
                        "把显示的登录链接粘贴到这里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it; error = "" },
                    label = { Text("登录链接（tg://login?…）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busy) return@Button
                    val trimmed = link.trim()
                    if (!trimmed.startsWith("tg://login") && !trimmed.startsWith("https://t.me/login")) {
                        error = "链接不对，应以 tg://login 开头"
                        return@Button
                    }
                    busy = true
                    scope.launch {
                        val err = repository.confirmQrCodeLogin(trimmed)
                        busy = false
                        if (err == null) {
                            Toast.makeText(context, "设备已关联", Toast.LENGTH_SHORT).show()
                            onDone()
                        } else {
                            error = "关联失败：$err"
                        }
                    }
                },
            ) {
                Text("关联")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun DeviceRow(
    session: ActiveSessionInfo,
    terminating: Boolean,
    onTerminate: () -> Unit,
) {
    val title = session.deviceModel.ifBlank { session.applicationName }
    val subtitle = buildString {
        append(session.applicationName)
        if (session.applicationName.isNotBlank()) append(" ")
        append(session.platform)
    }.trim()
    val locationLine = listOf(session.location, session.ipAddress)
        .filter { it.isNotBlank() }.joinToString(" · ")
    SettingsRow(
        title = title,
        subtitle = listOf(
            subtitle,
            locationLine,
            "最后活跃：${formatSessionDate(session.lastActiveDate)}",
        ).filter { it.isNotBlank() }.joinToString("\n"),
        onClick = if (session.isCurrent) null else onTerminate,
        trailing = {
            if (session.isCurrent) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = "当前设备",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            } else {
                TextButton(onClick = onTerminate, enabled = !terminating) {
                    Text(
                        text = if (terminating) "终止中…" else "终止",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

/** 会话最后活跃时间：今天/昨天显示“今天 HH:mm”，否则 yyyy-MM-dd HH:mm。 */
private fun formatSessionDate(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    val date = Date(epochSeconds * 1000)
    val cal = Calendar.getInstance().apply { time = date }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val day = when {
        isSameDay(cal, today) -> "今天"
        isSameDay(cal, yesterday) -> "昨天"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)
    }
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    return "$day $time"
}
