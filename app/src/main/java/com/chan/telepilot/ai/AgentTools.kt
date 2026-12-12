package com.chan.telepilot.ai

import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import org.drinkless.tdlib.TdApi
import org.json.JSONObject

/**
 * 智能体一个账号的执行上下文（0.2.78）：显示名 + 该号仓库 + 就绪判断。
 * 仓库复用 TdLibManager 里已有的 Client（照统一收件箱口径），
 * 绝不新建 TDLib 实例。
 */
class AgentAccount(
    val accountId: String,
    val displayName: String,
    val repository: ChatRepository,
    val isReady: () -> Boolean,
) {
    /** 工具结果里标注账号用的短标签，如【Cian】。 */
    val label: String get() = "【$displayName】"
}

/**
 * 智能体工具执行器（0.2.77，0.2.78 改跨全部账号）：把模型发来的白名单
 * 工具调用翻译成 ChatRepository / TDLib 操作。
 *
 * - 只读与写操作（发消息/静音/置顶/标已读/归档）都直接执行，
 *   不弹批准卡（0.2.77.2 用户明确要求去掉批准门）。
 * - 跨账号：unread_summary / search_chats / mark_all_read 遍历全部
 *   已就绪账号、结果带账号标注；指名对话的工具按标题/id 跨账号解析，
 *   可带 "account" 参数（账号显示名）消歧；同名对话多个账号都有又
 *   没带 account 时返回候选列表让模型重试，绝不猜、绝不把几个号的
 *   内容全塞进历史。例外是 mark_read（0.2.78.1）：同名多账号时把
 *   每个账号的该对话都标已读——标已读无副作用，不用消歧。
 * - mark_all_read（0.2.78.1）：一次性把全部账号（或指定账号）所有
 *   对话的未读标已读。逐个对话调 mark_read 步数不够（20 步上限），
 *   几百条未读分布在几十个对话 × 4 个号，根本标不完。
 * - 只有 authState Ready 的账号参与；未就绪的号跳过并在结果里注明，
 *   不让整个工具失败。
 * - 不做：删消息、退群、踢人、改群设置——白名单里根本没有这些工具，
 *   模型发来未知工具名时 [AgentSafety.isForbiddenCall] 已在 Runner
 *   层整轮停掉，到不了这里。
 * - 绝不读/发验证码：登录验证码对话（777000）在每个账号上解析时都
 *   直接拒绝，搜对话/汇总未读/批量标已读也不会碰它。
 *
 * 返回给模型的文本要短：每条结果截断到 [AgentProtocol.MAX_TOOL_OUTPUT_CHARS]，
 * 失败也返回中文原因（不抛异常），让模型自己换办法或汇报。
 */
class AgentToolExecutor(private val accounts: List<AgentAccount>) {

    /** 一次工具调用的结果：output 是给模型看的中文文本，success 表示是否成功。 */
    data class ToolResult(val output: String, val success: Boolean)

    /** 解析到的对话 + 它所属的账号（读写都走这个账号的仓库）。 */
    private class Resolved(val account: AgentAccount, val chat: ChatItem)

    /** 对话解析结果：找到，或失败原因（找不到/同名多账号/禁碰）。 */
    private sealed interface Resolution {
        class Found(val resolved: Resolved) : Resolution
        class Failed(val message: String) : Resolution
    }

    /** 对话多账号解析结果：全部命中（每号至多一个），或失败原因。 */
    private sealed interface ResolutionAll {
        class Found(val matches: List<Resolved>) : ResolutionAll
        class Failed(val message: String) : ResolutionAll
    }

