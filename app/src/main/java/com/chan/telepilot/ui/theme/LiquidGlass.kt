package com.chan.telepilot.ui.theme

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import android.os.Build
import android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.chan.telepilot.diagnostics.CrashLogger
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * Liquid Glass 原型（0.2.56，实验功能，聊天设置里开关，默认关）。
 *
 * 三层做法（iOS Liquid Glass 的 Android 近似版，做不到系统级 1:1）：
 * 1. 实时模糊：Haze（haze-android 1.1.0，见 build.gradle.kts 注释）——背景内容
 *    经 Modifier.haze(state) 进一层，玻璃面经 Modifier.hazeChild(state, style)
 *    把背后内容模糊着画出来。API 31 以下没有 RenderEffect，Haze 自动降级成
 *    半透明底（fallbackTint）；省电模式开着时也降级（blurEnabled=false）。
 * 2. 折射：AGSL 自定义着色器（RuntimeShader，API 33+ 才有；以下直接跳过）。
 *    只扭曲玻璃面的背景层（折射越靠近边缘越强，中间几乎不动——iOS 玻璃就是
 *    边缘折射最明显），不碰上面的文字/图标。着色器编译失败也只跳过折射，
 *    不影响模糊与高光。
 * 3. 边缘高光：上沿亮边 + 下沿弱光的 1dp 渐变描边 + 纵向玻璃 tint（上亮下带
 *    一点品牌蓝），玻璃厚度感主要靠它。
 *
 * 配色按 CianGram 自己的：主色 #5288C1（钢蓝，TelePilotColors.Primary），
 * 深色背景渐变 #17212B → #0E1621 → #0A0F16。别用 Telegram 官方蓝 #229ED9。
 *
 * 性能底线：全套玻璃只上少量元素（顶栏、底部导航、悬浮按钮、弹窗），聊天列表
 * 每行只做轻量玻璃（半透明底 + 细高光，不走 Haze、不走着色器），列表滑动不
 * 能明显掉帧。真机达不到就降级（只留模糊+高光、去掉折射），不要硬上。
 *
 * 诚实说明（原型局限，写给下一版）：
 * - 顶栏/底栏的背景目前是静态渐变（Scaffold 的 topBar/bottomBar 是固定头尾，
 *   列表不会从它下面滑过），Haze 模糊在那里几乎看不出动，玻璃感主要靠 tint
 *   与高光；真正“列表从玻璃下模糊滑过”的效果要把列表改成 edge-to-edge
 *   （内容顶/底 padding 顶进栏下，栏悬浮在列表之上），那是下一版的活。
 * - 折射目前只在 FAB 与聊天顶栏（壁纸是照片、有纹理）上看得出来；渐变底上
 *   折射本身就没东西可扭。FAB 是最能看出 Liquid Glass 效果的地方（列表
 *   从它下面滑过，又有头像/文字纹理可折射）。
 *
 * 0.2.57 闪退根因（红米 K70 真机：开关一开就闪退，已定位、已修）：
 * Haze 1.1.0 的 HazeChildNode.drawEffectWithGraphicsLayer() 里有
 * require(bg.isSpecified) { "backgroundColor not specified..." }，bg 从
 * scope → style → LocalHazeStyle 依次取；0.2.56 给 HazeStyle 传了
 * backgroundColor = Color.Unspecified，开关一开（blurEnabled=true）走到
 * 模糊绘制就直接抛 IllegalArgumentException。修法：底色给已指定的不透明色
 *（深色 SolidSurface、浅色白），它只画在模糊内容下面再叠 tint，玻璃观感不变。
 * 另外 0.2.57 把 AGSL 折射与弹窗窗口模糊也都包了 try/catch——开玻璃失败只
 * 降级（留模糊+高光或半透明底），绝不能再闪退；关键步骤记 CrashLogger 诊断日志。
 */
object LiquidGlassColors {
    /** 玻璃主色：CianGram 钢蓝。 */
    val Primary = TelePilotColors.Primary

    /** 深色玻璃 tint（纵向：上亮 → 中透 → 下带品牌蓝）。 */
    val TintDark: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.10f),
            Color.White.copy(alpha = 0.04f),
            Primary.copy(alpha = 0.12f),
        ),
    )

    /** 浅色玻璃 tint。 */
    val TintLight: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.50f),
            Color.White.copy(alpha = 0.30f),
            Primary.copy(alpha = 0.10f),
        ),
    )

    /** 边缘高光描边（纵向：上沿亮 → 中间弱 → 下沿稍亮）。 */
    val RimDark: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.45f),
            Color.White.copy(alpha = 0.06f),
            Color.White.copy(alpha = 0.20f),
        ),
    )
    val RimLight: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.70f),
            Color.White.copy(alpha = 0.15f),
            Color.White.copy(alpha = 0.35f),
        ),
    )

    /** Haze 的 tint（模糊层上面那层色，深色浅、浅色更浅）。 */
    fun hazeTint(isDark: Boolean): Color =
        if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.30f)

    /** Haze 降级底（没模糊时用的半透明实色，深色深蓝灰、浅色白）。 */
    fun fallbackTint(isDark: Boolean): Color =
        if (isDark) TelePilotColors.SolidSurface.copy(alpha = 0.85f)
        else Color.White.copy(alpha = 0.85f)
}

