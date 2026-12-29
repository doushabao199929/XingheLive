package com.xinghe.livetv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ───────────── 可切换主题调色板 ─────────────

/** 主题专属的背景装饰图案类型。 */
enum class ThemePattern { NONE, SAKURA, LAVENDER, STARRY, MINT, PEACH }

/**
 * 一套完整的主题配色。应用内所有品牌色（背景、卡片、文字、强调色、渐变）都从这里读取，
 * 切换主题时通过 [LocalXinghePalette] 一次性刷新整个界面。
 */
@Immutable
data class XinghePalette(
    val id: String,
    val displayName: String,
    val tagline: String,
    // 背景
    val ink: Color,
    val inkDeep: Color,
    /** 竖屏主页顶部用的渐变起始色（比 [ink] 稍亮）。 */
    val inkTop: Color,
    // 卡片 / 分隔
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val stroke: Color,
    // 文字
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    // 品牌强调色
    val accentBlue: Color,
    val accentCyan: Color,
    val liveRed: Color,
    val gold: Color,
    val onAccent: Color,
    /** 是否为浅色主题（用于决定系统状态栏 / 导航栏图标用深色还是浅色）。 */
    val isLight: Boolean = false,
    /** 背景装饰图案：樱花粉（猫爪/草莓）、薰衣草紫（花穗/蝴蝶/星光）、星河蓝（云朵/星星）、薄荷糖（糖果/叶子/气泡）、蜜桃橙（桃子/橙片/桃花）。 */
    val pattern: ThemePattern = ThemePattern.NONE,
)

/**
 * 星河蓝（v1.8.0 重新设计为浅色可爱主题）：晴空白蓝 + 星星与云朵。
 * 与樱花粉 / 薰衣草紫同风格：浅色渐变背景、深色文字、柔和渐变按钮、满屏手绘图案。
 */
val SkyPalette = XinghePalette(
    id = "sky",
    displayName = "星河蓝",
    tagline = "晴空浅蓝 · 星星与云朵",
    ink = Color(0xFFF4F8FF),
    inkDeep = Color(0xFFE7F0FF),
    inkTop = Color(0xFFD7E6FF),
    surface1 = Color(0xFFFAFCFF),
    surface2 = Color(0xFFEEF4FF),
    surface3 = Color(0xFFD9E7FF),
    stroke = Color(0xFFB3CCF5),
    textPrimary = Color(0xFF1F2C4F),
    textSecondary = Color(0xFF4A5F8C),
    textTertiary = Color(0xFF7086AE),
    accentBlue = Color(0xFF4C8DF6),
    accentCyan = Color(0xFF1E9FD8),
    liveRed = Color(0xFFE5486A),
    gold = Color(0xFFC28A1A),
    onAccent = Color(0xFFFFFFFF),
    isLight = true,
    pattern = ThemePattern.STARRY,
)

/**
 * 樱花粉：淡粉奶油浅色主题。
 * 页面底色是柔和的樱花淡粉，文字用深梅色保证可读性；强调色为草莓玫瑰渐变，
 * 背景会由 [ThemePatternLayer] 铺上猫爪与草莓小图案（见 ThemePattern.kt）。
 */
val SakuraPalette = XinghePalette(
    id = "sakura",
    displayName = "樱花粉",
    tagline = "淡粉奶油 · 猫爪草莓",
    ink = Color(0xFFFFF4F8),
    inkDeep = Color(0xFFFFE9F1),
    inkTop = Color(0xFFFFE1ED),
    surface1 = Color(0xFFFFFBFD),
    surface2 = Color(0xFFFFF0F6),
    surface3 = Color(0xFFFFE0EC),
    stroke = Color(0xFFF6C2D6),
    textPrimary = Color(0xFF42202F),
    textSecondary = Color(0xFF7E4A60),
    textTertiary = Color(0xFF8F5F77),
    accentBlue = Color(0xFFE4498A),
    accentCyan = Color(0xFFC42A63),
    liveRed = Color(0xFFD93B44),
    gold = Color(0xFFC98A1E),
    onAccent = Color(0xFFFFFFFF),
    isLight = true,
    pattern = ThemePattern.SAKURA,
)

/**
 * 薄荷糖（v1.8.0 重新设计为浅色可爱主题）：薄荷奶绿 + 糖果、叶子与小气泡。
 */
val MintPalette = XinghePalette(
    id = "mint",
    displayName = "薄荷糖",
    tagline = "薄荷奶糖 · 糖果与青柠",
    ink = Color(0xFFF2FBF6),
    inkDeep = Color(0xFFE3F7EE),
    inkTop = Color(0xFFD2F2E3),
    surface1 = Color(0xFFFAFFFC),
    surface2 = Color(0xFFE9F9F1),
    surface3 = Color(0xFFD1F1E2),
    stroke = Color(0xFFA4DCC4),
    textPrimary = Color(0xFF163D30),
    textSecondary = Color(0xFF3E6E5C),
    textTertiary = Color(0xFF679585),
    accentBlue = Color(0xFF1FAE8A),
    accentCyan = Color(0xFF0E9E8E),
    liveRed = Color(0xFFE5486A),
    gold = Color(0xFFB88A1F),
    onAccent = Color(0xFFFFFFFF),
    isLight = true,
    pattern = ThemePattern.MINT,
)

