package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.model.Alarm
import com.example.data.model.AlarmHistory
import com.example.data.repository.AlarmRepository
import com.example.service.AlarmPlayer
import com.example.service.AlarmService
import com.example.ui.screens.AlarmTriggerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        val action = intent.action

        Log.d(TAG, "AlarmReceiver received broadcast. ID: $alarmId, Action: $action")

        if (alarmId == -1) return

        val repository = AlarmRepository.getRepository(context)
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_SNOOZE -> {
                        handleSnooze(context, alarmId, repository)
                    }
                    ACTION_DISMISS -> {
                        handleDismiss(context, alarmId, repository)
                    }
                    else -> {
                        // Default is triggering alarm
                        handleTrigger(context, alarmId, repository)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling broadcast inside coroutine: ${e.message}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleTrigger(context: Context, alarmId: Int, repository: AlarmRepository) {
        val normalId = if (alarmId < 0) -alarmId else alarmId
        val alarm = repository.getAlarmById(normalId) ?: return
        if (!alarm.enabled) {
            Log.d(TAG, "Alarm $alarmId is disabled, skipping trigger")
            return
        }

        Log.d(TAG, "Alarm triggering: ${alarm.label} at ${alarm.hour}:${alarm.minute}")

        // Log history
        repository.insertHistory(
            AlarmHistory(
                alarmId = alarm.id,
                alarmLabel = if (alarmId < 0) "Snooze: ${alarm.label}" else alarm.label,
                alarmTime = alarm.getFormattedTime(),
                actionTaken = "Triggered"
            )
        )

        // Start ringing and show notification via Foreground Service
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }

        // Flag to indicate active alarm ringing for visual bindings
        activeRingingAlarmId = alarm.id
    }

    private suspend fun handleSnooze(context: Context, alarmId: Int, repository: AlarmRepository) {
        // Stop the alarm service (sound & vibration & notification)
        val serviceIntent = Intent(context, AlarmService::class.java)
        context.stopService(serviceIntent)

        AlarmPlayer.stop()
        cancelNotification(context, alarmId)
        activeRingingAlarmId = -1

        // Send a broadcast to close the AlarmTriggerActivity if it is open
        context.sendBroadcast(Intent(ACTION_CLOSE_ACTIVITY))

        val normalId = if (alarmId < 0) -alarmId else alarmId
        val alarm = repository.getAlarmById(normalId) ?: return
        
        // Calculate snooze alarm time (e.g. current calendar + snoozeMinutes)
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.MINUTE, alarm.snoozeMinutes)
        val formatSnoozeTime = String.format(
            "%02d:%02d",
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE)
        )

        Log.d(TAG, "Snoozing alarm $alarmId for ${alarm.snoozeMinutes} minutes to $formatSnoozeTime")

        // Log history
        repository.insertHistory(
            AlarmHistory(
                alarmId = alarm.id,
                alarmLabel = alarm.label,
                alarmTime = alarm.getFormattedTime(),
                actionTaken = "Snoozed (${alarm.snoozeMinutes} mins)"
            )
        )

        // Schedule a temporary one-time alarm for snooze minutes
        val snoozeAlarm = alarm.copy(
            id = if (alarmId < 0) alarmId else -alarm.id, // Keep the same negative ID if already negative, or negate it
            hour = calendar.get(Calendar.HOUR_OF_DAY),
            minute = calendar.get(Calendar.MINUTE),
            isOneTime = true,
            enabled = true,
            label = "Snooze: ${alarm.label}"
        )
        AlarmScheduler.scheduleAlarm(context, snoozeAlarm)
    }

    private suspend fun handleDismiss(context: Context, alarmId: Int, repository: AlarmRepository) {
        // Stop the alarm service (sound & vibration & notification)
        val serviceIntent = Intent(context, AlarmService::class.java)
        context.stopService(serviceIntent)

        AlarmPlayer.stop()
        cancelNotification(context, alarmId)
        activeRingingAlarmId = -1

        // Send a broadcast to close the AlarmTriggerActivity if it is open
        context.sendBroadcast(Intent(ACTION_CLOSE_ACTIVITY))

        val alarm = repository.getAlarmById(if (alarmId < 0) -alarmId else alarmId) ?: return

        Log.d(TAG, "Dismissing alarm $alarmId")

        // Log history
        repository.insertHistory(
            AlarmHistory(
                alarmId = alarm.id,
                alarmLabel = alarm.label,
                alarmTime = alarm.getFormattedTime(),
                actionTaken = "Dismissed"
            )
        )

        if (alarm.isOneTime) {
            // Disable the one-time alarm
            val updatedAlarm = alarm.copy(enabled = false)
            repository.updateAlarm(updatedAlarm)
            Log.d(TAG, "Disabled one-time alarm $alarmId on dismissal")
        } else {
            // Repeating alarms stay enabled and schedule for the next trigger day
            AlarmScheduler.scheduleAlarm(context, alarm)
            Log.d(TAG, "Rescheduled repeating alarm $alarmId for next day")
        }

        // If we dismissed a snooze alarm, ensure that negative ID trigger is canceled
        if (alarmId < 0) {
            val mockSnooze = alarm.copy(id = alarmId)
            AlarmScheduler.cancelAlarm(context, mockSnooze)
        }
    }

    private fun showAlarmNotification(context: Context, alarm: Alarm) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Alarm Trigger Channel",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Used to play notification alerts for Alarm Clock"
                enableVibration(true)
                setBypassDnd(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        // Snooze intent
        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id + 100000,
            snoozeIntent,
            flags
        )

        // Dismiss intent
        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DISMISS
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id + 200000,
            dismissIntent,
            flags
        )

        // Content click goes to MainActivity or Trigger Activity
        val clickIntent = Intent(context, AlarmTriggerActivity::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        }
        val clickPendingIntent = PendingIntent.getActivity(
            context,
            alarm.id + 300000,
            clickIntent,
            flags
        )

        // Notification builder with category ALARM, high priority, and fullScreenIntent
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Alarm Ringing: ${alarm.label}")
            .setContentText("Tap to open or choose action below.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(clickPendingIntent, true)
            .setContentIntent(clickPendingIntent)
            .addAction(android.R.drawable.ic_media_play, "Snooze", snoozePendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissPendingIntent)

        notificationManager.notify(alarm.id, builder.build())
    }

    private fun cancelNotification(context: Context, alarmId: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.cancel(alarmId)
        // Also safeguard clearing of absolute negative snooze id
        if (alarmId > 0) {
            notificationManager?.cancel(-alarmId)
        } else {
            notificationManager?.cancel(-alarmId)
        }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
        const val CHANNEL_ID = "com.example.alarm.CHANNEL_ID"
        const val ACTION_SNOOZE = "com.example.alarm.ACTION_SNOOZE"
        const val ACTION_DISMISS = "com.example.alarm.ACTION_DISMISS"
        const val ACTION_CLOSE_ACTIVITY = "com.example.alarm.ACTION_CLOSE_ACTIVITY"

        @Volatile
        var activeRingingAlarmId: Int = -1
    }
}
