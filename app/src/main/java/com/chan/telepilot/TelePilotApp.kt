package com.chan.telepilot

import android.app.Application
import com.chan.telepilot.tdlib.TdLibManager

/**
 * 应用级单例：TDLib。
 * 注意：attachBaseContext 里 applicationContext 还是 null，
 * 所以 TDLib 初始化放 onCreate，用 this 做 Context。
 */
class TelePilotApp : Application() {
    val tdLib: TdLibManager by lazy { TdLibManager(this) }

    override fun onCreate() {
        super.onCreate()
        tdLib.start()
    }
}