/**
 * 边缘折射 AGSL（API 33+）。
 * 折射强度越靠近边缘越大（band 以内的边缘带），中间不动；采样方向朝内
 * （往中心采，不会采到层外黑边）。strength 单位是像素。
 */
private const val REFRACTION_AGSL = """
    uniform shader composable;
    uniform vec2 size;
    uniform float strength;
    vec4 main(vec2 fragCoord) {
        vec2 uv = fragCoord / size;
        float ex = min(uv.x, 1.0 - uv.x);
        float ey = min(uv.y, 1.0 - uv.y);
        float edge = min(ex, ey);
        float band = 0.12;
        float f = clamp(1.0 - edge / band, 0.0, 1.0);
        f = f * f * (3.0 - 2.0 * f);
        vec2 dir = uv - 0.5;
        float len = length(dir);
        vec2 n = dir / max(len, 0.0001);
        vec2 sampleCoord = fragCoord - n * f * strength;
        return composable.eval(sampleCoord);
    }
"""

/** 折射着色器：API 33 以下或编译失败返回 null（只跳过折射，别处不受影响）。 */
@Composable
private fun rememberRefractionShader(): RuntimeShader? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return remember {
        try {
            RuntimeShader(REFRACTION_AGSL)
        } catch (e: Exception) {
            // 0.2.57：着色器在真机 GPU 上编译失败也只跳过折射；记一笔，方便定位。
            CrashLogger.log("LiquidGlass shader compile failed: ${e.message}")
            null
        }
    }
}

// 0.2.57：backgroundColor 必须给一个已指定的不透明色——这是 0.2.56 闪退的根因。
// Haze 1.1.0 的 HazeChildNode.drawEffectWithGraphicsLayer() 里有
// require(bg.isSpecified) { "backgroundColor not specified..." }，bg 从 scope →
// style → LocalHazeStyle 依次取；0.2.56 传 Color.Unspecified，开关一开
//（blurEnabled=true）走到模糊绘制就直接抛 IllegalArgumentException。
// 这层底色画在模糊内容下面（再叠 tint），深色用 SolidSurface、浅色用白，
// 玻璃观感不变。千万别再传 Unspecified。
private fun liquidGlassHazeStyle(isDark: Boolean, blurRadius: Dp): HazeStyle =
    HazeStyle(
        backgroundColor = if (isDark) TelePilotColors.SolidSurface else Color.White,
        tint = HazeTint(LiquidGlassColors.hazeTint(isDark)),
        blurRadius = blurRadius,
        noiseFactor = 0.08f,
        fallbackTint = HazeTint(LiquidGlassColors.fallbackTint(isDark)),
    )

/**
 * 全套玻璃容器（顶栏、底部导航、悬浮按钮、弹窗）。
 * enabled=false 时原样渲染内容（不包任何玻璃层），关掉开关界面与原来一模一样。
 * blurEnabled=false（省电模式）时 Haze 只画半透明底、不模糊。
 *
 * 结构（背景层与内容层分开，折射只扭曲背景）：
 *   外层 Box（clip 到 shape）
 *   ├─ 背景层 Box：hazeChild（实时模糊）+ graphicsLayer（AGSL 折射），无子项
 *   ├─ tint 层：纵向玻璃渐变（不被折射）
 *   ├─ 高光层：1dp 渐变描边（不被折射）
 *   └─ 内容层：文字/图标（不被折射）
 */
@SuppressLint("NewApi") // createRuntimeShaderEffect 是 API 33+ 的 framework API，
 // 但只在 shader != null 时才调，而 shader 只在 API 33+ 才创建（见 rememberRefractionShader）。
