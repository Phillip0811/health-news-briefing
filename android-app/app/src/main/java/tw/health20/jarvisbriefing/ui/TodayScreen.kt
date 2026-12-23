package tw.health20.jarvisbriefing.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.R
import tw.health20.jarvisbriefing.data.DEFAULT_DEPARTMENTS
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.DepartmentItem
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.PlaybackUiState
import tw.health20.jarvisbriefing.data.SavedTopicItem
import tw.health20.jarvisbriefing.ui.components.Button3DVariant
import tw.health20.jarvisbriefing.ui.components.Elevated3DCard
import tw.health20.jarvisbriefing.ui.components.Filter3DChip
import tw.health20.jarvisbriefing.ui.components.Gradient3DButton
import tw.health20.jarvisbriefing.ui.theme.AppThemeMode
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette

/**
 * 主畫面：今日健康新聞晨報清單
 * - 最上方顯示 LOGO ＋「健人晨報」＋ 四種護眼配色快切
 * - 依星等與 12 大醫療科別篩選
 * - 每則新聞下方為大按鈕「☐ 收入題庫／☑ 已收入題庫」＋「科別分類下拉選單」
 */
@Composable
fun TodayScreen(
    briefing: DailyBriefing?,
    isLoading: Boolean,
    errorMessage: String?,
    refreshNotice: String?,
    playbackState: PlaybackUiState,
    savedTopicMap: Map<String, SavedTopicItem>,
    themeMode: AppThemeMode,
    onCycleTheme: () -> Unit,
    onRefresh: () -> Unit,
    onPlayMorning: () -> Unit,
    onTogglePause: () -> Unit,
    onStopPlayback: () -> Unit,
    onToggleTopicBank: (article: NewsArticle, deptId: Int, deptName: String) -> Unit,
    onUpdateTopicDepartment: (link: String, deptId: Int, deptName: String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val palette = LocalAppPalette.current
    var minStars by remember { mutableIntStateOf(1) }
    var selectedDeptFilterId by remember { mutableIntStateOf(0) } // 0 = 全部科別

    val departments = remember(briefing) {
        val list = briefing?.departments.orEmpty()
        if (list.isNotEmpty()) list else DEFAULT_DEPARTMENTS
    }

    val filteredArticles = remember(briefing, minStars, selectedDeptFilterId) {
        briefing?.articles.orEmpty().filter { art ->
            val passStar = art.stars >= minStars
            val passDept = (selectedDeptFilterId == 0) || (art.suggestedDepartmentId == selectedDeptFilterId)
            passStar && passDept
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 頂部標題＋播報控制卡
        item {
            BriefingHeaderCard(
                briefing = briefing,
                isLoading = isLoading,
                playbackState = playbackState,
                themeMode = themeMode,
                onCycleTheme = onCycleTheme,
                onRefresh = onRefresh,
                onPlayMorning = onPlayMorning,
                onTogglePause = onTogglePause,
                onStopPlayback = onStopPlayback
            )
        }

        if (refreshNotice != null) {
            item {
                Elevated3DCard(
                    borderColor = palette.primary,
                    borderWidth = 1.5.dp,
                    cornerRadius = 14.dp,
                    elevation = 5.dp,
                    gradientColors = listOf(palette.primaryDim, palette.card),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = refreshNotice,
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (errorMessage != null) {
            item {
                Elevated3DCard(
                    borderColor = palette.red,
                    borderWidth = 1.5.dp,
                    cornerRadius = 14.dp,
                    elevation = 5.dp,
                    gradientColors = if (palette.isLight) {
                        listOf(Color(0xFFFEE2E2), Color(0xFFFECACA))
                    } else {
                        listOf(Color(0xFF3A181D), Color(0xFF261014))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = if (palette.isLight) Color(0xFF991B1B) else Color(0xFFFECACA),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // 星等立體漸層篩選列
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val starOptions = listOf(1 to "全部", 5 to "★ 5星", 4 to "4星+", 3 to "3星+")
                items(starOptions) { (value, label) ->
                    Filter3DChip(
                        selected = minStars == value,
                        label = label,
                        onClick = { minStars = value }
                    )
                }
            }
        }

        // 12 大醫療科別立體漸層篩選列
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Filter3DChip(
                        selected = selectedDeptFilterId == 0,
                        label = "全部科別",
                        onClick = { selectedDeptFilterId = 0 }
                    )
                }
                items(departments) { dept ->
                    Filter3DChip(
                        selected = selectedDeptFilterId == dept.id,
                        label = "${dept.id} ${dept.name}",
                        onClick = { selectedDeptFilterId = dept.id }
                    )
                }
            }
        }

        if (isLoading && briefing == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = palette.primary)
                }
            }
        } else if (filteredArticles.isEmpty()) {
            item {
                Elevated3DCard(
                    cornerRadius = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "目前篩選條件下沒有符合的新聞，請放寬星等或科別，或按「更新」。",
                        color = palette.textMuted,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(filteredArticles, key = { it.link }) { article ->
                val savedItem = savedTopicMap[article.link]
                NewsArticleCard(
                    article = article,
                    departments = departments,
                    isSaved = savedItem != null,
                    currentDeptId = savedItem?.deptId ?: article.suggestedDepartmentId,
                    onOpenUrl = { onOpenUrl(article.link) },
                    onToggleSave = { deptId, deptName ->
                        onToggleTopicBank(article, deptId, deptName)
                    },
                    onChangeDepartment = { deptId, deptName ->
                        if (savedItem != null) {
                            onUpdateTopicDepartment(article.link, deptId, deptName)
                        }
                    }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun BriefingHeaderCard(
    briefing: DailyBriefing?,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    themeMode: AppThemeMode,
    onCycleTheme: () -> Unit,
    onRefresh: () -> Unit,
    onPlayMorning: () -> Unit,
    onTogglePause: () -> Unit,
    onStopPlayback: () -> Unit
) {
    val palette = LocalAppPalette.current

    Elevated3DCard(
        borderColor = palette.clayRim.copy(alpha = if (palette.isLight) 0.9f else 0.35f),
        borderWidth = 2.dp,
        cornerRadius = 28.dp,
        elevation = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_logo),
                        contentDescription = "健人晨報 LOGO",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .shadow(
                                elevation = 9.dp,
                                shape = RoundedCornerShape(18.dp),
                                ambientColor = palette.clayOuterShadow.copy(alpha = 0.55f),
                                spotColor = palette.clayOuterShadow.copy(alpha = 0.65f)
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .border(2.5.dp, palette.clayRim.copy(alpha = 0.92f), RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "健人晨報",
                        color = palette.text,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Gradient3DButton(
                        onClick = onCycleTheme,
                        variant = Button3DVariant.SECONDARY,
                        cornerRadius = 11.dp,
                        minHeight = 40.dp,
                        depth = 3.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(themeMode.shortLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Gradient3DButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        variant = Button3DVariant.SECONDARY,
                        cornerRadius = 11.dp,
                        minHeight = 40.dp,
                        depth = 3.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (isLoading) "更新中…" else "🔄 更新", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            if (briefing != null) {
                val fallbackTag = if (briefing.isCachedFallback) "（離線快取）" else ""
                Text(
                    text = "${briefing.date} ${briefing.weekday}$fallbackTag",
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                val infoLine = buildString {
                    if (briefing.solarTerm.isNotBlank()) {
                        val termText = if (briefing.solarTerm.contains("節氣")) {
                            briefing.solarTerm
                        } else {
                            "節氣：${briefing.solarTerm}"
                        }
                        append("$termText  ·  ")
                    }
                    append("共 ${briefing.totalCount} 則")
                    if (briefing.updatedDisplay.isNotBlank()) append("  ·  更新 ${briefing.updatedDisplay}")
                }
                Text(text = infoLine, color = palette.textMuted, fontSize = 15.sp)
                if (briefing.weatherSummary.isNotBlank()) {
                    Text(
                        text = "天氣：${briefing.weatherSummary}",
                        color = palette.textMuted,
                        fontSize = 15.sp
                    )
                }
            } else {
                Text(
                    text = "尚未載入晨報資料",
                    color = palette.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.border.copy(alpha = 0.55f))
            )
            Spacer(Modifier.height(12.dp))

            Text(
                text = "狀態：${playbackState.statusNote}",
                color = if (playbackState.isPlaying) palette.primary else palette.textMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!playbackState.isPlaying) {
                    Gradient3DButton(
                        onClick = onPlayMorning,
                        variant = Button3DVariant.PRIMARY,
                        cornerRadius = 14.dp,
                        minHeight = 54.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "▶ 播放今日語音晨報",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Gradient3DButton(
                        onClick = onTogglePause,
                        variant = Button3DVariant.PRIMARY,
                        cornerRadius = 14.dp,
                        minHeight = 54.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (playbackState.isPaused) "▶ 繼續" else "⏸ 暫停",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Gradient3DButton(
                        onClick = onStopPlayback,
                        variant = Button3DVariant.DANGER,
                        cornerRadius = 14.dp,
                        minHeight = 54.dp
                    ) {
                        Text("⏹ 停止", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * 新聞卡片：
 * 底部配備大型「☐ 收入題庫／☑ 已收入題庫」按鈕 ＋「8 大科別分類選單」
 */
@Composable
fun NewsArticleCard(
    article: NewsArticle,
    departments: List<DepartmentItem>,
    isSaved: Boolean,
    currentDeptId: Int,
    onOpenUrl: () -> Unit,
    onToggleSave: (deptId: Int, deptName: String) -> Unit,
    onChangeDepartment: (deptId: Int, deptName: String) -> Unit
) {
    val palette = LocalAppPalette.current
    var selectedDeptId by remember(article.link, currentDeptId) { mutableIntStateOf(currentDeptId) }
    var menuExpanded by remember { mutableStateOf(false) }

    val selectedDept = remember(selectedDeptId, departments) {
        departments.find { it.id == selectedDeptId } ?: departments.first()
    }

    Elevated3DCard(
        isSaved = isSaved,
        elevation = if (isSaved) 8.dp else 5.dp,
        cornerRadius = 16.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val starsStr = "★".repeat(article.stars.coerceIn(1, 5)) +
                    "☆".repeat((5 - article.stars).coerceIn(0, 5))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.starPillBg)
                        .border(1.dp, palette.clayRim.copy(alpha = if (palette.isLight) 0.85f else 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$starsStr  ${article.stars}星",
                        color = palette.amber,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.pillBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "#${article.rank}",
                        color = palette.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (article.isFollowup || article.academicCapped) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (article.isFollowup) {
                        Text(
                            text = "🔄 後續最新進展",
                            color = palette.orange,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (article.academicCapped) {
                        Text(
                            text = "學術封頂3星",
                            color = palette.textMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = article.titleZh,
                color = palette.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUrl)
            )

            if ((article.lang == "en" || article.lang == "ja") && article.titleOriginal.isNotBlank() && article.titleOriginal != article.titleZh) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = article.titleOriginal,
                    color = palette.enSubtitle,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenUrl)
                )
            }

            if (article.summary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = article.summary,
                    color = palette.textMuted,
                    fontSize = 16.sp,
                    lineHeight = 23.sp
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = article.source,
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = article.publishedDisplay,
                    color = palette.textMuted,
                    fontSize = 14.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            // 兩顆立體漸層大按鈕並排：左側「收入題庫 / 已收入題庫」、右側「科別分類下拉選單」
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Gradient3DButton(
                    onClick = { onToggleSave(selectedDept.id, selectedDept.name) },
                    variant = if (isSaved) Button3DVariant.SUCCESS else Button3DVariant.SECONDARY,
                    cornerRadius = 13.dp,
                    minHeight = 52.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isSaved) "☑ 已收入題庫" else "☐ 收入題庫",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Box(modifier = Modifier.weight(1.1f)) {
                    Gradient3DButton(
                        onClick = { menuExpanded = true },
                        variant = Button3DVariant.SECONDARY,
                        cornerRadius = 13.dp,
                        minHeight = 52.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${selectedDept.id} ${selectedDept.name}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "選擇科別",
                            tint = palette.text
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        departments.forEach { dept ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${dept.id} ${dept.name}",
                                        fontSize = 16.sp,
                                        fontWeight = if (dept.id == selectedDept.id) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    selectedDeptId = dept.id
                                    menuExpanded = false
                                    onChangeDepartment(dept.id, dept.name)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
