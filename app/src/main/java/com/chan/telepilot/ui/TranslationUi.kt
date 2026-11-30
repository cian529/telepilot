package com.chan.telepilot.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.tdlib.needsTranslation
import kotlinx.coroutines.launch

/**
 * 带翻译的气泡文本（v1 翻译模块，全新实现；0.2.2 加自动翻译）。
 *
 * 显示原文；翻译开关开着、且消息非己方发出、原文非空时，右下角给“翻译”按钮。
 * 点后调 translator.translate，译文显示在原文下方（同时填 message.translation，
 * 供以后复用）；再点收起。翻译失败显示“翻译失败”，按钮可重试。
 * 翻译在协程里跑、失败只置状态，不抛异常、不卡界面、不闪退。
 *
 * 自动翻译（0.2.2，Turrit 式）：设置里“自动翻译”开关默认开；打开聊天时，
 * 目标语言之外的外语消息自动翻译，译文显示在原文下方（保留原文），点译文
 * 可切回只看原文；手动“翻译”按钮保留当兜底。
 * 额度保护：只翻语言不同的消息（needsTranslation 启发式判断）；同一条消息
 * 只自动翻一次、结果进 message.translation 缓存；自动翻译只在气泡进入
 * 组合（即滚动到可见）时触发，配合 Translator 里的 3 路并发上限，不会
 * 一次把 50 条全并发翻出去；自动失败静默留原文、不报错不刷屏。
 * 翻译失败不影响聊天加载：翻译全在后台协程跑，打开聊天不等待翻译。
 *
 * @param secondaryColor 气泡内次级文字色（时间戳同色）：在气泡底色上要看得清；
 * 不传时用主题的 onSurfaceVariant / primary（列表等非气泡场景）。
 */
@Composable
fun MessageTextWithTranslation(
    message: ChatMessage,
    settings: SettingsStore,
    translator: Translator,
    modifier: Modifier = Modifier,
    secondaryColor: Color? = null,
) {
    val translateEnabled by settings.translateEnabled.collectAsState()
    val autoTranslate by settings.autoTranslate.collectAsState()
    val targetLang by settings.translateTargetLang.collectAsState()
    val scope = rememberCoroutineScope()

    // 文本变了（消息被编辑）就重置翻译态，避免旧译文挂在新文本下。
    val stateKey = message.id to message.text
    var translated by remember(stateKey) { mutableStateOf(message.translation) }
    var showTranslation by remember(stateKey) { mutableStateOf(false) }
    var translating by remember(stateKey) { mutableStateOf(false) }
    var failed by remember(stateKey) { mutableStateOf(false) }
    // 自动翻译是否已试过（失败后不再自动重试，手动按钮仍可重试）。
    var autoAttempted by remember(stateKey) { mutableStateOf(false) }

    // 纯链接/纯 URL 的消息不显示翻译按钮：去掉 URL 后剩余内容里没有任何字母就不翻译。
    val canTranslate = translateEnabled && !message.isOutgoing &&
        message.text.isNotBlank() && hasTranslatableText(message.text)

    // 自动翻译：气泡进入组合（滚动到可见）时触发一次。
    LaunchedEffect(stateKey, autoTranslate, targetLang) {
        if (!autoTranslate || !canTranslate) return@LaunchedEffect
        if (!needsTranslation(message.text, targetLang)) return@LaunchedEffect
        if (translated != null) {
            // 已有缓存译文（滚动回来 / 分页保留），自动展开显示。
            showTranslation = true
            return@LaunchedEffect
        }
        if (autoAttempted || translating) return@LaunchedEffect
        autoAttempted = true
        translating = true
        try {
            val result = runCatching {
                translator.translate(message.text, targetLang)
            }.getOrNull()
            if (!result.isNullOrBlank()) {
                message.translation = result
                translated = result
                showTranslation = true
            }
        } finally {
            // 取消（滚出可见/切目标语言）也要复位，否则按钮会一直卡“翻译中…”。
            translating = false
        }
        // 自动失败静默：不置 failed、不显示“翻译失败”，留原文；手动按钮仍可重试。
    }

    val translatedTextColor = secondaryColor ?: MaterialTheme.colorScheme.onSurfaceVariant
    val buttonTextColor = secondaryColor ?: MaterialTheme.colorScheme.primary
    val dividerColor = secondaryColor?.copy(alpha = 0.4f)
        ?: MaterialTheme.colorScheme.outline

    Column(modifier = modifier) {
        Text(
            text = message.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (canTranslate) {
            if (showTranslation && translated != null) {
                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = dividerColor,
                )
                Spacer(modifier = Modifier.height(4.dp))
                // 点译文切回只看原文（再点“翻译”按钮可重新展开缓存的译文）。
                Text(
                    text = translated!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = translatedTextColor,
                    modifier = Modifier.clickable { showTranslation = false },
                )
            }
            if (failed) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "翻译失败",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        when {
                            showTranslation -> showTranslation = false
                            translated != null -> {
                                failed = false
                                showTranslation = true
                            }
                            translating -> { /* 翻译进行中，忽略重复点 */ }
                            else -> {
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
                                        message.translation = result
                                        translated = result
                                        showTranslation = true
                                    }
                                }
                            }
                        }
                    },
                    enabled = !translating,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = when {
                            translating -> "翻译中…"
                            showTranslation -> "收起译文"
                            else -> "翻译"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = buttonTextColor,
                    )
                }
            }
        }
    }
}

/** 去掉文本里的 URL（http(s)://…、www.…）后还剩字母（\p{L}）才值得翻译。 */
private val URL_REGEX = Regex("https?://\\S+|www\\.\\S+")
private val LETTER_REGEX = Regex("\\p{L}")

private fun hasTranslatableText(text: String): Boolean {
    val stripped = URL_REGEX.replace(text, "")
    return LETTER_REGEX.containsMatchIn(stripped)
}
