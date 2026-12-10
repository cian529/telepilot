package com.chan.telepilot.ui

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 语音播放器（0.2.41：语音气泡点按播放）。
 *
 * 单例播放：同一时间只播一条，播新的一条先停旧的。MediaPlayer 直接播
 * TDLib 下好的本地 Opus/OGG 文件（Android 原生支持，不用另装解码器）。
 *
 * 点按同一条气泡 = 播放/暂停切换（暂停保留进度，再点继续播）；播完或
 * 出错自动复位。playingId / positionSec 是 Compose 态，气泡直接读。
 */
class VoicePlayer {

    private var mediaPlayer: MediaPlayer? = null
    private var positionJob: Job? = null
    private var pausedId: Long? = null

    var playingId by mutableStateOf<Long?>(null)
        private set

    /** 倍速（0.2.70）：1x → 1.5x → 2x 循环，MediaPlayer.setPlaybackParams。 */
    var speed by mutableStateOf(1f)
        private set

    fun cycleSpeed() {
        speed = when (speed) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        applySpeed()
    }

    private fun applySpeed() {
        val mp = mediaPlayer ?: return
        try {
            mp.playbackParams = PlaybackParams().setSpeed(speed)
        } catch (e: Exception) {
            Log.w("VoicePlayer", "setPlaybackParams failed", e)
        }
    }
    var positionSec by mutableStateOf(0)
        private set

    fun isPlaying(messageId: Long): Boolean = playingId == messageId

    fun isPaused(messageId: Long): Boolean = pausedId == messageId

    /** 继续播刚才暂停的同一条（MediaPlayer 还在，进度保留）。 */
    fun resume(scope: CoroutineScope) {
        val mp = mediaPlayer ?: return
        val id = pausedId ?: return
        pausedId = null
        playingId = id
        startPositionJob(scope)
        applySpeed()
        try {
            mp.start()
        } catch (e: Exception) {
            Log.w("VoicePlayer", "resume failed", e)
            stop()
        }
    }

    fun play(file: File, messageId: Long, scope: CoroutineScope) {
        if (playingId == messageId) {
            pause()
            return
        }
        stop()
        val mp = MediaPlayer()
        try {
            mp.setDataSource(file.absolutePath)
            mp.prepare()
        } catch (e: Exception) {
            Log.w("VoicePlayer", "prepare failed", e)
            try {
                mp.release()
            } catch (_: Exception) {
            }
            return
        }
        mp.setOnCompletionListener { stop() }
        mp.setOnErrorListener { _, _, _ ->
            stop()
            true
        }
        mediaPlayer = mp
        pausedId = null
        playingId = messageId
        applySpeed()
        positionSec = 0
        startPositionJob(scope)
        try {
            mp.start()
        } catch (e: Exception) {
            Log.w("VoicePlayer", "start failed", e)
            stop()
        }
    }

    /** 暂停：MediaPlayer 留着，进度保留，再点同一条继续播。 */
    fun pause() {
        val mp = mediaPlayer ?: return
        val id = playingId ?: return
        try {
            if (mp.isPlaying) mp.pause()
        } catch (_: Exception) {
        }
        positionJob?.cancel()
        positionJob = null
        pausedId = id
        playingId = null
    }

    /** 停播并复位（播完、切另一条、退聊天时调）。 */
    fun stop() {
        positionJob?.cancel()
        positionJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        pausedId = null
        playingId = null
        positionSec = 0
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
    }

    fun release() = stop()

    private fun startPositionJob(scope: CoroutineScope) {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                delay(200)
                val p = mediaPlayer ?: break
                try {
                    positionSec = (p.currentPosition / 1000).coerceAtLeast(0)
                } catch (_: Exception) {
                    break
                }
            }
        }
    }
}
