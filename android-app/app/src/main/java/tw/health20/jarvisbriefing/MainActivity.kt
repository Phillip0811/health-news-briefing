package tw.health20.jarvisbriefing

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
            val initialLight = remember { prefs.isLightTheme }
            var isLightTheme by remember { mutableStateOf(initialLight) }

            JarvisBriefingTheme(isLightTheme = isLightTheme) {
                ApplySystemBarStyle(isLightTheme = isLightTheme)
                BriefingAppRoot(
                    isLightTheme = isLightTheme,
                    onChangeLightTheme = { light ->
                        prefs.isLightTheme = light
                        isLightTheme = light
                    }
                )
            }
        }
    }
}

@Composable
private fun ApplySystemBarStyle(isLightTheme: Boolean) {
    val view = LocalView.current
    val palette = LocalAppPalette.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = palette.bg.toArgb()
            window.navigationBarColor = palette.card.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = isLightTheme
            controller.isAppearanceLightNavigationBars = isLightTheme
        }
    }
}

@Composable
private fun BriefingAppRoot(
    isLightTheme: Boolean,
    onChangeLightTheme: (Boolean) -> Unit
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

    var savedTopicMap by remember { mutableStateOf(prefs.getSavedTopicMap()) }
    var historyDates by remember { mutableStateOf(repository.listHistoryDates()) }
    var selectedHistoryDate by remember { mutableStateOf<String?>(null) }
    var selectedHistoryBriefing by remember { mutableStateOf<DailyBriefing?>(null) }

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

    fun refreshTodayData() {
        scope.launch {
            isLoading = true
            errorMessage = null
            val loaded = repository.loadTodayOrCached(forceNetwork = true)
            if (loaded != null) {
                todayBriefing = loaded
                historyDates = repository.listHistoryDates()
                BriefingWidgetUpdater.updateAllWidgets(context)
            } else {
                errorMessage = "無法連線取得雲端晨報，且本機尚無快取資料，請檢查網路或設定頁網址。"
            }
            isLoading = false
        }
        syncTopicsWithCloud()
    }

    LaunchedEffect(Unit) {
        refreshTodayData()
    }

    fun sendPlaybackAction(action: String) {
        val intent = Intent(context, BriefingPlaybackService::class.java).apply {
            this.action = action
        }
        if (action == BriefingPlaybackService.ACTION_PLAY_MORNING) {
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
            NavigationBar(containerColor = palette.card) {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Filled.Newspaper, contentDescription = "今日晨報") },
                    label = { Text("今日晨報") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = {
                        historyDates = repository.listHistoryDates()
                        currentTab = 1
                        syncTopicsWithCloud()
                    },
                    icon = { Icon(Icons.Filled.Bookmark, contentDescription = "我的題庫") },
                    label = { Text("我的題庫") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "設定") },
                    label = { Text("設定") }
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
                    playbackState = playbackState,
                    savedTopicMap = savedTopicMap,
                    isLightTheme = isLightTheme,
                    onToggleTheme = { onChangeLightTheme(!isLightTheme) },
                    onRefresh = { refreshTodayData() },
                    onPlayMorning = { sendPlaybackAction(BriefingPlaybackService.ACTION_PLAY_MORNING) },
                    onTogglePause = { sendPlaybackAction(BriefingPlaybackService.ACTION_TOGGLE_PAUSE) },
                    onStopPlayback = { sendPlaybackAction(BriefingPlaybackService.ACTION_STOP) },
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
                    historyDates = historyDates,
                    selectedDate = selectedHistoryDate,
                    selectedBriefing = selectedHistoryBriefing,
                    savedTopicMap = savedTopicMap,
                    departments = departments,
                    onSelectDate = { d ->
                        selectedHistoryDate = d
                        selectedHistoryBriefing = repository.loadHistoryByDate(d)
                    },
                    onClearDate = {
                        selectedHistoryDate = null
                        selectedHistoryBriefing = null
                    },
                    onOpenUrl = { url -> openExternalUrl(url) },
                    onToggleTopicBank = { art: NewsArticle, deptId: Int, deptName: String ->
                        savedTopicMap = prefs.toggleTopicBank(art, deptId, deptName)
                        syncTopicsWithCloud()
                    },
                    onUpdateTopicDepartment = { link: String, deptId: Int, deptName: String ->
                        savedTopicMap = prefs.updateTopicDepartment(link, deptId, deptName)
                        syncTopicsWithCloud()
                    },
                    onRemoveTopic = { link: String ->
                        savedTopicMap = prefs.removeTopic(link)
                        syncTopicsWithCloud()
                    }
                )

                2 -> SettingsScreen(
                    isLightTheme = isLightTheme,
                    onSetLightTheme = { light -> onChangeLightTheme(light) },
                    onTopicsSynced = { savedTopicMap = prefs.getSavedTopicMap() },
                    onSaveSettings = { enabled, hour, minute, count, speed, url ->
                        prefs.alarmEnabled = enabled
                        prefs.alarmHour = hour
                        prefs.alarmMinute = minute
                        prefs.briefingCount = count
                        prefs.speechSpeed = speed
                        prefs.baseUrl = url
                        AlarmScheduler.rescheduleDailyAlarms(context)
                        refreshTodayData()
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
