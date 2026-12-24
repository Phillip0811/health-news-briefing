package tw.health20.jarvisbriefing.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.R
import tw.health20.jarvisbriefing.data.DEFAULT_DEPARTMENTS
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.DepartmentItem
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.PlaybackMode
import tw.health20.jarvisbriefing.data.PlaybackUiState
import tw.health20.jarvisbriefing.data.SavedTopicItem
import tw.health20.jarvisbriefing.data.TimelineLookupResult
import tw.health20.jarvisbriefing.data.TimelinePhase
import tw.health20.jarvisbriefing.data.findSegmentByRank
import tw.health20.jarvisbriefing.data.findTimelinePosition
import tw.health20.jarvisbriefing.data.isTimelineCompatible
import tw.health20.jarvisbriefing.ui.components.Button3DVariant
import tw.health20.jarvisbriefing.ui.components.Elevated3DCard
import tw.health20.jarvisbriefing.ui.components.Filter3DChip
import tw.health20.jarvisbriefing.ui.components.Gradient3DButton
import tw.health20.jarvisbriefing.ui.theme.AppThemeMode
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette
import kotlin.math.roundToLong

private val SPEED_STEPS = listOf(0.9f, 1.0f, 1.15f, 1.25f, 1.4f)

/**
 * 主畫面：今日健康新聞晨報清單
 * - 最上方顯示 LOGO ＋「健人晨報」＋ 配色快切 ＋ 語音播報控制與進度條
 * - 依真實時間對照表同步亮起並平滑捲動到「播報中」卡片，支援單則跳播與手動滑動暫停跟隨
 * - 依星等與 12 大醫療科別篩選，每則新聞下方提供「☐ 收入題庫／☑ 已收入題庫」＋「科別分類下拉選單」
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
    onSeekToMs: (Long) -> Unit = {},
    onSkipBackward: () -> Unit = {},
    onSkipForward: () -> Unit = {},
    onChangeSpeed: (Float) -> Unit = {},
    onToggleTopicBank: (article: NewsArticle, deptId: Int, deptName: String) -> Unit,
    onUpdateTopicDepartment: (link: String, deptId: Int, deptName: String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalAppPalette.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var minStars by remember { mutableIntStateOf(1) }
    var selectedDeptFilterId by remember { mutableIntStateOf(0) } // 0 = 全部科別
    var jumpNotice by remember { mutableStateOf<String?>(null) }

    // 偵測無障礙 TalkBack 觸控探索，開啟時暫停自動捲動以免干擾焦點
    var isTalkBackEnabled by remember { mutableStateOf(checkTalkBackEnabled(context)) }
    var resumeNonce by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isTalkBackEnabled = checkTalkBackEnabled(context)
                resumeNonce += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    // 嚴格驗證時間表與目前晨報／播放音檔同版；不同版或不存在即完全降級為一般播放
    val validTimeline = remember(
        briefing?.timeline,
        briefing?.date,
        briefing?.timelineGeneratedAt,
        playbackState.playingDate,
        playbackState.playingTimelineGeneratedAt,
        playbackState.isPlaying
    ) {
        val tl = briefing?.timeline
        val checkPlayingDate = if (playbackState.isPlaying && !playbackState.isIntroPhase) {
            playbackState.playingDate
        } else {
            ""
        }
        val checkPlayingGen = if (playbackState.isPlaying && !playbackState.isIntroPhase) {
            playbackState.playingTimelineGeneratedAt
        } else {
            ""
        }
        if (
            isTimelineCompatible(
                timeline = tl,
                briefingDate = briefing?.date.orEmpty(),
                briefingTimelineGeneratedAt = briefing?.timelineGeneratedAt.orEmpty(),
                playingDate = checkPlayingDate,
                playingTimelineGeneratedAt = checkPlayingGen
            )
        ) tl else null
    }

    val timelineLookup = remember(
        playbackState.isPlaying,
        playbackState.mode,
        playbackState.isIntroPhase,
        playbackState.positionMs,
        validTimeline
    ) {
        when {
            !playbackState.isPlaying || playbackState.mode != PlaybackMode.MP3 ->
                TimelineLookupResult(TimelinePhase.NONE, null)
            playbackState.isIntroPhase ->
                TimelineLookupResult(TimelinePhase.INTRO, null)
            validTimeline != null ->
                findTimelinePosition(validTimeline, playbackState.positionMs)
            else ->
                TimelineLookupResult(TimelinePhase.NONE, null)
        }
    }

    val activeRank = timelineLookup.activeRank
    val isIntroActive = playbackState.isPlaying &&
        (playbackState.isIntroPhase || timelineLookup.phase == TimelinePhase.INTRO)
    val activeArticlePos = remember(filteredArticles, activeRank) {
        if (activeRank == null) -1 else filteredArticles.indexOfFirst { it.rank == activeRank }
    }
    val isActiveHiddenByFilter = activeRank != null && activeArticlePos < 0

    // 計算「新聞卡片列表」前方的固定 item 數量，確保 animateScrollToItem 精準對齊
    val hasFilterNotice = isActiveHiddenByFilter
    val itemsBeforeArticles = 1 +
        (if (refreshNotice != null) 1 else 0) +
        (if (errorMessage != null) 1 else 0) +
        (if (jumpNotice != null) 1 else 0) +
        (if (hasFilterNotice) 1 else 0) +
        2 // 星等列 + 科別列

    // 手動滑動暫停自動跟隨 8 秒
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    var manualFollowPaused by remember { mutableStateOf(false) }
    var dragPauseToken by remember { mutableIntStateOf(0) }
    var lastScrolledRank by remember { mutableIntStateOf(-1) }
    var lastHandledResumeNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(isUserDragging) {
        if (isUserDragging && activeRank != null) {
            manualFollowPaused = true
            dragPauseToken += 1
        }
    }

    LaunchedEffect(dragPauseToken, manualFollowPaused) {
        if (manualFollowPaused && dragPauseToken > 0) {
            delay(8_000L)
            manualFollowPaused = false
        }
    }

    // 停止播放時重設狀態
    LaunchedEffect(playbackState.isPlaying) {
        if (!playbackState.isPlaying) {
            lastScrolledRank = -1
            manualFollowPaused = false
        }
    }

    // 僅在 activeRank 改變或從背景/旋轉恢復時平滑捲動到畫面中央附近
    LaunchedEffect(activeRank, activeArticlePos, manualFollowPaused, isTalkBackEnabled, resumeNonce) {
        val rank = activeRank ?: return@LaunchedEffect
        if (activeArticlePos < 0) return@LaunchedEffect
        if (manualFollowPaused || isTalkBackEnabled) return@LaunchedEffect

        val resumed = resumeNonce != lastHandledResumeNonce
        if (rank != lastScrolledRank || resumed) {
            lastHandledResumeNonce = resumeNonce
            lastScrolledRank = rank
            val targetLazyIndex = itemsBeforeArticles + activeArticlePos
            val viewportH = listState.layoutInfo.viewportSize.height
            val centerOffset = if (viewportH > 0) -(viewportH / 3) else 0
            runCatching {
                listState.animateScrollToItem(index = targetLazyIndex, scrollOffset = centerOffset)
            }
        }
    }

    // 自動清除跳播提示
    LaunchedEffect(jumpNotice) {
        if (jumpNotice != null) {
            delay(4_500L)
            jumpNotice = null
        }
    }

    fun scrollToActiveArticleNow() {
        val rank = activeRank ?: return
        if (activeArticlePos < 0) return
        manualFollowPaused = false
        lastScrolledRank = rank
        val targetLazyIndex = itemsBeforeArticles + activeArticlePos
        val viewportH = listState.layoutInfo.viewportSize.height
        val centerOffset = if (viewportH > 0) -(viewportH / 3) else 0
        scope.launch {
            runCatching {
                listState.animateScrollToItem(index = targetLazyIndex, scrollOffset = centerOffset)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = if (activeRank != null && (manualFollowPaused || isTalkBackEnabled)) 78.dp else 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 頂部標題＋播報控制卡
            item {
                BriefingHeaderCard(
                    briefing = briefing,
                    isLoading = isLoading,
                    playbackState = playbackState,
                    activeRank = activeRank,
                    isIntroActive = isIntroActive,
                    themeMode = themeMode,
                    onCycleTheme = onCycleTheme,
                    onRefresh = onRefresh,
                    onPlayMorning = onPlayMorning,
                    onTogglePause = onTogglePause,
                    onStopPlayback = onStopPlayback,
                    onSeekToMs = onSeekToMs,
                    onSkipBackward = onSkipBackward,
                    onSkipForward = onSkipForward,
                    onChangeSpeed = onChangeSpeed
                )
            }

            if (refreshNotice != null) {
                item {
                    Elevated3DCard(
                        borderColor = palette.primary,
                        borderWidth = 1.8.dp,
                        cornerRadius = 22.dp,
                        elevation = 6.dp,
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
                        borderWidth = 1.8.dp,
                        cornerRadius = 22.dp,
                        elevation = 6.dp,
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

            if (jumpNotice != null) {
                item {
                    Elevated3DCard(
                        borderColor = palette.orange,
                        borderWidth = 1.8.dp,
                        cornerRadius = 22.dp,
                        elevation = 6.dp,
                        gradientColors = listOf(palette.card, palette.surfaceSoft),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = jumpNotice!!,
                            color = palette.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // 若目前播報中的則數不在篩選結果內，只提示不清空篩選、不強迫捲動
            if (isActiveHiddenByFilter && activeRank != null) {
                item {
                    Elevated3DCard(
                        borderColor = palette.primary.copy(alpha = 0.7f),
                        borderWidth = 1.8.dp,
                        cornerRadius = 22.dp,
                        elevation = 6.dp,
                        gradientColors = listOf(palette.primaryDim, palette.card),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🔊 播報中：第 $activeRank 則（目前篩選未顯示此則）",
                            color = palette.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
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
                        cornerRadius = 24.dp,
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
                    val isNowPlaying = activeRank != null && article.rank == activeRank
                    val jumpSegment = remember(validTimeline, article.rank) {
                        findSegmentByRank(validTimeline, article.rank)
                    }
                    NewsArticleCard(
                        article = article,
                        departments = departments,
                        isSaved = savedItem != null,
                        isNowPlaying = isNowPlaying,
                        canJumpPlay = jumpSegment != null,
                        currentDeptId = savedItem?.deptId ?: article.suggestedDepartmentId,
                        onOpenUrl = { onOpenUrl(article.link) },
                        onJumpPlay = {
                            if (jumpSegment != null) {
                                jumpNotice = null
                                manualFollowPaused = false
                                lastScrolledRank = article.rank
                                onSeekToMs(jumpSegment.startMs)
                            } else if (validTimeline == null) {
                                jumpNotice = "目前尚無今日同版時間對照表，暫無法跳轉至指定則數。"
                            } else {
                                jumpNotice = "第 ${article.rank} 則不在今日語音播報範圍內（僅播報前 ${briefing?.audioTopN ?: 60} 則）。"
                            }
                        },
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

        // 手動滑動暫停跟隨（或 TalkBack 開啟）時顯示「回到播報中」懸浮按鈕
        if (activeRank != null && activeArticlePos >= 0 && (manualFollowPaused || isTalkBackEnabled)) {
            Gradient3DButton(
                onClick = { scrollToActiveArticleNow() },
                variant = Button3DVariant.PRIMARY,
                cornerRadius = 999.dp,
                minHeight = 46.dp,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    text = "🎯 回到播報中（第 $activeRank 則）",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun BriefingHeaderCard(
    briefing: DailyBriefing?,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    activeRank: Int?,
    isIntroActive: Boolean,
    themeMode: AppThemeMode,
    onCycleTheme: () -> Unit,
    onRefresh: () -> Unit,
    onPlayMorning: () -> Unit,
    onTogglePause: () -> Unit,
    onStopPlayback: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSkipBackward: () -> Unit,
    onSkipForward: () -> Unit,
    onChangeSpeed: (Float) -> Unit
) {
    val palette = LocalAppPalette.current
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragRatio by remember { mutableFloatStateOf(0f) }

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "狀態：${playbackState.statusNote}",
                    color = if (playbackState.isPlaying) palette.primary else palette.textMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isIntroActive) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.pillBg)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "🎵 開場中",
                            color = palette.primary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else if (activeRank != null) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.primaryDim)
                            .border(1.dp, palette.primary.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "🔊 第 $activeRank 則",
                            color = palette.primary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // 播放進度條、前後 15 秒與倍速控制（僅於 MP3 主體播報時顯示）
            if (playbackState.isPlaying && playbackState.mode == PlaybackMode.MP3 && !playbackState.isIntroPhase && playbackState.durationMs > 0L) {
                Spacer(Modifier.height(6.dp))
                val durationMs = playbackState.durationMs
                val actualRatio = (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val displayRatio = if (isDraggingSlider) dragRatio else actualRatio
                val displayMs = (displayRatio * durationMs).roundToLong()

                Slider(
                    value = displayRatio,
                    onValueChange = { value ->
                        isDraggingSlider = true
                        dragRatio = value
                    },
                    onValueChangeFinished = {
                        val targetMs = (dragRatio * durationMs).roundToLong().coerceIn(0L, durationMs)
                        isDraggingSlider = false
                        onSeekToMs(targetMs)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = palette.primary,
                        activeTrackColor = palette.primary,
                        inactiveTrackColor = palette.surfaceSoft
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatMs(displayMs),
                        color = palette.textMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Gradient3DButton(
                            onClick = onSkipBackward,
                            variant = Button3DVariant.SECONDARY,
                            cornerRadius = 999.dp,
                            minHeight = 32.dp,
                            depth = 2.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text("-15s", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Gradient3DButton(
                            onClick = onSkipForward,
                            variant = Button3DVariant.SECONDARY,
                            cornerRadius = 999.dp,
                            minHeight = 32.dp,
                            depth = 2.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text("+15s", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        val nextSpeed = nextSpeedOption(playbackState.speed)
                        Gradient3DButton(
                            onClick = { onChangeSpeed(nextSpeed) },
                            variant = Button3DVariant.SECONDARY,
                            cornerRadius = 999.dp,
                            minHeight = 32.dp,
                            depth = 2.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${String.format("%.2g", playbackState.speed)}x",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Text(
                        text = formatMs(durationMs),
                        color = palette.textMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!playbackState.isPlaying) {
                    Gradient3DButton(
                        onClick = onPlayMorning,
                        variant = Button3DVariant.PRIMARY,
                        cornerRadius = 22.dp,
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
                        cornerRadius = 22.dp,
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
                        cornerRadius = 22.dp,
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
 * 播報中時自動高亮並標示「播報中」（含無障礙 stateDescription）；
 * 頂部提供「🔊」跳播入口（不影響點擊標題開啟原文）。
 */
