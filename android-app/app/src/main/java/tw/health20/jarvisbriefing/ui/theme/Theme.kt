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
 * 四種護眼介面配色模式：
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
    LIGHT("light", "☀️ 白天明亮", "☀️ 明亮", 0xFF0284C7),
    WARM_PAPER("warm_paper", "📜 暖紙護眼風", "📜 暖紙", 0xFFC86D51),
    SOFT_SAGE("soft_sage", "🌿 鼠尾草綠", "🌿 霧綠", 0xFF4A7C59);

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
 * 介面統一色票結構
 */
data class AppPalette(
    val isLight: Boolean,
    val bg: Color,
    val card: Color,
    val cardSaved: Color,
    val surfaceSoft: Color,
    val border: Color,
    val borderSaved: Color,
    val primary: Color,
    val primaryDim: Color,
    val onPrimary: Color,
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
    bg = Color(0xFF080C14),
    card = Color(0xFF101826),
    cardSaved = Color(0xFF11222B),
    surfaceSoft = Color(0xFF161F30),
    border = Color(0xFF1E2E46),
    borderSaved = Color(0xFF0EA5E9),
    primary = Color(0xFF22D3EE),
    primaryDim = Color(0xFF0E4A5C),
    onPrimary = Color(0xFF04131B),
    text = Color(0xFFF3F6FA),
    textMuted = Color(0xFF94A3B8),
    enSubtitle = Color(0xFF93C5FD),
    amber = Color(0xFFFBBF24),
    green = Color(0xFF22C55E),
    greenButtonBg = Color(0xFF15803D),
    orange = Color(0xFFFB923C),
    red = Color(0xFFF87171)
)

val LightPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFF2F5F9),
    card = Color(0xFFFFFFFF),
    cardSaved = Color(0xFFECFDF5),
    surfaceSoft = Color(0xFFF1F5F9),
    border = Color(0xFFD8E1EC),
    borderSaved = Color(0xFF16A34A),
    primary = Color(0xFF0284C7),
    primaryDim = Color(0xFFE0F2FE),
    onPrimary = Color(0xFFFFFFFF),
    text = Color(0xFF0F172A),
    textMuted = Color(0xFF475569),
    enSubtitle = Color(0xFF1D4ED8),
    amber = Color(0xFFD97706),
    green = Color(0xFF15803D),
    greenButtonBg = Color(0xFF16A34A),
    orange = Color(0xFFEA580C),
    red = Color(0xFFDC2626)
)

// A. 暖紙護眼風（Warm Paper / 燕麥羊皮紙）
val WarmPaperPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFF7F3EB),
    card = Color(0xFFEDE6D8),
    cardSaved = Color(0xFFE9F0E2),
    surfaceSoft = Color(0xFFE5DEC9),
    border = Color(0xFFD8CEBC),
    borderSaved = Color(0xFF5D7A4C),
    primary = Color(0xFFC86D51),
    primaryDim = Color(0xFFF5DFD6),
    onPrimary = Color(0xFFFFFFFF),
    text = Color(0xFF3D352E),
    textMuted = Color(0xFF6B5E53),
    enSubtitle = Color(0xFF8C4A33),
    amber = Color(0xFFB45309),
    green = Color(0xFF4E7A44),
    greenButtonBg = Color(0xFF4E7A44),
    orange = Color(0xFFC86D51),
    red = Color(0xFFB91C1C)
)

// B. 靜謐鼠尾草綠（Soft Sage / 莫蘭迪霧綠）
val SoftSagePalette = AppPalette(
    isLight = true,
    bg = Color(0xFFF2F5F1),
    card = Color(0xFFE3EAE2),
    cardSaved = Color(0xFFD8E6DB),
    surfaceSoft = Color(0xFFDCE5DB),
    border = Color(0xFFC4D1C3),
    borderSaved = Color(0xFF4A7C59),
    primary = Color(0xFF4A7C59),
    primaryDim = Color(0xFFD5E6DA),
    onPrimary = Color(0xFFFFFFFF),
    text = Color(0xFF233329),
    textMuted = Color(0xFF4F6457),
    enSubtitle = Color(0xFF2E6B47),
    amber = Color(0xFFB7791F),
    green = Color(0xFF2F6B43),
    greenButtonBg = Color(0xFF4A7C59),
    orange = Color(0xFFC05621),
    red = Color(0xFFC53030)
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
