package com.chan.telepilot.ui

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * 应用内视频播放器（0.2.70）：视频消息点按后不再直接调系统播放器，
 * 改在这里播——带倍速（1x → 1.5x → 2x）、进度条、暂停/继续；
 * “用其他应用打开”仍走老路（FileProvider + ACTION_VIEW，调用方传回调）。
 *
 * MediaPlayer + SurfaceView（不用 media3，免得再核一版 API）；
 * 倍速走 PlaybackParams（minSdk 26，系统原生支持）。
 */
@Composable
fun VideoPlayerDialog(
    file: File,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
) {
    val playerResult = remember(file) {
        try {
            Result.success(MediaPlayer().apply { setDataSource(file.absolutePath) })
        } catch (e: Exception) {
            Log.w("VideoPlayer", "setDataSource failed", e)
            Result.failure<MediaPlayer>(e)
        }
    }
    val player = playerResult.getOrNull()
    var loadError by remember { mutableStateOf<String?>(null) }
    var prepared by remember { mutableStateOf(false) }
    var prepareStarted by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0) }
    var durationMs by remember { mutableStateOf(0) }
    var dragMs by remember { mutableStateOf<Int?>(null) }
    var speed by remember { mutableStateOf(1f) }

    fun applySpeed() {
        val mp = player ?: return
        try {
            mp.playbackParams = PlaybackParams().setSpeed(speed)
        } catch (e: Exception) {
            Log.w("VideoPlayer", "setPlaybackParams failed", e)
        }
    }

    DisposableEffect(player) {
        onDispose {
            try {
                player?.release()
            } catch (_: Exception) {
            }
        }
    }

    // 播的时候每 250ms 刷新一次进度。
    LaunchedEffect(playing, player) {
        while (isActive && playing) {
            delay(250)
            val mp = player ?: break
            try {
                if (mp.isPlaying) positionMs = mp.currentPosition
            } catch (_: Exception) {
                break
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color.Black).padding(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = Color.White)
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenExternal) {
                    Text("用其他应用打开", color = Color.White)
                }
            }
            if (player == null || loadError != null) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(loadError ?: "视频打不开", color = Color.White)
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: SurfaceHolder) {
                                    val mp = player ?: return
                                    if (prepareStarted) {
                                        try {
                                            mp.setDisplay(holder)
                                        } catch (_: Exception) {
                                        }
                                        return
                                    }
                                    prepareStarted = true
                                    try {
                                        mp.setDisplay(holder)
                                        mp.setOnPreparedListener { preparedMp ->
                                            durationMs = try {
                                                preparedMp.duration
                                            } catch (_: Exception) {
                                                0
                                            }
                                            prepared = true
                                            applySpeed()
                                            try {
                                                preparedMp.start()
                                                playing = true
                                            } catch (e: Exception) {
                                                Log.w("VideoPlayer", "start failed", e)
                                                loadError = "视频打不开"
                                            }
                                        }
                                        mp.setOnCompletionListener {
                                            playing = false
                                            positionMs = durationMs
                                        }
                                        mp.setOnErrorListener { _, _, _ ->
                                            loadError = "视频打不开"
                                            true
                                        }
                                        mp.prepareAsync()
                                    } catch (e: Exception) {
                                        Log.w("VideoPlayer", "prepare failed", e)
                                        loadError = "视频打不开"
                                    }
                                }

                                override fun surfaceChanged(
                                    holder: SurfaceHolder,
                                    format: Int,
                                    width: Int,
                                    height: Int,
                                ) {
                                }

                                override fun surfaceDestroyed(holder: SurfaceHolder) {}
                            })
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
            // 底部控制条：播放/暂停 + 进度 + 时间 + 倍速。
            if (prepared && durationMs > 0) {
                val shownMs = dragMs ?: positionMs
                Slider(
                    value = shownMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = { dragMs = it.toInt() },
                    onValueChangeFinished = {
                        val target = dragMs ?: return@Slider
                        dragMs = null
                        try {
                            player?.seekTo(target)
                        } catch (_: Exception) {
                        }
                        positionMs = target
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        val mp = player ?: return@IconButton
                        try {
                            if (mp.isPlaying) {
                                mp.pause()
                                playing = false
                            } else {
                                applySpeed()
                                mp.start()
                                playing = true
                            }
                        } catch (e: Exception) {
                            Log.w("VideoPlayer", "toggle failed", e)
                        }
                    }) {
                        Icon(
                            imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playing) "暂停" else "播放",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "${formatVideoTime(shownMs)} / ${formatVideoTime(durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        speed = when (speed) {
                            1f -> 1.5f
                            1.5f -> 2f
                            else -> 1f
                        }
                        applySpeed()
                    }) {
                        Text(text = videoSpeedLabel(speed), color = Color.White)
                    }
                }
            }
        }
    }
}

/** 倍速按钮文案（0.2.70）：1 → "1x"，1.5 → "1.5x"，2 → "2x"。 */
private fun videoSpeedLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x"

/** 视频时间文案（0.2.70）："01:23"。 */
private fun formatVideoTime(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "${min}:${if (sec < 10) "0${sec}" else "${sec}"}"
}
