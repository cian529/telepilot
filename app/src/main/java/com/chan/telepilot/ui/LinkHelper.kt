package com.chan.telepilot.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.chan.telepilot.TelePilotApp
import com.chan.telepilot.data.SettingsStore

/**
 * 打开链接（0.2.7，应用内浏览器开关）：
 * - 开关开着：Custom Tab（应用内浏览器，Chrome 内核，不跳出去）；
 *   设备上没有 Custom Tab 实现时回落系统浏览器；
 * - 开关关着：直接 ACTION_VIEW 走系统浏览器。
 * url 没带协议时补 https://。打不开不崩（catch 住）。
 */
fun openLink(context: Context, url: String, inApp: Boolean) {
    val fixed = if (url.startsWith("http://") || url.startsWith("https://")) {
        url
    } else {
        "https://$url"
    }
    val uri = Uri.parse(fixed)
    if (inApp) {
        try {
            CustomTabsIntent.Builder().build().launchUrl(context, uri)
            return
        } catch (_: Exception) {
            // 没有 Custom Tab 实现，回落系统浏览器。
        }
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: Exception) {
        // 没有能打开的浏览器，不崩。
    }
}

/**
 * 能应用内打开的 Telegram 链接（0.2.53）：邀请链接（t.me/+xxx /
 * t.me/joinchat/xxx）、公开用户名（t.me/<用户名>）、s 预览（t.me/s/<用户名>）。
 * t.me/c/...（私聊消息链接）等不拦截，继续走浏览器。
 */
private fun isOpenableTelegramLink(uri: String): Boolean {
    val noScheme = uri.trim().removePrefix("https://").removePrefix("http://")
    val host = noScheme.substringBefore("/", "")
    if (host != "t.me" && host != "telegram.me" && host != "www.t.me") return false
    val path = noScheme.substringAfter("/", "")
        .substringBefore("?").substringBefore("#").trim('/')
    val first = path.substringBefore("/")
    if (first.isEmpty()) return false
    if (first.startsWith("+") || first == "joinchat" || first == "s") return true
    // 公开用户名：字母数字下划线（t.me/c/... 之类已排除）。
    return first != "c" && first.all { it.isLetterOrDigit() || it == '_' }
}

/**
 * 给一块 UI 提供按“应用内浏览器”开关走的 UriHandler（0.2.7）：
 * 气泡里的链接（LinkAnnotation.Url）与预览卡片都走 LocalUriHandler，
 * 包上这一层，点链接就按开关走应用内/系统浏览器。
 * 0.2.53：t.me / telegram.me 链接不再走浏览器，改走应用内解析
 * （pendingLink → CheckChatInviteLink / SearchPublicChat），打开对话页、
 * 非成员时底部显示加入栏，跟官方 Telegram 一样。
 */
@Composable
fun LinkUriHandlerProvider(settings: SettingsStore, content: @Composable () -> Unit) {
    val inAppBrowser by settings.inAppBrowser.collectAsState()
    val context = LocalContext.current
    val handler = remember(inAppBrowser, context) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (isOpenableTelegramLink(uri)) {
                    val app = context.applicationContext as? TelePilotApp
                    if (app != null) {
                        app.pendingLink.value = uri
                        return
                    }
                }
                openLink(context, uri, inAppBrowser)
            }
        }
    }
    CompositionLocalProvider(LocalUriHandler provides handler, content = content)
}
