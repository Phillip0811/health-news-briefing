package tw.health20.jarvisbriefing.data

import android.content.Context
import android.util.Base64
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
 * Google Drive 雙向同步＆備份工具：
 * 1. 可產生包含「我的題庫（含 12 大科別）」與今日最新晨報 JSON 的完整備份檔案。
 * 2. 若使用者在設定頁填寫 Google Apps Script 網址，除每日播報後自動備份外，
 *    也能與電腦網頁版進行「全自動雲端雙向同步題庫」。
 */
object GoogleDriveBackup {

    fun todayDateTaipei(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("Asia/Taipei")
        return sdf.format(Date())
    }

    /** 組合一份完整的本機題庫＋當日晨報 JSON 字串 */
    fun buildBackupJson(context: Context): String {
        val prefs = PrefsStore(context)
        val repo = BriefingRepository(context)
        val todayStr = todayDateTaipei()
        val topics = prefs.getSavedTopics()

        val topicsArr = JSONArray()
        topics.forEach { t ->
            topicsArr.put(
                JSONObject().apply {
                    put("deptId", t.deptId)
                    put("deptName", t.deptName)
                    put("stars", t.stars)
                    put("titleZh", t.titleZh)
                    put("titleOriginal", t.titleOriginal)
                    put("source", t.source)
                    put("publishedDisplay", t.publishedDisplay)
                    put("savedDate", t.savedDate)
                    put("link", t.link)
                    put("note", t.note)
                }
            )
        }

        val todayFile = File(context.filesDir, "history/$todayStr.json")
        val latestDates = repo.listHistoryDates()
        val rawToday = when {
            todayFile.exists() -> todayFile.readText(Charsets.UTF_8)
            latestDates.isNotEmpty() -> {
                val f = File(context.filesDir, "history/${latestDates.first()}.json")
                if (f.exists()) f.readText(Charsets.UTF_8) else ""
            }
            else -> ""
        }

        return JSONObject().apply {
            put("app", "健人晨報")
            put("backupDate", todayStr)
            put("savedTopicsCount", topics.size)
            put("savedTopics", topicsArr)
            if (rawToday.isNotBlank()) {
                runCatching { put("latestBriefing", JSONObject(rawToday)) }
            }
        }.toString(2)
    }

    /**
     * 將「我的題庫」與今日晨報上傳至使用者的 Google Apps Script Webhook（支援 302 轉址）
     * 回傳 Pair(是否成功, 狀態說明文字)
     */
    suspend fun uploadToWebhook(context: Context): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val prefs = PrefsStore(context)
        val webhookUrl = prefs.gdriveWebhookUrl.trim()
        if (webhookUrl.isBlank()) {
            return@withContext Pair(false, "尚未設定 Google Drive 備份網址")
        }

