package com.chan.telepilot.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * 应用图标切换（0.2.7，activity-alias 方案；0.2.8 默认改成 4 号雷达；0.2.11 加高级版星星）。
 * 四款图标：default（当前 4 号雷达，黑底青色雷达扫描，自适应图标）、
 * alt1（方案 1 纸飞机）、alt2（方案 2 纸飞机）、alt3（高级版：流星造型 + 蓝紫渐变圆，
 * 发光白星星带拖尾、黑底，用户 12:51 定的 2 号蓝紫）。切换 = 启用选中的组件、
 * 停用另外三个（DONT_KILL_APP，正在运行的 App 不被杀；桌面图标由启动器刷新，可能需要几秒）。
 * 注意：部分启动器（尤其 MIUI）换图标后桌面图标可能延迟刷新或需要重回
 * 桌面才看到；这是启动器行为，不是切换失败。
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
        KEY_ALT3 -> "高级版"
        else -> "默认（雷达）"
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
}
