package tw.health20.jarvisbriefing.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.alarm.AlarmScheduler
import tw.health20.jarvisbriefing.data.GoogleDriveBackup
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette
import kotlin.math.roundToInt

/**
 * 設定頁：
 * - 介面配色切換（深色模式 / 白天明亮模式）
 * - 每日播報時間、TTS 備援則數、語音速度、GitHub Pages 網址
 * - Google Drive 雙向同步＆每日備份設定、立即測試與直接存檔到手機 Google 雲端硬碟
 * - 底部「關於健人晨報」版本說明（v1.0.6）與版權宣告
 */
@Composable
fun SettingsScreen(
    isLightTheme: Boolean,
    onSetLightTheme: (Boolean) -> Unit,
    onSaveSettings: (enabled: Boolean, hour: Int, minute: Int, count: Int, speed: Float, url: String) -> Unit,
    onTestPlayNow: () -> Unit,
    onTestAlarm10Sec: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onTopicsSynced: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { PrefsStore(context) }
    val palette = LocalAppPalette.current
    val scope = rememberCoroutineScope()

    var alarmEnabled by remember { mutableStateOf(prefs.alarmEnabled) }
    var alarmHour by remember { mutableIntStateOf(prefs.alarmHour) }
    var alarmMinute by remember { mutableIntStateOf(prefs.alarmMinute) }
    var briefingCount by remember { mutableIntStateOf(prefs.briefingCount) }
    var speechSpeed by remember { mutableFloatStateOf(prefs.speechSpeed) }
    var baseUrl by remember { mutableStateOf(prefs.baseUrl) }

    var gdriveAutoBackup by remember { mutableStateOf(prefs.gdriveAutoBackup) }
    var gdriveWebhookUrl by remember { mutableStateOf(prefs.gdriveWebhookUrl) }
    var backupStatus by remember { mutableStateOf(prefs.lastBackupStatus) }
    var isBackingUp by remember { mutableStateOf(false) }
    var syncStatus by remember { mutableStateOf(prefs.lastSyncStatus) }
    var isSyncing by remember { mutableStateOf(false) }

    var feedbackMsg by remember { mutableStateOf<String?>(null) }
    var showReleaseDialog by remember { mutableStateOf(false) }
    var showCopyrightDialog by remember { mutableStateOf(false) }

    // 系統檔案建立器：免設定腳本也能直接選「Google 雲端硬碟」存檔
    val exportDriveDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val jsonText = GoogleDriveBackup.buildBackupJson(context)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(jsonText.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                val msg = "已匯出備份檔（可儲存至 Google 雲端硬碟）"
                prefs.lastBackupStatus = msg
                backupStatus = msg
            }.onFailure {
                backupStatus = "匯出失敗：${it.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "晨報系統設定",
            color = palette.text,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold
        )

        // 0. 介面配色切換（深色模式 vs 白天明亮）
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "介面配色模式",
                    color = palette.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "可依早上光線或閱讀習慣隨時切換深色與白天明亮模式",
                    color = palette.textMuted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onSetLightTheme(false) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (!isLightTheme) palette.primary else palette.surfaceSoft,
                            contentColor = if (!isLightTheme) palette.onPrimary else palette.text
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("🌙 深色模式", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onSetLightTheme(true) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLightTheme) palette.primary else palette.surfaceSoft,
                            contentColor = if (isLightTheme) palette.onPrimary else palette.text
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("☀️ 白天明亮", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 1. 每日自動播報鬧鐘時間
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "每日自動播報鬧鐘",
                            color = palette.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "準點響起前 5 分鐘會先預載雲端新聞與 MP3",
                            color = palette.textMuted,
                            fontSize = 14.sp
                        )
                    }
                    Switch(
                        checked = alarmEnabled,
                        onCheckedChange = { alarmEnabled = it }
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = String.format("播報時間：%02d:%02d", alarmHour, alarmMinute),
                    color = palette.primary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { alarmHour = (alarmHour + 23) % 24 },
                        modifier = Modifier.weight(1f)
                    ) { Text("時 -1") }
                    OutlinedButton(
                        onClick = { alarmHour = (alarmHour + 1) % 24 },
                        modifier = Modifier.weight(1f)
                    ) { Text("時 +1") }
                    OutlinedButton(
                        onClick = { alarmMinute = (alarmMinute + 55) % 60 },
                        modifier = Modifier.weight(1f)
                    ) { Text("分 -5") }
                    OutlinedButton(
                        onClick = { alarmMinute = (alarmMinute + 5) % 60 },
                        modifier = Modifier.weight(1f)
                    ) { Text("分 +5") }
                }
            }
        }

        // 2. 播報則數與語音速度
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "備援 TTS 播報則數：$briefingCount 則",
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "當離線或改用手機內建中文語音朗讀時要念幾則標題",
                    color = palette.textMuted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 60).forEach { countOption ->
                        OutlinedButton(
                            onClick = { briefingCount = countOption },
                            border = BorderStroke(
                                1.dp,
                                if (briefingCount == countOption) palette.primary else palette.border
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "$countOption 則",
                                color = if (briefingCount == countOption) palette.primary else palette.text
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                val speedDisplay = String.format("%.2fx", speechSpeed)
                Text(
                    text = "語音播放速度：$speedDisplay",
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = speechSpeed,
                    onValueChange = {
                        speechSpeed = (it * 20f).roundToInt() / 20f
                    },
                    valueRange = 0.85f..1.50f
                )
            }
        }

        // 3. Google Drive 雙向同步＆每日自動備份
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "☁️ Google Drive 雙向同步＆每日備份",
                            color = palette.text,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "填入同一組 Apps Script 網址，即可自動與電腦網頁版雙向同步「我的題庫」，並於每日播報後自動備份",
                            color = palette.textMuted,
                            fontSize = 13.sp
                        )
                    }
                    Switch(
                        checked = gdriveAutoBackup,
                        onCheckedChange = { gdriveAutoBackup = it }
                    )
                }

                OutlinedTextField(
                    value = gdriveWebhookUrl,
                    onValueChange = { gdriveWebhookUrl = it },
                    label = { Text("Google Apps Script 同步／備份網址") },
                    placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "題庫同步：$syncStatus",
                    color = palette.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Button(
                    onClick = {
                        prefs.gdriveWebhookUrl = gdriveWebhookUrl
                        scope.launch {
                            isSyncing = true
                            val (ok, msg) = GoogleDriveBackup.syncTopicsTwoWay(context)
                            syncStatus = msg
                            if (ok) onTopicsSynced()
                            isSyncing = false
                        }
                    },
                    enabled = !isSyncing,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isSyncing) "雙向同步題庫中…" else "🔄 立即雲端雙向同步題庫",
                        color = palette.onPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "每日備份：$backupStatus",
                    color = palette.textMuted,
                    fontSize = 14.sp
                )

                Button(
                    onClick = {
                        prefs.gdriveAutoBackup = gdriveAutoBackup
                        prefs.gdriveWebhookUrl = gdriveWebhookUrl
                        scope.launch {
                            isBackingUp = true
                            val (_, msg) = GoogleDriveBackup.uploadToWebhook(context)
                            backupStatus = msg
                            isBackingUp = false
                        }
                    },
                    enabled = !isBackingUp,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryDim),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isBackingUp) "上傳備份中…" else "☁️ 立即雲端自動備份測試",
                        color = palette.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = {
                        val todayStr = GoogleDriveBackup.todayDateTaipei()
                        exportDriveDocLauncher.launch("健人晨報備份_$todayStr.json")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("📤 直接存檔到手機 Google 雲端硬碟（免設定）", fontSize = 14.sp)
                }
            }
        }

        // 4. GitHub Pages 雲端資料網址
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "雲端資料網址（GitHub Pages）",
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { baseUrl = PrefsStore.DEFAULT_BASE_URL }
                ) {
                    Text("恢復預設網址")
                }
            }
        }

        Button(
            onClick = {
                prefs.gdriveAutoBackup = gdriveAutoBackup
                prefs.gdriveWebhookUrl = gdriveWebhookUrl
                onSaveSettings(alarmEnabled, alarmHour, alarmMinute, briefingCount, speechSpeed, baseUrl)
                val preloadMin = (alarmHour * 60 + alarmMinute - 5 + 1440) % 1440
                val preloadStr = String.format("%02d:%02d", preloadMin / 60, preloadMin % 60)
                val alarmStr = String.format("%02d:%02d", alarmHour, alarmMinute)
                feedbackMsg = if (alarmEnabled) {
                    "已儲存！預載時間：$preloadStr，準點播報：$alarmStr"
                } else {
                    "已儲存設定（每日自動鬧鐘目前已關閉）"
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
        ) {
            Text(
                text = "💾 儲存設定並更新鬧鐘排程",
                color = palette.onPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (feedbackMsg != null) {
            Text(
                text = feedbackMsg!!,
                color = palette.green,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // 5. 測試與權限檢查區
        Card(
            colors = CardDefaults.cardColors(containerColor = palette.card),
            border = BorderStroke(1.dp, palette.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "測試與權限診斷",
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onTestPlayNow,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryDim),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🎧 立即測試播放晨報（含進場音樂）", color = palette.primary, fontSize = 15.sp)
                }
                OutlinedButton(
                    onClick = {
                        onTestAlarm10Sec()
                        feedbackMsg = "已設定 10 秒後響鈴測試！請先鎖定螢幕或切回桌面等候。"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text("⏰ 測試 10 秒後精確鬧鐘自動播報", fontSize = 15.sp)
                }
                OutlinedButton(
                    onClick = onOpenOnboarding,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    val exactTxt = if (AlarmScheduler.canScheduleExact(context)) "已授權" else "未授權"
                    Text("🛡️ 重開權限引導與防殺設定（精確鬧鐘：$exactTxt）", fontSize = 14.sp)
                }
            }
        }

        // 6. 關於健人晨報（參考「記帳小飛」範本設計）
        AboutSectionCard(
            onOpenReleaseNotes = { showReleaseDialog = true },
            onOpenCopyright = { showCopyrightDialog = true }
        )

        Spacer(Modifier.height(16.dp))
    }

    if (showReleaseDialog) {
        AlertDialog(
            onDismissRequest = { showReleaseDialog = false },
            title = { Text("Release 版本說明", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "● v1.0.7（目前版本）\n" +
                        "・開場音樂換新並優化快取更新機制\n" +
                        "・晨報語音開場改為「飛哥早安」\n" +
                        "・排除「後續最新進展」與藥廠公關新聞稿，每日上限 300 則\n" +
                        "・我的題庫（收藏）自動清理超過 1 年的舊新聞\n\n" +
                        "● v1.0.6\n" +
                        "・新增「電腦網頁版 ↔ 手機 App」全自動雲端雙向同步題庫（透過 Google Drive Apps Script）\n" +
                        "・支援跨裝置新增、改科別、備註保留與移除同步（自動防衝突合併）\n\n" +
                        "● v1.0.5\n" +
                        "・新增第 3 科「肝膽腸胃新陳代謝」（共 9 大醫療科別）\n" +
                        "・修正並強化《神隱少女・千與千尋》開場進場音樂播放相容性\n" +
                        "・語音晨報升級為精選前 60 則且不報來源，節省收聽時間\n" +
                        "・更換全新立體書本版《健人晨報》APP LOGO\n\n" +
                        "● v1.0.4\n" +
                        "・開場進場音樂更換為《神隱少女・千與千尋》\n" +
                        "・強化雲端抓取防快取機制（每次更新即時取得最新晨報與語音）\n\n" +
                        "● v1.0.3\n" +
                        "・正式改採 Release 最佳化編譯與簽章打包（體積精簡、效能更佳）\n" +
                        "・桌面 Widget「健人晨報：一鍵播報」改為精簡 2×1 尺寸\n" +
                        "・支援日本健康媒體（日翻繁中＋日漢並陳）\n" +
                        "・大幅擴充台灣 TVBS 健康2.0、中港媒體、食藥署紅綠燈、名醫/中醫專搜與國際四大醫學期刊\n\n" +
                        "● v1.0.2\n" +
                        "・徹底消除「製作人早安」開頭 Fade-in 漸強\n" +
                        "・新增 2 個桌面 Widgets（一鍵播報／今日重點）\n" +
                        "・精確顯示「下一個節氣的日期及名稱」\n" +
                        "・新增每日播報後自動備份至 Google Drive\n\n" +
                        "● v1.0.1\n" +
                        "・更名「健人晨報」、新 LOGO、山手線發車音樂、白天明亮模式與「我的題庫」\n\n" +
                        "● v1.0.0-mvp\n" +
                        "・07:15 精確鬧鐘＋07:10 雲端預載＋昨日快取／TTS 備援",
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showReleaseDialog = false }) {
                    Text("關閉")
                }
            }
        )
    }

    if (showCopyrightDialog) {
        AlertDialog(
            onDismissRequest = { showCopyrightDialog = false },
            title = { Text("版權聲明與免責宣告", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Copyright © 2026 Phillip Hsu. All rights reserved.\n\n" +
                        "1. 本應用程式「健人晨報」之介面設計、程式碼與專屬圖文素材，版權均屬 Phillip Hsu 所有，保留一切權利。\n" +
                        "2. 各新聞來源之報導內容、照片與著作權皆歸原新聞媒體所有；本程式僅彙整公開 RSS 標題、簡短摘要與原文連結，點擊標題將導向原媒體網站閱讀。\n" +
                        "3. 您的「我的題庫」收錄清單與個人設定僅儲存於使用者本機裝置或使用者自行指定之 Google Drive 雲端空間。",
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showCopyrightDialog = false }) {
                    Text("了解")
                }
            }
        )
    }
}

@Composable
private fun AboutSectionCard(
    onOpenReleaseNotes: () -> Unit,
    onOpenCopyright: () -> Unit
) {
    val palette = LocalAppPalette.current
    val badgeGreen = Color(0xFF16A34A)

    Card(
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.border),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "關於健人晨報",
                color = palette.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenReleaseNotes)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(badgeGreen)
                ) {
                    Text(
                        text = "!",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Release 版本說明（v1.0.7）",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "查看各版本更新項目與功能歷程\n（Android Release 正式版）",
                        color = palette.textMuted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
                Text(
                    text = "›",
                    color = palette.textMuted,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(palette.border)
            )
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenCopyright)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(badgeGreen.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = "©",
                        color = badgeGreen,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "版權聲明與免責宣告",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Copyright © 2026 Phillip Hsu. All rights reserved.",
                        color = palette.textMuted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
                Text(
                    text = "›",
                    color = palette.textMuted,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surfaceSoft)
                    .padding(14.dp)
            ) {
                Text(
                    text = "本應用程式「健人晨報」之設計、程式碼與圖文內容，版權均屬 Phillip Hsu 所有，保留一切權利。個人題庫與備份資料僅儲存於使用者本機裝置或使用者自行指定之雲端空間。",
                    color = palette.textMuted,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
            }
        }
    }
}
