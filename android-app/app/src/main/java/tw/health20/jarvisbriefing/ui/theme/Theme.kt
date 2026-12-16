package tw.health20.jarvisbriefing.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 四種護眼介面配色模式（高對比立體化色票）：
 * - DARK：深色模式
 * - LIGHT：白天明亮
 * - WARM_PAPER：暖紙護眼風（燕麥羊皮紙）
 * - SOFT_SAGE：靜謐鼠尾草綠（莫蘭迪霧綠）
 */
enum class AppThemeMode(
    val key: String,
    val label: String,
    val shortLabel: String,
    val previewColorHex: Long
) {
    DARK("dark", "🌙 深色模式", "🌙 深色", 0xFF22D3EE),
    LIGHT("light", "☀️ 白天明亮", "☀️ 明亮", 0xFF0369A1),
    WARM_PAPER("warm_paper", "📜 暖紙護眼風", "📜 暖紙", 0xFFB8583B),
    SOFT_SAGE("soft_sage", "🌿 鼠尾草綠", "🌿 霧綠", 0xFF386B49);

    fun next(): AppThemeMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

/**
 * 介面統一色票結構（含 3D 立體卡片漸層、按鈕漸層、底座陰影與高光線）
 */
data class AppPalette(
    val isLight: Boolean,
    val bg: Color,
    val card: Color,
    val cardGradientEnd: Color,
    val cardSaved: Color,
    val cardSavedGradientEnd: Color,
    val surfaceSoft: Color,
    val border: Color,
    val borderHighlight: Color,
    val borderSaved: Color,
    val shadowColor: Color,
    val primary: Color,
    val primaryGradientStart: Color,
    val primaryGradientEnd: Color,
    val primaryEdge: Color,
    val primaryDim: Color,
    val onPrimary: Color,
    val secondaryBtnStart: Color,
    val secondaryBtnEnd: Color,
    val secondaryBtnEdge: Color,
    val greenButtonStart: Color,
    val greenButtonEnd: Color,
    val greenButtonEdge: Color,
    val dangerBtnStart: Color,
    val dangerBtnEnd: Color,
    val dangerBtnEdge: Color,
    val navBarBg: Color,
    val navBarTopBorder: Color,
    val text: Color,
    val textMuted: Color,
    val enSubtitle: Color,
    val amber: Color,
    val green: Color,
    val greenButtonBg: Color,
    val orange: Color,
    val red: Color
)

val DarkPalette = AppPalette(
    isLight = false,
    bg = Color(0xFF050A14),
    card = Color(0xFF142136),
    cardGradientEnd = Color(0xFF0D1626),
    cardSaved = Color(0xFF102E32),
    cardSavedGradientEnd = Color(0xFF0A2024),
    surfaceSoft = Color(0xFF1B2B44),
    border = Color(0xFF334B6E),
    borderHighlight = Color(0xFF5679A8),
    borderSaved = Color(0xFF2DD4BF),
    shadowColor = Color(0xFF020408),
    primary = Color(0xFF22D3EE),
    primaryGradientStart = Color(0xFF0EA5E9),
    primaryGradientEnd = Color(0xFF0369A1),
    primaryEdge = Color(0xFF07466B),
    primaryDim = Color(0xFF0E3E56),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFF263B59),
    secondaryBtnEnd = Color(0xFF16243A),
    secondaryBtnEdge = Color(0xFF0A1220),
    greenButtonStart = Color(0xFF22C55E),
    greenButtonEnd = Color(0xFF15803D),
    greenButtonEdge = Color(0xFF0D5226),
    dangerBtnStart = Color(0xFFEF4444),
    dangerBtnEnd = Color(0xFFB91C1C),
    dangerBtnEdge = Color(0xFF7F1D1D),
    navBarBg = Color(0xFF09111F),
    navBarTopBorder = Color(0xFF2D4466),
    text = Color(0xFFF8FAFC),
    textMuted = Color(0xFFCBD5E1),
    enSubtitle = Color(0xFF7DD3FC),
    amber = Color(0xFFFCD34D),
    green = Color(0xFF4ADE80),
    greenButtonBg = Color(0xFF16A34A),
    orange = Color(0xFFFB923C),
    red = Color(0xFFF87171)
)

val LightPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFE6EDF5),
    card = Color(0xFFFFFFFF),
    cardGradientEnd = Color(0xFFF5F8FC),
    cardSaved = Color(0xFFF0FDF4),
    cardSavedGradientEnd = Color(0xFFDCFCE7),
    surfaceSoft = Color(0xFFEEF4FA),
    border = Color(0xFFB8C7D9),
    borderHighlight = Color(0xFFFFFFFF),
    borderSaved = Color(0xFF15803D),
    shadowColor = Color(0xFF1E3A5F),
    primary = Color(0xFF0369A1),
    primaryGradientStart = Color(0xFF0EA5E9),
    primaryGradientEnd = Color(0xFF0369A1),
    primaryEdge = Color(0xFF07466B),
    primaryDim = Color(0xFFD6EEFC),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFFFFFFFF),
    secondaryBtnEnd = Color(0xFFE3EDF7),
    secondaryBtnEdge = Color(0xFFACC0D6),
    greenButtonStart = Color(0xFF22C55E),
    greenButtonEnd = Color(0xFF15803D),
    greenButtonEdge = Color(0xFF0F5C2B),
    dangerBtnStart = Color(0xFFEF4444),
    dangerBtnEnd = Color(0xFFB91C1C),
    dangerBtnEdge = Color(0xFF7F1D1D),
    navBarBg = Color(0xFFF1F5FA),
    navBarTopBorder = Color(0xFFB8C7D9),
    text = Color(0xFF0B1324),
    textMuted = Color(0xFF334155),
    enSubtitle = Color(0xFF1D4ED8),
    amber = Color(0xFFB45309),
    green = Color(0xFF15803D),
    greenButtonBg = Color(0xFF15803D),
    orange = Color(0xFFC2410C),
    red = Color(0xFFB91C1C)
)

// A. 暖紙護眼風（Warm Paper / 燕麥羊皮紙）
val WarmPaperPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFECE4D5),
    card = Color(0xFFFAF6EE),
    cardGradientEnd = Color(0xFFF1E9DA),
    cardSaved = Color(0xFFEBF3E2),
    cardSavedGradientEnd = Color(0xFFDCE9CF),
    surfaceSoft = Color(0xFFE8DFCE),
    border = Color(0xFFC5B69F),
    borderHighlight = Color(0xFFFFFDF9),
    borderSaved = Color(0xFF436939),
    shadowColor = Color(0xFF4A3828),
    primary = Color(0xFFB8583B),
    primaryGradientStart = Color(0xFFD97859),
    primaryGradientEnd = Color(0xFFA84A2F),
    primaryEdge = Color(0xFF7B331E),
    primaryDim = Color(0xFFF5DDD3),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFFFDFBF6),
    secondaryBtnEnd = Color(0xFFE6DAC7),
    secondaryBtnEdge = Color(0xFFB8A589),
    greenButtonStart = Color(0xFF5A8F4D),
    greenButtonEnd = Color(0xFF3C6A32),
    greenButtonEdge = Color(0xFF284920),
    dangerBtnStart = Color(0xFFD94A3D),
    dangerBtnEnd = Color(0xFFA62B20),
    dangerBtnEdge = Color(0xFF731C14),
    navBarBg = Color(0xFFF3ECE0),
    navBarTopBorder = Color(0xFFC5B69F),
    text = Color(0xFF2A231D),
    textMuted = Color(0xFF574B40),
    enSubtitle = Color(0xFF8C3F27),
    amber = Color(0xFFA14B08),
    green = Color(0xFF3B6B31),
    greenButtonBg = Color(0xFF45763A),
    orange = Color(0xFFB8583B),
    red = Color(0xFFAE1E1E)
)

// B. 靜謐鼠尾草綠（Soft Sage / 莫蘭迪霧綠）
val SoftSagePalette = AppPalette(
    isLight = true,
    bg = Color(0xFFE3ECE3),
    card = Color(0xFFF6FAF5),
    cardGradientEnd = Color(0xFFE8F0E7),
    cardSaved = Color(0xFFDFEFE2),
    cardSavedGradientEnd = Color(0xFFCCE4D2),
    surfaceSoft = Color(0xFFDCE7DC),
    border = Color(0xFFA8BEA9),
    borderHighlight = Color(0xFFFCFEFB),
    borderSaved = Color(0xFF2E6B43),
    shadowColor = Color(0xFF1D3526),
    primary = Color(0xFF386B49),
    primaryGradientStart = Color(0xFF559168),
    primaryGradientEnd = Color(0xFF316141),
    primaryEdge = Color(0xFF1E422A),
    primaryDim = Color(0xFFCFE4D5),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFFFAFDFA),
    secondaryBtnEnd = Color(0xFFDCE7DC),
    secondaryBtnEdge = Color(0xFF9EB5A0),
    greenButtonStart = Color(0xFF458C5B),
    greenButtonEnd = Color(0xFF2A623C),
    greenButtonEdge = Color(0xFF1A4227),
    dangerBtnStart = Color(0xFFD94A4A),
    dangerBtnEnd = Color(0xFFA62929),
    dangerBtnEdge = Color(0xFF731919),
    navBarBg = Color(0xFFEBF2EA),
    navBarTopBorder = Color(0xFFA8BEA9),
    text = Color(0xFF16241C),
    textMuted = Color(0xFF3B5144),
    enSubtitle = Color(0xFF225B3A),
    amber = Color(0xFF9C6210),
    green = Color(0xFF255E38),
    greenButtonBg = Color(0xFF386B49),
    orange = Color(0xFFB34B17),
    red = Color(0xFFB32424)
)

