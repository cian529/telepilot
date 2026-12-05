package com.chan.telepilot.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.PasswordStateInfo
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch

/**
 * 两步验证页（0.2.7，设置 → 隐私与安全 → 两步验证，真功能）。
 * - GetPasswordState 看当前是否已设密码、有无恢复邮箱；
 * - 设密码 / 改密码 / 取消密码都走 SetPassword（1.8.71 没有 RemovePassword，
 *   取消 = SetPassword 时新密码传空串，TDLib 文档语义）；
 * - 恢复邮箱走 SetRecoveryEmailAddress，邮箱未验证时 TDLib 回 EMAIL_UNCONFIRMED，
 *   页面弹验证码输入框，CheckRecoveryEmailAddressCode 确认后生效；
 * - 密码只存在内存变量里，不写 SharedPreferences、不记日志。
 */
@Composable
fun TwoStepVerificationPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<PasswordStateInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    // 表单态（切页不保留，回来重新加载状态）。
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var emailPassword by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var showSetForm by remember { mutableStateOf(false) }
    var showChangeForm by remember { mutableStateOf(false) }
    var showRemoveForm by remember { mutableStateOf(false) }
    var showEmailForm by remember { mutableStateOf(false) }
    var showCodeForm by remember { mutableStateOf(false) }
    var showBoundEmail by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            loading = true
            error = ""
            state = repository?.loadPasswordState()
            loading = false
        }
    }

    LaunchedEffect(repository) { reload() }

    fun fail(message: String?) {
        error = message ?: "操作失败"
        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
    }

    // 0.2.61：玻璃壳用的状态（分组卡片自动变玻璃）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "两步验证", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        if (loading) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SettingsSubPageScaffold
        }
        val current = state
        if (current == null) {
            Text(
                text = "读取状态失败，请返回重试。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            return@SettingsSubPageScaffold
        }

        SettingsGroup(title = "当前状态") {
            SettingsRow(
                title = if (current.hasPassword) "已设置两步验证密码" else "未设置两步验证密码",
                subtitle = when {
                    current.hasPassword && current.hint.isNotEmpty() -> "提示：${current.hint}"
                    current.hasPassword -> "已设置，忘记密码可用恢复邮箱找回"
                    else -> "设置后，登录新设备时除验证码外还要输入这个密码"
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "恢复邮箱",
                subtitle = when {
                    current.recoveryEmailPending -> "正在等邮箱验证码确认"
                    current.hasRecoveryEmail -> "已绑定（查看需输入当前密码）"
                    else -> "未绑定，忘记密码将无法找回"
                },
            )
            if (showBoundEmail.isNotEmpty()) {
                SettingsDivider()
                SettingsRow(title = "已绑定邮箱", subtitle = showBoundEmail)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))

        if (!current.hasPassword) {
            if (!showSetForm) {
                Button(
                    onClick = { showSetForm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("设置两步验证密码") }
            } else {
                SettingsGroup(title = "设置密码") {
                    PasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = "新密码",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = "确认新密码",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = { Text("密码提示（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("恢复邮箱（可选，忘记密码时用）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (newPassword.isEmpty()) {
                                fail("新密码不能为空")
                                return@Button
                            }
                            if (newPassword != confirmPassword) {
                                fail("两次输入的密码不一致")
                                return@Button
                            }
                            busy = true
                            scope.launch {
                                val err = repository.setPassword("", newPassword, hint)
                                if (err != null) {
                                    busy = false
                                    fail(err)
                                    return@launch
                                }
                                if (email.isNotBlank()) {
                                    val emailErr = repository.setRecoveryEmail(newPassword, email)
                                    if (emailErr == "code_sent") {
                                        showCodeForm = true
                                        showSetForm = false
                                        busy = false
                                        Toast.makeText(
                                            context,
                                            "验证码已发到邮箱，请输入验证码完成绑定",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        reload()
                                        return@launch
                                    } else if (emailErr != null) {
                                        busy = false
                                        fail(emailErr)
                                        reload()
                                        return@launch
                                    }
                                }
                                busy = false
                                showSetForm = false
                                newPassword = ""
                                confirmPassword = ""
                                hint = ""
                                email = ""
                                Toast.makeText(context, "两步验证已设置", Toast.LENGTH_SHORT).show()
                                reload()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "设置中…" else "完成设置") }
                }
            }
        } else {
            // 已设密码：改密码 / 取消密码 / 恢复邮箱。
            if (!showChangeForm && !showRemoveForm) {
                Button(
                    onClick = { showChangeForm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("更改密码") }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { showRemoveForm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("取消两步验证") }
            }
            if (showChangeForm) {
                Spacer(modifier = Modifier.height(12.dp))
                SettingsGroup(title = "更改密码") {
                    PasswordField(
                        value = oldPassword,
                        onValueChange = { oldPassword = it },
                        label = "当前密码",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PasswordField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = "新密码",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PasswordField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = "确认新密码",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = { Text("密码提示（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (newPassword.isEmpty()) {
                                fail("新密码不能为空")
                                return@Button
                            }
                            if (newPassword != confirmPassword) {
                                fail("两次输入的密码不一致")
                                return@Button
                            }
                            busy = true
                            scope.launch {
                                val err = repository.setPassword(oldPassword, newPassword, hint)
                                busy = false
                                if (err != null) {
                                    fail(err)
                                    return@launch
                                }
                                showChangeForm = false
                                oldPassword = ""
                                newPassword = ""
                                confirmPassword = ""
                                hint = ""
                                Toast.makeText(context, "密码已更改", Toast.LENGTH_SHORT).show()
                                reload()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "更改中…" else "确认更改") }
                }
            }
            if (showRemoveForm) {
                Spacer(modifier = Modifier.height(12.dp))
                SettingsGroup(title = "取消两步验证") {
                    Text(
                        text = "取消后登录新设备只需验证码。请输入当前密码确认。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    PasswordField(
                        value = oldPassword,
                        onValueChange = { oldPassword = it },
                        label = "当前密码",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            busy = true
                            scope.launch {
                                val err = repository.setPassword(oldPassword, "", "")
                                busy = false
                                if (err != null) {
                                    fail(err)
                                    return@launch
                                }
                                showRemoveForm = false
                                oldPassword = ""
                                Toast.makeText(context, "两步验证已取消", Toast.LENGTH_SHORT).show()
                                reload()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "取消中…" else "确认取消") }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "恢复邮箱") {
                if (!showEmailForm) {
                    SettingsRow(
                        title = "设置 / 更改恢复邮箱",
                        subtitle = "忘记密码时用邮箱找回",
                        onClick = { showEmailForm = true },
                    )
                    if (current.hasRecoveryEmail) {
                        SettingsDivider()
                        SettingsRow(
                            title = "查看已绑定邮箱",
                            subtitle = "需输入当前密码",
                            onClick = {
                                showEmailForm = true
                            },
                        )
                    }
                } else {
                    PasswordField(
                        value = emailPassword,
                        onValueChange = { emailPassword = it },
                        label = "当前密码",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("恢复邮箱") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            busy = true
                            scope.launch {
                                if (email.isBlank()) {
                                    // 只查看已绑定邮箱。
                                    val bound = repository.loadRecoveryEmail(emailPassword)
                                    busy = false
                                    if (bound != null) {
                                        showBoundEmail = bound
                                        showEmailForm = false
                                        emailPassword = ""
                                    } else {
                                        fail("密码不正确或读取失败")
                                    }
                                    return@launch
                                }
                                val err = repository.setRecoveryEmail(emailPassword, email)
                                busy = false
                                if (err == "code_sent") {
                                    showCodeForm = true
                                    showEmailForm = false
                                    emailPassword = ""
                                    email = ""
                                    Toast.makeText(
                                        context,
                                        "验证码已发到邮箱，请输入验证码完成绑定",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    reload()
                                } else if (err != null) {
                                    fail(err)
                                } else {
                                    showEmailForm = false
                                    emailPassword = ""
                                    email = ""
                                    Toast.makeText(context, "恢复邮箱已设置", Toast.LENGTH_SHORT).show()
                                    reload()
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "提交中…" else "提交") }
                }
            }
        }

        if (showCodeForm) {
            Spacer(modifier = Modifier.height(24.dp))
            SettingsGroup(title = "邮箱验证码") {
                Text(
                    text = "验证码已发到恢复邮箱，请输入完成绑定。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("验证码") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            val err = repository.confirmRecoveryEmailCode(code)
                            busy = false
                            if (err != null) {
                                fail(err)
                                return@launch
                            }
                            showCodeForm = false
                            code = ""
                            Toast.makeText(context, "恢复邮箱已验证", Toast.LENGTH_SHORT).show()
                            reload()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "验证中…" else "确认验证码") }
            }
        }

        if (error.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}
