package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.PrayerType
import com.example.data.preferences.PrayerPreferences
import com.example.util.AudioPlayerHelper
import java.util.Calendar

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prayerId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_ID) ?: PrayerType.FAJR.id
        val prayerType = PrayerType.fromId(prayerId)
        val prayerName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME) ?: prayerType.arabicName
        val offsetMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, 0)
        val scheduledTimeMillis = intent.getLongExtra(PrayerAlarmScheduler.EXTRA_SCHEDULED_TIME_MILLIS, 0L)
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val dayKey = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_DAY_KEY)
            ?: "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"

        // Skip playback if alarm is severely stale (> 45 min after scheduled time, e.g., device was powered off)
        if (scheduledTimeMillis > 0L && (now - scheduledTimeMillis) > 45 * 60 * 1000L) {
            Log.w("PrayerAlarmReceiver", "Stale alarm ignored for $prayerId (scheduled=$scheduledTimeMillis, now=$now)")
            PrayerAlarmScheduler(context).scheduleAllPrayers(excludeTodayForPrayer = prayerType)
            com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(context)
            return
        }

        // Strict Deduplication Guard: Prevent duplicate triggers for the same prayer/day/schedule
        if (!PrayerAlarmDedup.shouldProcessTrigger(context, prayerId, dayKey, offsetMinutes, scheduledTimeMillis, now)) {
            Log.w("PrayerAlarmReceiver", "Duplicate alarm suppressed for $prayerId ($offsetMinutes min)")
            return
        }
        PrayerAlarmDedup.markTriggered(context, prayerId, dayKey, offsetMinutes, scheduledTimeMillis, now)

        // Start foreground service so Android/OEM battery managers do not suspend playback mid-Adhan
        val serviceIntent = Intent(context, AdhanPlaybackService::class.java).apply {
            putExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME, prayerName)
            putExtra(PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, offsetMinutes)
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            Log.w("PrayerAlarmReceiver", "Foreground service fallback: ${e.message}")
            showFallbackNotification(context, prayerName, offsetMinutes)
            val preferences = PrayerPreferences(context)
            AudioPlayerHelper.playSound(context, preferences.soundConfig)
        }

        // Reschedule alarms for tomorrow for this prayer and remaining prayers today
        PrayerAlarmScheduler(context).scheduleAllPrayers(excludeTodayForPrayer = prayerType)

        // Update home screen widgets immediately
        com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(context)
    }

    private fun showFallbackNotification(context: Context, prayerName: String, offsetMinutes: Int) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

        val channelId = AdhanPlaybackService.CHANNEL_ID

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "تنبيهات مواقيت الصلاة بالأقصر",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "إشعارات مواعيد الصلوات والتنبيهات المسبقة لمحافظة الأقصر"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 250, 500)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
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

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.luxor_prayer_icon_1790913481063)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVibrate(longArrayOf(0, 500, 250, 500))
            .build()

        notificationManager.notify(AdhanPlaybackService.NOTIFICATION_ID, notification)
    }
}
