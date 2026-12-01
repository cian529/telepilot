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
 * - "builtin:plane|aurora|geo" → 内置背景图（0.2.7，drawable-nodpi 里的
 *   bg_plane/bg_aurora/bg_geo：纸飞机夜空/暗色极光/深色几何），全屏铺满 Crop。
 * - "image:<uri>" → BitmapFactory 解 Uri，全屏铺满（ContentScale.Crop），
 *   解失败回落 default。
 * - 其他未知值一律回落 default。
 *
 * 注意：这是 Modifier 扩展，须在 @Composable 作用域里调用（内部用
 * remember + LocalContext 解图）；ChatScreen 根部加
 * `.chatBackground(settings.chatBackground…)` 即可。
 * 纯色深底配的是深色消息气泡/文字；浅色主题下用户若选了深底，
 * 消息文字仍走 MaterialTheme.colorScheme（浅色深字），在深底上会偏暗，
 * 这是背景值本身的取舍，v1 不做按背景反转文字色的逻辑。
 */
@Composable
fun Modifier.chatBackground(value: String): Modifier = composed {
    when {
        value.startsWith("builtin:") -> {
            val resId = when (value.removePrefix("builtin:")) {
                "plane" -> R.drawable.bg_plane
                "aurora" -> R.drawable.bg_aurora
                "geo" -> R.drawable.bg_geo
                else -> 0
            }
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
        else -> this.background(brush = AppBackgroundBrush)
    }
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
