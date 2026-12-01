package com.chan.telepilot.ui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.chan.telepilot.R

/**
 * 后台保活服务（0.2.8，通知页 → 其它 → 后台服务常驻）。
 * 前台服务（dataSync 类型）+ 常驻通知，START_STICKY：被系统杀了会自己回来。
 * 只做保活，不跑定时任务；开关在通知页，默认关。
 */
class KeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                NotificationHelper.CHANNEL_SERVICE,
                "后台服务",
                NotificationManager.IMPORTANCE_LOW,
            )
            channel.description = "CianGram 后台保活服务"
            manager?.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("CianGram 正在后台运行")
            .setContentText("保持后台连接，及时收到新消息")
            .setOngoing(true)
            .build()
        startForeground(1, notification)
        return START_STICKY
    }
}
