package com.chan.telepilot.ai

import com.chan.telepilot.data.ChatItem
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.ChatRepository
import org.drinkless.tdlib.TdApi
import org.json.JSONObject

/**
 * 智能体工具执行器（0.2.77）：把模型发来的白名单工具调用翻译成
 * ChatRepository / TDLib 操作，只走当前账号。
 *
 * - 只读工具（搜对话/搜消息/未读汇总/读最近消息/找某人发言）自动跑。
 * - 写操作（发消息/静音/置顶/标已读/归档）由 AgentRunner 在执行前
 *   弹批准卡，[execute] 本身只在批准后被调用。
 * - 不做：删消息、退群、踢人、改群设置——白名单里根本没有这些工具，
 *   模型发来未知工具名时 [AgentSafety.isForbiddenCall] 已在 Runner
 *   层整轮停掉，到不了这里。
 * - 绝不读/发验证码：登录验证码对话（777000）解析时直接拒绝，
 *   搜消息/读最近消息也不会碰它。
 *
 * 返回给模型的文本要短：每条结果截断到 [AgentProtocol.MAX_TOOL_OUTPUT_CHARS]，
 * 失败也返回中文原因（不抛异常），让模型自己换办法或汇报。
 */
class AgentToolExecutor(private val repository: ChatRepository) {

    /** 一次工具调用的结果：output 是给模型看的中文文本，success 表示是否成功。 */
    data class ToolResult(val output: String, val success: Boolean)

    suspend fun execute(name: String, args: JSONObject): ToolResult {
        val result = try {
            when (name) {
                "search_chats" -> searchChats(args.optString("query"))
                "search_messages" -> searchMessages(args.optString("chat"), args.optString("query"))
                "unread_summary" -> unreadSummary()
                "recent_messages" -> recentMessages(
                    args.optString("chat"),
                    args.optInt("limit", 30),
                )
                "sender_messages" -> senderMessages(
                    args.optString("chat"),
                    args.optString("user"),
                )
                "send_message" -> sendMessage(args.optString("chat"), args.optString("text"))
                "mute_chat" -> muteChat(args.optString("chat"), args.optBoolean("mute", true))
                "pin_chat" -> pinChat(args.optString("chat"), args.optBoolean("pin", true))
                "mark_read" -> markRead(args.optString("chat"))
                "archive_chat" -> archiveChat(args.optString("chat"), args.optBoolean("archive", true))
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

    /** 对话解析：数字当 id，否则按标题在主列表/归档列表里找（先精确、再包含）。 */
    private suspend fun resolveChat(query: String): ChatItem? {
        val q = query.trim()
        if (q.isEmpty()) return null
        q.toLongOrNull()?.let { id ->
            if (id == LOGIN_CODE_CHAT_ID) return null
            repository.chatItem(id)?.let { return it }
            // id 查不到时继续按标题找（标题本身是纯数字的对话走下面）。
        }
        val lists = listOf(
            repository.loadChatListOnce(),
            repository.loadChatListOnce(TdApi.ChatListArchive()),
        )
        val all = lists.flatten()
        all.firstOrNull { it.title.equals(q, ignoreCase = true) }?.let { return it }
        all.firstOrNull { it.title.contains(q, ignoreCase = true) }?.let { return it }
        return repository.searchChatsGlobal(q).firstOrNull()
    }

    private suspend fun requireChat(query: String): Pair<ChatItem?, String?> {
        val chat = resolveChat(query)
        if (chat == null) return null to "找不到对话：$query"
        if (chat.id == LOGIN_CODE_CHAT_ID) return null to "这个对话不能碰"
        return chat to null
    }

    private suspend fun searchChats(query: String): ToolResult {
        if (query.isBlank()) return ToolResult("query 为空，请给出关键词", false)
        val found = repository.searchChatsGlobal(query)
        if (found.isEmpty()) return ToolResult("没找到名字含「$query」的对话", true)
        val lines = found.take(10).joinToString("\n") { chat ->
            "- ${chat.title}（id=${chat.id}，未读 ${chat.unreadCount} 条）"
        }
        return ToolResult("找到 ${found.size} 个对话：\n$lines", true)
    }

    private suspend fun searchMessages(chatQuery: String, query: String): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        if (query.isBlank()) return ToolResult("query 为空，请给出关键词", false)
        val messages = repository.searchChatMessages(chat.id, query)
        if (messages.isEmpty()) return ToolResult("「${chat.title}」里没找到含「$query」的消息", true)
        val lines = messages.take(20).joinToString("\n") { msg ->
            "- ${msg.senderName}：${msg.text.take(200)}"
        }
        return ToolResult("在「${chat.title}」找到 ${messages.size} 条：\n$lines", true)
    }

    private suspend fun unreadSummary(): ToolResult {
        val chats = repository.loadChatListOnce().filter { it.unreadCount > 0 }
        if (chats.isEmpty()) return ToolResult("没有未读消息", true)
        val total = chats.sumOf { it.unreadCount }
        val lines = chats.joinToString("\n") { chat ->
            "- ${chat.title}：${chat.unreadCount} 条"
        }
        return ToolResult("共 $total 条未读，分布在 ${chats.size} 个对话：\n$lines", true)
    }

    private suspend fun recentMessages(chatQuery: String, limit: Int): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        val safeLimit = limit.coerceIn(1, 100)
        val texts = repository.loadRecentTexts(chat.id, safeLimit)
        if (texts.isEmpty()) return ToolResult("「${chat.title}」没有文字消息", true)
        val lines = texts.joinToString("\n") { (sender, text) ->
            "$sender：${text.take(300)}"
        }
        return ToolResult("「${chat.title}」最近 ${texts.size} 条消息：\n$lines", true)
    }

    private suspend fun senderMessages(chatQuery: String, userQuery: String): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        val q = userQuery.trim()
        if (q.isEmpty()) return ToolResult("user 为空，请给出人名或 @用户名", false)
        val userId = resolveSender(chat.id, q)
            ?: return ToolResult("在「${chat.title}」里找不到「$q」这个人", false)
        val messages = repository.searchChatMessagesBySender(chat.id, userId)
        if (messages.isEmpty()) return ToolResult("「$q」在「${chat.title}」里没有发过消息", true)
        val lines = messages.take(20).joinToString("\n") { msg ->
            "- ${msg.senderName}：${msg.text.take(200)}"
        }
        return ToolResult("「$q」在「${chat.title}」发了 ${messages.size} 条：\n$lines", true)
    }

