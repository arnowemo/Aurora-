package com.aurora.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

class AlarmScheduler(private val context: Context) {
    fun schedule(hour: Int, minute: Int): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(snoozePendingIntent())
        val pending = alarmPendingIntent()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        return scheduleAt(manager, target.timeInMillis, pending)
    }

    fun scheduleInMinutes(minutes: Int): Boolean {
        val target = Calendar.getInstance().apply {
            add(Calendar.MINUTE, minutes.coerceAtLeast(1))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return scheduleAt(manager, target.timeInMillis, snoozePendingIntent())
    }

    private fun scheduleAt(manager: AlarmManager, triggerAtMillis: Long, pending: PendingIntent): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                false
            } else {
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, pending), pending)
                true
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            false
        }
    }

    fun cancel() {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(alarmPendingIntent())
        manager.cancel(snoozePendingIntent())
    }

    private fun alarmPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE, Intent(context, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun snoozePendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, SNOOZE_REQUEST_CODE, Intent(context, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        private const val REQUEST_CODE = 4107
        private const val SNOOZE_REQUEST_CODE = 4110
    }
}
