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

/**
* 闪退捕获 + 诊断日志（0.2.15；0.2.16 改持久化）。
*
* 背景：0.2.14 在真机上出现两次无征兆闪退（聊天列表滚动、从聊天返回列表时
* 回桌面），代码里没找到确切原因，不许宣称“已修”。这套日志是兜底：
* 下次再闪，用户从设置页把这页发来，堆栈直接说明是哪一行。
*
* - install()：Application.onCreate 最先调。接管默认 UncaughtExceptionHandler，
* 闪退时把时间/版本/线程/异常/全堆栈写进 filesDir/crash-logs/crash-<时间>.txt，
* 写完必须链回原来的 handler（否则进程挂起不死）；原来没有 handler 时
* 自己杀进程，不吞异常。
* - log()：隐私读写等诊断行记进内存环形缓冲（60 行）+ filesDir/diagnostics.txt。
* 0.2.16：写文件改同步（原来是单线程池异步写，闪退一来排队的写盘没跑，
* 记录就丢了——用户 16:33 点隐私“关闭”的读写记录在 16:33:41 闪退后全没了，
* 诊断页只剩新进程的 1 条）。单行 append 很快，不占主线程多少时间；
* 文件超 256KB 时只留最后 200 行。
* - recentDiagnostics()：先读 diagnostics.txt 文件（闪退后重启也能看到旧进程
* 的记录），文件没有/读不到时退回内存环形缓冲。
* - latestCrash() / clearAll() / diagnosticsShareText()：
* 供设置页“诊断日志”行展示、复制、分享、清除。
* - 0.2.75.1：闪退日志再写一份副本到外部 files/crash-logs/（文件管理
* 可见：Android/data/com.chan.telepilot.debug/files/crash-logs/），
* App 点图标就闪、打不开设置页时也能拿到堆栈；install() 时把内部已有的
* 闪退文件也同步一份过去。
*/
object CrashLogger {
private const val TAG = "CrashLogger"
private const val MAX_RING_LINES = 60
private const val MAX_CRASH_FILES = 10
private const val MAX_DIAG_FILE_BYTES = 256 * 1024L

private val lock = Any()
private val ring = ArrayDeque<String>()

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
// 0.2.75.1：把之前闪退留下的内部日志同步一份到外部目录，万一这次又闪、
// App 打不开，用户也能从文件管理里拿到。
try {
syncExistingCrashesToExternal(context.applicationContext)
} catch (_: Exception) {
}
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
// 0.2.75.1：再写一份副本到外部目录（文件管理可见），best-effort。
copyCrashToExternal(ctx, file.name, text)
}

/** 0.2.75.1：外部闪退日志目录（文件管理可见，无需额外权限）。 */
private fun externalCrashDir(ctx: Context): File? {
try {
val ext = ctx.getExternalFilesDir(null) ?: return null
return File(ext, "crash-logs").apply { mkdirs() }
} catch (_: Exception) {
return null
}
}

/** 0.2.75.1：把一份闪退日志写到外部目录，best-effort，失败不抛。 */
private fun copyCrashToExternal(ctx: Context, fileName: String, text: String) {
try {
val dir = externalCrashDir(ctx) ?: return
dir.listFiles()
?.filter { it.name.startsWith("crash-")}
?.sortedByDescending { it.name}
?.drop(MAX_CRASH_FILES - 1)
?.forEach { it.delete()}
File(dir, fileName).writeText(text)
} catch (_: Exception) {
// 外部写盘失败不影响原流程。
}
}

/** 0.2.75.1：把内部已有的闪退文件同步一份到外部目录。 */
private fun syncExistingCrashesToExternal(ctx: Context) {
try {
val dir = File(ctx.filesDir, "crash-logs")
val files = dir.listFiles()?.filter { it.name.startsWith("crash-")} ?: return
for (f in files) {
try {
copyCrashToExternal(ctx, f.name, f.readText())
} catch (_: Exception) {
}
}
} catch (_: Exception) {
}
}

/** 记一行诊断（内存环形缓冲 + diagnostics.txt 文件，同步写盘）。 */
fun log(line: String) {
val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
val entry = "[$stamp] $line"
synchronized(lock) {
ring.addLast(entry)
while (ring.size > MAX_RING_LINES) ring.removeFirst()
val ctx = appContext?: return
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

/** 最近的诊断行（新在后，最多 60 行）。先读 diagnostics.txt 文件（闪退后
 * 重启也能看到旧进程的记录），再并上 install() 之前只进内存没落盘的记录
 * （极少，按文本去重）；文件没有/读不到时退回内存环形缓冲。 */
fun recentDiagnostics(): List<String> {
val ctx = appContext
if (ctx != null) {
try {
val file = File(ctx.filesDir, "diagnostics.txt")
if (file.exists()) {
val fromFile = file.readLines().takeLast(MAX_RING_LINES)
val merged = (fromFile + synchronized(lock) { ring.toList() })
.distinct().takeLast(MAX_RING_LINES)
if (merged.isNotEmpty()) return merged
}
} catch (_: Exception) {
// 读文件失败就退回内存。
}
}
return synchronized(lock) { ring.toList() }
}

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
