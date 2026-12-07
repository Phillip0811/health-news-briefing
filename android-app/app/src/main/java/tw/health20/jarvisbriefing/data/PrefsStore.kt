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

    /** TTS 備援播報則數（預設 45 則） */
    var briefingCount: Int
        get() = prefs.getInt(KEY_BRIEFING_COUNT, 45)
        set(value) = prefs.edit().putInt(KEY_BRIEFING_COUNT, value.coerceIn(5, 60)).apply()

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

    /** 介面配色：true = 白天明亮模式；false = 深色模式（預設） */
    var isLightTheme: Boolean
        get() = prefs.getBoolean(KEY_LIGHT_THEME, false)
        set(value) = prefs.edit().putBoolean(KEY_LIGHT_THEME, value).apply()

    /** Google Apps Script 自動備份網址（留空代表尚未啟用雲端自動備份） */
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

    /** 讀取所有已收入「我的題庫」的新聞清單（依收錄時間由新到舊排序） */
    fun getSavedTopics(): List<SavedTopicItem> {
        val raw = prefs.getString(KEY_SAVED_TOPICS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val link = o.optString("link", "")
                    if (link.isBlank()) continue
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
                            deptName = o.optString("deptName", "心腦血管神經科"),
                            savedDate = o.optString("savedDate", ""),
                            savedAtMs = o.optLong("savedAtMs", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.savedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 取得以原文網址為 Key 的題庫查詢表 */
    fun getSavedTopicMap(): Map<String, SavedTopicItem> =
        getSavedTopics().associateBy { it.link }

    /** 切換收入或移出「我的題庫」 */
    fun toggleTopicBank(article: NewsArticle, deptId: Int, deptName: String): Map<String, SavedTopicItem> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        if (current.containsKey(article.link)) {
            current.remove(article.link)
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
                savedDate = sdf.format(Date()),
                savedAtMs = System.currentTimeMillis()
            )
        }
        persistSavedTopics(current.values.toList())
        return current
    }

    /** 更新題庫內某則新聞的醫療科別分類 */
    fun updateTopicDepartment(link: String, deptId: Int, deptName: String): Map<String, SavedTopicItem> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        val existing = current[link] ?: return current
        current[link] = existing.copy(deptId = deptId, deptName = deptName)
        persistSavedTopics(current.values.toList())
        return current
    }

    /** 從「我的題庫」移除單則新聞 */
    fun removeTopic(link: String): Map<String, SavedTopicItem> {
        val current = getSavedTopics().associateBy { it.link }.toMutableMap()
        current.remove(link)
        persistSavedTopics(current.values.toList())
        return current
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
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SAVED_TOPICS_JSON, arr.toString()).apply()
    }

    fun formattedAlarmTime(): String = String.format("%02d:%02d", alarmHour, alarmMinute)

    companion object {
        private const val PREFS_NAME = "jarvis_health_briefing_prefs"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_HOUR = "alarm_hour"
        private const val KEY_ALARM_MINUTE = "alarm_minute"
        private const val KEY_BRIEFING_COUNT = "briefing_count"
        private const val KEY_SPEECH_SPEED = "speech_speed"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_LIGHT_THEME = "light_theme"
        private const val KEY_SAVED_TOPICS_JSON = "saved_topics_json"
        private const val KEY_GDRIVE_WEBHOOK_URL = "gdrive_webhook_url"
        private const val KEY_GDRIVE_AUTO_BACKUP = "gdrive_auto_backup"
        private const val KEY_LAST_BACKUP_STATUS = "last_backup_status"

        const val DEFAULT_BASE_URL = "https://phillip0811.github.io/health-news-briefing/"
    }
}
