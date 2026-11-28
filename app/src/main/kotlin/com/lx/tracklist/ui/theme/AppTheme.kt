package com.lx.tracklist.ui.theme

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.lx.tracklist.R
import com.lx.tracklist.data.model.MediaStatus

enum class ThemePreset(
    val id: String,
    val displayName: String,
    val category: String, // "default" or "advanced"
    val description: String,
    val previewAssetPath: String? = null,
    val backgroundAssetPath: String? = null
) {
    DEFAULT_DARK(
        id = "default_dark",
        displayName = "Default Dark",
        category = "default",
        description = "Classic LX Track List with vibrant neon green accents on pitch black."
    ),
    LIGHT(
        id = "light",
        displayName = "Clean Light",
        category = "default",
        description = "Crisp white and slate gray with refreshing emerald green accents."
    ),
    DARK_RED(
        id = "dark_red",
        displayName = "Crimson Dark",
        category = "default",
        description = "Deep scarlet red accents on dark charcoal and obsidian black."
    ),
    DARK_BLUE_GREY(
        id = "dark_blue_grey",
        displayName = "Slate Blue & Grey",
        category = "default",
        description = "Ice sky blue accents on slate navy and dark grey surfaces."
    ),
    BEYOND(
        id = "beyond",
        displayName = "Beyond",
        category = "advanced",
        description = "Arcane fantasy with glowing crimson runes, starry night wallpaper & magic orb.",
        previewAssetPath = "file:///android_asset/themes/beyond/preview.jpg",
        backgroundAssetPath = "file:///android_asset/themes/beyond/background.jpg"
    ),
    SLIME(
        id = "slime",
        displayName = "Slime",
        category = "advanced",
        description = "Playful slime meadow with bubbly fluid frames, cyan ripples & mascot styling.",
        previewAssetPath = "file:///android_asset/themes/slime/preview.jpg",
        backgroundAssetPath = "file:///android_asset/themes/slime/background.jpg"
    ),
    GATE(
        id = "gate",
        displayName = "Gate",
        category = "advanced",
        description = "Dungeon portal vortex with heavy industrial riveted steel & hazard amber.",
        previewAssetPath = "file:///android_asset/themes/gate/preview.jpg",
        backgroundAssetPath = "file:///android_asset/themes/gate/background.jpg"
    ),
    SKY(
        id = "sky",
        displayName = "Sky",
        category = "advanced",
        description = "Floating Castle Aincrad with holographic cyan HUD scanlines & neon reticle.",
        previewAssetPath = "file:///android_asset/themes/sky/preview.jpg",
        backgroundAssetPath = "file:///android_asset/themes/sky/background.jpg"
    )
}

data class LXThemeColors(
    val primary: Color,
    val primaryDark: Color,
    val primaryLight: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val border: Color,
    val progressTrack: Color,
    val error: Color,
    val scoreGold: Color,
    val airingBlue: Color,
    val accentSecondary: Color,
    val success: Color = Color(0xFF22C55E),
    val warning: Color = Color(0xFFF59E0B),
    val info: Color = Color(0xFF4DA8DA),
    val onAccent: Color = Color.Black,
    val accent: Color = accentSecondary,
    val isLight: Boolean = false,
    val cardCornerRadius: Dp = 12.dp,
    val cardBorderWidth: Dp = 1.dp,
    val cardBackgroundColor: Color = surface,
    val fabContainerColor: Color = primary,
    val fabContentColor: Color = if (isLight) Color.White else background,
    val navContainerColor: Color = surface,
    val navSelectedIndicatorColor: Color = primary,
    val navSelectedContentColor: Color = if (isLight) Color.White else background,
    val navUnselectedContentColor: Color = textSecondary,
    val fabBadgeShape: String = "circle" // "circle", "magic_orb", "slime", "shield", "reticle"
)

data class CustomThemeData(
    val id: String = "custom_" + System.currentTimeMillis(),
    val name: String = "My Theme",
    val primaryHex: String = "#A7EF60",
    val backgroundHex: String = "#000000",
    val surfaceHex: String = "#121212",
    val surfaceElevatedHex: String = "#252525",
    val borderHex: String = "#2C2C2C",
    val accentSecondaryHex: String = "#C4FF8E",
    val textPrimaryHex: String = "#FFFFFF",
    val textSecondaryHex: String = "#B0B0B0",
    val scoreHex: String = "#FFD166",
    val isLight: Boolean = false,
    val backgroundUri: String? = null,
    val backgroundDimAlpha: Float = 0.60f,
    val createdAt: Long = System.currentTimeMillis()
)

