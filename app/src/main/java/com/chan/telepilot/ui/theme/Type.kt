package com.chan.telepilot.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * TelePilot 字阶（与 ShellPilot / GitPilot / WatchPilot 同款）。
 * 字号只用 11/12/13/14/16/20/24 七档；数字与日志一律等宽。
 */
val TelePilotTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.15.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp,
        fontWeight = FontWeight.Normal, letterSpacing = 0.5.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Normal, letterSpacing = 0.4.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp,
    ),
)

/** 分区标题：12sp Medium、字距 0.8、三级灰，不着色。 */
val SectionLabelStyle = TextStyle(
    fontSize = 12.sp, lineHeight = 16.sp,
    fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp,
)

/** 等宽正文：日志正文。 */
val MonoBodyStyle = TextStyle(
    fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp,
)

/** 等宽数据：地址、延迟、时间戳。 */
val MonoDataStyle = TextStyle(
    fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp,
)

/**
 * 对话页字阶（0.2.5，照官方 Telegram 比例放大；0.2.6 正文再放大一档到 19sp，
 * 让长链接消息排两行）：只对话页用，
 * 全局 Typography 别动——列表/设置/联系人保持原字号。
 */
val ChatBodyStyle = TextStyle(
    fontSize = 19.sp, lineHeight = 25.sp,
    fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp,
)

/**
 * 0.2.29：可调字号版正文样式——fontSizeSp 由设置里的 messageFontSize 给
 * （默认 19sp = ChatBodyStyle，范围 14~22）。行高按默认比例 25/19 等比放缩，
 * 22sp 下长消息、引用块、翻译行仍正常换行不断行。
 */
fun chatBodyStyle(fontSizeSp: Int): TextStyle = TextStyle(
    fontSize = fontSizeSp.sp,
    lineHeight = (fontSizeSp * 25f / 19f).sp,
    fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp,
)

/** 对话页发送者名：15sp，字重保持 Medium（本来就粗，不改）。 */
val ChatSenderNameStyle = TextStyle(
    fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
)

/** 对话页时间戳 / 浏览数 / 发送失败：12sp。 */
val ChatTimeStyle = TextStyle(
    fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal,
)

/** 对话页翻译按钮（翻译 / 收起译文）：14sp。 */
val ChatTranslateButtonStyle = TextStyle(
    fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
)

/** 对话页日期胶囊（今天 / 昨天）与置顶栏标题：14sp。 */
val ChatDateCapsuleStyle = TextStyle(
    fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
)

/** 对话页置顶栏内容预览：15sp。 */
val ChatPinnedPreviewStyle = TextStyle(
    fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal,
)

/** 对话页引用块：引用人名字 14sp、被引内容 13sp。 */
val ChatQuoteNameStyle = TextStyle(
    fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium,
)
val ChatQuotePreviewStyle = TextStyle(
    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal,
)

/**
 * 0.2.29：可调字号版引用/链接预览正文样式——引用块被引内容与链接预览描述
 * 跟着消息字号走，按默认比例 13/19 等比放缩，下限 11sp（字号调到最小 14sp
 * 时引用行仍可读）。引用人名（ChatQuoteNameStyle 14sp）与预览标题不动。
 */
fun chatQuotePreviewStyle(fontSizeSp: Int): TextStyle {
    val size = maxOf(11, (fontSizeSp * 13f / 19f).roundToInt())
    return TextStyle(
        fontSize = size.sp,
        lineHeight = (size * 18f / 13f).sp,
        fontWeight = FontWeight.Normal,
    )
}

/**
 * 主页字阶（0.2.6，照官方 Telegram 主页比例放大）：只主页用，
 * 全局 Typography 别动——对话页（0.2.5 的字阶）与设置页保持原字号。
 * 0.2.17：用户反馈主页字太小，名字/预览/时间各加 2sp。
 * 官方对照（DialogCell.java）：名字 17sp、预览 16sp；我们现在名字 19sp、
 * 预览 17sp、时间 15sp，比官方各大 2sp。
 */
val HomeChatNameStyle = TextStyle(
    fontSize = 19.sp, lineHeight = 26.sp,
    fontWeight = FontWeight.SemiBold, letterSpacing = 0.15.sp,
)

/** 主页最后一条消息预览：17sp（0.2.17：15sp→17sp）。 */
val HomePreviewStyle = TextStyle(
    fontSize = 17.sp, lineHeight = 23.sp,
    fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp,
)

/** 主页右边时间（03:02 / 昨天 / 11-27）：15sp（0.2.17：13sp→15sp）。 */
val HomeTimeStyle = TextStyle(
    fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
)

/** 主页分类标签（所有 / 联系人 / 群组 / 机器人 / 频道 / 陌生人）与文件夹 chip：15sp。 */
val HomeFilterTabStyle = TextStyle(
    fontSize = 15.sp, lineHeight = 21.sp,
    fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp,
)

/** 主页分类标签选中态：15sp，加粗（与未选中态区分）。 */
val HomeFilterTabSelectedStyle = TextStyle(
    fontSize = 15.sp, lineHeight = 21.sp,
    fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp,
)

/** 主页未读角标里的数字（列表角标 / 分类角标 / 导航角标）：12sp。 */
val HomeBadgeStyle = TextStyle(
    fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
)

/** 底部导航文字（聊天 / 联系人 / 设置 / 个人资料）：13sp。 */
val HomeNavLabelStyle = TextStyle(
    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
)

/** 主页顶栏标题“CianGram”：22sp。 */
val HomeTopTitleStyle = TextStyle(
    fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold,
)
