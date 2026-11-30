package com.chan.telepilot.tdlib

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 自动翻译（v1 翻译模块，全新实现）。
 *
 * key 为空走免 key 免费端点（MyMemory 公开免费 API，无需注册）；
 * 填了 key 走 Google Cloud Translation v2 官方接口（key 作查询参数）。
 * 任何失败（网络、配额、解析）一律返回 null，绝不抛异常——UI 层据此显示“翻译失败”。
 */
interface Translator {
    /** 原文 → 目标语言译文；失败返回 null。 */
    suspend fun translate(text: String, targetLang: String): String?
}

class FreeTranslator(private val apiKeyProvider: () -> String = { "" }) : Translator {

    override suspend fun translate(text: String, targetLang: String): String? {
        val body = text.trim()
        if (body.isEmpty()) return null
        val key = runCatching { apiKeyProvider() }.getOrNull().orEmpty().trim()
        return try {
            withContext(Dispatchers.IO) {
                if (key.isNotEmpty()) translateWithGoogleKey(body, targetLang, key)
                else translateWithMyMemory(body, targetLang)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * MyMemory 公开免费翻译：https://api.mymemory.translated.net/get
     * 匿名免 key，每 IP 每天 5000 字符。返回 JSON 里 responseStatus 须为 200，
     * translatedText 为空、或以 MYMEMORY WARNING 开头（配额用完等）都按失败处理。
     */
    private fun translateWithMyMemory(text: String, targetLang: String): String? {
        val q = URLEncoder.encode(text, "UTF-8")
        val target = URLEncoder.encode(normalizeLang(targetLang), "UTF-8")
        val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=auto|$target")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TelePilot/0.2.0")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            val json = JSONObject(body)
            if (json.optInt("responseStatus", -1) != 200) return null
            val translated = json.optJSONObject("responseData")
                ?.optString("translatedText").orEmpty().trim()
            if (translated.isEmpty() || isMyMemoryError(translated)) return null
            return translated
        } finally {
            conn.disconnect()
        }
    }

    /** Google Cloud Translation v2 官方接口（需用户自己的 key）。 */
    private fun translateWithGoogleKey(text: String, targetLang: String, key: String): String? {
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
            setRequestProperty("User-Agent", "TelePilot/0.2.0")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            val translated = JSONObject(body)
                .optJSONObject("data")
                ?.optJSONArray("translations")
                ?.optJSONObject(0)
                ?.optString("translatedText").orEmpty().trim()
            if (translated.isEmpty()) return null
            return unescapeHtml(translated)
        } finally {
            conn.disconnect()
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
