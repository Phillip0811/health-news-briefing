package tw.health20.jarvisbriefing.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * 桌面小工具 1：健人晨報「一鍵播報」Widget
 */
class BriefingQuickWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        BriefingWidgetUpdater.updateAllWidgets(context)
    }
}
