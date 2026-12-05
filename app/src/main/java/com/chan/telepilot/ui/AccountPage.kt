package com.chan.telepilot.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.BusinessInfoData
import com.chan.telepilot.data.ContactItem
import com.chan.telepilot.data.PersonalChatOption
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import java.io.File
import kotlinx.coroutines.launch

/**
 * 账号页（0.2.8 重写，官方结构）。
 * 顶部头像（点开菜单：设置照片 / 查看大图，0.2.22）+ 名字/电话/@用户名；名字/姓分开改；个人简介 70 字带计数；
 * 个人信息组：电话（点进去换号）、用户名、生日；
 * 个人频道（SetPersonalChat）；聊天自动化（商业功能：问候/离开消息开关、
 * 已连接机器人、可用功能列表）；添加账号（多账号列表带未读角标）；
 * 登出（LogOut + 清本地账号数据）。
 */
@Composable
fun AccountPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit,
    onLogout: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var me by remember { mutableStateOf<ContactItem?>(null) }
    var avatarFile by remember { mutableStateOf<File?>(null) }
    var bio by remember { mutableStateOf("") }
    var firstNameInput by remember { mutableStateOf("") }
    var lastNameInput by remember { mutableStateOf("") }
    var bioInput by remember { mutableStateOf("") }
    var birthdateText by remember { mutableStateOf("未设置") }
    var personalChatText by remember { mutableStateOf("未设置") }
    var savingName by remember { mutableStateOf(false) }
    var savingBio by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    var phoneDialog by remember { mutableStateOf(false) }
    var usernameDialog by remember { mutableStateOf(false) }
    var birthdateDialog by remember { mutableStateOf(false) }
    var personalChatPage by remember { mutableStateOf(false) }
    var automationPage by remember { mutableStateOf(false) }
    var logoutConfirm by remember { mutableStateOf(false) }
    var loggingOut by remember { mutableStateOf(false) }

    fun splitName(full: String): Pair<String, String> {
        val parts = full.trim().split(" ", limit = 2)
        return parts[0] to if (parts.size > 1) parts[1] else ""
    }

    fun reload() {
        scope.launch {
            val loadedMe = repository?.loadMe()
            me = loadedMe
            if (loadedMe != null) {
                bio = repository?.loadUserBio(loadedMe.userId) ?: ""
                val (first, last) = splitName(loadedMe.name)
                firstNameInput = first
                lastNameInput = last
                bioInput = bio
                if (loadedMe.avatarFileId != 0) {
                    avatarFile = repository.downloadFile(loadedMe.avatarFileId)
                }
                repository.loadBirthdate()?.let { (day, month, year) ->
                    birthdateText = if (day == 0) "未设置"
                    else if (year == 0) "${month}月${day}日（不显示年份）"
                    else "${year}年${month}月${day}日"
                }
                repository.loadPersonalChat()?.let { (chatId, title) ->
                    personalChatText = if (chatId == 0L) "未设置" else title
                }
            }
            loaded = true
        }
    }

    LaunchedEffect(repository) { reload() }

    var showAvatarMenu by remember { mutableStateOf(false) }
    var showBigAvatar by remember { mutableStateOf(false) }

    // 换头像（0.2.22，与资料页同一套共用流程）。
    val photoPicker = rememberProfilePhotoPicker(repository) { reload() }

    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃；子页早退分支各有自己的壳）。
    val glass = rememberSettingsGlass(settings)

    BackHandler(enabled = personalChatPage) { personalChatPage = false }
    BackHandler(enabled = automationPage) { automationPage = false }

    if (personalChatPage && repository != null) {
        PersonalChannelPage(repository = repository, settings = settings, onBack = {
            personalChatPage = false
            reload()
        })
        return
    }
    if (automationPage && repository != null) {
        BusinessAutomationPage(
            repository = repository,
            settings = settings,
            onBack = { automationPage = false },
        )
        return
    }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "账号", onBack = onBack) {
        if (repository == null) {
            Text(
                text = "暂不可用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        if (!loaded) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        val current = me
        if (current == null) {
            Text(
                text = "账号信息加载失败",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }

        // —— 头部：头像（点开菜单：设置照片 / 查看大图，0.2.22）+ 名字/电话/@用户名 ——
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier.clickable { showAvatarMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    AvatarImage(
                        file = avatarFile,
                        name = current.name,
                        size = 72.dp,
                    )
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
            if (showBigAvatar) {
                AvatarDialog(
                    file = avatarFile,
                    name = current.name,
                    onDismiss = { showBigAvatar = false },
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = current.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = current.phone.ifBlank { "未显示" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (current.username.isNotBlank()) {
                    Text(
                        text = "@${current.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))

        // —— 名字 / 姓 ——
        Text(
            text = "名字",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = firstNameInput,
            onValueChange = { firstNameInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("名") },
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = lastNameInput,
            onValueChange = { lastNameInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("姓（可留空）") },
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                val first = firstNameInput.trim()
                if (first.isEmpty()) {
                    Toast.makeText(context, "名字不能为空", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                savingName = true
                scope.launch {
                    val error = repository.setMyName(first, lastNameInput.trim())
                    savingName = false
                    if (error == null) {
                        Toast.makeText(context, "名字已更新", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "改名失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
            enabled = !savingName,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (savingName) "保存中…" else "保存名字")
        }

        // —— 个人简介（70 字） ——
        Spacer(modifier = Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "个人简介",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${bioInput.length}/70",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = bioInput,
            onValueChange = { if (it.length <= 70) bioInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("个人简介（最多 70 字）") },
            minLines = 2,
            maxLines = 4,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                savingBio = true
                scope.launch {
                    val error = repository.setMyBio(bioInput)
                    savingBio = false
                    if (error == null) {
                        Toast.makeText(context, "简介已更新", Toast.LENGTH_SHORT).show()
                        reload()
                    } else {
                        Toast.makeText(context, "改简介失败：$error", Toast.LENGTH_LONG).show()
                    }
                }
            },
            enabled = !savingBio,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (savingBio) "保存中…" else "保存简介")
        }

        // —— 个人信息 ——
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "个人信息") {
            SettingsRow(
                title = "电话",
                subtitle = current.phone.ifBlank { "未显示" },
                onClick = { phoneDialog = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "用户名",
                subtitle = if (current.username.isNotBlank()) "@${current.username}" else "未设置",
                onClick = { usernameDialog = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "生日",
                subtitle = birthdateText,
                onClick = { birthdateDialog = true },
            )
        }

        // —— 个人频道 / 聊天自动化 ——
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "频道与自动化") {
            SettingsRow(
                title = "个人频道",
                subtitle = personalChatText,
                onClick = { personalChatPage = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "聊天自动化",
                subtitle = "问候消息、离开消息、已连接机器人",
                onClick = { automationPage = true },
            )
        }

        // —— 多账号 / 登出 ——
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "多账号") {
            SettingsMenuRow(
                title = "添加账号",
                subtitle = "切换、添加或删除账号",
                icon = Icons.Default.Person,
                iconBackground = Color(0xFF5288C1),
                onClick = onOpenAccounts,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "登出") {
            SettingsRow(
                title = "登出当前账号",
                subtitle = "退出登录，本地数据会被清除",
                onClick = { logoutConfirm = true },
                trailing = {
                    Text(
                        text = "登出",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (phoneDialog && repository != null) {
        ChangePhoneDialog(
            repository = repository,
            currentPhone = me?.phone ?: "",
            onDismiss = { phoneDialog = false },
            onDone = {
                phoneDialog = false
                Toast.makeText(context, "手机号已更换", Toast.LENGTH_SHORT).show()
                reload()
            },
        )
    }
    if (usernameDialog && repository != null) {
        UsernameDialog(
            repository = repository,
            currentUsername = me?.username ?: "",
            onDismiss = { usernameDialog = false },
            onDone = {
                usernameDialog = false
                Toast.makeText(context, "用户名已更新", Toast.LENGTH_SHORT).show()
                reload()
            },
        )
    }
    if (birthdateDialog && repository != null) {
        BirthdateDialog(
            repository = repository,
            onDismiss = { birthdateDialog = false },
            onDone = {
                birthdateDialog = false
                Toast.makeText(context, "生日已更新", Toast.LENGTH_SHORT).show()
                reload()
            },
        )
    }
    if (logoutConfirm && repository != null) {
        AlertDialog(
            onDismissRequest = { if (!loggingOut) logoutConfirm = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("登出当前账号？") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                Text("登出后需要重新登录才能使用，本账号的本地数据会被清除。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        loggingOut = true
                        scope.launch {
                            repository.logOut()
                            loggingOut = false
                            logoutConfirm = false
                            onLogout()
                        }
                    },
                    enabled = !loggingOut,
                ) {
                    Text(if (loggingOut) "登出中…" else "登出")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!loggingOut) logoutConfirm = false },
                    enabled = !loggingOut,
                ) {
                    Text("取消")
                }
            },
        )
    }
    }
}

/** 换号弹窗：新手机号 → 发短信验证码 → 输码 → CheckPhoneNumberCode。 */
@Composable
private fun ChangePhoneDialog(
    repository: ChatRepository,
    currentPhone: String,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) } // 0 = 填新号，1 = 输验证码
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("更换手机号") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            Column {
                Text(
                    text = "当前号码：${currentPhone.ifBlank { "未显示" }}\n新号码会收到短信验证码；换号后用新号码登录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (step == 0) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it; error = "" },
                        label = { Text("新手机号（带区号，如 +1）") },
                        placeholder = { Text("+1 555 123 4567") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = "验证码已发到 $phone",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.filter { c -> c.isDigit() }; error = "" },
                        label = { Text("验证码") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
                    if (step == 0) {
                        val digits = phone.filter { it.isDigit() }
                        if (digits.length < 7) {
                            error = "手机号不对"
                            return@Button
                        }
                        busy = true
                        scope.launch {
                            // sendChangePhoneCode 返回 AuthenticationCodeInfo?：非空 = 码已发出。
                            val info = repository.sendChangePhoneCode(phone.trim())
                            busy = false
                            if (info != null) {
                                step = 1
                            } else {
                                error = "发送失败，请检查号码后重试"
                            }
                        }
                    } else {
                        if (code.isBlank()) {
                            error = "请填验证码"
                            return@Button
                        }
                        busy = true
                        scope.launch {
                            // checkChangePhoneCode 返回 Boolean：true = 换号成功。
                            val ok = repository.checkChangePhoneCode(code.trim())
                            busy = false
                            if (ok) {
                                onDone()
                            } else {
                                error = "验证码不对，请重试"
                            }
                        }
                    }
                },
            ) {
                Text(if (step == 0) "发送验证码" else "确认更换")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 改用户名弹窗（SetUsername；留空去掉用户名）。 */
@Composable
private fun UsernameDialog(
    repository: ChatRepository,
    currentUsername: String,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf(currentUsername) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("用户名") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            Column {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim().removePrefix("@"); error = "" },
                    label = { Text("用户名（不带 @，留空去掉）") },
                    placeholder = { Text("如 cian") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "用户名至少 5 个字符，只能用字母、数字和下划线；别人可用 t.me/$username 找到你。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    busy = true
                    scope.launch {
                        val err = repository.setMyUsername(username.trim())
                        busy = false
                        if (err == null) onDone()
                        else error = "改用户名失败：$err"
                    }
                },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 生日弹窗（SetBirthdate；年留空 = 不显示年份；全留空 = 清除生日）。 */
@Composable
private fun BirthdateDialog(
    repository: ChatRepository,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    val scope = rememberCoroutineScope()
    var dayText by remember { mutableStateOf("") }
    var monthText by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(repository) {
        repository.loadBirthdate()?.let { (day, month, year) ->
            if (day != 0) dayText = day.toString()
            if (month != 0) monthText = month.toString()
            if (year != 0) yearText = year.toString()
        }
        loaded = true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("生日") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            Column {
                if (!loaded) {
                    Text(text = "正在加载…", style = MaterialTheme.typography.bodyMedium)
                    return@Column
                }
                Row {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("年（可选）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = monthText,
                        onValueChange = { monthText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("月") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { dayText = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("日") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "年份留空 = 只显示月日，不显示年份；月日都留空 = 清除生日。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    val day = dayText.toIntOrNull() ?: 0
                    val month = monthText.toIntOrNull() ?: 0
                    val year = yearText.toIntOrNull() ?: 0
                    if ((day == 0) != (month == 0)) {
                        error = "月和日要一起填"
                        return@Button
                    }
                    if (day !in 0..31 || month !in 0..12 || year !in 0..2100) {
                        error = "日期不对"
                        return@Button
                    }
                    busy = true
                    scope.launch {
                        val err = repository.setBirthdate(day, month, year)
                        busy = false
                        if (err == null) onDone()
                        else error = "设置失败：$err"
                    }
                },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 个人频道页（GetUserFullInfo.personalChatId + GetSuitablePersonalChats + SetPersonalChat）。 */
@Composable
private fun PersonalChannelPage(
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var options by remember { mutableStateOf<List<PersonalChatOption>?>(null) }

    LaunchedEffect(repository) {
        current = repository.loadPersonalChat()
        options = repository.loadSuitablePersonalChats()
    }

    fun setPersonal(chatId: Long, title: String) {
        scope.launch {
            val error = repository.setPersonalChat(chatId)
            if (error == null) {
                current = chatId to title
                Toast.makeText(context, "个人频道已更新", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置失败：$error", Toast.LENGTH_LONG).show()
            }
        }
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "个人频道", onBack = onBack) {
        Text(
            text = "个人频道会显示在你的个人资料页，别人点进去就能看到你的频道。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        SettingsGroup(title = "当前") {
            SettingsRow(
                title = current?.second ?: "未设置",
                subtitle = "点下面列表切换；点“不设置”取消",
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        when (val list = options) {
            null -> Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                SettingsGroup(title = "可选频道") {
                    SettingsRow(
                        title = "不设置",
                        onClick = { setPersonal(0L, "未设置") },
                    )
                    list.forEachIndexed { index, option ->
                        SettingsDivider()
                        SettingsRow(
                            title = option.title,
                            onClick = { setPersonal(option.chatId, option.title) },
                            trailing = {
                                if (current?.first == option.chatId) {
                                    Text(
                                        text = "✓",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                        )
                        if (index < list.size - 1) {
                            // 分隔线已在行前加，这里不重复。
                        }
                    }
                    if (list.isEmpty()) {
                        SettingsDivider()
                        SettingsRow(
                            title = "没有可用的频道",
                            subtitle = "只有你创建的公开频道才能设为个人频道",
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

/**
 * 聊天自动化页（商业功能，GetBusinessFeatures + GetUserFullInfo.businessInfo）。
 * 问候/离开消息：TDLib 只能开关已有的设置（shortcutId 置 0 = 关，恢复原 id = 开），
 * 没有新建快捷回复的接口——从没设过的账号这里只能显示状态，须先在官方客户端创建。
 */
@Composable
private fun BusinessAutomationPage(
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<BusinessInfoData?>(null) }
    var features by remember { mutableStateOf<List<String>?>(null) }
    var connectedBot by remember { mutableStateOf<Triple<Long, String, Long>?>(null) }
    var loaded by remember { mutableStateOf(false) }

    fun reload() {
        scope.launch {
            info = repository.loadBusinessInfo()
            features = repository.loadBusinessFeatures()
            connectedBot = repository.loadConnectedBot()
            loaded = true
        }
    }

    LaunchedEffect(repository) { reload() }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "聊天自动化", onBack = onBack) {
        if (!loaded) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        val business = info
        SettingsGroup(title = "自动回复") {
            SettingsRow(
                title = "问候消息",
                subtitle = when {
                    business == null -> "无法读取"
                    business.greetingShortcutId > 0 -> "已开启（快捷回复 #${business.greetingShortcutId}）"
                    settings.bizGreetShortcut.value > 0 -> "已关闭（可恢复）"
                    else -> "未设置（请先在官方客户端创建快捷回复）"
                },
                trailing = {
                    Switch(
                        checked = (business?.greetingShortcutId ?: 0) > 0,
                        enabled = (business?.greetingShortcutId ?: 0) > 0 ||
                            settings.bizGreetShortcut.value > 0,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                val error = repository.setGreetingEnabled(
                                    enabled,
                                    settings.bizGreetShortcut.value,
                                )
                                if (error == null) reload()
                                else Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                            }
                        },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "离开消息",
                subtitle = when {
                    business == null -> "无法读取"
                    business.awayShortcutId > 0 -> "已开启（快捷回复 #${business.awayShortcutId}）"
                    settings.bizAwayShortcut.value > 0 -> "已关闭（可恢复）"
                    else -> "未设置（请先在官方客户端创建快捷回复）"
                },
                trailing = {
                    Switch(
                        checked = (business?.awayShortcutId ?: 0) > 0,
                        enabled = (business?.awayShortcutId ?: 0) > 0 ||
                            settings.bizAwayShortcut.value > 0,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                val error = repository.setAwayEnabled(
                                    enabled,
                                    settings.bizAwayShortcut.value,
                                )
                                if (error == null) reload()
                                else Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                            }
                        },
                    )
                },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "已连接的机器人") {
            val bot = connectedBot
            if (bot != null) {
                SettingsRow(
                    title = bot.second,
                    subtitle = "已连接 · ${formatDateShort(bot.third)}",
                )
            } else {
                SettingsRow(
                    title = "未连接机器人",
                    subtitle = "在官方客户端连接机器人后，这里会显示",
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "商业资料") {
            SettingsRow(
                title = "位置",
                subtitle = if (business?.hasLocation == true) "已设置" else "未设置",
            )
            SettingsDivider()
            SettingsRow(
                title = "营业时间",
                subtitle = if (business?.hasOpeningHours == true) "已设置" else "未设置",
            )
            SettingsDivider()
            SettingsRow(
                title = "开始页",
                subtitle = if (business?.hasStartPage == true) "已设置" else "未设置",
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        val featureList = features
        if (!featureList.isNullOrEmpty()) {
            SettingsGroup(title = "账号支持的商业功能") {
                featureList.forEachIndexed { index, feature ->
                    SettingsRow(title = feature)
                    if (index < featureList.size - 1) SettingsDivider()
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
            text = "商业功能（问候/离开消息、开始页等）是 Telegram 商业账号的功能；问候与离开消息的内容（快捷回复）须先在官方客户端创建，本 App 只能开关。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
    }
}

private fun formatDateShort(epochSeconds: Long): String {
    if (epochSeconds <= 0) return ""
    return try {
        val date = java.util.Date(epochSeconds * 1000)
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(date)
    } catch (_: Exception) {
        ""
    }
}