    suspend fun execute(name: String, args: JSONObject): ToolResult {
        val accountName = args.optString("account")
        val result = try {
            when (name) {
                "search_chats" -> searchChats(args.optString("query"))
                "search_messages" -> searchMessages(
                    args.optString("chat"),
                    accountName,
                    args.optString("query"),
                )
                "unread_summary" -> unreadSummary()
                "recent_messages" -> recentMessages(
                    args.optString("chat"),
                    accountName,
                    args.optInt("limit", 30),
                )
                "sender_messages" -> senderMessages(
                    args.optString("chat"),
                    accountName,
                    args.optString("user"),
                )
                "send_message" -> sendMessage(
                    args.optString("chat"),
                    accountName,
                    args.optString("text"),
                )
                "mute_chat" -> muteChat(
                    args.optString("chat"),
                    accountName,
                    args.optBoolean("mute", true),
                )
                "pin_chat" -> pinChat(
                    args.optString("chat"),
                    accountName,
                    args.optBoolean("pin", true),
                )
                "mark_read" -> markRead(args.optString("chat"), accountName)
                "mark_all_read" -> markAllRead(accountName)
                "archive_chat" -> archiveChat(
                    args.optString("chat"),
                    accountName,
                    args.optBoolean("archive", true),
                )
                else -> ToolResult("不支持的工具：$name", false)
            }
        } catch (e: Exception) {
            CrashLogger.log("Agent tool $name failed err=${e.javaClass.simpleName}")
            ToolResult("工具 $name 执行出错：${e.message ?: e.javaClass.simpleName}", false)
        }
        val output = result.output
        val trimmed = if (output.length > AgentProtocol.MAX_TOOL_OUTPUT_CHARS) {
            output.take(AgentProtocol.MAX_TOOL_OUTPUT_CHARS) + "\n（结果过长，已截断）"
        } else {
            output
        }
        return ToolResult(trimmed, result.success)
    }

    private fun readyAccounts(): List<AgentAccount> = accounts.filter { it.isReady() }

    /** 未就绪被跳过的账号注脚（没有就空串），拼在工具结果末尾。 */
    private fun skippedNote(): String {
        val skipped = accounts.filter { !it.isReady() }
        if (skipped.isEmpty()) return ""
        val names = skipped.joinToString("、") { it.displayName }
        return "\n（${names} 号未就绪已跳过）"
    }

    /** 按显示名匹配账号（先精确、再包含，大小写不敏感）；空名 = 全部账号。 */
    private fun matchAccounts(accountName: String): List<AgentAccount> {
        val q = accountName.trim()
        if (q.isEmpty()) return accounts
        val exact = accounts.filter { it.displayName.equals(q, ignoreCase = true) }
        if (exact.isNotEmpty()) return exact
        return accounts.filter { it.displayName.contains(q, ignoreCase = true) }
    }

    /**
     * 跨账号解析对话（单命中口径）：恰好一个命中才算找到，多个
     * （同名群几个号都加了）返回候选列表让模型带 account 重试。
     * mark_read 不走这里，走 [resolveChatMatches] 全标。
     */
    private suspend fun resolveChat(query: String, accountName: String): Resolution =
        when (val r = resolveChatMatches(query, accountName)) {
            is ResolutionAll.Found -> if (r.matches.size == 1) {
                Resolution.Found(r.matches[0])
            } else {
                Resolution.Failed(ambiguousText(query.trim(), r.matches))
            }
            is ResolutionAll.Failed -> Resolution.Failed(r.message)
        }

