package com.chan.telepilot.tdlib

/**
 * 翻译结果进程级缓存（0.2.20）。
 *
 * 背景：ChatRepository 每次拉取/更新消息都用 toChatMessage() 重新生成
 * ChatMessage 实例（translation 默认 null），所以 TranslationState 里
 * `message.translation = result` 写进的缓存只活在旧实例上——列表一刷新
 * （新消息进来、分页、上滑加载）就丢了。气泡滚出可见被 LazyColumn 销毁
 * 后再回来，新的 TranslationState 读不到缓存，只能重新花额度再翻一次；
 * 重翻一旦失败（限流/抖动），这条消息就一直不显示译文，看起来就是
 * “有时翻有时不翻”，还白白烧掉 MyMemory 每天 5000 字符的额度。
 *
 * 这个缓存按 (chatId, messageId, 目标语言) 存成功译文，进程内有效；
 * 自动/手动翻译成功都写一份，重建气泡时先查缓存，命中直接显示，不走网络。
 * 只存成功结果，失败不进缓存；上限 1000 条（LRU 淘汰），不落盘。
 */
object TranslationCache {
    private const val MAX_ENTRIES = 1000

    private val cache =
        object : LinkedHashMap<Triple<Long, Long, String>, String>(128, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Triple<Long, Long, String>, String>,
            ): Boolean = size > MAX_ENTRIES
        }

    @Synchronized
    fun get(chatId: Long, messageId: Long, targetLang: String): String? =
        cache[Triple(chatId, messageId, targetLang)]

    @Synchronized
    fun put(chatId: Long, messageId: Long, targetLang: String, translation: String) {
        cache[Triple(chatId, messageId, targetLang)] = translation
    }
}
