package tw.health20.jarvisbriefing

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.alarm.AlarmScheduler
import tw.health20.jarvisbriefing.data.BriefingRepository
import tw.health20.jarvisbriefing.data.DEFAULT_DEPARTMENTS
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.GoogleDriveBackup
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.service.BriefingPlaybackService
import tw.health20.jarvisbriefing.ui.HistoryScreen
import tw.health20.jarvisbriefing.ui.OnboardingScreen
import tw.health20.jarvisbriefing.ui.SettingsScreen
import tw.health20.jarvisbriefing.ui.TodayScreen
import tw.health20.jarvisbriefing.ui.components.Bottom3DNavBar
import tw.health20.jarvisbriefing.ui.components.BottomNavTabSpec
import tw.health20.jarvisbriefing.ui.components.Button3DVariant
import tw.health20.jarvisbriefing.ui.components.Elevated3DCard
import tw.health20.jarvisbriefing.ui.components.Gradient3DButton
import tw.health20.jarvisbriefing.ui.theme.AppThemeMode
import tw.health20.jarvisbriefing.ui.theme.JarvisBriefingTheme
import tw.health20.jarvisbriefing.ui.theme.LocalAppPalette
import tw.health20.jarvisbriefing.widget.BriefingWidgetUpdater

/**
 * 《健人晨報》Android App 主進入點
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = PrefsStore(this)
        if (prefs.onboardingDone && prefs.alarmEnabled) {
            AlarmScheduler.rescheduleDailyAlarms(this)
        }

        setContent {
            val initialMode = remember { AppThemeMode.fromKey(prefs.themeModeKey) }
            var themeMode by remember { mutableStateOf(initialMode) }

            JarvisBriefingTheme(themeMode = themeMode) {
                ApplySystemBarStyle()
                BriefingAppRoot(
                    themeMode = themeMode,
                    onChangeThemeMode = { mode ->
                        prefs.themeModeKey = mode.key
                        themeMode = mode
                    }
                )
            }
        }
    }
}

@Composable
private fun ApplySystemBarStyle() {
    val view = LocalView.current
    val palette = LocalAppPalette.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = palette.bg.toArgb()
            window.navigationBarColor = palette.navBarBg.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = palette.isLight
            controller.isAppearanceLightNavigationBars = palette.isLight
        }
    }
}

@Composable
private fun BriefingAppRoot(
    themeMode: AppThemeMode,
    onChangeThemeMode: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { PrefsStore(context) }
    val repository = remember { BriefingRepository(context) }
    val palette = LocalAppPalette.current

    var showOnboarding by remember { mutableStateOf(!prefs.onboardingDone) }
    var currentTab by remember { mutableIntStateOf(0) }

    var todayBriefing by remember { mutableStateOf<DailyBriefing?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshNotice by remember { mutableStateOf<String?>(null) }

    var savedTopicMap by remember { mutableStateOf(prefs.getSavedTopicMap()) }

    val playbackState by BriefingPlaybackService.playbackState.collectAsState()

    fun syncTopicsWithCloud() {
        if (prefs.gdriveWebhookUrl.isBlank()) return
        scope.launch {
            val (ok, _) = GoogleDriveBackup.syncTopicsTwoWay(context)
            if (ok) {
                savedTopicMap = prefs.getSavedTopicMap()
            }
        }
    }

    fun refreshTodayData(manualUserClick: Boolean) {
        if (manualUserClick) {
            val check = prefs.checkManualRefreshAllowed()
            if (!check.allowed) {
                refreshNotice = check.message
                return
            }
        }
        scope.launch {
            isLoading = true
            errorMessage = null
            if (manualUserClick) refreshNotice = null
            val loaded = repository.loadTodayOrCached(forceNetwork = true)
            if (loaded != null) {
                todayBriefing = loaded
                BriefingWidgetUpdater.updateAllWidgets(context)
                if (manualUserClick && !loaded.isCachedFallback) {
                    prefs.recordManualRefresh()
                    val after = prefs.checkManualRefreshAllowed()
                    refreshNotice = "已更新最新晨報（今日剩餘 ${after.remainingToday}/3 次手動更新，需間隔 3 小時）"
                }
            } else {
                errorMessage = "無法連線取得雲端晨報，且本機尚無快取資料，請檢查網路或設定頁網址。"
            }
            isLoading = false
        }
        syncTopicsWithCloud()
    }

    LaunchedEffect(Unit) {
        val cached = repository.loadTodayOrCached(forceNetwork = false)
        if (cached != null && cached.date == repository.todayDateTaipei()) {
            todayBriefing = cached
            syncTopicsWithCloud()
        } else {
            refreshTodayData(manualUserClick = false)
        }
    }

    fun sendPlaybackAction(action: String, extras: (Intent.() -> Unit)? = null) {
        val intent = Intent(context, BriefingPlaybackService::class.java).apply {
            this.action = action
            extras?.invoke(this)
        }
        val needsForeground = action == BriefingPlaybackService.ACTION_PLAY_MORNING ||
            (action == BriefingPlaybackService.ACTION_SEEK_TO_MS && !playbackState.isPlaying)
        if (needsForeground) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.startService(intent)
        }
    }

    fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    if (showOnboarding) {
        OnboardingScreen(
            alarmTimeDisplay = prefs.formattedAlarmTime(),
            onFinish = {
                prefs.onboardingDone = true
                AlarmScheduler.rescheduleDailyAlarms(context)
                showOnboarding = false
            }
        )
        return
    }

    val departments = remember(todayBriefing) {
        val list = todayBriefing?.departments.orEmpty()
        if (list.isNotEmpty()) list else DEFAULT_DEPARTMENTS
    }

    Scaffold(
        containerColor = palette.bg,
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 播報中跨所有分頁常駐懸浮迷你控制列：滑到頁面最底也能一鍵暫停或停止
                if (playbackState.isPlaying) {
                    Elevated3DCard(
                        borderColor = palette.primary.copy(alpha = 0.60f),
                        borderWidth = 1.8.dp,
                        cornerRadius = 24.dp,
                        elevation = 10.dp,
                        gradientColors = listOf(palette.primaryDim, palette.card),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = playbackState.statusNote.ifBlank { "健人晨報播報中" },
                                color = palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Gradient3DButton(
                                onClick = { sendPlaybackAction(BriefingPlaybackService.ACTION_TOGGLE_PAUSE) },
                                variant = Button3DVariant.PRIMARY,
                                cornerRadius = 18.dp,
                                minHeight = 40.dp,
                                depth = 3.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (playbackState.isPaused) "▶ 繼續" else "⏸ 暫停",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                            Gradient3DButton(
                                onClick = { sendPlaybackAction(BriefingPlaybackService.ACTION_STOP) },
                                variant = Button3DVariant.DANGER,
                                cornerRadius = 18.dp,
                                minHeight = 40.dp,
                                depth = 3.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "⏹ 停止",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
                // 底部等寬、大字、大圖示的實體立體主功能表
                Bottom3DNavBar(
                    items = listOf(
                        BottomNavTabSpec("今日晨報", Icons.Filled.Newspaper),
                        BottomNavTabSpec("我的題庫", Icons.Filled.Bookmark),
                        BottomNavTabSpec("設定", Icons.Filled.Settings)
                    ),
                    selectedIndex = currentTab,
                    onSelect = { index ->
                        if (index == 1) {
                            syncTopicsWithCloud()
                        }
                        currentTab = index
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                0 -> TodayScreen(
                    briefing = todayBriefing,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    refreshNotice = refreshNotice,
                    playbackState = playbackState,
                    savedTopicMap = savedTopicMap,
                    themeMode = themeMode,
                    onCycleTheme = { onChangeThemeMode(themeMode.next()) },
                    onRefresh = { refreshTodayData(manualUserClick = true) },
                    onPlayMorning = { sendPlaybackAction(BriefingPlaybackService.ACTION_PLAY_MORNING) },
                    onTogglePause = { sendPlaybackAction(BriefingPlaybackService.ACTION_TOGGLE_PAUSE) },
                    onStopPlayback = { sendPlaybackAction(BriefingPlaybackService.ACTION_STOP) },
                    onSeekToMs = { targetMs ->
                        sendPlaybackAction(BriefingPlaybackService.ACTION_SEEK_TO_MS) {
                            putExtra(BriefingPlaybackService.EXTRA_SEEK_MS, targetMs)
                        }
                    },
                    onSkipBackward = { sendPlaybackAction(BriefingPlaybackService.ACTION_SKIP_BACKWARD) },
                    onSkipForward = { sendPlaybackAction(BriefingPlaybackService.ACTION_NEXT) },
                    onChangeSpeed = { speed ->
                        sendPlaybackAction(BriefingPlaybackService.ACTION_SET_SPEED) {
                            putExtra(BriefingPlaybackService.EXTRA_SPEED, speed)
                        }
                    },
                    onToggleTopicBank = { art: NewsArticle, deptId: Int, deptName: String ->
                        savedTopicMap = prefs.toggleTopicBank(art, deptId, deptName)
                        syncTopicsWithCloud()
                    },
                    onUpdateTopicDepartment = { link: String, deptId: Int, deptName: String ->
                        savedTopicMap = prefs.updateTopicDepartment(link, deptId, deptName)
                        syncTopicsWithCloud()
                    },
                    onOpenUrl = { url -> openExternalUrl(url) }
                )

                1 -> HistoryScreen(
                    savedTopicMap = savedTopicMap,
                    departments = departments,
                    onOpenUrl = { url -> openExternalUrl(url) },
                    onUpdateTopicDepartment = { link: String, deptId: Int, deptName: String ->
                        savedTopicMap = prefs.updateTopicDepartment(link, deptId, deptName)
                        syncTopicsWithCloud()
                    },
                    onRemoveTopic = { link: String ->
                        savedTopicMap = prefs.removeTopic(link)
                        syncTopicsWithCloud()
                    },
                    onRemoveTopicsBeforeDate = { cutoffDateYmd: String ->
                        val (updated, deletedCount) = prefs.removeTopicsBeforeDate(cutoffDateYmd)
                        savedTopicMap = updated
                        if (deletedCount > 0) syncTopicsWithCloud()
                        deletedCount
                    }
                )

                2 -> SettingsScreen(
                    themeMode = themeMode,
                    onSelectThemeMode = { mode -> onChangeThemeMode(mode) },
                    preferenceInsights = todayBriefing?.preferenceInsights,
                    onTopicsSynced = { savedTopicMap = prefs.getSavedTopicMap() },
                    onSaveSettings = { enabled, hour, minute, count, speed, url ->
                        prefs.alarmEnabled = enabled
                        prefs.alarmHour = hour
                        prefs.alarmMinute = minute
                        prefs.briefingCount = count
                        prefs.speechSpeed = speed
                        prefs.baseUrl = url
                        AlarmScheduler.rescheduleDailyAlarms(context)
                        refreshTodayData(manualUserClick = false)
                    },
                    onTestPlayNow = {
                        sendPlaybackAction(BriefingPlaybackService.ACTION_PLAY_MORNING)
                    },
                    onTestAlarm10Sec = {
                        AlarmScheduler.scheduleTestIn10Seconds(context)
                    },
                    onOpenOnboarding = {
                        showOnboarding = true
                    }
                )
            }
        }
    }
}
