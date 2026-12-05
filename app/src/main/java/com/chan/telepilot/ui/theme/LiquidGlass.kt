package com.chan.telepilot.ui.theme

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import android.os.Build
import android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
 * 3. 边缘高光：上沿亮边 + 下沿弱光的 2dp 渐变描边 + 纵向玻璃 tint（上亮下带
 *    一点品牌蓝）+ 顶部斜射反光（sheen），玻璃厚度感主要靠它。
 *
 * 0.2.58（玻璃感做强 + 不够通透，用户 13:20 截图反馈：玻璃卡片太暗太实）：
 * - 底色半透明：HazeStyle.backgroundColor 从不透明纯色改成 alpha 0.30——
 *   require 只要求已指定，不要求不透明；不透明底是“像一层深色 tint”的根因
 *   （Haze 源码：bg 先画在模糊内容下面，采样不到内容的地方就只剩实色底）。
 *   半透明后背后的渐变/内容透出来，模糊半径加大到 32dp 保证透过来的是柔的，
 *   字不糊。降级底（fallbackTint，没模糊时）也从 0.85 降到 0.68。
 * - tint 更淡：Haze tint 与纵向 tint 的透明度都往下降，少盖一层纱。
 * - 高光更亮更粗：描边 1dp→2dp，亮度提高；再加一层顶部斜射反光（sheen）。
 *
 * 0.2.59（按效果图 100% 目标：透度、亮度、高光、折射、胶囊比例全部往图上靠）：
 * - 背景：开玻璃且深色主题时，主页背景换成霓虹城壁纸（ChatListScreen 里
 *   换，builtin:neon_city，另盖 25% 黑纱保字清楚）——效果图里玻璃九成
 *   靠壁纸，黑底上再调参数也到不了；玻璃再透也只能透出背后的东西。
 *   （0.2.60 已撤：用户 14:40 实测说亮底图衬花了字、不要底图，背景恢复深色渐变。）
 * - 更透：Haze 底色 alpha 0.30→0.18，tint 再淡，降级底 0.68→0.55。
 * - 光感加强：边缘高光再亮一档（顶沿 alpha 1.0），斜射 sheen 做强，
 *   再加两处点状高光（左上主光斑 + 右上副光斑），玻璃看起来在发光、会反光。
 * - 折射再明显：默认强度 16→22。
 * - 聊天行按效果图做成玻璃胶囊（见 liquidGlassRow）：底色几乎透明、斜射
 *   反光做进底色、描边 2dp 更亮、圆角 16dp→28dp、左右各留 12dp 边距。
 * - 顶栏胶囊与底部导航胶囊都吃同一套 LiquidGlassBox（同一强度）。
 *
 * 0.2.60（用户 14:40：字体看不清 + 不要底图 + 玻璃效果不够）：
 * - 去底图：背景恢复深色渐变（ChatListScreen 改回 appBackground），
 *   neon_city 映射与 bg_neon_city.jpg 一并删掉，不留无用引用。
 * - 字体：名字纯白 onSurface、预览/时间次要色 onSurfaceVariant（#7F91A4），
 *   在深色渐变上就是 0.2.58 已验过看得清的那套——字糊的根因是亮底图，
 *   不是字色，不改色、不加阴影。
 * - 深色底上玻璃没那么显，玻璃感改靠玻璃本身做强（不靠背景透），五处一起：
 *   描边 2dp→3dp、边缘高光中间段更亮、折射 22→28、sheen 与光斑做强、
 *   再加一处底部高光；Haze 底色 0.18→0.12 更透（仍已指定，不闪退）。
 *   顶栏/筛选项/聊天行/底栏/悬浮按钮全吃同一套，别只改一处。
 *   底线：字清楚、滑动不卡——光只加在背景层/高光层，内容层不动。
 *
 * 0.2.61（用户 15:10：0.2.60 玻璃太亮、晃眼，亮度往回调一档）：
 * - 取 0.2.59 与 0.2.60 的中间值：边缘高光中间段/下沿、sheen 斜射反光、
 *   三处光斑（主/副/底部）、聊天行光斑与行顶沿高光，全部往下降一档；
 *   透明度（Haze 底色 alpha、tint、行底色）、折射 28、描边 3dp 都不动——
 *   玻璃还是玻璃，只是不那么亮。集中改本文件一处，全 App（主页 + 本次
 *   全面开铺的新页面）自动统一亮度，别各页面自己调。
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

    /** 深色玻璃 tint（纵向：上亮 → 中透 → 下带品牌蓝）。0.2.58：更淡，少盖纱。 */
    val TintDark: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.03f),
            Color.White.copy(alpha = 0.01f),
            Primary.copy(alpha = 0.04f),
        ),
    )

    /** 浅色玻璃 tint。0.2.58：更淡。 */
    val TintLight: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.12f),
            Primary.copy(alpha = 0.04f),
        ),
    )

    /** 边缘高光描边（纵向：上沿亮 → 中间弱 → 下沿稍亮）。0.2.60：中间段更亮，整圈更显。0.2.61：亮度往回调一档（取 0.2.59 与 0.2.60 中间值）。 */
    val RimDark: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 1.0f),
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.68f),
        ),
    )
    val RimLight: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 1.0f),
            Color.White.copy(alpha = 0.38f),
            Color.White.copy(alpha = 0.74f),
        ),
    )

    /** Haze 的 tint（模糊层上面那层色，深色浅、浅色更浅）。0.2.58：更淡。 */
    fun hazeTint(isDark: Boolean): Color =
        if (isDark) Color.White.copy(alpha = 0.02f) else Color.White.copy(alpha = 0.10f)

    /** Haze 降级底（没模糊时用的半透明实色，深色深蓝灰、浅色白）。0.2.58：0.85→0.68，更透。 */
    fun fallbackTint(isDark: Boolean): Color =
        if (isDark) TelePilotColors.SolidSurface.copy(alpha = 0.55f)
        else Color.White.copy(alpha = 0.55f)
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
// 0.2.58：底色改成半透明（alpha 0.30）——require 只要求已指定，不要求不透明
//（Haze 文档写的是 "Ideally should be opaque"，只是建议）。不透明底是玻璃
// 看起来“像一层深色 tint”的根因：Haze 源码里 bg 是先画在模糊内容下面的，
// 采样不到内容的地方（顶栏、搜索框上方）就只剩实色底。半透明后背后的渐变透
// 出来，模糊半径已加大到 32dp，透过来的是柔的，字不糊。千万别再传 Unspecified。
// 0.2.59：再透一档（alpha 0.30→0.18）——效果图里玻璃几乎全透；仍已指定，
// 不会重蹈 0.2.56 闪退。
// 0.2.60：再透一档（0.18→0.12）——深色底上玻璃底色越淡，玻璃越不像一层
// tint；仍已指定，不闪退。底线：字清楚——透的是底色，字在内容层不受影响。
private fun liquidGlassHazeStyle(isDark: Boolean, blurRadius: Dp): HazeStyle =
    HazeStyle(
        backgroundColor = if (isDark) TelePilotColors.SolidSurface.copy(alpha = 0.12f)
        else Color.White.copy(alpha = 0.12f),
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
    // 0.2.58：模糊半径 24→32dp（透过来的背景更柔，字不糊）；
    // 折射强度 12→16（边缘折射更明显）。
    // 0.2.60：折射 22→28（深色底上没背景可透，折射是少数能让玻璃“动”
    // 起来的手段，再强一档）。
    blurRadius: Dp = 32.dp,
    refractionStrength: Float = 28f,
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
        // 2.5) 顶部斜射玻璃反光（sheen）：左上亮 → 右下透明。内容层在它上面，
        // 字不受影响；这层只加光，不加底色。0.2.58 新增；0.2.60 做强一档
        // （深色底上光是最显玻璃的东西）。
        Box(
            Modifier.matchParentSize().drawWithCache {
                val sheen = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.32f else 0.43f),
                        Color.White.copy(alpha = if (isDark) 0.13f else 0.17f),
                        Color.Transparent,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.75f, size.height),
                )
                onDrawBehind { drawRect(brush = sheen) }
            },
        )
        // 2.6) 点状高光（0.2.59 新增）：两处光斑（左上主光斑 + 右上副光斑），
        // 像被顶灯照着的真玻璃。径向渐变，只加光、不加底色；内容层在它上面，
        // 字不受影响。0.2.60：两处都做强，再加一处底部高光（中下微亮，玻璃
        // 下沿也反光，整块玻璃才立体）。
        Box(
            Modifier.matchParentSize().drawWithCache {
                val mainGlow = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.27f else 0.35f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.16f, -size.height * 0.20f),
                    radius = size.width * 0.55f,
                )
                val sideGlow = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.18f else 0.24f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.88f, -size.height * 0.10f),
                    radius = size.width * 0.35f,
                )
                val bottomGlow = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.08f else 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.50f, size.height * 1.10f),
                    radius = size.width * 0.50f,
                )
                onDrawBehind {
                    drawRect(brush = mainGlow)
                    drawRect(brush = sideGlow)
                    drawRect(brush = bottomGlow)
                }
            },
        )
        // 3) 边缘高光（0.2.60：2dp→3dp，更粗更亮，深色底上描边是玻璃最显眼的线）
        Box(Modifier.matchParentSize().border(3.dp, rimBrush, shape))
        // 4) 内容（不被折射；不加 matchParentSize——内容决定盒子大小，
        //    上面三层 matchParentSize 跟着它走；全加 matchParentSize 盒子会缩成 0）
        Box(contentAlignment = androidx.compose.ui.Alignment.Center, content = content)
    }
}

