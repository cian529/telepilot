package com.chan.telepilot

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.diagnostics.CrashLogger
import com.chan.telepilot.tdlib.FreeTranslator
import com.chan.telepilot.tdlib.TdLibManager
import com.chan.telepilot.tdlib.Translator
import com.chan.telepilot.ui.AppIconHelper
import com.chan.telepilot.ui.LocaleHelper
import com.chan.telepilot.ui.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 应用级单例：设置、TDLib 多账号管理、翻译器。
 * 注意：attachBaseContext 里 applicationContext 还是 null，
 * 所以初始化放 onCreate，用 this 做 Context；
 * 语言切换只在这里用传进来的 base Context 读偏好并包一层 Locale
 * （0.11.0 的教训：attachBaseContext 里别碰 applicationContext）。
 * onCreate 里建好三个通知渠道（私聊/群组/频道），并开始统计前台 Activity
 * 数量（后台新消息通知只在应用不在前台时弹）。
 */
class TelePilotApp : Application() {
    val settings: SettingsStore by lazy { SettingsStore(this) }
    val tdLib: TdLibManager by lazy { TdLibManager(this) }
    val translator: Translator by lazy { FreeTranslator { settings.translateApiKey.value } }

    /**
     * 待分享内容（0.2.7，系统分享入口）：别的 App 分享文字/图片进来时，
     * MainActivity 把它存在这里；MainContent 在登录就绪后处理——
     * 带 directChatId（直接分享点进来的）直接发走，否则弹聊天选择页。
     */
    val pendingShare = MutableStateFlow<PendingShare?>(null)

    /**
     * 待打开的 t.me 链接（0.2.41，链接入口）：浏览器/别的 App 点 t.me 链接、
     * 选 CianGram 打开时，MainActivity 把原始链接存在这里；MainContent
     * 在登录就绪后解析（CheckChatInviteLink / SearchPublicChat）并打开对话页。
     */
    val pendingLink = MutableStateFlow<String?>(null)

    /**
     * 待打开的对话（0.2.52，通知入口）：点后台新消息通知进来时，
     * MainActivity 把对话 id + 标题存在这里；MainContent 在登录就绪后
     * 直接打开那个对话（以前点通知只回聊天列表，还得自己翻找）。
     */
    val pendingOpenChat = MutableStateFlow<Pair<Long, String>?>(null)

    /**
     * 待弹的登录提示（0.2.53）：后台收到 777000 登录提示时先存这里，
     * MainContent 在登录就绪后直接弹“是你本人吗”——光靠通知进 777000
     * 对话看不见提示，还是 0.2.52 的老问题。
     */
    val pendingLoginAlert = MutableStateFlow<LoginAlert?>(null)

    @Volatile
    private var startedActivities = 0

    /** 应用是不是在前台（有 Activity 在 started 状态）。 */
    fun isInForeground(): Boolean = startedActivities > 0

    override fun attachBaseContext(base: Context) {
        val langMode = base.getSharedPreferences("telepilot_settings", Context.MODE_PRIVATE)
            .getString("language", "system") ?: "system"
        super.attachBaseContext(LocaleHelper.wrap(base, langMode))
    }

    override fun onCreate() {
        super.onCreate()
        // 0.2.15：闪退捕获最先装（后面的初始化再崩也能记下来）。
        CrashLogger.install(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { startedActivities++ }
            override fun onActivityStopped(activity: Activity) {
                if (startedActivities > 0) startedActivities--
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
        NotificationHelper.createChannels(this, settings)
        // 0.2.13：默认图标改成星星。升级迁移：以前选过 alt3 的用户意图是星星，
        // 但 0.2.13 起 alt3 是雷达，偏好必须迁回 default（星星已是默认组件）；
        // 再按偏好断言各 launcher 组件状态，保证恰好一个启用（覆盖安装后
        // 图标真换过来，之前状态乱了也能兜底）。
        if (settings.appIcon.value == AppIconHelper.KEY_ALT3) {
            settings.setAppIcon(AppIconHelper.KEY_DEFAULT)
        }
        AppIconHelper.ensureEnabled(this, settings.appIcon.value)
        tdLib.start()
    }
}

/** 待分享内容（0.2.7）：text 与 imageUri 至少一个非空；directChatId != 0 表示直接分享的目标聊天。 */
data class PendingShare(
    val text: String?,
    val imageUri: android.net.Uri?,
    val directChatId: Long = 0L,
)
