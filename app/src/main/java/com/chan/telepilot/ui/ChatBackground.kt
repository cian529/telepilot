package com.chan.telepilot.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.paint
import androidx.compose.ui.res.painterResource
import com.chan.telepilot.R
import com.chan.telepilot.ui.theme.AppBackgroundBrush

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
 * - "image:<uri>" → BitmapFactory 解 Uri，全屏铺满（ContentScale.Crop），
 *   解失败回落 default。
 * - 其他未知值一律回落 default。
 *
 * 0.2.28：壁纸是静态的（用户定：取消壁纸动态）——背景直接画在 Scaffold 上
 * （.chatBackground(value)），不再另起一层、不再动；动态层 ChatBackgroundLayer
 * 与倾斜监听 rememberTiltOffset 已删。动画开关与省电模式不再影响背景。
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

/** 内置背景 key → drawable（0.2.7 三张 + 0.2.14 十张科幻图 + 0.2.28 五张真人图）。 */
fun builtinResId(key: String): Int = when (key) {
    "plane" -> R.drawable.bg_plane
    "aurora" -> R.drawable.bg_aurora
    "geo" -> R.drawable.bg_geo
    // 0.2.59：霓虹城（Liquid Glass 开着时主页列表的背景，效果图同款底；
    // 只用在列表页，聊天页不用它）。
    "neon_city" -> R.drawable.bg_neon_city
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
    "real_01" -> R.drawable.bg_real_01
    "real_02" -> R.drawable.bg_real_02
    "real_03" -> R.drawable.bg_real_03
    "real_04" -> R.drawable.bg_real_04
    "real_05" -> R.drawable.bg_real_05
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

/** 5 张真人内置背景（key / 显示名 / drawable），0.2.28：白人 2、黑人 1、亚洲人 2，均为暗调。 */
val RealBackgrounds = listOf(
    Triple("real_01", "暮色鎏金", R.drawable.bg_real_01),
    Triple("real_02", "霓虹夜色", R.drawable.bg_real_02),
    Triple("real_03", "陶土暖阳", R.drawable.bg_real_03),
    Triple("real_04", "暮紫佳人", R.drawable.bg_real_04),
    Triple("real_05", "雾林翡翠", R.drawable.bg_real_05),
)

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
