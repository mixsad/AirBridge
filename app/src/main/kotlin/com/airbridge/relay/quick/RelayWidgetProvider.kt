package com.airbridge.relay.quick

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import com.airbridge.relay.R
import com.airbridge.relay.i18n.AppLanguage

/** 桌面小组件：按尺寸自适应 2x1 / 4x1 / 4x2 三套布局，发送端与接收端自动切换状态和按钮。 */
class RelayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { updateWidget(context, appWidgetManager, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onEnabled(context: Context) {
        updateAllWidgets(context)
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = runCatching {
                manager.getAppWidgetIds(ComponentName(app, RelayWidgetProvider::class.java))
            }.getOrDefault(IntArray(0))
            ids.forEach { updateWidget(app, manager, it) }
        }

        fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val app = context.applicationContext
            val snapshot = QuickControlCenter.snapshot()
            val presentation = QuickControlCenter.presentation(snapshot)
            val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
            val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            val size = QuickControlCenter.widgetLayoutForSize(width, height)
            val layout = when (size) {
                WidgetSize.COMPACT -> R.layout.widget_compact
                WidgetSize.MEDIUM -> R.layout.widget_medium
                WidgetSize.LARGE -> R.layout.widget_large
            }
            val views = RemoteViews(app.packageName, layout)
            views.setTextViewText(R.id.widget_status_title, AppLanguage.translate(presentation.title))
            views.setTextViewText(R.id.widget_status_subtitle, AppLanguage.translate(presentation.subtitle))
            views.setImageViewResource(R.id.widget_status_icon, QuickControlCenter.widgetIcon(presentation.icon))
            views.setTextViewText(
                R.id.widget_primary_button,
                AppLanguage.translate(
                    if (size == WidgetSize.LARGE) presentation.primaryLabel
                    else QuickControlCenter.compactLabel(presentation.primaryLabel)
                )
            )
            views.setOnClickPendingIntent(
                R.id.widget_primary_button,
                QuickControlCenter.pendingIntent(app, presentation.primaryAction, 101)
            )
            if (size != WidgetSize.COMPACT) {
                views.setTextViewText(
                    R.id.widget_secondary_button,
                    AppLanguage.translate(
                        if (size == WidgetSize.LARGE) presentation.secondaryLabel
                        else QuickControlCenter.compactLabel(presentation.secondaryLabel)
                    )
                )
                views.setOnClickPendingIntent(
                    R.id.widget_secondary_button,
                    QuickControlCenter.pendingIntent(app, presentation.secondaryAction, 102)
                )
            }
            if (size == WidgetSize.LARGE) {
                views.setTextViewText(R.id.widget_role, AppLanguage.translate(presentation.roleLabel))
            }
            views.setOnClickPendingIntent(R.id.widget_root, QuickControlCenter.pendingIntent(app, QuickAction.OPEN_APP, 100))
            runCatching { manager.updateAppWidget(widgetId, views) }
        }
    }
}