    /**
     * 跨账号解析对话（全部命中口径）：数字当 id，否则按标题找
     * （先精确、再包含、最后全局搜）。每个阶段在全部目标账号里收集
     * 命中（每号至多一个）：第一个有命中的阶段即定，返回该阶段全部
     * 命中；777000 永远滤掉，只剩它时直接拒绝。
     */
    private suspend fun resolveChatMatches(
        query: String,
        accountName: String,
    ): ResolutionAll {
        val q = query.trim()
        if (q.isEmpty()) return ResolutionAll.Failed("chat 为空，请给出对话标题或 id")
        if (q.toLongOrNull() == LOGIN_CODE_CHAT_ID) {
            return ResolutionAll.Failed("这个对话不能碰")
        }
        val targets = matchAccounts(accountName)
        if (targets.isEmpty()) {
            val names = accounts.joinToString("、") { it.displayName }
            return ResolutionAll.Failed("没有叫「$accountName」的账号，现有账号：$names")
        }
        val ready = targets.filter { it.isReady() }
        if (ready.isEmpty()) {
            val names = targets.joinToString("、") { it.displayName }
            return ResolutionAll.Failed("${names} 号未就绪，暂时操作不了")
        }

        fun decide(matches: List<Resolved>): ResolutionAll? {
            val allowed = matches.filter { it.chat.id != LOGIN_CODE_CHAT_ID }
            return when {
                allowed.isNotEmpty() -> ResolutionAll.Found(allowed)
                matches.isNotEmpty() -> ResolutionAll.Failed("这个对话不能碰")
                else -> null
            }
        }

        // 阶段一：数字 id（逐号按 id 取，列表里没有的对话也能命中）。
        q.toLongOrNull()?.let { id ->
            val matches = ready.mapNotNull { acc ->
                acc.repository.chatItem(id)?.let { Resolved(acc, it) }
            }
            decide(matches)?.let { return it }
            // id 查不到时继续按标题找（标题本身是纯数字的对话走下面）。
        }

        // 阶段二/三：标题精确、包含（每号主列表 + 归档列表，按 id 去重）。
        val perAccount = ready.map { acc ->
            val chats = (
                acc.repository.loadChatListOnce() +
                    acc.repository.loadChatListOnce(TdApi.ChatListArchive())
                ).distinctBy { it.id }
            acc to chats
        }
        fun collect(predicate: (ChatItem) -> Boolean): List<Resolved> =
            perAccount.mapNotNull { (acc, chats) ->
                chats.firstOrNull(predicate)?.let { Resolved(acc, it) }
            }
        decide(collect { it.title.equals(q, ignoreCase = true) })?.let { return it }
        decide(collect { it.title.contains(q, ignoreCase = true) })?.let { return it }

        // 阶段四：全局搜（每号取第一个命中，777000 除外）。
        val globalMatches = ready.mapNotNull { acc ->
            acc.repository.searchChatsGlobal(q)
                .firstOrNull { it.id != LOGIN_CODE_CHAT_ID }
                ?.let { Resolved(acc, it) }
        }
        decide(globalMatches)?.let { return it }

        return ResolutionAll.Failed("找不到对话：$q" + skippedNote())
    }

    /** 同名多账号时的候选列表文本：让模型下一步带 account 参数重试。 */
    private fun ambiguousText(query: String, matches: List<Resolved>): String {
        val lines = matches.joinToString("\n") {
            "- ${it.account.label}「${it.chat.title}」（id=${it.chat.id}）"
        }
        return "「$query」在多个账号里都有，没法确定指哪个：\n$lines\n" +
            "请带 account 参数重试，例如 " +
            "{\"chat\": \"$query\", \"account\": \"${matches[0].account.displayName}\"}"
    }

    private suspend fun searchChats(query: String): ToolResult {
        if (query.isBlank()) return ToolResult("query 为空，请给出关键词", false)
        val ready = readyAccounts()
        if (ready.isEmpty()) return ToolResult("所有账号都未就绪，暂时搜不了", false)
        val found = mutableListOf<Resolved>()
        for (acc in ready) {
            for (chat in acc.repository.searchChatsGlobal(query)) {
                if (chat.id == LOGIN_CODE_CHAT_ID) continue
                found += Resolved(acc, chat)
            }
        }
        if (found.isEmpty()) {
            return ToolResult("没找到名字含「$query」的对话" + skippedNote(), true)
        }
        val lines = found.take(20).joinToString("\n") {
            "- ${it.account.label}${it.chat.title}（id=${it.chat.id}，未读 ${it.chat.unreadCount} 条）"
        }
        val more = if (found.size > 20) "\n（只显示前 20 个，共 ${found.size} 个）" else ""
        return ToolResult("找到 ${found.size} 个对话：\n$lines$more" + skippedNote(), true)
    }