fun parseThemeHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val clean = hex.trim()
        val formatted = when {
            clean.startsWith("#") && (clean.length == 7 || clean.length == 9) -> clean
            clean.length == 6 -> "#$clean"
            clean.length == 8 -> "#$clean"
            else -> null
        }
        if (formatted != null) {
            Color(android.graphics.Color.parseColor(formatted))
        } else fallback
    } catch (_: Exception) {
        fallback
    }
}

fun Color.toHexRgb(): String {
    val r = (red * 255).toInt().coerceIn(0, 255)
    val g = (green * 255).toInt().coerceIn(0, 255)
    val b = (blue * 255).toInt().coerceIn(0, 255)
    return String.format("#%02X%02X%02X", r, g, b)
}

fun CustomThemeData.toLXThemeColors(): LXThemeColors {
    val prim = parseThemeHexColor(primaryHex, Color(0xFFA7EF60))
    val bg = parseThemeHexColor(backgroundHex, Color(0xFF000000))
    val surf = parseThemeHexColor(surfaceHex, Color(0xFF121212))
    val surfElev = parseThemeHexColor(surfaceElevatedHex, Color(0xFF252525))
    val textP = parseThemeHexColor(textPrimaryHex, Color(0xFFFFFFFF))
    val textS = parseThemeHexColor(textSecondaryHex, Color(0xFFB0B0B0))
    val bord = parseThemeHexColor(borderHex, Color(0xFF2C2C2C))
    val accent = parseThemeHexColor(accentSecondaryHex, Color(0xFFC4FF8E))
    val score = parseThemeHexColor(scoreHex, Color(0xFFFFD166))

    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(prim.toArgb(), hsv)
    val primDarkHsv = floatArrayOf(hsv[0], (hsv[1] * 1.15f).coerceIn(0f, 1f), (hsv[2] * 0.75f).coerceIn(0f, 1f))
    val primLightHsv = floatArrayOf(hsv[0], (hsv[1] * 0.80f).coerceIn(0f, 1f), (hsv[2] * 1.25f).coerceIn(0f, 1f))
    val primDark = Color(android.graphics.Color.HSVToColor(primDarkHsv))
    val primLight = Color(android.graphics.Color.HSVToColor(primLightHsv))

    return LXThemeColors(
        primary = prim,
        primaryDark = primDark,
        primaryLight = primLight,
        background = bg,
        surface = surf,
        surfaceVariant = surfElev,
        surfaceElevated = surfElev,
        textPrimary = textP,
        textSecondary = textS,
        textDisabled = textS.copy(alpha = 0.5f),
        border = bord,
        progressTrack = surfElev,
        error = Color(0xFFFF5252),
        scoreGold = score,
        airingBlue = Color(0xFF4EA8DE),
        accentSecondary = accent,
        success = Color(0xFF22C55E),
        warning = if (isLight) Color(0xFFD97706) else Color(0xFFF59E0B),
        info = if (isLight) Color(0xFF0284C7) else Color(0xFF4DA8DA),
        onAccent = contrastTextOn(prim),
        accent = accent,
        isLight = isLight,
        cardCornerRadius = 12.dp,
        cardBorderWidth = 1.dp,
        cardBackgroundColor = surf,
        fabContainerColor = prim,
        fabContentColor = if (isLight) Color.White else bg,
        navContainerColor = surf,
        navSelectedIndicatorColor = prim,
        navSelectedContentColor = if (isLight) Color.White else bg,
        navUnselectedContentColor = textS,
        fabBadgeShape = "circle"
    )
}

fun CustomThemeData.toCardInsets(): ThemeCardInsets {
    val bord = parseThemeHexColor(borderHex, Color(0xFF2C2C2C))
    return DefaultCardInsets.copy(innerBorderColor = bord)
}