/**
 * 轻量玻璃圆钮（0.2.59：顶部胶囊里的搜索/新建按钮）。
 * 不走 Haze——它嵌在胶囊的 LiquidGlassBox 里面，嵌套 hazeChild 会采到
 * 已经模糊过的背景，效果不对还可能触发 Haze 的内部检查；小圆钮只做
 * 半透明底 + 亮边高光，坐在已经是玻璃的胶囊上，玻璃味够了。
 * 0.2.61：补 enabled 参数——开关关着时必须渲染成原来样子（普通可点圆钮，
 * 不带玻璃底/描边），不能只在调用处靠 if 挡；新页面单独用它时也要传
 * enabled = liquidGlass。默认 true，老调用点不用改。
 */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        Box(
            modifier = modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content,
        )
        return
    }
    val rimBrush = if (isDark) LiquidGlassColors.RimDark else LiquidGlassColors.RimLight
    Box(
        modifier = modifier
            .size(40.dp)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (isDark) 0.18f else 0.34f),
                        Color.White.copy(alpha = if (isDark) 0.06f else 0.12f),
                    ),
                ),
                CircleShape,
            )
            // 0.2.60：描边 1.5dp→2dp，与胶囊同款强度。
            .border(2.dp, rimBrush, CircleShape)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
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
    // 0.2.59：效果图的玻璃胶囊——底色几乎透明（顶部 0.09 → 底部 0.01，背景
    // 透得清楚），斜射反光做进底色（对角渐变：左上亮 → 右下透），描边 1dp→2dp
    // 且更亮（顶沿 0.65），圆角 16dp→28dp（胶囊造型，与效果图同款）。还是不走 Haze/着色器，
    // 滑动不卡；字在卡片内容层，不受影响。调用方外 padding 横向改 12dp（与顶栏
    // 胶囊、底栏胶囊同款边距），见 ChatListScreen.ChatRow。
    // 0.2.60：深色底上玻璃靠本身做强——底色中下部再透一档（0.03→0.02），
    // 左上斜射反光做亮（0.09→0.12），描边 2dp→3dp、顶沿 0.65→0.85，
    // 再加一处左上光斑。字在内容层，光只加在背景层，字不受影响。
    val bg = Brush.linearGradient(
        if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.02f),
                Color.White.copy(alpha = 0.01f),
            )
        } else {
            listOf(
                Color.Black.copy(alpha = 0.10f),
                Color.Black.copy(alpha = 0.02f),
                Color.Black.copy(alpha = 0.01f),
            )
        },
    )
    val rim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.75f),
            Color.White.copy(alpha = 0.30f),
        ),
    )
    val shape = RoundedCornerShape(28.dp)
    return this
        .background(bg, shape)
        .drawWithCache {
            val glow = Brush.radialGradient(
                listOf(
                    Color.White.copy(alpha = if (isDark) 0.15f else 0.22f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.18f, -size.height * 0.10f),
                radius = size.width * 0.50f,
            )
            onDrawBehind { drawRect(brush = glow) }
        }
        .border(3.dp, rim, shape)
}

