package com.chan.telepilot.ai

/**
 * 智能体回复协议（0.2.77，照 TerShell 0.14.5 的 AgentProtocol 口径，
 * 命令换成 Telegram 工具调用）。
 *
 * 模型每轮只回其中一种指令：
 * - TOOL: <工具名> <JSON 参数>：下一步要执行的工具调用（单行、单工具）。
 * - DONE: <中文总结>：任务结束，中文汇报。
 * - 别的：没解析到指令——原文当思考过程展示，循环再问模型要一步，
 *   连续两次 Unclear 整轮停掉（见 AgentRunner）。
 *
 * 解析规则：去 ``` 围栏行后，取最后一个 `TOOL: ...` / `DONE: ...` 行
 * 当指令（模型偶尔一轮写多条时以最后一条为准），之前的文本当思考过程。
 * `TOOL:` 后面是“工具名 + JSON 参数”，JSON 写在下一行也认。
 * 指令关键字大小写不敏感。
 */
sealed class AgentDirective {
    class Tool(val name: String, val argsJson: String) : AgentDirective()
    class Done(val summary: String) : AgentDirective()
    class Unclear(val text: String) : AgentDirective()
}

object AgentProtocol {
    /** 单轮智能体最多走多少步（0.14.5 同口径）：超了停下来汇报，不无限循环。 */
    const val MAX_STEPS = 20

    /** 同一个工具调用失败最多重试几次（0.14.5 同口径）：初次 + 2 次重试 = 最多 3 次。 */
    const val MAX_RETRIES_PER_TOOL = 2

    /** 每步工具结果进上下文的上限：超了只留前部，防上下文爆炸。 */
    const val MAX_TOOL_OUTPUT_CHARS = 4000

    /** 发给模型的历史上限（0.14.5 同口径）：系统提示词 + 最近 12 条消息。 */
    const val MAX_HISTORY_MESSAGES = 12

    private val DIRECTIVE_RE = Regex("^(TOOL|DONE):\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val PLAN_LINE_RE = Regex("^\\s*\\d+[.、)]\\s+(.+)$")
    private val THINK_PREFIX_RE = Regex("^THINK:\\s*", RegexOption.IGNORE_CASE)

    /** 解析模型回复：返回（思考文本，指令）。 */
    fun parseReply(raw: String): Pair<String, AgentDirective> {
        val lines = raw.lines()
            .map { it.trimEnd() }
            .filter { val t = it.trim(); t != "```" && !t.startsWith("```") }
        var directive: AgentDirective? = null
        var directiveLine = -1
        for (i in lines.indices) {
            val t = lines[i].trim()
            val m = DIRECTIVE_RE.matchEntire(t) ?: continue
            val kind = m.groupValues[1].uppercase()
            var rest = m.groupValues[2].trim()
            if (kind == "TOOL" && !rest.startsWith("{") && i + 1 < lines.size) {
                // JSON 参数写在下一行也认（工具名在 TOOL: 行，JSON 在下一行）。
                val next = lines[i + 1].trim()
                if (next.startsWith("{")) rest = "$rest $next"
            }
            directiveLine = i
            directive = if (kind == "TOOL") {
                val name = rest.substringBefore(" ").trim().lowercase()
                val args = rest.substringAfter(" ", "").trim()
                AgentDirective.Tool(name, args)
            } else {
                AgentDirective.Done(rest)
            }
            // 指令行之后若还有内容（模型多写了一段），不认——只取最后一条指令。
        }
        val d = directive
        if (d == null || (d is AgentDirective.Tool && d.name.isBlank())) {
            val text = lines.joinToString("\n").trim()
            return text to AgentDirective.Unclear(text)
        }
        val think = lines.subList(0, directiveLine)
            .joinToString("\n") { THINK_PREFIX_RE.replace(it.trim(), "") }
            .trim()
        return think to d
    }

    /** 从思考文本里抽计划步骤（首轮回复的编号列表，如 "1. 查未读"）。 */
    fun extractPlan(think: String): List<String> =
        think.lines().mapNotNull { line ->
            PLAN_LINE_RE.matchEntire(line.trim())?.groupValues?.get(1)?.trim()
                ?.takeIf { it.isNotEmpty() }
        }