val DefaultDarkColors = LXThemeColors(
    primary = Color(0xFFA7EF60),
    primaryDark = Color(0xFF78C82B),
    primaryLight = Color(0xFFC4FF8E),
    background = Color(0xFF000000),
    surface = Color(0xFF121212),
    surfaceVariant = Color(0xFF1E1E1E),
    surfaceElevated = Color(0xFF252525),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB0B0B0),
    textDisabled = Color(0xFF6E6E6E),
    border = Color(0xFF2C2C2C),
    progressTrack = Color(0xFF262626),
    error = Color(0xFFFF5252),
    scoreGold = Color(0xFFFFD166),
    airingBlue = Color(0xFF4EA8DE),
    accentSecondary = Color(0xFFC4FF8E),
    success = Color(0xFFA7EF60),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF4DA8DA),
    onAccent = Color(0xFF000000),
    accent = Color(0xFFC4FF8E),
    isLight = false,
    fabBadgeShape = "circle"
)

val CleanLightColors = LXThemeColors(
    primary = Color(0xFF10B981),
    primaryDark = Color(0xFF059669),
    primaryLight = Color(0xFF34D399),
    background = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF1F5F9),
    surfaceElevated = Color(0xFFE2E8F0),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    textDisabled = Color(0xFF94A3B8),
    border = Color(0xFFCBD5E1),
    progressTrack = Color(0xFFE2E8F0),
    error = Color(0xFFEF4444),
    scoreGold = Color(0xFFD97706),
    airingBlue = Color(0xFF0284C7),
    accentSecondary = Color(0xFF3B82F6),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    info = Color(0xFF0284C7),
    onAccent = Color.White,
    accent = Color(0xFF3B82F6),
    isLight = true,
    cardCornerRadius = 12.dp,
    cardBorderWidth = 1.dp,
    fabBadgeShape = "circle"
)

val CrimsonDarkColors = LXThemeColors(
    primary = Color(0xFFEF4444),
    primaryDark = Color(0xFFB91C1C),
    primaryLight = Color(0xFFF87171),
    background = Color(0xFF0B0B0E),
    surface = Color(0xFF18181F),
    surfaceVariant = Color(0xFF24242F),
    surfaceElevated = Color(0xFF2F2E3E),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFD1A5A5),
    textDisabled = Color(0xFF755D5D),
    border = Color(0xFF3B282F),
    progressTrack = Color(0xFF2B1D21),
    error = Color(0xFFFF453A),
    scoreGold = Color(0xFFFBBF24),
    airingBlue = Color(0xFF60A5FA),
    accentSecondary = Color(0xFFF87171),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF60A5FA),
    onAccent = Color.White,
    accent = Color(0xFFF87171),
    isLight = false,
    cardCornerRadius = 12.dp,
    cardBorderWidth = 1.dp,
    fabBadgeShape = "circle"
)

val SlateBlueGreyColors = LXThemeColors(
    primary = Color(0xFF38BDF8),
    primaryDark = Color(0xFF0284C7),
    primaryLight = Color(0xFF7DD3FC),
    background = Color(0xFF0B111E),
    surface = Color(0xFF151E2E),
    surfaceVariant = Color(0xFF1E293B),
    surfaceElevated = Color(0xFF283548),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textDisabled = Color(0xFF64748B),
    border = Color(0xFF2E3C52),
    progressTrack = Color(0xFF1E293B),
    error = Color(0xFFF87171),
    scoreGold = Color(0xFFFBBF24),
    airingBlue = Color(0xFF38BDF8),
    accentSecondary = Color(0xFF818CF8),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF38BDF8),
    onAccent = Color(0xFF0B111E),
    accent = Color(0xFF818CF8),
    isLight = false,
    cardCornerRadius = 12.dp,
    cardBorderWidth = 1.dp,
    fabBadgeShape = "circle"
)

val BeyondThemeColors = LXThemeColors(
    primary = Color(0xFFE53E3E),
    primaryDark = Color(0xFF9B2C2C),
    primaryLight = Color(0xFFFC8181),
    background = Color(0xFF0D0E1A),
    surface = Color(0xFF181928),
    surfaceVariant = Color(0xFF232438),
    surfaceElevated = Color(0xFF2D2E45),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFC4B5FD),
    textDisabled = Color(0xFF716F88),
    border = Color(0xFF8C2828),
    progressTrack = Color(0xFF2D1B28),
    error = Color(0xFFFF5252),
    scoreGold = Color(0xFFF6E05E),
    airingBlue = Color(0xFF63B3ED),
    accentSecondary = Color(0xFFF6AD55),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF63B3ED),
    onAccent = Color.White,
    accent = Color(0xFFFC8181),
    isLight = false,
    cardCornerRadius = 10.dp,
    cardBorderWidth = 1.5.dp,
    fabContainerColor = Color(0xFFC53030),
    fabContentColor = Color.White,
    navContainerColor = Color(0xFF151624),
    navSelectedIndicatorColor = Color(0xFFC53030),
    navSelectedContentColor = Color.White,
    navUnselectedContentColor = Color(0xFFA78BFA),
    fabBadgeShape = "magic_orb"
)

