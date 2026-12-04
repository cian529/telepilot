package com.chan.telepilot.ui

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.TranslationCache
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.tdlib.translationSkipReason
import com.chan.telepilot.ui.theme.ChatBodyStyle
import com.chan.telepilot.ui.theme.ChatTimeStyle
import com.chan.telepilot.ui.theme.ChatTranslateButtonStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 自动翻译重试上限（0.2.20）：初次 + 失败后延迟重试一次。 */
private const val MAX_AUTO_ATTEMPTS = 2

/** 自动翻译重试前等待（0.2.20）：给限流/抖动留恢复时间。 */
private const val AUTO_RETRY_DELAY_MS = 3000L

/**
 * 带翻译的气泡文本（v1 翻译模块，全新实现；0.2.2 加自动翻译；0.2.3 抽状态）。
 *
 * 显示原文；翻译开关开着、且消息非己方发出、原文非空时，自动翻译把译文
 * 显示在原文下方（同时填 message.translation，供以后复用）；点译文收起。
 * 翻译失败显示“翻译失败”，手动按钮可重试。
 * 翻译在协程里跑、失败只置状态，不抛异常、不卡界面、不闪退。
 *
 * 自动翻译（0.2.2，Turrit 式）：设置里“自动翻译”开关默认开；打开聊天时，
 * 目标语言之外的外语消息自动翻译，译文显示在原文下方（保留原文），点译文
 * 可切回只看原文；手动“翻译”按钮保留当兜底。
 * 额度保护：只翻语言不同的消息（needsTranslation 启发式判断，0.2.20 重写）；
 * 自动翻译只在气泡进入组合（即滚动到可见）时触发，配合 Translator 里的
 * 3 路并发上限，不会一次把 50 条全并发翻出去；自动失败静默留原文、不报错
 * 不刷屏。
 * 0.2.20：同一条消息自动翻最多 2 次（初次失败 3 秒后重试一次）；气泡滚出
 * 可见被销毁后回来重建状态，先查进程缓存（TranslationCache）命中直接显示，
 * 不再花额度重翻；目标语言变了旧译文作废、重试额度重置；自动跳过/失败/
 * 取消都记 Log.d（TranslationAuto），手动按钮行为不动。
 * 翻译失败不影响聊天加载：翻译全在后台协程跑，打开聊天不等待翻译。
 *
 * 0.2.3：翻译状态抽成 [TranslationState]（rememberTranslationState 创建），
 * 气泡内的译文显示与气泡下方的小翻译按钮共用同一份态——按钮移出气泡后
 * 不能再各记一份 remember，否则自动翻译和手动按钮会各翻各的。
 * 按钮行原来是 fillMaxWidth（撑满气泡到最宽 75%），译文分隔线也是满宽，
 * 这就是 0.2.2 气泡臃肿的根因；0.2.3 起气泡里不再放满宽元素。
 *
 * @param secondaryColor 气泡内次级文字色（时间戳同色）：在气泡底色上要看得清；
 * 不传时用主题的 onSurfaceVariant / primary（列表等非气泡场景）。
 */
