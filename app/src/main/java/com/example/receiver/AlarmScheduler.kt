package com.example.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.model.Alarm
import com.example.data.repository.AlarmRepository
import java.util.Calendar
import java.util.Locale

object AlarmScheduler {
    private const val TAG = "AlarmScheduler"

    // Key intent extras
    const val EXTRA_ALARM_ID = "com.example.alarm.EXTRA_ID"

    fun scheduleAlarm(context: Context, alarm: Alarm) {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerTime = calculateNextTriggerTime(alarm)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarm.id)
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        // Use distinct Request Codes per alarm ID so they do not overwrite each other
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            flags
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                    Log.d(TAG, "Scheduled EXACT alarm ${alarm.id} at $triggerTime")
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                    Log.d(TAG, "Scheduled INEXACT alarm ${alarm.id} since exact is prohibited")
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
                Log.d(TAG, "Scheduled EXACT alarm ${alarm.id} (older SDK)")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException scheduling exact alarm ${alarm.id}: ${e.message}")
            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            } catch (ex: Exception) {
                Log.e(TAG, "Critical failure scheduling fallback: ${ex.message}")
            }
        }
    }

    fun cancelAlarm(context: Context, alarm: Alarm) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarm.id)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            flags
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            Log.d(TAG, "Canceled alarm ${alarm.id}")
        }
    }

    suspend fun rescheduleAllActiveAlarms(context: Context) {
        val repository = AlarmRepository.getRepository(context)
        val enabledAlarms = repository.getAllEnabledAlarms()
        for (alarm in enabledAlarms) {
            scheduleAlarm(context, alarm)
        }
        Log.d(TAG, "Rescheduled ${enabledAlarms.size} active alarms successfully")
    }

    /**
     * Calculates the millisecond timestamp for the next alarm trigger.
     */
    fun calculateNextTriggerTime(alarm: Alarm): Long {
        val now = Calendar.getInstance()
        val alarmTime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (alarm.isOneTime || alarm.repeatDays.isEmpty()) {
            // One-time alarm
            if (alarmTime.before(now)) {
                // If it already passed today, scheduled for tomorrow
                alarmTime.add(Calendar.DAY_OF_YEAR, 1)
            }
            return alarmTime.timeInMillis
        }

        // Repeating alarm
        // Map string weekday to Calendar weekday constants
        val dayMapping = mapOf(
            "Sun" to Calendar.SUNDAY,
            "Mon" to Calendar.MONDAY,
            "Tue" to Calendar.TUESDAY,
            "Wed" to Calendar.WEDNESDAY,
            "Thu" to Calendar.THURSDAY,
            "Fri" to Calendar.FRIDAY,
            "Sat" to Calendar.SATURDAY
        )

        val repeatDayInts = alarm.repeatDays.mapNotNull { dayMapping[it] }.sorted()
        if (repeatDayInts.isEmpty()) {
            if (alarmTime.before(now)) {
                alarmTime.add(Calendar.DAY_OF_YEAR, 1)
            }
            return alarmTime.timeInMillis
        }

        val todayWeekday = now.get(Calendar.DAY_OF_WEEK)
        var daysToAdding = -1

        // Let's find the nearest repeating day in the list
        // First, check if there is a match today, and if the alarm time is still in the future
        if (repeatDayInts.contains(todayWeekday) && alarmTime.after(now)) {
            daysToAdding = 0
        } else {
            // Find nearest repeating day starting from tomorrow
            for (i in 1..7) {
                val checkDay = (todayWeekday + i - 1) % 7 + 1
                if (repeatDayInts.contains(checkDay)) {
                    daysToAdding = i
                    break
                }
            }
        }

        if (daysToAdding == -1) {
            // Fallback to scheduling for tomorrow
            if (alarmTime.before(now)) {
                alarmTime.add(Calendar.DAY_OF_YEAR, 1)
            }
            return alarmTime.timeInMillis
        } else {
            alarmTime.add(Calendar.DAY_OF_YEAR, daysToAdding)
        }

        return alarmTime.timeInMillis
    }

    /**
     * Generates a descriptive countdown string until the nearest alarm.
     */
    fun getCountdownText(nextTriggerMillis: Long): String {
        val diff = nextTriggerMillis - System.currentTimeMillis()
        if (diff <= 0) return "No upcoming alarms"

        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24

        val remHours = hours % 24
        val remMinutes = minutes % 60

        return buildString {
            append("Next alarm sits in ")
            if (days > 0) {
                append("$days day${if (days > 1) "s" else ""}, ")
            }
            if (hours > 0 || days > 0) {
                append("$remHours hour${if (remHours != 1L) "s" else ""}, ")
            }
            append("$remMinutes minute${if (remMinutes != 1L) "s" else ""}")
        }
    }
}
