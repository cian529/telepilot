package com.chan.telepilot.ai

import com.chan.telepilot.diagnostics.CrashLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

/**
 * 智能体运行中产生的事件（0.2.77，照 TerShell 0.14.5 的 AgentEvent 口径）：
 * AgentSession 收了转成界面状态，界面只做展示，不参与循环逻辑。
 */
sealed interface AgentEvent {
    /** 实际由哪家供应商回答（首家失败自动换备用时再发一次）。 */
    data class ProviderUsed(val displayName: String) : AgentEvent

    /** 模型的思考/说明文本（指令行之前的内容）。 */
    data class Thinking(val text: String) : AgentEvent

    /** 首轮计划（思考文本里的编号列表）。 */
    data class Plan(val steps: List<String>) : AgentEvent

    /** 一步工具调用即将执行（写操作此时已拿到批准才发此事件）。 */
    data class StepStart(val step: Int, val tool: String, val desc: String, val needsApproval: Boolean) : AgentEvent

    /** 一步工具调用的执行结果（output 已截断）。 */
    data class StepResult(val step: Int, val tool: String, val output: String, val success: Boolean) : AgentEvent

    /** 用户拒绝了一个写操作：循环继续，模型换个办法。 */
    data class ApprovalRejected(val step: Int, val tool: String) : AgentEvent

    /** 任务完成：中文总结。 */
    data class Done(val summary: String) : AgentEvent

    /** 任务失败：原因分类 + 细节（界面按分类取 AppText 文案展示）。
     *  providerId：最后一次报错的供应商 id（groq/gemini/cloudflare）；
     *  attempts：整条 fallback 链每家的结果（界面显示完整链路用）。 */
    data class Failed(
        val kind: AgentFailureKind,
        val error: AiOutcome.Err? = null,
        val detail: String = "",
        val providerId: String? = null,
        val attempts: List<AgentAttempt> = emptyList(),
    ) : AgentEvent

    /** 用户点了停止：stepsDone 是已执行完的步数。 */
    data class Stopped(val stepsDone: Int) : AgentEvent
}

/** fallback 链里一家供应商的结果（0.2.77.1，报错显示完整链路用）：
 * 试过失败记 error + detail（如 404）；没试过记 skippedReason
 * （no_key / no_token / no_account_id）。 */
data class AgentAttempt(
    val providerId: String,
    val displayName: String,
    val error: AiError? = null,
    val detail: String = "",
    val skippedReason: String? = null,
)

/** 智能体整轮失败的原因分类（界面按这个取文案，见 AgentScreen）。 */
enum class AgentFailureKind {
    NoProvider,
    LlmError,
    Forbidden,
    MaxSteps,
    NoDirective,
}

/**
 * 智能体循环引擎（0.2.77，照 TerShell 0.14.5 的 AgentRunner 口径，
 * 执行对象从 shell 命令换成 Telegram 工具调用）。
 *
 * - 供应商固定顺位 Groq → Gemini → Cloudflare（0.14.5 用户定的免费顺位；
 *   哪家没填 key 就跳过，首家失败自动换下一家；Cloudflare 还要填 Account ID）。
 * - 写操作执行前调 [requestApproval] 等用户点批准；只读工具自动跑；
 *   禁止调用（未知工具 / 参数带禁令词）直接停轮，不问批准。
 * - 每步上限 [AgentProtocol.MAX_STEPS] 步；同一工具调用失败满 3 次
 *   （初次 + 2 次重试）就告诉模型别再重复。
 * - 停止：[cancel] 置位 + 调用方取消协程，两条路都以 Stopped 事件收尾。
 */
