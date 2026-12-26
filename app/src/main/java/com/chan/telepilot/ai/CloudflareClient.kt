package com.chan.telepilot.ai

import android.util.Log
import com.chan.telepilot.diagnostics.CrashLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Cloudflare Workers AI 客户端（0.2.77，照 TerShell 0.14.1 的
 * CloudflareClient 口径，改成 CianGram 的 AiOutcome / AiError）。
 * HttpURLConnection + org.json，不加新依赖。
 *
 * 模型写死 @cf/mistralai/mistral-small-3.1-24b-instruct（TerShell
 * 2026-12-07 实测可用：1.4 秒、3.1 Neurons；免费档每天 10000 Neurons）。
 * 端点 POST /client/v4/accounts/{accountId}/ai/run/{model}，
 * 请求体 {"messages": [...], "temperature": ..., "max_tokens": ...}，
 * 返回是 OpenAI 兼容格式 result.choices[0].message.content
 * （个别 Workers AI 模型走原生格式 result.response，解析时先取
 * choices、取不到再取 response）。
 *
 * 与 Groq / Gemini 不同：除 token 外还要 Account ID（拼在 URL 里，
 * 不是密钥，存在 SettingsStore 的普通 SharedPreferences 里，不进
 * AiKeyStore）。直连 api.cloudflare.com，不用代理。
 *
 * 安全：token 只放在 Authorization 头里，只发给 api.cloudflare.com；
 * token 与请求体绝不写日志（只记 HTTP 状态码 + 服务端报错 message）。
 */
object CloudflareClient {
    const val MODEL = "@cf/mistralai/mistral-small-3.1-24b-instruct"
    private const val TAG = "CloudflareClient"
    private const val BASE_URL = "https://api.cloudflare.com/client/v4/accounts/"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000

    /** 智能体多轮聊天（0.2.77）：直接发消息列表、返回原文，不做清洗。 */
    suspend fun agentChat(
        apiKey: String,
        accountId: String,
        messages: List<AiChatMessage>,
        temperature: Double = 0.3,
        maxTokens: Int = 1536,
    ): AiOutcome = withContext(Dispatchers.IO) {
        val inner = messages.map { ChatMessage(it.role, it.content) }
        requestOnce(apiKey, accountId, inner, temperature, maxTokens)
    }

    private data class ChatMessage(val role: String, val content: String)

    /** 单次聊天请求（阻塞调用方线程，只在 [agentChat] 的 IO 上下文里调）。 */
    private fun requestOnce(
        apiKey: String,
        accountId: String,
        messages: List<ChatMessage>,
        temperature: Double,
        maxTokens: Int,
    ): AiOutcome {
        return try {
            val body = JSONObject().apply {
                put("messages", JSONArray().apply {
                    messages.forEach { m ->
                        put(
                            JSONObject().apply {
                                put("role", m.role)
                                put("content", m.content)
                            },
                        )
                    }
                })
                put("temperature", temperature)
                put("max_tokens", maxTokens)
            }.toString()

            val url = BASE_URL + accountId + "/ai/run/" + MODEL
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                Log.d(TAG, "chat model=$MODEL http=$code")
                val respText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
                if (code in 200..299) {
                    parseContent(respText)
                } else {
                    CrashLogger.log("AI chat failed provider=cloudflare http=$code msg=${serverErrorMessage(respText)}")
                    mapHttpError(code, respText)
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: UnknownHostException) {
            Log.d(TAG, "chat no network provider=cloudflare")
            AiOutcome.Err(AiError.NoNetwork)
        } catch (e: ConnectException) {
            Log.d(TAG, "chat no network provider=cloudflare")
            AiOutcome.Err(AiError.NoNetwork)
        } catch (e: SocketTimeoutException) {
            Log.d(TAG, "chat timeout provider=cloudflare")
            AiOutcome.Err(AiError.Timeout)
        } catch (e: IOException) {
            Log.d(TAG, "chat io error provider=cloudflare msg=${e.message}")
            AiOutcome.Err(AiError.NetworkError)
        } catch (e: JSONException) {
            CrashLogger.log("AI chat failed provider=cloudflare err=${e.javaClass.simpleName}")
            AiOutcome.Err(AiError.ParseFailed)
        }
    }

    /**
     * 返回是 OpenAI 兼容格式 result.choices[0].message.content；
     * 个别 Workers AI 模型走原生格式 result.response，取不到 choices
     * 时再取 response，两种都取不到才报解析失败。
     */
    private fun parseContent(respText: String): AiOutcome {
        return try {
            val result = JSONObject(respText).getJSONObject("result")
            val content = runCatching {
                result.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }.getOrElse { result.getString("response") }
            if (content.isBlank()) AiOutcome.Err(AiError.ParseFailed)
            else AiOutcome.Ok(content.trim())
        } catch (e: JSONException) {
            CrashLogger.log("AI chat failed provider=cloudflare err=parse")
            AiOutcome.Err(AiError.ParseFailed)
        }
    }

    /** Cloudflare 报错正文：errors 数组里的 message
     *  （{"success":false,"errors":[...]}）；解析不到截响应体前 200 字。
     *  只取服务端 message，token 与请求体绝不进日志。 */
    private fun serverErrorMessage(respText: String): String {
        val msg = runCatching {
            JSONObject(respText).optJSONArray("errors")
                ?.optJSONObject(0)?.optString("message").orEmpty()
        }.getOrNull().orEmpty()
        val text = msg.ifBlank { respText.trim() }
        return text.replace(Regex("\\s+"), " ").take(200)
    }

    private fun mapHttpError(httpCode: Int, respText: String): AiOutcome.Err {
        val msg = serverErrorMessage(respText)
        val detail = if (msg.isBlank()) httpCode.toString() else "$httpCode $msg"
        return when (httpCode) {
            401, 403 -> AiOutcome.Err(AiError.InvalidKey, detail)
            429 -> AiOutcome.Err(AiError.RateLimited, detail)
            else -> AiOutcome.Err(AiError.HttpError, detail)
        }
    }
}
