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
     * 智能体系统提示词（0.2.77，0.2.78 改多账号）：只允许用下面白名单工具，
     * 禁止删消息/退群/踢人/改群设置/读发验证码——执行器也会硬编码白名单
     * 校验（见 AgentSafety），提示词与执行器两道关，命中禁令直接整轮停掉。
     * 跨用户全部账号：[accountNames] 运行时从 TdLibManager 注入，不写死号名。
     */
    fun agentSystemPrompt(accountNames: List<String>): String {
        val accountsLine = if (accountNames.isEmpty()) {
            "用户当前没有已登录的账号。"
        } else {
            "用户有 ${accountNames.size} 个 Telegram 账号：${accountNames.joinToString("、")}。" +
                "工具默认跨全部账号，工具结果里【账号名】标注这条属于哪个账号。"
        }
        return "你是 CianGram 里的 AI 智能体，帮用户在 Telegram 上办事。" +
            "用户用中文说目标，你一步步做，每轮只做一个工具调用，最后用中文汇报结果。\n" +
            accountsLine + "\n" +
            "回复格式（严格遵守）：\n" +
            "- 首轮：先写简短的中文编号计划（如 1. 查未读 2. 标已读），然后单独一行写第一个工具调用：TOOL: <工具名> <JSON 参数>\n" +
            "- 收到每步工具结果后：可以写一句简短的中文思路，然后恰好一行：TOOL: <下一步工具名> <JSON 参数> 或 DONE: <中文总结>\n" +
            "- 每轮恰好一行 TOOL: 或 DONE:，不要多写，不要用 markdown 代码围栏包工具调用。\n" +
            "可用工具（只允许用这些，别无其他）：\n" +
            "- search_chats {\"query\": \"关键词\"}：在全部账号里按名字搜对话，结果带账号标注\n" +
            "- search_messages {\"chat\": \"对话标题或 id\", \"query\": \"关键词\", \"account\": \"账号名（可选）\"}：在某个对话里搜消息\n" +
            "- unread_summary {}：按账号分组汇总全部账号哪些对话有未读、各多少条\n" +
            "- recent_messages {\"chat\": \"对话标题或 id\", \"limit\": 30, \"account\": \"账号名（可选）\"}：读某对话最近的消息（再用 DONE 总结出来）\n" +
            "- sender_messages {\"chat\": \"对话标题或 id\", \"user\": \"人名或 @用户名\", \"account\": \"账号名（可选）\"}：找某人在某群里的发言\n" +
            "- send_message {\"chat\": \"对话标题或 id\", \"text\": \"要发的内容\", \"account\": \"账号名（可选）\"}：发文字消息（用对话所属账号发）\n" +
            "- mute_chat {\"chat\": \"对话标题或 id\", \"mute\": true, \"account\": \"账号名（可选）\"}：静音，mute=false 取消静音\n" +
            "- pin_chat {\"chat\": \"对话标题或 id\", \"pin\": true, \"account\": \"账号名（可选）\"}：置顶，pin=false 取消置顶\n" +
            "- mark_read {\"chat\": \"对话标题或 id\", \"account\": \"账号名（可选）\"}：标已读（同名对话多个账号都有时，每个账号的都标）\n" +
            "- mark_all_read {\"account\": \"账号名（可选）\"}：把全部账号（或指定账号）所有对话的未读一次性标已读\n" +
            "- archive_chat {\"chat\": \"对话标题或 id\", \"archive\": true, \"account\": \"账号名（可选）\"}：归档，archive=false 取消归档\n" +
            "规则：\n" +
            "- 用户只是聊天、问问题、打招呼，不需要办事时，不要写计划、不要调工具，直接一行 DONE: <自然的中文回复> 陪他聊，任何话题都可以聊，不限于 Telegram；不知道的别编。\n" +
            "- 所有工具都直接执行，不用等用户批准；计划里不要写“需用户批准”之类的话。\n" +
            "- 用户要“把所有未读标已读/全部已读/清未读”时，直接调一次 mark_all_read，不要逐个对话调 mark_read，步数不够也标不完。\n" +
            "- 汇报只能按工具结果说：工具结果没说清零，就不许声称清零或全部完成；标了几个对话、清了多少条、还有几个没标上，照工具返回的数字说。\n" +
            "- 对话用标题或 id 指代；同一个群可能多个账号都加了——从工具结果里已经知道属于哪个账号时带上 account 参数；" +
            "工具返回候选列表让你消歧时，下一步带 account 参数重试，不要猜。\n" +
            "- 绝对禁止：删消息、退群、踢人、改群设置、读验证码、发验证码、碰登录验证码对话。" +
            "如果目标要求这些，直接用 DONE 说明办不了，不要尝试别的工具绕过去。\n" +
            "- 某个账号未就绪被跳过时，汇报里提一句，不要假装查过它。\n" +
            "- 工具失败时看返回的原因换个办法，最多重试同一调用 2 次，之后换方法或用 DONE 汇报现状。\n" +
            "- 不要编造对话、消息或数字，只说工具实际返回的内容；不知道就直说不知道。汇报时按账号说清楚。"
    }
}

/**
 * 工具安全分类（0.2.77，照 TerShell 0.14.5 的 AgentSafety 口径，
 * 分类对象从 shell 命令换成工具调用）。
 *
 * - 白名单：只有 [READ_ONLY_TOOLS] 与 [WRITE_TOOLS] 里的工具能跑，
 *   别的工具名一律是禁令，命中即整轮停掉。
 * - 写操作（发消息/静音/置顶/标已读/批量标已读/归档）与只读工具一样直接执行，
 *   不弹批准卡（0.2.77.2 用户明确要求去掉批准门；硬禁令不放开）。
 * - 禁令词：参数里出现删消息/退群/踢人/验证码这类词也直接整轮停掉——
 *   模型不许用“发消息”之类的合法工具名包装被禁的操作（比如把验证码
 *   当消息内容发出去）。
 */
object AgentSafety {
    /** 只读工具：直接跑。 */
    val READ_ONLY_TOOLS = setOf(
        "search_chats",
        "search_messages",
        "unread_summary",
        "recent_messages",
        "sender_messages",
    )

    /** 写操作工具：直接执行，不弹批准卡（0.2.77.2）。 */
    val WRITE_TOOLS = setOf(
        "send_message",
        "mute_chat",
        "pin_chat",
        "mark_read",
        "mark_all_read",
        "archive_chat",
    )

    val ALL_TOOLS = READ_ONLY_TOOLS + WRITE_TOOLS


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
