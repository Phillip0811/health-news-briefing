package tw.health20.jarvisbriefing.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette

/**
 * Claymorphism（黏土擬態）蓬鬆 3D 按鈕樣式分類：
 * - PRIMARY：主色高辨識蓬鬆黏土按鈕（播放、同步、儲存設定等）
 * - SECONDARY：柔霧奶白／深藍次要黏土按鈕（切換、科別選單、返回等）
 * - SUCCESS：粉嫩薄荷綠黏土按鈕（已收入題庫、已授權、儲存）
 * - DANGER：珊瑚莓果紅黏土按鈕（停止播報、刪除）
 */
enum class Button3DVariant {
    PRIMARY,
    SECONDARY,
    SUCCESS,
    DANGER
}

/**
 * 繪製標準 Claymorphism（黏土擬態）雙層內光影＋柔霧彩色外陰影表面。
 * 100% 相容 Android API 26–35，不依賴模糊濾鏡亦能呈現飽滿蓬鬆的 3D 黏土枕頭質感。
 */
fun Modifier.claySurface(
    cornerRadius: Dp,
    gradientStart: Color,
    gradientEnd: Color,
    outerShadowColor: Color,
    innerHighlightColor: Color,
    innerShadowColor: Color,
    outerElevation: Dp = 10.dp,
    topHighlightAlpha: Float = 0.72f,
    bottomShadowAlpha: Float = 0.42f,
    rimHighlightAlpha: Float = 0.85f,
    rimColor: Color? = null,
    rimWidth: Dp = 1.8.dp,
    isPressed: Boolean = false
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val midColor = lerp(gradientStart, gradientEnd, 0.48f)
    val pressedShadowFactor = if (isPressed) 0.55f else 1f
    val pressedHighlightFactor = if (isPressed) 0.6f else 1f

    return this
        .shadow(
            elevation = outerElevation,
            shape = shape,
            ambientColor = outerShadowColor.copy(alpha = 0.55f),
            spotColor = outerShadowColor.copy(alpha = 0.65f)
        )
        .clip(shape)
        .background(
            brush = Brush.linearGradient(
                colors = listOf(gradientStart, midColor, gradientEnd)
            ),
            shape = shape
        )
        .drawWithContent {
            // 1. 先繪製內容，確保文字與圖示保持最清晰閱讀度
            drawContent()

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawWithContent

            val topBand = (h * 0.30f).coerceIn(4.dp.toPx(), 14.dp.toPx())
            val leftBand = (w * 0.14f).coerceIn(4.dp.toPx(), 11.dp.toPx())
            val bottomBand = (h * 0.34f).coerceIn(5.dp.toPx(), 16.dp.toPx())
            val rightBand = (w * 0.14f).coerceIn(4.dp.toPx(), 11.dp.toPx())

            // 2. 左上蓬鬆內高光（Inner Highlight Cushion）
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        innerHighlightColor.copy(alpha = topHighlightAlpha * pressedHighlightFactor),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = topBand
                ),
                topLeft = Offset.Zero,
                size = Size(w, topBand)
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        innerHighlightColor.copy(alpha = (topHighlightAlpha * 0.45f) * pressedHighlightFactor),
                        Color.Transparent
                    ),
                    startX = 0f,
                    endX = leftBand
                ),
                topLeft = Offset.Zero,
                size = Size(leftBand, h)
            )

            // 3. 右下蓬鬆內陰影（Inner Depth Cushion）
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        innerShadowColor.copy(alpha = bottomShadowAlpha * pressedShadowFactor)
                    ),
                    startY = h - bottomBand,
                    endY = h
                ),
                topLeft = Offset(0f, h - bottomBand),
                size = Size(w, bottomBand)
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        innerShadowColor.copy(alpha = (bottomShadowAlpha * 0.48f) * pressedShadowFactor)
                    ),
                    startX = w - rightBand,
                    endX = w
                ),
                topLeft = Offset(w - rightBand, 0f),
                size = Size(rightBand, h)
            )

            // 4. 柔和反光圓角外緣（取代生硬的 1px 深色框線）
            val strokePx = rimWidth.toPx()
            val inset = strokePx / 2f
            val rPx = cornerRadius.toPx().coerceAtMost(minOf(w, h) / 2f)
            val rimBrush = if (rimColor != null) {
                Brush.linearGradient(
                    colors = listOf(
                        innerHighlightColor.copy(alpha = rimHighlightAlpha * 0.9f),
                        rimColor.copy(alpha = 0.72f),
                        rimColor.copy(alpha = 0.50f)
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        innerHighlightColor.copy(alpha = rimHighlightAlpha * pressedHighlightFactor),
                        Color.Transparent,
                        innerShadowColor.copy(alpha = (bottomShadowAlpha * 0.95f) * pressedShadowFactor)
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            }
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset(inset, inset),
                size = Size((w - strokePx).coerceAtLeast(0f), (h - strokePx).coerceAtLeast(0f)),
                cornerRadius = CornerRadius(
                    x = (rPx - inset).coerceAtLeast(0f),
                    y = (rPx - inset).coerceAtLeast(0f)
                ),
                style = Stroke(width = strokePx)
            )
        }
}