@Composable
fun NewsArticleCard(
    article: NewsArticle,
    departments: List<DepartmentItem>,
    isSaved: Boolean,
    isNowPlaying: Boolean = false,
    canJumpPlay: Boolean = false,
    currentDeptId: Int,
    onOpenUrl: () -> Unit,
    onJumpPlay: () -> Unit = {},
    onToggleSave: (deptId: Int, deptName: String) -> Unit,
    onChangeDepartment: (deptId: Int, deptName: String) -> Unit
) {
    val palette = LocalAppPalette.current
    var selectedDeptId by remember(article.link, currentDeptId) { mutableIntStateOf(currentDeptId) }
    var menuExpanded by remember { mutableStateOf(false) }

    val selectedDept = remember(selectedDeptId, departments) {
        departments.find { it.id == selectedDeptId } ?: departments.first()
    }

    val cardModifier = Modifier
        .fillMaxWidth()
        .semantics {
            if (isNowPlaying) {
                stateDescription = "播報中"
            }
        }

    Elevated3DCard(
        isSaved = isSaved && !isNowPlaying,
        borderColor = if (isNowPlaying) palette.primary else null,
        borderWidth = if (isNowPlaying) 2.6.dp else if (isSaved) 2.2.dp else 1.8.dp,
        elevation = if (isNowPlaying) 14.dp else if (isSaved) 12.dp else 9.dp,
        gradientColors = if (isNowPlaying) listOf(palette.primaryDim, palette.card) else null,
        cornerRadius = 26.dp,
        modifier = cardModifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val starsStr = "★".repeat(article.stars.coerceIn(1, 5)) +
                        "☆".repeat((5 - article.stars).coerceIn(0, 5))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.starPillBg)
                            .border(
                                1.dp,
                                palette.clayRim.copy(alpha = if (palette.isLight) 0.85f else 0.25f),
                                RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$starsStr  ${article.stars}星",
                            color = palette.amber,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (isNowPlaying) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.primary)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "🔊 播報中",
                                color = palette.onPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (canJumpPlay) palette.primaryDim else palette.pillBg)
                            .clickable(onClick = onJumpPlay)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isNowPlaying) "🎵" else "🔊",
                            fontSize = 13.sp,
                            color = if (canJumpPlay) palette.primary else palette.textMuted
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

            // 兩顆黏土大按鈕並排：左側「收入題庫 / 已收入題庫」、右側「科別分類下拉選單」
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Gradient3DButton(
                    onClick = { onToggleSave(selectedDept.id, selectedDept.name) },
                    variant = if (isSaved) Button3DVariant.SUCCESS else Button3DVariant.SECONDARY,
                    cornerRadius = 20.dp,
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
                        cornerRadius = 20.dp,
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

private fun checkTalkBackEnabled(context: Context): Boolean {
    return runCatching {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        am?.isTouchExplorationEnabled == true
    }.getOrDefault(false)
}

private fun nextSpeedOption(current: Float): Float {
    val idx = SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - current) < 0.04f }
    return if (idx >= 0) SPEED_STEPS[(idx + 1) % SPEED_STEPS.size] else 1.0f
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