        val dateStr = todayDateTaipei()
        val backupJson = buildBackupJson(context)
        val encodedBackup = Base64.encodeToString(backupJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        val filesArr = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("name", "健人晨報_題庫與簡報_$dateStr.json")
                    put("mimeType", "application/json")
                    put("base64", encodedBackup)
                }
            )
        }

        val payload = JSONObject().apply {
            put("date", dateStr)
            put("files", filesArr)
        }.toString()

        return@withContext try {
            val responseText = postJsonFollowingRedirects(webhookUrl, payload)
            val timeNow = SimpleDateFormat("MM/dd HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Taipei")
            }.format(Date())
            if (isInvalidJsonResponse(responseText)) {
                val msg = "雲端回傳非 JSON，請確認「誰可以存取」為「所有人」"
                prefs.lastBackupStatus = msg
                return@withContext Pair(false, msg)
            }
            val ok = responseText.contains("\"ok\":true") || responseText.contains("\"ok\": true")
            val msg = if (ok) {
                "已備份至 Google Drive（$timeNow）"
            } else {
                "備份回應異常（$timeNow）"
            }
            prefs.lastBackupStatus = msg
            Pair(ok, msg)
        } catch (e: Exception) {
            val msg = "備份失敗：${exceptionDetail(e)}"
            prefs.lastBackupStatus = msg
            Pair(false, msg)
        }
    }

    /**
     * 與電腦網頁版共用 Google Drive 題庫檔案，進行全自動雙向合併同步（LWW 防衝突）
     */
    suspend fun syncTopicsTwoWay(context: Context): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val prefs = PrefsStore(context)
        val webhookUrl = prefs.gdriveWebhookUrl.trim()
        if (webhookUrl.isBlank()) {
            return@withContext Pair(false, "尚未設定雲端同步網址")
        }

        val payload = JSONObject().apply {
            put("action", "sync_topics")
            put("topics", prefs.buildSyncTopicsJson())
        }.toString()

        return@withContext try {
            val responseText = postJsonFollowingRedirects(webhookUrl, payload)
            if (isInvalidJsonResponse(responseText)) {
                val msg = "雲端回傳非 JSON，請確認「誰可以存取」為「所有人」"
                prefs.lastSyncStatus = msg
                return@withContext Pair(false, msg)
            }
            val root = JSONObject(responseText)
            val ok = root.optBoolean("ok", false)
            val cloudTopics = root.optJSONObject("topics")
            val timeNow = SimpleDateFormat("MM/dd HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Taipei")
            }.format(Date())

            if (ok && cloudTopics != null) {
                val merged = prefs.applyCloudSyncTopics(cloudTopics)
                val msg = "已與雲端雙向同步（$timeNow，共 ${merged.size} 則）"
                prefs.lastSyncStatus = msg
                Pair(true, msg)
            } else {
                val errDetail = root.optString("error", "回應異常")
                val msg = "同步回應異常（$timeNow：$errDetail）"
                prefs.lastSyncStatus = msg
                Pair(false, msg)
            }
        } catch (e: Exception) {
            val msg = "同步失敗：${exceptionDetail(e)}"
            prefs.lastSyncStatus = msg
            Pair(false, msg)
        }
    }

    private fun isInvalidJsonResponse(text: String): Boolean {
        val trimmed = text.trimStart()
        return trimmed.startsWith("<") || text.contains("accounts.google.com", ignoreCase = true)
    }

    private fun exceptionDetail(e: Exception): String {
        return e.message?.take(80)?.ifBlank { e.javaClass.simpleName } ?: e.javaClass.simpleName
    }

    private fun postJsonFollowingRedirects(urlStr: String, jsonBody: String): String {
        // 先驗證 Apps Script 網址格式，提前給出明確修正指引
        if (!urlStr.startsWith("https://script.google.com/macros/s/")) {
            throw IllegalStateException("網址必須為 https://script.google.com/macros/s/...")
        }
        if (urlStr.endsWith("/dev") || urlStr.endsWith("/edit")) {
            throw IllegalStateException("請改用 /exec 正式部署網址（勿用 /dev 或 /edit）")
        }

        var currentUrl = urlStr
        var method = "POST"
        // 允許最多 8 次轉址並支援相對路徑解析
        for (hop in 0..7) {
            if (currentUrl.contains("accounts.google.com", ignoreCase = true)) {
                throw IllegalStateException("被導向 Google 登入頁，請將權限設為「所有人」")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 30000
                requestMethod = method
                setRequestProperty("User-Agent", "JianRenBriefingAndroid/1.0")
                if (method == "POST") {
                    doOutput = true
                    // 採 text/plain; charset=utf-8 與網頁版一致，避免 Apps Script CORS 問題
                    setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                }
            }
            if (method == "POST") {
                conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            if (code in 300..308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) {
                    throw IllegalStateException("雲端轉址缺少目標網址（HTTP $code）")
                }
                currentUrl = URL(URL(currentUrl), loc).toString()
                if (currentUrl.contains("accounts.google.com", ignoreCase = true)) {
                    throw IllegalStateException("被導向 Google 登入頁，請將權限設為「所有人」")
                }
                // Google Apps Script POST 完成後會 302 導向回傳 JSON 的 GET 網址
                method = if (code == 307 || code == 308) "POST" else "GET"
                continue
            }
            val body = runCatching {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrElse { "" }
            conn.disconnect()
            if (code !in 200..299) {
                val reason = when (code) {
                    401, 403 -> "Apps Script 權限不足（HTTP $code），請設「所有人」"
                    404 -> "找不到網址（HTTP 404），請確認 /exec 是否貼完整"
                    405 -> "Apps Script 尚未部署新版本（HTTP 405）"
                    else -> "雲端連線異常（HTTP $code）"
                }
                throw IllegalStateException(reason)
            }
            return body
        }
        throw IllegalStateException("雲端轉址次數過多（超過 8 次）")
    }
}
