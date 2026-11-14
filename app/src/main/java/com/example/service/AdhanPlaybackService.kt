package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.PrayerPreferences
import com.example.util.AudioPlayerHelper

class AdhanPlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ADHAN) {
            AudioPlayerHelper.stopSound()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val prayerName = intent?.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME) ?: "الصلاة"
        val offsetMinutes = intent?.getIntExtra(PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, 0) ?: 0

        val notification = buildNotification(prayerName, offsetMinutes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val preferences = PrayerPreferences(applicationContext)
        AudioPlayerHelper.playSound(applicationContext, preferences.soundConfig) {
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

    private fun buildNotification(prayerName: String, offsetMinutes: Int): Notification {
        val notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "تنبيهات مواقيت الصلاة بالأقصر",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات مواعيد الصلوات والتنبيهات المسبقة لمحافظة الأقصر"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
                setSound(null, null) // Audio is played directly via MediaPlayer
            }
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AdhanPlaybackService::class.java).apply {
            action = ACTION_STOP_ADHAN
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            999,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (offsetMinutes > 0) {
            "تنبيه: اقترب موعد صلاة $prayerName"
        } else {
            "حان الآن موعد أذان $prayerName"
        }

        val text = if (offsetMinutes > 0) {
            "متبقي $offsetMinutes دقائق على موعد صلاة $prayerName في محافظة الأقصر"
        } else {
            "الله أكبر.. موعد صلاة $prayerName حسب توقيت محافظة الأقصر"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.luxor_prayer_icon_1790913481063)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "إيقاف الصوت", stopPendingIntent)
            .setVibrate(longArrayOf(0, 500, 250, 500))
            .build()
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
