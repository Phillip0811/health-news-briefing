package tw.health20.jarvisbriefing.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
 * 立體漸層按鈕樣式分類：
 * - PRIMARY：主色高對比強調按鈕（播放、同步、儲存設定等）
 * - SECONDARY：質感銀灰/深藍次要按鈕（切換、科別選單、返回等）
 * - SUCCESS：綠色立體完成／已收錄按鈕（已收入題庫、已授權）
 * - DANGER：紅色警戒停止按鈕（停止播報）
 */
enum class Button3DVariant {
    PRIMARY,
    SECONDARY,
    SUCCESS,
    DANGER
}

/**
 * 3D 立體漸層按鈕：
 * 具備真實底部厚度底座、頂部白色折射高光邊、外層投射陰影，以及按下下沉回饋。
 */
@Composable
fun Gradient3DButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: Button3DVariant = Button3DVariant.PRIMARY,
    enabled: Boolean = true,
    cornerRadius: Dp = 14.dp,
    minHeight: Dp = 48.dp,
    depth: Dp = 3.5.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val (startColor, endColor, edgeColor, contentColor, borderColor) = when (variant) {
        Button3DVariant.PRIMARY -> ButtonVisualColors(
            start = palette.primaryGradientStart,
            end = palette.primaryGradientEnd,
            edge = palette.primaryEdge,
            content = palette.onPrimary,
            border = if (palette.isLight) palette.primaryEdge.copy(alpha = 0.4f) else palette.primary.copy(alpha = 0.6f)
        )
        Button3DVariant.SECONDARY -> ButtonVisualColors(
            start = palette.secondaryBtnStart,
            end = palette.secondaryBtnEnd,
            edge = palette.secondaryBtnEdge,
            content = palette.text,
            border = palette.border
        )
        Button3DVariant.SUCCESS -> ButtonVisualColors(
            start = palette.greenButtonStart,
            end = palette.greenButtonEnd,
            edge = palette.greenButtonEdge,
            content = Color.White,
            border = palette.greenButtonEdge.copy(alpha = 0.55f)
        )
        Button3DVariant.DANGER -> ButtonVisualColors(
            start = palette.dangerBtnStart,
            end = palette.dangerBtnEnd,
            edge = palette.dangerBtnEdge,
            content = Color.White,
            border = palette.dangerBtnEdge.copy(alpha = 0.6f)
        )
    }

    val pressOffset by animateDpAsState(
        targetValue = if (isPressed && enabled) (depth - 0.5.dp) else 0.dp,
        animationSpec = tween(durationMillis = 70),
        label = "btn3d_press"
    )
    val shadowElev by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            isPressed -> 1.dp
            else -> 6.dp
        },
        animationSpec = tween(durationMillis = 70),
        label = "btn3d_shadow"
    )

    val outerShape = RoundedCornerShape(cornerRadius)
    val faceShape = RoundedCornerShape(cornerRadius)
    val topHighlight = if (variant == Button3DVariant.SECONDARY && palette.isLight) {
        Color.White.copy(alpha = 0.9f)
    } else {
        Color.White.copy(alpha = 0.42f)
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.52f)
            .shadow(
                elevation = shadowElev,
                shape = outerShape,
                ambientColor = palette.shadowColor,
                spotColor = palette.shadowColor
            )
            .clip(outerShape)
            .background(edgeColor, outerShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        propagateMinConstraints = true
    ) {
        // 上層發光漸層按鈕表面：未按時浮起露出下方 3.5dp 立體底座，按下時整塊下沉
        Box(
            modifier = Modifier
                .padding(top = pressOffset, bottom = (depth - pressOffset).coerceAtLeast(0.dp))
                .clip(faceShape)
                .background(Brush.verticalGradient(listOf(startColor, endColor)))
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (enabled) 0.20f else 0.05f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.48f
                        )
                    )
                    drawLine(
                        color = topHighlight,
                        start = Offset(0f, 1.dp.toPx()),
                        end = Offset(size.width, 1.dp.toPx()),
                        strokeWidth = 1.6.dp.toPx()
                    )
                }
                .border(1.dp, borderColor, faceShape),
            propagateMinConstraints = true
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                ProvideTextStyle(value = LocalTextStyle.current.copy(color = contentColor)) {
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = (minHeight - depth).coerceAtLeast(32.dp))
                            .padding(contentPadding),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * 3D 立體漸層卡片：
 * 附帶柔和垂直背景漸層、立體投射陰影、高對比邊框與頂部高光折射線。
 */
