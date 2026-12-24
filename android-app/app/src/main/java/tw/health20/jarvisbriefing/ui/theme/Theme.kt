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
 * 七種 Claymorphism（黏土擬態）護眼／風格介面配色模式：
 * - CLAY_PASTEL：晨光（預設，純白底＋雲藍卡片＋炭黑按鈕，與網頁亮色一致；key 沿用舊值以保留使用者設定）
 * - SOFT_SAGE：靜謐鼠尾草綠（莫蘭迪霧綠）
 * - WARM_PAPER：暖紙護眼風（燕麥羊皮紙）
 * - ROYAL_PURPLE_GOLD：高雅紫金（潔淨珍珠白＋皇室深紫＋香檳金）
 * - RED_BLACK_PRO：紅黑專業（專業正紅＋沉穩石墨灰黑）
 * - DARK：深夜（炭灰底＋藍灰卡片＋雲白按鈕，與網頁暗色一致）
 * - ESPORTS_TECH：電競科技（純霧黑＋賽博黃＋霓虹紅）
 */
enum class AppThemeMode(
    val key: String,
    val label: String,
    val shortLabel: String,
    val previewColorHex: Long
) {
    CLAY_PASTEL("clay_pastel", "☀️ 晨光", "☀️ 晨光", 0xFFD2E5FF),
    SOFT_SAGE("soft_sage", "🌿 鼠尾草綠", "🌿 霧綠", 0xFF4D8A62),
    WARM_PAPER("warm_paper", "📜 暖紙護眼風", "📜 暖紙", 0xFFC96F53),
    ROYAL_PURPLE_GOLD("royal_purple_gold", "👑 高雅紫金", "👑 紫金", 0xFFD4AF37),
    RED_BLACK_PRO("red_black_pro", "💼 紅黑專業", "💼 紅黑", 0xFFC62828),
    DARK("dark", "🌙 深夜", "🌙 深夜", 0xFF7C93FF),
    ESPORTS_TECH("esports_tech", "⚡ 電競科技", "⚡ 電競", 0xFFFFD600);

    fun next(): AppThemeMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromKey(key: String?): AppThemeMode {
            // 舊版已移除「白天明亮」，自動平滑切換為「暖紙護眼風」
            if (key == "light") return WARM_PAPER
            return entries.firstOrNull { it.key == key } ?: CLAY_PASTEL
        }
    }
}

