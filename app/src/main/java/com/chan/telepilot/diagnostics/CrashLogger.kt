package com.chan.telepilot.diagnostics

import android.content.Context
import android.util.Log
import com.chan.telepilot.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
* 闪退捕获 + 诊断日志（0.2.15）。
*
* 背景：0.2.14 在真机上出现两次无征兆闪退（聊天列表滚动、从聊天返回列表时
* 回桌面），代码里没找到确切原因，不许宣称“已修”。这套日志是兜底：
* 下次再闪，用户从设置页把这页发来，堆栈直接说明是哪一行。
*
* - install()：Application.onCreate 最先调。接管默认 UncaughtExceptionHandler，
* 闪退时把时间/版本/线程/异常/全堆栈写进 filesDir/crash-logs/crash-<时间>.txt，
* 写完必须链回原来的 handler（否则进程挂起不死）；原来没有 handler 时
* 自己杀进程，不吞异常。
* - log()：隐私读写等诊断行记进内存环形缓冲（60 行）+ filesDir/diagnostics.txt
* （文件写在单线程池里，不占主线程；文件超 256KB 时只留最后 200 行）。
* - latestCrash() / recentDiagnostics() / clearAll() / diagnosticsShareText()：
* 供设置页“诊断日志”行展示、复制、分享、清除。
*/
object CrashLogger {
private const val TAG = "CrashLogger"
private const val MAX_RING_LINES = 60
private const val MAX_CRASH_FILES = 10
private const val MAX_DIAG_FILE_BYTES = 256 * 1024L

private val lock = Any()
private val ring = ArrayDeque<String>()
private val fileWriter = Executors.newSingleThreadExecutor()

@Volatile
private var appContext: Context? = null

@Volatile
private var installed = false

data class CrashInfo(
val fileName: String,
val timeText: String,
val headline: String,
val fullText: String,
)

fun install(context: Context) {
synchronized(lock) {
if (installed) return
installed = true
appContext = context.applicationContext
}
val previous = Thread.getDefaultUncaughtExceptionHandler()
Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
try {
writeCrashFile(thread, throwable)
} catch (_: Exception) {
// 写文件本身绝不能再抛（否则连原来的 handler 都走不到）。
}
if (previous!= null) {
previous.uncaughtException(thread, throwable)
} else {
// 没有原 handler 时自己结束进程，别让 App 挂在半死状态。
android.os.Process.killProcess(android.os.Process.myPid())
kotlin.system.exitProcess(10)
}
}
Log.d(TAG, "installed")
}

private fun writeCrashFile(thread: Thread, throwable: Throwable) {
val ctx = appContext?: return
val dir = File(ctx.filesDir, "crash-logs").apply { mkdirs()}
// 只留最近 10 个，旧的删掉。
dir.listFiles()
?.filter { it.name.startsWith("crash-")}
?.sortedByDescending { it.name}
?.drop(MAX_CRASH_FILES - 1)
?.forEach { it.delete()}
val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
val file = File(dir, "crash-$stamp.txt")
val sw = StringWriter()
throwable.printStackTrace(PrintWriter(sw))
val text = buildString {
appendLine("时间：${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())}")
appendLine("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
appendLine("线程：${thread.name}")
appendLine("异常：${throwable::class.simpleName}: ${throwable.message}")
appendLine("堆栈：")
append(sw.toString())
}
file.writeText(text)
Log.d(TAG, "crash written: ${file.name}")
}

/** 记一行诊断（内存环形缓冲 + diagnostics.txt 文件）。 */
fun log(line: String) {
val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
val entry = "[$stamp] $line"
synchronized(lock) {
ring.addLast(entry)
while (ring.size > MAX_RING_LINES) ring.removeFirst()
}
val ctx = appContext?: return
fileWriter.execute {
try {
val file = File(ctx.filesDir, "diagnostics.txt")
if (file.exists() && file.length() > MAX_DIAG_FILE_BYTES) {
val kept = file.readLines().takeLast(200)
file.writeText((kept + entry).joinToString("\n") + "\n")
} else {
file.appendText(entry + "\n")
}
} catch (_: Exception) {
// 诊断写盘失败不影响主流程。
}
}
}

/** 最近一次闪退（没有返回 null）。 */
fun latestCrash(): CrashInfo? {
val ctx = appContext?: return null
val dir = File(ctx.filesDir, "crash-logs")
val file = dir.listFiles()
?.filter { it.name.startsWith("crash-")}
?.maxByOrNull { it.name}?: return null
val text = try {
file.readText()
} catch (_: Exception) {
return null
}
val lines = text.lines()
val timeText = lines.firstOrNull { it.startsWith("时间：")}
?.removePrefix("时间：")?: file.name
val headline = lines.firstOrNull { it.startsWith("异常：")}
?.removePrefix("异常：")?: "未知异常"
return CrashInfo(file.name, timeText, headline, text)
}

/** 最近的诊断行（新在后，最多 60 行）。 */
fun recentDiagnostics(): List<String> = synchronized(lock) { ring.toList()}

/** 清掉全部闪退文件 + 诊断记录。 */
fun clearAll() {
synchronized(lock) { ring.clear()}
val ctx = appContext?: return
try {
File(ctx.filesDir, "crash-logs").listFiles()?.forEach { it.delete()}
File(ctx.filesDir, "diagnostics.txt").delete()
} catch (_: Exception) {
}
}

/** 复制/分享用的整段文本（最近闪退 + 诊断记录）。 */
fun diagnosticsShareText(): String = buildString {
val crash = latestCrash()
if (crash!= null) {
appendLine("")
appendLine("时间：${crash.timeText}")
appendLine("异常：${crash.headline}")
appendLine("---")
appendLine(crash.fullText)
} else {
appendLine("暂无记录")
}
appendLine("")
val lines = recentDiagnostics()
if (lines.isEmpty()) {
appendLine("（空）")
} else {
lines.forEach { appendLine(it)}
}
}
}
