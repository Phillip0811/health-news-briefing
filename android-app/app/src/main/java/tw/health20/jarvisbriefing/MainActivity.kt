package tw.health20.jarvisbriefing

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.alarm.AlarmScheduler
import tw.health20.jarvisbriefing.data.BriefingRepository
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.service.BriefingPlaybackService
import tw.health20.jarvisbriefing.ui.HistoryScreen
import tw.health20.jarvisbriefing.ui.OnboardingScreen
import tw.health20.jarvisbriefing.ui.SettingsScreen
import tw.health20.jarvisbriefing.ui.TodayScreen
import tw.health20.jarvisbriefing.ui.theme.JarvisBg
import tw.health20.jarvisbriefing.ui.theme.JarvisBriefingTheme
import tw.health20.jarvisbriefing.ui.theme.JarvisCard
import tw.health20.jarvisbriefing.ui.theme.JarvisCyan

/**
 * 《健康2.0》Jarvis 晨間健康新聞簡報 App 主進入點
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 若使用者已完成首次引導且開啟自動播報，每次進 App 順手確保鬧鐘排程有效
        val prefs = PrefsStore(this)
        if (prefs.onboardingDone && prefs.alarmEnabled) {
            AlarmScheduler.rescheduleDailyAlarms(this)
        }

        setContent {
            JarvisBriefingTheme {
                JarvisAppRoot()
            }
        }
    }
}

@Composable
private fun JarvisAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { PrefsStore(context) }
    val repository = remember { BriefingRepository(context) }

    var showOnboarding by remember { mutableStateOf(!prefs.onboardingDone) }
    var currentTab by remember { mutableIntStateOf(0) }

    var todayBriefing by remember { mutableStateOf<DailyBriefing?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var favoriteLinks by remember { mutableStateOf(prefs.getFavoriteLinks()) }
    var reportedLinks by remember { mutableStateOf(prefs.getReportedLinks()) }

    var historyDates by remember { mutableStateOf(repository.listHistoryDates()) }
    var selectedHistoryDate by remember { mutableStateOf<String?>(null) }
    var selectedHistoryBriefing by remember { mutableStateOf<DailyBriefing?>(null) }

    val playbackState by BriefingPlaybackService.playbackState.collectAsState()

    fun refreshTodayData() {
        scope.launch {
            isLoading = true
            errorMessage = null
            val loaded = repository.loadTodayOrCached(forceNetwork = true)
            if (loaded != null) {
                todayBriefing = loaded
                historyDates = repository.listHistoryDates()
            } else {
                errorMessage = "無法連線取得雲端晨報，且本機尚無快取資料，請檢查網路或設定頁網址。"
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshTodayData()
    }

    fun sendPlaybackAction(action: String, title: String = "", summary: String = "") {
        val intent = Intent(context, BriefingPlaybackService::class.java).apply {
            this.action = action
            if (title.isNotEmpty()) putExtra(BriefingPlaybackService.EXTRA_TITLE, title)
            if (summary.isNotEmpty()) putExtra(BriefingPlaybackService.EXTRA_SUMMARY, summary)
        }
        if (action == BriefingPlaybackService.ACTION_PLAY_MORNING ||
            action == BriefingPlaybackService.ACTION_SPEAK_SINGLE
        ) {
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

    Scaffold(
        containerColor = JarvisBg,
        bottomBar = {
            NavigationBar(containerColor = JarvisCard) {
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
                    },
                    icon = { Icon(Icons.Filled.History, contentDescription = "歷史與收藏") },
                    label = { Text("歷史收藏") }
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
                    favoriteLinks = favoriteLinks,
                    reportedLinks = reportedLinks,
                    onRefresh = { refreshTodayData() },
                    onPlayMorning = { sendPlaybackAction(BriefingPlaybackService.ACTION_PLAY_MORNING) },
                    onTogglePause = { sendPlaybackAction(BriefingPlaybackService.ACTION_TOGGLE_PAUSE) },
                    onStopPlayback = { sendPlaybackAction(BriefingPlaybackService.ACTION_STOP) },
                    onSpeakArticle = { art ->
                        sendPlaybackAction(
                            BriefingPlaybackService.ACTION_SPEAK_SINGLE,
                            title = art.titleZh,
                            summary = art.summary
                        )
                    },
                    onToggleFavorite = { art: NewsArticle ->
                        favoriteLinks = prefs.toggleFavorite(art.link)
                    },
                    onToggleReported = { art: NewsArticle ->
                        reportedLinks = prefs.toggleReported(art.link)
                    },
                    onOpenUrl = { url -> openExternalUrl(url) }
                )

                1 -> {
                    val favArticles = remember(favoriteLinks, historyDates) {
                        repository.loadFavoriteArticles(favoriteLinks)
                    }
                    HistoryScreen(
                        historyDates = historyDates,
                        selectedDate = selectedHistoryDate,
                        selectedBriefing = selectedHistoryBriefing,
                        favoriteArticles = favArticles,
                        favoriteLinks = favoriteLinks,
                        reportedLinks = reportedLinks,
                        onSelectDate = { d ->
                            selectedHistoryDate = d
                            selectedHistoryBriefing = repository.loadHistoryByDate(d)
                        },
                        onClearDate = {
                            selectedHistoryDate = null
                            selectedHistoryBriefing = null
                        },
                        onOpenUrl = { url -> openExternalUrl(url) },
                        onSpeakArticle = { art ->
                            sendPlaybackAction(
                                BriefingPlaybackService.ACTION_SPEAK_SINGLE,
                                title = art.titleZh,
                                summary = art.summary
                            )
                        },
                        onToggleFavorite = { art ->
                            favoriteLinks = prefs.toggleFavorite(art.link)
                        },
                        onToggleReported = { art ->
                            reportedLinks = prefs.toggleReported(art.link)
                        }
                    )
                }

                2 -> SettingsScreen(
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
