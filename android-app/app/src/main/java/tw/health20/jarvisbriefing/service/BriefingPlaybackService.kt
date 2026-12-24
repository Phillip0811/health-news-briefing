package tw.health20.jarvisbriefing.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tw.health20.jarvisbriefing.MainActivity
import tw.health20.jarvisbriefing.R
import tw.health20.jarvisbriefing.alarm.AlarmScheduler
import tw.health20.jarvisbriefing.data.BriefingRepository
import tw.health20.jarvisbriefing.data.GoogleDriveBackup
import tw.health20.jarvisbriefing.data.NewsArticle
import tw.health20.jarvisbriefing.data.PlaybackMode
import tw.health20.jarvisbriefing.data.PlaybackUiState
import tw.health20.jarvisbriefing.data.PrefsStore
import tw.health20.jarvisbriefing.widget.BriefingWidgetUpdater
import java.io.File
import java.util.Locale

/**
 * 健人晨報前景播放服務：
 * 1. 播報開始先播放內建「晨報開場音樂」，期間於背景同步預載今日 briefing.mp3，
 *    音樂結束即在同一組持續 AudioFocus（USAGE_MEDIA）下無縫接續「飛哥早安」，徹底消除 Fade-in。
 * 2. 若今日 MP3 尚未產出或無網路，退回昨日快取 MP3 或系統中文 TTS 念標題。
 * 3. 播報結束後，若有設定 Google Drive 備份網址，自動執行雲端備份。
 */
