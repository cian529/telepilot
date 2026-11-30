package com.chan.telepilot

import android.app.Application
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.tdlib.FreeTranslator
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.tdlib.Translator

/**
 * 应用级单例：设置、TDLib 多账号管理、翻译器。
 * 注意：attachBaseContext 里 applicationContext 还是 null，
 * 所以初始化放 onCreate，用 this 做 Context。
 * 翻译器读 key 用 lambda，设置里改了 key 立即生效，不用重启。
 */
class TelePilotApp : Application() {
    val settings: SettingsStore by lazy { SettingsStore(this) }
    val tdLib: TdLibManager by lazy { TdLibManager(this) }
    val translator: Translator by lazy { FreeTranslator { settings.translateApiKey.value } }

    override fun onCreate() {
        super.onCreate()
        tdLib.start()
    }
}