    private suspend fun searchMessages(
        chatQuery: String,
        accountName: String,
        query: String,
    ): ToolResult {
        if (query.isBlank()) return ToolResult("query 为空，请给出关键词", false)
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val messages = resolved.account.repository.searchChatMessages(resolved.chat.id, query)
        if (messages.isEmpty()) {
            return ToolResult(
                "${resolved.account.label}「${resolved.chat.title}」里没找到含「$query」的消息",
                true,
            )
        }
        val lines = messages.take(20).joinToString("\n") { msg ->
            "- ${msg.senderName}：${msg.text.take(200)}"
        }
        return ToolResult(
            "${resolved.account.label}「${resolved.chat.title}」里找到 ${messages.size} 条：\n$lines",
            true,
        )
    }

    private suspend fun unreadSummary(): ToolResult {
        if (accounts.isEmpty()) return ToolResult("没有可用账号", false)
        val ready = readyAccounts()
        if (ready.isEmpty()) return ToolResult("所有账号都未就绪，暂时读不了未读", false)
        var grandTotal = 0
        val sections = mutableListOf<String>()
        for (acc in ready) {
            val chats = acc.repository.loadChatListOnce()
                .filter { it.unreadCount > 0 && it.id != LOGIN_CODE_CHAT_ID }
                .sortedByDescending { it.unreadCount }
            if (chats.isEmpty()) {
                sections += "${acc.label}没有未读"
            } else {
                val total = chats.sumOf { it.unreadCount }
                grandTotal += total
                val shown = chats.take(15)
                val lines = shown.joinToString("\n") { "- ${it.title}：${it.unreadCount} 条" }
                val more = if (chats.size > shown.size) {
                    "\n- …还有 ${chats.size - shown.size} 个对话有未读"
                } else {
                    ""
                }
                sections += "${acc.label}共 $total 条未读，分布在 ${chats.size} 个对话：\n$lines$more"
            }
        }
        val head = if (grandTotal == 0) {
            "所有账号都没有未读消息："
        } else {
            "全部账号共 $grandTotal 条未读："
        }
        return ToolResult(head + "\n" + sections.joinToString("\n") + skippedNote(), true)
    }

    private suspend fun recentMessages(
        chatQuery: String,
        accountName: String,
        limit: Int,
    ): ToolResult {
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val safeLimit = limit.coerceIn(1, 100)
        val texts = resolved.account.repository.loadRecentTexts(resolved.chat.id, safeLimit)
        if (texts.isEmpty()) {
            return ToolResult(
                "${resolved.account.label}「${resolved.chat.title}」没有文字消息",
                true,
            )
        }
        val lines = texts.joinToString("\n") { (sender, text) ->
            "$sender：${text.take(300)}"
        }
        return ToolResult(
            "${resolved.account.label}「${resolved.chat.title}」最近 ${texts.size} 条消息：\n$lines",
            true,
        )
    }

    private suspend fun senderMessages(
        chatQuery: String,
        accountName: String,
        userQuery: String,
    ): ToolResult {
        val q = userQuery.trim()
        if (q.isEmpty()) return ToolResult("user 为空，请给出人名或 @用户名", false)
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val repository = resolved.account.repository
        val userId = resolveSender(repository, resolved.chat.id, q)
            ?: return ToolResult(
                "在${resolved.account.label}「${resolved.chat.title}」里找不到「$q」这个人",
                false,
            )
        val messages = repository.searchChatMessagesBySender(resolved.chat.id, userId)
        if (messages.isEmpty()) {
            return ToolResult(
                "「$q」在${resolved.account.label}「${resolved.chat.title}」里没有发过消息",
                true,
            )
        }
        val lines = messages.take(20).joinToString("\n") { msg ->
            "- ${msg.senderName}：${msg.text.take(200)}"
        }
        return ToolResult(
            "「$q」在${resolved.account.label}「${resolved.chat.title}」发了 ${messages.size} 条：\n$lines",
            true,
        )
    }

