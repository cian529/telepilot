package com.chan.telepilot.ai

import android.util.Log
import com.chan.telepilot.diagnostics.CrashLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * AI 客户端（0.2.40，照 TerShell 0.13.0 的 GroqClient / GeminiClient 口径）。
 * HttpURLConnection + org.json，不加新依赖。两家供应商共用一套：
 * 对话走 OpenAI chat completions（POST {baseUrl}chat/completions）；
 * 语音转文字只走 Groq（POST https://api.groq.com/openai/v1/audio/transcriptions，
 * model=whisper-large-v3-turbo，OpenAI 兼容 multipart）。
 * Key 只放 Authorization 头、只发给对应域名、绝不写日志；失败只记
 * provider + HTTP 状态码 + 服务端 error.message 进诊断日志（不记请求体）。
 */
object AiChatClient {
    private const val TAG = "AiChatClient"
    private const val TIMEOUT_MS = 60_000
    private const val TRANSCRIBE_TIMEOUT_MS = 120_000

    /** AI 助手系统提示词（0.2.45）：必须先告诉模型它到底是谁、跑在哪个供应商的哪个模型上，
     * 否则模型会按训练记忆自称别的身份——0.2.44 实证：Groq 的 gpt-oss-120b 被问“你是什么模型”
     * 答“我是基于 OpenAI 的 GPT-4 架构的语言模型，俗称 ChatGPT”，问“你免费吗”答 OpenAI 免费额度，
     * 全是错的。免费额度按供应商给事实：Groq 免费档每天 1000 次；Gemini 免费档够日常用，别报死数。 */
    fun assistantSystemPrompt(provider: AiProvider): String {
        val freeNote = when (provider.id) {
            "groq" -> "免费额度每天 1000 次请求"
            else -> "免费额度，够日常用"
        }
        return "你是 CianGram 的 AI 助手，当前运行在 ${provider.displayName} 提供的 ${provider.model} 模型上，" +
            "用的是 ${provider.displayName} ${freeNote}，用户不用付费。" +
            "用户问你是什么模型、免不免费、每天能问多少次时，按上面这个事实回答，" +
            "不要说自己是 GPT-4、ChatGPT 或别的模型，也不要编别的额度数字。" +
            "用户会用简体中文或英文提问，请用简体中文回答，简洁直接：先给结论，再展开；" +
            "不知道就直说不知道，不要编造。回答不要太长，重点突出。"
    }

    const val SYSTEM_PROMPT_SUMMARY =
        "你是一个聊天总结助手。下面是一段聊天记录（格式：发送者：内容）。" +
            "请用简体中文要点式总结：列出主要话题、关键结论和待办事项，不要复述全部内容，" +
            "不要编造记录里没有的事。消息太少或没有实质内容时直接说“没什么可总结的”。"

    fun draftSystemPrompt(toneZh: String): String =
        "你是一个聊天回复助手。根据下面给出的对话上下文，用${toneZh}语气起草一条回复。" +
            "只输出回复正文，不要解释、不要加引号、不要加多余的话。" +
            "回复语言跟对方消息保持一致（对方说中文就回中文，说英文就回英文）。"