/**
 * Claymorphism 蓬鬆 Q 彈 3D 黏土按鈕：
 * 具備飽滿圓潤大圓角、雙層內高光與內陰影、彩色柔霧外陰影，以及按下時的 Q 彈壓扁回彈手感。
 */
@Composable
fun Gradient3DButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: Button3DVariant = Button3DVariant.PRIMARY,
    enabled: Boolean = true,
    cornerRadius: Dp = 22.dp,
    minHeight: Dp = 48.dp,
    depth: Dp = 3.5.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val (startColor, endColor, edgeColor, contentColor, _) = when (variant) {
        Button3DVariant.PRIMARY -> ButtonVisualColors(
            start = palette.primaryGradientStart,
            end = palette.primaryGradientEnd,
            edge = palette.primaryEdge,
            content = palette.onPrimary,
            border = palette.primary
        )
        Button3DVariant.SECONDARY -> ButtonVisualColors(
            start = palette.secondaryBtnStart,
            end = palette.secondaryBtnEnd,
            edge = palette.secondaryBtnEdge,
            content = palette.text,
            border = palette.clayRim
        )
        Button3DVariant.SUCCESS -> ButtonVisualColors(
            start = palette.greenButtonStart,
            end = palette.greenButtonEnd,
            edge = palette.greenButtonEdge,
            content = Color.White,
            border = palette.greenButtonEdge
        )
        Button3DVariant.DANGER -> ButtonVisualColors(
            start = palette.dangerBtnStart,
            end = palette.dangerBtnEnd,
            edge = palette.dangerBtnEdge,
            content = Color.White,
            border = palette.dangerBtnEdge
        )
    }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "clay_btn_scale"
    )
    val shadowElev by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            isPressed -> 3.dp
            else -> (depth * 2.5f).coerceIn(7.dp, 11.dp)
        },
        animationSpec = tween(durationMillis = 90),
        label = "clay_btn_shadow"
    )

    val clayRadius = cornerRadius.coerceAtLeast(18.dp)
    val isSolidColorBtn = variant != Button3DVariant.SECONDARY
    val innerHighlight = if (isSolidColorBtn) {
        Color.White
    } else {
        palette.clayInnerHighlight
    }
    val innerShadow = if (isSolidColorBtn) {
        edgeColor
    } else {
        palette.clayInnerShadow
    }
    val outerShadow = if (isSolidColorBtn) {
        endColor
    } else {
        palette.clayOuterShadow
    }
    val topAlpha = when {
        isSolidColorBtn -> 0.42f
        palette.isLight -> 0.85f
        else -> 0.24f
    }
    val bottomAlpha = when {
        isSolidColorBtn -> 0.46f
        palette.isLight -> 0.44f
        else -> 0.55f
    }
    val rimAlpha = when {
        isSolidColorBtn -> 0.55f
        palette.isLight -> 0.90f
        else -> 0.30f
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.52f)
            .claySurface(
                cornerRadius = clayRadius,
                gradientStart = startColor,
                gradientEnd = endColor,
                outerShadowColor = outerShadow,
                innerHighlightColor = innerHighlight,
                innerShadowColor = innerShadow,
                outerElevation = shadowElev,
                topHighlightAlpha = topAlpha,
                bottomShadowAlpha = bottomAlpha,
                rimHighlightAlpha = rimAlpha,
                rimWidth = 1.6.dp,
                isPressed = isPressed && enabled
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        propagateMinConstraints = true
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            ProvideTextStyle(value = LocalTextStyle.current.copy(color = contentColor)) {
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = minHeight)
                        .padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
}

/**
 * Claymorphism 蓬鬆 3D 黏土卡片：
 * 圓潤大圓角、彩色柔霧投射陰影、左上白嫩內高光與右下柔和內陰影。
 */
