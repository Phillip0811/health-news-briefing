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
 * 雙主題色盤（支援深色模式 與 白天明亮模式）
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

@Composable
fun JarvisBriefingTheme(
    isLightTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (isLightTheme) LightPalette else DarkPalette
    val colorScheme = if (isLightTheme) LightColorScheme else DarkColorScheme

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