val LocalAppPalette = staticCompositionLocalOf { DarkPalette }

private val DarkColorScheme = darkColorScheme(
    primary = DarkPalette.primary,
    onPrimary = DarkPalette.onPrimary,
    secondary = Color(0xFF38BDF8),
    onSecondary = DarkPalette.onPrimary,
    background = DarkPalette.bg,
    onBackground = DarkPalette.text,
    surface = DarkPalette.card,
    onSurface = DarkPalette.text,
    surfaceVariant = DarkPalette.surfaceSoft,
    onSurfaceVariant = DarkPalette.textMuted,
    outline = DarkPalette.border,
    error = DarkPalette.red
)

private val LightColorScheme = lightColorScheme(
    primary = LightPalette.primary,
    onPrimary = LightPalette.onPrimary,
    secondary = Color(0xFF0EA5E9),
    onSecondary = LightPalette.onPrimary,
    background = LightPalette.bg,
    onBackground = LightPalette.text,
    surface = LightPalette.card,
    onSurface = LightPalette.text,
    surfaceVariant = LightPalette.surfaceSoft,
    onSurfaceVariant = LightPalette.textMuted,
    outline = LightPalette.border,
    error = LightPalette.red
)

private val WarmPaperColorScheme = lightColorScheme(
    primary = WarmPaperPalette.primary,
    onPrimary = WarmPaperPalette.onPrimary,
    secondary = WarmPaperPalette.green,
    onSecondary = Color.White,
    background = WarmPaperPalette.bg,
    onBackground = WarmPaperPalette.text,
    surface = WarmPaperPalette.card,
    onSurface = WarmPaperPalette.text,
    surfaceVariant = WarmPaperPalette.surfaceSoft,
    onSurfaceVariant = WarmPaperPalette.textMuted,
    outline = WarmPaperPalette.border,
    error = WarmPaperPalette.red
)

private val SoftSageColorScheme = lightColorScheme(
    primary = SoftSagePalette.primary,
    onPrimary = SoftSagePalette.onPrimary,
    secondary = Color(0xFF6B9080),
    onSecondary = Color.White,
    background = SoftSagePalette.bg,
    onBackground = SoftSagePalette.text,
    surface = SoftSagePalette.card,
    onSurface = SoftSagePalette.text,
    surfaceVariant = SoftSagePalette.surfaceSoft,
    onSurfaceVariant = SoftSagePalette.textMuted,
    outline = SoftSagePalette.border,
    error = SoftSagePalette.red
)

@Composable
fun JarvisBriefingTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val palette = when (themeMode) {
        AppThemeMode.DARK -> DarkPalette
        AppThemeMode.LIGHT -> LightPalette
        AppThemeMode.WARM_PAPER -> WarmPaperPalette
        AppThemeMode.SOFT_SAGE -> SoftSagePalette
    }
    val colorScheme = when (themeMode) {
        AppThemeMode.DARK -> DarkColorScheme
        AppThemeMode.LIGHT -> LightColorScheme
        AppThemeMode.WARM_PAPER -> WarmPaperColorScheme
        AppThemeMode.SOFT_SAGE -> SoftSageColorScheme
    }

    val typography = Typography(
        headlineSmall = TextStyle(
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 32.sp,
            color = palette.text
        ),
        titleLarge = TextStyle(
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 29.sp,
            color = palette.text
        ),
        titleMedium = TextStyle(
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 26.sp,
            color = palette.text
        ),
        bodyLarge = TextStyle(
            fontSize = 17.sp,
            lineHeight = 25.sp,
            color = palette.text
        ),
        bodyMedium = TextStyle(
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = palette.textMuted
        ),
        labelLarge = TextStyle(
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    )

    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
