package com.chan.telepilot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger

/**
 * 诊断日志页（0.2.15）：最近一次闪退（时间 + 异常行）与最近 60 行诊断记录
 * （隐私读写会记原始规则行）。可复制、可分享、可清除。
 * 下次再闪退或隐私设置又不对，用户把这页分享过来，堆栈/规则直接说明原因。
 */
@Composable
fun DiagnosticsPage(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    var tick by remember { mutableStateOf(0) }
    val crash = remember(tick) { CrashLogger.latestCrash() }
    val lines = remember(tick) { CrashLogger.recentDiagnostics() }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "诊断日志", onBack = onBack) {
        SettingsGroup(title = "最近一次闪退") {
            if (crash == null) {
                Text(
                    text = "暂无闪退记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        text = "时间：${crash.timeText}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "异常：${crash.headline}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "诊断记录（最近 ${lines.size} 条）") {
            if (lines.isEmpty()) {
                Text(
                    text = "暂无记录。隐私设置每次读写都会记一行原始规则。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    for (line in lines) {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                        as? ClipboardManager
                    clipboard?.setPrimaryClip(
                        ClipData.newPlainText("诊断日志", CrashLogger.diagnosticsShareText()),
                    )
                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                },
            ) {
                Text("复制")
            }
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, CrashLogger.diagnosticsShareText())
                    }
                    context.startActivity(Intent.createChooser(intent, "分享诊断日志"))
                },
            ) {
                Text("分享")
            }
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = {
                    CrashLogger.clearAll()
                    tick++
                    Toast.makeText(context, "已清除", Toast.LENGTH_SHORT).show()
                },
            ) {
                Text("清除")
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "说明：闪退时 App 会自动把堆栈记在这里；隐私设置每次读写也会记一行原始规则。下次再闪退或隐私设置又不对，把这页分享给我。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}
