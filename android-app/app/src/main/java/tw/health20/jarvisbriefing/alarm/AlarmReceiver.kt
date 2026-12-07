package tw.health20.jarvisbriefing.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.data.BriefingRepository
import tw.health20.jarvisbriefing.service.BriefingPlaybackService
import tw.health20.jarvisbriefing.widget.BriefingWidgetUpdater

/**
 * 鬧鐘廣播接收器：
 * - 07:10 收到 ACTION_PRELOAD：在背景先抓好當日 today.json 與 briefing.mp3。
 * - 07:15 收到 ACTION_DAILY_BRIEFING（或貪睡鬧鐘）：啟動前景播放服務，並排程明天的鬧鐘。
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        when (action) {
            AlarmScheduler.ACTION_PRELOAD -> {
                // 使用 goAsync() 讓系統允許背景完成網路預載
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        BriefingRepository(appContext).preloadForMorning()
                        BriefingWidgetUpdater.updateAllWidgets(appContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            AlarmScheduler.ACTION_DAILY_BRIEFING -> {
                // 準點觸發後先重設隔天鬧鐘，並立即啟動前景媒體播報服務
                AlarmScheduler.rescheduleDailyAlarms(appContext)
                val svcIntent = Intent(appContext, BriefingPlaybackService::class.java).apply {
                    this.action = BriefingPlaybackService.ACTION_PLAY_MORNING
                }
                ContextCompat.startForegroundService(appContext, svcIntent)
            }

            AlarmScheduler.ACTION_SNOOZE_TRIGGER -> {
                val svcIntent = Intent(appContext, BriefingPlaybackService::class.java).apply {
                    this.action = BriefingPlaybackService.ACTION_PLAY_MORNING
                }
                ContextCompat.startForegroundService(appContext, svcIntent)
            }
        }
    }
}
