package com.chan.telepilot.ai

/**
 * AI 供应商（0.2.40，照 TerShell 0.13.0 的 AiProvider 口径）。
 * 两家都走 OpenAI chat completions 形状（Groq 与 Gemini 都有 OpenAI 兼容端点），
 * 共用同一套 AiChatClient，只换 baseUrl / model / key。
 * Key 绝不写日志、不进备份，只放 Authorization 头发给对应域名。
 */
enum class AiProvider(
    val id: String,
    val displayName: String,
    val keyLabel: String,
    val host: String,
    val keyUrl: String,
    val model: String,
    val baseUrl: String,
) {
    Groq(
        id = "groq",
        displayName = "Groq",
        keyLabel = "Groq API Key",
        host = "api.groq.com",
        keyUrl = "https://console.groq.com/keys",
        model = "openai/gpt-oss-120b",
        baseUrl = "https://api.groq.com/openai/v1/",
    ),
    Gemini(
        id = "gemini",
        displayName = "Gemini",
        keyLabel = "Gemini API Key",
        host = "generativelanguage.googleapis.com",
        keyUrl = "https://aistudio.google.com/app/apikey",
        model = "gemini-2.5-flash",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/",
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: Groq
    }
}
