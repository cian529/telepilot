package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.chan.telepilot.ai.AiChatClient
import com.chan.telepilot.ai.AiChatMessage
import com.chan.telepilot.ai.AiError
import com.chan.telepilot.ai.AiHistoryStore
import com.chan.telepilot.ai.AiKeyStore
import com.chan.telepilot.ai.AiOutcome
import com.chan.telepilot.ai.AiProvider
import com.chan.telepilot.ai.CloudflareClient
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.TdLibClient
import com.chan.telepilot.ui.theme.DialogBlurBehindEffect
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.glassDialogContainerColor
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 把 AiOutcome 的失败翻译成用户能看懂的一句话（0.2.40）。 */
fun aiErrorText(text: AppText, outcome: AiOutcome.Err): String {
    val base = when (outcome.error) {
        AiError.NoNetwork -> text.aiErrNoNetwork
        AiError.Timeout -> text.aiErrTimeout
        AiError.InvalidKey -> text.aiErrInvalidKey
        AiError.RateLimited -> text.aiErrRateLimited
        AiError.HttpError -> "${text.aiErrHttp} (${outcome.detail})"
        AiError.ParseFailed -> text.aiErrParse
        AiError.NetworkError -> text.aiErrNetwork
    }
    return base
}

/**
 * AI 助手对话页（0.2.40，照 Nicegram 的 Lily）。
 * 单独一个 AI 对话：聊天式界面（气泡 + 输入框 + 发送），历史存本地文件、
 * 按账号分开，不发到 Telegram 服务器。供应商 Groq / Gemini 共用
 * AiChatClient，Key 从 AiKeyStore 读；没填 Key 时给去设置的明确提示，
 * 不静默失败。失败写 CrashLogger + 界面横条提示。
 * 顶栏用 Scaffold 的 TopAppBar（不自己加 statusBarsPadding，和聊天页一致）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    client: TdLibClient,
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenAiSettings: () -> Unit,
    // 0.2.40：搜索框“问 AI”带进来的第一条消息，进页就发给 AI；平时为空。
    initialPrompt: String? = null,
) {
    val text = rememberAppText(settings)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 0.2.61：Liquid Glass——顶栏变玻璃胶囊、输入栏变玻璃胶囊、无 Key 提示卡片
    // 与清空确认弹窗变玻璃；消息列表是 Haze 的背景层。
    val liquidGlass by settings.liquidGlassEnabled.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hazeState = remember { HazeState() }
    val keyStore = remember { AiKeyStore(context) }
    val historyStore = remember(client.accountId) { AiHistoryStore(context, client.accountId) }
    val providerId by settings.aiProvider.collectAsState()
    val provider = AiProvider.fromId(providerId)

    var messages by remember { mutableStateOf<List<AiChatMessage>>(emptyList()) }
    var historyLoaded by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var keyPresent by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(historyStore) {
        messages = withContext(Dispatchers.IO) { historyStore.load() }
        historyLoaded = true
    }
    LaunchedEffect(provider) {
        // 0.2.77.1：CF 除了 Token 还要 Account ID，两项齐全才算“已设置”。
        keyPresent = withContext(Dispatchers.IO) {
            if (provider == AiProvider.Cloudflare) {
                keyStore.getCloudflareToken() != null &&
                    settings.cloudflareAccountId.value.isNotBlank()
            } else {
                keyStore.get(provider) != null
            }
        }
    }
    LaunchedEffect(messages.size, sending) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.size - 1)
    }

    fun saveMessages(next: List<AiChatMessage>) {
        scope.launch(Dispatchers.IO) { historyStore.save(next) }
    }

    // 发一条用户消息给 AI（输入框发送和“问 AI”首条消息共用）。
    fun sendMessage(body: String) {
        if (body.isBlank() || sending) return
        errorMessage = null
        val userMsg = AiChatMessage("user", body, System.currentTimeMillis())
        val withUser = messages + userMsg
        messages = withUser
        saveMessages(withUser)
        sending = true
        scope.launch {
            // 0.2.77.1：CF 不走 OpenAI 兼容端点，改走 CloudflareClient.agentChat
            // （原生端点，整条消息列表直发）；Token 或 Account ID 缺任何一项
            // 就走现有的“未设置”提示。Groq / Gemini 仍走 AiChatClient.chat。
            val outcome = if (provider == AiProvider.Cloudflare) {
                val token = withContext(Dispatchers.IO) { keyStore.getCloudflareToken() }
                val accountId = settings.cloudflareAccountId.value
                if (token == null || accountId.isBlank()) {
                    sending = false
                    errorMessage = text.aiNoKeyHint
                    CrashLogger.log("AI assistant blocked provider=cloudflare reason=no_key")
                    return@launch
                }
                val msgs = listOf(
                    AiChatMessage("system", AiChatClient.assistantSystemPrompt(provider), 0L),
                ) + withUser
                CloudflareClient.agentChat(token, accountId, msgs)
            } else {
                val key = withContext(Dispatchers.IO) { keyStore.get(provider) }
                if (key == null) {
                    // 没填 Key：明确提示去设置，别静默失败。
                    sending = false
                    errorMessage = text.aiNoKeyHint
                    CrashLogger.log("AI assistant blocked provider=${provider.id} reason=no_key")
                    return@launch
                }
                AiChatClient.chat(
                    provider = provider,
                    apiKey = key,
                    systemPrompt = AiChatClient.assistantSystemPrompt(provider),
                    history = withUser,
                    userText = body,
                )
            }
            sending = false
            when (outcome) {
                is AiOutcome.Ok -> {
                    val reply = AiChatMessage("assistant", outcome.text, System.currentTimeMillis())
                    val next = withUser + reply
                    messages = next
                    saveMessages(next)
                }
                is AiOutcome.Err -> {
                    errorMessage = aiErrorText(text, outcome)
                }
            }
        }
    }

    val send: () -> Unit = {
        val body = input.trim()
        if (body.isNotEmpty() && !sending) {
            input = ""
            sendMessage(body)
        }
    }

    // 0.2.40：搜索框“问 AI”带进来的第一条消息——等历史读完再发，
    // 避免发出去的消息被随后加载的旧历史覆盖掉。
    var initialSent by remember { mutableStateOf(false) }
    LaunchedEffect(historyLoaded, initialPrompt) {
        val prompt = initialPrompt?.trim()
        if (historyLoaded && !prompt.isNullOrBlank() && !initialSent) {
            initialSent = true
            sendMessage(prompt)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            // 0.2.61：顶栏变玻璃胶囊（28dp 圆角、左右各 12dp 边距，与主页顶栏胶囊
            // 同款；TopAppBar 底色开玻璃时透明、关着时原来 surface 色）。
            LiquidGlassBox(
                hazeState = hazeState,
                enabled = liquidGlass,
                blurEnabled = !powerSaver,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
                    .then(
                        if (liquidGlass) Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        else Modifier,
                    ),
            ) {
                TopAppBar(
                    title = {
                        Column {
                            Text(text.aiAssistant, style = MaterialTheme.typography.titleLarge)
                            Text(
                                provider.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = text.back)
                        }
                    },
                    actions = {
                        if (messages.isNotEmpty()) {
                            IconButton(onClick = { showClearConfirm = true }) {
                                Icon(Icons.Default.Delete, contentDescription = text.aiClearHistory)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = if (liquidGlass) Color.Transparent
                        else MaterialTheme.colorScheme.surface,
                    ),
                )
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // 0.2.61：输入框变玻璃胶囊（开着时包 LiquidGlassBox、容器色透明；
                    // 关着时 LiquidGlassBox 只剩普通 Box，TextField 与原来一样）。
                    LiquidGlassBox(
                        hazeState = hazeState,
                        enabled = liquidGlass,
                        blurEnabled = !powerSaver,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        TextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            placeholder = { Text(text.aiInputHint) },
                            singleLine = false,
                            maxLines = 5,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            shape = RoundedCornerShape(24.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = if (liquidGlass) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = if (liquidGlass) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = send,
                        enabled = input.isNotBlank() && !sending,
                        modifier = Modifier.size(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(
                            Icons.Default.Send,
                            contentDescription = text.send,
                            tint = Color.White,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (!keyPresent) {
                // 没填当前供应商的 Key：明确提示 + 两个入口（去设置 / 去获取 Key）。
                // 0.2.61：提示卡片变玻璃卡片（开着时包 LiquidGlassBox、底色透明；
                // 关着时 LiquidGlassBox 只剩普通 Box，卡片与原来一样）。
                LiquidGlassBox(
                    hazeState = hazeState,
                    enabled = liquidGlass,
                    blurEnabled = !powerSaver,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (liquidGlass) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                            .padding(16.dp),
                    ) {
                        Text(
                            text.aiNoKeyHint,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(modifier = Modifier.padding(top = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenAiSettings) {
                                Text(text.aiGoSettings)
                            }
                            Button(onClick = { openLink(context, provider.keyUrl, true) }) {
                                Text(text.aiGetKey)
                            }
                        }
                    }
                }
            }
            if (messages.isEmpty() && keyPresent) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text.aiInputHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .then(if (liquidGlass) Modifier.haze(hazeState) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(messages.size) { idx ->
                        val msg = messages[idx]
                        val isUser = msg.role == "user"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                        ) {
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(0.85f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isUser) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (sending) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text.aiThinking,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            // 0.2.61：清空确认弹窗铺玻璃（容器半透明 + 窗口背后模糊，只在开关开着时）。
            containerColor = if (liquidGlass) glassDialogContainerColor(isDark)
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(text.aiClearHistory) },
            text = {
                if (liquidGlass) DialogBlurBehindEffect()
                Text(text.aiClearConfirm)
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    messages = emptyList()
                    scope.launch(Dispatchers.IO) { historyStore.clear() }
                }) { Text(text.delete) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(text.cancel) }
            },
        )
    }
}
