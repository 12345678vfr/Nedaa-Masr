package com.example.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.example.data.model.PrayerType
import com.example.data.model.SilenceStart
import com.example.data.preferences.PrayerPreferences

/**
 * Puts the phone on silent for a while after the adhan (or at the iqama) and puts the ringer back
 * afterwards. The end is an alarm, so it still happens if the app is closed or the phone restarts.
 * The ringer goes back only if the user did not change it by hand in the meantime.
 */
object PrayerSilence {

    const val ACTION_START = "com.example.ACTION_SILENCE_START"
    const val ACTION_END = "com.example.ACTION_SILENCE_END"
    private const val REQUEST_START = 7001
    private const val REQUEST_END = 7002
    private const val TAG = "PrayerSilence"

    /** Android lets an app switch to full silent only after the user grants Do Not Disturb access. */
    fun hasPolicyAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm?.isNotificationPolicyAccessGranted == true
    }

    /** Called when the adhan alarm fires: with the "at iqama" choice, plans the quiet period. */
    fun onAdhanAlarm(
        context: Context,
        prayer: PrayerType,
        scheduledTimeMillis: Long,
        offsetMinutes: Int
    ) {
        val settings = PrayerPreferences(context).silenceSettings
        if (!settings.enabled || settings.start != SilenceStart.AT_IQAMA) return
        val now = System.currentTimeMillis()
        val prayerTime = if (scheduledTimeMillis > 0L) scheduledTimeMillis + offsetMinutes * 60_000L else now
        val iqamaTime = prayerTime + prayer.iqamaMinutes * 60_000L
        if (iqamaTime <= now) startNow(context) else scheduleStart(context, iqamaTime)
    }

    /** Called when the adhan sound finishes or is stopped: with "after the adhan", starts the quiet period. */
    fun onAdhanFinished(context: Context) {
        val settings = PrayerPreferences(context).silenceSettings
        if (settings.enabled && settings.start == SilenceStart.AFTER_ADHAN) startNow(context)
    }

    fun startNow(context: Context) {
        val prefs = PrayerPreferences(context)
        val settings = prefs.silenceSettings
        if (!settings.enabled) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        val current = audio.ringerMode
        if (!prefs.silenceActive) prefs.silencePreviousMode = current

        val applied = applyQuiet(audio) ?: return
        val endAt = System.currentTimeMillis() + settings.minutes * 60_000L
        prefs.silenceActive = true
        prefs.silenceAppliedMode = applied
        prefs.silenceEndMillis = endAt
        scheduleAlarm(context, ACTION_END, REQUEST_END, endAt)
    }

    /** Ends the quiet period and gives the ringer back, unless the user already changed it. */
    fun end(context: Context) {
        val prefs = PrayerPreferences(context)
        if (!prefs.silenceActive) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val previous = prefs.silencePreviousMode
        val applied = prefs.silenceAppliedMode
        prefs.silenceActive = false
        cancelAlarm(context, ACTION_END, REQUEST_END)
        if (audio != null && previous >= 0 && audio.ringerMode == applied) {
            try {
                audio.ringerMode = previous
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot restore the ringer: ${e.message}")
            }
        }
    }

    /** After a restart or an update: finish a quiet period that is over, or plan its end again. */
    fun recover(context: Context) {
        val prefs = PrayerPreferences(context)
        if (!prefs.silenceActive) return
        val endAt = prefs.silenceEndMillis
        if (endAt <= System.currentTimeMillis()) end(context)
        else scheduleAlarm(context, ACTION_END, REQUEST_END, endAt)
    }

    /** Turning the feature off also gives the ringer back and drops what was planned. */
    fun cancelAll(context: Context) {
        cancelAlarm(context, ACTION_START, REQUEST_START)
        end(context)
    }

    private fun applyQuiet(audio: AudioManager): Int? {
        for (mode in intArrayOf(AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_VIBRATE)) {
            try {
                audio.ringerMode = mode
                if (audio.ringerMode == mode) return mode
            } catch (e: SecurityException) {
                // Silent needs Do Not Disturb access; vibrate is the closest allowed mode
                Log.w(TAG, "Cannot set ringer mode $mode: ${e.message}")
            }
        }
        return null
    }

    private fun scheduleStart(context: Context, atMillis: Long) =
        scheduleAlarm(context, ACTION_START, REQUEST_START, atMillis)

    private fun pending(context: Context, action: String, request: Int, flags: Int): PendingIntent? {
        val intent = Intent(context, PrayerSilenceReceiver::class.java).apply { this.action = action }
        return PendingIntent.getBroadcast(context, request, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun scheduleAlarm(context: Context, action: String, request: Int, atMillis: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(context, action, request, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        try {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    private fun cancelAlarm(context: Context, action: String, request: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = pending(context, action, request, PendingIntent.FLAG_NO_CREATE) ?: return
        am.cancel(pi)
        pi.cancel()
    }
}
