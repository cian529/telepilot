package com.chan.telepilot.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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
 * 对话页字阶（0.2.5，照官方 Telegram 比例放大）：只对话页用，
 * 全局 Typography 别动——列表/设置/联系人保持原字号。
 */
val ChatBodyStyle = TextStyle(
    fontSize = 17.sp, lineHeight = 23.sp,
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
