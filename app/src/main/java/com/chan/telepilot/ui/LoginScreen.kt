package com.chan.telepilot.ui

import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.appBackground
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 登录三屏：手机号 → 验证码 → 两步验证密码。
 * 直接调当前 activeClient() 的对应发送函数；发送中显示加载，失败显示错误文案
 * （错误来自 client.authState 里的 AuthState.Error）。
 * 导航由 MainActivity 按 authState 决定，这里只负责发请求与展示。
 */

// 0.2.61：登录三屏共用的玻璃开关。settings 由调用方（MainActivity）传下来，
// 没传时玻璃全关、登录页与原来一模一样（输入框/按钮/流程一个都不动）。
private data class LoginGlassState(
    val liquidGlass: Boolean,
    val powerSaver: Boolean,
    val isDark: Boolean,
    val hazeState: HazeState,
)

@Composable
private fun rememberLoginGlassState(settings: SettingsStore?): LoginGlassState {
    // 0.2.62：兜底 flow 必须无条件 remember——0.2.61 的条件调用 hooks，
    // settings 一旦在 null / 非 null 之间翻一次，Compose 槽位就错位闪退。
    val fallbackLiquidGlass = remember { MutableStateFlow(false) }
    val fallbackPowerSaver = remember { MutableStateFlow(false) }
    val liquidGlass by (settings?.liquidGlassEnabled ?: fallbackLiquidGlass)
        .collectAsState()
    val powerSaver by (settings?.powerSaver ?: fallbackPowerSaver)
        .collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hazeState = remember { HazeState() }
    return LoginGlassState(liquidGlass, powerSaver, isDark, hazeState)
}

/** 玻璃输入框的描边色：开着时描边透明（玻璃胶囊自己带高光边）、关着时默认描边。 */
@Composable
private fun loginFieldColors(liquidGlass: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = if (liquidGlass) Color.Transparent
    else MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = if (liquidGlass) Color.Transparent
    else MaterialTheme.colorScheme.outline,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
)

/** 玻璃输入框：开着时包 LiquidGlassBox 胶囊、描边透明；关着时只剩普通输入框。 */
@Composable
private fun LoginGlassField(
    glass: LoginGlassState,
    content: @Composable () -> Unit,
) {
    LiquidGlassBox(
        hazeState = glass.hazeState,
        enabled = glass.liquidGlass,
        blurEnabled = !glass.powerSaver,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        content()
    }
}

/** 手机号屏：国家/地区选择 + 手机号输入 + 发送。发完调 onPhoneSent（清掉返回覆盖）。
 * 0.2.18：区号不再是 +86/+1 两个固定 chip，改成国家行点开完整国家列表
 * （可搜索，带国旗+名称+区号，248 个国家，登录页与添加账号共用同一屏）；
 * 默认国家按 SIM 卡国家 → 系统地区取，取不到回落 +86 中国。
 * onCancel：有已登录账号可回时才传（点它回旧账号并删掉这个没登上的空账号）；
 * onSwitchAccounts：有其他账号时才传（点它打开账号列表任选）。 */
@Composable
fun LoginPhoneScreen(
    client: TdLibClient,
    onPhoneSent: () -> Unit,
    onCancel: (() -> Unit)? = null,
    onSwitchAccounts: (() -> Unit)? = null,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；没传时全关。
    settings: SettingsStore? = null,
) {
    val context = LocalContext.current
    val glass = rememberLoginGlassState(settings)
    var country by remember { mutableStateOf(defaultCountry(context)) }
    var showCountryPicker by remember { mutableStateOf(false) }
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
        onCancel = onCancel,
        onSwitchAccounts = onSwitchAccounts,
        glass = glass,
    ) {
        Text(
            text = "国家/地区",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        // 0.2.61：国家行变玻璃胶囊（开着时包 LiquidGlassBox、描边去掉；
        // 关着时描边与原来一样）。
        LiquidGlassBox(
            hazeState = glass.hazeState,
            enabled = glass.liquidGlass,
            blurEnabled = !glass.powerSaver,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (glass.liquidGlass) Modifier
                        else Modifier.border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(4.dp),
                        ),
                    )
                    .clickable { showCountryPicker = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = flagEmoji(country.iso),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.size(12.dp))
                Text(
                    text = country.displayName(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = country.dialCode,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.size(8.dp))
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "选择国家/地区",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // 0.2.61：手机号输入框变玻璃胶囊（开着时包 LoginGlassField、描边透明；
        // 关着时只剩普通 OutlinedTextField，输入逻辑一个字不动）。
        LoginGlassField(glass = glass) {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("手机号") },
                placeholder = { Text(if (country.dialCode == "+86") "13800000000" else "4155550000") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                colors = loginFieldColors(glass.liquidGlass),
            )
        }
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
                    country.dialCode + digits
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
        Spacer(modifier = Modifier.height(8.dp))
        // 0.2.72：邮箱登录不是手机号之外的平行入口——TDLib 只有在服务器
        // 要求验证登录邮箱时才进等邮箱态（输完手机号后由服务器决定），
        // 所以这里只留一句说明，不做点不动的假入口。
        Text(
            text = "已设置登录邮箱的账号，发送验证码后可能需要先验证邮箱",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showCountryPicker) {
        CountryPickerDialog(
            current = country,
            onPick = {
                country = it
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false },
            // 0.2.61：国家选择弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            liquidGlass = glass.liquidGlass,
            isDark = glass.isDark,
        )
    }
}

