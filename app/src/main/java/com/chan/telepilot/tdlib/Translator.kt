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
                setRequestProperty("User-Agent", "CianGram/0.2.8")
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
                setRequestProperty("User-Agent", "CianGram/0.2.8")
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
                setRequestProperty("User-Agent", "CianGram/0.2.8")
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
 * 自动翻译的语言门（0.2.2 启发式、零网络开销；0.2.20 重写判断）：
 * 只翻“语言不同”的消息，省免费接口额度。按文字脚本 + 拉丁语种特征判断。
 *
 * 0.2.20 修的盲区（都是“有时不翻”的路径——手动点“翻译”能翻出来，
 * 说明链没坏，是门把消息拦下了）：
 * - 旧门只认六种脚本：泰文/天城文（印地语）/希伯来文/希腊文等不在六组里的
 *   字母一律当“无字母”跳过；现在用 Unicode 字母（isLetter）兜底。
 * - 目标 en 时旧门把所有拉丁字母都当英文：法/德/西/意/葡/荷全被跳过。
 *   现在按变音字母 + 各语种高频词识别这六种；认不出的拉丁文再看英文
 *   高频词——一点英文证据都没有（≥3 个拉丁词且 0 个英文高频词）也翻，
 *   宁可多翻；只有看着像英文的才跳过。
 * - 目标 zh-CN/ja 时中英混合消息旧门整条跳过：现在拉丁字母占比够大
 *   （≥8 个且 ≥25%）就翻。
 * 0.2.24：zh 分支删掉 isSubstantialLatin——中文群聊的消息常带英文词、
 * 链接、App 名，拉丁字母很容易 ≥8 个且 ≥25%，整条中文消息被当成
 * “中英混合”拿去翻了（用户原话“中文不要翻译”）。改完后含 CJK 且无
 * 假名/谚文/西里尔/阿拉伯/其他字母脚本的消息一律跳过；纯外文、日文
 * （有假名）、韩文、俄文等照旧翻。ja 分支的中日混合规则没动。
 * 启发式仍可能误判，误判方向是多翻（译文与原文相同也无害）；手动“翻译”
 * 按钮仍可翻任何消息，不走这道门。
 *
 * translationSkipReason() 返回跳过原因（null 表示需要翻译），供 Log.d 诊断；
 * needsTranslation() 是它的 Boolean 包装。
 */
fun needsTranslation(text: String, targetLang: String): Boolean =
    translationSkipReason(text, targetLang) == null

/** 跳过原因：null=需要翻译；"no-letters"=无字母；"already-zh/en/ja/target"=已是目标语言。 */
fun translationSkipReason(text: String, targetLang: String): String? {
    if (text.isBlank()) return "no-letters"
    val target = targetLang.trim().lowercase()
    val p = analyzeText(text)
    if (p.totalLetters == 0) return "no-letters"
    val needs = when {
        target.startsWith("zh") -> {
            // 0.2.24：含 CJK 的消息一律不翻——中文群聊的消息常带英文词、链接、
            // App 名，拉丁字母很容易 ≥8 个且 ≥25%，整条中文消息会被当成
            // “中英混合”拿去翻（用户原话“中文不要翻译”）。只翻纯外文
            // （无 CJK）与日/韩/俄/阿/其他字母脚本；hasKana 在先，带假名的
            // 日文（含汉字）照旧翻。
            p.hasKana || p.hasHangul || p.hasCyrillic || p.hasArabic || p.otherLetters > 0 ||
                !p.hasCjk
        }
        target.startsWith("en") -> {
            // 非拉丁脚本翻；拉丁文看法/德/西/意/葡/荷特征或英文证据。
            p.hasCjk || p.hasKana || p.hasHangul || p.hasCyrillic || p.hasArabic ||
                p.otherLetters > 0 || isNonEnglishLatin(p)
        }
        target.startsWith("ja") -> {
            // 韩/俄/阿/其他字母脚本翻；日文（有假名，或纯 CJK）不翻；
            // 中日混合只在拉丁文占比够大时翻。
            p.hasHangul || p.hasCyrillic || p.hasArabic || p.otherLetters > 0 ||
                (!p.hasKana && (!p.hasCjk || isSubstantialLatin(p)))
        }
        else -> true
    }
    if (needs) return null
    return when {
        target.startsWith("zh") -> "already-zh"
        target.startsWith("en") -> "already-en"
        target.startsWith("ja") -> "already-ja"
        else -> "already-target"
    }
}

