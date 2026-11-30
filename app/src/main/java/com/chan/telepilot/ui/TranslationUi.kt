package com.chan.telepilot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chan.telepilot.data.ChatMessage
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.Translator
import kotlinx.coroutines.launch

/**
 * 带翻译的气泡文本（v1 翻译模块，全新实现）。
 *
 * 显示原文；翻译开关开着、且消息非己方发出、原文非空时，右下角给“翻译”按钮。
 * 点后调 translator.translate，译文显示在原文下方（同时填 message.translation，
 * 供以后复用）；再点收起。翻译失败显示“翻译失败”，按钮可重试。
 * 翻译在协程里跑、失败只置状态，不抛异常、不卡界面、不闪退。
 */
@Composable
fun MessageTextWithTranslation(
    message: ChatMessage,
    settings: SettingsStore,
    translator: Translator,
    modifier: Modifier = Modifier,
) {
    val translateEnabled by settings.translateEnabled.collectAsState()
    val targetLang by settings.translateTargetLang.collectAsState()
    val scope = rememberCoroutineScope()

    // 文本变了（消息被编辑）就重置翻译态，避免旧译文挂在新文本下。
    val stateKey = message.id to message.text
    var translated by remember(stateKey) { mutableStateOf(message.translation) }
    var showTranslation by remember(stateKey) { mutableStateOf(false) }
    var translating by remember(stateKey) { mutableStateOf(false) }
    var failed by remember(stateKey) { mutableStateOf(false) }

    // 纯链接/纯 URL 的消息不显示翻译按钮：去掉 URL 后剩余内容里没有任何字母就不翻译。
    val canTranslate = translateEnabled && !message.isOutgoing &&
        message.text.isNotBlank() && hasTranslatableText(message.text)

    Column(modifier = modifier) {
        Text(
            text = message.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (canTranslate) {
            if (showTranslation && translated != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = translated!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                ) {
                    Text(
                        text = when {
                            translating -> "翻译中…"
                            showTranslation -> "收起译文"
                            else -> "翻译"
                        },
                        style = MaterialTheme.typography.labelMedium,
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
