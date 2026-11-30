package com.chan.telepilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.chan.telepilot.data.AuthState
import com.chan.telepilot.ui.AccountsScreen
import com.chan.telepilot.ui.ChatListScreen
import com.chan.telepilot.ui.ChatScreen
import com.chan.telepilot.ui.LoginCodeScreen
import com.chan.telepilot.ui.LoginPasswordScreen
import com.chan.telepilot.ui.LoginPhoneScreen
import com.chan.telepilot.ui.SettingsScreen
import com.chan.telepilot.ui.theme.TelePilotTheme
import com.chan.telepilot.ui.theme.appBackground
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * v1 导航脚手架：手写路由，不引 navigation-compose。
 *
 * - 根路由按当前账号的 authState 在登录页与聊天列表之间切换；
 *   WaitCode → 验证码屏，WaitPassword → 两步验证密码屏。
 * - 登录三屏不进返回栈，由 authState 派生；系统返回键在登录流程内
 *   用 loginOverride 回退一层（验证码→手机号，密码→验证码），
 *   再按返回就退出应用。
 * - 返回栈只放登录后的屏：Chat / Settings / Accounts。
 * - 主题按 settings.themeMode 传 darkTheme（system→跟随系统，light→false，dark→true）。
 */
sealed class Screen {
    object LoginPhone : Screen()
    object LoginCode : Screen()
    object LoginPassword : Screen()
    object ChatList : Screen()
    data class Chat(val chatId: Long, val title: String) : Screen()
    object Settings : Screen()
    object Accounts : Screen()
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val app = LocalContext.current.applicationContext as TelePilotApp
            val manager = app.tdLib
            val settings = app.settings

            val themeMode by settings.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                "light" -> false
                "dark" -> true
                else -> systemDark
            }

            TelePilotTheme(darkTheme = darkTheme) {
                MainContent(app)
            }
        }
    }
}

@Composable
private fun MainContent(app: TelePilotApp) {
    val manager = app.tdLib
    val settings = app.settings
    val translator = app.translator

    val activeId by manager.activeAccountId.collectAsState()
    val client = activeId?.let { manager.clientFor(it) }

    // client 为空只可能发生在启动瞬间；给一个兜底流，保证 collectAsState 的调用点固定。
    val fallbackAuthState = remember { MutableStateFlow<AuthState>(AuthState.WaitingParameters) }
    val authState by (client?.authState ?: fallbackAuthState).collectAsState()

    // 返回栈：只放登录后的屏。
    val backStack = remember { mutableStateListOf<Screen>() }
    // 登录流程内的返回覆盖：null 表示按 authState 派生，否则强制显示该登录屏。
    var loginOverride by remember { mutableStateOf<Screen?>(null) }

    LaunchedEffect(authState) {
        if (authState !is AuthState.Ready) {
            backStack.clear()
        }
        when (authState) {
            is AuthState.Ready -> loginOverride = null
            is AuthState.WaitPhoneNumber -> loginOverride = null
            else -> {}
        }
    }

    LaunchedEffect(activeId) {
        backStack.clear()
        loginOverride = null
    }

    BackHandler(enabled = backStack.isNotEmpty()) {
        backStack.removeLast()
    }
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && authState is AuthState.WaitCode,
    ) {
        loginOverride = Screen.LoginPhone
    }
    BackHandler(
        enabled = backStack.isEmpty() && loginOverride == null && authState is AuthState.WaitPassword,
    ) {
        loginOverride = Screen.LoginCode
    }

    val onAddAccount: () -> Unit = {
        manager.addAccount()
        backStack.clear()
        loginOverride = null
    }

    if (client == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .appBackground()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val top = backStack.lastOrNull()
    when {
        top is Screen.Chat -> {
            ChatScreen(
                chatId = top.chatId,
                title = top.title,
                client = client,
                settings = settings,
                translator = translator,
                onBack = { backStack.removeLast() },
            )
        }
        top is Screen.Settings -> {
            SettingsScreen(
                manager = manager,
                settings = settings,
                translator = translator,
                onBack = { backStack.removeLast() },
                onOpenAccounts = { backStack.add(Screen.Accounts) },
                onAddAccount = onAddAccount,
            )
        }
        top is Screen.Accounts -> {
            AccountsScreen(
                manager = manager,
                onBack = { backStack.removeLast() },
                onAddAccount = onAddAccount,
            )
        }
        top != null -> {
            // 登录屏不进返回栈，不应出现；兜底回到根路由。
            backStack.clear()
        }
        authState is AuthState.Ready -> {
            ChatListScreen(
                client = client,
                settings = settings,
                onOpenChat = { chat -> backStack.add(Screen.Chat(chat.id, chat.title)) },
                onOpenSettings = { backStack.add(Screen.Settings) },
                onOpenAccounts = { backStack.add(Screen.Accounts) },
            )
        }
        else -> {
            val loginScreen = loginOverride ?: when (authState) {
                is AuthState.WaitCode -> Screen.LoginCode
                is AuthState.WaitPassword -> Screen.LoginPassword
                else -> Screen.LoginPhone
            }
            when (loginScreen) {
                is Screen.LoginPhone -> LoginPhoneScreen(
                    client = client,
                    onPhoneSent = { loginOverride = null },
                )
                is Screen.LoginCode -> LoginCodeScreen(
                    client = client,
                    onBack = { loginOverride = Screen.LoginPhone },
                )
                is Screen.LoginPassword -> LoginPasswordScreen(
                    client = client,
                    onBack = { loginOverride = Screen.LoginCode },
                )
                else -> {
                    Text(
                        text = "正在启动…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
