package com.chan.telepilot.ai

import android.content.Context
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import com.chan.telepilot.tdlib.TdLibClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 智能体会话状态持有者（0.2.77，照 TerShell 0.14.5 的 AgentSession 口径）：
 * AgentScreen 只订阅 [state] 做展示，所有循环逻辑在 AgentRunner 里。
 *
 * - start(goal)：建 ChatRepository + AgentRunner，跑一轮；跑完关仓库。
 * - 批准：Runner 的 requestApproval 挂起等 [approve]/[reject]；
 *   批准卡由界面按 [UiState.approval] 弹出。
 * - cancel()：Runner 置位 + 取消协程，两条路都以 Stopped 收尾。
 * - close()：界面销毁时调，停掉进行中的轮次、关仓库。
 */
class AgentSession(
    context: Context,
    private val client: TdLibClient,
    private val settings: SettingsStore,
) {
    enum class RunStatus { Idle, Running, WaitingApproval, Done, Failed, Stopped }

    enum class StepStatus { Pending, Running, WaitingApproval, Done, Failed, Rejected }

    data class StepUi(
        val step: Int,
        val tool: String,
        val desc: String,
        val status: StepStatus,
        val output: String = "",
    )

    data class ApprovalRequest(val step: Int, val desc: String)

    data class UiState(
        val status: RunStatus = RunStatus.Idle,
        val plan: List<String> = emptyList(),
        val steps: List<StepUi> = emptyList(),
        val report: String? = null,
        val failure: AgentEvent.Failed? = null,
        val stoppedSteps: Int = 0,
        val providerUsed: String? = null,
        val approval: ApprovalRequest? = null,
        /** 第三备用 Cloudflare 是否配好（Token + Account ID 齐全）；未配好时
         *  失败卡上给一句可见提示。默认 true：没跑过就不提示。 */
        val cloudflareConfigured: Boolean = true,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val keyStore = AiKeyStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var runJob: Job? = null
    private var runner: AgentRunner? = null
    private var repository: ChatRepository? = null
    private var approvalDeferred: kotlinx.coroutines.CompletableDeferred<Boolean>? = null

    fun start(goal: String) {
        val trimmed = goal.trim()
        if (trimmed.isEmpty()) return
        if (_state.value.status == RunStatus.Running ||
            _state.value.status == RunStatus.WaitingApproval
        ) {
            return
        }
        _state.value = UiState(status = RunStatus.Running)
        val repo = ChatRepository(client)
        repository = repo
        val agentRunner = AgentRunner(
            executor = AgentToolExecutor(repo),
            keyStore = keyStore,
            cloudflareAccountId = settings.cloudflareAccountId.value,
            onEvent = { event -> handleEvent(event) },
            requestApproval = { step, desc -> waitApproval(step, desc) },
        )
        runner = agentRunner
        runJob = scope.launch {
            try {
                // 0.2.77.1：跑之前先确认第三备用配没配好（Token + Account ID 齐全），
                // 失败卡上没配好就提示；填了但没点保存也算没配好。
                val cfConfigured = withContext(Dispatchers.IO) {
                    keyStore.getCloudflareToken() != null
                } && settings.cloudflareAccountId.value.isNotBlank()
                _state.update { it.copy(cloudflareConfigured = cfConfigured) }
                agentRunner.run(trimmed)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                CrashLogger.log("Agent session failed err=${e.javaClass.simpleName}")
                _state.update {
                    it.copy(
                        status = RunStatus.Failed,
                        failure = AgentEvent.Failed(
                            AgentFailureKind.LlmError,
                            detail = e.message ?: e.javaClass.simpleName,
                        ),
                    )
                }
            } finally {
                repo.close()
                repository = null
                runner = null
            }
        }
    }

    fun approve() {
        approvalDeferred?.complete(true)
        approvalDeferred = null
        _state.update { it.copy(status = RunStatus.Running, approval = null) }
    }

    fun reject() {
        approvalDeferred?.complete(false)
        approvalDeferred = null
        _state.update { it.copy(status = RunStatus.Running, approval = null) }
    }

    fun cancel() {
        runner?.cancel()
        runJob?.cancel()
    }

    fun close() {
        cancel()
        repository?.close()
        repository = null
        scope.cancel()
    }

    private suspend fun waitApproval(step: Int, desc: String): Boolean {
        val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
        approvalDeferred = deferred
        _state.update {
            it.copy(
                status = RunStatus.WaitingApproval,
                approval = ApprovalRequest(step, desc),
            )
        }
        return try {
            deferred.await()
        } finally {
            if (approvalDeferred == deferred) approvalDeferred = null
        }
    }

    private fun handleEvent(event: AgentEvent) {
        when (event) {
            is AgentEvent.ProviderUsed -> _state.update {
                it.copy(providerUsed = event.displayName)
            }
            is AgentEvent.Thinking -> {
                // 思考文本只进计划提取（Plan 事件），界面不单列一行。
            }
            is AgentEvent.Plan -> _state.update { it.copy(plan = event.steps) }
            is AgentEvent.StepStart -> _state.update { state ->
                val step = StepUi(
                    step = event.step,
                    tool = event.tool,
                    desc = event.desc,
                    status = if (event.needsApproval) StepStatus.WaitingApproval else StepStatus.Running,
                )
                state.copy(steps = state.steps + step)
            }
            is AgentEvent.StepResult -> _state.update { state ->
                val steps = state.steps.map { s ->
                    if (s.step == event.step) {
                        s.copy(
                            status = if (event.success) StepStatus.Done else StepStatus.Failed,
                            output = event.output,
                        )
                    } else {
                        s
                    }
                }
                state.copy(steps = steps, status = RunStatus.Running)
            }
            is AgentEvent.ApprovalRejected -> _state.update { state ->
                val steps = state.steps.map { s ->
                    if (s.step == event.step) s.copy(status = StepStatus.Rejected) else s
                }
                state.copy(steps = steps, status = RunStatus.Running, approval = null)
            }
            is AgentEvent.Done -> _state.update {
                it.copy(status = RunStatus.Done, report = event.summary)
            }
            is AgentEvent.Failed -> _state.update {
                it.copy(status = RunStatus.Failed, failure = event)
            }
            is AgentEvent.Stopped -> _state.update {
                it.copy(status = RunStatus.Stopped, stoppedSteps = event.stepsDone)
            }
        }
    }
}
