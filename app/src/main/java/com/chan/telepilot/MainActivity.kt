package com.chan.telepilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import com.chan.telepilot.ui.ContactsScreen
import com.chan.telepilot.ui.LoginCodeScreen
import com.chan.telepilot.ui.LoginPasswordScreen
import com.chan.telepilot.ui.LoginPhoneScreen
import com.chan.telepilot.ui.ProfileScreen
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

/** 底部导航四项（0.2.1）：聊天 / 联系人 / 设置 / 个人资料。 */
private enum class MainTab {
    Chats, Contacts, Settings, Profile,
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
    // 底部导航当前 tab；Chat 从任何 tab 打开时都先切回聊天 tab，返回即回到聊天 tab。
    var selectedTab by remember { mutableStateOf(MainTab.Chats) }
    // 登录流程内的返回覆盖：null 表示按 authState 派生，否则强制显示该登录屏。
    var loginOverride by remember { mutableStateOf<Screen?>(null) }

    LaunchedEffect(authState) {
        if (authState !is AuthState.Ready) {
            backStack.clear()
            selectedTab = MainTab.Chats
        }
        when (authState) {
            is AuthState.Ready -> loginOverride = null
            is AuthState.WaitPhoneNumber -> loginOverride = null
            else -> {}
        }
    }

    LaunchedEffect(activeId) {
        backStack.clear()
        selectedTab = MainTab.Chats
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
            // 根路由：底部导航四 tab；Chat / Accounts 压进 backStack、盖在 tab 之上。
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        MainTab.Chats -> ChatListScreen(
                            client = client,
                            settings = settings,
                            onOpenChat = { chat ->
                                selectedTab = MainTab.Chats
                                backStack.add(Screen.Chat(chat.id, chat.title))
                            },
                        )
                        MainTab.Contacts -> ContactsScreen(
                            client = client,
                            onOpenChat = { chat ->
                                selectedTab = MainTab.Chats
                                backStack.add(Screen.Chat(chat.id, chat.title))
                            },
                        )
                        MainTab.Settings -> SettingsScreen(
                            manager = manager,
                            settings = settings,
                            translator = translator,
                            onBack = { selectedTab = MainTab.Chats },
                            onOpenAccounts = { backStack.add(Screen.Accounts) },
                            onAddAccount = onAddAccount,
                        )
                        MainTab.Profile -> ProfileScreen(
                            manager = manager,
                            onOpenAccounts = { backStack.add(Screen.Accounts) },
                        )
                    }
                }
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == MainTab.Chats,
                        onClick = { selectedTab = MainTab.Chats },
                        icon = { Icon(Icons.Default.Chat, contentDescription = "聊天") },
                        label = { Text("聊天") },
                    )
                    NavigationBarItem(
                        selected = selectedTab == MainTab.Contacts,
                        onClick = { selectedTab = MainTab.Contacts },
                        icon = { Icon(Icons.Default.People, contentDescription = "联系人") },
                        label = { Text("联系人") },
                    )
                    NavigationBarItem(
                        selected = selectedTab == MainTab.Settings,
                        onClick = { selectedTab = MainTab.Settings },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "设置") },
                        label = { Text("设置") },
                    )
                    NavigationBarItem(
                        selected = selectedTab == MainTab.Profile,
                        onClick = { selectedTab = MainTab.Profile },
                        icon = { Icon(Icons.Default.Person, contentDescription = "个人资料") },
                        label = { Text("个人资料") },
                    )
                }
            }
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
