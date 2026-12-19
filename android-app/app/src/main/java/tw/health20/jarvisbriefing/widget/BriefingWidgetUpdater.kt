package tw.health20.jarvisbriefing.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import tw.health20.jarvisbriefing.MainActivity
import tw.health20.jarvisbriefing.R
import tw.health20.jarvisbriefing.data.BriefingRepository
import tw.health20.jarvisbriefing.data.DailyBriefing
import tw.health20.jarvisbriefing.service.BriefingPlaybackService

/**
 * 共用桌面小工具更新器：
 * 讀取本機最新快取簡報，同步更新「一鍵播報」與「今日重點新聞」兩個 Widgets。
 */
object BriefingWidgetUpdater {

    const val ACTION_REFRESH_WIDGET = "tw.health20.jarvisbriefing.ACTION_REFRESH_WIDGET"

    fun updateAllWidgets(context: Context) {
        val repo = BriefingRepository(context)
        val dates = repo.listHistoryDates()
        val latest: DailyBriefing? = dates.firstOrNull()?.let { repo.loadHistoryByDate(it) }
        val appWidgetManager = AppWidgetManager.getInstance(context)

        val quickIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, BriefingQuickWidgetProvider::class.java)
        )
        if (quickIds.isNotEmpty()) {
            val views = buildQuickViews(context, latest)
            appWidgetManager.updateAppWidget(quickIds, views)
        }

        val topIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, BriefingTopNewsWidgetProvider::class.java)
        )
        if (topIds.isNotEmpty()) {
            val views = buildTopNewsViews(context, latest)
            appWidgetManager.updateAppWidget(topIds, views)
        }
    }

    fun buildQuickViews(context: Context, briefing: DailyBriefing?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_quick_briefing)
        val isPlaying = BriefingPlaybackService.playbackState.value.isPlaying

        // 播報中自動切換為紅色「⏹ 停止」按鈕與狀態提示，免開 App 直接停止
        val subtitle = if (isPlaying) {
            "播報中 · 點按停止"
        } else if (briefing != null) {
            val dayShort = briefing.weekday.takeLast(1)
            if (dayShort.isNotBlank()) "${briefing.date.takeLast(5)} ($dayShort)" else briefing.date.takeLast(5)
        } else {
            "一鍵播報"
        }
        views.setTextViewText(R.id.widget_quick_subtitle, subtitle)

        val openAppPi = openAppPendingIntent(context, 301)
        views.setOnClickPendingIntent(R.id.widget_quick_logo, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_quick_text_area, openAppPi)

        if (isPlaying) {
            views.setInt(R.id.widget_quick_play_btn, "setBackgroundResource", R.drawable.widget_btn_danger)
            views.setTextViewText(R.id.widget_quick_play_btn, "⏹")
            views.setTextColor(R.id.widget_quick_play_btn, Color.WHITE)
            views.setOnClickPendingIntent(
                R.id.widget_quick_play_btn,
                servicePendingIntent(context, BriefingPlaybackService.ACTION_STOP, 302, foreground = false)
            )
        } else {
            views.setInt(R.id.widget_quick_play_btn, "setBackgroundResource", R.drawable.widget_btn_primary)
            views.setTextViewText(R.id.widget_quick_play_btn, "▶")
            views.setTextColor(R.id.widget_quick_play_btn, Color.parseColor("#04131B"))
            views.setOnClickPendingIntent(
                R.id.widget_quick_play_btn,
                servicePendingIntent(context, BriefingPlaybackService.ACTION_PLAY_MORNING, 302, foreground = true)
            )
        }
        return views
    }

    fun buildTopNewsViews(context: Context, briefing: DailyBriefing?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_top_news)
        val isPlaying = BriefingPlaybackService.playbackState.value.isPlaying
        if (briefing != null) {
            val term = if (briefing.solarTerm.isNotBlank()) " · ${briefing.solarTerm}" else ""
            views.setTextViewText(
                R.id.widget_top_meta,
                "${briefing.date} ${briefing.weekday}$term"
            )
            val top3 = briefing.articles.take(3)
            val lines = listOf(
                top3.getOrNull(0)?.let { "1. ★${it.stars} ${it.titleZh}" } ?: "尚無新聞資料",
                top3.getOrNull(1)?.let { "2. ★${it.stars} ${it.titleZh}" } ?: "",
                top3.getOrNull(2)?.let { "3. ★${it.stars} ${it.titleZh}" } ?: ""
            )
            views.setTextViewText(R.id.widget_news_1, lines[0])
            views.setTextViewText(R.id.widget_news_2, lines[1])
            views.setTextViewText(R.id.widget_news_3, lines[2])
        } else {
            views.setTextViewText(R.id.widget_top_meta, "尚未快取，請按右方 🔄 更新")
            views.setTextViewText(R.id.widget_news_1, "點擊 🔄 或開啟健人晨報 App 載入今日焦點")
            views.setTextViewText(R.id.widget_news_2, "")
            views.setTextViewText(R.id.widget_news_3, "")
        }

        val openAppPi = openAppPendingIntent(context, 310)
        views.setOnClickPendingIntent(R.id.widget_top_logo, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_top_header_text, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_news_1, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_news_2, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_news_3, openAppPi)

        if (isPlaying) {
            views.setInt(R.id.widget_top_play_btn, "setBackgroundResource", R.drawable.widget_btn_danger)
            views.setTextViewText(R.id.widget_top_play_btn, "⏹ 停止")
            views.setTextColor(R.id.widget_top_play_btn, Color.WHITE)
            views.setOnClickPendingIntent(
                R.id.widget_top_play_btn,
                servicePendingIntent(context, BriefingPlaybackService.ACTION_STOP, 311, foreground = false)
            )
        } else {
            views.setInt(R.id.widget_top_play_btn, "setBackgroundResource", R.drawable.widget_btn_primary)
            views.setTextViewText(R.id.widget_top_play_btn, "▶ 播報")
            views.setTextColor(R.id.widget_top_play_btn, Color.parseColor("#04131B"))
            views.setOnClickPendingIntent(
                R.id.widget_top_play_btn,
                servicePendingIntent(context, BriefingPlaybackService.ACTION_PLAY_MORNING, 311, foreground = true)
            )
        }

        val refreshIntent = Intent(context, BriefingTopNewsWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            312,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_top_refresh_btn, refreshPi)
        return views
    }

    private fun openAppPendingIntent(context: Context, reqCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun servicePendingIntent(
        context: Context,
        action: String,
        reqCode: Int,
        foreground: Boolean
    ): PendingIntent {
        val intent = Intent(context, BriefingPlaybackService::class.java).apply {
            this.action = action
        }
        return if (foreground) {
            PendingIntent.getForegroundService(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