@Composable
fun Elevated3DCard(
    modifier: Modifier = Modifier,
    isSaved: Boolean = false,
    cornerRadius: Dp = 26.dp,
    elevation: Dp = if (isSaved) 12.dp else 9.dp,
    borderColor: Color? = null,
    borderWidth: Dp = if (isSaved) 2.2.dp else 1.8.dp,
    gradientColors: List<Color>? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val clayRadius = cornerRadius.coerceAtLeast(22.dp)
    val resolvedGradient = gradientColors ?: if (isSaved) {
        listOf(palette.cardSaved, palette.cardSavedGradientEnd)
    } else {
        listOf(palette.card, palette.cardGradientEnd)
    }
    val startColor = resolvedGradient.first()
    val endColor = resolvedGradient.last()

    val outerShadow = when {
        isSaved -> palette.greenButtonEnd
        borderColor != null -> borderColor
        else -> palette.clayOuterShadow
    }
    val innerShadow = when {
        isSaved -> palette.borderSaved.copy(alpha = 0.55f)
        else -> palette.clayInnerShadow
    }
    val softRimColor = borderColor ?: if (isSaved) palette.borderSaved else null

    var cardModifier = modifier.claySurface(
        cornerRadius = clayRadius,
        gradientStart = startColor,
        gradientEnd = endColor,
        outerShadowColor = outerShadow,
        innerHighlightColor = palette.clayInnerHighlight,
        innerShadowColor = innerShadow,
        outerElevation = (elevation + 2.dp).coerceIn(6.dp, 16.dp),
        topHighlightAlpha = if (palette.isLight) 0.85f else 0.22f,
        bottomShadowAlpha = if (palette.isLight) 0.36f else 0.52f,
        rimHighlightAlpha = if (palette.isLight) 0.90f else 0.30f,
        rimColor = softRimColor,
        rimWidth = borderWidth.coerceAtLeast(1.6.dp)
    )

    if (onClick != null) {
        cardModifier = cardModifier.clickable(onClick = onClick)
    }

    Column(modifier = cardModifier, content = content)
}

/**
 * Claymorphism 蓬鬆膠囊篩選標籤（星等與 12 大醫療科別共用）：
 * 圓潤 full-pill 膠囊造型，具備柔霧陰影與明確選中對比度。
 */
