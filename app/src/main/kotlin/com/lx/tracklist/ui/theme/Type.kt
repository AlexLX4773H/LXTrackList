package com.lx.tracklist.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Typography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

/** Compact bold badge text style (10sp). */
val Typography.badge: TextStyle
    get() = labelSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 12.sp)

/** Helper/caption text style (11sp). */
val Typography.caption: TextStyle
    get() = bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp)

/** Chip label text style (12sp Medium). */
val Typography.chip: TextStyle
    get() = labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)

// Entity card (MediaCard on Home / Library) text: one step below the base tokens so the
// title, subtitle, progress, badges and airing strip fit within the cover height.

/** Entity card title (13sp Bold). */
val Typography.cardTitle: TextStyle
    get() = titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp)

/** Entity card subtitle / creator line (10sp). */
val Typography.cardSubtitle: TextStyle
    get() = caption.copy(fontSize = 10.sp, lineHeight = 13.sp)

/** Entity card progress text (10sp SemiBold). */
val Typography.cardProgress: TextStyle
    get() = labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 13.sp)

/** Entity card badge / pill text (9sp Bold). */
val Typography.cardBadge: TextStyle
    get() = badge.copy(fontSize = 9.sp, lineHeight = 11.sp)

/** Entity card meta text such as the airing-schedule strip (9sp). */
val Typography.cardMeta: TextStyle
    get() = labelSmall.copy(fontSize = 9.sp, lineHeight = 12.sp)
