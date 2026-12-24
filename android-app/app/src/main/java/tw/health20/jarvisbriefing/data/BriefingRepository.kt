package tw.health20.jarvisbriefing.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 晨報資料倉庫：
 * 只讀取 GitHub Pages 產出的 today.json 與 briefing.mp3，不在手機端爬新聞。
 * 同時自動維護本機近 30 天的歷史 JSON 快取與昨日音檔備援。
 */
class BriefingRepository(private val context: Context) {

    private val prefs = PrefsStore(context)
    private val historyDir: File = File(context.filesDir, "history").apply { mkdirs() }
    private val cacheDir: File = File(context.filesDir, "cache").apply { mkdirs() }

    /** 取得台灣時區今日日期字串（YYYY-MM-DD） */
    fun todayDateTaipei(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("Asia/Taipei")
        return sdf.format(Date())
    }

    /** 幫網址加上時間戳記參數，防止手機端或 CDN 回傳舊快取內容 */
    private fun appendCacheBuster(url: String): String {
        val sep = if (url.contains("?")) "&" else "?"
        return "${url}${sep}t=${System.currentTimeMillis()}"
    }

    /** 音檔載入結果（含所屬日期與對應時間表版本標籤，確保音檔與時間表同版） */
    data class AudioLoadResult(
        val file: File?,
        val isYesterdayFallback: Boolean,
        val date: String = "",
        val timelineGeneratedAt: String = ""
    )

    /**
     * 抓取最新雲端 today.json（及同版 briefing_timeline.json）並儲存到本機歷史資料夾；
     * 若網路失敗或雲端異常，自動改讀最近一份本機快取（昨日備援）。
     */
    suspend fun loadTodayOrCached(forceNetwork: Boolean = true): DailyBriefing? =
        withContext(Dispatchers.IO) {
            if (forceNetwork) {
                val remoteJson = downloadText(appendCacheBuster("${prefs.baseUrl}today.json"))
                if (remoteJson != null) {
                    val parsed = parseBriefingJson(remoteJson, isFallback = false)
                    if (parsed != null) {
                        saveHistoryJson(parsed.date, remoteJson)
                        val remoteTimeline = downloadTimelineToCache(parsed.date, parsed.timelineGeneratedAt)
                        val compatibleTimeline = if (
                            isTimelineCompatible(
                                remoteTimeline,
                                parsed.date,
                                parsed.timelineGeneratedAt
                            )
                        ) remoteTimeline else null
                        return@withContext parsed.copy(timeline = compatibleTimeline)
                    }
                }
            }
            // 網路失敗時改讀最新本機快取
            val dates = listHistoryDates()
            for (d in dates) {
                val fallback = loadHistoryByDate(d, isFallback = true)
                if (fallback != null) {
                    val cachedTl = loadCachedTimeline(fallback.date, fallback.timelineGeneratedAt)
                    return@withContext fallback.copy(timeline = cachedTl)
                }
            }
            null
        }

    /**
     * 清晨預載流程：先下載 today.json、briefing_timeline.json 與 briefing.mp3 到手機快取
     */
    suspend fun preloadForMorning(): Boolean = withContext(Dispatchers.IO) {
        val jsonStr = downloadText(appendCacheBuster("${prefs.baseUrl}today.json")) ?: return@withContext false
        val parsed = parseBriefingJson(jsonStr, isFallback = false) ?: return@withContext false
        saveHistoryJson(parsed.date, jsonStr)

        if (parsed.hasAudio) {
            downloadTimelineToCache(parsed.date, parsed.timelineGeneratedAt)
            val mp3Ok = downloadMp3ToCache(parsed.date)
            return@withContext mp3Ok
        }
        true
    }

