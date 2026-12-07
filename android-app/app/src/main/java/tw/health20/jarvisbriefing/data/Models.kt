package tw.health20.jarvisbriefing.data

/**
 * 醫療科別資料模型（對應雲端 today.json 的 departments 清單）
 */
data class DepartmentItem(
    val id: Int,
    val name: String
)

/**
 * 單則健康新聞資料模型（只含雲端整理好的標題、摘要與原文連結）
 */
data class NewsArticle(
    val rank: Int,
    val title: String,
    val titleZh: String,
    val titleOriginal: String,
    val summary: String,
    val link: String,
    val source: String,
    val lang: String,
    val publishedDisplay: String,
    val stars: Int,
    val score: Double,
    val matchedCategories: List<String>,
    val academicCapped: Boolean,
    val isFollowup: Boolean,
    val previousDate: String,
    val previousTitle: String,
    val otherSources: List<String>,
    val suggestedDepartmentId: Int,
    val suggestedDepartmentName: String
)

/**
 * 每日晨報整體資料模型（對應 today.json）
 */
data class DailyBriefing(
    val date: String,
    val weekday: String,
    val solarTerm: String,
    val weatherSummary: String,
    val updatedDisplay: String,
    val totalCount: Int,
    val hasAudio: Boolean,
    val audioTopN: Int,
    val departments: List<DepartmentItem>,
    val articles: List<NewsArticle>,
    val isCachedFallback: Boolean = false
)

/**
 * 語音播放模式
 */
enum class PlaybackMode {
    IDLE,
    MP3,
    TTS_QUEUE,
    TTS_SINGLE
}

/**
 * 前景播放服務即時狀態（供主畫面與設定頁即時觀察）
 */
data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val mode: PlaybackMode = PlaybackMode.IDLE,
    val currentTitle: String = "",
    val statusNote: String = "待機中",
    val queueIndex: Int = 0,
    val queueTotal: Int = 0
)
