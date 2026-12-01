package com.chan.telepilot.tdlib

import android.util.Log
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 自动翻译（v1 翻译模块，全新实现）。
 *
 * 有用户自己的 key 时走 Google Cloud Translation v2 官方接口（现有行为不变）。
 * 无 key 时走免费链：MyMemory → Google gtx（translate.googleapis.com 免 key 端点）
 * 自动切换——MyMemory 在共享 IP 上额度用完（HTTP 429）是常态，gtx 是备用。
 * gtx 在沙箱同样被 Google 挡（回 "Sorry..." HTML），用户手机家宽 IP 上是否通
 * 要看他那边实测；每次失败都记 Log，绝不静默吞掉。
 * 任何失败一律返回 null，绝不抛异常——UI 层据此显示“翻译失败”。
 */
interface Translator {
    /** 原文 → 目标语言译文；失败返回 null。 */
    suspend fun translate(text: String, targetLang: String): String?
}

class FreeTranslator(private val apiKeyProvider: () -> String = { "" }) : Translator {

    /**
     * 自动翻译的并发上限（0.2.2）：打开聊天时可见气泡会同时触发翻译，
     * 最多 3 路并行；排队的协程在信号量上可取消等待（气泡滚出可见即取消），
     * 不会把 50 条请求全打出去。手动点“翻译”同样走这里（同一条链）。
     */
    private val translateSemaphore = Semaphore(3)