    /** 找人：先在群成员里按名字/@用户名匹配，找不到再在联系人里找（对话所属账号口径）。 */
    private suspend fun resolveSender(
        repository: ChatRepository,
        chatId: Long,
        query: String,
    ): Long? {
        val q = query.trim().removePrefix("@")
        val page = runCatching { repository.loadSupergroupMembers(chatId, 0, 200) }.getOrNull()
        val members = page?.members.orEmpty()
        members.firstOrNull { it.username?.equals(q, ignoreCase = true) == true }
            ?.let { return it.userId }
        members.firstOrNull { it.displayName.equals(q, ignoreCase = true) }
            ?.let { return it.userId }
        members.firstOrNull { it.displayName.contains(q, ignoreCase = true) }
            ?.let { return it.userId }
        val contacts = runCatching { repository.loadContacts() }.getOrNull().orEmpty()
        contacts.firstOrNull { it.username.equals(q, ignoreCase = true) }
            ?.let { return it.userId }
        contacts.firstOrNull { it.name.equals(q, ignoreCase = true) }
            ?.let { return it.userId }
        contacts.firstOrNull { it.name.contains(q, ignoreCase = true) }
            ?.let { return it.userId }
        return null
    }

    private suspend fun sendMessage(
        chatQuery: String,
        accountName: String,
        text: String,
    ): ToolResult {
        if (text.isBlank()) return ToolResult("text 为空，没有可发的内容", false)
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val sent = resolved.account.repository.sendTextAwait(resolved.chat.id, text)
        return if (sent != null) {
            ToolResult("已用${resolved.account.label}发送到「${resolved.chat.title}」", true)
        } else {
            ToolResult("发送到${resolved.account.label}「${resolved.chat.title}」失败", false)
        }
    }

    private suspend fun muteChat(
        chatQuery: String,
        accountName: String,
        mute: Boolean,
    ): ToolResult {
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val ok = resolved.account.repository.setChatMuted(resolved.chat.id, mute)
        val target = "${resolved.account.label}「${resolved.chat.title}」"
        return if (ok) {
            ToolResult(if (mute) "已静音$target" else "已取消静音$target", true)
        } else {
            ToolResult("静音操作失败（$target）", false)
        }
    }

    private suspend fun pinChat(
        chatQuery: String,
        accountName: String,
        pin: Boolean,
    ): ToolResult {
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val ok = resolved.account.repository.toggleChatPin(resolved.chat.id, pin)
        val target = "${resolved.account.label}「${resolved.chat.title}」"
        return if (ok) {
            ToolResult(if (pin) "已置顶$target" else "已取消置顶$target", true)
        } else {
            ToolResult("置顶操作失败（$target）", false)
        }
    }

    /**
     * 标已读（0.2.78.1）：同名对话多个账号都有又没带 account 时，
     * 把每个账号的该对话都标已读、结果逐号列明，不再返回候选列表
     * （标已读无副作用，不用消歧；发消息/静音/置顶/归档仍走候选）。
     */
    private suspend fun markRead(chatQuery: String, accountName: String): ToolResult {
        val matches = when (val r = resolveChatMatches(chatQuery, accountName)) {
            is ResolutionAll.Found -> r.matches
            is ResolutionAll.Failed -> return ToolResult(r.message, false)
        }
        val lines = mutableListOf<String>()
        var allOk = true
        for (resolved in matches) {
            val ok = resolved.account.repository.markChatReadAwait(resolved.chat.id)
            if (ok) {
                resolved.account.repository.readAllChatMentions(resolved.chat.id)
            } else {
                allOk = false
            }
            val target = "${resolved.account.label}「${resolved.chat.title}」"
            lines += if (ok) "已把${target}标为已读" else "${target}标已读失败"
        }
        return ToolResult(lines.joinToString("\n"), allOk)
    }

