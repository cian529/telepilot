package com.chan.telepilot.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * 名片二维码（0.2.8，个人资料页左上角二维码图标）。
 * ZXing 生成黑白二维码（扫码器要对比度，任何主题下都用白底黑码）。
 */
object QrCodeHelper {
    /** 用户名 → t.me 链接；没有用户名时用手机号链接（t.me/+86138…）。 */
    fun profileLink(username: String, phone: String): String {
        val name = username.trim().removePrefix("@")
        if (name.isNotEmpty()) return "https://t.me/$name"
        val digits = phone.filter { it.isDigit() || it == '+' }
        return if (digits.isNotEmpty()) "https://t.me/$digits" else "https://t.me/"
    }

    /** 文本 → 二维码 Bitmap（sizePx 边长像素；失败返回 null）。 */
    fun generate(text: String, sizePx: Int): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1,
            )
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}

/** 名片二维码弹窗：二维码 + 链接 + 复制链接。 */
@Composable
fun QrCodeDialog(
    link: String,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val bitmap = remember(link) { QrCodeHelper.generate(link, 512) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("我的二维码") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "二维码",
                        modifier = Modifier.size(240.dp),
                    )
                } else {
                    Text(
                        text = "二维码生成失败",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = link,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "扫码即可打开我的个人资料",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(link))
                onDismiss()
            }) {
                Text("复制链接")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