val SlimeThemeColors = LXThemeColors(
    primary = Color(0xFF38BDF8),
    primaryDark = Color(0xFF0284C7),
    primaryLight = Color(0xFFBAE6FD),
    background = Color(0xFF073B5E),
    surface = Color(0xFF0A4D78),
    surfaceVariant = Color(0xFF0369A1),
    surfaceElevated = Color(0xFF0284C7),
    textPrimary = Color(0xFFF0F9FF),
    textSecondary = Color(0xFFBAE6FD),
    textDisabled = Color(0xFF7DD3FC),
    border = Color(0xFF38BDF8),
    progressTrack = Color(0xFF082F49),
    error = Color(0xFFEF4444),
    scoreGold = Color(0xFFFACC15),
    airingBlue = Color(0xFF38BDF8),
    accentSecondary = Color(0xFFFDE047),
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFACC15),
    info = Color(0xFF38BDF8),
    onAccent = Color(0xFF073B5E),
    accent = Color(0xFF38BDF8),
    isLight = false,
    cardCornerRadius = 16.dp,
    cardBorderWidth = 2.dp,
    fabContainerColor = Color(0xFF38BDF8),
    fabContentColor = Color(0xFF0369A1),
    navContainerColor = Color(0xFF0A4770),
    navSelectedIndicatorColor = Color(0xFF7DD3FC),
    navSelectedContentColor = Color(0xFF082F49),
    navUnselectedContentColor = Color(0xFFBAE6FD),
    fabBadgeShape = "slime"
)

val GateThemeColors = LXThemeColors(
    primary = Color(0xFFF59E0B),
    primaryDark = Color(0xFFB45309),
    primaryLight = Color(0xFFFBBF24),
    background = Color(0xFF141416),
    surface = Color(0xFF222227),
    surfaceVariant = Color(0xFF32323A),
    surfaceElevated = Color(0xFF42424E),
    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFFD4D4D8),
    textDisabled = Color(0xFF71717A),
    border = Color(0xFF92400E),
    progressTrack = Color(0xFF27272A),
    error = Color(0xFFEF4444),
    scoreGold = Color(0xFFF59E0B),
    airingBlue = Color(0xFF60A5FA),
    accentSecondary = Color(0xFFEF4444),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF60A5FA),
    onAccent = Color(0xFF141416),
    accent = Color(0xFFFBBF24),
    isLight = false,
    cardCornerRadius = 8.dp,
    cardBorderWidth = 1.5.dp,
    fabContainerColor = Color(0xFFB91C1C),
    fabContentColor = Color(0xFFFDE047),
    navContainerColor = Color(0xFF1D1D22),
    navSelectedIndicatorColor = Color(0xFFB45309),
    navSelectedContentColor = Color(0xFFFEF3C7),
    navUnselectedContentColor = Color(0xFFA1A1AA),
    fabBadgeShape = "shield"
)

val SkyThemeColors = LXThemeColors(
    primary = Color(0xFF06B6D4),
    primaryDark = Color(0xFF0891B2),
    primaryLight = Color(0xFF22D3EE),
    background = Color(0xFF0B132B),
    surface = Color(0xFF14203D),
    surfaceVariant = Color(0xFF1E3158),
    surfaceElevated = Color(0xFF2A4172),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    textDisabled = Color(0xFF64748B),
    border = Color(0xFF0891B2),
    progressTrack = Color(0xFF1A2844),
    error = Color(0xFFF43F5E),
    scoreGold = Color(0xFFFB923C),
    airingBlue = Color(0xFF06B6D4),
    accentSecondary = Color(0xFFFB923C),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF06B6D4),
    onAccent = Color(0xFF0B132B),
    accent = Color(0xFF38BDF8),
    isLight = false,
    cardCornerRadius = 12.dp,
    cardBorderWidth = 1.5.dp,
    fabContainerColor = Color(0xFF0891B2),
    fabContentColor = Color.White,
    navContainerColor = Color(0xFF131D38),
    navSelectedIndicatorColor = Color(0xFF06B6D4),
    navSelectedContentColor = Color(0xFF0B132B),
    navUnselectedContentColor = Color(0xFF94A3B8),
    fabBadgeShape = "reticle"
)