/** 国家选择器：全屏对话框，顶部搜索框 + 国家列表（国旗 + 名称 + 区号）。 */
@Composable
private fun CountryPickerDialog(
    current: CountryInfo,
    onPick: (CountryInfo) -> Unit,
    onDismiss: () -> Unit,
    // 0.2.61：玻璃开关 + 深浅（LoginPhoneScreen 传下来；默认关）。
    liquidGlass: Boolean = false,
    isDark: Boolean = true,
) {
    var query by remember { mutableStateOf("") }
    val isZh = Locale.getDefault().language == "zh"
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        val sorted = ALL_COUNTRIES.sortedBy { if (isZh) it.nameZh else it.nameEn }
        if (q.isEmpty()) {
            sorted
        } else {
            sorted.filter { c ->
                c.nameZh.contains(q, ignoreCase = true) ||
                    c.nameEn.contains(q, ignoreCase = true) ||
                    c.dialCode.contains(q) ||
                    c.iso.equals(q, ignoreCase = true)
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        if (liquidGlass) DialogBlurBehindEffect()
        // 对话框内没有滚动内容，搜索框的玻璃只走 fallbackTint 半透明底。
        val dialogHazeState = remember { HazeState() }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (liquidGlass) glassDialogContainerColor(isDark)
            else MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .padding(16.dp),
            ) {
                Text(
                    text = "选择国家/地区",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(12.dp))
                // 0.2.61：搜索框变玻璃胶囊（开着时包 LiquidGlassBox、描边透明；
                // 关着时只剩普通 OutlinedTextField）。
                LiquidGlassBox(
                    hazeState = dialogHazeState,
                    enabled = liquidGlass,
                    blurEnabled = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("搜索") },
                        placeholder = { Text("国家名或区号，如 中国 / +86") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜索",
                            )
                        },
                        colors = loginFieldColors(liquidGlass),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(filtered, key = { it.iso }) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(c) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = flagEmoji(c.iso),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.size(12.dp))
                            Text(
                                text = c.displayName(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = c.dialCode,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (c.iso == current.iso) {
                                Spacer(modifier = Modifier.size(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "当前选择",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 默认国家：SIM 卡国家 → 系统地区 → 中国（+86）。simCountryIso 不需要权限。 */
private fun defaultCountry(context: Context): CountryInfo {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val simIso = tm?.simCountryIso?.takeIf { it.isNotBlank() }
    return countryByIso(simIso)
        ?: countryByIso(Locale.getDefault().country)
        ?: countryByIso("CN")
        ?: ALL_COUNTRIES.first()
}

/** 展示用名称：系统中文就用中文名，否则英文名。 */
private fun CountryInfo.displayName(): String =
    if (Locale.getDefault().language == "zh") nameZh else nameEn

/** 验证码屏：Telegram 登录验证码是 5 位数字（个别情况 6 位）。 */
@Composable
fun LoginCodeScreen(
    client: TdLibClient,
    onBack: () -> Unit,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；没传时全关。
    settings: SettingsStore? = null,
) {
    val glass = rememberLoginGlassState(settings)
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
        glass = glass,
    ) {
        // 0.2.61：验证码输入框变玻璃胶囊（开着时包 LoginGlassField、描边透明；
        // 关着时只剩普通 OutlinedTextField，输入校验一个字不动）。
        LoginGlassField(glass = glass) {
            OutlinedTextField(
                value = code,
                onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("验证码") },
                placeholder = { Text("12345") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = loginFieldColors(glass.liquidGlass),
            )
        }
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

/** 邮箱地址屏（0.2.72）：服务器要求验证登录邮箱时才出现——输完手机号后
 * 由服务器决定进这个态，客户端不能主动从手机号屏跳过来。
 * 发完调 onEmailSent（清掉返回覆盖），验证码发到该邮箱后进邮箱验证码屏。
 * onBack：回手机号屏（这时 authState 仍是等邮箱态，返回只是改主意；
 * 想继续登录时在手机号屏重发验证码，服务器会再次要求验证邮箱）。 */
@Composable
fun LoginEmailScreen(
    client: TdLibClient,
    onEmailSent: () -> Unit,
    onBack: () -> Unit,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；没传时全关。
    settings: SettingsStore? = null,
) {
    val glass = rememberLoginGlassState(settings)
    var email by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authState by client.authState.collectAsState()
    val errorText = (authState as? AuthState.Error)?.message ?: localError

    LaunchedEffect(authState) {
        when (authState) {
            is AuthState.WaitEmailCode,
            is AuthState.WaitCode,
            is AuthState.WaitPassword,
            is AuthState.Ready,
            is AuthState.Error -> sending = false
            else -> {}
        }
    }

    LoginScaffold(
        title = "验证登录邮箱",
        subtitle = "该账号设置了登录邮箱，请输入邮箱地址，Telegram 会把验证码发到这个邮箱",
        glass = glass,
    ) {
        LoginGlassField(glass = glass) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("邮箱地址") },
                placeholder = { Text("name@example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = loginFieldColors(glass.liquidGlass),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                val addr = email.trim()
                val at = addr.indexOf('@')
                if (at <= 0 || addr.indexOf('.', at) <= at + 1 || addr.endsWith(".")) {
                    localError = "请输入正确的邮箱地址"
                    return@Button
                }
                localError = null
                sending = true
                client.sendEmailAddress(addr)
                onEmailSent()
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
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onBack) {
            Text("返回改手机号")
        }
    }
}

/** 邮箱验证码屏（0.2.72）：验证码发到登录邮箱后出现。邮箱验证码不一定
 * 全是数字（可能含字母），所以不限制只能输数字，只按服务端给的长度截断；
 * 长度未知时默认 6。验证通过后继续走手机号验证码 / 两步验证 / 直接登录。 */
@Composable
fun LoginEmailCodeScreen(
    client: TdLibClient,
    onBack: () -> Unit,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；没传时全关。
    settings: SettingsStore? = null,
) {
    val glass = rememberLoginGlassState(settings)
    var code by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authState by client.authState.collectAsState()
    val errorText = (authState as? AuthState.Error)?.message ?: localError
    val waitEmailCode = authState as? AuthState.WaitEmailCode
    // 输错重发后 authState 会短暂变 Error，长度与脱敏邮箱靠客户端自己留住
    // （TdLibClientImpl 的 lastWaitEmailCode）；这里读不到时回落默认 6 位。
    val codeLength = waitEmailCode?.codeLength?.takeIf { it > 0 } ?: 6
    val emailPattern = waitEmailCode?.emailPattern ?: ""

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
        title = "输入邮箱验证码",
        subtitle = if (emailPattern.isNotBlank()) {
            "验证码已发送到 $emailPattern"
        } else {
            "验证码已发送到你的登录邮箱"
        },
        glass = glass,
    ) {
        LoginGlassField(glass = glass) {
            OutlinedTextField(
                value = code,
                onValueChange = { if (it.length <= codeLength) code = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("邮箱验证码") },
                placeholder = { Text("123456") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                colors = loginFieldColors(glass.liquidGlass),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = {
                if (code.length < 4) {
                    localError = "请输入邮箱验证码"
                    return@Button
                }
                localError = null
                sending = true
                client.sendEmailCode(code)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !sending && code.length >= 4,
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
            Text("返回改邮箱")
        }
    }
}

/** 两步验证密码屏。 */
@Composable
fun LoginPasswordScreen(
    client: TdLibClient,
    onBack: () -> Unit,
    // 0.2.61：玻璃开关由调用方（MainActivity）把 SettingsStore 传下来；没传时全关。
    settings: SettingsStore? = null,
) {
    val glass = rememberLoginGlassState(settings)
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
        glass = glass,
    ) {
        // 0.2.61：密码输入框变玻璃胶囊（开着时包 LoginGlassField、描边透明；
        // 关着时只剩普通 OutlinedTextField，密码遮罩与输入逻辑不动）。
        LoginGlassField(glass = glass) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("两步验证密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = loginFieldColors(glass.liquidGlass),
            )
        }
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
    onCancel: (() -> Unit)? = null,
    onSwitchAccounts: (() -> Unit)? = null,
    // 0.2.61：玻璃状态（三个登录屏传下来）；顶栏操作行变玻璃胶囊。
    glass: LoginGlassState,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        // 0.2.18：登录页顶栏操作——有可回的账号时才出现返回键（回旧账号），
        // 有其他账号时才出现“切换账号”（打开账号列表任选）；首登时两者
        // 都没有，系统返回直接退出应用（不再是无路可走的死页）。
        // 0.2.61：开玻璃时操作行变通栏胶囊（56dp 高、28dp 圆角；关着时
        // LiquidGlassBox 只剩普通 Box，里面的 Row 与原来一模一样）。
        if (onCancel != null || onSwitchAccounts != null) {
            LiquidGlassBox(
                hazeState = glass.hazeState,
                enabled = glass.liquidGlass,
                blurEnabled = !glass.powerSaver,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
                    .then(
                        if (glass.liquidGlass) Modifier.padding(vertical = 8.dp)
                        else Modifier,
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .then(
                            if (glass.liquidGlass) Modifier.height(56.dp).padding(horizontal = 8.dp)
                            else Modifier,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onCancel != null) {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (onSwitchAccounts != null) {
                        TextButton(onClick = onSwitchAccounts) {
                            Text("切换账号")
                        }
                    }
                }
            }
        }
        Text(
            text = "CianGram",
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
