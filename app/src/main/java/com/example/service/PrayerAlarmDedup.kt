package com.example.service

import android.content.Context
import com.example.data.model.PrayerType

object PrayerAlarmDedup {
    private const val PREFS_NAME = "luxor_alarm_dedup"
    private const val COOLDOWN_MILLIS = 20 * 60 * 1000L // 20 minutes cooldown for same prayer & offset

    fun shouldProcessTrigger(
        context: Context,
        prayerId: String,
        dayKey: String,
        offsetMinutes: Int,
        scheduledTimeMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastScheduledMillis = prefs.getLong("last_scheduled_$prayerId", -1L)
        val lastTriggerMillis = prefs.getLong("last_trigger_$prayerId", 0L)
        val lastDayKey = prefs.getString("last_day_$prayerId", null)
        val lastOffset = prefs.getInt("last_offset_$prayerId", -1)

        // Exact same scheduled alarm instance already processed
        if (scheduledTimeMillis > 0L && lastScheduledMillis == scheduledTimeMillis) {
            return false
        }

        // Same day & same offset triggered within 20 minutes cooldown
        if (lastDayKey == dayKey &&
            lastOffset == offsetMinutes &&
            (nowMillis - lastTriggerMillis) in 0 until COOLDOWN_MILLIS
        ) {
            return false
        }

        return true
    }

    fun markTriggered(
        context: Context,
        prayerId: String,
        dayKey: String,
        offsetMinutes: Int,
        scheduledTimeMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("last_scheduled_$prayerId", scheduledTimeMillis)
            .putLong("last_trigger_$prayerId", nowMillis)
            .putString("last_day_$prayerId", dayKey)
            .putInt("last_offset_$prayerId", offsetMinutes)
            .apply()
    }

    fun wasHandledForSchedule(
        context: Context,
        prayerType: PrayerType,
        dayKey: String,
        offsetMinutes: Int
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastDayKey = prefs.getString("last_day_${prayerType.id}", null)
        val lastOffset = prefs.getInt("last_offset_${prayerType.id}", -1)
        return lastDayKey == dayKey && lastOffset == offsetMinutes
    }

    fun clearForPrayer(context: Context, prayerType: PrayerType) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("last_scheduled_${prayerType.id}")
            .remove("last_trigger_${prayerType.id}")
            .remove("last_day_${prayerType.id}")
            .remove("last_offset_${prayerType.id}")
            .apply()
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
