package com.chan.telepilot.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 应用图标切换（0.2.7，activity-alias 方案；0.2.8 默认改成 4 号雷达；
 * 0.2.11 加高级版星星；0.2.13 默认改成星星，雷达改成 Alt3 可选项）。
 * 四款图标：default（当前星星：0.2.15 起无黑底，整颗蓝紫渐变大球 + 白星星，
 * 球占满整个图标；0.2.13 起是默认）、alt1（方案 1 纸飞机）、
 * alt2（方案 2 纸飞机）、alt3（雷达，黑底青色雷达扫描，自适应图标，
 * 0.2.13 前是默认）。切换 = 启用选中的组件、停用另外三个（DONT_KILL_APP，
 * 正在运行的 App 不被杀；桌面图标由启动器刷新，可能需要几秒）。
 * 注意：部分启动器（尤其 MIUI）换图标后桌面图标可能延迟刷新或需要重回
 * 桌面才看到；这是启动器行为，不是切换失败。
 * 0.2.13 升级迁移：以前选过 alt3 的用户意图是星星，但 0.2.13 起 alt3
 * 是雷达，所以 TelePilotApp 启动时把存量 "alt3" 偏好迁移回 "default"，
 * 再用 ensureEnabled 按偏好断言各组件状态，保证恰好一个 launcher
 * 组件启用（manifest 只改图标不够、或之前状态乱了都能兜底）。
 * 0.2.29：默认图标换成官方 Telegram 版（紫渐变底 + 蓝白渐变纸飞机，飞机
 * 占图标约六成）；星星球已彻底去掉，default 的文案从“默认（星星）”改成
 * “默认（纸飞机）”。alt1/alt2/alt3 三个可选项不动。
 * 0.2.51：默认图标换成亮蓝渐变底 + 白脸（alt3 的资源被换成白脸，
 * MainActivity 本来就指向 ic_launcher_alt3，manifest 不用改）。
 * 0.2.56：默认图标换成玻璃纸飞机（用户发的图：白底圆角方块 + 透明玻璃
 * 纸飞机 + 紫渐变 CianGram 字；前景 tile 宽 66dp，背景纯色 #5288C1 钢蓝；
 * Alt1/Alt2/雷达的资源没动，MainActivity 仍指向 ic_launcher_alt3）。
 */
object AppIconHelper {
    const val KEY_DEFAULT = "default"
    const val KEY_ALT1 = "alt1"
    const val KEY_ALT2 = "alt2"
    const val KEY_ALT3 = "alt3"

    val options = listOf(KEY_DEFAULT, KEY_ALT1, KEY_ALT2, KEY_ALT3)

    fun labelFor(key: String): String = when (key) {
        KEY_ALT1 -> "纸飞机 1"
        KEY_ALT2 -> "纸飞机 2"
        KEY_ALT3 -> "雷达"
        else -> "默认（纸飞机）"
    }

    private fun componentName(context: Context, key: String): ComponentName = when (key) {
        KEY_ALT1 -> ComponentName(context, "com.chan.telepilot.MainActivityAliasAlt1")
        KEY_ALT2 -> ComponentName(context, "com.chan.telepilot.MainActivityAliasAlt2")
        KEY_ALT3 -> ComponentName(context, "com.chan.telepilot.MainActivityAliasAlt3")
        else -> ComponentName(context, "com.chan.telepilot.MainActivity")
    }

    fun switchTo(context: Context, key: String) {
        val pm = context.packageManager
        for (option in options) {
            val component = componentName(context, option)
            val state = if (option == key) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        }
    }

    /**
     * 启动时断言（0.2.13）：按偏好保证恰好一个 launcher 组件启用。
     * 只改状态不对的组件（已对的不碰，避免启动器每次启动都刷新图标）。
     * manifest 默认值：MainActivity 没写 android:enabled（默认启用），
     * 三个 alias 都写了 android:enabled="false"（默认停用）——读到
     * COMPONENT_ENABLED_STATE_DEFAULT 时按这个口径折算。
     */
    fun ensureEnabled(context: Context, key: String) {
        val pm = context.packageManager
        for (option in options) {
            val component = componentName(context, option)
            val wantEnabled = option == key
            val current = pm.getComponentEnabledSetting(component)
            val isEnabled = when (current) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                // DEFAULT：MainActivity（default）默认启用，alias 默认停用。
                else -> option == KEY_DEFAULT
            }
            if (isEnabled != wantEnabled) {
                val state = if (wantEnabled) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
