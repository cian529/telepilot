package com.chan.telepilot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chan.telepilot.ai.AgentEvent
import com.chan.telepilot.ai.AgentAttempt
import com.chan.telepilot.ai.AgentFailureKind
import com.chan.telepilot.ai.AgentSession
import com.chan.telepilot.ai.AiError
import com.chan.telepilot.ai.AiProvider
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.TdLibClient

/**
 * AI 智能体页（0.2.77，照 TerShell 0.14.5 智能体模式，操作对象换成 Telegram 聊天）。
 *
 * - 输入框中文说目标 → 显示计划 → 步骤列表（每步状态：待执行/执行中/完成/
 *   失败/待批准/已拒绝）→ 写操作弹批准卡（批准/拒绝）→ 执行后中文汇报；
 *   随时可点顶栏“停止”。
 * - 最多 20 步，同一操作失败最多重试 2 次（AgentRunner 里控制）。
 * - 本版不要玻璃效果：不用 Haze、不碰 hazeChild，标准 Material 3 界面。
 * - 失败写 CrashLogger 诊断日志（AgentRunner / AgentToolExecutor 里记），
 *   失败在界面上也可见（步骤标失败 + 原因，汇报区写清楚）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentScreen(
    client: TdLibClient,
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenAiSettings: () -> Unit = {},
) {
    val text = rememberAppText(settings)
    val context = LocalContext.current
    val session = remember(client) { AgentSession(context, client, settings) }
    DisposableEffect(session) { onDispose { session.close() } }
    val state by session.state.collectAsState()
    var input by remember { mutableStateOf("") }

    val running = state.status == AgentSession.RunStatus.Running ||
        state.status == AgentSession.RunStatus.WaitingApproval
    val subtitle = state.providerUsed?.let { provider ->
        text.agentProviderUsed.format(provider)
    } ?: text.agentSubtitle

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text.agentTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = text.back)
                    }
                },
                actions = {
                    if (running) {
                        TextButton(onClick = { session.cancel() }) {
                            Text(text.agentStop)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(text.agentGoalHint) },
                    enabled = !running,
                    singleLine = false,
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val goal = input.trim()
                        if (goal.isNotEmpty() && !running) {
                            input = ""
                            session.start(goal)
                        }
                    },
                    enabled = input.isNotBlank() && !running,
                ) {
                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = text.agentStart,
                        tint = if (input.isNotBlank() && !running) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            if (state.plan.isEmpty() && state.steps.isEmpty() && state.report == null &&
                state.failure == null && state.status == AgentSession.RunStatus.Idle
            ) {
                item {
                    Text(
                        text = text.agentSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            if (state.plan.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = text.agentPlan,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            for ((index, step) in state.plan.withIndex()) {
                                Text(
                                    text = "${index + 1}. $step",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (running && state.steps.isEmpty()) {
                item {
                    Text(
                        text = text.agentRunning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            items(state.steps, key = { it.step }) { step ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier.padding(top = 6.dp).size(10.dp)
                            .clip(CircleShape)
                            .background(stepStatusColor(step.status)),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${step.step}. ${step.desc}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stepStatusText(text, step.status),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (step.output.isNotBlank() &&
                            (step.status == AgentSession.StepStatus.Done ||
                                step.status == AgentSession.StepStatus.Failed)
                        ) {
                            Text(
                                text = step.output,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
            val report = state.report
            if (report != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = text.agentReport,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = report, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            val failure = state.failure
            if (failure != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = agentFailureText(text, failure),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            if (failure.kind == AgentFailureKind.NoProvider) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(onClick = onOpenAiSettings) {
                                    Text(text.aiAssistant)
                                }
                            }
                            // 0.2.77.1：第三备用 Cloudflare 没配好时给一句可见提示
                            // （不是报错，只告诉用户这家没配；填了但没点保存也算没配）。
                            if (!state.cloudflareConfigured &&
                                (failure.kind == AgentFailureKind.LlmError ||
                                    failure.kind == AgentFailureKind.NoProvider)
                            ) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = text.agentCfNotConfigured,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }
            if (state.status == AgentSession.RunStatus.Stopped) {
                item {
                    Text(
                        text = "${text.agentStopped}（${text.agentStepDone} ${state.stoppedSteps}）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // 写操作批准卡：批准才执行，拒绝就让模型换办法；点外面/返回键不关，
    // 必须明确点批准或拒绝（避免误触把写操作放过去）。
    val approval = state.approval
    if (approval != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(text.agentApprovalTitle) },
            text = { Text(approval.desc) },
            confirmButton = {
                TextButton(onClick = { session.approve() }) {
                    Text(text.agentApprove)
                }
            },
            dismissButton = {
                TextButton(onClick = { session.reject() }) {
                    Text(text.agentReject)
                }
            },
        )
    }
}

/** 步骤状态点的颜色（0.2.77）：待执行灰、执行中蓝、待批准黄、完成绿、失败红、已拒绝灰。 */
private fun stepStatusColor(status: AgentSession.StepStatus): Color = when (status) {
    AgentSession.StepStatus.Pending -> Color(0xFF8A8A8A)
    AgentSession.StepStatus.Running -> Color(0xFF5288C1)
    AgentSession.StepStatus.WaitingApproval -> Color(0xFFFBBF24)
    AgentSession.StepStatus.Done -> Color(0xFF34C759)
    AgentSession.StepStatus.Failed -> Color(0xFFF87171)
    AgentSession.StepStatus.Rejected -> Color(0xFF8A8A8A)
}