    /** 一次对话调用。history 只取最近 20 条（token 可控）。 */
    suspend fun chat(
        provider: AiProvider,
        apiKey: String,
        systemPrompt: String,
        history: List<AiChatMessage>,
        userText: String,
        maxTokens: Int = 2048,
    ): AiOutcome = withContext(Dispatchers.IO) {
        // 0.2.77.1：Cloudflare 不走 OpenAI 兼容端点（baseUrl + "chat/completions"
        // 对 CF 是错地址），绝不能从这里发请求；调用方选中 CF 时改走
        // CloudflareClient.agentChat。这里是最后一道防线。
        if (provider == AiProvider.Cloudflare) {
            CrashLogger.log("AI chat blocked provider=cloudflare reason=not_openai_compatible")
            return@withContext AiOutcome.Err(AiError.NetworkError)
        }
        val body = JSONObject().apply {
            put("model", provider.model)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                for (m in history.takeLast(20)) {
                    put(JSONObject().put("role", m.role).put("content", m.content))
                }
                put(JSONObject().put("role", "user").put("content", userText))
            })
            put("max_tokens", maxTokens)
            put("temperature", 0.7)
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(provider.baseUrl + "chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
            }
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val raw = readBody(conn, code)
            if (code in 200..299) {
                val text = JSONObject(raw).optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                if (text.isNullOrBlank()) AiOutcome.Err(AiError.ParseFailed)
                else AiOutcome.Ok(text)
            } else {
                logHttpError(provider, "chat", code, raw)
                mapHttpError(code, raw)
            }
        } catch (e: java.net.SocketTimeoutException) {
            Log.d(TAG, "chat timeout provider=${provider.id}")
            AiOutcome.Err(AiError.Timeout)
        } catch (e: java.net.UnknownHostException) {
            Log.d(TAG, "chat no network provider=${provider.id}")
            AiOutcome.Err(AiError.NoNetwork)
        } catch (e: java.io.IOException) {
            Log.d(TAG, "chat io error provider=${provider.id} msg=${e.message}")
            AiOutcome.Err(AiError.NetworkError)
        } catch (e: Exception) {
            CrashLogger.log("AI chat failed provider=${provider.id} err=${e.javaClass.simpleName}")
            AiOutcome.Err(AiError.NetworkError)
        } finally {
            conn?.disconnect()
        }
    }

    /** 语音转文字（只走 Groq）。audioFile 是本地已下载的语音文件（.ogg/.oga）。 */
    suspend fun transcribe(
        apiKey: String,
        audioFile: File,
    ): AiOutcome = withContext(Dispatchers.IO) {
        val provider = AiProvider.Groq
        var conn: HttpURLConnection? = null
        try {
            val boundary = "----AiChatClient${System.currentTimeMillis()}"
            conn = (URL("${provider.baseUrl}audio/transcriptions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                connectTimeout = TRANSCRIBE_TIMEOUT_MS
                readTimeout = TRANSCRIBE_TIMEOUT_MS
                doOutput = true
            }
            DataOutputStream(conn.outputStream).use { out ->
                fun field(name: String, value: String) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    out.writeBytes("$value\r\n")
                }
                field("model", "whisper-large-v3-turbo")
                // 文件名用 .ogg：Telegram 语音是 Opus 编码的 OGG 容器，Groq 按扩展名识别格式。
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"voice.ogg\"\r\n")
                out.writeBytes("Content-Type: audio/ogg\r\n\r\n")
                audioFile.inputStream().use { it.copyTo(out) }
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = conn.responseCode
            val raw = readBody(conn, code)
            if (code in 200..299) {
                val text = JSONObject(raw).optString("text").trim()
                if (text.isBlank()) AiOutcome.Err(AiError.ParseFailed)
                else AiOutcome.Ok(text)
            } else {
                logHttpError(provider, "transcriptions", code, raw)
                mapHttpError(code, raw)
            }
        } catch (e: java.net.SocketTimeoutException) {
            Log.d(TAG, "transcribe timeout provider=groq")
            AiOutcome.Err(AiError.Timeout)
        } catch (e: java.net.UnknownHostException) {
            Log.d(TAG, "transcribe no network provider=groq")
            AiOutcome.Err(AiError.NoNetwork)
        } catch (e: java.io.IOException) {
            Log.d(TAG, "transcribe io error provider=groq msg=${e.message}")
            AiOutcome.Err(AiError.NetworkError)
        } catch (e: Exception) {
            CrashLogger.log("AI transcribe failed provider=groq err=${e.javaClass.simpleName}")
            AiOutcome.Err(AiError.NetworkError)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBody(conn: HttpURLConnection, code: Int): String = try {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        stream?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
    } catch (_: Exception) {
        ""
    }

    /** 服务端报错正文里的 error.message（Groq / Gemini 都是 OpenAI 兼容格式
     *  {"error":{"message":...}}）；解析不到就截响应体前 200 字。只取服务端
     *  message，请求体和 Key 绝不进日志。0.2.79 前这里把正文读了又丢掉、
     *  只剩状态码，404 根因定不了，下一版起补上（照 TerShell 三家口径）。 */
    private fun serverErrorMessage(raw: String): String {
        val msg = runCatching {
            JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrNull().orEmpty()
        val text = msg.ifBlank { raw.trim() }
        return text.replace(Regex("\\s+"), " ").take(200)
    }

    private fun logHttpError(provider: AiProvider, op: String, code: Int, raw: String) {
        CrashLogger.log("AI $op failed provider=${provider.id} http=$code msg=${serverErrorMessage(raw)}")
    }

    private fun mapHttpError(code: Int, raw: String): AiOutcome {
        val msg = serverErrorMessage(raw)
        val detail = if (msg.isBlank()) code.toString() else "$code $msg"
        return when (code) {
            401, 403 -> AiOutcome.Err(AiError.InvalidKey, detail)
            429 -> AiOutcome.Err(AiError.RateLimited, detail)
            else -> AiOutcome.Err(AiError.HttpError, detail)
        }
    }
}