/**
 * 滚动列表里的轻量玻璃卡片（0.2.62，与 liquidGlassRow 同款配方：半透明底 +
 * 左上光斑 + 3dp 边缘高光，不走 Haze、不走着色器）。
 * 必须用这个、不能用 LiquidGlassBox：Haze 1.1.0 禁止 hazeChild 落在同
 * HazeState 的 haze 源里面（HazeChildNode.draw 里
 * require(!state.contentDrawing)，源录制内容层时后代 hazeChild 一绘制就抛
 * IllegalArgumentException）。0.2.61 把 LiquidGlassBox 放进滚动列的 haze
 * 源里，点设置/个人资料首帧就闪退，根因就是这条 require。
 * 列表里的卡片只能用这个（或 liquidGlassRow）：顶栏那种真 Haze 模糊只
 * 能放在滚动容器的兄弟位置（Scaffold 槽位），采滚动内容做模糊源。
 * shape 由调用方定（设置分组卡片 12dp、个人资料电话卡片 16dp、页签 28dp）。
 * enabled=false 时返回原修饰（界面与原来一模一样）。
 */
fun Modifier.liquidGlassCard(
    isDark: Boolean,
    enabled: Boolean,
    shape: Shape = RoundedCornerShape(12.dp),
): Modifier {
    if (!enabled) return this
    val bg = Brush.linearGradient(
        if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.02f),
                Color.White.copy(alpha = 0.01f),
            )
        } else {
            listOf(
                Color.Black.copy(alpha = 0.10f),
                Color.Black.copy(alpha = 0.02f),
                Color.Black.copy(alpha = 0.01f),
            )
        },
    )
    val rim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.75f),
            Color.White.copy(alpha = 0.30f),
        ),
    )
    return this
        .background(bg, shape)
        .drawWithCache {
            val glow = Brush.radialGradient(
                listOf(
                    Color.White.copy(alpha = if (isDark) 0.15f else 0.22f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.18f, -size.height * 0.10f),
                radius = size.width * 0.50f,
            )
            onDrawBehind { drawRect(brush = glow) }
        }
        .border(3.dp, rim, shape)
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

/** 玻璃弹窗的容器色（半透明，让背后的模糊透出来；关着开关时不用这个色）。0.2.58：0.82→0.72，更透。 */
fun glassDialogContainerColor(isDark: Boolean): Color =
    if (isDark) TelePilotColors.SolidSurface.copy(alpha = 0.72f)
    else Color.White.copy(alpha = 0.72f)
