package tw.health20.jarvisbriefing.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 開機與版本更新廣播接收器：
 * 手機重新開機後 Android 會清除所有既有鬧鐘，此接收器負責自動重設 07:10 預載與 07:15 播報鬧鐘。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            AlarmScheduler.rescheduleDailyAlarms(context.applicationContext)
        }
    }
}