    /**
     * 取得今日 MP3 與版本資訊（若今日雲端還沒產出，自動嘗試下載或退回昨日快取 MP3）。
     */
    suspend fun getAudioLoadResultForTodayOrYesterday(): AudioLoadResult =
        withContext(Dispatchers.IO) {
            val todayStr = todayDateTaipei()
            val todayFile = File(cacheDir, "briefing_$todayStr.mp3")

            // 先確認雲端 today.json 的日期是否已是今天
            val remoteJson = downloadText(appendCacheBuster("${prefs.baseUrl}today.json"))
            if (remoteJson != null) {
                val parsed = parseBriefingJson(remoteJson, isFallback = false)
                if (parsed != null) {
                    saveHistoryJson(parsed.date, remoteJson)
                    if (parsed.hasAudio && downloadMp3ToCache(parsed.date)) {
                        val f = File(cacheDir, "briefing_${parsed.date}.mp3")
                        if (f.exists() && f.length() > 1024) {
                            val tl = downloadTimelineToCache(parsed.date, parsed.timelineGeneratedAt)
                            val isYesterday = parsed.date != todayStr
                            return@withContext AudioLoadResult(
                                file = f,
                                isYesterdayFallback = isYesterday,
                                date = parsed.date,
                                timelineGeneratedAt = tl?.generatedAt ?: parsed.timelineGeneratedAt
                            )
                        }
                    }
                }
            }

            // 若今天已經快取過直接使用
            if (todayFile.exists() && todayFile.length() > 1024) {
                val cachedTl = loadCachedTimeline(todayStr, "")
                return@withContext AudioLoadResult(
                    file = todayFile,
                    isYesterdayFallback = false,
                    date = todayStr,
                    timelineGeneratedAt = cachedTl?.generatedAt.orEmpty()
                )
            }

            // 最後退回最近一份快取 MP3（昨日簡報）
            val latestFile = File(cacheDir, "briefing_latest.mp3")
            if (latestFile.exists() && latestFile.length() > 1024) {
                val cachedTl = loadCachedTimeline("latest", "")
                return@withContext AudioLoadResult(
                    file = latestFile,
                    isYesterdayFallback = true,
                    date = cachedTl?.date.orEmpty(),
                    timelineGeneratedAt = cachedTl?.generatedAt.orEmpty()
                )
            }
            AudioLoadResult(file = null, isYesterdayFallback = false)
        }

    /**
     * 取得今日 MP3（保留既有呼叫介面相容）
     * 回傳 Pair(音檔, 是否為昨日備援)
     */
    suspend fun getAudioFileForTodayOrYesterday(): Pair<File?, Boolean> {
        val res = getAudioLoadResultForTodayOrYesterday()
        return Pair(res.file, res.isYesterdayFallback)
    }

    /** 列出本機所有歷史簡報日期（由新到舊） */
    fun listHistoryDates(): List<String> {
        val files = historyDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files
            .map { it.name.removeSuffix(".json") }
            .sortedDescending()
    }

    /** 讀取指定日期的本機快取簡報 */
    fun loadHistoryByDate(date: String, isFallback: Boolean = false): DailyBriefing? {
        val file = File(historyDir, "$date.json")
        if (!file.exists()) return null
        return try {
            parseBriefingJson(file.readText(Charsets.UTF_8), isFallback = isFallback)
        } catch (_: Exception) {
            null
        }
    }

    /** 從全體歷史快取中找回使用者已收藏的新聞項目 */
    fun loadFavoriteArticles(favoriteLinks: Set<String>): List<NewsArticle> {
        if (favoriteLinks.isEmpty()) return emptyList()
        val found = linkedMapOf<String, NewsArticle>()
        for (date in listHistoryDates()) {
            val briefing = loadHistoryByDate(date) ?: continue
            for (art in briefing.articles) {
                if (favoriteLinks.contains(art.link) && !found.containsKey(art.link)) {
                    found[art.link] = art
                }
            }
        }
        return found.values.toList()
    }

