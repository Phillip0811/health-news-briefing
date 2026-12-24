package tw.health20.jarvisbriefing.data

/**
 * 醫療科別資料模型（對應雲端 today.json 的 departments 清單）
 */
data class DepartmentItem(
    val id: Int,
    val name: String
)

/**
 * 預設 12 大民眾直覺醫療科別（離線時亦可供下拉選單使用）
 */
val DEFAULT_DEPARTMENTS: List<DepartmentItem> = listOf(
    DepartmentItem(1, "心臟腦血管"),
    DepartmentItem(2, "骨科復健"),
    DepartmentItem(3, "胃腸肝膽"),
    DepartmentItem(4, "神經內外科"),
    DepartmentItem(5, "血液腫瘤"),
    DepartmentItem(6, "胸腔感染"),
    DepartmentItem(7, "泌尿腎臟"),
    DepartmentItem(8, "新陳代謝"),
    DepartmentItem(9, "風濕免疫"),
    DepartmentItem(10, "婦產兒科"),
    DepartmentItem(11, "耳鼻喉眼牙皮膚"),
    DepartmentItem(12, "精神科")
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
 * 每 3 日從「已選題庫」學到的選題偏好摘要（供下週評分參考與介面呈現）
 */
data class PreferenceInsights(
    val enabled: Boolean = false,
    val lastAnalyzedDate: String = "",
    val nextAnalysisDate: String = "",
    val activeFrom: String = "",
    val pendingFrom: String = "",
    val analyzedCount: Int = 0,
    val topReasons: List<String> = emptyList(),
    val summary: String = ""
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
    val preferenceInsights: PreferenceInsights? = null,
    val isCachedFallback: Boolean = false,
    val generatedAt: String = "",
    val timelineGeneratedAt: String = "",
    val timeline: BriefingTimeline? = null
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
    val queueTotal: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val isIntroPhase: Boolean = false,
    val playingDate: String = "",
    val playingTimelineGeneratedAt: String = ""
)
