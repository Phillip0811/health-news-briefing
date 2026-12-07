package tw.health20.jarvisbriefing.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.ui.theme.JarvisBg
import tw.health20.jarvisbriefing.ui.theme.JarvisBorder
import tw.health20.jarvisbriefing.ui.theme.JarvisCard
import tw.health20.jarvisbriefing.ui.theme.JarvisCyan
import tw.health20.jarvisbriefing.ui.theme.JarvisCyanDim
import tw.health20.jarvisbriefing.ui.theme.JarvisText
import tw.health20.jarvisbriefing.ui.theme.JarvisTextMuted

/**
 * 歷史紀錄與收藏清單分頁：
 * - 瀏覽過去儲存在本機的各日健康新聞簡報
 * - 一鍵切換查看「⭐ 我的收藏清單」
 */
@Composable
fun HistoryScreen(
    historyDates: List<String>,
    selectedDate: String?,
    selectedBriefing: DailyBriefing?,
    favoriteArticles: List<NewsArticle>,
    favoriteLinks: Set<String>,
    reportedLinks: Set<String>,
    onSelectDate: (String) -> Unit,
    onClearDate: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSpeakArticle: (NewsArticle) -> Unit,
    onToggleFavorite: (NewsArticle) -> Unit,
    onToggleReported: (NewsArticle) -> Unit
) {
    var showFavoritesOnly by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(JarvisBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "歷史簡報與收藏庫",
                color = JarvisText,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showFavoritesOnly = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!showFavoritesOnly) JarvisCyanDim else JarvisCard
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "📅 歷史日期（${historyDates.size}）",
                        color = if (!showFavoritesOnly) JarvisCyan else JarvisTextMuted
                    )
                }
                Button(
                    onClick = { showFavoritesOnly = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showFavoritesOnly) JarvisCyanDim else JarvisCard
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "⭐ 我的收藏（${favoriteArticles.size}）",
                        color = if (showFavoritesOnly) JarvisCyan else JarvisTextMuted
                    )
                }
            }
        }

        if (showFavoritesOnly) {
            if (favoriteArticles.isEmpty()) {
                item {
                    EmptyHintCard("目前尚未收藏任何新聞。您可以在今日晨報卡片下方點擊「☆ 收藏」。")
                }
            } else {
                items(favoriteArticles, key = { it.link }) { art ->
                    NewsArticleCard(
                        article = art,
                        isFavorite = favoriteLinks.contains(art.link),
                        isReported = reportedLinks.contains(art.link),
                        onOpenUrl = { onOpenUrl(art.link) },
                        onSpeak = { onSpeakArticle(art) },
                        onToggleFavorite = { onToggleFavorite(art) },
                        onToggleReported = { onToggleReported(art) }
                    )
                }
            }
        } else if (selectedDate != null && selectedBriefing != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedBriefing.date} ${selectedBriefing.weekday}（共 ${selectedBriefing.totalCount} 則）",
                        color = JarvisCyan,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(onClick = onClearDate) {
                        Text("← 返回日期列表")
                    }
                }
            }
            items(selectedBriefing.articles, key = { it.link }) { art ->
                NewsArticleCard(
                    article = art,
                    isFavorite = favoriteLinks.contains(art.link),
                    isReported = reportedLinks.contains(art.link),
                    onOpenUrl = { onOpenUrl(art.link) },
                    onSpeak = { onSpeakArticle(art) },
                    onToggleFavorite = { onToggleFavorite(art) },
                    onToggleReported = { onToggleReported(art) }
                )
            }
        } else {
            if (historyDates.isEmpty()) {
                item {
                    EmptyHintCard("本機尚無歷史簡報紀錄，載入一次今日晨報後就會自動保存近 30 天紀錄。")
                }
            } else {
                items(historyDates) { dateStr ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = JarvisCard),
                        border = BorderStroke(1.dp, JarvisBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDate(dateStr) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📰 $dateStr 健康新聞晨報",
                                color = JarvisText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "查看 →",
                                color = JarvisCyan,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHintCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = JarvisCard),
        border = BorderStroke(1.dp, JarvisBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = JarvisTextMuted,
            fontSize = 16.sp,
            modifier = Modifier.padding(20.dp)
        )
    }
}