@Composable
fun Filter3DChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Gradient3DButton(
        onClick = onClick,
        modifier = modifier,
        variant = if (selected) Button3DVariant.PRIMARY else Button3DVariant.SECONDARY,
        cornerRadius = 999.dp,
        minHeight = 42.dp,
        depth = 3.dp,
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * 底部黏土主功能表分頁項目定義
 */
data class BottomNavTabSpec(
    val label: String,
    val icon: ImageVector
)

/**
 * 最下方浮動蓬鬆黏土主功能表：
 * 圓潤托盤造型，內含三顆等寬（weight(1f)）、大字（15~16sp）、大圖示（28~30dp）的 Q 彈黏土按鈕。
 */
@Composable
fun Bottom3DNavBar(
    items: List<BottomNavTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val trayShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 14.dp,
                shape = trayShape,
                ambientColor = palette.clayOuterShadow.copy(alpha = 0.45f),
                spotColor = palette.clayOuterShadow.copy(alpha = 0.55f)
            )
            .clip(trayShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.navBarBg,
                        lerp(palette.navBarBg, palette.bg, 0.35f)
                    )
                ),
                shape = trayShape
            )
            .navigationBarsPadding()
    ) {
        // 頂部柔和黏土反光條
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    if (palette.isLight) Color.White.copy(alpha = 0.9f)
                    else palette.navBarTopBorder.copy(alpha = 0.7f)
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()

                val scale by animateFloatAsState(
                    targetValue = if (isPressed) 0.95f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.55f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "nav_clay_scale"
                )
                val shadowElev by animateDpAsState(
                    targetValue = if (isPressed) 3.dp else if (selected) 11.dp else 6.dp,
                    animationSpec = tween(durationMillis = 90),
                    label = "nav_clay_shadow"
                )

                val startColor = if (selected) palette.primaryGradientStart else palette.secondaryBtnStart
                val endColor = if (selected) palette.primaryGradientEnd else palette.secondaryBtnEnd
                val fgColor = if (selected) palette.onPrimary else palette.text
                val outerShadow = if (selected) palette.primaryGradientEnd else palette.clayOuterShadow
                val innerHighlight = if (selected) Color.White else palette.clayInnerHighlight
                val innerShadow = if (selected) palette.primaryEdge else palette.clayInnerShadow

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .claySurface(
                            cornerRadius = 22.dp,
                            gradientStart = startColor,
                            gradientEnd = endColor,
                            outerShadowColor = outerShadow,
                            innerHighlightColor = innerHighlight,
                            innerShadowColor = innerShadow,
                            outerElevation = shadowElev,
                            topHighlightAlpha = if (selected) 0.44f else if (palette.isLight) 0.85f else 0.22f,
                            bottomShadowAlpha = if (selected) 0.48f else if (palette.isLight) 0.38f else 0.52f,
                            rimHighlightAlpha = if (selected) 0.58f else if (palette.isLight) 0.90f else 0.30f,
                            rimWidth = if (selected) 1.8.dp else 1.4.dp,
                            isPressed = isPressed
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(fgColor.copy(alpha = 0.88f))
                            )
                            Spacer(Modifier.height(3.dp))
                        }
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = fgColor,
                            modifier = Modifier.size(if (selected) 29.dp else 27.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = fgColor,
                            fontSize = if (selected) 15.5.sp else 14.5.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private data class ButtonVisualColors(
    val start: Color,
    val end: Color,
    val edge: Color,
    val content: Color,
    val border: Color
)

/**
 * 滾輪轉盤式（Wheel Dial）時間選擇器（精簡防誤觸黏土版）：
 * 左輪 0~23 小時、右輪每 10 分鐘級距（00/10/20/30/40/50），
 * 縮小置中並保留左右安全滑動區，避免滑動設定頁時誤觸時間。
 */
@Composable
fun WheelTimeDialPicker(
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val rowHeight = 36.dp
    val totalHeight = rowHeight * 3
    val hourOptions = remember { (0..23).toList() }
    val minuteOptions = remember { listOf(0, 10, 20, 30, 40, 50) }

    // 外層置中，左右留出寬裕安全區供手指滑動捲動設定頁
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(216.dp)
                .height(totalHeight),
            contentAlignment = Alignment.Center
        ) {
            // 中間選中列柔潤黏土膠囊底帶（精簡比例）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .claySurface(
                        cornerRadius = 16.dp,
                        gradientStart = palette.surfaceSoft,
                        gradientEnd = lerp(palette.surfaceSoft, palette.primaryDim, 0.45f),
                        outerShadowColor = palette.clayOuterShadow,
                        innerHighlightColor = palette.clayInnerHighlight,
                        innerShadowColor = palette.clayInnerShadow,
                        outerElevation = 3.dp,
                        topHighlightAlpha = if (palette.isLight) 0.55f else 0.16f,
                        bottomShadowAlpha = if (palette.isLight) 0.35f else 0.45f,
                        rimHighlightAlpha = if (palette.isLight) 0.70f else 0.25f,
                        rimWidth = 1.2.dp
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleWheelDialColumn(
                    value = hour,
                    options = hourOptions,
                    unitLabel = "小時",
                    rowHeight = rowHeight,
                    formatter = { it.toString() },
                    onValueChange = onHourChange,
                    modifier = Modifier.weight(1f)
                )
                SingleWheelDialColumn(
                    value = minute,
                    options = minuteOptions,
                    unitLabel = "分鐘",
                    rowHeight = rowHeight,
                    formatter = { it.toString().padStart(2, '0') },
                    onValueChange = onMinuteChange,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SingleWheelDialColumn(
    value: Int,
    options: List<Int>,
    unitLabel: String,
    rowHeight: Dp,
    formatter: (Int) -> String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val density = LocalDensity.current
    // 提高單格滑動觸發門檻至 44.dp，避免輕輕劃過時誤轉時間
    val stepPx = with(density) { 44.dp.toPx() }
    val size = options.size

    // 若傳入數值不在選項內，自動對應至最接近的級距項目
    val selectedIndex = options.indices.minByOrNull { idx ->
        val diff = options[idx] - value
        if (diff < 0) -diff else diff
    } ?: 0

    val currentIndex by rememberUpdatedState(selectedIndex)
    val currentOnChange by rememberUpdatedState(onValueChange)
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    val prevVal = options[(selectedIndex - 1 + size) % size]
    val currVal = options[selectedIndex]
    val nextVal = options[(selectedIndex + 1) % size]
    val visualShiftPx = (dragAccumPx * 0.45f).coerceIn(-stepPx * 0.45f, stepPx * 0.45f)

    Column(
        modifier = modifier
            .height(rowHeight * 3)
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(options) {
                detectVerticalDragGestures(
                    onDragEnd = { dragAccumPx = 0f },
                    onDragCancel = { dragAccumPx = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumPx += dragAmount
                        while (dragAccumPx <= -stepPx) {
                            dragAccumPx += stepPx
                            currentOnChange(options[(currentIndex + 1) % size])
                        }
                        while (dragAccumPx >= stepPx) {
                            dragAccumPx -= stepPx
                            currentOnChange(options[(currentIndex - 1 + size) % size])
                        }
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // 上一個選項（可點擊切換）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { currentOnChange(prevVal) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = formatter(prevVal),
                color = palette.textMuted.copy(alpha = 0.50f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { translationY = visualShiftPx }
            )
        }

        // 中間選中數字與單位
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .graphicsLayer { translationY = visualShiftPx },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatter(currVal),
                color = palette.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.End
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = unitLabel,
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 下一個選項（可點擊切換）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { currentOnChange(nextVal) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = formatter(nextVal),
                color = palette.textMuted.copy(alpha = 0.50f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { translationY = visualShiftPx }
            )
        }
    }
}