/** 文本的脚本画像（语言门内部用，只含计数与拉丁词，不含原文）。 */
private class ScriptProfile(
    val hasCjk: Boolean,
    val hasKana: Boolean,
    val hasHangul: Boolean,
    val hasCyrillic: Boolean,
    val hasArabic: Boolean,
    /** 是否含拉丁字母。 */
    val hasLatinLetter: Boolean,
    /** 是否含变音拉丁字母（à/é/ñ/ß 等，正常英文词里没有）。 */
    val hasDiacritic: Boolean,
    /** 不在上面六组里的 Unicode 字母数（泰文/天城文/希伯来/希腊等）。 */
    val otherLetters: Int,
    /** 拉丁字母数。 */
    val latinLetters: Int,
    /** 字母总数。 */
    val totalLetters: Int,
    /** 拉丁词（小写、已去变音），用于语种识别。 */
    val latinWords: List<String>,
)

/** 拉丁字母占比够大（中英/中日混合消息按外文翻，不整条跳过）。 */
private fun isSubstantialLatin(p: ScriptProfile): Boolean =
    p.latinLetters >= 8 && p.latinLetters * 4 >= p.totalLetters

/**
 * 拉丁文是不是非英文。变音字母是强信号（正常英文词里没有）；各语种高频词
 * 按分计分（≥4 字母的词 2 分，短词 1 分，≥2 分即认定）；两者都没有时，
 * ≥3 个拉丁词且一个英文高频词都没有——认不出是哪种拉丁语，宁可多翻。
 */
private fun isNonEnglishLatin(p: ScriptProfile): Boolean {
    if (!p.hasLatinLetter) return false
    if (p.hasDiacritic) return true
    if (latinLanguageScore(p.latinWords) >= 2) return true
    if (p.latinWords.size >= 3 && p.latinWords.none { it in ENGLISH_WORDS }) return true
    return false
}

/** 六种常见拉丁语种的高频词命中分（取最高分的那种）；词表里已剔除英文同形词。 */
private fun latinLanguageScore(words: List<String>): Int {
    var best = 0
    for (wordSet in LATIN_LANGUAGE_WORDS) {
        var score = 0
        for (w in words) {
            if (w in wordSet) score += if (w.length >= 4) 2 else 1
        }
        if (score > best) best = score
    }
    return best
}

private fun analyzeText(text: String): ScriptProfile {
    var hasCjk = false
    var hasKana = false
    var hasHangul = false
    var hasCyrillic = false
    var hasArabic = false
    var hasLatinLetter = false
    var hasDiacritic = false
    var otherLetters = 0
    var latinLetters = 0
    var totalLetters = 0
    val word = StringBuilder()
    val latinWords = ArrayList<String>()
    fun flushWord() {
        if (word.isNotEmpty()) {
            latinWords.add(stripAccents(word.toString()))
            word.clear()
        }
    }
    for (ch in text) {
        when (ch) {
            in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF', in '\uF900'..'\uFAFF' -> {
                hasCjk = true; totalLetters++; flushWord()
            }
            in '\u3040'..'\u30FF' -> { hasKana = true; totalLetters++; flushWord() }
            in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> { hasHangul = true; totalLetters++; flushWord() }
            in '\u0400'..'\u04FF' -> { hasCyrillic = true; totalLetters++; flushWord() }
            in '\u0600'..'\u06FF' -> { hasArabic = true; totalLetters++; flushWord() }
            in 'a'..'z', in 'A'..'Z' -> {
                hasLatinLetter = true; latinLetters++; totalLetters++
                word.append(ch.lowercaseChar())
            }
            else -> {
                if (isDiacriticLatin(ch)) {
                    hasLatinLetter = true; hasDiacritic = true; latinLetters++; totalLetters++
                    word.append(ch.lowercaseChar())
                } else {
                    if (ch.isLetter()) {
                        otherLetters++; totalLetters++
                    }
                    flushWord()
                }
            }
        }
    }
    flushWord()
    return ScriptProfile(
        hasCjk, hasKana, hasHangul, hasCyrillic, hasArabic,
        hasLatinLetter, hasDiacritic, otherLetters, latinLetters, totalLetters, latinWords,
    )
}

/** 带变音的拉丁字母（Latin-1 增补 + Latin 扩展，正常英文词里没有）。 */
private fun isDiacriticLatin(ch: Char): Boolean {
    if (!ch.isLetter()) return false
    return ch in '\u00C0'..'\u024F' || ch in '\u1E00'..'\u1EFF'
}