val LocalLXColors = staticCompositionLocalOf { DefaultDarkColors }

/** Returns a legible foreground color (dark or white) for drawing text/icons on [backgroundColor]. */
fun contrastTextOn(backgroundColor: Color): Color {
    val luminance = (0.2126f * backgroundColor.red) +
        (0.7152f * backgroundColor.green) +
        (0.0722f * backgroundColor.blue)
    return if (luminance > 0.45f) Color(0xFF111827) else Color.White
}

/** Resolves the semantic color for a [MediaStatus] against this theme palette. */
fun LXThemeColors.statusColor(status: MediaStatus): Color = when (status) {
    MediaStatus.WATCHING -> primary
    MediaStatus.COMPLETED -> success
    MediaStatus.ON_HOLD -> warning
    MediaStatus.DROPPED -> error
    MediaStatus.PLAN_TO_WATCH -> textSecondary
}

/** Resolves the semantic color for a [MediaStatus] using the active theme colors. */
fun statusColor(status: MediaStatus): Color = ThemeManager.currentColors.statusColor(status)

data class ThemeCardInsets(
    val outerToInnerStart: Dp,
    val outerToInnerEnd: Dp,
    val outerToInnerTop: Dp,
    val outerToInnerBottom: Dp,
    val innerCornerRadius: Dp,
    val innerBorderColor: Color,
    val innerBorderWidth: Dp,
    val innerSurfaceAlpha: Float,
    val thumbnailWidth: Dp = 60.dp,
    val thumbnailHeight: Dp = 86.dp,
    val showThumbnailBorderSprite: Boolean = false,
    val thumbnailBorderRes: Int? = null,
    val thumbnailBorderColor: Color = Color.Transparent,
    val thumbnailBorderWidth: Dp = 0.dp
)

val DefaultCardInsets = ThemeCardInsets(
    outerToInnerStart = 0.dp,
    outerToInnerEnd = 0.dp,
    outerToInnerTop = 0.dp,
    outerToInnerBottom = 0.dp,
    innerCornerRadius = 12.dp,
    innerBorderColor = Color(0xFF2C2C2C),
    innerBorderWidth = 1.dp,
    innerSurfaceAlpha = 1.0f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp
)

val CleanLightCardInsets = ThemeCardInsets(
    outerToInnerStart = 0.dp,
    outerToInnerEnd = 0.dp,
    outerToInnerTop = 0.dp,
    outerToInnerBottom = 0.dp,
    innerCornerRadius = 12.dp,
    innerBorderColor = Color(0xFFCBD5E1),
    innerBorderWidth = 1.dp,
    innerSurfaceAlpha = 1.0f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp
)

val CrimsonDarkCardInsets = ThemeCardInsets(
    outerToInnerStart = 0.dp,
    outerToInnerEnd = 0.dp,
    outerToInnerTop = 0.dp,
    outerToInnerBottom = 0.dp,
    innerCornerRadius = 12.dp,
    innerBorderColor = Color(0xFF3B282F),
    innerBorderWidth = 1.dp,
    innerSurfaceAlpha = 1.0f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp
)

val SlateBlueGreyCardInsets = ThemeCardInsets(
    outerToInnerStart = 0.dp,
    outerToInnerEnd = 0.dp,
    outerToInnerTop = 0.dp,
    outerToInnerBottom = 0.dp,
    innerCornerRadius = 12.dp,
    innerBorderColor = Color(0xFF2E3C52),
    innerBorderWidth = 1.dp,
    innerSurfaceAlpha = 1.0f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp
)

