package com.chan.telepilot.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * 发图前编辑器（0.2.48，v1 只做遮挡）：
 * 工具只有三样——马赛克笔、涂黑/涂白笔、粗细调节，外加撤销。
 * 确认后返回改好的 Bitmap（调用方存临时文件再发，原图不动）；
 * 取消返回原图。裁剪/文字/箭头这次不做。
 *
 * 马赛克实现：笔刷划过的区域像素化（区域先缩小再用最近邻放大），
 * 不用 RenderScript（已废弃）。撤销用笔触栈：从原图 + 剩余笔触重画。
 */
private enum class PhotoEditTool { MOSAIC, SOLID }

private data class PhotoStroke(
    val tool: PhotoEditTool,
    val color: Int,
    val sizePx: Float,
    val points: List<Offset>,
)

/** 从原图 + 笔触重画一张（撤销时用；平时画画是直接往工作图上增量画）。 */
private fun renderStrokes(base: Bitmap, strokes: List<PhotoStroke>): Bitmap {
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    for (stroke in strokes) applyStroke(canvas, out, stroke)
    return out
}

/** 整条笔触画到 canvas 上（src 是当前工作图，马赛克从它取样）。 */
private fun applyStroke(canvas: Canvas, src: Bitmap, stroke: PhotoStroke) {
    val pts = stroke.points
    if (pts.isEmpty()) return
    if (pts.size == 1) {
        applySegment(canvas, src, stroke.tool, stroke.color, stroke.sizePx, pts[0], pts[0])
        return
    }
    for (i in 1 until pts.size) {
        applySegment(canvas, src, stroke.tool, stroke.color, stroke.sizePx, pts[i - 1], pts[i])
    }
}

/** 一小段（上一点 → 下一点）画到 canvas 上。 */
private fun applySegment(
    canvas: Canvas,
    src: Bitmap,
    tool: PhotoEditTool,
    color: Int,
    sizePx: Float,
    from: Offset,
    to: Offset,
) {
    when (tool) {
        PhotoEditTool.SOLID -> {
            val paint = Paint().apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = sizePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                isAntiAlias = true
            }
            canvas.drawLine(from.x, from.y, to.x, to.y, paint)
        }
        PhotoEditTool.MOSAIC -> {
            // 沿线段插值取点，每点把一块区域像素化（点距小于笔刷才不留空隙）。
            val step = max(4f, sizePx / 3f)
            val dx = to.x - from.x
            val dy = to.y - from.y
            val dist = kotlin.math.hypot(dx, dy)
            val n = max(1, (dist / step).toInt())
            for (k in 0..n) {
                val p = Offset(from.x + dx * k / n, from.y + dy * k / n)
                mosaicPatch(canvas, src, p.x, p.y, sizePx)
            }
        }
    }
}

/** 以 (cx, cy) 为中心、边长 sizePx 的一块区域像素化后画回 canvas。 */
private fun mosaicPatch(canvas: Canvas, src: Bitmap, cx: Float, cy: Float, sizePx: Float) {
    val half = sizePx / 2f
    val left = max(0, (cx - half).toInt())
    val top = max(0, (cy - half).toInt())
    val right = min(src.width, (cx + half).toInt())
    val bottom = min(src.height, (cy + half).toInt())
    val w = right - left
    val h = bottom - top
    if (w <= 0 || h <= 0) return
    val smallW = max(1, w / 12)
    val smallH = max(1, h / 12)
    val region = Bitmap.createBitmap(src, left, top, w, h)
    val small = Bitmap.createScaledBitmap(region, smallW, smallH, false)
    region.recycle()
    val paint = Paint().apply { isFilterBitmap = false }
    canvas.drawBitmap(
        small,
        null,
        RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()),
        paint,
    )
    small.recycle()
}