@Composable
fun LiquidGlassBox(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    blurEnabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    blurRadius: Dp = 24.dp,
    refractionStrength: Float = 12f,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier, content = content)
        return
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val style = remember(isDark, blurRadius) { liquidGlassHazeStyle(isDark, blurRadius) }
    val shader = rememberRefractionShader()
    val tintBrush = if (isDark) LiquidGlassColors.TintDark else LiquidGlassColors.TintLight
    val rimBrush = if (isDark) LiquidGlassColors.RimDark else LiquidGlassColors.RimLight
    // 注意：hazeChild 的 block receiver 也有 blurEnabled 属性，直接写
    // blurEnabled = blurEnabled 会变成自赋值；先取出来再传。
    val wantBlur = blurEnabled
    // 0.2.57：折射一旦在真机上抛过一次就永久停用（只留模糊+高光）。
    // createRuntimeShaderEffect 是在 graphicsLayer 的绘制闭包里调的，构造时
    // 编译通过不等于驱动层建 effect 也通过；这里的 try/catch 是第二道防线，
    // 失败只降级、绝不闪退。booleanArrayOf 是普通 remembered 对象，不触发重组。
    val refractionBroken = remember { booleanArrayOf(false) }
    // 0.2.57：诊断日志（每个玻璃面只记一次）——下次再闪退，诊断页能看到当时
    // 是哪个环节出的事（api 级别、模糊开没开、着色器有没有）。
    val logged = remember { booleanArrayOf(false) }
    if (!logged[0]) {
        logged[0] = true
        CrashLogger.log(
            "LiquidGlass on: api=${Build.VERSION.SDK_INT} blur=$wantBlur " +
                "shader=${shader != null} radius=$blurRadius",
        )
    }
    Box(modifier = modifier.clip(shape)) {
        // 1) 背景层：Haze 模糊 + AGSL 折射（无子项，只扭曲背景）
        Box(
            Modifier
                .matchParentSize()
                .then(
                    if (shader != null && refractionStrength > 0f) {
                        Modifier.graphicsLayer {
                            if (refractionBroken[0]) {
                                renderEffect = null
                            } else {
                                try {
                                    shader.setFloatUniform("size", size.width, size.height)
                                    shader.setFloatUniform("strength", refractionStrength)
                                    renderEffect =
                                        android.graphics.RenderEffect.createRuntimeShaderEffect(
                                            shader,
                                            "composable",
                                        ).asComposeRenderEffect()
                                } catch (e: Exception) {
                                    // 0.2.57：驱动层建 effect 失败——停用折射，只留模糊+高光。
                                    refractionBroken[0] = true
                                    renderEffect = null
                                    CrashLogger.log(
                                        "LiquidGlass refraction effect failed, disabled: ${e.message}",
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .hazeChild(hazeState, style = style) { this.blurEnabled = wantBlur },
        )
        // 2) 玻璃 tint（纵向渐变，给厚度感）
        Box(Modifier.matchParentSize().background(tintBrush, shape))
        // 3) 边缘高光（上沿亮边、下沿弱光）
        Box(Modifier.matchParentSize().border(1.dp, rimBrush, shape))
        // 4) 内容（不被折射；不加 matchParentSize——内容决定盒子大小，
        //    上面三层 matchParentSize 跟着它走；全加 matchParentSize 盒子会缩成 0）
        Box(contentAlignment = androidx.compose.ui.Alignment.Center, content = content)
    }
}

/**
 * 聊天列表每行的轻量玻璃（半透明底 + 细高光，不走 Haze、不走着色器，滑动不卡）。
 * enabled=false 时返回原修饰（界面与原来一模一样）。
 * 注意：调用方须把行的外 padding 改成 horizontal=0、vertical=4dp，内 padding
 * 改成 horizontal=12dp、vertical=8dp（内容位置与原来 12dp/12dp 一致，
 * 行与行之间留 8dp 缝、卡片才分得开）。见 ChatListScreen.ChatRow。
 */
fun Modifier.liquidGlassRow(
    isDark: Boolean,
    enabled: Boolean,
): Modifier {
    if (!enabled) return this
    val bg = if (isDark) {
        Color.White.copy(alpha = 0.04f)
    } else {
        Color.Black.copy(alpha = 0.04f)
    }
    val rim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.10f),
            Color.White.copy(alpha = 0.02f),
        ),
    )
    val shape = RoundedCornerShape(16.dp)
    return this
        .background(bg, shape)
        .border(1.dp, rim, shape)
}

/**
 * 弹窗背后的窗口模糊（API 31+，Dialog 的 window 上开 FLAG_BLUR_BEHIND）。
 * 在 AlertDialog/Dialog 的内容里调用一次即可；API 31 以下什么都不做
 * （走默认 dim，不报错）。blurRadius 单位像素，系统会 clamp。
 */
@Composable
fun DialogBlurBehindEffect(blurRadius: Int = 48) {
    val view = LocalView.current
    SideEffect {
        // 0.2.57：窗口属性操作包一层 try/catch——个别 ROM 上 attributes 赋值
        // 可能抛，失败只跳过窗口模糊、绝不能闪退。
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                window.addFlags(FLAG_BLUR_BEHIND)
                val attrs = window.attributes
                attrs.blurBehindRadius = blurRadius
                window.attributes = attrs
            }
        } catch (e: Exception) {
            CrashLogger.log("LiquidGlass dialog blur failed: ${e.message}")
        }
    }
}

/** 玻璃弹窗的容器色（半透明，让背后的模糊透出来；关着开关时不用这个色）。 */
fun glassDialogContainerColor(isDark: Boolean): Color =
    if (isDark) TelePilotColors.SolidSurface.copy(alpha = 0.82f)
    else Color.White.copy(alpha = 0.82f)