class BriefingPlaybackService : Service(), TextToSpeech.OnInitListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: BriefingRepository
    private lateinit var prefs: PrefsStore
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingTtsAction: (() -> Unit)? = null

    private var ttsQueue: List<String> = emptyList()
    private var ttsIndex = 0
    private var loadJob: Job? = null
    private var positionJob: Job? = null
    private var preloadedAudioDeferred: Deferred<BriefingRepository.AudioLoadResult>? = null
    private var isPlayingIntroMusic = false
    private var currentPlayingDate: String = ""
    private var currentPlayingTimelineGenAt: String = ""
    private var albumArtBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        repository = BriefingRepository(this)
        prefs = PrefsStore(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        albumArtBitmap = runCatching {
            BitmapFactory.decodeResource(resources, R.drawable.app_logo)
        }.getOrNull()

        mediaSession = MediaSessionCompat(this, "JianRenBriefingSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    if (_playbackState.value.isPlaying && _playbackState.value.isPaused) {
                        togglePauseResume()
                    } else if (!_playbackState.value.isPlaying) {
                        startForegroundWithNotification("健人晨報啟動中…", "準備播報中")
                        playMorningBriefing()
                    }
                }

                override fun onPause() {
                    if (_playbackState.value.isPlaying && !_playbackState.value.isPaused) {
                        togglePauseResume()
                    }
                }

                override fun onStop() {
                    stopAndExit(runBackup = false)
                }

                override fun onSkipToNext() {
                    playNextOrSkipForward()
                }

                override fun onSeekTo(pos: Long) {
                    seekToPositionMs(pos)
                }
            })
            isActive = true
        }
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_MORNING -> {
                startForegroundWithNotification("健人晨報啟動中…", "準備播放晨報開場音樂")
                playMorningBriefing()
            }

            ACTION_TOGGLE_PLAY_STOP -> {
                if (_playbackState.value.isPlaying) {
                    stopAndExit(runBackup = false)
                } else {
                    startForegroundWithNotification("健人晨報啟動中…", "準備播放晨報開場音樂")
                    playMorningBriefing()
                }
            }

            ACTION_SPEAK_SINGLE -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val summary = intent.getStringExtra(EXTRA_SUMMARY).orEmpty()
                startForegroundWithNotification("單則新聞朗讀", title)
                speakSingleItem(title, summary)
            }

            ACTION_TOGGLE_PAUSE -> togglePauseResume()
            ACTION_NEXT -> playNextOrSkipForward()
            ACTION_SKIP_BACKWARD -> skipBackward15Sec()
            ACTION_SEEK_TO_MS -> {
                val targetMs = intent.getLongExtra(EXTRA_SEEK_MS, 0L).coerceAtLeast(0L)
                seekToPositionMs(targetMs)
            }
            ACTION_SET_SPEED -> {
                val newSpeed = intent.getFloatExtra(EXTRA_SPEED, prefs.speechSpeed).coerceIn(0.8f, 1.6f)
                applyPlaybackSpeed(newSpeed)
            }
            ACTION_SNOOZE -> snoozeTenMinutes()
            ACTION_STOP -> stopAndExit(runBackup = false)
        }
        return START_NOT_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.TAIWAN)
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            if (!ttsReady) {
                tts?.setLanguage(Locale.TRADITIONAL_CHINESE)
                ttsReady = true
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    serviceScope.launch { handleTtsUtteranceFinished() }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    serviceScope.launch { handleTtsUtteranceFinished() }
                }
            })
            pendingTtsAction?.invoke()
            pendingTtsAction = null
        }
    }

    /** 申請並持續持有媒體 AudioFocus，避免切換音檔時重新 Fade-in */
    private fun ensureContinuousAudioFocus() {
        if (audioFocusRequest != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener { }
            .build()
        audioManager.requestAudioFocus(req)
        audioFocusRequest = req
    }

    private fun releaseAudioFocus() {
        audioFocusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null
    }

    /** 播放晨報總入口：先播晨報開場音樂，同時背景預下載 briefing.mp3 */
    private fun playMorningBriefing() {
        loadJob?.cancel()
        preloadedAudioDeferred?.cancel()
        stopPlayersOnly()
        ensureContinuousAudioFocus()

        // 在播放開場音樂的同時預先下載好今日 MP3 與時間表，確保結束後零延遲接軌「飛哥早安」
        preloadedAudioDeferred = serviceScope.async {
            repository.getAudioLoadResultForTodayOrYesterday()
        }

        if (playIntroMusic()) {
            isPlayingIntroMusic = true
            currentPlayingDate = ""
            currentPlayingTimelineGenAt = ""
            _playbackState.value = PlaybackUiState(
                isPlaying = true,
                isPaused = false,
                mode = PlaybackMode.MP3,
                currentTitle = "晨報開場音樂",
                statusNote = "🎵 播放晨報開場音樂…",
                positionMs = 0L,
                durationMs = 0L,
                speed = prefs.speechSpeed,
                isIntroPhase = true
            )
            updateNotification("健人晨報開場音樂", "晨報開場音樂播放中…")
            notifyExternalControllers()
        } else {
            isPlayingIntroMusic = false
            startMainBriefingContent()
        }
    }

    /** 播放內建 R.raw.briefing_intro，先清理舊版快取並寫入新檔後以實體路徑播放，維持滿音量不 Fade-in */
    private fun playIntroMusic(): Boolean {
        return try {
            val targetName = "briefing_intro_v120.mp3"
            cacheDir.listFiles { f ->
                f.isFile && f.name.startsWith("briefing_intro_") && f.name != targetName
            }?.forEach { it.delete() }

            val introFile = File(cacheDir, targetName)
            if (!introFile.exists() || introFile.length() < 1024L) {
                resources.openRawResource(R.raw.briefing_intro).use { input ->
                    introFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            if (!introFile.exists() || introFile.length() < 1024L) {
                return false
            }
            val mp = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(introFile.absolutePath)
                prepare()
                setVolume(1.0f, 1.0f)
                setOnCompletionListener {
                    serviceScope.launch {
                        isPlayingIntroMusic = false
                        startMainBriefingContent()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    serviceScope.launch {
                        isPlayingIntroMusic = false
                        startMainBriefingContent()
                    }
                    true
                }
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 進場音樂結束（或跳過）後，立即以滿音量接續播放「飛哥早安…」新聞簡報 */
    private fun startMainBriefingContent(initialSeekMs: Long = 0L) {
        loadJob?.cancel()
        stopPlayersOnly()
        isPlayingIntroMusic = false
        ensureContinuousAudioFocus()

        _playbackState.value = PlaybackUiState(
            isPlaying = true,
            isPaused = false,
            mode = PlaybackMode.MP3,
            currentTitle = "正在載入今日晨報語音…",
            statusNote = "準備播報中",
            speed = prefs.speechSpeed,
            isIntroPhase = false
        )

        loadJob = serviceScope.launch {
            val audioResult = preloadedAudioDeferred?.await()
                ?: repository.getAudioLoadResultForTodayOrYesterday()
            preloadedAudioDeferred = null

            val mp3File = audioResult.file
            val isYesterdayFallback = audioResult.isYesterdayFallback

            if (mp3File != null && playMp3File(mp3File, initialSeekMs = initialSeekMs)) {
                currentPlayingDate = audioResult.date
                currentPlayingTimelineGenAt = audioResult.timelineGeneratedAt
                val mp = mediaPlayer
                val durMs = runCatching { mp?.duration?.toLong() ?: 0L }.getOrDefault(0L).coerceAtLeast(0L)
                val posMs = runCatching { mp?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L).coerceAtLeast(0L)
                val note = if (isYesterdayFallback) {
                    "今日尚未更新，改播昨日快取 MP3"
                } else {
                    "正在播放雲端台灣中文語音簡報"
                }
                _playbackState.value = PlaybackUiState(
                    isPlaying = true,
                    isPaused = false,
                    mode = PlaybackMode.MP3,
                    currentTitle = "《健人晨報》每日健康新聞",
                    statusNote = note,
                    positionMs = posMs,
                    durationMs = durMs,
                    speed = prefs.speechSpeed,
                    isIntroPhase = false,
                    playingDate = currentPlayingDate,
                    playingTimelineGeneratedAt = currentPlayingTimelineGenAt
                )
                startPositionUpdates()
                updateNotification("《健人晨報》播報中", note)
                notifyExternalControllers()
                return@launch
            }

            // 若 MP3 無法取得或播放失敗，自動改用系統中文 TTS 念標題
            val briefing = repository.loadTodayOrCached(forceNetwork = false)
            if (briefing != null && briefing.articles.isNotEmpty()) {
                val topArticles = briefing.articles.take(prefs.briefingCount)
                startTtsQueue(
                    briefingDate = briefing.date,
                    solarTerm = briefing.solarTerm,
                    weather = briefing.weatherSummary,
                    articles = topArticles
                )
            } else {
                _playbackState.value = PlaybackUiState(
                    isPlaying = false,
                    mode = PlaybackMode.IDLE,
                    statusNote = "無法取得網路與快取資料，請檢查連線"
                )
                stopAndExit(runBackup = false)
            }
        }
    }

    /** 播放晨報語音 MP3：採用 USAGE_MEDIA ＋ 滿音量，確保「飛哥早安」字正腔圓無 Fade-in */
    private fun playMp3File(file: File, initialSeekMs: Long = 0L): Boolean {
        return try {
            val mp = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setVolume(1.0f, 1.0f)
                if (initialSeekMs > 0L) {
                    val clamped = initialSeekMs.coerceIn(0L, duration.toLong().coerceAtLeast(0L)).toInt()
                    runCatching { seekTo(clamped) }
                }
                runCatching {
                    playbackParams = playbackParams.setSpeed(prefs.speechSpeed)
                }
                setOnCompletionListener {
                    serviceScope.launch { stopAndExit(runBackup = true) }
                }
                setOnErrorListener { _, _, _ ->
                    serviceScope.launch { stopAndExit(runBackup = false) }
                    true
                }
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            false
        }
    }

    /** 每 250ms 發布一次 MediaPlayer 真實播放位置，供 UI 查時間表同步亮起與捲動 */
    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = serviceScope.launch {
            while (isActive) {
                val mp = mediaPlayer
                val state = _playbackState.value
                if (mp != null && state.isPlaying && state.mode == PlaybackMode.MP3 && !isPlayingIntroMusic) {
                    val posMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(state.positionMs).coerceAtLeast(0L)
                    val durMs = runCatching { mp.duration.toLong() }.getOrDefault(state.durationMs).coerceAtLeast(0L)
                    _playbackState.value = state.copy(
                        positionMs = posMs,
                        durationMs = durMs,
                        speed = prefs.speechSpeed,
                        isIntroPhase = false,
                        playingDate = currentPlayingDate,
                        playingTimelineGeneratedAt = currentPlayingTimelineGenAt
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopPositionUpdates() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun emitCurrentMp3Position(targetMsFallback: Long? = null) {
        val mp = mediaPlayer ?: return
        val state = _playbackState.value
        val durMs = runCatching { mp.duration.toLong() }.getOrDefault(state.durationMs).coerceAtLeast(0L)
        val rawPos = targetMsFallback ?: runCatching { mp.currentPosition.toLong() }.getOrDefault(state.positionMs)
        val posMs = rawPos.coerceIn(0L, if (durMs > 0L) durMs else Long.MAX_VALUE)
        _playbackState.value = state.copy(
            positionMs = posMs,
            durationMs = durMs,
            speed = prefs.speechSpeed,
            isIntroPhase = false,
            playingDate = currentPlayingDate,
            playingTimelineGeneratedAt = currentPlayingTimelineGenAt
        )
        syncMediaSessionPlaybackState()
    }

    private fun seekToPositionMs(targetMs: Long) {
        val safeTarget = targetMs.coerceAtLeast(0L)
        val state = _playbackState.value
        if (state.mode == PlaybackMode.MP3 && !isPlayingIntroMusic && mediaPlayer != null) {
            val mp = mediaPlayer ?: return
            val durMs = runCatching { mp.duration.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
            val clamped = if (durMs > 0L) safeTarget.coerceIn(0L, durMs) else safeTarget
            runCatching { mp.seekTo(clamped.toInt()) }
            emitCurrentMp3Position(targetMsFallback = clamped)
            return
        }
        // 若正在播開場音樂或處於待機，直接跳到 briefing.mp3 指定時間點開播
        startForegroundWithNotification("《健人晨報》播報中", "正在跳轉至指定新聞…")
        startMainBriefingContent(initialSeekMs = safeTarget)
    }

    private fun skipBackward15Sec() {
        val state = _playbackState.value
        if (isPlayingIntroMusic) {
            mediaPlayer?.let { runCatching { it.seekTo(0) } }
            return
        }
        if (state.mode == PlaybackMode.MP3) {
            val mp = mediaPlayer ?: return
            val target = (mp.currentPosition - 15_000).coerceAtLeast(0)
            mp.seekTo(target)
            emitCurrentMp3Position(targetMsFallback = target.toLong())
        } else if (state.mode == PlaybackMode.TTS_QUEUE && ttsIndex > 0) {
            tts?.stop()
            ttsIndex -= 1
            speakCurrentQueueItem()
        }
    }

    private fun applyPlaybackSpeed(newSpeed: Float) {
        prefs.speechSpeed = newSpeed
        val state = _playbackState.value
        if (state.mode == PlaybackMode.MP3 && !isPlayingIntroMusic) {
            mediaPlayer?.let { mp ->
                runCatching {
                    val wasPlaying = mp.isPlaying
                    mp.playbackParams = mp.playbackParams.setSpeed(newSpeed)
                    if (!wasPlaying) mp.pause()
                }
            }
            emitCurrentMp3Position()
        } else {
            tts?.setSpeechRate(newSpeed)
            _playbackState.value = state.copy(speed = newSpeed)
            syncMediaSessionPlaybackState()
        }
    }

    private fun syncMediaSessionPlaybackState() {
        val state = _playbackState.value
        val playbackStateInt = when {
            !state.isPlaying -> PlaybackStateCompat.STATE_STOPPED
            state.isPaused -> PlaybackStateCompat.STATE_PAUSED
            else -> PlaybackStateCompat.STATE_PLAYING
        }
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_STOP or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SEEK_TO
                )
                .setState(playbackStateInt, state.positionMs, if (state.isPaused) 0f else prefs.speechSpeed)
                .build()
        )
    }

    private fun startTtsQueue(
        briefingDate: String,
        solarTerm: String,
        weather: String,
        articles: List<NewsArticle>
    ) {
        val queue = buildList {
            val opener = buildString {
                append("飛哥早安，現在改以手機內建語音為您播報 $briefingDate 的健康新聞重點。")
                if (solarTerm.isNotBlank()) append("$solarTerm。")
                if (weather.isNotBlank()) append("天氣預報$weather。")
            }
            add(opener)
            articles.forEachIndexed { idx, art ->
                val cleanTitle = art.titleZh
                    .replace("ETtoday", "ET today", ignoreCase = true)
                    .replace(Regex("https?://\\S+"), "")
                add("第 ${idx + 1} 則：$cleanTitle。")
            }
            add("以上是今天的健人晨報。")
        }

        ttsQueue = queue
        ttsIndex = 0
        val runBlock = { speakCurrentQueueItem() }
        if (ttsReady) {
            runBlock()
        } else {
            pendingTtsAction = runBlock
        }
    }

    private fun speakSingleItem(title: String, summary: String) {
        loadJob?.cancel()
        stopPlayersOnly()
        isPlayingIntroMusic = false
        ensureContinuousAudioFocus()

        val text = buildString {
            append(title.replace("ETtoday", "ET today", ignoreCase = true))
            if (summary.isNotBlank()) {
                append("。")
                append(summary.replace(Regex("https?://\\S+"), ""))
            }
        }
        ttsQueue = listOf(text)
        ttsIndex = 0

        val runBlock = {
            if (ttsReady) {
                tts?.setSpeechRate(prefs.speechSpeed)
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "briefing_single")
                _playbackState.value = PlaybackUiState(
                    isPlaying = true,
                    isPaused = false,
                    mode = PlaybackMode.TTS_SINGLE,
                    currentTitle = title,
                    statusNote = "手機中文語音朗讀中",
                    queueIndex = 1,
                    queueTotal = 1
                )
                updateNotification("正在朗讀單則新聞", title)
                notifyExternalControllers()
            }
        }
        if (ttsReady) {
            runBlock()
        } else {
            pendingTtsAction = runBlock
        }
    }

    private fun speakCurrentQueueItem() {
        if (ttsIndex >= ttsQueue.size) {
            stopAndExit(runBackup = true)
            return
        }
        val text = ttsQueue[ttsIndex]
        tts?.setSpeechRate(prefs.speechSpeed)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "briefing_q_$ttsIndex")

        val total = ttsQueue.size
        _playbackState.value = PlaybackUiState(
            isPlaying = true,
            isPaused = false,
            mode = PlaybackMode.TTS_QUEUE,
            currentTitle = text,
            statusNote = "系統中文語音備援播報（${ttsIndex + 1}/$total）",
            queueIndex = ttsIndex + 1,
            queueTotal = total
        )
        updateNotification("系統語音播報中（${ttsIndex + 1}/$total）", text)
        notifyExternalControllers()
    }

    private fun handleTtsUtteranceFinished() {
        val state = _playbackState.value
        if (!state.isPlaying || state.isPaused) return

        if (state.mode == PlaybackMode.TTS_SINGLE) {
            stopAndExit(runBackup = false)
        } else if (state.mode == PlaybackMode.TTS_QUEUE) {
            ttsIndex += 1
            speakCurrentQueueItem()
        }
    }

    private fun togglePauseResume() {
        val state = _playbackState.value
        if (state.mode == PlaybackMode.MP3) {
            val mp = mediaPlayer ?: return
            if (mp.isPlaying) {
                mp.pause()
                stopPositionUpdates()
                val curPos = runCatching { mp.currentPosition.toLong() }.getOrDefault(state.positionMs).coerceAtLeast(0L)
                _playbackState.value = state.copy(isPaused = true, positionMs = curPos, statusNote = "已暫停")
                updateNotification("《健人晨報》（已暫停）", state.currentTitle)
                notifyExternalControllers()
            } else {
                mp.start()
                val note = if (isPlayingIntroMusic) "🎵 播放晨報開場音樂…" else "繼續播報中"
                _playbackState.value = state.copy(isPaused = false, statusNote = note)
                if (!isPlayingIntroMusic) startPositionUpdates()
                updateNotification("《健人晨報》播報中", state.currentTitle)
                notifyExternalControllers()
            }
        } else if (state.mode == PlaybackMode.TTS_QUEUE || state.mode == PlaybackMode.TTS_SINGLE) {
            if (!state.isPaused) {
                tts?.stop()
                _playbackState.value = state.copy(isPaused = true, statusNote = "語音已暫停")
                updateNotification("系統語音（已暫停）", state.currentTitle)
                notifyExternalControllers()
            } else {
                _playbackState.value = state.copy(isPaused = false)
                speakCurrentQueueItem()
            }
        }
    }

    private fun playNextOrSkipForward() {
        val state = _playbackState.value
        if (isPlayingIntroMusic) {
            startMainBriefingContent()
            return
        }
        if (state.mode == PlaybackMode.MP3) {
            val mp = mediaPlayer ?: return
            val target = (mp.currentPosition + 15_000).coerceAtMost(mp.duration)
            mp.seekTo(target)
            emitCurrentMp3Position(targetMsFallback = target.toLong())
        } else if (state.mode == PlaybackMode.TTS_QUEUE) {
            tts?.stop()
            ttsIndex += 1
            speakCurrentQueueItem()
        }
    }

    private fun snoozeTenMinutes() {
        AlarmScheduler.scheduleSnooze10Min(this)
        _playbackState.value = PlaybackUiState(
            isPlaying = false,
            mode = PlaybackMode.IDLE,
            statusNote = "已設定貪睡 10 分鐘後再播報"
        )
        stopAndExit(runBackup = false)
    }

    private fun stopPlayersOnly() {
        stopPositionUpdates()
        mediaPlayer?.run {
            runCatching { if (isPlaying) stop() }
            runCatching { release() }
        }
        mediaPlayer = null
        tts?.stop()
    }

    private fun stopAndExit(runBackup: Boolean) {
        loadJob?.cancel()
        isPlayingIntroMusic = false
        currentPlayingDate = ""
        currentPlayingTimelineGenAt = ""
        stopPlayersOnly()
        releaseAudioFocus()

        if (runBackup && prefs.gdriveAutoBackup && prefs.gdriveWebhookUrl.isNotBlank()) {
            _playbackState.value = PlaybackUiState(
                isPlaying = false,
                isPaused = false,
                mode = PlaybackMode.IDLE,
                statusNote = "播報結束，正在備份資料至 Google Drive…"
            )
            updateNotification("健人晨報", "正在備份資料至 Google Drive…")
            serviceScope.launch {
                val (_, msg) = withTimeoutOrNull(20_000L) {
                    GoogleDriveBackup.uploadToWebhook(applicationContext)
                } ?: Pair(false, "Google Drive 備份逾時")
                _playbackState.value = PlaybackUiState(
                    isPlaying = false,
                    isPaused = false,
                    mode = PlaybackMode.IDLE,
                    statusNote = "播報結束 · $msg"
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }

        _playbackState.value = PlaybackUiState(
            isPlaying = false,
            isPaused = false,
            mode = PlaybackMode.IDLE,
            statusNote = "播報結束"
        )
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_STOPPED, 0L, 1f)
                .build()
        )
        notifyExternalControllers()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** 同步更新桌面小工具與下拉控制中心快速設定方塊 */
    private fun notifyExternalControllers() {
        runCatching { BriefingWidgetUpdater.updateAllWidgets(applicationContext) }
        BriefingTileService.requestTileSync(applicationContext)
    }

    private fun startForegroundWithNotification(title: String, content: String) {
        val notif = buildMediaNotification(title, content)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun updateNotification(title: String, content: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildMediaNotification(title, content))
    }

    private fun buildMediaNotification(title: String, content: String): Notification {
        val state = _playbackState.value
        val isPaused = state.isPaused
        syncMediaSessionPlaybackState()
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "健人晨報")
                .apply {
                    if (state.durationMs > 0L) {
                        putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs)
                    }
                    albumArtBitmap?.let { putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it) }
                }
                .build()
        )

        val openAppIntent = PendingIntent.getActivity(
            this,
            200,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeLabel = if (isPaused) "繼續" else "暫停"
        val pauseIcon = if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_briefing_notif)
            .setLargeIcon(albumArtBitmap)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(!isPaused)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // 鎖定畫面與緊湊列永遠優先顯示：暫停／繼續、停止、下一則
            .addAction(pauseIcon, pauseOrResumeLabel, serviceActionPendingIntent(ACTION_TOGGLE_PAUSE, 201))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "停止", serviceActionPendingIntent(ACTION_STOP, 204))
            .addAction(android.R.drawable.ic_media_next, "下一則", serviceActionPendingIntent(ACTION_NEXT, 202))
            .addAction(android.R.drawable.ic_lock_idle_alarm, "貪睡10分", serviceActionPendingIntent(ACTION_SNOOZE, 203))
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, BriefingPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "健人晨報語音播放",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "顯示鎖定畫面與通知欄的晨報播報控制按鈕（暫停、停止、下一則、貪睡）"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        loadJob?.cancel()
        preloadedAudioDeferred?.cancel()
        stopPlayersOnly()
        releaseAudioFocus()
        tts?.shutdown()
        mediaSession.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PLAY_MORNING = "tw.health20.jarvisbriefing.PLAY_MORNING"
        const val ACTION_TOGGLE_PLAY_STOP = "tw.health20.jarvisbriefing.TOGGLE_PLAY_STOP"
        const val ACTION_SPEAK_SINGLE = "tw.health20.jarvisbriefing.SPEAK_SINGLE"
        const val ACTION_TOGGLE_PAUSE = "tw.health20.jarvisbriefing.TOGGLE_PAUSE"
        const val ACTION_NEXT = "tw.health20.jarvisbriefing.NEXT"
        const val ACTION_SKIP_BACKWARD = "tw.health20.jarvisbriefing.SKIP_BACKWARD"
        const val ACTION_SEEK_TO_MS = "tw.health20.jarvisbriefing.SEEK_TO_MS"
        const val ACTION_SET_SPEED = "tw.health20.jarvisbriefing.SET_SPEED"
        const val ACTION_SNOOZE = "tw.health20.jarvisbriefing.SNOOZE"
        const val ACTION_STOP = "tw.health20.jarvisbriefing.STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUMMARY = "extra_summary"
        const val EXTRA_SEEK_MS = "extra_seek_ms"
        const val EXTRA_SPEED = "extra_speed"

        private const val CHANNEL_ID = "jarvis_briefing_media_v2"
        private const val NOTIF_ID = 7015

        private val _playbackState = MutableStateFlow(PlaybackUiState())
        val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()
    }
}
