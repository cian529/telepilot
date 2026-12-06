package com.chan.telepilot.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.chan.telepilot.R
import com.chan.telepilot.diagnostics.CrashLogger
import kotlinx.coroutines.delay

/**
 * 0.2.63：冷启动开屏动画——已定版的玻璃纸飞机 mp4（res/raw/splash_paper_plane.mp4，
 * 1024x864，10 秒，用户 2026-12-05 看过说“这个可以了”）。
 *
 * 做法：不用新依赖（不引 Media3，免得再核一版 API）；系统 VideoView + MediaPlayer
 * 直接播 raw 资源，零依赖、H.264 硬解。
 *
 * - 只在冷启动播一次，播完（或点跳过）就进主界面，不循环。
 * - 开屏期间 TDLib 在后台照常初始化（Application.onCreate 里起的），不是
 *   等动画播完才开始加载，所以 10 秒动画不拖慢进主界面的实际速度。
 * - 视频自带音频（AAC）——开屏必须静音，onPrepared 里把音量置 0。
 * - 失败不卡死：播完、出错、点视频、点“跳过”都走同一条 finishOnce；
 *   另外 12 秒硬超时兜底（解码器卡住也不堵住入口），失败记 CrashLogger
 *   诊断日志（设置页诊断日志里能看到）。
 * - 视频四角是 (252,252,252) 近白，底色取同色，视频边缘在屏幕上看不出来。
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    var finished by remember { mutableStateOf(false) }
    fun finishOnce() {
        if (!finished) {
            finished = true
            onFinished()
        }
    }
    val context = LocalContext.current
    val videoView = remember {
        VideoView(context).apply {
            setVideoURI(
                Uri.parse("android.resource://${context.packageName}/${R.raw.splash_paper_plane}"),
            )
            setOnPreparedListener { mp ->
                mp.setVolume(0f, 0f)
                mp.isLooping = false
            }
            setOnCompletionListener { finishOnce() }
            setOnErrorListener { _, what, extra ->
                CrashLogger.log("Splash video error: what=$what extra=$extra")
                finishOnce()
                true
            }
            isClickable = true
            setOnClickListener { finishOnce() }
        }
    }
    DisposableEffect(videoView) {
        videoView.start()
        onDispose { videoView.stopPlayback() }
    }
    // 12 秒硬超时：播完回调没来（解码器卡住）也不堵入口。
    LaunchedEffect(Unit) {
        delay(12_000)
        CrashLogger.log("Splash video timeout: dismissed by 12s fallback")
        finishOnce()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFCFCFC))
            .statusBarsPadding()
            .clickable { finishOnce() },
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { videoView },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1024f / 864f),
        )
        TextButton(
            onClick = { finishOnce() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp),
        ) {
            Text("跳过", color = Color(0xFF8A8A8A), fontSize = 15.sp)
        }
    }
}
