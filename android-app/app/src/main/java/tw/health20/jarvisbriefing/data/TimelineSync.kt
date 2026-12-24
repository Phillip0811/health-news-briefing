package tw.health20.jarvisbriefing.data

import org.json.JSONObject

/**
 * 語音簡報時間對照表：開場白（intro）區間
 */
data class TimelineIntro(
    val startMs: Long,
    val endMs: Long
)

/**
 * 單則新聞在 briefing.mp3 中的真實起訖時間（毫秒）
 */
data class TimelineSegment(
    val rank: Int,
    val startMs: Long,
    val endMs: Long
)

/**
 * 雲端 briefing_timeline.json 資料模型
 */
data class BriefingTimeline(
    val date: String,
    val generatedAt: String,
    val audio: String,
    val totalDurationMs: Long,
    val intro: TimelineIntro,
    val segments: List<TimelineSegment>
)

/**
 * 依播放器目前位置查表得到的播報階段
 */
enum class TimelinePhase {
    NONE,
    INTRO,
    SEGMENT,
    PAUSE_BETWEEN,
    OUTRO
}

/**
 * 時間表查詢結果
 */
data class TimelineLookupResult(
    val phase: TimelinePhase,
    val activeRank: Int?
)

/**
 * 解析 briefing_timeline.json；若欄位缺失、segments 為空、時間非單調遞增或負值，回傳 null（安全降級）。
 */
fun parseBriefingTimeline(rawJson: String): BriefingTimeline? {
    return try {
        val root = JSONObject(rawJson)
        val date = root.optString("date", "").trim()
        if (date.isBlank()) return null

        val generatedAt = root.optString("generatedAt", "").trim()
        val audio = root.optString("audio", "briefing.mp3").trim().ifBlank { "briefing.mp3" }
        val totalDurationMs = root.optLong("totalDurationMs", 0L)
        if (totalDurationMs <= 0L) return null

        val introObj = root.optJSONObject("intro")
        val introStart = (introObj?.optLong("startMs", 0L) ?: 0L).coerceAtLeast(0L)
        val introEnd = (introObj?.optLong("endMs", 0L) ?: 0L).coerceAtLeast(introStart)

        val segArr = root.optJSONArray("segments") ?: return null
        if (segArr.length() == 0) return null

        val segments = ArrayList<TimelineSegment>(segArr.length())
        var prevStart = -1L
        for (i in 0 until segArr.length()) {
            val obj = segArr.optJSONObject(i) ?: return null
            val rank = obj.optInt("rank", -1)
            val startMs = obj.optLong("startMs", -1L)
            val endMs = obj.optLong("endMs", -1L)
            if (rank <= 0 || startMs < 0L || endMs < startMs || startMs < prevStart) {
                return null
            }
            prevStart = startMs
            segments.add(TimelineSegment(rank = rank, startMs = startMs, endMs = endMs))
        }

        BriefingTimeline(
            date = date,
            generatedAt = generatedAt,
            audio = audio,
            totalDurationMs = totalDurationMs,
            intro = TimelineIntro(startMs = introStart, endMs = introEnd),
            segments = segments
        )
    } catch (_: Exception) {
        null
    }
}

/**
 * 檢查時間表與目前晨報資料／實際播放中音檔是否同版。
 * 若日期或 generatedAt 不一致，一律回傳 false，降級為一般播放避免亂捲。
 */
fun isTimelineCompatible(
    timeline: BriefingTimeline?,
    briefingDate: String,
    briefingTimelineGeneratedAt: String = "",
    playingDate: String = "",
    playingTimelineGeneratedAt: String = ""
): Boolean {
    if (timeline == null || timeline.segments.isEmpty()) return false
    if (timeline.date.isBlank() || briefingDate.isBlank()) return false
    if (timeline.date != briefingDate) return false
    if (playingDate.isNotBlank() && playingDate != briefingDate) return false
    if (
        briefingTimelineGeneratedAt.isNotBlank() &&
        timeline.generatedAt.isNotBlank() &&
        timeline.generatedAt != briefingTimelineGeneratedAt
    ) {
        return false
    }
    if (
        playingTimelineGeneratedAt.isNotBlank() &&
        timeline.generatedAt.isNotBlank() &&
        timeline.generatedAt != playingTimelineGeneratedAt
    ) {
        return false
    }
    return true
}

/**
 * 以二分搜尋依播放位置（毫秒）查出目前對應的播報階段與 rank：
 * - 空表或負值 → NONE (null)
 * - 第 1 則開始前 → INTRO (null)
 * - 最後 1 則結束後 → OUTRO (null)
 * - 則與則之間的短暫停頓 → PAUSE_BETWEEN（維持上一則 activeRank，避免畫面閃爍）
 * - 落在某則 [startMs, endMs) → SEGMENT (seg.rank)
 */
fun findTimelinePosition(
    timeline: BriefingTimeline?,
    positionMs: Long
): TimelineLookupResult {
    val segments = timeline?.segments ?: return TimelineLookupResult(TimelinePhase.NONE, null)
    if (segments.isEmpty() || positionMs < 0L) {
        return TimelineLookupResult(TimelinePhase.NONE, null)
    }

    val firstStart = segments.first().startMs
    if (positionMs < firstStart) {
        return TimelineLookupResult(TimelinePhase.INTRO, null)
    }

    val lastEnd = segments.last().endMs
    if (positionMs >= lastEnd) {
        return TimelineLookupResult(TimelinePhase.OUTRO, null)
    }

    // 二分搜尋找出 startMs <= positionMs 的最右側 segment
    var low = 0
    var high = segments.lastIndex
    var bestIdx = 0
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (segments[mid].startMs <= positionMs) {
            bestIdx = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }

    val seg = segments[bestIdx]
    return if (positionMs < seg.endMs) {
        TimelineLookupResult(TimelinePhase.SEGMENT, seg.rank)
    } else {
        TimelineLookupResult(TimelinePhase.PAUSE_BETWEEN, seg.rank)
    }
}

/**
 * 依新聞 rank 查詢對應的音檔起始時間片段（供點則跳播使用）
 */
fun findSegmentByRank(
    timeline: BriefingTimeline?,
    rank: Int
): TimelineSegment? {
    if (timeline == null || rank <= 0) return null
    return timeline.segments.firstOrNull { it.rank == rank }
}
