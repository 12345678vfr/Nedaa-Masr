package com.example.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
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

        // With "silence at the iqama", plan the quiet period now that we know the prayer time
        PrayerSilence.onAdhanAlarm(context, prayerType, scheduledTimeMillis, offsetMinutes)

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
            AudioPlayerHelper.playSound(context, preferences.soundConfig) {
                PrayerSilence.onAdhanFinished(context)
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                    ?.cancel(AdhanPlaybackService.NOTIFICATION_ID)
            }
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

        notificationManager.notify(
            AdhanPlaybackService.NOTIFICATION_ID,
            AdhanNotification.build(context, prayerName, offsetMinutes)
        )
    }
}