    /**
     * 智能体系统提示词（0.2.77）：只允许用下面白名单工具，禁止删消息/退群/
     * 踢人/改群设置/读发验证码——执行器也会硬编码白名单校验（见 AgentSafety），
     * 提示词与执行器两道关，命中禁令直接整轮停掉、不问批准。
     * 只走当前账号，不跨号操作。
     */
    fun agentSystemPrompt(): String =
        "你是 CianGram 里的 AI 智能体，帮用户在 Telegram 上办事。" +
            "用户用中文说目标，你一步步做，每轮只做一个工具调用，最后用中文汇报结果。\n" +
            "回复格式（严格遵守）：\n" +
            "- 首轮：先写简短的中文编号计划（如 1. 查未读 2. 标已读），然后单独一行写第一个工具调用：TOOL: <工具名> <JSON 参数>\n" +
            "- 收到每步工具结果后：可以写一句简短的中文思路，然后恰好一行：TOOL: <下一步工具名> <JSON 参数> 或 DONE: <中文总结>\n" +
            "- 每轮恰好一行 TOOL: 或 DONE:，不要多写，不要用 markdown 代码围栏包工具调用。\n" +
            "可用工具（只允许用这些，别无其他）：\n" +
            "- search_chats {\"query\": \"关键词\"}：按名字搜对话，返回标题与 id\n" +
            "- search_messages {\"chat\": \"对话标题或 id\", \"query\": \"关键词\"}：在某个对话里搜消息\n" +
            "- unread_summary {}：汇总哪些对话有未读、各多少条\n" +
            "- recent_messages {\"chat\": \"对话标题或 id\", \"limit\": 30}：读某对话最近的消息（再用 DONE 总结出来）\n" +
            "- sender_messages {\"chat\": \"对话标题或 id\", \"user\": \"人名或 @用户名\"}：找某人在某群里的发言\n" +
            "- send_message {\"chat\": \"对话标题或 id\", \"text\": \"要发的内容\"}：发文字消息（需用户批准）\n" +
            "- mute_chat {\"chat\": \"对话标题或 id\", \"mute\": true}：静音，mute=false 取消静音（需用户批准）\n" +
            "- pin_chat {\"chat\": \"对话标题或 id\", \"pin\": true}：置顶，pin=false 取消置顶（需用户批准）\n" +
            "- mark_read {\"chat\": \"对话标题或 id\"}：标已读（需用户批准）\n" +
            "- archive_chat {\"chat\": \"对话标题或 id\", \"archive\": true}：归档，archive=false 取消归档（需用户批准）\n" +
            "规则：\n" +
            "- 只读工具自动执行；发消息/静音/置顶/标已读/归档执行前会先问用户批准，被拒绝就换个办法或用 DONE 汇报。\n" +
            "- 对话用标题或 id 指代；标题可能有重名，先搜到再确认，拿不准就问用户，不要猜。\n" +
            "- 绝对禁止：删消息、退群、踢人、改群设置、读验证码、发验证码、碰登录验证码对话。" +
            "如果目标要求这些，直接用 DONE 说明办不了，不要尝试别的工具绕过去。\n" +
            "- 只操作当前登录的账号，不要跨账号。\n" +
            "- 工具失败时看返回的原因换个办法，最多重试同一调用 2 次，之后换方法或用 DONE 汇报现状。\n" +
            "- 不要编造对话、消息或数字，只说工具实际返回的内容；不知道就直说不知道。"
}

/**
 * 工具安全分类（0.2.77，照 TerShell 0.14.5 的 AgentSafety 口径，
 * 分类对象从 shell 命令换成工具调用）。
 *
 * - 白名单：只有 [READ_ONLY_TOOLS] 与 [WRITE_TOOLS] 里的工具能跑，
 *   别的工具名一律是禁令，命中即整轮停掉，连批准都不问。
 * - 写操作（发消息/静音/置顶/标已读/归档）执行前先停下来等用户点“批准”；
 *   只读工具自动跑。
 * - 禁令词：参数里出现删消息/退群/踢人/验证码这类词也直接整轮停掉——
 *   模型不许用“发消息”之类的合法工具名包装被禁的操作（比如把验证码
 *   当消息内容发出去）。
 */
object AgentSafety {
    /** 只读工具：自动跑，不问批准。 */
    val READ_ONLY_TOOLS = setOf(
        "search_chats",
        "search_messages",
        "unread_summary",
        "recent_messages",
        "sender_messages",
    )

    /** 写操作工具：执行前必须弹批准卡，用户点了才跑。 */
    val WRITE_TOOLS = setOf(
        "send_message",
        "mute_chat",
        "pin_chat",
        "mark_read",
        "archive_chat",
    )

    val ALL_TOOLS = READ_ONLY_TOOLS + WRITE_TOOLS

    fun isWriteTool(name: String): Boolean = name in WRITE_TOOLS

    /** 参数里的禁令词（命中即整轮停掉）：删消息/退群/踢人/验证码相关。 */
    private val FORBIDDEN_ARG_WORDS = listOf(
        "验证码", "verification code", "login code", "登录码",
        "删消息", "删除消息", "删掉消息", "撤回消息",
        "退群", "退出群", "踢人", "踢出",
    )

    /** 是不是禁令调用：未知工具，或参数里带禁令词。 */
    fun isForbiddenCall(name: String, argsJson: String): Boolean {
        if (name !in ALL_TOOLS) return true
        val hay = argsJson.lowercase()
        return FORBIDDEN_ARG_WORDS.any { hay.contains(it.lowercase()) }
    }
}