    override suspend fun translate(text: String, targetLang: String): String? {
        val body = text.trim()
        if (body.isEmpty()) return null
        val key = runCatching { apiKeyProvider() }.getOrNull().orEmpty().trim()
        return try {
            withContext(Dispatchers.IO) {
                translateSemaphore.withPermit {
                    if (key.isNotEmpty()) {
                        translateWithGoogleKey(body, targetLang, key)
                    } else {
                        translateWithMyMemory(body, targetLang)
                            ?: translateWithGoogleGtx(body, targetLang)
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("Translator", "translate failed with exception: ${e.message}")
            null
        }
    }

    /**
     * MyMemory 公开免费翻译：https://api.mymemory.translated.net/get
     * 匿名免 key，每 IP 每天 5000 字符。返回 JSON 里 responseStatus 须为 200，
     * translatedText 为空、或以 MYMEMORY WARNING 开头（配额用完等）都按失败处理，
     * 失败记 Log 后返回 null，由调用方决定是否走 gtx 备用。
     */
    private fun translateWithMyMemory(text: String, targetLang: String): String? {
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val target = URLEncoder.encode(normalizeLang(targetLang), "UTF-8")
            val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=auto|$target")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "TelePilot/0.2.5")
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    Log.d(
                        "Translator",
                        "MyMemory failed: HTTP $code body=${readErrorBody(conn).take(200)}",
                    )
                    return null
                }
                val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                val json = JSONObject(body)
                val status = json.optInt("responseStatus", -1)
                if (status != 200) {
                    Log.d(
                        "Translator",
                        "MyMemory failed: responseStatus=$status body=${body.take(200)}",
                    )
                    return null
                }
                val translated = json.optJSONObject("responseData")
                    ?.optString("translatedText").orEmpty().trim()
                if (translated.isEmpty() || isMyMemoryError(translated)) {
                    Log.d(
                        "Translator",
                        "MyMemory failed: empty or error text body=${body.take(200)}",
                    )
                    return null
                }
                translated
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.d("Translator", "MyMemory exception: ${e.message}")
            null
        }
    }

    /**
     * Google gtx 免 key 端点（MyMemory 失败后的备用）：
     * https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=<目标>&dt=t&q=<原文>
     * 返回 JSON，第一层第一项是句段数组，每段第一项是译文，拼起来即全文译文；
     * 响应不是 JSON（被挡时回 "Sorry..." HTML）或解析失败都按失败处理并记 Log。
     */
    private fun translateWithGoogleGtx(text: String, targetLang: String): String? {
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val target = URLEncoder.encode(normalizeLang(targetLang), "UTF-8")
            val url = URL(
                "https://translate.googleapis.com/translate_a/single" +
                    "?client=gtx&sl=auto&tl=$target&dt=t&q=$q",
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "TelePilot/0.2.5")
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    Log.d(
                        "Translator",
                        "Google gtx failed: HTTP $code body=${readErrorBody(conn).take(200)}",
                    )
                    return null
                }
                val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                val parsed = parseGtxResponse(body)
                if (parsed.isNullOrBlank()) {
                    Log.d(
                        "Translator",
                        "Google gtx failed: unparseable response body=${body.take(200)}",
                    )
                    return null
                }
                parsed
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.d("Translator", "Google gtx exception: ${e.message}")
            null
        }
    }

    /** gtx 响应：[[["译文","原文",...],...],...]，取第一层第一项每段的第一项拼起来。 */
    private fun parseGtxResponse(body: String): String? {
        return try {
            val sentences = JSONArray(body).optJSONArray(0) ?: return null
            val out = StringBuilder()
            for (i in 0 until sentences.length()) {
                out.append(sentences.optJSONArray(i)?.optString(0).orEmpty())
            }
            out.toString().trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    /** Google Cloud Translation v2 官方接口（需用户自己的 key）。 */
    private fun translateWithGoogleKey(text: String, targetLang: String, key: String): String? {
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val target = URLEncoder.encode(normalizeLang(targetLang), "UTF-8")
            val encodedKey = URLEncoder.encode(key, "UTF-8")
            val url = URL(
                "https://translation.googleapis.com/language/translate/v2" +
                    "?key=$encodedKey&q=$q&target=$target&format=text",
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "TelePilot/0.2.5")
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    Log.d(
                        "Translator",
                        "Google v2 failed: HTTP $code body=${readErrorBody(conn).take(200)}",
                    )
                    return null
                }
                val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                val translated = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONArray("translations")
                    ?.optJSONObject(0)
                    ?.optString("translatedText").orEmpty().trim()
                if (translated.isEmpty()) {
                    Log.d("Translator", "Google v2 failed: empty translation body=${body.take(200)}")
                    return null
                }
                unescapeHtml(translated)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.d("Translator", "Google v2 exception: ${e.message}")
            null
        }
    }

    /** 非 200 时的错误体（可能为空），供日志用。 */
    private fun readErrorBody(conn: HttpURLConnection): String {
        return try {
            conn.errorStream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    /** 目标语言直通（zh-CN / en / ja）；空值回落 zh-CN。 */
    private fun normalizeLang(lang: String): String =
        lang.trim().ifEmpty { "zh-CN" }

    private fun isMyMemoryError(s: String): Boolean {
        val upper = s.uppercase()
        return upper.startsWith("MYMEMORY WARNING") ||
            upper == "QUERY LENGTH LIMIT EXCEEDED" ||
            upper == "INVALID TARGET LANGUAGE" ||
            upper == "INVALID SOURCE LANGUAGE" ||
            upper == "NO QUERY SPECIFIED"
    }

    /** Google v2 返回的译文带 HTML 转义，还原最常见的几个实体。 */
    private fun unescapeHtml(s: String): String {
        var out = s
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        // 数字实体 &#NNN;（如 &#12354;）
        val numeric = Regex("&#(\\d+);")
        out = numeric.replace(out) { match ->
            val code = match.groupValues[1].toIntOrNull() ?: return@replace match.value
            runCatching { code.toChar().toString() }.getOrNull() ?: match.value
        }
        return out
    }
}

/**
 * 自动翻译的语言门（0.2.2，启发式、零网络开销）：
 * 只翻“语言不同”的消息，省免费接口额度。按文字脚本判断：
 * - 含 CJK（中日韩汉字）→ 视为中文系；含假名 → 日文；含谚文 → 韩文；
 *   含西里尔 → 俄文；含阿拉伯 → 阿拉伯文；其余有字母的 → 拉丁文系。
 * - 目标 zh-CN：中文系（有 CJK 且无假名/谚文）不翻，其余翻。
 * - 目标 en：拉丁文系不翻（默认当英文），其余翻。
 * - 目标 ja：日文（有假名，或纯 CJK）不翻，其余翻。
 * - 其他目标：非拉丁文系必翻；拉丁文系也翻（无法区分具体语种，宁可多翻）。
 * 启发式一定有误判（例如法文当英文跳过），手动“翻译”按钮仍可翻任何消息。
 */
fun needsTranslation(text: String, targetLang: String): Boolean {
    if (text.isBlank()) return false
    val target = targetLang.trim().lowercase()
    var hasCjk = false
    var hasHiraganaKatakana = false
    var hasHangul = false
    var hasCyrillic = false
    var hasArabic = false
    var hasLatinLetter = false
    for (ch in text) {
        when (ch) {
            in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF', in '\uF900'..'\uFAFF' -> hasCjk = true
            in '\u3040'..'\u30FF' -> hasHiraganaKatakana = true
            in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> hasHangul = true
            in '\u0400'..'\u04FF' -> hasCyrillic = true
            in '\u0600'..'\u06FF' -> hasArabic = true
            in 'a'..'z', in 'A'..'Z' -> hasLatinLetter = true
        }
    }
    val hasAnyLetter = hasCjk || hasHiraganaKatakana || hasHangul ||
        hasCyrillic || hasArabic || hasLatinLetter
    if (!hasAnyLetter) return false
    return when {
        target.startsWith("zh") -> {
            // 中文系（有 CJK 且无假名/谚文）不翻；日/韩/俄/阿/拉丁文系翻。
            !(hasCjk && !hasHiraganaKatakana && !hasHangul)
        }
        target.startsWith("en") -> {
            // 拉丁文系默认当英文不翻；其余脚本翻。
            hasCjk || hasHiraganaKatakana || hasHangul || hasCyrillic || hasArabic
        }
        target.startsWith("ja") -> {
            // 日文（有假名，或纯 CJK）不翻；其余翻。
            !(hasHiraganaKatakana || (hasCjk && !hasHangul && !hasCyrillic && !hasArabic))
        }
        else -> true
    }
}