class AgentRunner(
    private val executor: AgentToolExecutor,
    private val keyStore: AiKeyStore,
    private val cloudflareAccountId: String,
    private val onEvent: (AgentEvent) -> Unit,
    private val requestApproval: suspend (step: Int, desc: String) -> Boolean,
) {
    private val cancelled = AtomicBoolean(false)
    private var lastProviderUsed: String? = null

    fun cancel() {
        cancelled.set(true)
    }

    suspend fun run(goal: String) {
        var stepsDone = 0
        try {
            val messages = mutableListOf(
                AiChatMessage("system", AgentProtocol.agentSystemPrompt(), 0L),
                AiChatMessage("user", goal.trim(), System.currentTimeMillis()),
            )
            val failures = mutableMapOf<String, Int>()
            var planShown = false
            var unclearStreak = 0
            var round = 0
            while (stepsDone < AgentProtocol.MAX_STEPS) {
                if (cancelled.get()) {
                    onEvent(AgentEvent.Stopped(stepsDone))
                    return
                }
                coroutineContext.ensureActive()
                round++
                val result = chatWithFallback(messages, round)
                val reply = when (val r = result.outcome) {
                    is AiOutcome.Ok -> r.text
                    is AiOutcome.Err -> {
                        if (r.detail == NO_PROVIDER_DETAIL) {
                            onEvent(AgentEvent.Failed(AgentFailureKind.NoProvider, attempts = result.attempts))
                        } else {
                            CrashLogger.log("Agent run failed kind=LlmError provider=${result.lastProviderId} err=${r.error} detail=${r.detail}")
                            onEvent(AgentEvent.Failed(AgentFailureKind.LlmError, r, providerId = result.lastProviderId, attempts = result.attempts))
                        }
                        return
                    }
                }
                val (think, directive) = AgentProtocol.parseReply(reply)
                when (directive) {
                    is AgentDirective.Done -> {
                        if (think.isNotBlank()) onEvent(AgentEvent.Thinking(think))
                        onEvent(AgentEvent.Done(directive.summary.ifBlank { "已完成。" }))
                        return
                    }
                    is AgentDirective.Unclear -> {
                        unclearStreak++
                        if (think.isNotBlank()) onEvent(AgentEvent.Thinking(think))
                        if (unclearStreak >= 2) {
                            CrashLogger.log("Agent run failed kind=NoDirective")
                            onEvent(AgentEvent.Failed(AgentFailureKind.NoDirective))
                            return
                        }
                        messages += AiChatMessage("assistant", reply, System.currentTimeMillis())
                        messages += AiChatMessage(
                            "user",
                            "请按格式回一步：TOOL: <工具名> <JSON 参数> 或 DONE: <中文总结>，不要只写解释。",
                            System.currentTimeMillis(),
                        )
                        trimHistory(messages)
                        continue
                    }
                    is AgentDirective.Tool -> {
                        val name = directive.name
                        val argsJson = directive.argsJson
                        if (think.isNotBlank()) {
                            onEvent(AgentEvent.Thinking(think))
                            if (!planShown) {
                                val plan = AgentProtocol.extractPlan(think)
                                if (plan.isNotEmpty()) {
                                    onEvent(AgentEvent.Plan(plan))
                                    planShown = true
                                }
                            }
                        }
                        if (AgentSafety.isForbiddenCall(name, argsJson)) {
                            CrashLogger.log("Agent run failed kind=Forbidden tool=$name args=$argsJson")
                            onEvent(
                                AgentEvent.Failed(
                                    AgentFailureKind.Forbidden,
                                    detail = "$name $argsJson",
                                ),
                            )
                            return
                        }
                        val args = try {
                            if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
                        } catch (e: Exception) {
                            // 坏 JSON 也按 Unclear 计次（不计次会无限循环：stepsDone
                            // 不涨、while 条件永远为真；连续两次即整轮停掉）。
                            unclearStreak++
                            CrashLogger.log("Agent tool args not JSON tool=$name args=$argsJson streak=$unclearStreak")
                            if (unclearStreak >= 2) {
                                onEvent(AgentEvent.Failed(AgentFailureKind.NoDirective))
                                return
                            }
                            messages += AiChatMessage("assistant", reply, System.currentTimeMillis())
                            messages += AiChatMessage(
                                "user",
                                "工具参数不是合法 JSON（$argsJson），请按 TOOL: <工具名> <JSON 参数> 重发这一步。",
                                System.currentTimeMillis(),
                            )
                            trimHistory(messages)
                            continue
                        }
                        // JSON 合法才算一次有效指令，清掉 Unclear 计数。
                        unclearStreak = 0
                        val desc = toolDesc(name, args)
                        val needsApproval = AgentSafety.isWriteTool(name)
                        val step = stepsDone + 1
                        onEvent(AgentEvent.StepStart(step, name, desc, needsApproval))
                        if (needsApproval) {
                            val approved = requestApproval(step, desc)
                            if (cancelled.get()) {
                                onEvent(AgentEvent.Stopped(stepsDone))
                                return
                            }
                            if (!approved) {
                                onEvent(AgentEvent.ApprovalRejected(step, name))
                                messages += AiChatMessage("assistant", reply, System.currentTimeMillis())
                                messages += AiChatMessage(
                                    "user",
                                    "用户拒绝了这步操作：$desc。请换个更安全的办法继续，或用 DONE 总结当前进展。",
                                    System.currentTimeMillis(),
                                )
                                trimHistory(messages)
                                continue
                            }
                        }
                        val result = executor.execute(name, args)
                        stepsDone++
                        onEvent(AgentEvent.StepResult(step, name, result.output, result.success))
                        val callKey = "$name|$argsJson"
                        val note = if (!result.success) {
                            val n = (failures[callKey] ?: 0) + 1
                            failures[callKey] = n
                            if (n >= AgentProtocol.MAX_RETRIES_PER_TOOL + 1) {
                                "\n注意：这个操作已失败 $n 次，不要再重复同一个调用，换一种方法或用 DONE 汇报现状。"
                            } else {
                                ""
                            }
                        } else {
                            ""
                        }
                        messages += AiChatMessage("assistant", reply, System.currentTimeMillis())
                        messages += AiChatMessage(
                            "user",
                            "第 $step 步执行结果（${if (result.success) "成功" else "失败"}）：\n" +
                                "${result.output}$note\n继续：回 TOOL: <下一步工具名> <JSON 参数> 或 DONE: <中文总结>。",
                            System.currentTimeMillis(),
                        )
                        trimHistory(messages)
                    }
                }
            }
            CrashLogger.log("Agent run failed kind=MaxSteps steps=$stepsDone")
            onEvent(AgentEvent.Failed(AgentFailureKind.MaxSteps))
        } catch (e: CancellationException) {
            onEvent(AgentEvent.Stopped(stepsDone))
            throw e
        }
    }

    /**
     * 供应商顺位（0.14.5 用户定）：Groq → Gemini → Cloudflare，固定顺序；
     * 没填 key 或（Cloudflare）没填 Account ID 的跳过；一家失败换下一家，
     * 全部失败返回最后一次错误，没一家可用返回 NoProvider。
     *
     * 0.2.77.1：每家失败先原地重试一次（间隔约 1 秒，重试成功当没失败过），
     * 再换下一家；超时（Timeout）也是普通 Err，同样走重试 + 换下一家，
     * 不绕过 fallback。返回最后一次错误 + 最后一次报错的供应商 id +
     * 整条链路每家的结果（界面报错显示完整链路用；跳过的也记原因，
     * Cloudflare 跳过时明确记日志，别静默）。
     */
    private suspend fun chatWithFallback(messages: List<AiChatMessage>, round: Int): FallbackResult {
        val attempts = mutableListOf<AgentAttempt>()
        var lastErr: AiOutcome.Err? = null
        var lastProviderId: String? = null
        var triedAny = false
        val systemPrompt = messages.firstOrNull { it.role == "system" }?.content
            ?: AgentProtocol.agentSystemPrompt()
        val turns = messages.filter { it.role != "system" }
        val userText = turns.lastOrNull()?.content.orEmpty()
        val history = if (turns.size > 1) turns.dropLast(1) else emptyList()
        val bodyBytes = approxBodyBytes(messages)
        // Groq / Gemini：共用 AiChatClient（OpenAI 兼容端点）。
        for (p in listOf(AiProvider.Groq, AiProvider.Gemini)) {
            val key = keyStore.get(p)
            if (key == null) {
                attempts += AgentAttempt(p.id, p.displayName, skippedReason = "no_key")
                CrashLogger.log("Agent provider ${p.id} skipped round=$round reason=no_key")
                continue
            }
            triedAny = true
            val (r, retried) = callWithRetry { AiChatClient.chat(p, key, systemPrompt, history, userText) }
            if (r is AiOutcome.Ok) {
                emitProviderUsed(p.displayName)
                return FallbackResult(r, p.id, attempts)
            }
            val err = r as AiOutcome.Err
            lastErr = err
            lastProviderId = p.id
            attempts += AgentAttempt(p.id, p.displayName, err.error, err.detail)
            CrashLogger.log("Agent provider ${p.id} failed round=$round msgs=${messages.size} bodyBytes~$bodyBytes err=${err.error} detail=${err.detail} attempts=${if (retried) 2 else 1}")
        }
        // Cloudflare Workers AI：原生 /ai/run/ 端点，整条消息列表直发。
        // Token 和 Account ID 都填了且已保存时必须走到这里；缺任何一项
        // 明确记一条跳过日志，别静默（0.2.77.1：用户截图看着填了但可能没点保存）。
        val cfToken = keyStore.getCloudflareToken()
        if (cfToken == null) {
            attempts += AgentAttempt("cloudflare", "Cloudflare", skippedReason = "no_token")
            CrashLogger.log("Agent provider cloudflare skipped round=$round 跳过 Cloudflare：未填 Token")
        } else if (cloudflareAccountId.isBlank()) {
            attempts += AgentAttempt("cloudflare", "Cloudflare", skippedReason = "no_account_id")
            CrashLogger.log("Agent provider cloudflare skipped round=$round 跳过 Cloudflare：未填 Account ID")
        } else {
            triedAny = true
            val (r, retried) = callWithRetry { CloudflareClient.agentChat(cfToken, cloudflareAccountId, messages) }
            if (r is AiOutcome.Ok) {
                emitProviderUsed("Cloudflare")
                return FallbackResult(r, "cloudflare", attempts)
            }
            val err = r as AiOutcome.Err
            lastErr = err
            lastProviderId = "cloudflare"
            attempts += AgentAttempt("cloudflare", "Cloudflare", err.error, err.detail)
            CrashLogger.log("Agent provider cloudflare failed round=$round msgs=${messages.size} bodyBytes~$bodyBytes err=${err.error} detail=${err.detail} attempts=${if (retried) 2 else 1}")
        }
        if (!triedAny) {
            CrashLogger.log("Agent run failed kind=NoProvider")
            return FallbackResult(NoProviderOutcome, null, attempts)
        }
        return FallbackResult(lastErr ?: AiOutcome.Err(AiError.NetworkError), lastProviderId, attempts)
    }

    /** 一次 fallback 的完整结果：最终结果 + 最后报错的供应商 + 整条链路。 */
    private data class FallbackResult(
        val outcome: AiOutcome,
        val lastProviderId: String?,
        val attempts: List<AgentAttempt>,
    )

    /**
     * 单家供应商调用：失败先原地重试一次（间隔约 1 秒），只重试一次；
     * 返回结果 + 是否重试过。重试成功当没失败过（调用方不记失败日志）。
     * 取消会从 delay 里抛 CancellationException，直接向上传，不当失败。
     */
    private suspend fun callWithRetry(call: suspend () -> AiOutcome): Pair<AiOutcome, Boolean> {
        val first = call()
        if (first is AiOutcome.Ok) return first to false
        delay(RETRY_DELAY_MS)
        return call() to true
    }

    /** 请求体大概字节数（诊断用：最后一轮历史最长时，确认是不是体量问题）。 */
    private fun approxBodyBytes(messages: List<AiChatMessage>): Int {
        var bytes = 64 // JSON 骨架 + 模型名等固定开销
        for (m in messages) {
            bytes += m.content.toByteArray(Charsets.UTF_8).size + 32 // role + 标点开销
        }
        return bytes
    }

    private fun emitProviderUsed(displayName: String) {
        if (lastProviderUsed != displayName) {
            lastProviderUsed = displayName
            onEvent(AgentEvent.ProviderUsed(displayName))
        }
    }

    /** 一步工具调用给用户看的中文描述（批准卡与步骤列表用）。 */
    private fun toolDesc(name: String, args: JSONObject): String {
        val chat = args.optString("chat").takeIf { it.isNotBlank() }
        val chatSuffix = if (chat != null) "「$chat」" else ""
        return when (name) {
            "search_chats" -> "搜索对话「${args.optString("query")}」"
            "search_messages" -> "在${chatSuffix}搜「${args.optString("query")}」"
            "unread_summary" -> "汇总未读"
            "recent_messages" -> "读${chatSuffix}最近消息"
            "sender_messages" -> "找${chatSuffix}里「${args.optString("user")}」的发言"
            "send_message" -> "发消息到$chatSuffix：${args.optString("text").take(60)}"
            "mute_chat" -> (if (args.optBoolean("mute", true)) "静音" else "取消静音") + chatSuffix
            "pin_chat" -> (if (args.optBoolean("pin", true)) "置顶" else "取消置顶") + chatSuffix
            "mark_read" -> "标已读$chatSuffix"
            "archive_chat" -> (if (args.optBoolean("archive", true)) "归档" else "取消归档") + chatSuffix
            else -> "$name ${args}"
        }
    }

    /** 只留系统提示词 + 最近 N 条消息，防上下文爆炸。 */
    private fun trimHistory(messages: MutableList<AiChatMessage>) {
        val max = AgentProtocol.MAX_HISTORY_MESSAGES
        if (messages.size > 1 + max) {
            val keep = messages.takeLast(max)
            messages.clear()
            messages += AiChatMessage("system", AgentProtocol.agentSystemPrompt(), 0L)
            messages += keep
        }
    }

    companion object {
        /** 单家供应商失败后原地重试一次的间隔（0.2.77.1）。 */
        private const val RETRY_DELAY_MS = 1000L

        /** 没一家供应商可用时的标记（detail 带这个值，调用方按 NoProvider 处理）。 */
        const val NO_PROVIDER_DETAIL = "no_provider"

        /** 没一家供应商可用时的哨兵错误。 */
        val NoProviderOutcome: AiOutcome.Err = AiOutcome.Err(AiError.NetworkError, NO_PROVIDER_DETAIL)
    }
}
