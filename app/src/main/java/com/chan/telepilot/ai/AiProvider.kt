package com.chan.telepilot.ai

/**
 * AI 供应商（0.2.40，照 TerShell 0.13.0 的 AiProvider 口径）。
 * 两家都走 OpenAI chat completions 形状（Groq 与 Gemini 都有 OpenAI 兼容端点），
 * 共用同一套 AiChatClient，只换 baseUrl / model / key。
 * 0.2.77.1：加 Cloudflare Workers AI（第三家，可在设置里选为 AI 助手供应商；
 * 智能体里仍是 Groq → Gemini → Cloudflare 的固定备用顺位）。CF 不走 OpenAI
 * 兼容端点，baseUrl 只是占位，绝不能进 AiChatClient.chat（见那里的 guard）。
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
    ),
    Cloudflare(
        id = "cloudflare",
        displayName = "Cloudflare",
        keyLabel = "Cloudflare API Token",
        host = "api.cloudflare.com",
        keyUrl = "https://dash.cloudflare.com/profile/api-tokens",
        model = "@cf/mistralai/mistral-small-3.1-24b-instruct",
        baseUrl = "https://api.cloudflare.com/client/v4/accounts/",
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: Groq
    }
}
