package com.chan.telepilot.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.paint
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.chan.telepilot.R
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.AppBackgroundBrush
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 聊天背景（解释 SettingsStore.chatBackground 的值）：
 * - "default" → 现有深蓝灰渐变（复用 AppBackgroundBrush）
 * - "green"   → 纯色深绿底 #0B2E1F
 * - "blue"    → 纯色深蓝底 #0B1E33
 * - "purple"  → 纯色深紫底 #1D1528
 * - "black"   → 纯黑底 #000000（0.2.14，纯黑主题的配套壁纸，单独一张，不算在 10 张图里）
 * - "builtin:plane|aurora|geo" → 内置背景图（0.2.7，drawable-nodpi 里的
 *   bg_plane/bg_aurora/bg_geo：纸飞机夜空/暗色极光/深色几何），全屏铺满 Crop。
 * - "builtin:scifi_01..10" → 0.2.14 的 10 张科幻内置图（drawable-nodpi，
 *   bg_scifi_01..10：赛博朋克/太空宇航员/未来女战士/白衣仿生人/沙漠机甲/
 *   雪原极光/深海仿生人/赛博歌手/未来都市女警/机械花园），全屏铺满 Crop。
 *   动态视差见 chatBackgroundMoving（只对这 10 张生效）。
 * - "image:<uri>" → BitmapFactory 解 Uri，全屏铺满（ContentScale.Crop），
 *   解失败回落 default。
 * - 其他未知值一律回落 default。
 *
 * 注意：这是 Modifier 扩展，须在 @Composable 作用域里调用（内部用
 * remember + LocalContext 解图）；ChatScreen 根部加
 * `.chatBackgroundMoving(settings.chatBackground, listState, animEnabled)`
 * （0.2.14，科幻图才动；非科幻图它内部退回 chatBackground）。
 * 纯色深底配的是深色消息气泡/文字；浅色主题下用户若选了深底，
 * 消息文字仍走 MaterialTheme.colorScheme（浅色深字），在深底上会偏暗，
 * 这是背景值本身的取舍，v1 不做按背景反转文字色的逻辑。
 */
@Composable
fun Modifier.chatBackground(value: String): Modifier = composed {
    when {
        value.startsWith("builtin:") -> {
            val resId = builtinResId(value.removePrefix("builtin:"))
            if (resId != 0) {
                this.paint(
                    painter = painterResource(resId),
                    sizeToIntrinsics = false,
                    contentScale = ContentScale.Crop,
                )
            } else {
                this.background(brush = AppBackgroundBrush)
            }
        }
        value.startsWith("image:") -> {
            val context = LocalContext.current
            val uriString = value.removePrefix("image:")
            val bitmap = remember(uriString) { decodeBackgroundBitmap(context, uriString) }
            if (bitmap != null) {
                this.paint(
                    painter = BitmapPainter(bitmap.asImageBitmap()),
                    sizeToIntrinsics = false,
                    contentScale = ContentScale.Crop,
                )
            } else {
                // 解失败（文件删了 / 授权丢了）回落默认深蓝灰渐变。
                this.background(brush = AppBackgroundBrush)
            }
        }
        value == "green" -> this.background(Color(0xFF0B2E1F))
        value == "blue" -> this.background(Color(0xFF0B1E33))
        value == "purple" -> this.background(Color(0xFF1D1528))
        value == "black" -> this.background(Color.Black)
        else -> this.background(brush = AppBackgroundBrush)
    }
}

/** 内置背景 key → drawable（0.2.7 三张 + 0.2.14 十张科幻图）。 */
fun builtinResId(key: String): Int = when (key) {
    "plane" -> R.drawable.bg_plane
    "aurora" -> R.drawable.bg_aurora
    "geo" -> R.drawable.bg_geo
    "scifi_01" -> R.drawable.bg_scifi_01
    "scifi_02" -> R.drawable.bg_scifi_02
    "scifi_03" -> R.drawable.bg_scifi_03
    "scifi_04" -> R.drawable.bg_scifi_04
    "scifi_05" -> R.drawable.bg_scifi_05
    "scifi_06" -> R.drawable.bg_scifi_06
    "scifi_07" -> R.drawable.bg_scifi_07
    "scifi_08" -> R.drawable.bg_scifi_08
    "scifi_09" -> R.drawable.bg_scifi_09
    "scifi_10" -> R.drawable.bg_scifi_10
    else -> 0
}

