package com.chan.telepilot.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * 隐私与安全页（0.2.5，设置 → 隐私与安全，真功能；0.2.7 补齐官方隐私页缺的项）。
 * - 最后上线时间可见性：GetUserPrivacySettingRules / SetUserPrivacySettingRules，
 *   setting=UserPrivacySettingShowStatus，三档（所有人/联系人/没人）；
 *   服务端规则混杂时显示“自定义”，不提供编辑入口（不做假的三档映射）。
 * - 0.2.7 新增：两步验证（GetPasswordState / SetPassword，真的设/改/取消密码
 *   + 恢复邮箱）、电话号码、转发消息、群组邀请、通过电话号码找到我、头像、
 *   简介——同一套三档映射复用（loadPrivacyVisibility / setPrivacyVisibility）。
 * - 0.2.8：通过电话号码找到我只给两档——官方文档写明它只允许所有人/联系人，
 *   发 RestrictAll（没人）服务端直接拒掉，这就是 0.2.7 点“没人”必弹“设置失败”
 *   的根因（最后上线时间等其他项都接受三档，所以没事）；失败 Toast 改显示
 *   服务端原话；“自定义”行加选中态单选钮，不再三行全空。
 * - 已阻止用户（GetBlockedMessageSenders / SetMessageSenderBlockList，真列表，
 *   可取消阻止；1.8.71 没有 GetBlockedUsers/BlockUser/UnblockUser）。
 * - 登录设备：已有的真功能 DevicesPage（GetActiveSessions/TerminateSession），
 *   从这里跳过去。
 * - 通行密钥：TDLib 1.8.71 没有对应接口，诚实标“即将推出”，不做假开关。
 */
