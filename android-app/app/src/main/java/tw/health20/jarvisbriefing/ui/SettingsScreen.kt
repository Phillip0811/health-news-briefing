package tw.health20.jarvisbriefing.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedTextField
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.data.GoogleDriveBackup
import tw.health20.jarvisbriefing.data.PreferenceInsights
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.ui.components.Button3DVariant
import tw.health20.jarvisbriefing.ui.components.Elevated3DCard
import tw.health20.jarvisbriefing.ui.components.Gradient3DButton
import tw.health20.jarvisbriefing.ui.components.WheelTimeDialPicker
import tw.health20.jarvisbriefing.ui.theme.AppThemeMode
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette
import kotlin.math.roundToInt

/**
 * 設定頁：
 * - 四種護眼介面配色切換（深色／白天明亮／暖紙護眼風／靜謐鼠尾草綠）
 * - 每日播報時間、TTS 備援則數、語音速度、GitHub Pages 網址
 * - 每 3 日選題學習報告與 Google Drive 雙向同步＆每日備份設定
 * - 底部「關於健人晨報」版本說明（v1.1.0）與版權宣告
 */
@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    preferenceInsights: PreferenceInsights? = null,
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
    var alarmMinute by remember { mutableIntStateOf((prefs.alarmMinute / 10) * 10) }
    var briefingCount by remember { mutableIntStateOf(prefs.briefingCount) }
    var speechSpeed by remember { mutableFloatStateOf(prefs.speechSpeed) }
    var baseUrl by remember { mutableStateOf(prefs.baseUrl) }

    var gdriveAutoBackup by remember { mutableStateOf(prefs.gdriveAutoBackup) }
    var gdriveWebhookUrl by remember { mutableStateOf(prefs.gdriveWebhookUrl) }

    // 追蹤已儲存的設定快照，即時偵測是否有未儲存的變更
    var savedAlarmEnabled by remember { mutableStateOf(alarmEnabled) }
    var savedAlarmHour by remember { mutableIntStateOf(alarmHour) }
    var savedAlarmMinute by remember { mutableIntStateOf(alarmMinute) }
    var savedBriefingCount by remember { mutableIntStateOf(briefingCount) }
    var savedSpeechSpeed by remember { mutableFloatStateOf(speechSpeed) }
    var savedBaseUrl by remember { mutableStateOf(baseUrl) }
    var savedGdriveAutoBackup by remember { mutableStateOf(gdriveAutoBackup) }
    var savedGdriveWebhookUrl by remember { mutableStateOf(gdriveWebhookUrl) }

    val hasUnsavedChanges = alarmEnabled != savedAlarmEnabled ||
        alarmHour != savedAlarmHour ||
        alarmMinute != savedAlarmMinute ||
        briefingCount != savedBriefingCount ||
        kotlin.math.abs(speechSpeed - savedSpeechSpeed) > 0.001f ||
        baseUrl.trim().trimEnd('/') != savedBaseUrl.trim().trimEnd('/') ||
        gdriveAutoBackup != savedGdriveAutoBackup ||
        gdriveWebhookUrl.trim() != savedGdriveWebhookUrl.trim()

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
    ) {
        // 上方設定項目捲動區
        Column(
            modifier = Modifier
                .weight(1f)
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

        // 0. 介面配色切換
        Elevated3DCard(
            cornerRadius = 16.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "介面配色模式",
                    color = palette.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                val themeRows = listOf(
                    listOf(AppThemeMode.SOFT_SAGE, AppThemeMode.WARM_PAPER),
                    listOf(AppThemeMode.ROYAL_PURPLE_GOLD, AppThemeMode.RED_BLACK_PRO),
                    listOf(AppThemeMode.DARK, AppThemeMode.ESPORTS_TECH)
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 主打：晨光全寬膠囊按鈕
                    val clayMode = AppThemeMode.CLAY_PASTEL
                    val claySelected = themeMode == clayMode
                    Gradient3DButton(
                        onClick = { onSelectThemeMode(clayMode) },
                        variant = if (claySelected) Button3DVariant.PRIMARY else Button3DVariant.SECONDARY,
                        cornerRadius = 22.dp,
                        minHeight = 52.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(clayMode.previewColorHex))
                                .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("${clayMode.label}（黏土擬態推薦）", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                    themeRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { mode ->
                                val selected = themeMode == mode
                                Gradient3DButton(
                                    onClick = { onSelectThemeMode(mode) },
                                    variant = if (selected) Button3DVariant.PRIMARY else Button3DVariant.SECONDARY,
                                    cornerRadius = 12.dp,
                                    minHeight = 50.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(13.dp)
                                            .clip(CircleShape)
                                            .background(Color(mode.previewColorHex))
                                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(mode.label, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. 播報則數與語音速度
        Elevated3DCard(
            cornerRadius = 16.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "備援 TTS 播報則數：$briefingCount 則",
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 45, 60).forEach { countOption ->
                        val isOptSelected = briefingCount == countOption
                        Gradient3DButton(
                            onClick = { briefingCount = countOption },
                            variant = if (isOptSelected) Button3DVariant.PRIMARY else Button3DVariant.SECONDARY,
                            cornerRadius = 11.dp,
                            minHeight = 44.dp,
                            depth = 3.dp,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "$countOption 則",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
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
        Elevated3DCard(
            cornerRadius = 16.dp,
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
                    Text(
                        text = "☁️ Google Drive 雙向同步＆每日備份",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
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
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "題庫同步：$syncStatus",
                    color = palette.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Gradient3DButton(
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
                    variant = Button3DVariant.PRIMARY,
                    cornerRadius = 13.dp,
                    minHeight = 50.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isSyncing) "雙向同步題庫中…" else "🔄 立即雲端雙向同步題庫",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "每日備份：$backupStatus",
                    color = palette.textMuted,
                    fontSize = 14.sp
                )

                Gradient3DButton(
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
                    variant = Button3DVariant.SECONDARY,
                    cornerRadius = 13.dp,
                    minHeight = 48.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isBackingUp) "上傳備份中…" else "☁️ 立即雲端自動備份測試",
                        color = palette.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Gradient3DButton(
                    onClick = {
                        val todayStr = GoogleDriveBackup.todayDateTaipei()
                        exportDriveDocLauncher.launch("健人晨報備份_$todayStr.json")
                    },
                    variant = Button3DVariant.SECONDARY,
                    cornerRadius = 13.dp,
                    minHeight = 48.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("📤 直接存檔到手機 Google 雲端硬碟（免設定）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 4. GitHub Pages 雲端資料網址
        Elevated3DCard(
            cornerRadius = 16.dp,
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
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                // 防止將 Google Apps Script 同步網址誤貼到此欄位
                if (baseUrl.contains("script.google.com", ignoreCase = true)) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "⚠️ 這裡誤貼成 Google Apps Script 網址了！請按下方「恢復預設網址」，否則將無法讀取每日晨報。",
                        color = palette.red,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(10.dp))
                Gradient3DButton(
                    onClick = { baseUrl = PrefsStore.DEFAULT_BASE_URL },
                    variant = Button3DVariant.SECONDARY,
                    cornerRadius = 12.dp,
                    minHeight = 44.dp,
                    depth = 3.dp
                ) {
                    Text("恢復預設網址", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 5. 播放測試
        Elevated3DCard(
            cornerRadius = 16.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "播放測試",
                    color = palette.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Gradient3DButton(
                    onClick = onTestPlayNow,
                    variant = Button3DVariant.PRIMARY,
                    cornerRadius = 13.dp,
                    minHeight = 50.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🎧 立即測試播放晨報", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 每日自動播報鬧鐘時間（置於「關於健人晨報」正上方，精簡防誤觸滾輪轉盤）
        Elevated3DCard(
            cornerRadius = 16.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "每日自動播報鬧鐘",
                        color = palette.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = alarmEnabled,
                        onCheckedChange = { alarmEnabled = it }
                    )
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = String.format("播報時間：%02d:%02d", alarmHour, alarmMinute),
                    color = palette.primary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))

                WheelTimeDialPicker(
                    hour = alarmHour,
                    minute = alarmMinute,
                    onHourChange = { alarmHour = it },
                    onMinuteChange = { alarmMinute = it }
                )
            }
        }

        // 6. 關於健人晨報（參考「記帳小飛」範本設計）
        AboutSectionCard(
            onOpenReleaseNotes = { showReleaseDialog = true },
            onOpenCopyright = { showCopyrightDialog = true }
        )

            Spacer(Modifier.height(8.dp))
        }

        // 底部常駐固定黏土儲存列（永遠可見免往下捲動，並即時提醒未儲存變更）
        val saveBarShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = saveBarShape,
                    ambientColor = palette.clayOuterShadow.copy(alpha = 0.4f),
                    spotColor = palette.clayOuterShadow.copy(alpha = 0.5f)
                )
                .clip(saveBarShape)
                .background(palette.card)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        if (hasUnsavedChanges) palette.orange
                        else if (palette.isLight) Color.White.copy(alpha = 0.9f)
                        else palette.border
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (hasUnsavedChanges) {
                    Text(
                        text = "⚠️ 尚有未儲存的設定變更，請點擊下方按鈕儲存",
                        color = palette.orange,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                } else if (feedbackMsg != null) {
                    Text(
                        text = "✅ $feedbackMsg",
                        color = palette.green,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Gradient3DButton(
                    onClick = {
                        prefs.gdriveAutoBackup = gdriveAutoBackup
                        prefs.gdriveWebhookUrl = gdriveWebhookUrl
                        onSaveSettings(alarmEnabled, alarmHour, alarmMinute, briefingCount, speechSpeed, baseUrl)
                        savedAlarmEnabled = alarmEnabled
                        savedAlarmHour = alarmHour
                        savedAlarmMinute = alarmMinute
                        savedBriefingCount = briefingCount
                        savedSpeechSpeed = speechSpeed
                        savedBaseUrl = baseUrl
                        savedGdriveAutoBackup = gdriveAutoBackup
                        savedGdriveWebhookUrl = gdriveWebhookUrl
                        val preloadMin = (alarmHour * 60 + alarmMinute - 5 + 1440) % 1440
                        val preloadStr = String.format("%02d:%02d", preloadMin / 60, preloadMin % 60)
                        val alarmStr = String.format("%02d:%02d", alarmHour, alarmMinute)
                        feedbackMsg = if (alarmEnabled) {
                            "已儲存！預載：$preloadStr，準點播報：$alarmStr"
                        } else {
                            "已儲存設定（每日自動鬧鐘已關閉）"
                        }
                    },
                    variant = Button3DVariant.SUCCESS,
                    cornerRadius = 14.dp,
                    minHeight = 52.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "💾 儲存設定並更新鬧鐘排程",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }

    if (showReleaseDialog) {
        AlertDialog(
            onDismissRequest = { showReleaseDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = palette.card,
            title = { Text("Release 版本說明", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "● v1.1.0（目前版本）\n" +
                        "・「粉嫩黏土」改版為「☀️ 晨光」、「深色模式」改版為「🌙 深夜」，配色與新版網頁一致\n\n" +
                        "● v1.0.20\n" +
                        "・新增語音播報與新聞列表同步捲動：依真實語音時間對照表，播到哪一則自動亮起並平滑捲動到畫面中央\n" +
                        "・新增播放進度條（支援拖曳跳轉）、前後 15 秒快退／快進與倍速切換，以及每則新聞卡片「🔊」單則跳播按鈕\n" +
                        "・手動滑動列表自動暫停跟隨 8 秒並提供「回到播報中」懸浮按鈕；無時間表或篩選隱藏時自動安全降級與提醒\n" +
                        "・同步支援無障礙（TalkBack）「播報中」狀態朗讀與焦點保護\n\n" +
                        "● v1.0.19\n" +
                        "・全介面全面升級為 Claymorphism（黏土擬態）3D 蓬鬆立體風格：卡片、按鈕、篩選膠囊與底部主功能表均具備圓潤大圓角、雙層內陰影高光與 Q 彈按壓回饋\n" +
                        "・新增預設「🍬 粉嫩黏土」療癒色系，並同步為全系列配色套用溫潤柔和的黏土光澤與友善排版\n\n" +
                        "● v1.0.18\n" +
                        "・「刪指定日前收藏」按鈕改名為「刪除過期收藏」，並調整與「全部題庫」按鈕等寬\n" +
                        "・將「深色模式」與「電競科技」配色按鈕移至配色列表最下方\n\n" +
                        "● v1.0.17\n" +
                        "・對調「暖紙護眼風」與「電競科技」配色按鈕位置（深色／電競同列、霧綠／暖紙同列）\n" +
                        "・移除「我的題庫」中的「歷史日期」分頁，新增「刪除指定日期前收藏」功能（支援日曆選日、確認筆數與雲端同步刪除）\n" +
                        "・在「我的題庫」新增即時關鍵字搜尋功能，支援多關鍵字與科別聯動篩選\n\n" +
                        "● v1.0.16\n" +
                        "・將「每日自動播報鬧鐘」移至「關於健人晨報」正上方，避免瀏覽設定時頻繁誤滑\n" +
                        "・縮小雙欄滾輪時間選擇器並留出左右安全滑動區、提高單格滑動門檻，大幅降低誤觸\n\n" +
                        "● v1.0.15\n" +
                        "・重新設計「電競科技」配色：改為純霧黑底＋賽博黃主按鈕＋霓虹紅強調，與深色模式一眼區分\n" +
                        "・重新設計「高雅紫金」配色：改為珍珠白底＋純白卡片＋皇室深紫按鈕配香檳金字與金細框\n" +
                        "・將「儲存設定並更新鬧鐘排程」改為設定頁底部永遠固定的翡翠綠立體按鈕，並加入未儲存變更提醒\n\n" +
                        "● v1.0.14\n" +
                        "・每日自動播報鬧鐘雙欄滾輪時間選擇器調整為每 10 分鐘級距（00、10、20、30、40、50），撥轉設定更快速\n\n" +
                        "● v1.0.13\n" +
                        "・大幅精簡設定頁冗餘文字與說明卡片，畫面更清爽直覺\n" +
                        "・每日自動播報鬧鐘升級為滾輪轉盤（Dial）時間選擇器，上下滑動即可輕鬆設定時分\n" +
                        "・修復立體漸層主按鈕文字對比度，深色／紅黑／電競配色文字更清晰\n\n" +
                        "● v1.0.12\n" +
                        "・移除「白天明亮」配色（原使用者自動切換為暖紙護眼風）\n" +
                        "・新增「電競科技」（深黑霓虹藍＋賽博黃／霓虹紅）、「高雅紫金」（皇室深紫＋香檳金）、「紅黑專業」（專業正紅＋石墨灰黑），共 6 套高質感立體配色\n\n" +
                        "● v1.0.11\n" +
                        "・全面強化免開 App 一鍵停止／播放：修復鎖定螢幕媒體控制卡片，並將「停止」移至鎖定畫面緊湊列前排\n" +
                        "・桌面小工具（2×1／4×2）播報中自動切換為紅色「⏹ 停止」按鈕，點一下立刻停止\n" +
                        "・新增下拉控制中心「快速設定方塊（健人晨報播報）」，免解鎖下滑即可暫停／停止／播報\n" +
                        "・App 全分頁底部加入常駐立體迷你停止控制條，滑到任何位置都能一鍵停止\n" +
                        "・精簡 12 個冷門低價值資料來源並升級選題評分法則\n\n" +
                        "● v1.0.10\n" +
                        "・全介面升級 3D 立體質感：所有按鈕、篩選標籤與新聞卡片全面立體化並加入光澤漸層與按壓下沉手感\n" +
                        "・底部主功能表改造成等寬、大字、大圖示的立體按鈕，單手點擊更清楚順手\n" +
                        "・全面優化 4 種護眼配色（深色、白天明亮、暖紙護眼、鼠尾草綠），提高背景、卡片與文字對比度\n\n" +
                        "● v1.0.9\n" +
                        "・強化 Google Drive 雲端同步／備份錯誤診斷與多層轉址相容性（直接顯示明確異常原因）\n" +
                        "・新增「雲端資料網址」防誤貼警示，避免誤將 Apps Script 網址貼入 GitHub Pages 欄位\n\n" +
                        "● v1.0.8\n" +
                        "・醫療科別擴充為 12 大細分醫療科別\n" +
                        "・新增「康健雜誌」與「50+」健康媒體來源\n" +
                        "・新增每 3 日自動分析已選題庫入選原因，作為下週評分參考\n" +
                        "・介面新增「暖紙護眼風」與「靜謐鼠尾草綠」共 4 種護眼配色\n" +
                        "・新增手動更新節流保護（每日上限 3 次、間隔須超過 3 小時）\n\n" +
                        "● v1.0.7\n" +
                        "・排除「後續最新進展」與藥廠公關新聞稿，每日上限 300 則\n" +
                        "・我的題庫（收藏）自動清理超過 1 年的舊新聞\n\n" +
                        "● v1.0.6\n" +
                        "・新增「電腦網頁版 ↔ 手機 App」全自動雲端雙向同步題庫（透過 Google Drive Apps Script）\n" +
                        "・支援跨裝置新增、改科別、備註保留與移除同步（自動防衝突合併）\n\n" +
                        "● v1.0.5\n" +
                        "・語音晨報升級為精選前 60 則且不報來源，節省收聽時間\n" +
                        "・更換全新立體書本版《健人晨報》APP LOGO\n\n" +
                        "● v1.0.4\n" +
                        "・強化雲端抓取防快取機制（每次更新即時取得最新晨報）\n\n" +
                        "● v1.0.3\n" +
                        "・正式改採 Release 最佳化編譯與簽章打包（體積精簡、效能更佳）\n" +
                        "・桌面 Widget「健人晨報：一鍵播報」改為精簡 2×1 尺寸\n" +
                        "・支援日本健康媒體（日翻繁中＋日漢並陳）\n" +
                        "・大幅擴充台灣 TVBS 健康2.0、中港媒體、食藥署紅綠燈、名醫/中醫專搜與國際四大醫學期刊\n\n" +
                        "● v1.0.2\n" +
                        "・新增 2 個桌面 Widgets（一鍵播報／今日重點）\n" +
                        "・精確顯示「下一個節氣的日期及名稱」\n" +
                        "・新增每日播報後自動備份至 Google Drive\n\n" +
                        "● v1.0.1\n" +
                        "・更名「健人晨報」、白天明亮模式與「我的題庫」\n\n" +
                        "● v1.0.0-mvp\n" +
                        "・07:15 精確鬧鐘＋07:10 雲端預載＋昨日快取／TTS 備援",
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Gradient3DButton(
                    onClick = { showReleaseDialog = false },
                    variant = Button3DVariant.PRIMARY,
                    cornerRadius = 11.dp,
                    minHeight = 40.dp,
                    depth = 3.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text("關閉", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showCopyrightDialog) {
        AlertDialog(
            onDismissRequest = { showCopyrightDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = palette.card,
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
                Gradient3DButton(
                    onClick = { showCopyrightDialog = false },
                    variant = Button3DVariant.PRIMARY,
                    cornerRadius = 11.dp,
                    minHeight = 40.dp,
                    depth = 3.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text("了解", fontSize = 15.sp, fontWeight = FontWeight.Bold)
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

    Elevated3DCard(
        cornerRadius = 18.dp,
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
                        text = "Release 版本說明（v1.1.0）",
                        color = palette.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Android Release 正式版",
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
        }
    }
}