    private fun saveHistoryJson(date: String, jsonText: String) {
        if (date.isBlank()) return
        val outFile = File(historyDir, "$date.json")
        outFile.writeText(jsonText, Charsets.UTF_8)

        // 只保留最近 30 天的歷史快取，節省手機空間
        val all = historyDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.name } ?: return
        all.drop(30).forEach { it.delete() }
    }

    private fun downloadMp3ToCache(dateTag: String): Boolean {
        val target = File(cacheDir, "briefing_$dateTag.mp3")
        val latest = File(cacheDir, "briefing_latest.mp3")
        val temp = File(cacheDir, "briefing_tmp.mp3")

        return try {
            val mp3Url = appendCacheBuster("${prefs.baseUrl}briefing.mp3")
            val conn = (URL(mp3Url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 45000
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("User-Agent", "JarvisHealthBriefingAndroid/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return false
            }
            conn.inputStream.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            conn.disconnect()

            if (temp.length() > 1024) {
                temp.copyTo(target, overwrite = true)
                temp.copyTo(latest, overwrite = true)
                temp.delete()
                // 清理舊的日期 MP3，僅留最近 5 份
                cacheDir.listFiles { f ->
                    f.isFile && f.name.startsWith("briefing_20") && f.name.endsWith(".mp3")
                }?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
                true
            } else {
                temp.delete()
                false
            }
        } catch (_: Exception) {
            temp.delete()
            false
        }
    }

    private fun downloadTimelineToCache(dateTag: String, expectedGeneratedAt: String): BriefingTimeline? {
        return try {
            val raw = downloadText(appendCacheBuster("${prefs.baseUrl}briefing_timeline.json")) ?: return loadCachedTimeline(dateTag, expectedGeneratedAt)
            val parsed = parseBriefingTimeline(raw) ?: return null
            if (!isTimelineCompatible(parsed, dateTag, expectedGeneratedAt)) return null

            File(cacheDir, "timeline_$dateTag.json").writeText(raw, Charsets.UTF_8)
            File(cacheDir, "timeline_latest.json").writeText(raw, Charsets.UTF_8)
            cacheDir.listFiles { f ->
                f.isFile && f.name.startsWith("timeline_20") && f.name.endsWith(".json")
            }?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
            parsed
        } catch (_: Exception) {
            loadCachedTimeline(dateTag, expectedGeneratedAt)
        }
    }

    private fun loadCachedTimeline(dateTag: String, expectedGeneratedAt: String): BriefingTimeline? {
        val file = File(cacheDir, "timeline_$dateTag.json")
        if (!file.exists()) return null
        return try {
            val parsed = parseBriefingTimeline(file.readText(Charsets.UTF_8)) ?: return null
            if (dateTag == "latest") parsed
            else if (isTimelineCompatible(parsed, dateTag, expectedGeneratedAt)) parsed else null
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadText(urlString: String): String? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 20000
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("User-Agent", "JarvisHealthBriefingAndroid/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return null
            }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            text
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBriefingJson(rawJson: String, isFallback: Boolean): DailyBriefing? {
        return try {
            val root = JSONObject(rawJson)
            val deptsArr = root.optJSONArray("departments") ?: JSONArray()
            val departments = buildList {
                for (i in 0 until deptsArr.length()) {
                    val obj = deptsArr.optJSONObject(i) ?: continue
                    add(DepartmentItem(obj.optInt("id", 1), obj.optString("name", "")))
                }
            }

            val articlesArr = root.optJSONArray("articles") ?: JSONArray()
            val articles = buildList {
                for (i in 0 until articlesArr.length()) {
                    val obj = articlesArr.optJSONObject(i) ?: continue
                    add(
                        NewsArticle(
                            rank = obj.optInt("rank", i + 1),
                            title = obj.optString("title", ""),
                            titleZh = obj.optString("title_zh", obj.optString("title", "")),
                            titleOriginal = obj.optString("title_original", ""),
                            summary = obj.optString("summary", ""),
                            link = obj.optString("link", ""),
                            source = obj.optString("source", ""),
                            lang = obj.optString("lang", "zh"),
                            publishedDisplay = obj.optString("published_display", ""),
                            stars = obj.optInt("stars", 1),
                            score = obj.optDouble("score", 0.0),
                            matchedCategories = jsonArrayToStrings(obj.optJSONArray("matched_categories")),
                            academicCapped = obj.optBoolean("academic_capped", false),
                            isFollowup = obj.optBoolean("is_followup", false),
                            previousDate = optNullableString(obj, "previous_date"),
                            previousTitle = optNullableString(obj, "previous_title"),
                            otherSources = jsonArrayToStrings(obj.optJSONArray("other_sources")),
                            suggestedDepartmentId = obj.optInt("suggested_department_id", 1),
                            suggestedDepartmentName = obj.optString("suggested_department_name", "心臟腦血管")
                        )
                    )
                }
            }

            val prefObj = root.optJSONObject("preference_insights")
            val preferenceInsights = if (prefObj != null) {
                PreferenceInsights(
                    enabled = prefObj.optBoolean("enabled", false),
                    lastAnalyzedDate = prefObj.optString("last_analyzed_date", ""),
                    nextAnalysisDate = prefObj.optString("next_analysis_date", ""),
                    activeFrom = prefObj.optString("active_from", ""),
                    pendingFrom = prefObj.optString("pending_from", ""),
                    analyzedCount = prefObj.optInt("analyzed_count", 0),
                    topReasons = jsonArrayToStrings(prefObj.optJSONArray("top_reasons")),
                    summary = prefObj.optString("summary", "")
                )
            } else {
                null
            }

            DailyBriefing(
                date = root.optString("date", todayDateTaipei()),
                weekday = root.optString("weekday", ""),
                solarTerm = root.optString("solar_term", ""),
                weatherSummary = root.optString("weather_summary", ""),
                updatedDisplay = root.optString("updated_display", ""),
                totalCount = root.optInt("total_count", articles.size),
                hasAudio = root.optBoolean("has_audio", false),
                audioTopN = root.optInt("audio_top_n", 60),
                departments = departments,
                articles = articles,
                preferenceInsights = preferenceInsights,
                isCachedFallback = isFallback,
                generatedAt = root.optString("generated_at", ""),
                timelineGeneratedAt = root.optString("timeline_generated_at", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }

    private fun optNullableString(obj: JSONObject, key: String): String {
        if (obj.isNull(key)) return ""
        return obj.optString(key, "")
    }
}