val BeyondCardInsets = ThemeCardInsets(
    outerToInnerStart = 14.dp,
    outerToInnerEnd = 14.dp,
    outerToInnerTop = 10.dp,
    outerToInnerBottom = 10.dp,
    innerCornerRadius = 10.dp,
    innerBorderColor = Color(0xFF8C2828),
    innerBorderWidth = 0.5.dp,
    innerSurfaceAlpha = 0.88f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp,
    showThumbnailBorderSprite = true,
    thumbnailBorderRes = R.drawable.theme_beyond_thumbnail_border
)

val SlimeCardInsets = ThemeCardInsets(
    outerToInnerStart = 14.dp,
    outerToInnerEnd = 14.dp,
    outerToInnerTop = 8.dp,
    outerToInnerBottom = 14.dp,
    innerCornerRadius = 12.dp,
    innerBorderColor = Color(0xFF38BDF8).copy(alpha = 0.5f),
    innerBorderWidth = 1.dp,
    innerSurfaceAlpha = 0.85f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp,
    showThumbnailBorderSprite = true,
    thumbnailBorderRes = R.drawable.theme_slime_thumbnail_border
)

val GateCardInsets = ThemeCardInsets(
    outerToInnerStart = 12.dp,
    outerToInnerEnd = 12.dp,
    outerToInnerTop = 8.dp,
    outerToInnerBottom = 8.dp,
    innerCornerRadius = 6.dp,
    innerBorderColor = Color.Transparent,
    innerBorderWidth = 0.dp,
    innerSurfaceAlpha = 0.90f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp,
    showThumbnailBorderSprite = false,
    thumbnailBorderColor = Color(0xFFF59E0B),
    thumbnailBorderWidth = 1.dp
)

val SkyCardInsets = ThemeCardInsets(
    outerToInnerStart = 16.dp,
    outerToInnerEnd = 16.dp,
    outerToInnerTop = 10.dp,
    outerToInnerBottom = 10.dp,
    innerCornerRadius = 10.dp,
    innerBorderColor = Color(0xFF06B6D4).copy(alpha = 0.6f),
    innerBorderWidth = 0.5.dp,
    innerSurfaceAlpha = 0.82f,
    thumbnailWidth = 60.dp,
    thumbnailHeight = 86.dp,
    showThumbnailBorderSprite = false,
    thumbnailBorderColor = Color(0xFF06B6D4),
    thumbnailBorderWidth = 0.5.dp
)

object ThemeManager {
    private const val PREFS_NAME = "lx_theme_preferences"
    private const val KEY_THEME_ID = "active_theme_id"
    private const val KEY_CUSTOM_BG_URI = "custom_bg_uri"
    private const val KEY_CUSTOM_BG_DIM = "custom_bg_dim"
    private const val KEY_CUSTOM_THEMES_JSON = "custom_themes_list_v1"

    var currentProfileId by mutableStateOf(1L)
        private set

    var currentThemeId by mutableStateOf(ThemePreset.DEFAULT_DARK.id)
        private set

    var currentPreset by mutableStateOf(ThemePreset.DEFAULT_DARK)
        private set

    var currentColors by mutableStateOf(DefaultDarkColors)
        private set

    var customThemes by mutableStateOf<List<CustomThemeData>>(emptyList())
        private set

    var currentCustomTheme by mutableStateOf<CustomThemeData?>(null)
        private set

    var customBackgroundUri by mutableStateOf<String?>(null)
        private set

    var backgroundDimAlpha by mutableFloatStateOf(0.60f)
        private set

    var isInitialized by mutableStateOf(false)
        private set

    fun init(context: Context, profileId: Long? = null) {
        val targetProfileId = profileId ?: run {
            val mainPrefs = context.getSharedPreferences("com.lx.tracklist_preferences", Context.MODE_PRIVATE)
            mainPrefs.getLong("active_user_id", 1L)
        }
        loadForProfile(targetProfileId, context)
        isInitialized = true
    }

