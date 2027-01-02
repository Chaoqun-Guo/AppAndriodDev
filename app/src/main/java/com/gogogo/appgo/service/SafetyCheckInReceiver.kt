package com.gogogo.appgo.service

import androidx.core.content.edit
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.gogogo.appgo.MainActivity
import com.gogogo.appgo.R
import com.gogogo.appgo.domain.safety.SafetyCheckInState
import com.gogogo.appgo.domain.safety.SafetyCheckInTimer

private const val CHECKIN_PREFS = "appgo_safety_checkin"
private const val KEY_ACTIVE = "active"
private const val KEY_STARTED = "started_ms"
private const val KEY_TARGET = "target_ms"
private const val KEY_NOTE = "note"

private const val CHECKIN_CHANNEL_ID = "safety_checkin_alerts"
private const val CHECKIN_NOTIFICATION_ID = 4207
private const val ALARM_REQUEST_CODE = 4201
private const val SAFE_REQUEST_CODE = 4202
private const val EXTEND_REQUEST_CODE = 4203
private const val SOS_REQUEST_CODE = 4204

/**
 * Offline overdue-return safety check-in scheduler backed by AlarmManager.setAndAllowWhileIdle
 * (works through Doze without requiring restricted SCHEDULE_EXACT_ALARM permission).
 */
object SafetyCheckInScheduler {
    const val ACTION_ALARM = "com.gogogo.appgo.action.SAFETY_CHECKIN_ALARM"
    const val ACTION_MARK_SAFE = "com.gogogo.appgo.action.SAFETY_CHECKIN_MARK_SAFE"
    const val ACTION_EXTEND_30M = "com.gogogo.appgo.action.SAFETY_CHECKIN_EXTEND_30M"
    const val EXTRA_OPEN_SOS = "extra_open_sos"

    fun load(context: Context): SafetyCheckInState {
        val prefs = context.getSharedPreferences(CHECKIN_PREFS, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        if (!active) return SafetyCheckInState()
        val target = prefs.getLong(KEY_TARGET, 0L)
        if (target <= 0L) return SafetyCheckInState()
        return SafetyCheckInState(
            active = true,
            startedEpochMillis = prefs.getLong(KEY_STARTED, 0L),
            targetEpochMillis = target,
            note = prefs.getString(KEY_NOTE, "") ?: "",
        )
    }

    fun start(context: Context, durationMinutes: Int, note: String): SafetyCheckInState {
        val state = SafetyCheckInTimer.start(System.currentTimeMillis(), durationMinutes, note)
        persistAndSchedule(context, state)
        return state
    }

    fun extend(context: Context, addMinutes: Int): SafetyCheckInState {
        val current = load(context)
        if (!current.active) return current
        val next = SafetyCheckInTimer.extend(current, System.currentTimeMillis(), addMinutes)
        persistAndSchedule(context, next)
        dismissNotification(context)
        return next
    }

    fun cancel(context: Context): SafetyCheckInState {
        val cleared = SafetyCheckInTimer.cancel()
        context.getSharedPreferences(CHECKIN_PREFS, Context.MODE_PRIVATE).edit { clear() }
        cancelAlarm(context)
        dismissNotification(context)
        return cleared
    }

    private fun persistAndSchedule(context: Context, state: SafetyCheckInState) {
        context.getSharedPreferences(CHECKIN_PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ACTIVE, state.active)
            putLong(KEY_STARTED, state.startedEpochMillis)
            putLong(KEY_TARGET, state.targetEpochMillis)
            putString(KEY_NOTE, state.note)
        }
        scheduleAlarm(context, state.targetEpochMillis)
    }

    private fun scheduleAlarm(context: Context, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, SafetyCheckInReceiver::class.java).apply {
            action = ACTION_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, SafetyCheckInReceiver::class.java).apply {
            action = ACTION_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    internal fun dismissNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(CHECKIN_NOTIFICATION_ID)
    }

    internal fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHECKIN_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHECKIN_CHANNEL_ID,
            context.getString(R.string.checkin_notif_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.checkin_notif_channel_desc)
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)
    }
}

class SafetyCheckInReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            SafetyCheckInScheduler.ACTION_MARK_SAFE -> SafetyCheckInScheduler.cancel(context)
            SafetyCheckInScheduler.ACTION_EXTEND_30M -> SafetyCheckInScheduler.extend(context, 30)
            SafetyCheckInScheduler.ACTION_ALARM -> {
                val state = SafetyCheckInScheduler.load(context)
                if (!state.active) return
                postOverdueNotification(context, state.note)
            }
        }
    }

    private fun postOverdueNotification(context: Context, note: String) {
        SafetyCheckInScheduler.ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val safePi = PendingIntent.getBroadcast(
            context,
            SAFE_REQUEST_CODE,
            Intent(context, SafetyCheckInReceiver::class.java).apply {
                action = SafetyCheckInScheduler.ACTION_MARK_SAFE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val extendPi = PendingIntent.getBroadcast(
            context,
            EXTEND_REQUEST_CODE,
            Intent(context, SafetyCheckInReceiver::class.java).apply {
                action = SafetyCheckInScheduler.ACTION_EXTEND_30M
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val sosPi = PendingIntent.getActivity(
            context,
            SOS_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(SafetyCheckInScheduler.EXTRA_OPEN_SOS, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = if (note.isNotBlank()) {
            context.getString(R.string.checkin_notif_body_note, note)
        } else {
            context.getString(R.string.checkin_notif_body)
        }
        val notification = NotificationCompat.Builder(context, CHECKIN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_record)
            .setContentTitle(context.getString(R.string.checkin_notif_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setContentIntent(openPi)
            .addAction(0, context.getString(R.string.checkin_action_safe), safePi)
            .addAction(0, context.getString(R.string.checkin_action_extend_30), extendPi)
            .addAction(0, context.getString(R.string.checkin_action_open_sos), sosPi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(CHECKIN_NOTIFICATION_ID, notification) }
    }
}