class TranslationState internal constructor(
    val message: ChatMessage,
    private val translator: Translator,
    private val scope: CoroutineScope,
) {
    var translated by mutableStateOf<String?>(message.translation)
        private set
    var showTranslation by mutableStateOf(false)
        private set
    var translating by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    // 自动翻译重试额度（0.2.20）：每个 TranslationState 生命周期内最多 2 次
    // （初次 + 失败后延迟重试一次）；气泡被销毁重建后额度重置。旧版的
    // autoAttempted 一次锁死是“有时不翻”的主因——首次失败（限流/抖动/
    // 超时）后只要气泡还留在组合里就再也不翻，手动点却能翻出来。
    private var autoAttempts = 0
    private var autoJob: Job? = null
    // 最近一次自动翻译的目标语言：变了说明用户切了目标语言，旧译文作废、
    // 额度重置（noteTargetLang）。
    private var autoTargetLang: String? = null

    /** 纯链接/纯 URL 的消息不翻译：去掉 URL 后剩余内容里没有任何字母就不翻译。 */
    fun canTranslate(translateEnabled: Boolean): Boolean =
        translateEnabled && !message.isOutgoing &&
            message.text.isNotBlank() && hasTranslatableText(message.text)

    /** 点译文切回只看原文（再点“翻译”按钮可重新展开缓存的译文）。 */
    fun collapse() {
        showTranslation = false
    }

    /** 已有缓存译文（滚动回来 / 分页保留），自动展开显示。 */
    fun expandCached() {
        if (translated != null) {
            failed = false
            showTranslation = true
        }
    }

    /** 手动翻译按钮的点击逻辑：收起译文 / 展开缓存译文 / 开始翻译。 */
    fun onTranslateClick(targetLang: String) {
        when {
            showTranslation -> showTranslation = false
            translated != null -> {
                failed = false
                showTranslation = true
            }
            translating -> { /* 翻译进行中，忽略重复点 */ }
            else -> startTranslate(targetLang)
        }
    }

    /** 翻译成功：写消息缓存 + 进程缓存（气泡重建不再重翻），展开显示。 */
    private fun applyTranslation(result: String, targetLang: String) {
        message.translation = result
        TranslationCache.put(message.chatId, message.id, targetLang, result)
        translated = result
        failed = false
        showTranslation = true
    }

    /** 从进程缓存恢复译文（气泡重建时，不走网络）。 */
    fun restoreCached(cached: String) {
        translated = cached
        failed = false
        showTranslation = true
    }

    /** 目标语言变了：旧语言的译文作废（含 message.translation 里的旧文本）。 */
    fun clearTranslation() {
        translated = null
        message.translation = null
        failed = false
        showTranslation = false
    }

    /**
     * 记录当前目标语言。首次调用只记录、返回 false；语言变了返回 true，
     * 同时重置重试额度并取消进行中的旧语言自动翻译（旧结果即使回来也不显示，
     * 只进旧语言的缓存）。
     */
    fun noteTargetLang(targetLang: String): Boolean {
        if (autoTargetLang == null) {
            autoTargetLang = targetLang
            return false
        }
        if (autoTargetLang == targetLang) return false
        autoTargetLang = targetLang
        autoAttempts = 0
        autoJob?.cancel()
        autoJob = null
        return true
    }

    /** 手动翻译：失败置 failed 显示“翻译失败”，成功缓存并展开（0.2.20 也写进程缓存）。 */
    fun startTranslate(targetLang: String) {
        translating = true
        failed = false
        scope.launch {
            val result = try {
                translator.translate(message.text, targetLang)
            } catch (_: Exception) {
                null
            }
            translating = false
            if (result.isNullOrBlank()) {
                failed = true
            } else {
                applyTranslation(result, targetLang)
            }
        }
    }

    /**
     * 自动翻译（0.2.20）：一个协程里初次 + 失败后延迟重试一次，共最多 2 次。
     * 失败静默，不置 failed、不显示“翻译失败”，但记 Log.d；取消（气泡滚出
     * 可见、协程被取消）不算失败、不耗额度——滚回来重建状态后会重新触发。
     * 语言中途被切换：旧语言的结果只进缓存，不显示。
     */
    fun tryAutoTranslate(targetLang: String) {
        // 守卫只看 autoJob：不能用 translating——语言切换时 noteTargetLang 刚取消
        // 旧任务，旧协程的 finally 还没跑到，translating 仍是 true，同步接着调
        // 这里会误判“还在翻”而直接 return，新语言就永远不翻了。
        if (autoAttempts >= MAX_AUTO_ATTEMPTS) return
        if (autoJob?.isActive == true) return
        autoJob = scope.launch {
            var attempt = autoAttempts
            while (attempt < MAX_AUTO_ATTEMPTS) {
                attempt++
                if (attempt > 1) {
                    // 重试前等 3 秒：瞬时失败（限流/抖动）立刻重试多半还是失败。
                    delay(AUTO_RETRY_DELAY_MS)
                }
                autoAttempts = attempt
                translating = true
                var result: String? = null
                try {
                    result = translator.translate(message.text, targetLang)
                } catch (e: CancellationException) {
                    Log.d(
                        "TranslationAuto",
                        "auto translate cancelled msgId=${message.id} attempt=$attempt",
                    )
                    throw e
                } catch (e: Exception) {
                    Log.d(
                        "TranslationAuto",
                        "auto translate exception msgId=${message.id} attempt=$attempt: ${e.message}",
                    )
                    result = null
                } finally {
                    translating = false
                }
                if (!result.isNullOrBlank()) {
                    if (autoTargetLang == targetLang) {
                        applyTranslation(result, targetLang)
                        Log.d(
                            "TranslationAuto",
                            "auto translate ok msgId=${message.id} attempt=$attempt target=$targetLang",
                        )
                    } else {
                        // 语言中途被切换：这个结果是旧语言的，只进缓存，不显示。
                        TranslationCache.put(message.chatId, message.id, targetLang, result)
                        Log.d(
                            "TranslationAuto",
                            "auto translate ok but stale msgId=${message.id} target=$targetLang",
                        )
                    }
                    return@launch
                }
                Log.d(
                    "TranslationAuto",
                    "auto translate failed msgId=${message.id} attempt=$attempt/$MAX_AUTO_ATTEMPTS target=$targetLang",
                )
            }
            Log.d(
                "TranslationAuto",
                "auto translate gave up msgId=${message.id} target=$targetLang",
            )
        }
    }
}