    /**
     * 批量标已读（0.2.78.1）：把全部就绪账号（或 account 指定的账号）
     * 所有对话的未读一次性标已读，结果给实数（每号标了几个对话、
     * 清掉多少条、几个没标上），模型只能照这个汇报。
     *
     * 不用仓库的 markAllChatsRead()：它读 chats.value 内存列表，
     * 智能体的仓库是现建的、列表可能没加载全。照它的内部做法逐个标：
     * markChatReadAwait + 成功后 ReadAllChatMentions 清 @ 提醒，
     * 顺序标不并发。对话枚举走 loadChatListOnce 主列表 + 归档列表；
     * GetChats 一次只回 100 个对话，每号最多循环 3 轮（标完一轮再拉
     * 一次），一轮找不到新的未读对话就停，防 100 名以外的未读漏掉。
     * 777000 不碰，有未读时在结果里注明。
     */
    private suspend fun markAllRead(accountName: String): ToolResult {
        if (accounts.isEmpty()) return ToolResult("没有可用账号", false)
        val targets = matchAccounts(accountName)
        if (targets.isEmpty()) {
            val names = accounts.joinToString("、") { it.displayName }
            return ToolResult("没有叫「$accountName」的账号，现有账号：$names", false)
        }
        val ready = targets.filter { it.isReady() }
        if (ready.isEmpty()) {
            val names = targets.joinToString("、") { it.displayName }
            return ToolResult("${names} 号未就绪，暂时标不了已读", false)
        }
        var grandChats = 0
        var grandUnread = 0
        var grandFailed = 0
        val sections = mutableListOf<String>()
        for (acc in ready) {
            var markedChats = 0
            var clearedUnread = 0
            var failedChats = 0
            var loginCodeUnread = 0
            val attempted = mutableSetOf<Long>()
            for (round in 1..3) {
                val chats = (
                    acc.repository.loadChatListOnce() +
                        acc.repository.loadChatListOnce(TdApi.ChatListArchive())
                    ).distinctBy { it.id }
                val unread = chats.filter { it.unreadCount > 0 }
                loginCodeUnread = unread
                    .firstOrNull { it.id == LOGIN_CODE_CHAT_ID }?.unreadCount ?: 0
                val todo = unread.filter {
                    it.id != LOGIN_CODE_CHAT_ID && it.id !in attempted
                }
                if (todo.isEmpty()) break
                for (chat in todo) {
                    attempted += chat.id
                    val ok = acc.repository.markChatReadAwait(chat.id)
                    if (ok) {
                        markedChats++
                        clearedUnread += chat.unreadCount
                        acc.repository.readAllChatMentions(chat.id)
                    } else {
                        failedChats++
                    }
                }
            }
            grandChats += markedChats
            grandUnread += clearedUnread
            grandFailed += failedChats
            val loginNote = if (loginCodeUnread > 0) {
                "（777000 有 $loginCodeUnread 条未读，未动）"
            } else {
                ""
            }
            sections += if (markedChats == 0 && failedChats == 0) {
                "${acc.label}没有未读$loginNote"
            } else {
                val failNote = if (failedChats > 0) "，$failedChats 个没标上" else ""
                "${acc.label}标了 $markedChats 个对话、清掉 $clearedUnread 条未读$failNote$loginNote"
            }
        }
        val skipped = targets.filter { !it.isReady() }
        val skippedText = if (skipped.isEmpty()) {
            ""
        } else {
            "\n（${skipped.joinToString("、") { it.displayName }} 号未就绪已跳过）"
        }
        val head = when {
            grandChats > 0 -> "共标了 $grandChats 个对话、清掉 $grandUnread 条未读："
            grandFailed > 0 -> "一个对话都没标上，$grandFailed 个失败："
            else -> "没有需要标已读的未读："
        }
        val success = !(grandChats == 0 && grandFailed > 0)
        return ToolResult(
            head + "\n" + sections.joinToString("\n") + skippedText,
            success,
        )
    }

    private suspend fun archiveChat(
        chatQuery: String,
        accountName: String,
        archive: Boolean,
    ): ToolResult {
        val resolved = when (val r = resolveChat(chatQuery, accountName)) {
            is Resolution.Found -> r.resolved
            is Resolution.Failed -> return ToolResult(r.message, false)
        }
        val ok = resolved.account.repository.setChatArchived(resolved.chat.id, archive)
        val target = "${resolved.account.label}「${resolved.chat.title}」"
        return if (ok) {
            ToolResult(if (archive) "已归档$target" else "已取消归档$target", true)
        } else {
            ToolResult("归档操作失败（$target）", false)
        }
    }

    companion object {
        /** 登录验证码对话（777000）：智能体绝不读/发这里的消息，哪个账号都一样。 */
        const val LOGIN_CODE_CHAT_ID = 777000L
    }
}