/** 10 张科幻内置背景（key / 显示名 / drawable），设置页网格与主题配对共用。 */
val SciFiBackgrounds = listOf(
    Triple("scifi_01", "赛博朋克", R.drawable.bg_scifi_01),
    Triple("scifi_02", "太空宇航员", R.drawable.bg_scifi_02),
    Triple("scifi_03", "未来女战士", R.drawable.bg_scifi_03),
    Triple("scifi_04", "白衣仿生人", R.drawable.bg_scifi_04),
    Triple("scifi_05", "沙漠机甲", R.drawable.bg_scifi_05),
    Triple("scifi_06", "雪原极光", R.drawable.bg_scifi_06),
    Triple("scifi_07", "深海仿生人", R.drawable.bg_scifi_07),
    Triple("scifi_08", "赛博歌手", R.drawable.bg_scifi_08),
    Triple("scifi_09", "未来都市女警", R.drawable.bg_scifi_09),
    Triple("scifi_10", "机械花园", R.drawable.bg_scifi_10),
)

/**
 * 主题配壁纸（0.2.14，TDLib ThemeSettings.background 的本地版：
 * javap 核过 1.8.71 的 ThemeSettings 确实有 `background: Background` 字段，
 * 即主题自带一张壁纸；本 App 的主题是本地的（themeMode + accentColor），
 * 配对也做成本地的）。
 * - 强调色按颜色搭：蓝→太空宇航员（蓝白）、绿→机械花园（绿）、
 *   紫→赛博朋克（紫粉霓虹）、粉→赛博歌手（粉）、橙→沙漠机甲（橙黄昏）。
 * - 纯黑主题配纯黑壁纸。
 * - 其余主题模式（system/light/dark）配当前强调色的那张。
 */
object ThemeWallpaper {
    val accentWallpaper = mapOf(
        "blue" to "builtin:scifi_02",
        "green" to "builtin:scifi_10",
        "purple" to "builtin:scifi_01",
        "pink" to "builtin:scifi_08",
        "orange" to "builtin:scifi_05",
    )

    fun wallpaperForThemeMode(mode: String, accentKey: String): String =
        if (mode == "pureblack") "black" else accentWallpaper[accentKey] ?: "default"
}

/** 选主题模式：换模式 +（“选主题时同时换壁纸”开着）换配套壁纸。 */
fun SettingsStore.applyThemeMode(mode: String) {
    setThemeMode(mode)
    if (themeFollowWallpaper.value) {
        setChatBackground(ThemeWallpaper.wallpaperForThemeMode(mode, accentColor.value))
    }
}

/** 选主题颜色：换颜色 +（跟随开着）换配套壁纸。 */
fun SettingsStore.applyAccentColor(key: String) {
    setAccentColor(key)
    if (themeFollowWallpaper.value) {
        setChatBackground(ThemeWallpaper.accentWallpaper[key] ?: "default")
    }
}

/**
 * 动态壁纸（0.2.14）：只对 10 张科幻内置图生效。
 * 效果 = TDLib backgroundTypeWallpaper.isMoving 的语义（javap 核过 1.8.71：
 * isMoving = "True, if the background needs to be slightly moved when device is tilted"，
 * 即倾斜手机时壁纸轻微移动），再加滑动聊天列表时的视差移动。
 * 实现：图按 1.12 倍放大画在底下（留出移动余量），drawBehind 里按倾斜偏移 +
 * 滚动偏移平移；动画总开关关了（或省电开着）就不动，退回静态 chatBackground。
 * 非科幻图 / 纯色 / 渐变 / 自定义图一律走普通 chatBackground，不动。
 * 注意：hooks（remember/LaunchedEffect/DisposableEffect）必须每轮都按同样顺序
 * 调用，所以不能在 hooks 之后 early return——先算好 moving 再分支选修饰器。
 */