/**
 * 创建并持有翻译状态；消息文本变了（被编辑）就重建，旧译文不挂在新文本下。
 * 自动翻译在这里触发（气泡进入组合即滚动到可见时跑一次）。
 */
@Composable
fun rememberTranslationState(
    message: ChatMessage,
    settings: SettingsStore,
    translator: Translator,
    enableAutoTranslate: Boolean = true,
): TranslationState {
    val scope = rememberCoroutineScope()
    // 文本变了（消息被编辑）就重置翻译态，避免旧译文挂在新文本下。
    val stateKey = message.id to message.text
    val state = remember(stateKey) { TranslationState(message, translator, scope) }
    val translateEnabled by settings.translateEnabled.collectAsState()
    val autoTranslate by settings.autoTranslate.collectAsState()
    val powerSaver by settings.powerSaver.collectAsState()
    val targetLang by settings.translateTargetLang.collectAsState()
    val canTranslate = state.canTranslate(translateEnabled)

    // 自动翻译：气泡进入组合（滚动到可见）时触发一次。
    // 0.2.5：省电模式开着时不自动预取（只手动点“翻译”才翻），autoTranslate 开关本身不动。
    // 0.2.20：失败在 tryAutoTranslate 里延迟重试一次；气泡滚出可见被销毁后
    // 回来重建状态，先查进程缓存命中直接显示，不再花额度重翻；目标语言变了
    // 旧译文作废；自动跳过/失败/取消都记 Log.d（TranslationAuto）。
    LaunchedEffect(stateKey, autoTranslate, targetLang, powerSaver) {
        if (!enableAutoTranslate || !autoTranslate || powerSaver || !canTranslate) return@LaunchedEffect
        // 目标语言变了：上一个语言的译文作废；新语言有缓存就用缓存，没有就重翻。
        if (state.noteTargetLang(targetLang)) {
            TranslationCache.get(message.chatId, message.id, targetLang)?.let {
                state.restoreCached(it)
            } ?: state.clearTranslation()
        } else if (state.translated == null) {
            // 气泡重建（滚出可见又回来）：进程缓存里有就直接恢复，不花额度重翻。
            TranslationCache.get(message.chatId, message.id, targetLang)?.let {
                state.restoreCached(it)
            }
        }
        if (state.translated != null) {
            // 已有缓存译文（滚动回来 / 分页保留），自动展开显示。
            state.expandCached()
            return@LaunchedEffect
        }
        val skipReason = translationSkipReason(message.text, targetLang)
        if (skipReason != null) {
            Log.d(
                "TranslationAuto",
                "auto skip msgId=${message.id} reason=$skipReason target=$targetLang",
            )
            return@LaunchedEffect
        }
        state.tryAutoTranslate(targetLang)
        // 自动失败静默：不置 failed、不显示“翻译失败”，留原文；手动按钮仍可重试。
    }
    return state
}

