package com.chan.telepilot.ui

import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 隐私与安全页（0.2.8 重写，官方紧凑样式）。
 * 一行一项、右边显示当前值（所有人 / 我的联系人 / 关闭），点一行进子页选。
 * 上面一组按官方排：两步验证（真实状态）、自动删除消息、锁定码（本机 PIN）、
 * 通行密钥（TDLib 无接口，即将推出）、邮箱登录、已屏蔽的用户（数量）、
 * 设备（数量）。
 * 值文案按用户要求：最严那档叫“关闭”，不是官方的“没人”（有意偏离，子页
 * 三选项就是 所有人 / 我的联系人 / 关闭）。
 * 根因（0.2.8 修）：UserPrivacySettingAllowFindingByPhoneNumber（通过电话
 * 号码找到我）官方文档只允许所有人/联系人两档，发 RestrictAll 服务端直接
 * 拒掉；该项不渲染“关闭”行，底下注明原因；失败 Toast 显示服务端原话。
 */
@Composable
fun PrivacyPage(
    client: TdLibClient?,
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenTwoStep: () -> Unit,
    onOpenBlocked: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it, settings) } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var passkeySoon by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PrivacySettingDef?>(null) }
    var autoDeleteOpen by remember { mutableStateOf(false) }
    var passcodeSetup by remember { mutableStateOf(false) }
    var passcodeRemove by remember { mutableStateOf(false) }
    var passcodeChoice by remember { mutableStateOf(false) }
    var emailDialog by remember { mutableStateOf(false) }
    var archiveOpen by remember { mutableStateOf(false) }

    var passwordHasPassword by remember { mutableStateOf(false) }
    var loginEmailPattern by remember { mutableStateOf("") }
    var autoDeleteSeconds by remember { mutableStateOf(-1) }
    var blockedCount by remember { mutableStateOf(-1) }
    var devicesCount by remember { mutableStateOf(-1) }
    var visibility by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // 0.2.13：子页保存后（onSaved）也重读一遍再显示——LaunchedEffect 只在首次
    // 组合跑一次，子页返回后列表还留着乐观值；refreshTick 变化就全量重读。
    var refreshTick by remember { mutableStateOf(0) }

    // 锁定码状态（设/改/关弹窗回来后刷新）。
    var passcodeState by remember { mutableStateOf(settings.hasPasscode()) }
    // 0.2.61：玻璃壳用的状态（分组卡片 + 弹窗自动变玻璃；子页早退分支各有自己的壳）。
    val glass = rememberSettingsGlass(settings)

    LaunchedEffect(repository, refreshTick) {
        if (repository == null) return@LaunchedEffect
        // 0.2.15：进页先显示缓存的上次已知值（不等网络），再后台静默刷新——
        // 用户说“进隐私不应该每次都要加载”，列表再也不先出“正在加载…”。
        val cached = repository.privacyCacheSnapshot()
        if (cached.isNotEmpty()) {
            val map = mutableMapOf<String, String>()
            for (def in PRIVACY_SETTINGS) {
                cached[def.setting()::class.simpleName]?.let { map[def.key] = it }
            }
            if (map.isNotEmpty()) visibility = map
        }
        // loadPasswordState() 可能返回 null（读不到时），只调一次、安全调用。
        val state = repository.loadPasswordState()
        passwordHasPassword = state?.hasPassword ?: false
        loginEmailPattern = state?.loginEmailAddressPattern ?: ""
        autoDeleteSeconds = repository.loadAutoDeleteDefault()
        blockedCount = repository.loadBlockedCount()
        devicesCount = repository.loadDevicesCount()
        // 后台刷新：逐项读到就逐项更新行（读失败的那项保留缓存值，不回退成“正在加载…”）。
        for (def in PRIVACY_SETTINGS) {
            val mode = repository.loadPrivacyVisibility(def.setting())
            if (mode.isNotEmpty()) visibility = visibility + (def.key to mode)
        }
    }

    BackHandler(enabled = passkeySoon) { passkeySoon = false }
    BackHandler(enabled = editing != null) { editing = null }
    BackHandler(enabled = autoDeleteOpen) { autoDeleteOpen = false }
    BackHandler(enabled = archiveOpen) { archiveOpen = false }

    if (passkeySoon) {
        ComingSoonPage(
            title = "通行密钥",
            description = "TDLib 1.8.71 没有通行密钥接口，无法实现免密登录，敬请期待后续版本。",
            onBack = { passkeySoon = false },
        )
        return
    }
    val editingDef = editing
    if (editingDef != null && repository != null) {
        PrivacySettingPage(
            def = editingDef,
            repository = repository,
            settings = settings,
            initial = visibility[editingDef.key] ?: "",
            onBack = { editing = null },
            onSaved = { mode ->
                visibility = visibility + (editingDef.key to mode)
                // 0.2.15：保存后立刻更新缓存（子页重读比对过的就是服务端真实值）。
                repository.updatePrivacyCache(editingDef.setting(), mode)
                // 0.2.13：再全量重读一次（后台静默刷新，有缓存顶着不闪“正在加载…”），
                // 列表显示的永远是服务端刚回来的值，不是乐观值。
                refreshTick++
            },
        )
        return
    }
    if (autoDeleteOpen && repository != null) {
        AutoDeletePage(
            repository = repository,
            settings = settings,
            currentSeconds = autoDeleteSeconds,
            onBack = { autoDeleteOpen = false },
            onSaved = { seconds -> autoDeleteSeconds = seconds },
        )
        return
    }
    if (archiveOpen && repository != null) {
        ArchiveSettingsPage(
            repository = repository,
            settings = settings,
            onBack = { archiveOpen = false },
        )
        return
    }

    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "隐私与安全", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        // —— 安全组 ——
        SettingsGroup(title = "安全") {
            SettingsRow(
                title = "两步验证",
                subtitle = if (passwordHasPassword) "打开" else "关闭",
                onClick = onOpenTwoStep,
            )
            SettingsDivider()
            SettingsRow(
                title = "自动删除消息",
                subtitle = autoDeleteLabel(autoDeleteSeconds),
                onClick = { autoDeleteOpen = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "锁定码",
                subtitle = if (passcodeState) "打开" else "关闭",
                onClick = {
                    if (passcodeState) passcodeChoice = true else passcodeSetup = true
                },
            )
            SettingsDivider()
            SettingsMenuRow(
                title = "通行密钥",
                subtitle = "免密登录（TDLib 暂不支持）",
                icon = Icons.Default.Key,
                iconBackground = Color(0xFF7048E8),
                onClick = { passkeySoon = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "邮箱登录",
                subtitle = loginEmailPattern.ifEmpty { "未设置" },
                onClick = { emailDialog = true },
            )
            SettingsDivider()
            SettingsRow(
                title = "已屏蔽的用户",
                subtitle = if (blockedCount >= 0) "$blockedCount 位用户" else "正在加载…",
                onClick = onOpenBlocked,
            )
            SettingsDivider()
            SettingsRow(
                title = "设备",
                subtitle = if (devicesCount >= 0) "$devicesCount 台设备" else "正在加载…",
                onClick = onOpenDevices,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 隐私组 ——
        SettingsGroup(title = "隐私") {
            PRIVACY_SETTINGS.forEachIndexed { index, def ->
                val mode = visibility[def.key] ?: ""
                // 0.2.15：语音消息/消息需要 Premium（官方显示 ⭐），行上直接标出来。
                val base = privacyValueLabel(mode)
                val subtitle = if (def.requiresPremium && mode.isNotEmpty()) {
                    "$base · ⭐ 需要高级版"
                } else {
                    base
                }
                SettingsRow(
                    title = def.title,
                    subtitle = subtitle,
                    onClick = { editing = def },
                )
                if (index < PRIVACY_SETTINGS.size - 1) SettingsDivider()
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // —— 新聊天组 ——
        SettingsGroup(title = "新建聊天") {
            SettingsRow(
                title = "自动归档",
                subtitle = "新聊天自动归档与静音",
                onClick = { archiveOpen = true },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (passcodeChoice) {
        AlertDialog(
            onDismissRequest = { passcodeChoice = false },
            containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("锁定码") },
            text = {
                if (glass.enabled) DialogBlurBehindEffect()
                Text("锁定码已开启。打开 CianGram 时需要输入 4 位锁定码。")
            },
            confirmButton = {
                TextButton(onClick = {
                    passcodeChoice = false
                    passcodeSetup = true
                }) {
                    Text("更改锁定码")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    passcodeChoice = false
                    passcodeRemove = true
                }) {
                    Text("关闭锁定码", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    if (passcodeSetup) {
        PasscodeSetupDialog(
            settings = settings,
            onDismiss = { passcodeSetup = false },
            onDone = {
                passcodeSetup = false
                passcodeState = settings.hasPasscode()
                Toast.makeText(context, "锁定码已设置", Toast.LENGTH_SHORT).show()
            },
        )
    }
    if (passcodeRemove) {
        PasscodeRemoveDialog(
            settings = settings,
            onDismiss = { passcodeRemove = false },
            onDone = {
                passcodeRemove = false
                passcodeState = false
                Toast.makeText(context, "锁定码已关闭", Toast.LENGTH_SHORT).show()
            },
        )
    }
    if (emailDialog && repository != null) {
        EmailLoginDialog(
            repository = repository,
            currentPattern = loginEmailPattern,
            onDismiss = { emailDialog = false },
            onDone = { _ ->
                emailDialog = false
                scope.launch {
                    val state = repository.loadPasswordState()
                    passwordHasPassword = state?.hasPassword ?: false
                    // 以服务端返回的掩码为准（如 c•••@gmail.com），不要直接显示原邮箱；
                    // 读不到/掩码为空时保留旧显示。
                    loginEmailPattern = state?.loginEmailAddressPattern
                        ?.ifEmpty { loginEmailPattern } ?: loginEmailPattern
                }
                Toast.makeText(context, "邮箱登录已设置", Toast.LENGTH_SHORT).show()
            },
        )
    }
    }
}

/** 隐私项定义：key 唯一、标题、是否支持“关闭”档、是否需要 Premium、TDLib setting 构造。
 * 注意参数顺序：setting 必须放最后，调用点才能用尾随 lambda。 */
data class PrivacySettingDef(
    val key: String,
    val title: String,
    val allowNobody: Boolean = true,
    val requiresPremium: Boolean = false,
    val setting: () -> TdApi.UserPrivacySetting,
)

private val PRIVACY_SETTINGS = listOf(
    PrivacySettingDef("status", "最后上线时间") { TdApi.UserPrivacySettingShowStatus() },
    PrivacySettingDef("phone", "电话号码") { TdApi.UserPrivacySettingShowPhoneNumber() },
    PrivacySettingDef("find_by_phone", "通过电话号码找到我", allowNobody = false) {
        TdApi.UserPrivacySettingAllowFindingByPhoneNumber()
    },
    PrivacySettingDef("photo", "头像") { TdApi.UserPrivacySettingShowProfilePhoto() },
    PrivacySettingDef("bio", "简介") { TdApi.UserPrivacySettingShowBio() },
    PrivacySettingDef("birthdate", "出生日期") { TdApi.UserPrivacySettingShowBirthdate() },
    PrivacySettingDef("forward", "转发消息") { TdApi.UserPrivacySettingShowLinkInForwardedMessages() },
    PrivacySettingDef("invites", "群组邀请") { TdApi.UserPrivacySettingAllowChatInvites() },
    PrivacySettingDef("calls", "通话") { TdApi.UserPrivacySettingAllowCalls() },
    PrivacySettingDef("voice", "语音消息", requiresPremium = true) { TdApi.UserPrivacySettingAllowPrivateVoiceAndVideoNoteMessages() },
    PrivacySettingDef("messages", "消息", requiresPremium = true) { TdApi.UserPrivacySettingAllowUnpaidMessages() },
    PrivacySettingDef("music", "音乐") { TdApi.UserPrivacySettingShowProfileAudio() },
    PrivacySettingDef("gifts", "礼物") { TdApi.UserPrivacySettingAutosaveGifts() },
)

/** 列表行右边的值文案：所有人 / 我的联系人 / 关闭 / 自定义。 */
fun privacyValueLabel(mode: String): String = when (mode) {
    "all" -> "所有人"
    "contacts" -> "我的联系人"
    "nobody" -> "关闭"
    "custom" -> "自定义"
    else -> "正在加载…"
}

private fun autoDeleteLabel(seconds: Int): String = when (seconds) {
    -1 -> "正在加载…"
    0 -> "关闭"
    86400 -> "1 天后"
    604800 -> "1 周后"
    2592000 -> "1 个月后"
    else -> "${seconds / 86400} 天后"
}

/**
 * 隐私子页：三档单选（所有人 / 我的联系人 / 关闭）。
 * 服务端规则混杂时显示“自定义”选中态（不提供编辑入口，点三档替换规则）。
 * allowNobody=false 的项不渲染“关闭”行（服务端只允许两档）。
 * 0.2.13：失败/未生效绝不能只靠 Toast（一闪而过用户看不见）——文案常驻
 * 显示在页内；写成功后立刻重读比对，重读结果说了算（Ok 不等于生效，
 * 0.2.12 上点了“关闭”没报失败、重进却变“所有人”就是教训）。
 */
@Composable
private fun PrivacySettingPage(
    def: PrivacySettingDef,
    repository: ChatRepository,
    settings: SettingsStore,
    initial: String,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(initial) }
    // 0.2.13：失败/未生效的文案常驻页内（只靠 Toast 一闪而过，用户点完
    // 马上按返回就看不见；设置失败必须让用户在页内看到才算数）。
    var errorText by remember { mutableStateOf("") }

    LaunchedEffect(repository, def.key) {
        if (mode.isEmpty()) mode = repository.loadPrivacyVisibility(def.setting())
    }
    // 不支持“关闭”的项，服务端不可能返回 RestrictAll；万一读到按“自定义”显示。
    val shown = if (!def.allowNobody && mode == "nobody") "custom" else mode

    fun setMode(newMode: String) {
        val previous = mode
        mode = newMode
        errorText = ""
        scope.launch {
            try {
                val error = repository.setPrivacyVisibility(def.setting(), newMode)
                if (error != null) {
                    // 写失败：服务端原话必须 Toast 出来，同时常驻页内 + 打 Log。
                    mode = previous
                    val msg = "设置失败：$error"
                    errorText = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    Log.d("PrivacySettingPage", "${def.key} set $newMode failed: $error")
                    return@launch
                }
                // 0.2.13：写完立刻重读比对——让服务端自己说话。Ok 不等于生效：
                // 0.2.12 上用户点了“关闭”没报失败，重进却变“所有人”，
                // 说明写/读至少有一方在撒谎；重读结果说了算。
                val verified = repository.loadPrivacyVisibility(def.setting())
                if (verified == newMode) {
                    onSaved(newMode)
                } else if (verified.isEmpty()) {
                    // 重读失败（超时/断网）：没法确认，不乱回滚；退出重进可确认。
                    val msg = "设置已提交，但没能读到服务端状态，退出重进可确认"
                    errorText = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    Log.d("PrivacySettingPage", "${def.key} set $newMode ok, reread failed")
                    onSaved(newMode)
                } else {
                    val msg = "设置未生效，服务端当前是：${privacyValueLabel(verified)}"
                    errorText = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    Log.d(
                        "PrivacySettingPage",
                        "${def.key} set $newMode ok but server says $verified",
                    )
                    mode = verified
                    onSaved(verified)
                }
            } catch (e: Exception) {
                // 兜底：写/读抛异常也不能静默吞掉（协程悄悄死掉、UI 留着乐观值，
                // 正是 0.2.12 “点了关闭、重进变所有人”的可能形态之一）。
                mode = previous
                val msg = "设置失败：${e.message ?: e::class.simpleName}"
                errorText = msg
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                Log.d("PrivacySettingPage", "${def.key} set $newMode threw: $e")
            }
        }
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = def.title, onBack = onBack) {
        SettingsGroup(title = "谁可以${privacyWhoSuffix(def.key)}") {
            SettingsRow(
                title = "所有人",
                onClick = { setMode("all") },
                trailing = { RadioButton(selected = shown == "all", onClick = { setMode("all") }) },
            )
            SettingsDivider()
            SettingsRow(
                title = "我的联系人",
                onClick = { setMode("contacts") },
                trailing = { RadioButton(selected = shown == "contacts", onClick = { setMode("contacts") }) },
            )
            if (def.allowNobody) {
                SettingsDivider()
                SettingsRow(
                    title = "关闭",
                    onClick = { setMode("nobody") },
                    trailing = { RadioButton(selected = shown == "nobody", onClick = { setMode("nobody") }) },
                )
            }
            if (shown == "custom") {
                SettingsDivider()
                SettingsRow(
                    title = "自定义",
                    subtitle = "服务端规则较复杂，暂不支持在本页编辑；点上面三档可替换为整档规则",
                    trailing = { RadioButton(selected = true, onClick = {}) },
                )
            }
            if (!def.allowNobody) {
                SettingsDivider()
                SettingsRow(
                    title = "仅支持两档",
                    subtitle = "Telegram 只允许这项设为“所有人”或“我的联系人”，不支持“关闭”",
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (errorText.isNotEmpty()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
            text = when (def.key) {
                "calls" -> "注意：本 App 暂无通话功能，这里只设置规则，通话本身即将推出。"
                "voice" -> "⭐ 需要 Telegram Premium：语音消息的隐私设置需要开通 Premium 才能更改；当前账号没有 Premium，改了可能被服务端拒绝——被拒绝时这里会显示服务端的原话，不会静默失败。本 App 暂无语音消息录制与播放，这里只设置规则。"
                "messages" -> "⭐ 需要 Telegram Premium：消息的隐私设置需要开通 Premium 才能更改；当前账号没有 Premium，改了可能被服务端拒绝——被拒绝时这里会显示服务端的原话，不会静默失败。本 App 暂无付费消息功能，这里只设置规则。"
                else -> ""
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}

private fun privacyWhoSuffix(key: String): String = when (key) {
    "status" -> "看到我的最后上线时间"
    "phone" -> "看到我的电话号码"
    "find_by_phone" -> "通过电话号码找到我"
    "photo" -> "看到我的头像"
    "bio" -> "看到我的简介"
    "birthdate" -> "看到我的出生日期"
    "forward" -> "看到我转发的消息来源"
    "invites" -> "邀请我加入群组"
    "calls" -> "给我打电话"
    "voice" -> "给我发语音消息"
    "messages" -> "给我发消息"
    "music" -> "看到我的音乐"
    "gifts" -> "给我送礼物"
    else -> "看到这项"
}

/** 自动删除消息子页：全局默认（Set/GetDefaultMessageAutoDeleteTime）。 */
@Composable
private fun AutoDeletePage(
    repository: ChatRepository,
    settings: SettingsStore,
    currentSeconds: Int,
    onBack: () -> Unit,
    onSaved: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var seconds by remember { mutableStateOf(currentSeconds) }

    fun setSeconds(value: Int) {
        val previous = seconds
        seconds = value
        scope.launch {
            if (repository.setAutoDeleteDefault(value)) {
                onSaved(value)
            } else {
                seconds = previous
                Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "自动删除消息", onBack = onBack) {
        SettingsGroup(title = "新聊天默认") {
            val options = listOf(
                0 to "关闭",
                86400 to "1 天后",
                604800 to "1 周后",
                2592000 to "1 个月后",
            )
            options.forEachIndexed { index, (value, label) ->
                SettingsRow(
                    title = label,
                    onClick = { setSeconds(value) },
                    trailing = { RadioButton(selected = seconds == value, onClick = { setSeconds(value) }) },
                )
                if (index < options.size - 1) SettingsDivider()
            }
            if (seconds !in options.map { it.first } && seconds > 0) {
                SettingsDivider()
                SettingsRow(
                    title = "自定义（${seconds / 86400} 天）",
                    subtitle = "在官方客户端设置的其他时长",
                    trailing = { RadioButton(selected = true, onClick = {}) },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "设置后，新建聊天里的消息会在指定时间后自动删除；已有聊天不受影响，可在各聊天里单独设置。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}

/** 新聊天自动归档子页（Get/SetArchiveChatListSettings）。 */
@Composable
private fun ArchiveSettingsPage(
    repository: ChatRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 修正：TDLib 的 ArchiveChatListSettings 只有三个字段（javap 核过），
    // 没有独立的“新聊天静音”开关——归档陌生人新聊天本身就带静音。
    // 三开关各改一个字段、整体写回，其余字段原样保留。
    var archiveMuteUnknown by remember { mutableStateOf(false) }
    var keepUnmutedArchived by remember { mutableStateOf(false) }
    var keepFolderChatsArchived by remember { mutableStateOf(false) }
    var loadedSettings by remember { mutableStateOf<TdApi.ArchiveChatListSettings?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(repository) {
        val s = repository.loadArchiveSettings()
        loadedSettings = s
        if (s != null) {
            archiveMuteUnknown = s.archiveAndMuteNewChatsFromUnknownUsers
            keepUnmutedArchived = s.keepUnmutedChatsArchived
            keepFolderChatsArchived = s.keepChatsFromFoldersArchived
        }
        loaded = true
    }

    fun save(
        archiveMute: Boolean = archiveMuteUnknown,
        keepUnmuted: Boolean = keepUnmutedArchived,
        keepFolders: Boolean = keepFolderChatsArchived,
    ) {
        archiveMuteUnknown = archiveMute
        keepUnmutedArchived = keepUnmuted
        keepFolderChatsArchived = keepFolders
        // 三个字段就是对象的全部，整体写回即保留原值。
        val next = TdApi.ArchiveChatListSettings().apply {
            archiveAndMuteNewChatsFromUnknownUsers = archiveMute
            keepUnmutedChatsArchived = keepUnmuted
            keepChatsFromFoldersArchived = keepFolders
        }
        loadedSettings = next
        scope.launch {
            if (!repository.setArchiveSettings(next)) {
                Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 0.2.61：玻璃壳（本子页是早退分支换上来的，自己包一个）。
    val glass = rememberSettingsGlass(settings)
    SettingsGlassScope(glass) {
    SettingsSubPageScaffold(title = "自动归档", onBack = onBack) {
        if (!loaded) {
            Text(
                text = "正在加载…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@SettingsSubPageScaffold
        }
        SettingsGroup(title = "新建聊天") {
            SettingsRow(
                title = "归档并静音陌生人新聊天",
                subtitle = "来自非联系人的新聊天自动归档并静音",
                trailing = {
                    Switch(
                        checked = archiveMuteUnknown,
                        onCheckedChange = { save(archiveMute = it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "未静音的聊天保持归档",
                subtitle = "开启后，未静音的聊天也会留在已归档列表",
                trailing = {
                    Switch(
                        checked = keepUnmutedArchived,
                        onCheckedChange = { save(keepUnmuted = it) },
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                title = "文件夹里的聊天保持归档",
                subtitle = "开启后，文件夹中的聊天也会留在已归档列表",
                trailing = {
                    Switch(
                        checked = keepFolderChatsArchived,
                        onCheckedChange = { save(keepFolders = it) },
                    )
                },
            )
        }
    }
    }
}

/**
 * 邮箱登录弹窗（SetLoginEmailAddress → 收码 → CheckEmailAddressVerificationCode）。
 * 行显示以 PasswordState.loginEmailAddressPattern 为准。
 */
@Composable
private fun EmailLoginDialog(
    repository: ChatRepository,
    currentPattern: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit,
) {
    // 0.2.61：弹窗也变玻璃（读本页提供的开关状态；关着时与原来一样）。
    val glass = LocalSettingsGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) } // 0 = 填邮箱，1 = 输验证码
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var codeInfo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (glass.enabled) glassDialogContainerColor(glass.isDark) else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("邮箱登录") },
        text = {
            if (glass.enabled) DialogBlurBehindEffect()
            Column {
                if (currentPattern.isNotEmpty()) {
                    Text(
                        text = "当前登录邮箱：$currentPattern",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "填新邮箱可更换；验证码会发到新邮箱。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "设置登录邮箱后，可用邮箱验证码登录账号（免短信）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                if (step == 0) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; error = "" },
                        label = { Text("邮箱地址") },
                        placeholder = { Text("name@example.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = codeInfo,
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            scope.launch {
                                busy = true
                                repository.sendLoginEmailCode()
                                busy = false
                                Toast.makeText(context, "验证码已重发", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text("重发验证码")
                        }
                    }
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
                        if (!email.contains("@") || !email.contains(".")) {
                            error = "邮箱格式不对"
                            return@Button
                        }
                        busy = true
                        scope.launch {
                            val info = repository.setLoginEmail(email.trim())
                            busy = false
                            if (info != null) {
                                codeInfo = "验证码已发到 ${info.emailAddressPattern}（${info.length} 位）"
                                step = 1
                            } else {
                                error = "发送失败，请检查邮箱地址后重试"
                            }
                        }
                    } else {
                        if (code.isBlank()) {
                            error = "请填验证码"
                            return@Button
                        }
                        busy = true
                        scope.launch {
                            val ok = repository.checkLoginEmailCode(code.trim())
                            busy = false
                            if (ok) {
                                onDone(email.trim())
                            } else {
                                error = "验证码不对，请重试"
                            }
                        }
                    }
                },
            ) {
                Text(if (step == 0) "发送验证码" else "验证")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