@Composable
fun PrivacyPage(
    client: TdLibClient?,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenTwoStep: () -> Unit,
    onOpenBlocked: () -> Unit,
) {
    val repository = remember(client) { client?.let { ChatRepository(it) } }
    var passkeySoon by remember { mutableStateOf(false) }
    BackHandler(enabled = passkeySoon) { passkeySoon = false }

    if (passkeySoon) {
        ComingSoonPage(
            title = "通行密钥",
            description = "TDLib 1.8.71 没有通行密钥接口，无法实现免密登录，敬请期待后续版本。",
            onBack = { passkeySoon = false },
        )
        return
    }

    SettingsSubPageScaffold(title = "隐私与安全", onBack = onBack) {
        if (repository == null) {
            return@SettingsSubPageScaffold
        }
        PrivacyVisibilityGroup(
            title = "最后上线时间",
            setting = TdApi.UserPrivacySettingShowStatus(),
            repository = repository,
        )
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "两步验证") {
            SettingsMenuRow(
                title = "两步验证",
                subtitle = "给账号加一把密码锁",
                icon = Icons.Default.Lock,
                iconBackground = Color(0xFF43A047),
                onClick = onOpenTwoStep,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        PrivacyVisibilityGroup(
            title = "电话号码",
            setting = TdApi.UserPrivacySettingShowPhoneNumber(),
            repository = repository,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrivacyVisibilityGroup(
            title = "转发消息",
            setting = TdApi.UserPrivacySettingShowLinkInForwardedMessages(),
            repository = repository,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrivacyVisibilityGroup(
            title = "群组邀请",
            setting = TdApi.UserPrivacySettingAllowChatInvites(),
            repository = repository,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrivacyVisibilityGroup(
            title = "通过电话号码找到我",
            setting = TdApi.UserPrivacySettingAllowFindingByPhoneNumber(),
            repository = repository,
            allowNobody = false,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrivacyVisibilityGroup(
            title = "头像",
            setting = TdApi.UserPrivacySettingShowProfilePhoto(),
            repository = repository,
        )
        Spacer(modifier = Modifier.height(24.dp))
        PrivacyVisibilityGroup(
            title = "简介",
            setting = TdApi.UserPrivacySettingShowBio(),
            repository = repository,
        )
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "已阻止用户") {
            SettingsMenuRow(
                title = "已阻止用户",
                subtitle = "查看并取消阻止",
                icon = Icons.Default.Block,
                iconBackground = Color(0xFFF44336),
                onClick = onOpenBlocked,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "登录设备") {
            SettingsMenuRow(
                title = "登录设备",
                subtitle = "查看已登录的设备",
                icon = Icons.Default.Devices,
                iconBackground = Color(0xFF5288C1),
                onClick = onOpenDevices,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SettingsGroup(title = "通行密钥") {
            SettingsMenuRow(
                title = "通行密钥",
                subtitle = "免密登录（TDLib 暂不支持）",
                icon = Icons.Default.Key,
                iconBackground = Color(0xFF7048E8),
                onClick = { passkeySoon = true },
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * 一组隐私可见性三档（0.2.7，复用件；0.2.8 补两点）：
 * setting 换一个 UserPrivacySetting 就是另一组（电话/转发/群组/头像/简介…），
 * 读/写都走仓库的通用函数；服务端规则混杂时显示“自定义”并以选中态单选钮标出，
 * 不提供编辑入口。
 * allowNobody=false：该 setting 不支持“没人”档（目前只有
 * UserPrivacySettingAllowFindingByPhoneNumber，即“通过电话号码找到我”，
 * 官方文档只允许所有人/联系人两档，发 RestrictAll 服务端直接拒掉），
 * 不渲染“没人”行，底下注明原因；失败 Toast 显示服务端原话。
 */
@Composable
private fun PrivacyVisibilityGroup(
    title: String,
    setting: TdApi.UserPrivacySetting,
    repository: ChatRepository,
    allowNobody: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var visibility by remember { mutableStateOf("") }

    LaunchedEffect(repository, title) {
        visibility = repository.loadPrivacyVisibility(setting)
    }

    // 不支持“没人”的项，服务端不可能返回 RestrictAll；万一读到也按“自定义”显示，
    // 不让三行全空。
    val shown = if (!allowNobody && visibility == "nobody") "custom" else visibility

    fun setVisibility(mode: String) {
        val previous = visibility
        visibility = mode
        scope.launch {
            val error = repository.setPrivacyVisibility(setting, mode)
            if (error != null) {
                visibility = previous
                Toast.makeText(context, "设置失败：${error}", Toast.LENGTH_LONG).show()
            }
        }
    }

    SettingsGroup(title = title) {
        VisibilityRow(
            label = "所有人",
            selected = shown == "all",
            onClick = { setVisibility("all") },
        )
        SettingsDivider()
        VisibilityRow(
            label = "我的联系人",
            selected = shown == "contacts",
            onClick = { setVisibility("contacts") },
        )
        if (allowNobody) {
            SettingsDivider()
            VisibilityRow(
                label = "没人",
                selected = shown == "nobody",
                onClick = { setVisibility("nobody") },
            )
        }
        if (shown == "custom") {
            SettingsDivider()
            SettingsRow(
                title = "自定义",
                subtitle = "服务端规则较复杂，暂不支持在本页编辑",
                trailing = {
                    RadioButton(selected = true, onClick = {})
                },
            )
        }
        if (!allowNobody) {
            SettingsDivider()
            SettingsRow(
                title = "仅支持两档",
                subtitle = "Telegram 只允许这项设为“所有人”或“我的联系人”，不支持“没人”",
            )
        }
        if (visibility.isEmpty()) {
            SettingsDivider()
            SettingsRow(
                title = "正在加载…",
                subtitle = "正在读取当前设置",
            )
        }
    }
}

@Composable
private fun VisibilityRow(label: String, selected: Boolean, onClick: () -> Unit) {
    SettingsRow(
        title = label,
        onClick = onClick,
        trailing = {
            RadioButton(selected = selected, onClick = onClick)
        },
    )
}
