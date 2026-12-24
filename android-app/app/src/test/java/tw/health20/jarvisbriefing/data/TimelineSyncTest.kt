package tw.health20.jarvisbriefing.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 時間對照表解析、版本比對與二分搜尋邊界單元測試
 */
class TimelineSyncTest {

    private fun sampleTimeline(): BriefingTimeline {
        val segments = listOf(
            TimelineSegment(rank = 1, startMs = 8_000L, endMs = 15_000L),
            TimelineSegment(rank = 2, startMs = 15_400L, endMs = 23_000L),
            TimelineSegment(rank = 3, startMs = 23_400L, endMs = 31_000L)
        )
        return BriefingTimeline(
            date = "2026-12-25",
            generatedAt = "2026-12-25T06:15:00+08:00",
            audio = "briefing.mp3",
            totalDurationMs = 36_000L,
            intro = TimelineIntro(0L, 8_000L),
            segments = segments
        )
    }

    @Test
    fun emptyOrNullTimelineReturnsNone() {
        val nullRes = findTimelinePosition(null, 5_000L)
        assertEquals(TimelinePhase.NONE, nullRes.phase)
        assertNull(nullRes.activeRank)

        val emptyTl = sampleTimeline().copy(segments = emptyList())
        val emptyRes = findTimelinePosition(emptyTl, 5_000L)
        assertEquals(TimelinePhase.NONE, emptyRes.phase)
        assertNull(emptyRes.activeRank)
    }

    @Test
    fun negativePositionReturnsNone() {
        val res = findTimelinePosition(sampleTimeline(), -10L)
        assertEquals(TimelinePhase.NONE, res.phase)
        assertNull(res.activeRank)
    }

    @Test
    fun introPeriodDoesNotHighlightAnyArticle() {
        val tl = sampleTimeline()
        val atZero = findTimelinePosition(tl, 0L)
        assertEquals(TimelinePhase.INTRO, atZero.phase)
        assertNull(atZero.activeRank)

        val beforeFirst = findTimelinePosition(tl, 7_999L)
        assertEquals(TimelinePhase.INTRO, beforeFirst.phase)
        assertNull(beforeFirst.activeRank)
    }

    @Test
    fun exactBoundariesAndPauseGapsResolveProperly() {
        val tl = sampleTimeline()

        // 第 1 則起點與中段
        assertEquals(TimelineLookupResult(TimelinePhase.SEGMENT, 1), findTimelinePosition(tl, 8_000L))
        assertEquals(TimelineLookupResult(TimelinePhase.SEGMENT, 1), findTimelinePosition(tl, 14_999L))

        // 第 1、2 則之間的 400ms 停頓：維持 rank 1 不閃爍
        assertEquals(TimelineLookupResult(TimelinePhase.PAUSE_BETWEEN, 1), findTimelinePosition(tl, 15_000L))
        assertEquals(TimelineLookupResult(TimelinePhase.PAUSE_BETWEEN, 1), findTimelinePosition(tl, 15_399L))

        // 第 2 則起點
        assertEquals(TimelineLookupResult(TimelinePhase.SEGMENT, 2), findTimelinePosition(tl, 15_400L))

        // 第 3 則中段與尾端
        assertEquals(TimelineLookupResult(TimelinePhase.SEGMENT, 3), findTimelinePosition(tl, 30_999L))

        // 最後一則結束後（結尾口播區間）
        assertEquals(TimelineLookupResult(TimelinePhase.OUTRO, null), findTimelinePosition(tl, 31_000L))
        assertEquals(TimelineLookupResult(TimelinePhase.OUTRO, null), findTimelinePosition(tl, 99_999L))
    }

    @Test
    fun binarySearchHandlesSixtyItems() {
        val segs = (1..60).map { r ->
            val s = 10_000L + (r - 1) * 9_000L
            TimelineSegment(rank = r, startMs = s, endMs = s + 8_600L)
        }
        val tl = BriefingTimeline(
            date = "2026-12-25",
            generatedAt = "2026-12-25T06:15:00+08:00",
            audio = "briefing.mp3",
            totalDurationMs = 560_000L,
            intro = TimelineIntro(0L, 10_000L),
            segments = segs
        )
        assertEquals(1, findTimelinePosition(tl, 10_000L).activeRank)
        assertEquals(5, findTimelinePosition(tl, 10_000L + 4 * 9_000L + 500L).activeRank)
        assertEquals(60, findTimelinePosition(tl, 10_000L + 59 * 9_000L + 100L).activeRank)
        assertNull(findSegmentByRank(tl, 61))
        assertEquals(10_000L + 4 * 9_000L, findSegmentByRank(tl, 5)?.startMs)
    }

    @Test
    fun parseTimelineAndRejectInvalidOrNonMonotonicData() {
        val validJson = """
            {
              "date": "2026-12-25",
              "generatedAt": "2026-12-25T06:15:00+08:00",
              "audio": "briefing.mp3",
              "totalDurationMs": 25000,
              "intro": { "startMs": 0, "endMs": 5000 },
              "segments": [
                { "rank": 1, "startMs": 5000, "endMs": 12000 },
                { "rank": 2, "startMs": 12400, "endMs": 20000 }
              ]
            }
        """.trimIndent()
        val parsed = parseBriefingTimeline(validJson)
        assertNotNull(parsed)
        assertEquals(2, parsed?.segments?.size)
        assertEquals(5000L, parsed?.intro?.endMs)

        // 非單調遞增應拒絕
        val nonMonoJson = """
            {
              "date": "2026-12-25",
              "totalDurationMs": 25000,
              "segments": [
                { "rank": 1, "startMs": 10000, "endMs": 12000 },
                { "rank": 2, "startMs": 9000, "endMs": 15000 }
              ]
            }
        """.trimIndent()
        assertNull(parseBriefingTimeline(nonMonoJson))
    }

    @Test
    fun compatibilityChecksDateAndGeneratedAt() {
        val tl = sampleTimeline()
        assertTrue(isTimelineCompatible(tl, "2026-12-25", "2026-12-25T06:15:00+08:00", "2026-12-25", "2026-12-25T06:15:00+08:00"))
        assertFalse(isTimelineCompatible(tl, "2026-12-24", "", "", ""))
        assertFalse(isTimelineCompatible(tl, "2026-12-25", "2026-12-25T07:00:00+08:00", "", ""))
        assertFalse(isTimelineCompatible(tl, "2026-12-25", "", "2026-12-24", ""))
        assertFalse(isTimelineCompatible(tl, "2026-12-25", "", "2026-12-25", "2026-12-25T07:00:00+08:00"))
        assertFalse(isTimelineCompatible(null, "2026-12-25", "", "", ""))
    }
}
