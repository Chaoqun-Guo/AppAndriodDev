package com.gogogo.appgo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.gogogo.appgo.MainActivity
import com.gogogo.appgo.R
import com.gogogo.appgo.service.GpsRecordingService
import com.gogogo.appgo.service.GpsRecordingSession

/**
 * Compact 4×1 home-screen AppWidget showing live AppGo recording status
 * with one-tap Open / Stop actions.
 */
class AppGoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_STOP_RECORDING) {
            GpsRecordingService.stop(context)
            refreshAll(context)
        }
    }

    companion object {
        private const val ACTION_STOP_RECORDING = "com.gogogo.appgo.widget.ACTION_STOP_RECORDING"

        fun refreshAll(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appContext)
                val ids = mgr.getAppWidgetIds(ComponentName(appContext, AppGoWidgetProvider::class.java))
                ids.forEach { id -> updateSingleWidget(appContext, mgr, id) }
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
        ) {
            val session = GpsRecordingSession.state.value
            val views = RemoteViews(context.packageName, R.layout.widget_appgo_record)

            if (session.isRunning) {
                val title = session.fileName?.removeSuffix(".gpx").orEmpty()
                    .ifBlank { com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_recording_fallback_title) }
                views.setTextViewText(R.id.widget_status, com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_status_recording))
                views.setTextColor(R.id.widget_status, 0xFF66BB6A.toInt())
                views.setTextViewText(R.id.widget_title, com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_title_points, title, session.pointCount))
                views.setTextViewText(R.id.widget_action_btn, com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_btn_stop))

                val stopIntent = Intent(context, AppGoWidgetProvider::class.java).apply {
                    action = ACTION_STOP_RECORDING
                }
                val stopPending = PendingIntent.getBroadcast(
                    context,
                    widgetId + 1000,
                    stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_action_btn, stopPending)
            } else {
                views.setTextViewText(R.id.widget_status, com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_brand_title))
                views.setTextColor(R.id.widget_status, 0xFFA8B7AA.toInt())
                views.setTextViewText(R.id.widget_title, com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_status_idle))
                views.setTextViewText(R.id.widget_action_btn, com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(context, R.string.widget_btn_open))

                val openPending = buildOpenAppPendingIntent(context, widgetId + 2000)
                views.setOnClickPendingIntent(R.id.widget_action_btn, openPending)
            }

            val sosIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(com.gogogo.appgo.service.SafetyCheckInScheduler.EXTRA_OPEN_SOS, true)
            }
            val sosPending = PendingIntent.getActivity(
                context,
                widgetId + 3000,
                sosIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_sos_btn, sosPending)
            views.setOnClickPendingIntent(R.id.widget_root, buildOpenAppPendingIntent(context, widgetId))
            manager.updateAppWidget(widgetId, views)
        }

        private fun buildOpenAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
