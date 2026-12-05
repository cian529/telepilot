package com.chan.telepilot.ui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.chan.telepilot.MainActivity
import com.chan.telepilot.R
import com.chan.telepilot.data.SettingsStore

/**
 * 通知渠道与后台新消息通知（0.2.5，设置 → 通知的真功能）。
 *
 * - 三个渠道：私聊 / 群组 / 频道（IMPORTANCE_DEFAULT），应用启动时创建。
 * - 声音/震动开关真正作用到渠道上：改开关时按同一 channelId 重建渠道，
 *   声音（默认提示音 / 静音）与震动（开/关）立即生效。
 *   注意：渠道建好后 importance 是用户说了算、应用改不了，所以“通知总开关”
 *   不靠 importance 实现——它靠 TDLib 的 muteFor（服务端静音，真实）+
 *   本地偏好（后台收到消息先查偏好，关了就不弹）。
 * - 后台收到新消息（MainActivity 收集 UpdateNewMessage、应用不在前台时）
 *   在这里弹一条通知；预览关了只显示“有新消息”，不露内容。
 */
object NotificationHelper {
    const val CHANNEL_PRIVATE = "telepilot_private"
    const val CHANNEL_GROUP = "telepilot_group"
    const val CHANNEL_CHANNEL = "telepilot_channel"
    /** 0.2.8：后台保活服务渠道。 */
    const val CHANNEL_SERVICE = "telepilot_service"
    /** 0.2.8：重复通知的固定通知 id（重推时覆盖上一条摘要）。 */
    const val NOTIFICATION_ID_SUMMARY = 9001

    const val SCOPE_PRIVATE = "private"
    const val SCOPE_GROUP = "group"
    const val SCOPE_CHANNEL = "channel"
    /** 0.2.52：通知点按直达对话的 extra（MainActivity 读了开对应对话页）。 */
    const val EXTRA_OPEN_CHAT_ID = "telepilot_open_chat_id"
    const val EXTRA_OPEN_CHAT_TITLE = "telepilot_open_chat_title"

    fun channelIdFor(scope: String): String = when (scope) {
        SCOPE_GROUP -> CHANNEL_GROUP
        SCOPE_CHANNEL -> CHANNEL_CHANNEL
        else -> CHANNEL_PRIVATE
    }

    fun channelNameFor(scope: String): String = when (scope) {
        SCOPE_GROUP -> "群组消息"
        SCOPE_CHANNEL -> "频道消息"
        else -> "私聊消息"
    }