    /** 找人：先在群成员里按名字/@用户名匹配，找不到再在联系人里找。 */
    private suspend fun resolveSender(chatId: Long, query: String): Long? {
        val q = query.trim().removePrefix("@")
        val page = runCatching { repository.loadSupergroupMembers(chatId, 0, 200) }.getOrNull()
        val members = page?.members.orEmpty()
        members.firstOrNull { it.username?.equals(q, ignoreCase = true) == true }?.let { return it.userId }
        members.firstOrNull { it.displayName.equals(q, ignoreCase = true) }?.let { return it.userId }
        members.firstOrNull { it.displayName.contains(q, ignoreCase = true) }?.let { return it.userId }
        val contacts = runCatching { repository.loadContacts() }.getOrNull().orEmpty()
        contacts.firstOrNull { it.username.equals(q, ignoreCase = true) }?.let { return it.userId }
        contacts.firstOrNull { it.name.equals(q, ignoreCase = true) }?.let { return it.userId }
        contacts.firstOrNull { it.name.contains(q, ignoreCase = true) }?.let { return it.userId }
        return null
    }

    private suspend fun sendMessage(chatQuery: String, text: String): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        if (text.isBlank()) return ToolResult("text 为空，没有可发的内容", false)
        val sent = repository.sendTextAwait(chat.id, text)
        return if (sent != null) {
            ToolResult("已发送到「${chat.title}」", true)
        } else {
            ToolResult("发送到「${chat.title}」失败", false)
        }
    }

    private suspend fun muteChat(chatQuery: String, mute: Boolean): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        val ok = repository.setChatMuted(chat.id, mute)
        return if (ok) {
            ToolResult(if (mute) "已静音「${chat.title}」" else "已取消静音「${chat.title}」", true)
        } else {
            ToolResult("静音操作失败（${chat.title}）", false)
        }
    }

    private suspend fun pinChat(chatQuery: String, pin: Boolean): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        val ok = repository.toggleChatPin(chat.id, pin)
        return if (ok) {
            ToolResult(if (pin) "已置顶「${chat.title}」" else "已取消置顶「${chat.title}」", true)
        } else {
            ToolResult("置顶操作失败（${chat.title}）", false)
        }
    }

    private suspend fun markRead(chatQuery: String): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        val ok = repository.markChatReadAwait(chat.id)
        return if (ok) {
            ToolResult("已把「${chat.title}」标为已读", true)
        } else {
            ToolResult("「${chat.title}」标已读失败", false)
        }
    }

    private suspend fun archiveChat(chatQuery: String, archive: Boolean): ToolResult {
        val (chat, err) = requireChat(chatQuery)
        if (chat == null) return ToolResult(err ?: "找不到对话", false)
        val ok = repository.setChatArchived(chat.id, archive)
        return if (ok) {
            ToolResult(if (archive) "已归档「${chat.title}」" else "已取消归档「${chat.title}」", true)
        } else {
            ToolResult("归档操作失败（${chat.title}）", false)
        }
    }

    companion object {
        /** 登录验证码对话（777000）：智能体绝不读/发这里的消息。 */
        const val LOGIN_CODE_CHAT_ID = 777000L
    }
}
