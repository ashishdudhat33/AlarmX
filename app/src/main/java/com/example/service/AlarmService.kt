package com.example.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.data.model.Alarm
import com.example.data.repository.AlarmRepository
import com.example.receiver.AlarmReceiver
import com.example.receiver.AlarmScheduler
import com.example.ui.screens.AlarmTriggerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmService : Service() {
    private val TAG = "AlarmService"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val alarmId = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1) ?: -1

        Log.d(TAG, "onStartCommand action: $action, alarmId: $alarmId")

        if (alarmId == -1) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == ACTION_STOP) {
            stopForegroundService()
            return START_NOT_STICKY
        }

        // Default or ACTION_START: Start alarm ringing and show full-screen foreground notification
        startAlarm(alarmId)

        return START_NOT_STICKY
    }

    private fun startAlarm(alarmId: Int) {
        val context = this
        val repository = AlarmRepository.getRepository(context)

        CoroutineScope(Dispatchers.IO).launch {
            val normalId = if (alarmId < 0) -alarmId else alarmId
            val alarm = repository.getAlarmById(normalId) ?: return@launch
            if (!alarm.enabled) {
                stopSelf()
                return@launch
            }

            // 1. Play the ringtone
            AlarmPlayer.start(context, alarm.ringtone)

            // 2. Setup notification channel
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    AlarmReceiver.CHANNEL_ID,
                    "Alarm Trigger Channel",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Used to play notification alerts for Alarm Clock"
                    enableVibration(true)
                    setBypassDnd(true)
                }
                notificationManager.createNotificationChannel(channel)
            }

            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            // Snooze intent
            val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_SNOOZE
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                alarmId + 100000,
                snoozeIntent,
                pendingFlags
            )

            // Dismiss intent
            val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_DISMISS
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                alarmId + 200000,
                dismissIntent,
                pendingFlags
            )

            // Content click intent (opens full trigger screen)
            val clickIntent = Intent(context, AlarmTriggerActivity::class.java).apply {
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val clickPendingIntent = PendingIntent.getActivity(
                context,
                alarmId + 300000,
                clickIntent,
                pendingFlags
            )

            val builder = NotificationCompat.Builder(context, AlarmReceiver.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Alarm Ringing: ${alarm.label}")
                .setContentText(if (alarm.note.isNotBlank()) alarm.note else "Tap to open or choose action below.")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(false)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setFullScreenIntent(clickPendingIntent, true)
                .setContentIntent(clickPendingIntent)
                .addAction(android.R.drawable.ic_media_play, "Snooze", snoozePendingIntent)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissPendingIntent)

            // 3. Start Foreground Service
            startForeground(normalId, builder.build())

            // 4. Try to start the activity directly from background context
            try {
                context.startActivity(clickIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Error starting AlarmTriggerActivity directly: ${e.message}")
            }
        }
    }

    private fun stopForegroundService() {
        AlarmPlayer.stop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        AlarmPlayer.stop()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"
    }
}
