package tw.health20.jarvisbriefing.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import tw.health20.jarvisbriefing.MainActivity
import tw.health20.jarvisbriefing.data.PrefsStore
import java.util.Calendar

/**
 * 精確鬧鐘排程器：
 * 1. 每天準點（預設 07:15）使用 setAlarmClock 啟動前景語音晨報。
 * 2. 每天提前 5 分鐘（預設 07:10）預載雲端 today.json 與 briefing.mp3。
 * 3. 支援「貪睡 10 分鐘」與設定頁「10 秒測試鬧鐘」。
 */
object AlarmScheduler {

    const val ACTION_DAILY_BRIEFING = "tw.health20.jarvisbriefing.ACTION_DAILY_BRIEFING"
    const val ACTION_PRELOAD = "tw.health20.jarvisbriefing.ACTION_PRELOAD"
    const val ACTION_SNOOZE_TRIGGER = "tw.health20.jarvisbriefing.ACTION_SNOOZE_TRIGGER"

    private const val REQ_CODE_DAILY = 1001
    private const val REQ_CODE_PRELOAD = 1002
    private const val REQ_CODE_SNOOZE = 1003
    private const val REQ_CODE_SHOW_APP = 1004

    /** 檢查是否具備 Android 12+ 精確鬧鐘權限 */
    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /** 依設定檔重新排程每日預載與準點播報鬧鐘 */
    fun rescheduleDailyAlarms(context: Context) {
        val prefs = PrefsStore(context)
        if (!prefs.alarmEnabled) {
            cancelDailyAlarms(context)
            return
        }

        val targetTimeMs = computeNextTriggerMillis(prefs.alarmHour, prefs.alarmMinute)
        val preloadTimeMs = computeNextPreloadMillis(targetTimeMs)

        scheduleExactOrClock(
            context = context,
            triggerAtMillis = targetTimeMs,
            pendingIntent = buildReceiverPendingIntent(context, ACTION_DAILY_BRIEFING, REQ_CODE_DAILY),
            useAlarmClock = true
        )

        scheduleExactOrClock(
            context = context,
            triggerAtMillis = preloadTimeMs,
            pendingIntent = buildReceiverPendingIntent(context, ACTION_PRELOAD, REQ_CODE_PRELOAD),
            useAlarmClock = false
        )
    }

    /** 取消每日預載與準點鬧鐘 */
    fun cancelDailyAlarms(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(buildReceiverPendingIntent(context, ACTION_DAILY_BRIEFING, REQ_CODE_DAILY))
        am.cancel(buildReceiverPendingIntent(context, ACTION_PRELOAD, REQ_CODE_PRELOAD))
    }

    /** 排程 10 分鐘後貪睡重播 */
    fun scheduleSnooze10Min(context: Context) {
        val triggerAt = System.currentTimeMillis() + 10 * 60 * 1000L
        scheduleExactOrClock(
            context = context,
            triggerAtMillis = triggerAt,
            pendingIntent = buildReceiverPendingIntent(context, ACTION_SNOOZE_TRIGGER, REQ_CODE_SNOOZE),
            useAlarmClock = true
        )
    }

    /** 設定頁測試功能：10 秒後觸發一次晨報鬧鐘 */
    fun scheduleTestIn10Seconds(context: Context) {
        val triggerAt = System.currentTimeMillis() + 10_000L
        scheduleExactOrClock(
            context = context,
            triggerAtMillis = triggerAt,
            pendingIntent = buildReceiverPendingIntent(context, ACTION_SNOOZE_TRIGGER, REQ_CODE_SNOOZE),
            useAlarmClock = true
        )
    }

    private fun scheduleExactOrClock(
        context: Context,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        useAlarmClock: Boolean
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = canScheduleExact(context)

        if (canExact && useAlarmClock) {
            // setAlarmClock 在系統層享有最高優先權，會在狀態列顯示鬧鐘圖示並喚醒 Doze 模式
            val showIntent = PendingIntent.getActivity(
                context,
                REQ_CODE_SHOW_APP,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            am.setAlarmClock(info, pendingIntent)
        } else if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            // 若使用者尚未開啟精確鬧鐘權限，安全降級避免閃退
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun buildReceiverPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun computeNextTriggerMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis + 1000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return next.timeInMillis
    }

    private fun computeNextPreloadMillis(alarmTimeMs: Long): Long {
        val preloadMs = alarmTimeMs - 5 * 60 * 1000L
        return if (preloadMs > System.currentTimeMillis() + 5000L) {
            preloadMs
        } else {
            // 若距離響鈴已不足 5 分鐘，改成 10 秒後立即預載
            System.currentTimeMillis() + 10_000L
        }
    }
}