/** 薰衣草紫：淡紫花田、蝴蝶与星光（v1.5.0 重新设计为浅色可爱主题，与樱花粉同样带满屏图案）。 */
val VioletPalette = XinghePalette(
    id = "violet",
    displayName = "薰衣草紫",
    tagline = "淡紫花田 · 蝴蝶与星光",
    ink = Color(0xFFF7F2FF),
    inkDeep = Color(0xFFEEE4FF),
    inkTop = Color(0xFFE4D5FF),
    surface1 = Color(0xFFFCFAFF),
    surface2 = Color(0xFFF3ECFF),
    surface3 = Color(0xFFE6D8FF),
    stroke = Color(0xFFC9B3F1),
    textPrimary = Color(0xFF342152),
    textSecondary = Color(0xFF6A5394),
    textTertiary = Color(0xFF8D77B5),
    accentBlue = Color(0xFF7C4DDB),
    accentCyan = Color(0xFF9B5CF6),
    liveRed = Color(0xFFE5487A),
    gold = Color(0xFFB98A1F),
    onAccent = Color(0xFFFFFFFF),
    isLight = true,
    pattern = ThemePattern.LAVENDER,
)

/**
 * 蜜桃橙（v1.8.0 重新设计为浅色可爱主题）：蜜桃奶油 + 水蜜桃、橙子片与桃花。
 */
val PeachPalette = XinghePalette(
    id = "peach",
    displayName = "蜜桃橙",
    tagline = "蜜桃奶油 · 桃子与暖阳",
    ink = Color(0xFFFFF7F1),
    inkDeep = Color(0xFFFFEBDD),
    inkTop = Color(0xFFFFDDC9),
    surface1 = Color(0xFFFFFCF9),
    surface2 = Color(0xFFFFF1E8),
    surface3 = Color(0xFFFFE0CC),
    stroke = Color(0xFFF6BC9E),
    textPrimary = Color(0xFF5A2D1A),
    textSecondary = Color(0xFF8A5238),
    textTertiary = Color(0xFFB07A5E),
    accentBlue = Color(0xFFF4773A),
    accentCyan = Color(0xFFE9536F),
    liveRed = Color(0xFFD9414E),
    gold = Color(0xFFC2881A),
    onAccent = Color(0xFFFFFFFF),
    isLight = true,
    pattern = ThemePattern.PEACH,
)

/** 全部可切换主题，顺序即弹窗里的展示顺序。 */
object XingheThemes {
    val all: List<XinghePalette> = listOf(
        SkyPalette, SakuraPalette, MintPalette, VioletPalette, PeachPalette,
    )
    val default: XinghePalette get() = SkyPalette

    /** 按 id 查找主题；未知 id（如旧版本存档）回退到默认星河蓝。 */
    fun byId(id: String?): XinghePalette = all.firstOrNull { it.id == id } ?: default
}

/** 当前生效的主题调色板。 */
val LocalXinghePalette = staticCompositionLocalOf { SkyPalette }

// ───────────── 兼容旧名字的动态颜色属性 ─────────────
// 界面代码里原本直接引用 `Ink` / `AccentCyan` 等顶层颜色常量；改成可组合 getter 后
// 名字不变，但取到的是当前主题的颜色，切换主题即可实时刷新。

val Ink: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.ink

val InkDeep: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.inkDeep

val InkTop: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.inkTop

val Surface1: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.surface1

val Surface2: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.surface2

val Surface3: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.surface3

val Stroke: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.stroke

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.textPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.textSecondary

val TextTertiary: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.textTertiary

val AccentBlue: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.accentBlue

val AccentCyan: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.accentCyan

val LiveRed: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.liveRed

val Gold: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.gold

val OnAccent: Color
    @Composable @ReadOnlyComposable get() = LocalXinghePalette.current.onAccent

/** 品牌渐变：随主题变化（默认蓝 → 青）。 */
val AccentGradient: Brush
    @Composable @ReadOnlyComposable
    get() = LocalXinghePalette.current.let { Brush.linearGradient(listOf(it.accentBlue, it.accentCyan)) }

private fun XinghePalette.toColorScheme() = darkColorScheme(
    primary = accentCyan,
    onPrimary = onAccent,
    primaryContainer = accentBlue,
    onPrimaryContainer = Color.White,
    secondary = accentBlue,
    onSecondary = onAccent,
    secondaryContainer = surface3,
    onSecondaryContainer = textPrimary,
    tertiary = gold,
    onTertiary = onAccent,
    background = ink,
    onBackground = textPrimary,
    surface = surface1,
    onSurface = textPrimary,
    surfaceVariant = surface2,
    onSurfaceVariant = textSecondary,
    surfaceContainer = surface1,
    surfaceContainerHigh = surface2,
    surfaceContainerHighest = surface3,
    surfaceContainerLow = ink,
    surfaceContainerLowest = inkDeep,
    outline = stroke,
    outlineVariant = stroke,
    error = liveRed,
    onError = Color.White,
)

private val XingheTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 13.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun XingheTheme(
    themeId: String = XingheThemes.default.id,
    content: @Composable () -> Unit,
) {
    val palette = remember(themeId) { XingheThemes.byId(themeId) }
    CompositionLocalProvider(LocalXinghePalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = XingheTypography,
            content = content,
        )
    }
}
