package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * 设备页（0.2.2，设置 → 设备 / 隐私与安全 → 登录设备，真功能）。
 * GetActiveSessions 拉已登录会话列表（TDLib 返回顺序：当前会话在最前）：
 * 设备型号、应用名与版本、IP 与归属地、最后活跃时间；当前会话标“当前设备”，
 * 其他会话点“终止”调 TerminateSession（登出那台设备，需重新登录）；
 * 底部“终止其他所有会话”调 TerminateAllOtherSessions。
 * 终止成功/失败都 Toast，成功后重拉列表。
 */
@Composable
fun DevicesPage(
    client: TdLibClient?,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sessions by remember { mutableStateOf<List<ActiveSessionInfo>?>(null) }
    var terminatingId by remember { mutableStateOf<Long?>(null) }
    var terminatingAll by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch { sessions = repository?.loadActiveSessions() }
    }

    LaunchedEffect(repository) { reload() }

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
        when (val list = sessions) {
            null -> Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            else -> {
                if (list.isEmpty()) {
                    Text(
                        text = "暂无已登录设备",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    SettingsGroup(title = "已登录的设备") {
                        list.forEachIndexed { index, session ->
                            DeviceRow(
                                session = session,
                                terminating = terminatingId == session.id,
                                onTerminate = {
                                    terminatingId = session.id
                                    scope.launch {
                                        val ok = repository.terminateSession(session.id)
                                        terminatingId = null
                                        if (ok) {
                                            Toast.makeText(
                                                context, "已终止该会话", Toast.LENGTH_SHORT,
                                            ).show()
                                            reload()
                                        } else {
                                            Toast.makeText(
                                                context, "终止失败", Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                            )
                            if (index < list.size - 1) SettingsDivider()
                        }
                    }
                    if (list.any { !it.isCurrent }) {
                        Spacer(modifier = Modifier.height(16.dp))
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
                                        Toast.makeText(
                                            context, "终止失败", Toast.LENGTH_SHORT,
                                        ).show()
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
                                text = if (terminatingAll) "正在终止…" else "终止其他所有会话",
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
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