/** 去掉变音符号（NFD 分解后丢组合记号；ß/æ/œ/ø/đ/ł 等手动映射），供词表比对。 */
private fun stripAccents(s: String): String {
    val decomposed = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
    val sb = StringBuilder()
    for (ch in decomposed) {
        when (ch) {
            in '\u0300'..'\u036F' -> { /* 组合变音记号，丢掉 */ }
            'ß' -> sb.append("ss")
            'æ' -> sb.append("ae")
            'œ' -> sb.append("oe")
            'ø' -> sb.append("o")
            'đ' -> sb.append("d")
            'ł' -> sb.append("l")
            'þ' -> sb.append("th")
            'ð' -> sb.append("d")
            'ħ' -> sb.append("h")
            'ŋ' -> sb.append("n")
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * 法/西/德/意/葡/荷六种高频词表（小写、去变音后比对）。
 * 已剔除英文同形词（如法 pour/tout、德 war/tag、意 solo/tempo、西 favor、
 * 葡 logo、荷 van/met 等），剩下的词在英文里基本不出现；短词（<4 字母）
 * 只计 1 分，须两个以上才认定，单个短词不触发。
 */
private val FRENCH_WORDS = setOf(
    "bonjour", "bonsoir", "salut", "merci", "oui", "vous", "nous", "ils", "elles",
    "dans", "avec", "sont", "qui", "que", "mais", "tous", "toute", "toutes",
    "ce", "cet", "cette", "ces", "aux", "des", "les", "une", "aussi", "bien",
    "faire", "etre", "avoir", "chez", "tres", "jamais", "toujours", "souvent",
    "beaucoup", "peu", "mon", "mes", "ton", "tes", "notre", "votre", "leur",
    "leurs", "du", "au", "pas", "sur", "alors", "donc", "comme", "sans", "sous",
    "entre", "apres", "avant", "madame", "monsieur", "peux", "veut", "pouvez",
    "allons", "viens", "voir", "aller", "venir", "suis", "sommes", "etes", "ont",
    "avons", "avez", "vais", "vas", "allez", "vont", "dit", "fait", "sais",
    "sait", "savons", "savez", "savent", "peut", "pouvons", "peuvent", "dois",
    "doit", "devons", "devez", "doivent", "veux", "voulons", "voulez", "veulent",
    "non", "faut", "voici", "voila", "demain", "hier", "bientot",
)
private val SPANISH_WORDS = setOf(
    "hola", "gracias", "como", "estas", "esta", "este", "quiero", "tengo",
    "buenos", "dias", "noches", "hasta", "luego", "donde", "cuando", "porque",
    "tambien", "siempre", "nunca", "ahora", "hoy", "ayer", "manana", "mucho",
    "poco", "bueno", "malo", "grande", "pequeno", "casa", "vida", "tiempo",
    "dia", "noche", "hombre", "mujer", "nino", "amigo", "perdon", "siento",
    "nada", "ella", "ellos", "ellas", "nosotros", "vosotros", "una", "uno",
    "para", "pero", "mas", "muy", "bien", "yo", "tu", "su", "sus", "mi", "mis",
    "estos", "estas", "eso", "esa", "aqui", "ahi", "alli", "entonces", "despues",
    "antes", "durante", "entre", "hacia", "desde", "sobre", "bajo", "tras",
    "segun", "aunque", "mientras", "se", "te", "le", "les", "los", "las", "el",
)
private val GERMAN_WORDS = setOf(
    "und", "ist", "ein", "eine", "nicht", "von", "mit", "sich", "des", "auf",
    "aber", "auch", "noch", "schon", "habe", "sind", "wurde", "kann", "darf",
    "soll", "muss", "haben", "sein", "werden", "danke", "hallo", "guten",
    "morgen", "bitte", "tschuss", "ja", "nein", "bist", "hast", "willst",
    "kannst", "musst", "sollst", "darfst", "sehr", "kein", "keine", "alle",
    "alles", "viele", "wenig", "mehr", "wieder", "immer", "nie", "oft", "dann",
    "jetzt", "heute", "gestern", "leider", "gern", "viel", "haus", "leben",
    "zeit", "nacht", "mann", "frau", "freund", "willkommen", "tschuldigung",
)
private val ITALIAN_WORDS = setOf(
    "ciao", "grazie", "prego", "sono", "anche", "bene", "voglio", "posso",
    "buongiorno", "buonasera", "cosa", "quando", "perche", "sempre", "mai",
    "ora", "oggi", "ieri", "domani", "molto", "poco", "buono", "casa",
    "giorno", "notte", "uomo", "donna", "bambino", "amico", "scusa",
    "arrivederci", "salve", "allora", "quindi", "ancora", "gia", "tutto",
    "tutti", "questa", "questo", "quello", "nella", "della", "sei", "siamo",
    "siete", "hanno", "deve", "devono", "faccio", "detto", "andare", "venire",
    "vedere", "sapere", "volere", "potere", "dovere", "mangiare", "bere",
    "dormire", "parlare", "capire", "piacere", "essere", "avere", "che", "di",
    "non", "una", "uno",
)
private val PORTUGUESE_WORDS = setOf(
    "ola", "obrigado", "obrigada", "voce", "nao", "muito", "bom", "boa",
    "noite", "quero", "posso", "como", "esta", "estou", "para", "por", "uma",
    "este", "sao", "bem", "mais", "sempre", "nunca", "agora", "hoje", "ontem",
    "amanha", "casa", "homem", "mulher", "crianca", "amigo", "desculpe",
    "onde", "quando", "porque", "tambem", "tudo", "todos", "isso", "isto",
    "aquele", "minha", "nosso", "ele", "ela", "eles", "elas", "nos", "voces",
    "tenho", "tem", "temos", "sou", "foi", "vou", "vai", "vamos", "fico",
    "fica", "sei", "sabe", "sabem", "pode", "podem", "deve", "devem", "quer",
    "querem", "gosto", "gosta", "adoro", "preciso", "fala", "falar", "dizer",
    "ver", "vir", "ir", "estar", "ser", "ter", "fazer", "dar", "ficar",
    "poder", "dever", "querer", "gostar", "precisar", "beber", "dormir",
    "viver", "morar", "trabalhar", "estudar", "jogar", "ouvir", "olhar",
)
private val DUTCH_WORDS = setOf(
    "het", "een", "ik", "te", "niet", "aan", "bij", "als", "voor", "zijn",
    "dit", "deze", "maar", "ook", "nog", "hij", "zij", "wij", "uw", "mijn",
    "haar", "hun", "ons", "jullie", "bent", "hebt", "kan", "moet", "wil",
    "goed", "hallo", "dank", "graag", "ziens", "goedemorgen", "goedendag",
    "alstublieft", "ja", "nee", "hoe", "waar", "wanneer", "waarom", "omdat",
    "altijd", "nooit", "nu", "vandaag", "morgen", "gisteren", "veel", "weinig",
    "groot", "klein", "huis", "leven", "tijd", "dag", "nacht", "vrouw",
    "vriend", "bedankt", "leuk", "mooi", "lekker", "doen", "gaan", "komen",
    "zien", "weten", "willen", "kunnen", "moeten", "mogen", "zullen", "hebben",
    "worden", "blijven", "geven", "nemen", "maken", "vinden", "denken",
    "zeggen", "praten", "horen", "helpen", "spelen", "werken", "wonen",
    "eten", "drinken", "slapen", "lopen", "zitten", "staan", "liggen",
    "lezen", "schrijven", "leren", "begrijpen", "voelen", "geloven", "hopen",
    "wachten", "zoeken", "vragen", "antwoorden", "vertellen", "laten",
    "beginnen", "proberen", "gebeuren", "lijken", "houden", "zetten",
    "stellen", "brengen", "halen", "krijgen", "verliezen", "winnen",
    "betalen", "kosten", "duren", "heten", "noemen",
)
private val LATIN_LANGUAGE_WORDS =
    listOf(FRENCH_WORDS, SPANISH_WORDS, GERMAN_WORDS, ITALIAN_WORDS, PORTUGUESE_WORDS, DUTCH_WORDS)

/** 最常见英文词（整词比对）：拉丁文里一个都找不到，才认定“不是英文”。 */
private val ENGLISH_WORDS = setOf(
    "the", "be", "to", "of", "and", "a", "in", "that", "it", "he", "was", "for",
    "on", "are", "as", "with", "his", "they", "i", "at", "this", "have", "from",
    "or", "one", "had", "by", "but", "not", "what", "all", "were", "we", "when",
    "your", "can", "said", "there", "use", "an", "each", "which", "she", "do",
    "how", "their", "if", "will", "up", "other", "about", "out", "many", "then",
    "them", "these", "so", "some", "her", "would", "make", "like", "him", "into",
    "time", "has", "look", "two", "more", "write", "go", "see", "number", "no",
    "way", "could", "people", "my", "than", "first", "water", "been", "call",
    "who", "oil", "its", "now", "find", "long", "down", "day", "did", "get",
    "come", "made", "may", "part", "over", "new", "sound", "take", "only",
    "little", "work", "know", "place", "year", "live", "me", "back", "give",
    "most", "very", "after", "thing", "our", "just", "name", "good", "sentence",
    "man", "think", "say", "great", "where", "help", "through", "much",
    "before", "line", "right", "too", "mean", "old", "any", "same", "tell",
    "boy", "follow", "came", "want", "show", "also", "around", "form", "three",
    "small", "set", "put", "end", "does", "another", "well", "large", "must",
    "big", "even", "such", "because", "turn", "here", "why", "ask", "went",
    "men", "read", "need", "land", "different", "home", "us", "move", "try",
    "kind", "hand", "picture", "again", "change", "off", "play", "spell",
    "air", "away", "animal", "house", "point", "page", "letter", "mother",
    "answer", "found", "study", "still", "learn", "should", "world", "high",
    "every", "near", "add", "food", "between", "own", "below", "country",
    "plant", "last", "school", "father", "keep", "tree", "never", "start",
    "city", "earth", "eye", "light", "thought", "head", "under", "story",
    "saw", "left", "few", "while", "along", "might", "close", "something",
    "seem", "next", "hard", "open", "example", "begin", "life", "always",
    "those", "both", "paper", "together", "got", "group", "often", "run",
    "important", "until", "children", "side", "feet", "car", "mile", "night",
    "walk", "white", "sea", "began", "grow", "took", "river", "four", "carry",
    "state", "once", "book", "hear", "stop", "without", "second", "later",
    "miss", "idea", "enough", "eat", "face", "watch", "far", "real", "almost",
    "let", "above", "girl", "sometimes", "mountains", "cut", "young", "talk",
    "soon", "list", "song", "leave", "family", "body", "music", "color",
    "stand", "sun", "questions", "fish", "area", "mark", "dog", "horse",
    "birds", "problem", "complete", "room", "knew", "since", "ever", "piece",
    "told", "usually", "friends", "easy", "heard", "order", "red", "door",
    "sure", "become", "top", "ship", "across", "today", "during", "short",
    "better", "best", "low", "hours", "black", "whole", "measure", "remember",
    "early", "waves", "reached", "listen", "wind", "rock", "space", "covered",
    "fast", "several", "hold", "himself", "toward", "five", "step", "morning",
    "passed", "true", "hundred", "against", "pattern", "table", "north",
    "slowly", "money", "map", "busy", "pulled", "draw", "voice", "seen",
    "cold", "cried", "plan", "notice", "south", "sing", "war", "ground",
    "fall", "king", "town", "unit", "figure", "certain", "field", "travel",
    "wood", "fire", "upon", "done", "road", "ten", "fly", "gave", "box",
    "finally", "wait", "correct", "quickly", "person", "became", "shown",
    "minutes", "strong", "verb", "stars", "front", "feel", "fact", "inches",
    "street", "decided", "contain", "course", "surface", "produce",
    "building", "ocean", "class", "note", "nothing", "rest", "carefully",
    "scientists", "inside", "wheels", "stay", "green", "known", "island",
    "week", "less", "machine", "base", "ago", "stood", "plane", "system",
    "behind", "ran", "round", "boat", "game", "force", "brought", "understand",
    "warm", "common", "bring", "explain", "dry", "though", "language",
    "shape", "deep", "thousands", "yes", "clear", "yet", "government",
    "filled", "heat", "full", "hot", "check", "object", "am", "rule", "among",
    "noun", "power", "cannot", "able", "six", "size", "dark", "ball",
    "material", "special", "heavy", "fine", "pair", "circle", "include",
    "built", "matter", "square", "perhaps", "pick", "simple", "cells",
    "paint", "mind", "love", "cause", "rain", "exercise", "legs", "eggs",
    "yeah", "ok", "okay", "hi", "hello", "hey", "thanks", "thank", "please",
    "sorry", "welcome", "happy", "birthday", "friend", "really", "chat",
    "message", "photo", "video", "link", "channel", "admin", "user", "account",
    "phone", "code", "password", "settings", "app", "version", "update",
    "download", "install", "error", "failed", "success", "loading",
    "standard", "product", "company", "program", "project", "meeting",
    "report", "result", "process", "research", "information", "education",
    "business", "market", "actually", "probably", "maybe", "definitely",
    "available", "possible", "necessary", "experience", "history",
    "community", "support", "control", "quality", "security", "network",
    "computer", "internet", "website", "online", "digital", "mobile", "email",
    "month", "moment", "job", "team", "student", "teacher", "parent",
    "child", "woman", "women", "stuff", "speak", "send", "receive", "save",
    "delete", "create", "search", "test", "hope", "wish", "sleep", "drink",
    "drive", "buy", "sell", "pay", "free", "cheap", "hotel", "flight", "trip",
    "vacation", "holiday", "weekend", "evening", "afternoon", "tonight",
    "already", "nice", "cool", "wrong", "false", "weak", "slow", "quick",
)
