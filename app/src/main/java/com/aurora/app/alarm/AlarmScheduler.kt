package com.aurora.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

class AlarmScheduler(private val context: Context) {
    fun schedule(hour: Int, minute: Int, repeatDaysMask: Int = 127): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = alarmPendingIntent()
        val now = System.currentTimeMillis()
        val allowedDays = repeatDaysMask.coerceIn(1, 127)
        val target = Calendar.getInstance()
        var found = false
        for (offset in 0..7) {
            val candidate = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val dayBit = 1 shl (candidate.get(Calendar.DAY_OF_WEEK) - 1)
            if ((allowedDays and dayBit) != 0 && candidate.timeInMillis > now) {
                target.timeInMillis = candidate.timeInMillis
                found = true
                break
            }
        }
        if (!found) return false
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
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent()), pending)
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

    private fun showPendingIntent(): PendingIntent = PendingIntent.getActivity(
        context, SHOW_REQUEST_CODE, Intent(context, com.aurora.app.MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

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
        private const val SHOW_REQUEST_CODE = 4105
        private const val SNOOZE_REQUEST_CODE = 4110
    }
}