/** 气泡内的原文 + 译文显示（0.2.3：只负责显示，不放翻译按钮，气泡里不留满宽元素）。 */
@Composable
fun MessageTextWithTranslation(
    state: TranslationState,
    secondaryColor: Color? = null,
    modifier: Modifier = Modifier,
    /** 0.2.29：正文字号（默认 ChatBodyStyle 19sp），由 MessageBubble 按设置传进来；译文同字号。 */
    textStyle: TextStyle = ChatBodyStyle,
    /** 链接颜色（0.2.7）：气泡里不用主题 primary（己方蓝紫底上看不清），由气泡方给。 */
    linkColor: Color = MaterialTheme.colorScheme.primary,
    /** 0.2.50：时间戳预留宽（只占末行）：正文按气泡整宽排版，末行尾部用不换行空格留出时间戳/浏览数的位置，不再整段右缩进。 */
    timeReserve: Dp = 0.dp,
) {
    val message = state.message
    val translatedTextColor = secondaryColor ?: MaterialTheme.colorScheme.onSurfaceVariant

    // 0.2.15：translated 取本地 val 再判空，不用 !!（state 是 var，编译器
    // 不知道上一行的 null 检查还成立）。
    val translated = state.translated
    val showTranslated = state.showTranslation && translated != null
    // 0.2.50：末行预留——把时间戳宽度折成不换行空格，追加到最后一段可见文字的末尾（只占末行，不挤整段）。
    // 空格宽约 0.25em；按 0.2em 偏保守估算，多留一点防时间戳压字。
    val reserveText = if (timeReserve > 0.dp) {
        val spaceWidth = textStyle.fontSize.value * 0.2f
        val count = (timeReserve.value / spaceWidth).toInt().coerceAtLeast(0)
        if (count > 0) "\u00A0".repeat(count) else ""
    } else ""

    Column(modifier = modifier) {
        Text(
            // 0.2.7：正文里的裸链接可点（LinkAnnotation.Url），点开走
            // LocalUriHandler（对话页按“应用内浏览器”开关提供实现）；
            // 只有链接 span 响应点击，气泡本身没有点按，不冲突。
            text = linkifyText(message.text + if (showTranslated) "" else reserveText, linkColor),
            style = textStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (state.showTranslation && translated != null) {
            Spacer(modifier = Modifier.height(4.dp))
            // 点译文切回只看原文（再点气泡下的“翻译”按钮可重新展开缓存的译文）。
            // 0.2.7：译文里带链接时不挂整行点击——链接点击和收回点击会抢手势，
            // 有链接的译文用气泡下的“收起译文”按钮收回。
            Text(
                text = linkifyText(translated + reserveText, linkColor),
                style = textStyle,
                color = translatedTextColor,
                modifier = if (UrlRegex.containsMatchIn(translated)) {
                    Modifier
                } else {
                    Modifier.clickable { state.collapse() }
                },
            )
        }
        if (state.failed) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "翻译失败",
                style = ChatTimeStyle,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/**
 * 把纯文本里的裸链接变成可点链接（0.2.7）：
 * 匹配 http(s)://… 与 www.…，末尾粘上的标点（句号/逗号/括号等）不算进 URL；
 * www. 开头的补 https:// 再打开。非链接部分原样。
 * 打开走 LocalUriHandler（Compose 1.7 的 Text 会处理 LinkAnnotation.Url 的点击）。
 */
private val UrlRegex = Regex("""https?://[^\s]+|www\.[^\s]+""")

fun linkifyText(text: String, linkColor: Color): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        for (match in UrlRegex.findAll(text)) {
            var urlEnd = match.range.last + 1
            while (urlEnd > match.range.first && text[urlEnd - 1] in ".,;:!?)]}\"'") {
                urlEnd--
            }
            if (urlEnd <= match.range.first) continue
            val url = text.substring(match.range.first, urlEnd)
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val href = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
            withLink(LinkAnnotation.Url(href)) {
                withStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                ) {
                    append(url)
                }
            }
            cursor = urlEnd
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
}

/**
 * 气泡下方的小翻译按钮（0.2.3）：放气泡外面、贴在气泡下方，小一点，
 * 不撑宽气泡。文案随状态变：翻译 / 翻译中… / 收起译文。
 */
@Composable
fun TranslateButton(
    state: TranslationState,
    targetLang: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = when {
            state.translating -> "翻译中…"
            state.showTranslation -> "收起译文"
            else -> "翻译"
        },
        style = ChatTranslateButtonStyle,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clickable(enabled = !state.translating) { state.onTranslateClick(targetLang) }
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

/** 去掉文本里的 URL（http(s)://…、www.…）后还剩字母（\p{L}）才值得翻译。 */
private val URL_REGEX = Regex("https?://\\S+|www\\.\\S+")
private val LETTER_REGEX = Regex("\\p{L}")

private fun hasTranslatableText(text: String): Boolean {
    val stripped = URL_REGEX.replace(text, "")
    return LETTER_REGEX.containsMatchIn(stripped)
}