@Composable
fun PhotoEditorScreen(
    bitmap: Bitmap,
    text: AppText,
    onConfirm: (Bitmap) -> Unit,
    onCancel: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 工作图：原图的 ARGB_8888 可变拷贝，画画时直接往上增量画。
    var working by remember(bitmap) { mutableStateOf(bitmap.copy(Bitmap.Config.ARGB_8888, true)) }
    // 手势回调里读最新工作图（撤销会换掉 working 实例，组合期捕获的值会过期）。
    val workingState = rememberUpdatedState(working)
    var strokes by remember(bitmap) { mutableStateOf<List<PhotoStroke>>(emptyList()) }
    // 画画是原地改 bitmap，靠 version  bump 触发重组、让 Image 重读像素。
    var version by remember(bitmap) { mutableStateOf(0) }
    var undoing by remember { mutableStateOf(false) }
    var drawing by remember { mutableStateOf(false) }
    // 工具：马赛克 / 涂色（黑/白二选一）；粗细是显示单位 dp，画时再换算。
    var tool by remember { mutableStateOf(PhotoEditTool.MOSAIC) }
    var solidColor by remember { mutableStateOf(AndroidColor.BLACK) }
    var brushSizeDp by remember { mutableStateOf(32f) }

    fun doUndo() {
        if (strokes.isEmpty() || undoing || drawing) return
        undoing = true
        val remaining = strokes.dropLast(1)
        strokes = remaining
        scope.launch(Dispatchers.Default) {
            val rendered = renderStrokes(bitmap, remaining)
            withContext(Dispatchers.Main) {
                working = rendered
                version++
                undoing = false
            }
        }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color.Black),
        ) {
            // 顶栏：取消 / 标题 / 确认。
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text(text.cancel, color = Color.White) }
                Spacer(modifier = Modifier.weight(1f))
                Text(text.editPhoto, color = Color.White, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { onConfirm(working) }) {
                    Text(text.save, color = MaterialTheme.colorScheme.primary)
                }
            }
            // 画布：图按 Fit 居中；手势坐标按显示比例换算回 bitmap 坐标。
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val maxWpx = with(density) { maxWidth.toPx() }
                val maxHpx = with(density) { maxHeight.toPx() }
                val scale = min(maxWpx / bitmap.width, maxHpx / bitmap.height)
                val dispWdp = with(density) { (bitmap.width * scale).toDp() }
                val dispHdp = with(density) { (bitmap.height * scale).toDp() }
                val brushSizePx = brushSizeDp * density.density / scale
                val shownBitmap = working
                // version 只用来触发重组（读一次即可，值本身不用）。
                @Suppress("UNUSED_VARIABLE")
                val tick = version
                Box(
                    modifier = Modifier.size(dispWdp, dispHdp)
                        .pointerInput(tool, solidColor, brushSizePx, scale) {
                            var currentPoints = mutableListOf<Offset>()
                            var lastPoint: Offset? = null
                            var canvas: Canvas? = null
                            detectDragGestures(
                                onDragStart = { offset ->
                                    drawing = true
                                    val target = workingState.value
                                    val p = Offset(
                                        (offset.x / scale).coerceIn(0f, (bitmap.width - 1).toFloat()),
                                        (offset.y / scale).coerceIn(0f, (bitmap.height - 1).toFloat()),
                                    )
                                    currentPoints = mutableListOf(p)
                                    lastPoint = p
                                    canvas = Canvas(target)
                                    val color = if (tool == PhotoEditTool.SOLID) solidColor else 0
                                    applySegment(
                                        canvas!!, target, tool, color,
                                        brushSizePx, p, p,
                                    )
                                    version++
                                },
                                onDrag = { change, _ ->
                                    val last = lastPoint ?: return@detectDragGestures
                                    val target = workingState.value
                                    val p = Offset(
                                        (change.position.x / scale)
                                            .coerceIn(0f, (bitmap.width - 1).toFloat()),
                                        (change.position.y / scale)
                                            .coerceIn(0f, (bitmap.height - 1).toFloat()),
                                    )
                                    val c = canvas ?: Canvas(target).also { canvas = it }
                                    val color = if (tool == PhotoEditTool.SOLID) solidColor else 0
                                    applySegment(c, target, tool, color, brushSizePx, last, p)
                                    currentPoints.add(p)
                                    lastPoint = p
                                    version++
                                },
                                onDragEnd = {
                                    drawing = false
                                    if (currentPoints.isNotEmpty()) {
                                        val color =
                                            if (tool == PhotoEditTool.SOLID) solidColor else 0
                                        strokes = strokes + PhotoStroke(
                                            tool = tool,
                                            color = color,
                                            sizePx = brushSizePx,
                                            points = currentPoints.toList(),
                                        )
                                    }
                                    currentPoints = mutableListOf()
                                    lastPoint = null
                                    canvas = null
                                },
                                onDragCancel = {
                                    drawing = false
                                    currentPoints = mutableListOf()
                                    lastPoint = null
                                    canvas = null
                                },
                            )
                        },
                ) {
                    Image(
                        bitmap = shownBitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }
            // 工具栏：马赛克 / 涂黑 / 涂白 + 撤销。
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val selectedColor = MaterialTheme.colorScheme.primary
                if (tool == PhotoEditTool.MOSAIC) {
                    Button(onClick = {}) { Text(text.mosaicBrush) }
                } else {
                    OutlinedButton(onClick = { tool = PhotoEditTool.MOSAIC }) {
                        Text(text.mosaicBrush, color = Color.White)
                    }
                }
                if (tool == PhotoEditTool.SOLID && solidColor == AndroidColor.BLACK) {
                    Button(onClick = {}) { Text(text.brushBlack) }
                } else {
                    OutlinedButton(onClick = {
                        tool = PhotoEditTool.SOLID
                        solidColor = AndroidColor.BLACK
                    }) { Text(text.brushBlack, color = Color.White) }
                }
                if (tool == PhotoEditTool.SOLID && solidColor == AndroidColor.WHITE) {
                    Button(onClick = {}) { Text(text.brushWhite) }
                } else {
                    OutlinedButton(onClick = {
                        tool = PhotoEditTool.SOLID
                        solidColor = AndroidColor.WHITE
                    }) { Text(text.brushWhite, color = Color.White) }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { doUndo() },
                    enabled = strokes.isNotEmpty() && !undoing && !drawing,
                ) { Text(text.undoStroke, color = if (strokes.isEmpty()) Color.Gray else selectedColor) }
            }
            // 粗细滑条。
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text.brushSize, color = Color.White)
                Slider(
                    value = brushSizeDp,
                    onValueChange = { brushSizeDp = it },
                    valueRange = 8f..80f,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text("${brushSizeDp.toInt()}", color = Color.White, modifier = Modifier.width(28.dp))
            }
        }
    }
}