    /**
     * Loads theme settings specifically for the given profile.
     * Prevents any cross bleed between user profiles.
     */
    fun loadForProfile(profileId: Long, context: Context) {
        currentProfileId = profileId
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadCustomThemes(context)

        val profileThemeKey = "theme_id_$profileId"
        val profileBgKey = "custom_bg_uri_$profileId"
        val profileDimKey = "custom_bg_dim_$profileId"

        // Read profile-specific setting, falling back to legacy global only if this profile was the only one
        val savedThemeId = prefs.getString(profileThemeKey, null)
            ?: (if (profileId == 1L) prefs.getString(KEY_THEME_ID, ThemePreset.DEFAULT_DARK.id) else null)
            ?: ThemePreset.DEFAULT_DARK.id

        val savedBgUri = prefs.getString(profileBgKey, null)
            ?: (if (profileId == 1L) prefs.getString(KEY_CUSTOM_BG_URI, null) else null)

        val savedDim = if (prefs.contains(profileDimKey)) {
            prefs.getFloat(profileDimKey, 0.60f)
        } else if (profileId == 1L && prefs.contains(KEY_CUSTOM_BG_DIM)) {
            prefs.getFloat(KEY_CUSTOM_BG_DIM, 0.60f)
        } else {
            0.60f
        }

        customBackgroundUri = savedBgUri
        backgroundDimAlpha = savedDim.coerceIn(0.10f, 0.90f)
        applyThemeInternal(savedThemeId)
    }

    fun setTheme(themeId: String, context: Context, profileId: Long = currentProfileId) {
        currentProfileId = profileId
        applyThemeInternal(themeId)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("theme_id_$profileId", themeId)
            .apply()
    }

    fun setCustomBackground(uriString: String?, context: Context, profileId: Long = currentProfileId) {
        currentProfileId = profileId
        customBackgroundUri = uriString
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (uriString == null) {
            editor.remove("custom_bg_uri_$profileId")
        } else {
            editor.putString("custom_bg_uri_$profileId", uriString)
        }
        editor.apply()
    }

    fun setBackgroundDim(dimAlpha: Float, context: Context, profileId: Long = currentProfileId) {
        currentProfileId = profileId
        val clamped = dimAlpha.coerceIn(0.10f, 0.90f)
        backgroundDimAlpha = clamped
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putFloat("custom_bg_dim_$profileId", clamped)
            .apply()
    }

    fun resetTheme(context: Context, profileId: Long = currentProfileId) {
        setTheme(ThemePreset.DEFAULT_DARK.id, context, profileId)
        setCustomBackground(null, context, profileId)
        setBackgroundDim(0.60f, context, profileId)
    }

    fun deleteForProfile(profileId: Long, context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("theme_id_$profileId")
            .remove("custom_bg_uri_$profileId")
            .remove("custom_bg_dim_$profileId")
            .apply()
    }

