package tw.health20.jarvisbriefing.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 使用者設定與「我的題庫」儲存中心（使用 Android SharedPreferences）
 * 支援離線保留與 Google Drive 雙向同步（含刪除墓碑追蹤、最後更新時間合併）
 */
class PrefsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var alarmEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALARM_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ALARM_ENABLED, value).apply()

    var alarmHour: Int
        get() = prefs.getInt(KEY_ALARM_HOUR, 7)
        set(value) = prefs.edit().putInt(KEY_ALARM_HOUR, value.coerceIn(0, 23)).apply()

    var alarmMinute: Int
        get() = prefs.getInt(KEY_ALARM_MINUTE, 15)
        set(value) = prefs.edit().putInt(KEY_ALARM_MINUTE, value.coerceIn(0, 59)).apply()

    /** TTS 備援播報則數（預設 60 則） */
    var briefingCount: Int
        get() = prefs.getInt(KEY_BRIEFING_COUNT, 60)
        set(value) = prefs.edit().putInt(KEY_BRIEFING_COUNT, value.coerceIn(5, 80)).apply()

    /** 語音播報速度（0.85x ~ 1.50x，預設 1.0x） */
    var speechSpeed: Float
        get() = prefs.getFloat(KEY_SPEECH_SPEED, 1.0f)
        set(value) = prefs.edit().putFloat(KEY_SPEECH_SPEED, value.coerceIn(0.8f, 1.6f)).apply()

    /** GitHub Pages 雲端晨報基底網址 */
    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
        set(value) {
            val trimmed = value.trim().ifEmpty { DEFAULT_BASE_URL }
            val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
            prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        }

    /** 是否已完成首次開啟權限引導 */
    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    /** 介面配色模式：clay_pastel / soft_sage / warm_paper / royal_purple_gold / red_black_pro / dark / esports_tech */
    var themeModeKey: String
        get() {
            val stored = prefs.getString(KEY_THEME_MODE, null)
            if (!stored.isNullOrBlank()) return stored
            return if (prefs.getBoolean(KEY_LIGHT_THEME, false)) "warm_paper" else "clay_pastel"
        }
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value).apply()

    /** 手動更新節流檢查結果 */
    data class RefreshLimitResult(
        val allowed: Boolean,
        val message: String,
        val remainingToday: Int
    )

    /** 檢查是否符合手動【更新】規則：每日上限 3 次、每次間隔必須超過 3 小時 */
    fun checkManualRefreshAllowed(nowMs: Long = System.currentTimeMillis()): RefreshLimitResult {
        val tz = TimeZone.getTimeZone("Asia/Taipei")
        val dateSdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val todayStr = dateSdf.format(Date(nowMs))

        val savedDate = prefs.getString(KEY_MANUAL_REFRESH_DATE, "") ?: ""
        val countToday = if (savedDate == todayStr) prefs.getInt(KEY_MANUAL_REFRESH_COUNT, 0) else 0
        if (countToday >= MAX_MANUAL_REFRESH_PER_DAY) {
            return RefreshLimitResult(
                allowed = false,
                message = "今日手動更新已達上限（$MAX_MANUAL_REFRESH_PER_DAY/$MAX_MANUAL_REFRESH_PER_DAY 次），請明日再試。",
                remainingToday = 0
            )
        }

        val lastMs = prefs.getLong(KEY_LAST_MANUAL_REFRESH_MS, 0L)
        if (lastMs > 0L) {
            val elapsed = nowMs - lastMs
            if (elapsed in 0 until MIN_MANUAL_REFRESH_INTERVAL_MS) {
                val nextAllowedMs = lastMs + MIN_MANUAL_REFRESH_INTERVAL_MS
                val nextTimeStr = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
                    .format(Date(nextAllowedMs))
                val remainMin = ((MIN_MANUAL_REFRESH_INTERVAL_MS - elapsed) / 60000L).coerceAtLeast(1L)
                return RefreshLimitResult(
                    allowed = false,
                    message = "每次更新間隔須超過 3 小時，請於 $nextTimeStr 後再更新（約剩 $remainMin 分鐘）。",
                    remainingToday = MAX_MANUAL_REFRESH_PER_DAY - countToday
                )
            }
        }

        return RefreshLimitResult(
            allowed = true,
            message = "",
            remainingToday = MAX_MANUAL_REFRESH_PER_DAY - countToday
        )
    }

    /** 紀錄一次成功的手動更新次數與時間 */
    fun recordManualRefresh(nowMs: Long = System.currentTimeMillis()) {
        val tz = TimeZone.getTimeZone("Asia/Taipei")
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
            .format(Date(nowMs))
        val savedDate = prefs.getString(KEY_MANUAL_REFRESH_DATE, "") ?: ""
        val nextCount = if (savedDate == todayStr) {
            prefs.getInt(KEY_MANUAL_REFRESH_COUNT, 0) + 1
        } else {
            1
        }
        prefs.edit()
            .putString(KEY_MANUAL_REFRESH_DATE, todayStr)
            .putInt(KEY_MANUAL_REFRESH_COUNT, nextCount)
            .putLong(KEY_LAST_MANUAL_REFRESH_MS, nowMs)
            .apply()
    }

    /** Google Apps Script 雙向同步＆備份網址 */
    var gdriveWebhookUrl: String
        get() = prefs.getString(KEY_GDRIVE_WEBHOOK_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GDRIVE_WEBHOOK_URL, value.trim()).apply()

    /** 是否在每天播報完成後自動備份至 Google Drive */
    var gdriveAutoBackup: Boolean
        get() = prefs.getBoolean(KEY_GDRIVE_AUTO_BACKUP, true)
        set(value) = prefs.edit().putBoolean(KEY_GDRIVE_AUTO_BACKUP, value).apply()

    /** 最近一次 Google Drive 備份狀態紀錄 */
    var lastBackupStatus: String
        get() = prefs.getString(KEY_LAST_BACKUP_STATUS, "尚未備份") ?: "尚未備份"
        set(value) = prefs.edit().putString(KEY_LAST_BACKUP_STATUS, value).apply()

    /** 最近一次題庫雲端雙向同步狀態 */
    var lastSyncStatus: String
        get() = prefs.getString(KEY_LAST_SYNC_STATUS, "尚未同步") ?: "尚未同步"
        set(value) = prefs.edit().putString(KEY_LAST_SYNC_STATUS, value).apply()

    /** 讀取所有已收入「我的題庫」的新聞清單（自動移除超過 1 年的舊新聞，依收錄時間由新到舊排序） */
    fun getSavedTopics(): List<SavedTopicItem> {
        val raw = prefs.getString(KEY_SAVED_TOPICS_JSON, null) ?: return emptyList()
        val nowMs = System.currentTimeMillis()
        var prunedExpired = false
        val items = try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val link = o.optString("link", "")
                    if (link.isBlank()) continue
                    val savedAtMs = o.optLong("savedAtMs", 0L)
                    val savedDate = o.optString("savedDate", "")
                    if (isExpiredOverOneYear(savedAtMs, savedDate, nowMs)) {
                        prunedExpired = true
                        continue
                    }
                    val updatedAtMs = o.optLong("updatedAtMs", savedAtMs).let {
                        if (it > 0L) it else savedAtMs
                    }
                    add(
                        SavedTopicItem(
                            link = link,
                            titleZh = o.optString("titleZh", ""),
                            titleOriginal = o.optString("titleOriginal", ""),
                            summary = o.optString("summary", ""),
                            source = o.optString("source", ""),
                            lang = o.optString("lang", "zh"),
                            publishedDisplay = o.optString("publishedDisplay", ""),
                            stars = o.optInt("stars", 1),
                            deptId = o.optInt("deptId", 1),
                            deptName = o.optString("deptName", "心臟腦血管"),
                            savedDate = savedDate,
                            savedAtMs = savedAtMs,
                            updatedAtMs = updatedAtMs,
                            note = o.optString("note", "")
                        )
                    )
                }
            }.sortedByDescending { it.savedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
        if (prunedExpired) {
            persistSavedTopics(items)
        }
        return items
    }

    /** 取得以原文網址為 Key 的題庫查詢表 */
    fun getSavedTopicMap(): Map<String, SavedTopicItem> =
        getSavedTopics().associateBy { it.link }

    /** 切換收入或移出「我的題庫」 */
    fun toggleTopicBank(article: NewsArticle, deptId: Int, deptName: String): Map<String, SavedTopicItem> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        val nowMs = System.currentTimeMillis()
        if (current.containsKey(article.link)) {
            current.remove(article.link)
            markDeletedTombstone(article.link, nowMs)
        } else {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Taipei")
            }
            current[article.link] = SavedTopicItem(
                link = article.link,
                titleZh = article.titleZh,
                titleOriginal = article.titleOriginal,
                summary = article.summary,
                source = article.source,
                lang = article.lang,
                publishedDisplay = article.publishedDisplay,
                stars = article.stars,
                deptId = deptId,
                deptName = deptName,
                savedDate = sdf.format(Date(nowMs)),
                savedAtMs = nowMs,
                updatedAtMs = nowMs,
                note = ""
            )
            clearDeletedTombstone(article.link)
        }
        persistSavedTopics(current.values.toList())
        return current
    }

    /** 更新題庫內某則新聞的醫療科別分類 */
    fun updateTopicDepartment(link: String, deptId: Int, deptName: String): Map<String, SavedTopicItem> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        val existing = current[link] ?: return current
        current[link] = existing.copy(
            deptId = deptId,
            deptName = deptName,
            updatedAtMs = System.currentTimeMillis()
        )
        persistSavedTopics(current.values.toList())
        return current
    }

    /** 從「我的題庫」移除單則新聞 */
    fun removeTopic(link: String): Map<String, SavedTopicItem> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        current.remove(link)
        markDeletedTombstone(link, System.currentTimeMillis())
        persistSavedTopics(current.values.toList())
        return current
    }

    /**
     * 批次刪除收錄日期早於 cutoffDateYmd（不含當日，格式 yyyy-MM-dd）的所有收藏，
     * 並同步寫入刪除墓碑，避免下次 Google Drive 雙向同步將已刪除項目還原。
     */
    fun removeTopicsBeforeDate(cutoffDateYmd: String): Pair<Map<String, SavedTopicItem>, Int> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        val toRemoveLinks = current.values
            .filter { item ->
                val d = resolveTopicDateYmd(item)
                d.isNotEmpty() && d < cutoffDateYmd
            }
            .map { it.link }
        if (toRemoveLinks.isEmpty()) {
            return Pair(current, 0)
        }
        val nowMs = System.currentTimeMillis()
        val tombstones = getDeletedTombstones().toMutableMap()
        toRemoveLinks.forEach { link ->
            current.remove(link)
            tombstones[link] = nowMs
        }
        persistDeletedTombstones(tombstones)
        persistSavedTopics(current.values.toList())
        return Pair(current, toRemoveLinks.size)
    }

    /** 組合要上傳給 Google Drive 雙向同步的 JSON 物件（含有效題庫與 30 天內刪除標記） */
    fun buildSyncTopicsJson(): JSONObject {
        val topicsObj = JSONObject()
        val savedMap = getSavedTopicMap()
        savedMap.values.forEach { itItem ->
            topicsObj.put(
                itItem.link,
                JSONObject().apply {
                    put("link", itItem.link)
                    put("titleZh", itItem.titleZh)
                    put("titleOriginal", itItem.titleOriginal)
                    put("summary", itItem.summary)
                    put("source", itItem.source)
                    put("lang", itItem.lang)
                    put("publishedDisplay", itItem.publishedDisplay)
                    put("stars", itItem.stars)
                    put("deptId", itItem.deptId)
                    put("deptName", itItem.deptName)
                    put("savedDate", itItem.savedDate)
                    put("savedAtMs", itItem.savedAtMs)
                    put("updatedAtMs", itItem.updatedAtMs)
                    put("note", itItem.note)
                    put("deleted", false)
                }
            )
        }

        val tombstones = getDeletedTombstones()
        tombstones.forEach { (link, delTs) ->
            val active = savedMap[link]
            if (active == null || delTs > active.updatedAtMs) {
                topicsObj.put(
                    link,
                    JSONObject().apply {
                        put("link", link)
                        put("deleted", true)
                        put("updatedAtMs", delTs)
                    }
                )
            }
        }
        return topicsObj
    }

    /**
     * 套用雲端回傳的合併題庫結果（依 updatedAtMs 最後異動者勝出，不蓋掉同步期間的新操作）
     */
    fun applyCloudSyncTopics(cloudTopicsObj: JSONObject): Map<String, SavedTopicItem> {
        val localSaved = getSavedTopicMap()
        val localDeleted = getDeletedTombstones()
        val nextSaved = linkedMapOf<String, SavedTopicItem>()
        val nextDeleted = linkedMapOf<String, Long>()
        val validDeptMap = DEFAULT_DEPARTMENTS.associateBy { it.id }
        val nowMs = System.currentTimeMillis()

        val keys = cloudTopicsObj.keys()
        while (keys.hasNext()) {
            val link = keys.next()
            val rec = cloudTopicsObj.optJSONObject(link) ?: continue
            val cloudTs = rec.optLong("updatedAtMs", rec.optLong("savedAtMs", 0L))
            val locActive = localSaved[link]
            val locActiveTs = locActive?.updatedAtMs ?: -1L
            val locDelTs = localDeleted[link] ?: 0L
            val locMaxTs = maxOf(locActiveTs, locDelTs)

            if (locMaxTs > cloudTs) {
                if (locDelTs >= locActiveTs) {
                    nextDeleted[link] = locDelTs
                } else if (locActive != null && !isExpiredOverOneYear(locActive.savedAtMs, locActive.savedDate, nowMs)) {
                    nextSaved[link] = locActive
                }
                continue
            }

            if (rec.optBoolean("deleted", false)) {
                if (cloudTs > 0L) {
                    nextDeleted[link] = cloudTs
                }
                continue
            }

            val rawDeptId = rec.optInt("deptId", 1)
            val resolvedDept = validDeptMap[rawDeptId] ?: DEFAULT_DEPARTMENTS.first()
            val sMs = rec.optLong("savedAtMs", cloudTs).let {
                if (it > 0L) it else nowMs
            }
            val savedDate = rec.optString("savedDate", "")
            if (isExpiredOverOneYear(sMs, savedDate, nowMs)) {
                continue
            }
            val uMs = rec.optLong("updatedAtMs", sMs).let {
                if (it > 0L) it else sMs
            }

            nextSaved[link] = SavedTopicItem(
                link = link,
                titleZh = rec.optString("titleZh", ""),
                titleOriginal = rec.optString("titleOriginal", ""),
                summary = rec.optString("summary", ""),
                source = rec.optString("source", ""),
                lang = rec.optString("lang", "zh"),
                publishedDisplay = rec.optString("publishedDisplay", ""),
                stars = rec.optInt("stars", 1).coerceIn(1, 5),
                deptId = resolvedDept.id,
                deptName = resolvedDept.name,
                savedDate = savedDate,
                savedAtMs = sMs,
                updatedAtMs = uMs,
                note = rec.optString("note", "")
            )
        }

        persistSavedTopics(nextSaved.values.toList())
        persistDeletedTombstones(nextDeleted)
        return getSavedTopicMap()
    }

    /** 檢查收藏新聞是否已超過 1 年（365 天） */
    private fun isExpiredOverOneYear(savedAtMs: Long, savedDate: String, nowMs: Long): Boolean {
        if (savedAtMs > 0L) {
            return (nowMs - savedAtMs) > TOPIC_RETENTION_MS
        }
        if (savedDate.isNotBlank()) {
            val parsedMs = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Taipei")
                }.parse(savedDate)?.time
            }.getOrNull()
            if (parsedMs != null && parsedMs > 0L) {
                return (nowMs - parsedMs) > TOPIC_RETENTION_MS
            }
        }
        return false
    }

    private fun getDeletedTombstones(): Map<String, Long> {
        val raw = prefs.getString(KEY_DELETED_TOPICS_JSON, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val nowMs = System.currentTimeMillis()
            val out = linkedMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val ts = obj.optLong(k, 0L)
                if (ts > 0L && (nowMs - ts) <= TOMBSTONE_TTL_MS) {
                    out[k] = ts
                }
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun markDeletedTombstone(link: String, deletedAtMs: Long) {
        val current = getDeletedTombstones().toMutableMap()
        current[link] = deletedAtMs
        persistDeletedTombstones(current)
    }

    private fun clearDeletedTombstone(link: String) {
        val current = getDeletedTombstones().toMutableMap()
        if (current.remove(link) != null) {
            persistDeletedTombstones(current)
        }
    }

    private fun persistDeletedTombstones(map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_DELETED_TOPICS_JSON, obj.toString()).apply()
    }

    private fun persistSavedTopics(items: List<SavedTopicItem>) {
        val arr = JSONArray()
        items.sortedByDescending { it.savedAtMs }.forEach { itItem ->
            val obj = JSONObject().apply {
                put("link", itItem.link)
                put("titleZh", itItem.titleZh)
                put("titleOriginal", itItem.titleOriginal)
                put("summary", itItem.summary)
                put("source", itItem.source)
                put("lang", itItem.lang)
                put("publishedDisplay", itItem.publishedDisplay)
                put("stars", itItem.stars)
                put("deptId", itItem.deptId)
                put("deptName", itItem.deptName)
                put("savedDate", itItem.savedDate)
                put("savedAtMs", itItem.savedAtMs)
                put("updatedAtMs", itItem.updatedAtMs)
                put("note", itItem.note)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SAVED_TOPICS_JSON, arr.toString()).apply()
    }

    fun formattedAlarmTime(): String = String.format("%02d:%02d", alarmHour, alarmMinute)

    companion object {
        /** 解析題庫項目的 yyyy-MM-dd 收錄日期，若缺漏則以 savedAtMs 依台北時區換算 */
        fun resolveTopicDateYmd(item: SavedTopicItem): String {
            val raw = item.savedDate.trim().take(10)
            if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(raw)) return raw
            if (item.savedAtMs > 0L) {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Taipei")
                }
                return sdf.format(Date(item.savedAtMs))
            }
            return ""
        }

        private const val PREFS_NAME = "jarvis_health_briefing_prefs"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_HOUR = "alarm_hour"
        private const val KEY_ALARM_MINUTE = "alarm_minute"
        private const val KEY_BRIEFING_COUNT = "briefing_count"
        private const val KEY_SPEECH_SPEED = "speech_speed"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_LIGHT_THEME = "light_theme"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_MANUAL_REFRESH_DATE = "manual_refresh_date"
        private const val KEY_MANUAL_REFRESH_COUNT = "manual_refresh_count"
        private const val KEY_LAST_MANUAL_REFRESH_MS = "last_manual_refresh_ms"
        private const val MAX_MANUAL_REFRESH_PER_DAY = 3
        private const val MIN_MANUAL_REFRESH_INTERVAL_MS = 3L * 60L * 60L * 1000L
        private const val KEY_SAVED_TOPICS_JSON = "saved_topics_json"
        private const val KEY_DELETED_TOPICS_JSON = "deleted_topics_json"
        private const val KEY_GDRIVE_WEBHOOK_URL = "gdrive_webhook_url"
        private const val KEY_GDRIVE_AUTO_BACKUP = "gdrive_auto_backup"
        private const val KEY_LAST_BACKUP_STATUS = "last_backup_status"
        private const val KEY_LAST_SYNC_STATUS = "last_sync_status"

        private const val TOMBSTONE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val TOPIC_RETENTION_MS = 365L * 24L * 60L * 60L * 1000L

        const val DEFAULT_BASE_URL = "https://phillip0811.github.io/health-news-briefing/"
    }
}
