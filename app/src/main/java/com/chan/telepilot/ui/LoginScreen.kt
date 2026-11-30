package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.appBackground

/**
 * 登录三屏：手机号 → 验证码 → 两步验证密码。
 * 直接调当前 activeClient() 的对应发送函数；发送中显示加载，失败显示错误文案
 * （错误来自 client.authState 里的 AuthState.Error）。
 * 导航由 MainActivity 按 authState 决定，这里只负责发请求与展示。
 */

/** 手机号屏：+86/+1 区号选择 + 手机号输入 + 发送。发完调 onPhoneSent（清掉返回覆盖）。 */
@Composable
fun LoginPhoneScreen(client: TdLibClient, onPhoneSent: () -> Unit) {
    var countryCode by remember { mutableStateOf("+86") }
    var phone by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authState by client.authState.collectAsState()
    val errorText = (authState as? AuthState.Error)?.message ?: localError

    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.WaitCode,
            is AuthState.WaitPassword,
            is AuthState.Ready,
            is AuthState.Error -> sending = false
            else -> {}
        }
    }

    LoginScaffold(
        title = "登录 Telegram",
        subtitle = "输入手机号，Telegram 会把验证码发到该号码",
    ) {
        Text(
            text = "区号",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row {
            FilterChip(
                selected = countryCode == "+86",
                onClick = { countryCode = "+86" },
                label = { Text("+86 中国") },
            )
            Spacer(modifier = Modifier.size(12.dp))
            FilterChip(
                selected = countryCode == "+1",
                onClick = { countryCode = "+1" },
                label = { Text("+1 美国/加拿大") },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("手机号") },
            placeholder = { Text(if (countryCode == "+86") "13800000000" else "4155550000") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                val digits = phone.filter { it.isDigit() }.trimStart('0')
                if (digits.isEmpty()) {
                    localError = "请输入手机号"
                    return@Button
                }
                val full = if (phone.trim().startsWith("+")) {
                    "+" + phone.trim().drop(1).filter { it.isDigit() }
                } else {
                    countryCode + digits
                }
                localError = null
                sending = true
                client.sendPhoneNumber(full)
                onPhoneSent()
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !sending,
        ) {
            if (sending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.size(8.dp))
            }
            Text(if (sending) "发送中…" else "发送验证码")
        }
        ErrorText(errorText)
    }
}

/** 验证码屏：Telegram 登录验证码是 5 位数字（个别情况 6 位）。 */
@Composable
fun LoginCodeScreen(client: TdLibClient, onBack: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authState by client.authState.collectAsState()
    val errorText = (authState as? AuthState.Error)?.message ?: localError

    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.WaitPassword,
            is AuthState.Ready,
            is AuthState.Error -> sending = false
            else -> {}
        }
    }

    LoginScaffold(
        title = "输入验证码",
        subtitle = "验证码已发送，请查看 Telegram 或短信",
    ) {
        OutlinedTextField(
            value = code,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("验证码") },
            placeholder = { Text("12345") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                if (code.length < 5) {
                    localError = "请输入 5 位验证码"
                    return@Button
                }
                localError = null
                sending = true
                client.sendCode(code)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !sending && code.length >= 5,
        ) {
            if (sending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.size(8.dp))
            }
            Text(if (sending) "验证中…" else "验证")
        }
        ErrorText(errorText)
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onBack) {
            Text("返回改手机号")
        }
    }
}

/** 两步验证密码屏。 */
@Composable
fun LoginPasswordScreen(client: TdLibClient, onBack: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authState by client.authState.collectAsState()
    val errorText = (authState as? AuthState.Error)?.message ?: localError

    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.Ready,
            is AuthState.Error -> sending = false
            else -> {}
        }
    }

    LoginScaffold(
        title = "两步验证",
        subtitle = "该账号开启了两步验证，请输入密码",
    ) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("两步验证密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                if (password.isEmpty()) {
                    localError = "请输入密码"
                    return@Button
                }
                localError = null
                sending = true
                client.sendPassword(password)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !sending && password.isNotEmpty(),
        ) {
            if (sending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.size(8.dp))
            }
            Text(if (sending) "登录中…" else "登录")
        }
        ErrorText(errorText)
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onBack) {
            Text("返回验证码")
        }
    }
}

@Composable
private fun LoginScaffold(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = "TelePilot",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        content()
    }
}

@Composable
private fun ErrorText(text: String?) {
    if (!text.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}
