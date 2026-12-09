package com.example.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.data.preferences.PrayerPreferences
import com.example.util.AudioPlayerHelper

class AdhanPlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ADHAN) {
            AudioPlayerHelper.stopSound()
            PrayerSilence.onAdhanFinished(applicationContext)
            stopForegroundCompat()
            // Also covers the fallback notification, which is not tied to this service
            (getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                ?.cancel(NOTIFICATION_ID)
            stopSelf()
            return START_NOT_STICKY
        }

        val prayerName = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME) ?: "الصلاة"
        val offsetMinutes = intent?.getIntExtra(PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, 0) ?: 0

        val notification = AdhanNotification.build(this, prayerName, offsetMinutes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        com.example.telemetry.UsageReporter.report(applicationContext)

        val preferences = PrayerPreferences(applicationContext)
        AudioPlayerHelper.playSound(applicationContext, preferences.soundConfig) {
            PrayerSilence.onAdhanFinished(applicationContext)
            stopForegroundCompat()
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (AudioPlayerHelper.isPlaying()) {
            AudioPlayerHelper.stopSound()
        }
    }

    companion object {
        const val ACTION_STOP_ADHAN = "com.example.ACTION_STOP_ADHAN"
        const val CHANNEL_ID = "prayer_times_luxor_channel_v2"
        const val NOTIFICATION_ID = 2001
    }
}