@Composable
fun Modifier.chatBackgroundMoving(
    value: String,
    listState: LazyListState?,
    motionEnabled: Boolean,
): Modifier = composed {
    val resId = if (value.startsWith("builtin:")) {
        builtinResId(value.removePrefix("builtin:"))
    } else {
        0
    }
    val isSciFi = resId != 0 && value.removePrefix("builtin:").startsWith("scifi_")
    val context = LocalContext.current
    val density = LocalDensity.current
    val maxShiftPx = with(density) { 10.dp.toPx() }
    // 图在 IO 线程解（1152x2048 的 jpg 主线程解会卡一帧），没解出来先走静态背景。
    var bitmap by remember(resId) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(resId) {
        bitmap = if (isSciFi) {
            withContext(Dispatchers.IO) {
                BitmapFactory.decodeResource(context.resources, resId)
            }
        } else {
            null
        }
    }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    // 倾斜监听只在真正要动时注册（enabled=false 时只留一个全 0 的 State，不耗电）。
    val tilt = rememberTiltOffset(enabled = isSciFi && motionEnabled && listState != null)
    val moving = isSciFi && motionEnabled && listState != null && imageBitmap != null
    if (moving) {
        this.drawBehind {
            // 滚动视差：已滚过的像素 * 0.06，三角波包在 ±28px 里来回——
            // 一直往下滚也不会跑出画布，也不会突然跳一下。
            val scrolled = listState!!.firstVisibleItemIndex * 600f +
                listState.firstVisibleItemScrollOffset
            val phase = (scrolled * 0.06f) % 112f
            val scrollShift = if (phase < 56f) phase - 28f else 84f - phase
            val bmp = imageBitmap!!
            val scale = maxOf(size.width / bmp.width, size.height / bmp.height) * 1.12f
            val w = bmp.width * scale
            val h = bmp.height * scale
            val dx = (size.width - w) / 2f + tilt.value.x * maxShiftPx
            val dy = (size.height - h) / 2f + tilt.value.y * maxShiftPx + scrollShift
            drawImage(
                image = bmp,
                dstOffset = IntOffset(dx.roundToInt(), dy.roundToInt()),
                dstSize = IntSize(w.roundToInt(), h.roundToInt()),
            )
        }
    } else {
        this.chatBackground(value)
    }
}

/**
 * 倾斜偏移（-1..1，x 右正、y 下正）：加速度计读数相对打开聊天那一刻的
 * 基线，低通平滑后归一化。没有加速度计（模拟器）返回全 0，不动。
 * enabled=false 时不注册监听（不耗电），只留一个全 0 的 State；
 * DisposableEffect key 用 enabled，开关翻转时自动注销/重注册。
 */
@Composable
private fun rememberTiltOffset(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val tiltState = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, enabled) {
        if (!enabled) {
            return@DisposableEffect onDispose { }
        }
        val sensorManager =
            context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose { }
        }
        var baselineX: Float? = null
        var baselineY: Float? = null
        var smoothX = 0f
        var smoothY = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0]
                val ay = event.values[1]
                if (baselineX == null) {
                    baselineX = ax
                    baselineY = ay
                    return
                }
                // 相对基线的倾斜（手机左右/前后倾），低通平滑防抖动；
                // 约 4 m/s² 的倾斜对应满幅（±1），再钳到 ±1。
                val dx = (ax - baselineX!!) / 4f
                val dy = (ay - baselineY!!) / 4f
                smoothX = smoothX * 0.8f + dx * 0.2f
                smoothY = smoothY * 0.8f + dy * 0.2f
                // 倾斜手机时壁纸反向轻微移动（视差感）。
                tiltState.value = Offset(
                    (-smoothX).coerceIn(-1f, 1f),
                    (-smoothY).coerceIn(-1f, 1f),
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(
            listener, sensor, SensorManager.SENSOR_DELAY_UI,
        )
        onDispose { sensorManager.unregisterListener(listener) }
    }
    return tiltState
}

/**
 * 解一张聊天背景图：先读尺寸再按最长边 ≤1920 下采样，避免原图
 *（手机相册动辄几千万像素）整张进内存。任何异常都返回 null，
 * 由调用方回落 default，不抛异常、不崩。
 */
private fun decodeBackgroundBitmap(context: Context, uriString: String): Bitmap? {
    return try {
        val uri = Uri.parse(uriString)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide <= 0) return null
        var sampleSize = 1
        while (maxSide / sampleSize > 1920) sampleSize *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    } catch (_: Exception) {
        null
    }
}
