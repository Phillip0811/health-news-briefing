package tw.health20.jarvisbriefing.data

/**
 * 醫療科別資料模型（對應雲端 today.json 的 departments 清單）
 */
data class DepartmentItem(
    val id: Int,
    val name: String
)

/**
 * 預設 9 大民眾直覺醫療科別（離線時亦可供下拉選單使用）
 */
val DEFAULT_DEPARTMENTS: List<DepartmentItem> = listOf(
    DepartmentItem(1, "心腦血管神經科"),
    DepartmentItem(2, "骨科復健科"),
    DepartmentItem(3, "肝膽腸胃新陳代謝"),
    DepartmentItem(4, "胸腔感染科"),
    DepartmentItem(5, "耳鼻喉眼牙"),
    DepartmentItem(6, "皮膚科"),
    DepartmentItem(7, "婦產兒科"),
    DepartmentItem(8, "泌尿腎臟科"),
    DepartmentItem(9, "精神科")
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
 * 收進「我的題庫」的新聞項目（含使用者自行指定的醫療科別）
 */
data class SavedTopicItem(
    val link: String,
    val titleZh: String,
    val titleOriginal: String,
    val summary: String,
    val source: String,
    val lang: String,
    val publishedDisplay: String,
    val stars: Int,
    val deptId: Int,
    val deptName: String,
    val savedDate: String,
    val savedAtMs: Long,
    val updatedAtMs: Long = savedAtMs,
    val note: String = ""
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