/**
 * 介面統一色票結構（支援 Claymorphism 蓬鬆 3D 黏土雙層內高光／內陰影、彩色柔霧外陰影與圓潤膠囊標籤）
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
    val red: Color,
    // Claymorphism 黏土擬態專屬光影與粉嫩膠囊色票
    val clayInnerHighlight: Color = Color.White,
    val clayInnerShadow: Color = Color(0xFFCEC2F2),
    val clayOuterShadow: Color = Color(0xFF7B68C8),
    val clayRim: Color = Color.White,
    val pillBg: Color = Color(0xFFEBE5FF),
    val starPillBg: Color = Color(0xFFFFF3C7)
)

// 主打：☀️ 晨光（純白底＋雲藍卡片＋炭黑主按鈕）
val ClayPastelPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFFFFFFF),
    card = Color(0xFFEBF0F8),
    cardGradientEnd = Color(0xFFEBF0F8),
    cardSaved = Color(0xFFE6F5E1),
    cardSavedGradientEnd = Color(0xFFE6F5E1),
    surfaceSoft = Color(0xFFDFE7F3),
    border = Color(0xFFD5DDEA),
    borderHighlight = Color(0xFFFFFFFF),
    borderSaved = Color(0xFF2F8A14),
    shadowColor = Color(0xFF8A94A6),
    primary = Color(0xFF1F2025),
    primaryGradientStart = Color(0xFF1F2025),
    primaryGradientEnd = Color(0xFF1F2025),
    primaryEdge = Color(0xFF101114),
    primaryDim = Color(0xFFD2E5FF),
    onPrimary = Color(0xFFEBF0F8),
    secondaryBtnStart = Color(0xFFFFFFFF),
    secondaryBtnEnd = Color(0xFFFFFFFF),
    secondaryBtnEdge = Color(0xFFCBD4E2),
    greenButtonStart = Color(0xFF23780A),
    greenButtonEnd = Color(0xFF23780A),
    greenButtonEdge = Color(0xFF185A05),
    dangerBtnStart = Color(0xFFC0392B),
    dangerBtnEnd = Color(0xFFC0392B),
    dangerBtnEdge = Color(0xFF8F271C),
    navBarBg = Color(0xFFFFFFFF),
    navBarTopBorder = Color(0xFFDFE5EF),
    text = Color(0xFF222326),
    textMuted = Color(0xFF5F6165),
    enSubtitle = Color(0xFF3650D6),
    amber = Color(0xFF8A5A00),
    green = Color(0xFF1D7A01),
    greenButtonBg = Color(0xFF23780A),
    orange = Color(0xFFB34A2B),
    red = Color(0xFFB3261E),
    clayInnerHighlight = Color(0xFFFFFFFF),
    clayInnerShadow = Color(0xFFDFE7F3),
    clayOuterShadow = Color(0xFF8A94A6),
    clayRim = Color(0xFFFFFFFF),
    pillBg = Color(0xFFFFFFFF),
    starPillBg = Color(0xFFFFF3C4)
)

val DarkPalette = AppPalette(
    isLight = false,
    bg = Color(0xFF17181C),
    card = Color(0xFF23252C),
    cardGradientEnd = Color(0xFF23252C),
    cardSaved = Color(0xFF1F2E22),
    cardSavedGradientEnd = Color(0xFF1F2E22),
    surfaceSoft = Color(0xFF30333C),
    border = Color(0xFF3A3E49),
    borderHighlight = Color(0xFF4A4F5C),
    borderSaved = Color(0xFF6FD35A),
    shadowColor = Color(0xFF000000),
    primary = Color(0xFFEBF0F8),
    primaryGradientStart = Color(0xFFEBF0F8),
    primaryGradientEnd = Color(0xFFEBF0F8),
    primaryEdge = Color(0xFFB9C2D0),
    primaryDim = Color(0xFF24304D),
    onPrimary = Color(0xFF1F2025),
    secondaryBtnStart = Color(0xFF30333C),
    secondaryBtnEnd = Color(0xFF30333C),
    secondaryBtnEdge = Color(0xFF1B1D22),
    greenButtonStart = Color(0xFF2F7D1C),
    greenButtonEnd = Color(0xFF2F7D1C),
    greenButtonEdge = Color(0xFF1F5612),
    dangerBtnStart = Color(0xFFC0392B),
    dangerBtnEnd = Color(0xFFC0392B),
    dangerBtnEdge = Color(0xFF8F271C),
    navBarBg = Color(0xFF1D1F25),
    navBarTopBorder = Color(0xFF30333C),
    text = Color(0xFFF2F5FA),
    textMuted = Color(0xFFA9AFBB),
    enSubtitle = Color(0xFF9DB0FF),
    amber = Color(0xFFFFCA00),
    green = Color(0xFF6FD35A),
    greenButtonBg = Color(0xFF2F7D1C),
    orange = Color(0xFFFFAB94),
    red = Color(0xFFFF9D85),
    clayInnerHighlight = Color(0xFF3A3E49),
    clayInnerShadow = Color(0xFF17181C),
    clayOuterShadow = Color(0xFF000000),
    clayRim = Color(0xFF3A3E49),
    pillBg = Color(0xFF30333C),
    starPillBg = Color(0xFF3A3420)
)

// C. 電競科技（純霧黑碳纖黏土底＋賽博黃蓬鬆主按鈕＋霓虹紅點綴）
val EsportsTechPalette = AppPalette(
    isLight = false,
    bg = Color(0xFF0D0F16),
    card = Color(0xFF1C202E),
    cardGradientEnd = Color(0xFF141722),
    cardSaved = Color(0xFF2B1725),
    cardSavedGradientEnd = Color(0xFF1E101A),
    surfaceSoft = Color(0xFF262B3D),
    border = Color(0xFF3A4259),
    borderHighlight = Color(0xFFFFE566),
    borderSaved = Color(0xFFFF4D6D),
    shadowColor = Color(0xFF000000),
    primary = Color(0xFFFFD600),
    primaryGradientStart = Color(0xFFFFE659),
    primaryGradientEnd = Color(0xFFF0B400),
    primaryEdge = Color(0xFFA67800),
    primaryDim = Color(0xFF30280D),
    onPrimary = Color(0xFF12141C),
    secondaryBtnStart = Color(0xFF292F42),
    secondaryBtnEnd = Color(0xFF1B202E),
    secondaryBtnEdge = Color(0xFF0D1017),
    greenButtonStart = Color(0xFF38F29A),
    greenButtonEnd = Color(0xFF00BD62),
    greenButtonEdge = Color(0xFF00783D),
    dangerBtnStart = Color(0xFFFF5C7A),
    dangerBtnEnd = Color(0xFFE01E44),
    dangerBtnEdge = Color(0xFF940D29),
    navBarBg = Color(0xFF131621),
    navBarTopBorder = Color(0xFFFF4D6D),
    text = Color(0xFFF8FAFC),
    textMuted = Color(0xFFC8CFE0),
    enSubtitle = Color(0xFF38EAFF),
    amber = Color(0xFFFFDC33),
    green = Color(0xFF38F29A),
    greenButtonBg = Color(0xFF00BD62),
    orange = Color(0xFFFF7A45),
    red = Color(0xFFFF4D6D),
    clayInnerHighlight = Color(0xFF5D6785),
    clayInnerShadow = Color(0xFF080A10),
    clayOuterShadow = Color(0xFF000000),
    clayRim = Color(0xFF4F5A78),
    pillBg = Color(0xFF2B3147),
    starPillBg = Color(0xFF3B3210)
)

// D. 高雅紫金（柔和珍珠薰衣草白黏土底＋蓬鬆白卡＋皇室紫香檳金）
val RoyalPurpleGoldPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFF3EEF7),
    card = Color(0xFFFFFFFF),
    cardGradientEnd = Color(0xFFF8F4FC),
    cardSaved = Color(0xFFFFFAEB),
    cardSavedGradientEnd = Color(0xFFFDF0CA),
    surfaceSoft = Color(0xFFECE5F3),
    border = Color(0xFFE2D6EB),
    borderHighlight = Color(0xFFFFFFFF),
    borderSaved = Color(0xFFD4AF37),
    shadowColor = Color(0xFF6B4C8A),
    primary = Color(0xFF5E2B8F),
    primaryGradientStart = Color(0xFF7D49B0),
    primaryGradientEnd = Color(0xFF52237F),
    primaryEdge = Color(0xFF351354),
    primaryDim = Color(0xFFF2E9FA),
    onPrimary = Color(0xFFFBE7A6),
    secondaryBtnStart = Color(0xFFFFFFFF),
    secondaryBtnEnd = Color(0xFFF4EFF9),
    secondaryBtnEdge = Color(0xFFD5C4E3),
    greenButtonStart = Color(0xFF47A67B),
    greenButtonEnd = Color(0xFF2A7D58),
    greenButtonEdge = Color(0xFF1A543A),
    dangerBtnStart = Color(0xFFE56B7A),
    dangerBtnEnd = Color(0xFFC23A4B),
    dangerBtnEdge = Color(0xFF8C212E),
    navBarBg = Color(0xFFFAF7FD),
    navBarTopBorder = Color(0xFFD9B959),
    text = Color(0xFF241B2E),
    textMuted = Color(0xFF625573),
    enSubtitle = Color(0xFF69359C),
    amber = Color(0xFFB88A14),
    green = Color(0xFF237A53),
    greenButtonBg = Color(0xFF2E855E),
    orange = Color(0xFFC97328),
    red = Color(0xFFC42D3F),
    clayInnerHighlight = Color(0xFFFFFFFF),
    clayInnerShadow = Color(0xFFD5C4E3),
    clayOuterShadow = Color(0xFF6B4C8A),
    clayRim = Color(0xFFFFFFFF),
    pillBg = Color(0xFFEFE6F7),
    starPillBg = Color(0xFFFCF0C5)
)

// E. 紅黑專業（柔和雲灰黏土底＋蓬鬆白卡＋圓潤正紅與石墨灰）
val RedBlackProPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFE8ECF2),
    card = Color(0xFFFFFFFF),
    cardGradientEnd = Color(0xFFF2F4F8),
    cardSaved = Color(0xFFFFF1F2),
    cardSavedGradientEnd = Color(0xFFFFDFE2),
    surfaceSoft = Color(0xFFEBEEF4),
    border = Color(0xFFD3DAE5),
    borderHighlight = Color(0xFFFFFFFF),
    borderSaved = Color(0xFFD63B3B),
    shadowColor = Color(0xFF475569),
    primary = Color(0xFFC62828),
    primaryGradientStart = Color(0xFFE55050),
    primaryGradientEnd = Color(0xFFB71C1C),
    primaryEdge = Color(0xFF821212),
    primaryDim = Color(0xFFFDE8E8),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFFFFFFFF),
    secondaryBtnEnd = Color(0xFFEAEFF5),
    secondaryBtnEdge = Color(0xFFC0CAD8),
    greenButtonStart = Color(0xFF4CAF6E),
    greenButtonEnd = Color(0xFF2E7D4A),
    greenButtonEdge = Color(0xFF1D5430),
    dangerBtnStart = Color(0xFFE55050),
    dangerBtnEnd = Color(0xFFB71C1C),
    dangerBtnEdge = Color(0xFF7D1111),
    navBarBg = Color(0xFFF5F7FA),
    navBarTopBorder = Color(0xFFCFD6E2),
    text = Color(0xFF1F2430),
    textMuted = Color(0xFF525A6B),
    enSubtitle = Color(0xFF454C59),
    amber = Color(0xFFC26A0E),
    green = Color(0xFF23703F),
    greenButtonBg = Color(0xFF2E7D4A),
    orange = Color(0xFFD14536),
    red = Color(0xFFC62828),
    clayInnerHighlight = Color(0xFFFFFFFF),
    clayInnerShadow = Color(0xFFC6CEDB),
    clayOuterShadow = Color(0xFF515E73),
    clayRim = Color(0xFFFFFFFF),
    pillBg = Color(0xFFE8ECF4),
    starPillBg = Color(0xFFFFF0D1)
)

// A. 暖紙護眼風（Warm Paper / 柔和燕麥奶油黏土）
val WarmPaperPalette = AppPalette(
    isLight = true,
    bg = Color(0xFFF3EBDE),
    card = Color(0xFFFFFCF6),
    cardGradientEnd = Color(0xFFF7EFE2),
    cardSaved = Color(0xFFEDF6E5),
    cardSavedGradientEnd = Color(0xFFDCEDD0),
    surfaceSoft = Color(0xFFECE2D1),
    border = Color(0xFFDFD2BC),
    borderHighlight = Color(0xFFFFFFFF),
    borderSaved = Color(0xFF609152),
    shadowColor = Color(0xFF9C7B5C),
    primary = Color(0xFFC96F53),
    primaryGradientStart = Color(0xFFE69175),
    primaryGradientEnd = Color(0xFFBC5E42),
    primaryEdge = Color(0xFF91422C),
    primaryDim = Color(0xFFF9E2D8),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFFFFFDF9),
    secondaryBtnEnd = Color(0xFFF0E6D6),
    secondaryBtnEdge = Color(0xFFD4C3A9),
    greenButtonStart = Color(0xFF72B562),
    greenButtonEnd = Color(0xFF4B8C3D),
    greenButtonEdge = Color(0xFF346629),
    dangerBtnStart = Color(0xFFEB7365),
    dangerBtnEnd = Color(0xFFC94436),
    dangerBtnEdge = Color(0xFF942D22),
    navBarBg = Color(0xFFFBF6EC),
    navBarTopBorder = Color(0xFFE1D5C1),
    text = Color(0xFF362C24),
    textMuted = Color(0xFF6B5B4D),
    enSubtitle = Color(0xFFA64F33),
    amber = Color(0xFFC06E12),
    green = Color(0xFF3F7B32),
    greenButtonBg = Color(0xFF4B8C3D),
    orange = Color(0xFFC96F53),
    red = Color(0xFFC23535),
    clayInnerHighlight = Color(0xFFFFFFFF),
    clayInnerShadow = Color(0xFFD9C8B0),
    clayOuterShadow = Color(0xFF9C7B5C),
    clayRim = Color(0xFFFFFDF9),
    pillBg = Color(0xFFEFE4D3),
    starPillBg = Color(0xFFFFEFC7)
)

// B. 靜謐鼠尾草綠（Soft Sage / 粉嫩莫蘭迪霧綠黏土）
val SoftSagePalette = AppPalette(
    isLight = true,
    bg = Color(0xFFE7F0E7),
    card = Color(0xFFFBFEFB),
    cardGradientEnd = Color(0xFFEEF5EE),
    cardSaved = Color(0xFFE2F5E8),
    cardSavedGradientEnd = Color(0xFFCDEBD6),
    surfaceSoft = Color(0xFFE0EBE0),
    border = Color(0xFFCBDDCC),
    borderHighlight = Color(0xFFFFFFFF),
    borderSaved = Color(0xFF469461),
    shadowColor = Color(0xFF567D62),
    primary = Color(0xFF4D8A62),
    primaryGradientStart = Color(0xFF6EB386),
    primaryGradientEnd = Color(0xFF3F7A54),
    primaryEdge = Color(0xFF2B593B),
    primaryDim = Color(0xFFD8ECDD),
    onPrimary = Color(0xFFFFFFFF),
    secondaryBtnStart = Color(0xFFFCFEFC),
    secondaryBtnEnd = Color(0xFFE4EFE4),
    secondaryBtnEdge = Color(0xFFBCD1BD),
    greenButtonStart = Color(0xFF61B87D),
    greenButtonEnd = Color(0xFF3C8F58),
    greenButtonEdge = Color(0xFF27663D),
    dangerBtnStart = Color(0xFFEB7878),
    dangerBtnEnd = Color(0xFFC94949),
    dangerBtnEdge = Color(0xFF942E2E),
    navBarBg = Color(0xFFF3F9F3),
    navBarTopBorder = Color(0xFFCDE0CE),
    text = Color(0xFF1F3025),
    textMuted = Color(0xFF4F6657),
    enSubtitle = Color(0xFF2E7047),
    amber = Color(0xFFB57816),
    green = Color(0xFF2E7A48),
    greenButtonBg = Color(0xFF3C8F58),
    orange = Color(0xFFC9622C),
    red = Color(0xFFC23636),
    clayInnerHighlight = Color(0xFFFFFFFF),
    clayInnerShadow = Color(0xFFBDD4BF),
    clayOuterShadow = Color(0xFF567D62),
    clayRim = Color(0xFFFFFFFF),
    pillBg = Color(0xFFDFEDE0),
    starPillBg = Color(0xFFFAF1CA)
)

val LocalAppPalette = staticCompositionLocalOf { ClayPastelPalette }

private val ClayPastelColorScheme = lightColorScheme(
    primary = ClayPastelPalette.primary,
    onPrimary = ClayPastelPalette.onPrimary,
    secondary = ClayPastelPalette.green,
    onSecondary = Color.White,
    background = ClayPastelPalette.bg,
    onBackground = ClayPastelPalette.text,
    surface = ClayPastelPalette.card,
    onSurface = ClayPastelPalette.text,
    surfaceVariant = ClayPastelPalette.surfaceSoft,
    onSurfaceVariant = ClayPastelPalette.textMuted,
    outline = ClayPastelPalette.border,
    error = ClayPastelPalette.red
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPalette.primary,
    onPrimary = DarkPalette.onPrimary,
    secondary = DarkPalette.green,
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

private val EsportsTechColorScheme = darkColorScheme(
    primary = EsportsTechPalette.primary,
    onPrimary = EsportsTechPalette.onPrimary,
    secondary = EsportsTechPalette.red,
    onSecondary = Color.White,
    background = EsportsTechPalette.bg,
    onBackground = EsportsTechPalette.text,
    surface = EsportsTechPalette.card,
    onSurface = EsportsTechPalette.text,
    surfaceVariant = EsportsTechPalette.surfaceSoft,
    onSurfaceVariant = EsportsTechPalette.textMuted,
    outline = EsportsTechPalette.border,
    error = EsportsTechPalette.red
)

private val RoyalPurpleGoldColorScheme = lightColorScheme(
    primary = RoyalPurpleGoldPalette.primary,
    onPrimary = RoyalPurpleGoldPalette.onPrimary,
    secondary = Color(0xFFD4AF37),
    onSecondary = Color(0xFF230A3D),
    background = RoyalPurpleGoldPalette.bg,
    onBackground = RoyalPurpleGoldPalette.text,
    surface = RoyalPurpleGoldPalette.card,
    onSurface = RoyalPurpleGoldPalette.text,
    surfaceVariant = RoyalPurpleGoldPalette.surfaceSoft,
    onSurfaceVariant = RoyalPurpleGoldPalette.textMuted,
    outline = RoyalPurpleGoldPalette.border,
    error = RoyalPurpleGoldPalette.red
)

private val RedBlackProColorScheme = lightColorScheme(
    primary = RedBlackProPalette.primary,
    onPrimary = RedBlackProPalette.onPrimary,
    secondary = Color(0xFF454C59),
    onSecondary = Color.White,
    background = RedBlackProPalette.bg,
    onBackground = RedBlackProPalette.text,
    surface = RedBlackProPalette.card,
    onSurface = RedBlackProPalette.text,
    surfaceVariant = RedBlackProPalette.surfaceSoft,
    onSurfaceVariant = RedBlackProPalette.textMuted,
    outline = RedBlackProPalette.border,
    error = RedBlackProPalette.red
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
    themeMode: AppThemeMode = AppThemeMode.CLAY_PASTEL,
    content: @Composable () -> Unit
) {
    val palette = when (themeMode) {
        AppThemeMode.CLAY_PASTEL -> ClayPastelPalette
        AppThemeMode.DARK -> DarkPalette
        AppThemeMode.WARM_PAPER -> WarmPaperPalette
        AppThemeMode.SOFT_SAGE -> SoftSagePalette
        AppThemeMode.ESPORTS_TECH -> EsportsTechPalette
        AppThemeMode.ROYAL_PURPLE_GOLD -> RoyalPurpleGoldPalette
        AppThemeMode.RED_BLACK_PRO -> RedBlackProPalette
    }
    val colorScheme = when (themeMode) {
        AppThemeMode.CLAY_PASTEL -> ClayPastelColorScheme
        AppThemeMode.DARK -> DarkColorScheme
        AppThemeMode.WARM_PAPER -> WarmPaperColorScheme
        AppThemeMode.SOFT_SAGE -> SoftSageColorScheme
        AppThemeMode.ESPORTS_TECH -> EsportsTechColorScheme
        AppThemeMode.ROYAL_PURPLE_GOLD -> RoyalPurpleGoldColorScheme
        AppThemeMode.RED_BLACK_PRO -> RedBlackProColorScheme
    }

    // 圓潤友善、閱讀舒適的字體排版節奏
    val typography = Typography(
        headlineSmall = TextStyle(
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 33.sp,
            letterSpacing = 0.25.sp
        ),
        titleLarge = TextStyle(
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 30.sp,
            letterSpacing = 0.2.sp
        ),
        titleMedium = TextStyle(
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 27.sp,
            letterSpacing = 0.2.sp
        ),
        bodyLarge = TextStyle(
            fontSize = 17.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.2.sp
        ),
        bodyMedium = TextStyle(
            fontSize = 15.sp,
            lineHeight = 23.sp,
            letterSpacing = 0.15.sp
        ),
        labelLarge = TextStyle(
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.25.sp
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