@Composable
fun Elevated3DCard(
    modifier: Modifier = Modifier,
    isSaved: Boolean = false,
    cornerRadius: Dp = 18.dp,
    elevation: Dp = if (isSaved) 8.dp else 5.dp,
    borderColor: Color? = null,
    borderWidth: Dp = if (isSaved) 1.5.dp else 1.dp,
    gradientColors: List<Color>? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val resolvedGradient = gradientColors ?: if (isSaved) {
        listOf(palette.cardSaved, palette.cardSavedGradientEnd)
    } else {
        listOf(palette.card, palette.cardGradientEnd)
    }
    val resolvedBorder = borderColor ?: if (isSaved) palette.borderSaved else palette.border

    var cardModifier = modifier
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = palette.shadowColor,
            spotColor = palette.shadowColor
        )
        .clip(shape)
        .background(Brush.verticalGradient(resolvedGradient), shape)
        .drawBehind {
            drawLine(
                color = palette.borderHighlight.copy(alpha = if (palette.isLight) 0.9f else 0.45f),
                start = Offset(0f, 1.dp.toPx()),
                end = Offset(size.width, 1.dp.toPx()),
                strokeWidth = 1.5.dp.toPx()
            )
        }
        .border(borderWidth, resolvedBorder, shape)

    if (onClick != null) {
        cardModifier = cardModifier.clickable(onClick = onClick)
    }

    Column(modifier = cardModifier, content = content)
}

/**
 * 3D 立體漸層篩選晶片（星等與 12 大醫療科別共用）：
 * 具備凸起漸層感與明確選中對比度。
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
        cornerRadius = 12.dp,
        minHeight = 40.dp,
        depth = 3.dp,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * 底部立體主功能表分頁項目定義
 */
data class BottomNavTabSpec(
    val label: String,
    val icon: ImageVector
)

/**
 * 最下方立體主功能表：
 * 三顆嚴格等寬（weight(1f)）、大字（15~16sp 粗體）、大圖示（28~30dp）的實體感 3D 漸層按鈕。
 */
@Composable
fun Bottom3DNavBar(
    items: List<BottomNavTabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.navBarBg)
            .navigationBarsPadding()
    ) {
        // 頂部立體分隔高光條
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(palette.navBarTopBorder)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val isPressed by interactionSource.collectIsPressedAsState()
                val depth = 4.dp
                val pressOffset by animateDpAsState(
                    targetValue = if (isPressed) (depth - 1.dp) else 0.dp,
                    animationSpec = tween(durationMillis = 70),
                    label = "nav3d_press"
                )
                val shadowElev by animateDpAsState(
                    targetValue = if (isPressed) 1.dp else if (selected) 8.dp else 4.dp,
                    animationSpec = tween(durationMillis = 70),
                    label = "nav3d_shadow"
                )

                val startColor = if (selected) palette.primaryGradientStart else palette.secondaryBtnStart
                val endColor = if (selected) palette.primaryGradientEnd else palette.secondaryBtnEnd
                val edgeColor = if (selected) palette.primaryEdge else palette.secondaryBtnEdge
                val fgColor = if (selected) palette.onPrimary else palette.text
                val borderColor = if (selected) {
                    if (palette.isLight) palette.primaryEdge.copy(alpha = 0.5f) else palette.primary
                } else {
                    palette.border
                }
                val shape = RoundedCornerShape(16.dp)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .shadow(
                            elevation = shadowElev,
                            shape = shape,
                            ambientColor = palette.shadowColor,
                            spotColor = palette.shadowColor
                        )
                        .clip(shape)
                        .background(edgeColor, shape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            role = Role.Tab,
                            onClick = { onSelect(index) }
                        ),
                    propagateMinConstraints = true
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = pressOffset, bottom = (depth - pressOffset).coerceAtLeast(0.dp))
                            .clip(shape)
                            .background(Brush.verticalGradient(listOf(startColor, endColor)))
                            .drawBehind {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (selected) 0.24f else 0.16f),
                                            Color.Transparent
                                        ),
                                        startY = 0f,
                                        endY = size.height * 0.5f
                                    )
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = if (selected) 0.55f else 0.45f),
                                    start = Offset(0f, 1.dp.toPx()),
                                    end = Offset(size.width, 1.dp.toPx()),
                                    strokeWidth = 1.6.dp.toPx()
                                )
                            }
                            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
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
                                        .width(28.dp)
                                        .height(3.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(fgColor.copy(alpha = 0.90f))
                                )
                                Spacer(Modifier.height(3.dp))
                            }
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = fgColor,
                                modifier = Modifier.size(if (selected) 30.dp else 28.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = fgColor,
                                fontSize = if (selected) 16.sp else 15.sp,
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
}

private data class ButtonVisualColors(
    val start: Color,
    val end: Color,
    val edge: Color,
    val content: Color,
    val border: Color
)

/**
 * 滾輪轉盤式（Wheel Dial）時間選擇器（精簡防誤觸版）：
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
            // 中間選中列圓角底帶（精簡比例）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceSoft)
                    .border(1.dp, palette.border.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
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
            .clip(RoundedCornerShape(12.dp))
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
