package com.chan.telepilot.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** AI 助手的一条对话消息（0.2.40）。role 只存 user / assistant。 */
data class AiChatMessage(val role: String, val content: String, val time: Long)

/**
 * AI 助手历史存本地文件（0.2.40）。
 * TelePilot 没有 Room，用 JSON 文件；按账号分文件（文件名只用字母数字/-/_
 * 过滤过的账号 id），不发到 Telegram 服务器，纯本地会话。
 * 只保留最近 100 条；读写都在 IO 线程做（调用方负责切 Dispatchers.IO）。
 */
class AiHistoryStore(context: Context, accountId: String) {
    private val file: File = File(
        context.filesDir,
        "ai_assistant_${accountId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }}.json",
    )

    fun load(): List<AiChatMessage> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val role = obj.optString("role")
                    val content = obj.optString("content")
                    if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                        add(AiChatMessage(role, content, obj.optLong("time", 0L)))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(messages: List<AiChatMessage>) {
        try {
            val kept = messages.takeLast(MAX_MESSAGES)
            val arr = JSONArray()
            for (m in kept) {
                arr.put(JSONObject().apply {
                    put("role", m.role)
                    put("content", m.content)
                    put("time", m.time)
                })
            }
            file.writeText(arr.toString())
        } catch (_: Exception) {
            // 历史写不进盘不影响对话本身，静默跳过。
        }
    }

    fun clear() {
        try {
            if (file.exists()) file.delete()
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val MAX_MESSAGES = 100
    }
}
