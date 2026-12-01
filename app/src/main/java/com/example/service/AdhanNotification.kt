package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.repository.PrayerRepository

/** The adhan notification, with a stop button that is visible without expanding it. */
object AdhanNotification {

    fun build(context: Context, prayerName: String, offsetMinutes: Int): Notification {
        createChannel(context)

        val launchPendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            context,
            999,
            Intent(context, AdhanPlaybackService::class.java).apply {
                action = AdhanPlaybackService.ACTION_STOP_ADHAN
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cityName = PrayerRepository(context).getSelectedCity().name
        val title = if (offsetMinutes > 0) {
            "تنبيه: اقترب موعد صلاة $prayerName"
        } else {
            "حان الآن موعد أذان $prayerName"
        }
        val text = if (offsetMinutes > 0) {
            "متبقي $offsetMinutes دقائق على موعد صلاة $prayerName في $cityName"
        } else {
            "الله أكبر.. موعد صلاة $prayerName حسب توقيت $cityName"
        }
        val stopLabel = if (offsetMinutes > 0) "إيقاف الصوت" else "إيقاف الأذان"

        val content = RemoteViews(context.packageName, R.layout.notification_adhan).apply {
            setTextViewText(R.id.adhan_title, title)
            setTextViewText(R.id.adhan_text, text)
            setTextViewText(R.id.adhan_stop_btn, stopLabel)
            setOnClickPendingIntent(R.id.adhan_stop_btn, stopPendingIntent)
        }

        val builder = NotificationCompat.Builder(context, AdhanPlaybackService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(content)
            .setCustomBigContentView(content)
            .setCustomHeadsUpContentView(content)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(launchPendingIntent)
            // Android 14+ lets the user swipe the notification away: that stops the sound too
            .setDeleteIntent(stopPendingIntent)
            .setVibrate(longArrayOf(0, 500, 250, 500))

        // Show immediately instead of the delayed foreground-service notification on Android 12+
        builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        return builder.build()
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            AdhanPlaybackService.CHANNEL_ID,
            "تنبيهات مواقيت الصلاة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات مواعيد الصلوات والتنبيهات المسبقة"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500)
            setSound(null, null) // Audio is played directly via MediaPlayer
        }
        manager.createNotificationChannel(channel)
    }
}
