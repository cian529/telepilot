package com.chan.telepilot.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.chan.telepilot.data.SettingsStore
import com.chan.telepilot.ui.theme.LiquidGlassBox
import com.chan.telepilot.ui.theme.appBackground
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 扫码加设备（0.2.8，设备页 → 扫码连桌面版/网页版）。
 * CameraX 预览 + ZXing 解码（不引 ML Kit，免 Play 服务模型下载）。
 * 扫到任意二维码文本都回传，调用方校验是不是 tg://login 链接。
 * 注意：不用 SettingsSubPageScaffold（它的内容区是可滚动 Column，
 * 预览的 fillMaxSize 在里面测不到高度），这里自带顶栏。
 */
@Composable
fun QrScannerScreen(
    onResult: (String) -> Unit,
    onBack: () -> Unit,
    // 0.2.61：玻璃开关由调用方（DevicesPage）把 SettingsStore 传下来；
    // 没传时玻璃全关、界面与原来一模一样。
    settings: SettingsStore? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // 0.2.61：Liquid Glass——顶栏变玻璃胶囊。相机预览是 SurfaceView，
    // Haze 采不到它，底栏提示文字不铺玻璃，只铺顶栏（走 fallbackTint 半透明底）。
    // 0.2.62：兜底 flow 必须无条件 remember——0.2.61 的条件调用 hooks，
    // settings 一旦在 null / 非 null 之间翻一次，Compose 槽位就错位闪退。
    val fallbackLiquidGlass = remember { MutableStateFlow(false) }
    val fallbackPowerSaver = remember { MutableStateFlow(false) }
    val liquidGlass by (settings?.liquidGlassEnabled ?: fallbackLiquidGlass)
        .collectAsState()
    val powerSaver by (settings?.powerSaver ?: fallbackPowerSaver)
        .collectAsState()
    val hazeState = remember { HazeState() }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) {
            Toast.makeText(context, "需要相机权限才能扫码", Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    // 扫到一次就停（避免同一码反复回调）。
    var handled by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().appBackground().statusBarsPadding(),
    ) {
        // 0.2.61：顶栏变玻璃胶囊（56dp 高、28dp 圆角、左右各 12dp 边距，
        // 与主页顶栏胶囊同款）；关着时 LiquidGlassBox 只剩普通 Box，Row 与原来一样。
        LiquidGlassBox(
            hazeState = hazeState,
            enabled = liquidGlass,
            blurEnabled = !powerSaver,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
                .then(
                    if (liquidGlass) Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    else Modifier,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .then(
                        if (liquidGlass) Modifier.height(56.dp).padding(horizontal = 8.dp)
                        else Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "扫码登录",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (!hasPermission) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "需要相机权限才能扫码",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("授予相机权限")
                }
            }
            return@Column
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener(
                        {
                            try {
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(
                                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST,
                                    )
                                    .build()
                                analysis.setAnalyzer(
                                    ContextCompat.getMainExecutor(ctx),
                                ) { imageProxy ->
                                    if (!handled) {
                                        decodeQr(imageProxy)?.let { text ->
                                            handled = true
                                            onResult(text)
                                        }
                                    }
                                    imageProxy.close()
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis,
                                )
                            } catch (_: Exception) {
                                // 相机被占用/不可用时不崩，页面留白，用户可返回。
                            }
                        },
                        ContextCompat.getMainExecutor(ctx),
                    )
                    previewView
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    modifier = Modifier.padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "将二维码对准取景框",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "桌面版 / 网页版 Telegram → 设置 → 设备 → 关联桌面设备",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** ImageProxy（YUV_420_888）→ ZXing 解码。只认二维码，解不出返回 null。 */
private fun decodeQr(imageProxy: ImageProxy): String? {
    return try {
        val yPlane = imageProxy.planes[0]
        val yBuffer = yPlane.buffer
        val ySize = yBuffer.remaining()
        val yuv = ByteArray(ySize)
        yBuffer.get(yuv)
        val source = PlanarYUVLuminanceSource(
            yuv,
            imageProxy.width,
            imageProxy.height,
            0,
            0,
            imageProxy.width,
            imageProxy.height,
            false,
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        QRCodeReader().decode(bitmap).text
    } catch (_: Exception) {
        null
    }
}
