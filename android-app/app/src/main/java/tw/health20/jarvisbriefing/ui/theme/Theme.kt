package tw.health20.jarvisbriefing.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Jarvis 科技感深空藍黑配色（簡潔高對比、大字不刺眼）
val JarvisBg = Color(0xFF080C14)
val JarvisCard = Color(0xFF101826)
val JarvisCardReported = Color(0xFF0C121D)
val JarvisBorder = Color(0xFF1E2E46)
val JarvisCyan = Color(0xFF22D3EE)
val JarvisCyanDim = Color(0xFF0E4A5C)
val JarvisText = Color(0xFFF3F6FA)
val JarvisTextMuted = Color(0xFF94A3B8)
val JarvisAmber = Color(0xFFFBBF24)
val JarvisGreen = Color(0xFF22C55E)
val JarvisOrange = Color(0xFFFB923C)
val JarvisRed = Color(0xFFF87171)

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisCyan,
    onPrimary = Color(0xFF04131B),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF04131B),
    background = JarvisBg,
    onBackground = JarvisText,
    surface = JarvisCard,
    onSurface = JarvisText,
    surfaceVariant = Color(0xFF162133),
    onSurfaceVariant = JarvisTextMuted,
    outline = JarvisBorder,
    error = JarvisRed
)

private val JarvisTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 32.sp,
        color = JarvisText
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 29.sp,
        color = JarvisText
    ),
    titleMedium = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 26.sp,
        color = JarvisText
    ),
    bodyLarge = TextStyle(
        fontSize = 17.sp,
        lineHeight = 25.sp,
        color = JarvisText
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = JarvisTextMuted
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold
    )
)

@Composable
fun JarvisBriefingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        content = content
    )
}
