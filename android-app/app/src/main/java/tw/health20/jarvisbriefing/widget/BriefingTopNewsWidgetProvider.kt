package tw.health20.jarvisbriefing.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import tw.health20.jarvisbriefing.data.BriefingRepository
import tw.health20.jarvisbriefing.data.PrefsStore

/**
 * 桌面小工具 2：健人晨報「今日重點新聞（前 3 則）」Widget
 */
class BriefingTopNewsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        BriefingWidgetUpdater.updateAllWidgets(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == BriefingWidgetUpdater.ACTION_REFRESH_WIDGET) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val appCtx = context.applicationContext
                    val prefs = PrefsStore(appCtx)
                    val check = prefs.checkManualRefreshAllowed()
                    if (check.allowed) {
                        val loaded = BriefingRepository(appCtx).loadTodayOrCached(forceNetwork = true)
                        if (loaded != null && !loaded.isCachedFallback) {
                            prefs.recordManualRefresh()
                        }
                    }
                    BriefingWidgetUpdater.updateAllWidgets(appCtx)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
