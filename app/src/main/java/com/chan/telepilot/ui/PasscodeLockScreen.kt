package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.SettingsStore
import kotlinx.coroutines.delay

/**
 * 锁定码（0.2.8，本机 PIN 锁）。
 * - 锁屏：4 位数字密码，输满自动校验；5 次输错锁 30 秒。
 * - 设置/改码：有旧码先验旧码，再输两遍新码（4 位数字）。
 * 码只存 SHA-256（SettingsStore），没有恢复途径——忘码只能清应用数据，
 * 设置时明确告诉用户。
 */
@Composable
fun PasscodeLockScreen(
    settings: SettingsStore,
    onUnlocked: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var failCount by remember { mutableStateOf(0) }
    var lockUntilMs by remember { mutableStateOf(0L) }
    var lockRemainingSec by remember { mutableStateOf(0) }

    LaunchedEffect(lockUntilMs) {
        while (lockUntilMs > System.currentTimeMillis()) {
            lockRemainingSec = ((lockUntilMs - System.currentTimeMillis()) / 1000).toInt() + 1
            delay(1000)
        }
        lockRemainingSec = 0
    }
    val locked = lockRemainingSec > 0

    fun onDigit(digit: String) {
        if (locked || pin.length >= 4) return
        val next = pin + digit
        pin = next
        error = ""
        if (next.length == 4) {
            if (settings.verifyPasscode(next)) {
                onUnlocked()
            } else {
                pin = ""
                error = "锁定码错误"
                failCount++
                if (failCount >= 5) {
                    failCount = 0
                    lockUntilMs = System.currentTimeMillis() + 30_000
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "输入锁定码",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "输入 4 位锁定码以解锁 CianGram",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (i in 0 until 4) {
                Box(
                    modifier = Modifier.size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (i < pin.length) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (error.isNotEmpty()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        } else if (locked) {
            Text(
                text = "输错太多次，请 ${lockRemainingSec} 秒后再试",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.height(32.dp))
        PinPad(
            enabled = !locked,
            onDigit = ::onDigit,
            onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
        )
    }
}

/** 数字键盘：1~9 / 空 / 0 / 删除。 */
@Composable
private fun PinPad(
    enabled: Boolean,
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val keys = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("", "0", "⌫"),
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (row in keys) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                for (key in row) {
                    Box(
                        modifier = Modifier.size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(enabled = enabled && key.isNotEmpty()) {
                                if (key == "⌫") onDelete() else onDigit(key)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/** 设置/改锁定码弹窗：有旧码先验旧码，再输两遍新码。 */
@Composable
fun PasscodeSetupDialog(
    settings: SettingsStore,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    // 0 = 验旧码，1 = 输新码，2 = 再输一遍确认。
    var step by remember { mutableStateOf(if (settings.hasPasscode()) 0 else 1) }
    var pin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    fun onDigit(digit: String) {
        if (pin.length >= 4) return
        val next = pin + digit
        pin = next
        error = ""
        if (next.length < 4) return
        when (step) {
            0 -> {
                if (settings.verifyPasscode(next)) {
                    pin = ""
                    step = 1
                } else {
                    pin = ""
                    error = "旧锁定码错误"
                }
            }
            1 -> {
                first = next
                pin = ""
                step = 2
            }
            else -> {
                if (next == first) {
                    settings.setPasscode(next)
                    onDone()
                } else {
                    pin = ""
                    first = ""
                    step = 1
                    error = "两次输入不一致，重新输入"
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (step) {
                    0 -> "输入旧锁定码"
                    1 -> "设置锁定码"
                    else -> "再输入一次确认"
                },
            )
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (i in 0 until 4) {
                        Box(
                            modifier = Modifier.size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i < pin.length) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (error.isNotEmpty()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (step == 1) {
                    Text(
                        text = "4 位数字。忘码无法恢复，只能清除应用数据，\n请记好。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                PinPad(
                    enabled = true,
                    onDigit = ::onDigit,
                    onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 关闭锁定码的确认弹窗（忘码无法恢复，关了就没锁了）。 */
@Composable
fun PasscodeRemoveDialog(
    settings: SettingsStore,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("关闭锁定码？") },
        text = { Text("关闭后打开 CianGram 不再需要输入锁定码。") },
        confirmButton = {
            Button(onClick = {
                settings.clearPasscode()
                onDone()
            }) {
                Text("关闭锁定码")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
