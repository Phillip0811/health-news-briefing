package tw.health20.jarvisbriefing.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.R
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.PlaybackUiState
import tw.health20.jarvisbriefing.ui.theme.JarvisAmber
import tw.health20.jarvisbriefing.ui.theme.JarvisBg
import tw.health20.jarvisbriefing.ui.theme.JarvisBorder
import tw.health20.jarvisbriefing.ui.theme.JarvisCard
import tw.health20.jarvisbriefing.ui.theme.JarvisCardReported
import tw.health20.jarvisbriefing.ui.theme.JarvisCyan
import tw.health20.jarvisbriefing.ui.theme.JarvisCyanDim
import tw.health20.jarvisbriefing.ui.theme.JarvisGreen
import tw.health20.jarvisbriefing.ui.theme.JarvisOrange
import tw.health20.jarvisbriefing.ui.theme.JarvisText
import tw.health20.jarvisbriefing.ui.theme.JarvisTextMuted

/**
 * 主畫面：今日健康新聞晨報清單
 * - 頂部 Jarvis 語音播報控制台
 * - 依星等與 8 大醫療科別篩選
 * - 標題點擊以瀏覽器開啟原文；每則提供「朗讀這則」、「收藏」、「已報導」
 */
@Composable
fun TodayScreen(
    briefing: DailyBriefing?,
    isLoading: Boolean,
    errorMessage: String?,
    playbackState: PlaybackUiState,
    favoriteLinks: Set<String>,
    reportedLinks: Set<String>,
    onRefresh: () -> Unit,
    onPlayMorning: () -> Unit,
    onTogglePause: () -> Unit,
    onStopPlayback: () -> Unit,
    onSpeakArticle: (NewsArticle) -> Unit,
    onToggleFavorite: (NewsArticle) -> Unit,
    onToggleReported: (NewsArticle) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var minStars by remember { mutableIntStateOf(1) }
    var selectedDeptId by remember { mutableIntStateOf(0) } // 0 = 全部科別

    val filteredArticles = remember(briefing, minStars, selectedDeptId) {
        briefing?.articles.orEmpty().filter { art ->
            val passStar = art.stars >= minStars
            val passDept = (selectedDeptId == 0) || (art.suggestedDepartmentId == selectedDeptId)
            passStar && passDept
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Jarvis 儀表板與播報控制卡
        item {
            JarvisHeaderCard(
                briefing = briefing,
                isLoading = isLoading,
                playbackState = playbackState,
                onRefresh = onRefresh,
                onPlayMorning = onPlayMorning,
                onTogglePause = onTogglePause,
                onStopPlayback = onStopPlayback
            )
        }

        if (errorMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B1418)),
                    border = BorderStroke(1.dp, Color(0xFF7F1D1D)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = Color(0xFFFECACA),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // 星等篩選列
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val starOptions = listOf(1 to "全部", 5 to "★ 5星", 4 to "4星+", 3 to "3星+")
                items(starOptions) { (value, label) ->
                    FilterChip(
                        selected = minStars == value,
                        onClick = { minStars = value },
                        label = { Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = JarvisCyanDim,
                            selectedLabelColor = JarvisCyan
                        )
                    )
                }
            }
        }

        // 8 大醫療科別篩選列
        if (briefing != null && briefing.departments.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedDeptId == 0,
                            onClick = { selectedDeptId = 0 },
                            label = { Text("全部科別", fontSize = 14.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = JarvisCyanDim,
                                selectedLabelColor = JarvisCyan
                            )
                        )
                    }
                    items(briefing.departments) { dept ->
                        FilterChip(
                            selected = selectedDeptId == dept.id,
                            onClick = { selectedDeptId = dept.id },
                            label = { Text("${dept.id} ${dept.name}", fontSize = 14.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = JarvisCyanDim,
                                selectedLabelColor = JarvisCyan
                            )
                        )
                    }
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
                    CircularProgressIndicator(color = JarvisCyan)
                }
            }
        } else if (filteredArticles.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = JarvisCard),
                    border = BorderStroke(1.dp, JarvisBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "目前篩選條件下沒有符合的新聞，請放寬星等或科別，或按「更新資料」。",
                        color = JarvisTextMuted,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(filteredArticles, key = { it.link }) { article ->
                NewsArticleCard(
                    article = article,
                    isFavorite = favoriteLinks.contains(article.link),
                    isReported = reportedLinks.contains(article.link),
                    onOpenUrl = { onOpenUrl(article.link) },
                    onSpeak = { onSpeakArticle(article) },
                    onToggleFavorite = { onToggleFavorite(article) },
                    onToggleReported = { onToggleReported(article) }
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun JarvisHeaderCard(
    briefing: DailyBriefing?,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    onRefresh: () -> Unit,
    onPlayMorning: () -> Unit,
    onTogglePause: () -> Unit,
    onStopPlayback: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisCard),
        border = BorderStroke(1.dp, JarvisCyan.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(18.dp),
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
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "J.A.R.V.I.S. // 健人晨報",
                        color = JarvisCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(if (isLoading) "更新中…" else "🔄 更新資料", fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(6.dp))
            if (briefing != null) {
                val fallbackTag = if (briefing.isCachedFallback) "（離線快取）" else ""
                Text(
                    text = "${briefing.date} ${briefing.weekday}$fallbackTag",
                    color = JarvisText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                val infoLine = buildString {
                    if (briefing.solarTerm.isNotBlank()) append("節氣：${briefing.solarTerm}  ·  ")
                    append("共 ${briefing.totalCount} 則")
                    if (briefing.updatedDisplay.isNotBlank()) append("  ·  更新 ${briefing.updatedDisplay}")
                }
                Text(text = infoLine, color = JarvisTextMuted, fontSize = 15.sp)
                if (briefing.weatherSummary.isNotBlank()) {
                    Text(
                        text = "天氣：${briefing.weatherSummary}",
                        color = JarvisTextMuted,
                        fontSize = 15.sp
                    )
                }
            } else {
                Text(
                    text = "尚未載入晨報資料",
                    color = JarvisText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(JarvisBorder)
            )
            Spacer(Modifier.height(12.dp))

            // 播報控制區
            Text(
                text = "狀態：${playbackState.statusNote}",
                color = if (playbackState.isPlaying) JarvisCyan else JarvisTextMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!playbackState.isPlaying) {
                    Button(
                        onClick = onPlayMorning,
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = "▶ 播放今日語音晨報",
                            color = JarvisBg,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Button(
                        onClick = onTogglePause,
                        colors = ButtonDefaults.buttonColors(containerColor = JarvisCyanDim),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (playbackState.isPaused) "▶ 繼續" else "⏸ 暫停",
                            color = JarvisCyan,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = onStopPlayback,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("⏹ 停止", color = JarvisText, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun NewsArticleCard(
    article: NewsArticle,
    isFavorite: Boolean,
    isReported: Boolean,
    onOpenUrl: () -> Unit,
    onSpeak: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleReported: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isReported) JarvisCardReported else JarvisCard
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isFavorite) JarvisAmber.copy(alpha = 0.7f) else JarvisBorder
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 頂部：星等 ＋ 排名 ＋ 科別
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val starsStr = "★".repeat(article.stars.coerceIn(1, 5)) +
                    "☆".repeat((5 - article.stars).coerceIn(0, 5))
                Text(
                    text = "$starsStr  ${article.stars}星",
                    color = JarvisAmber,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "#${article.rank} · ${article.suggestedDepartmentId}.${article.suggestedDepartmentName}",
                    color = JarvisCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (article.isFollowup || article.academicCapped || isReported) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (article.isFollowup) {
                        Text(
                            text = "🔄 後續最新進展",
                            color = JarvisOrange,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (article.academicCapped) {
                        Text(
                            text = "學術封頂3星",
                            color = JarvisTextMuted,
                            fontSize = 13.sp
                        )
                    }
                    if (isReported) {
                        Text(
                            text = "✅ 已報導",
                            color = JarvisGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 標題（點擊用瀏覽器開啟原文）
            Text(
                text = article.titleZh,
                color = if (isReported) JarvisTextMuted else JarvisText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 28.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUrl)
            )

            // 英文新聞中英並陳
            if (article.lang == "en" && article.titleOriginal.isNotBlank() && article.titleOriginal != article.titleZh) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = article.titleOriginal,
                    color = Color(0xFF93C5FD),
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
                    color = JarvisTextMuted,
                    fontSize = 16.sp,
                    lineHeight = 23.sp
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "${article.source}  ·  ${article.publishedDisplay}",
                color = JarvisTextMuted,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSpeak,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("🔊 朗讀這則", fontSize = 14.sp, color = JarvisCyan)
                }

                OutlinedButton(
                    onClick = onToggleFavorite,
                    border = BorderStroke(
                        1.dp,
                        if (isFavorite) JarvisAmber else JarvisBorder
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isFavorite) "⭐ 已收藏" else "☆ 收藏",
                        fontSize = 14.sp,
                        color = if (isFavorite) JarvisAmber else JarvisText
                    )
                }

                OutlinedButton(
                    onClick = onToggleReported,
                    border = BorderStroke(
                        1.dp,
                        if (isReported) JarvisGreen else JarvisBorder
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isReported) "✅ 已報導" else "標記已報導",
                        fontSize = 14.sp,
                        color = if (isReported) JarvisGreen else JarvisText
                    )
                }
            }
        }
    }
}
