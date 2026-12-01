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

    const val SCOPE_PRIVATE = "private"
    const val SCOPE_GROUP = "group"
    const val SCOPE_CHANNEL = "channel"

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
        return channel
    }

    /** 弹一条后台新消息通知。没给 POST_NOTIFICATIONS 权限时直接跳过（不抛异常）。 */
    fun postNewMessage(
        context: Context,
        settings: SettingsStore,
        chatId: Long,
        chatTitle: String,
        previewText: String,
        scope: String,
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
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            chatId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelIdFor(scope))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(chatTitle.ifBlank { "TelePilot" })
            .setContentText(if (showPreview) previewText.ifBlank { "[新消息]" } else "有新消息")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            notificationManager(context)?.notify(chatId.toInt(), notification)
        } catch (_: Exception) {
            // 通知被系统拦截等情况不影响主流程。
        }
    }
}
