package com.chan.telepilot.ui

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 语音录音器（0.2.41：发送语音消息）。
 *
 * 格式必须是 Telegram 语音的 Opus/OGG：MediaRecorder 用 AudioEncoder.OPUS +
 * OutputFormat.OGG（这两个常量都是 API 29 才加的；minSdk 26，API 26-28 的
 * 机器上不要建这个录音器——调用方先判 SDK，低版本仍显示“语音消息即将推出”）。
 *
 * 波形：录音时每 100ms 采一次 maxAmplitude（0~32767），映射成 5-bit 值
 * （0~31，官方画法），最多存 100 字节；采不到就留空波形，别编假数据。
 *
 * 临时文件放 cacheDir（voice_record_<时间戳>.ogg）；发送成功后不要立刻删——
 * TDLib 的 SendMessage 回包后文件上传仍在后台跑，删了上传会断。下次录音时
 * 顺手清掉 24 小时前的旧录音。取消录音（上滑取消 / 切后台 / 退聊天）时立即删。
 */
data class VoiceRecording(
    val file: File,
    val durationSec: Int,
    val waveform: ByteArray,
)

class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startElapsedMs = 0L
    private val samples = mutableListOf<Byte>()
    private var sampleJob: Job? = null

    val isRecording: Boolean get() = recorder != null

    /**
     * 开始录音。成功返回 true。onSecond 每 100ms 左右回调一次当前秒数
     * （UI 计时用；失败返回 false，调用方 Toast）。
     */
    fun start(scope: CoroutineScope, onSecond: (Int) -> Unit): Boolean {
        if (isRecording) return false
        cleanupStaleFiles()
        val file = File(context.cacheDir, "voice_record_${System.currentTimeMillis()}.ogg")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.OGG)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
            mr.setAudioSamplingRate(48_000)
            mr.setAudioEncodingBitRate(64_000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "start failed", e)
            try {
                mr.release()
            } catch (_: Exception) {
            }
            file.delete()
            return false
        }
        recorder = mr
        outputFile = file
        startElapsedMs = SystemClock.elapsedRealtime()
        samples.clear()
        sampleJob = scope.launch {
            while (isActive) {
                delay(100)
                val r = recorder ?: break
                try {
                    val amp = r.maxAmplitude // 0~32767，0 表示这 100ms 没声
                    val v = ((amp * 31) / 32767).coerceIn(0, 31).toByte()
                    if (samples.size < 100) samples.add(v)
                } catch (_: Exception) {
                    // 录音机已停或采不到，跳过这次采样，不致命。
                }
                onSecond(elapsedSeconds())
            }
        }
        return true
    }

    private fun elapsedSeconds(): Int =
        ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000).toInt().coerceAtLeast(0)

    /**
     * 松开发送：停录音，返回录音结果。少于 1 秒算太短，返回 null（文件已删，
     * 调用方 Toast“录音太短”）。
     */
    fun stop(): VoiceRecording? {
        val mr = recorder ?: return null
        val file = outputFile
        sampleJob?.cancel()
        sampleJob = null
        recorder = null
        outputFile = null
        val durationSec = elapsedSeconds()
        try {
            mr.stop()
        } catch (e: Exception) {
            // stop 在极短录音或已出错时抛 RuntimeException：按失败处理。
            Log.w("VoiceRecorder", "stop failed", e)
            try {
                mr.release()
            } catch (_: Exception) {
            }
            file?.delete()
            return null
        }
        try {
            mr.release()
        } catch (_: Exception) {
        }
        if (file == null || !file.exists() || file.length() == 0L) {
            file?.delete()
            return null
        }
        if (durationSec < 1) {
            file.delete()
            return null
        }
        return VoiceRecording(
            file = file,
            durationSec = durationSec,
            waveform = samples.toByteArray(),
        )
    }

    /** 上滑取消：停录音并立即删临时文件（没发出去，删了安全）。 */
    fun cancel() {
        val mr = recorder ?: return
        sampleJob?.cancel()
        sampleJob = null
        recorder = null
        val file = outputFile
        outputFile = null
        try {
            mr.stop()
        } catch (_: Exception) {
        }
        try {
            mr.release()
        } catch (_: Exception) {
        }
        file?.delete()
    }

    /** 切后台 / 退聊天：等同取消，不许后台偷录。 */
    fun discard() = cancel()

    /** 删 24 小时前的旧录音（发出去的也删：TDLib 上传完就不再读它）。 */
    private fun cleanupStaleFiles() {
        try {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("voice_record_") && f.name.endsWith(".ogg") &&
                    f.lastModified() < cutoff
                ) {
                    f.delete()
                }
            }
        } catch (_: Exception) {
        }
    }
}