    fun loadCustomThemes(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_CUSTOM_THEMES_JSON, null)
        if (!json.isNullOrBlank()) {
            try {
                val listType = object : TypeToken<List<CustomThemeData>>() {}.type
                val parsed: List<CustomThemeData>? = Gson().fromJson(json, listType)
                customThemes = parsed ?: emptyList()
            } catch (_: Exception) {
                customThemes = emptyList()
            }
        } else {
            customThemes = emptyList()
        }
    }

    fun saveCustomTheme(theme: CustomThemeData, context: Context, autoApplyForProfileId: Long? = null) {
        val existingIndex = customThemes.indexOfFirst { it.id == theme.id }
        val updatedList = if (existingIndex >= 0) {
            customThemes.toMutableList().apply { set(existingIndex, theme) }
        } else {
            customThemes + theme
        }
        customThemes = updatedList

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_THEMES_JSON, Gson().toJson(updatedList)).apply()

        if (currentThemeId == theme.id) {
            applyThemeInternal(theme.id)
        } else if (autoApplyForProfileId != null) {
            setTheme(theme.id, context, autoApplyForProfileId)
        }
    }

    fun deleteCustomTheme(themeId: String, context: Context, profileId: Long = currentProfileId) {
        val updatedList = customThemes.filterNot { it.id == themeId }
        customThemes = updatedList

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_THEMES_JSON, Gson().toJson(updatedList)).apply()

        if (currentThemeId == themeId) {
            setTheme(ThemePreset.DEFAULT_DARK.id, context, profileId)
        }
    }

    private fun applyThemeInternal(themeId: String) {
        if (themeId.startsWith("custom_")) {
            val custom = customThemes.find { it.id == themeId }
            if (custom != null) {
                currentThemeId = custom.id
                currentCustomTheme = custom
                currentPreset = ThemePreset.DEFAULT_DARK
                currentColors = custom.toLXThemeColors()
                return
            }
        }

        currentCustomTheme = null
        val preset = ThemePreset.entries.find { it.id == themeId } ?: ThemePreset.DEFAULT_DARK
        currentThemeId = preset.id
        currentPreset = preset

        currentColors = when (preset) {
            ThemePreset.DEFAULT_DARK -> DefaultDarkColors
            ThemePreset.LIGHT -> CleanLightColors
            ThemePreset.DARK_RED -> CrimsonDarkColors
            ThemePreset.DARK_BLUE_GREY -> SlateBlueGreyColors
            ThemePreset.BEYOND -> BeyondThemeColors
            ThemePreset.SLIME -> SlimeThemeColors
            ThemePreset.GATE -> GateThemeColors
            ThemePreset.SKY -> SkyThemeColors
        }
    }

    /**
     * Resolves the effective background image to render.
     * Custom user background takes priority; otherwise falls back to custom theme's wallpaper or preset's background asset if any.
     */
    val effectiveBackgroundImage: String?
        get() = customBackgroundUri ?: currentCustomTheme?.backgroundUri ?: currentPreset.backgroundAssetPath

    /**
     * Resolves the effective dimming level.
     * Standalone custom wallpaper dim takes priority; otherwise custom theme's dim; otherwise preset dim.
     */
    val effectiveBackgroundDimAlpha: Float
        get() = if (customBackgroundUri != null) backgroundDimAlpha
                else (currentCustomTheme?.backgroundDimAlpha ?: backgroundDimAlpha)

    /**
     * Display name for active theme (preset or custom).
     */
    val activeThemeDisplayName: String
        get() = currentCustomTheme?.name ?: currentPreset.displayName

    /**
     * Description for active theme.
     */
    val activeThemeDescription: String
        get() = currentCustomTheme?.let {
            if (it.backgroundUri != null) "Custom user defined theme with custom wallpaper."
            else "Custom user defined color scheme."
        } ?: currentPreset.description

    /**
     * Whether the active theme preset is the Advanced "Beyond" theme.
     */
    val isBeyondTheme: Boolean
        get() = currentCustomTheme == null && currentThemeId == ThemePreset.BEYOND.id

    /**
     * Whether the active theme preset is the Advanced "Slime" theme.
     */
    val isSlimeTheme: Boolean
        get() = currentCustomTheme == null && currentThemeId == ThemePreset.SLIME.id

    /**
     * Whether the active theme preset is the Advanced "Gate" theme.
     */
    val isGateTheme: Boolean
        get() = currentCustomTheme == null && currentThemeId == ThemePreset.GATE.id

    /**
     * Whether the active theme preset is the Advanced "Sky" theme.
     */
    val isSkyTheme: Boolean
        get() = currentCustomTheme == null && currentThemeId == ThemePreset.SKY.id

    /**
     * Whether the active theme preset is any of the Advanced themes.
     */
    val isAdvancedTheme: Boolean
        get() = isBeyondTheme || isSlimeTheme || isGateTheme || isSkyTheme

    /**
     * Resolves the card insets and layout metrics for the active theme preset.
     */
    val currentCardInsets: ThemeCardInsets
        get() = when {
            currentCustomTheme != null -> currentCustomTheme!!.toCardInsets()
            currentPreset == ThemePreset.DEFAULT_DARK -> DefaultCardInsets
            currentPreset == ThemePreset.LIGHT -> CleanLightCardInsets
            currentPreset == ThemePreset.DARK_RED -> CrimsonDarkCardInsets
            currentPreset == ThemePreset.DARK_BLUE_GREY -> SlateBlueGreyCardInsets
            currentPreset == ThemePreset.BEYOND -> BeyondCardInsets
            currentPreset == ThemePreset.SLIME -> SlimeCardInsets
            currentPreset == ThemePreset.GATE -> GateCardInsets
            currentPreset == ThemePreset.SKY -> SkyCardInsets
            else -> DefaultCardInsets
        }
}

/** Card shape of the active theme preset (SIZ-09): Beyond 10dp, Slime 16dp, Gate 8dp, default 12dp. */
@Composable
@ReadOnlyComposable
fun lxCardShape(): RoundedCornerShape = RoundedCornerShape(LocalLXColors.current.cardCornerRadius)

/** Card border width of the active theme preset (SIZ-09). */
@Composable
@ReadOnlyComposable
fun lxCardBorderWidth(): Dp = LocalLXColors.current.cardBorderWidth