    private fun notificationManager(context: Context): NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    /** 应用启动时建三个渠道（按当前偏好定重要性/声音/震动）。 */
    fun createChannels(context: Context, settings: SettingsStore) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = notificationManager(context) ?: return
        for (scope in listOf(SCOPE_PRIVATE, SCOPE_GROUP, SCOPE_CHANNEL)) {
            manager.createNotificationChannel(buildChannel(settings, scope))
        }
        // 0.2.8：后台保活服务渠道（低重要性，不响铃）。
        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "后台服务",
            NotificationManager.IMPORTANCE_LOW,
        )
        serviceChannel.description = "CianGram 后台保活服务"
        manager.createNotificationChannel(serviceChannel)
    }

    /** 某范围的开关改了之后调用：按同一 channelId 重建，声音/震动立即生效。 */
    fun applyScope(context: Context, settings: SettingsStore, scope: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        notificationManager(context)?.createNotificationChannel(buildChannel(settings, scope))
    }

    private fun buildChannel(settings: SettingsStore, scope: String): NotificationChannel {
        val enabled = settings.isNotifEnabled(scope)
        val soundOn = settings.notifSound(scope).value
        val vibrationOn = settings.notifVibration(scope).value
        val channel = NotificationChannel(
            channelIdFor(scope),
            channelNameFor(scope),
            if (enabled) NotificationManager.IMPORTANCE_DEFAULT
            else NotificationManager.IMPORTANCE_LOW,
        )
        channel.description = when (scope) {
            SCOPE_GROUP -> "群组新消息提醒"
            SCOPE_CHANNEL -> "频道新消息提醒"
            else -> "私聊新消息提醒"
        }
        if (soundOn) {
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            channel.setSound(soundUri, attributes)
        } else {
            channel.setSound(null, null)
        }
        channel.enableVibration(vibrationOn)
        if (vibrationOn) channel.vibrationPattern = longArrayOf(0, 200, 100, 200)
        // 0.2.8：启动器角标开关（部分桌面不支持，关了角标不显示）。
        channel.setShowBadge(settings.notifBadgeLauncher.value)
        return channel
    }

    /** 弹一条后台新消息通知。没给 POST_NOTIFICATIONS 权限时直接跳过（不抛异常）。
     * 0.2.52：点通知直达那个对话（以前只回聊天列表，还得自己翻找）；highPriority
     * 时置顶横幅提醒（777000 登录确认这类安全消息用）。 */
    fun postNewMessage(
        context: Context,
        settings: SettingsStore,
        chatId: Long,
        chatTitle: String,
        previewText: String,
        scope: String,
        /** 0.2.8：启动器角标数（按“统计未读消息/对话”偏好算好传进来），null 表示不设。 */
        badgeCount: Int? = null,
        highPriority: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!settings.isNotifEnabled(scope)) return
        val showPreview = settings.isNotifPreview(scope)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
            putExtra(EXTRA_OPEN_CHAT_TITLE, chatTitle)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            chatId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelIdFor(scope))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(chatTitle.ifBlank { "CianGram" })
            .setContentText(if (showPreview) previewText.ifBlank { "[新消息]" } else "有新消息")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(
                if (highPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )
            .apply {
                // 0.2.8：启动器角标（开着才设数字，关了不设）。
                if (settings.notifBadgeLauncher.value && badgeCount != null) {
                    setNumber(badgeCount)
                    setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                }
            }
            .build()
        try {
            notificationManager(context)?.notify(chatId.toInt(), notification)
        } catch (_: Exception) {
            // 通知被系统拦截等情况不影响主流程。
        }
    }

    /** 重复通知的摘要（0.2.8，RepeatReceiver 定时重推：还有未读就再提醒一次）。 */
    fun postSummaryNotification(
        context: Context,
        settings: SettingsStore,
        totalUnread: Int,
        unreadChats: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_SUMMARY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (settings.notifBadgeCountMessages.value) {
            "您有 $totalUnread 条未读消息（$unreadChats 个对话）"
        } else {
            "$unreadChats 个对话有未读消息"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_PRIVATE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("CianGram")
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .apply {
                if (settings.notifBadgeLauncher.value) {
                    setNumber(if (settings.notifBadgeCountMessages.value) totalUnread else unreadChats)
                    setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
                }
            }
            .build()
        try {
            notificationManager(context)?.notify(NOTIFICATION_ID_SUMMARY, notification)
        } catch (_: Exception) {
            // 通知被系统拦截等情况不影响主流程。
        }
    }

    /** 发送提示音（0.2.8，应用内通知 → 发送提示音开着时，发送成功响一声默认提示音）。 */
    fun playSendSound(context: Context, settings: SettingsStore) {
        if (!settings.notifInAppSendSound.value) return
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context, uri)?.play()
        } catch (_: Exception) {
            // 铃声播不出来不影响发送。
        }
    }

    // ------------------------------------------------------------ 重复通知（0.2.8）

    /** 按间隔排重复通知（AlarmManager 不精确重复；间隔改了或关了都先取消再重排）。 */
    fun scheduleRepeat(context: Context, settings: SettingsStore) {
        val minutes = settings.notifRepeatMinutes.value
        cancelRepeat(context)
        if (minutes <= 0) return
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
            ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            android.content.Intent(context, RepeatReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val intervalMs = minutes * 60_000L
        alarm.setInexactRepeating(
            android.app.AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + intervalMs,
            intervalMs,
            pendingIntent,
        )
    }

    /** 取消重复通知。 */
    fun cancelRepeat(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
            ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            android.content.Intent(context, RepeatReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarm.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    // ------------------------------------------------------------ 后台服务常驻（0.2.8）

    /** 开/关后台保活服务（前台服务，START_STICKY）。 */
    fun setKeepAlive(context: Context, enabled: Boolean) {
        val intent = android.content.Intent(context, KeepAliveService::class.java)
        try {
            if (enabled) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        } catch (_: Exception) {
            // 后台启动前台服务被系统拦住时不崩（用户在设置页手动开时是前台，一般不会拦）。
        }
    }
}
