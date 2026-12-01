package com.chan.telepilot.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import com.chan.telepilot.R
import com.chan.telepilot.data.ChatItem

/**
 * 直接分享（0.2.7）：把最近 4 个聊天发布为长期动态快捷方式，
 * 系统分享面板里直接出现这些聊天，点一个就把内容发过去。
 * 开关关掉时清空全部动态快捷方式。
 * 要求：MainActivity 须声明 ACTION_SEND intent-filter（Manifest 里已加），
 * 快捷方式的 intent 须带 extra "telepilot_share_chat_id" 指明目标聊天。
 */
object DirectShareHelper {
    const val EXTRA_SHARE_CHAT_ID = "telepilot_share_chat_id"
    const val MAX_SHORTCUTS = 4

    fun publish(context: Context, chats: List<ChatItem>) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val shortcuts = chats.take(MAX_SHORTCUTS).map { chat ->
            val intent = Intent(
                context,
                com.chan.telepilot.MainActivity::class.java,
            ).apply {
                action = Intent.ACTION_SEND
                putExtra(EXTRA_SHARE_CHAT_ID, chat.id)
            }
            ShortcutInfo.Builder(context, "direct_share_${chat.id}")
                .setShortLabel(chat.title)
                .setLongLabel(chat.title)
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(intent)
                .setLongLived(true)
                .build()
        }
        try {
            manager.dynamicShortcuts = shortcuts
        } catch (_: Exception) {
            // 部分 ROM 限制动态快捷方式数量或拒绝长驻：静默失败，不影响主流程。
        }
    }

    fun clear(context: Context) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        try {
            manager.removeAllDynamicShortcuts()
        } catch (_: Exception) {
        }
    }
}
