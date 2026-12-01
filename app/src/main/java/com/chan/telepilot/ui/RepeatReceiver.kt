package com.chan.telepilot.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chan.telepilot.data.SettingsStore

/**
 * 重复通知（0.2.8，通知页 → 其它 → 重复通知）。
 * AlarmManager 到点触发：只要还有未读消息，就再推一条摘要提醒；
 * 没有未读了就静默跳过。间隔改了/关了由 NotificationHelper.scheduleRepeat
 * 重排；重启后 App 打开时 MainActivity 会重新排一次。
 */
class RepeatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = SettingsStore(context)
        if (settings.notifRepeatMinutes.value <= 0) return
        val total = settings.lastUnreadTotal.value
        if (total <= 0) return
        NotificationHelper.postSummaryNotification(
            context,
            settings,
            total,
            settings.lastUnreadChats.value,
        )
    }
}
