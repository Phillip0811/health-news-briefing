package tw.health20.jarvisbriefing.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 使用者設定與選題狀態儲存中心（使用 Android SharedPreferences）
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

    /** 收藏新聞連結集合 */
    fun getFavoriteLinks(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(link: String): Set<String> {
        val updated = getFavoriteLinks().toMutableSet()
        if (updated.contains(link)) updated.remove(link) else updated.add(link)
        prefs.edit().putStringSet(KEY_FAVORITES, updated).apply()
        return updated
    }

    /** 已報導新聞連結集合 */
    fun getReportedLinks(): Set<String> =
        prefs.getStringSet(KEY_REPORTED, emptySet())?.toSet() ?: emptySet()

    fun toggleReported(link: String): Set<String> {
        val updated = getReportedLinks().toMutableSet()
        if (updated.contains(link)) updated.remove(link) else updated.add(link)
        prefs.edit().putStringSet(KEY_REPORTED, updated).apply()
        return updated
    }

    fun formattedAlarmTime(): String = String.format("%02d:%02d", alarmHour, alarmMinute)

    fun formattedPreloadTime(): String {
        val totalMin = (alarmHour * 60 + alarmMinute - 5 + 1440) % 1440
        return String.format("%02d:%02d", totalMin / 60, totalMin % 60)
    }

    companion object {
        private const val PREFS_NAME = "jarvis_health_briefing_prefs"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_HOUR = "alarm_hour"
        private const val KEY_ALARM_MINUTE = "alarm_minute"
        private const val KEY_BRIEFING_COUNT = "briefing_count"
        private const val KEY_SPEECH_SPEED = "speech_speed"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_FAVORITES = "favorite_links"
        private const val KEY_REPORTED = "reported_links"

        const val DEFAULT_BASE_URL = "https://phillip0811.github.io/health-news-briefing/"
    }
}