/** 步骤状态文字（AppText 对照表）。 */
private fun stepStatusText(text: AppText, status: AgentSession.StepStatus): String = when (status) {
    AgentSession.StepStatus.Pending -> text.agentStepPending
    AgentSession.StepStatus.Running -> text.agentStepRunning
    AgentSession.StepStatus.WaitingApproval -> text.agentStepWaitingApproval
    AgentSession.StepStatus.Done -> text.agentStepDone
    AgentSession.StepStatus.Failed -> text.agentStepFailed
    AgentSession.StepStatus.Rejected -> text.agentStepRejected
}

/** 整轮失败的原因文案（按分类取 AppText；LLM 调用失败复用 0.2.40 的翻译）。
 *  0.2.77.1：记了最后一次报错的供应商就写明是哪家 + 状态码
 *  （如“Groq 返回错误 (404)”），而不是通用的“服务器返回错误 (404)”；
 *  非 HTTP 错（超时/没网等）写“供应商：原因”。第二行是完整链路
 *  （如“Groq 404 / Gemini 404 / 未试 Cloudflare”），两家都挂时
 *  也能看出是哪一环、哪家根本没试。 */
private fun agentFailureText(text: AppText, failure: AgentEvent.Failed): String = when (failure.kind) {
    AgentFailureKind.NoProvider -> text.agentNoProvider
    AgentFailureKind.Forbidden -> text.agentForbidden
    AgentFailureKind.MaxSteps -> text.agentMaxSteps
    AgentFailureKind.NoDirective -> text.agentNoDirective
    AgentFailureKind.LlmError -> failure.error?.let { err ->
        val providerName = failure.providerId?.let { providerDisplayName(it) }
        val main = if (providerName == null) {
            aiErrorText(text, err)
        } else if (err.error == AiError.HttpError && err.detail.isNotBlank()) {
            text.agentProviderHttpError.format(providerName, err.detail)
        } else {
            "$providerName：${aiErrorText(text, err)}"
        }
        val chain = if (failure.attempts.isNotEmpty()) {
            "\n" + agentAttemptChainText(text, failure.attempts)
        } else {
            ""
        }
        main + chain
    } ?: text.agentNoProvider
}

/** fallback 整条链路一行字：试过失败写“供应商 状态码”，没试写“未试 供应商”。 */
private fun agentAttemptChainText(text: AppText, attempts: List<AgentAttempt>): String =
    attempts.joinToString(" / ") { a ->
        when {
            a.skippedReason != null -> text.agentAttemptNotTried.format(a.displayName)
            a.detail.isNotBlank() -> "${a.displayName} ${a.detail}"
            else -> "${a.displayName} ${text.agentStepFailed}"
        }
    }

/** 供应商 id（groq/gemini/cloudflare）转界面显示名。 */
private fun providerDisplayName(id: String): String = when (id) {
    "cloudflare" -> "Cloudflare"
    else -> AiProvider.fromId(id).displayName
}
