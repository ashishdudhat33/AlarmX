package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

object AlarmPlayer {
    private const val TAG = "AlarmPlayer"
    private var mediaPlayer: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var audioFocusChangeListener: AudioManager.OnAudioFocusChangeListener? = null

    fun start(context: Context, ringtoneName: String) {
        stop()

        Log.d(TAG, "Starting alarm playback for ringtone: $ringtoneName")

        // 1. Manage Audio Focus
        try {
            audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
                Log.d(TAG, "Audio focus changed: $focusChange")
                when (focusChange) {
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        // Usually alarms shouldn't lose focus easily, but if they do, duck the volume
                        try {
                            mediaPlayer?.setVolume(0.2f, 0.2f)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to duck volume: ${e.message}")
                        }
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        try {
                            mediaPlayer?.setVolume(1.0f, 1.0f)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to restore volume: ${e.message}")
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(audioFocusChangeListener!!)
                    .build()
                focusRequest = request
                audioManager?.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                audioManager?.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request audio focus: ${e.message}")
        }

        // 2. Get sound Uri based on ringtoneName selection
        val toneUri: Uri = when (ringtoneName) {
            "Default Synth" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            "Forest Birds" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            "Digital Beep" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            "Gentle Harp" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            else -> {
                if (ringtoneName.startsWith("/") || ringtoneName.contains("/")) {
                    val file = java.io.File(ringtoneName)
                    if (file.exists()) {
                        Uri.fromFile(file)
                    } else {
                        try {
                            Uri.parse(ringtoneName)
                        } catch (e: Exception) {
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        }
                    }
                } else {
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                }
            }
        } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

        // 3. Play using MediaPlayer for loop support and better focus control
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(context, toneUri)
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                setAudioAttributes(audioAttributes)
                isLooping = true
                prepare()
                start()
            }
            Log.d(TAG, "MediaPlayer started successfully")
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer failed: ${e.message}. Falling back to Ringtone.")
            // Fallback to RingtoneManager
            try {
                ringtone = RingtoneManager.getRingtone(context, toneUri)?.apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        audioAttributes = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    }
                    play()
                }
            } catch (ex: Exception) {
                Log.e(TAG, "Absolute fallback failure: ${ex.message}")
            }
        }

        // 4. Play Vibrator feedback
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        vibrator?.let { vib ->
            if (vib.hasVibrator()) {
                val pattern = longArrayOf(0, 500, 500, 500, 500)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = VibrationEffect.createWaveform(pattern, 0) // Loop at 0
                    vib.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(pattern, 0)
                }
            }
        }
    }

    fun stop() {
        Log.d(TAG, "Stopping alarm sound and vibration.")
        
        // 1. Release MediaPlayer
        try {
            mediaPlayer?.let {
                if (it.isPlaying) {
                    it.stop()
                }
                it.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed stopping MediaPlayer: ${e.message}")
        } finally {
            mediaPlayer = null
        }

        // 2. Release Ringtone
        try {
            ringtone?.let {
                if (it.isPlaying) {
                    it.stop()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed stopping Ringtone: ${e.message}")
        } finally {
            ringtone = null
        }

        // 3. Stop vibrating
        try {
            vibrator?.cancel()
        } catch (e: Exception) {
            Log.e(TAG, "Failed cancelling vibration: ${e.message}")
        } finally {
            vibrator = null
        }

        // 4. Release Audio Focus
        try {
            audioManager?.let { am ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(audioFocusChangeListener)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed releasing audio focus: ${e.message}")
        } finally {
            focusRequest = null
            audioFocusChangeListener = null
            audioManager = null
        }
    }
}
