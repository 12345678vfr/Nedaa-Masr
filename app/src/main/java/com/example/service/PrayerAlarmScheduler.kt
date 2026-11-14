package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.MainActivity
import com.example.data.model.PrayerType
import com.example.data.preferences.PrayerPreferences
import com.example.data.repository.PrayerRepository
import java.util.Calendar

class PrayerAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    private val repository = PrayerRepository(context)
    private val preferences = PrayerPreferences(context)

    fun canScheduleExactAlarms(): Boolean {
        val am = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAllPrayers(excludeTodayForPrayer: PrayerType? = null) {
        if (alarmManager == null) return

        val timeMode = preferences.timeMode
        val now = Calendar.getInstance()
        val currentMonth = now.get(Calendar.MONTH) + 1
        val activeMonth = if (currentMonth == 11) 11 else 10
        val activeMaxDays = if (activeMonth == 11) 30 else 31
        val currentDay = now.get(Calendar.DAY_OF_MONTH).coerceIn(1, activeMaxDays)
        val todayDayKey = formatDayKey(now)
        val todayAdjusted = repository.getAdjustedDayPrayers(activeMonth, currentDay, timeMode)

        val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrowMonth = if (tomorrowCal.get(Calendar.MONTH) + 1 == 11) 11 else 10
        val tomorrowMaxDays = if (tomorrowMonth == 11) 30 else 31
        val tomorrowDay = tomorrowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, tomorrowMaxDays)
        val tomorrowDayKey = formatDayKey(tomorrowCal)
        val tomorrowAdjusted = repository.getAdjustedDayPrayers(tomorrowMonth, tomorrowDay, timeMode)

        for (prayerType in PrayerType.obligatoryPrayers) {
            val config = preferences.getAlarmConfig(prayerType)
            if (!config.enabled) {
                cancelAlarm(prayerType)
                continue
            }

            val todayItem = todayAdjusted.find { it.type == prayerType } ?: continue
            val alarmCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, todayItem.hour24)
                set(Calendar.MINUTE, todayItem.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, -config.offsetMinutes)
            }

            val alreadyHandledToday = (prayerType == excludeTodayForPrayer) ||
                PrayerAlarmDedup.wasHandledForSchedule(context, prayerType, todayDayKey, config.offsetMinutes)

            // If time already passed for today (or within 60s), or already fired today, schedule for tomorrow
            val targetCal: Calendar
            val targetDayKey: String
            if (alreadyHandledToday || alarmCal.timeInMillis <= now.timeInMillis + 60_000L) {
                val tomorrowItem = tomorrowAdjusted.find { it.type == prayerType } ?: todayItem
                targetCal = Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, tomorrowItem.hour24)
                    set(Calendar.MINUTE, tomorrowItem.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.MINUTE, -config.offsetMinutes)
                }
                targetDayKey = tomorrowDayKey
            } else {
                targetCal = alarmCal
                targetDayKey = todayDayKey
            }

            scheduleAlarm(prayerType, targetCal.timeInMillis, config.offsetMinutes, targetDayKey)
        }
    }

    private fun scheduleAlarm(
        prayerType: PrayerType,
        triggerAtMillis: Long,
        offsetMinutes: Int,
        dayKey: String
    ) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_PRAYER_ALARM
            data = Uri.parse("nadaprayer://alarm/${prayerType.id}")
            putExtra(EXTRA_PRAYER_ID, prayerType.id)
            putExtra(EXTRA_PRAYER_NAME, prayerType.arabicName)
            putExtra(EXTRA_OFFSET_MINUTES, offsetMinutes)
            putExtra(EXTRA_SCHEDULED_TIME_MILLIS, triggerAtMillis)
            putExtra(EXTRA_PRAYER_DAY_KEY, dayKey)
        }

        val requestCode = getRequestCode(prayerType)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            requestCode + 1000,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager?.let { am ->
            try {
                // Always clear previous alarm for this prayer before scheduling the new exact one
                am.cancel(pendingIntent)

                if (canScheduleExactAlarms()) {
                    // setAlarmClock bypasses Doze, App Standby, and OEM alarm batching (ColorOS/MIUI/OneUI)
                    // so the Adhan fires at the exact minute and second.
                    val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                    am.setAlarmClock(alarmClockInfo, pendingIntent)
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        am.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    } else {
                        am.setExact(
                            AlarmManager.RTC_WAKEUP,
                            triggerAtMillis,
                            pendingIntent
                        )
                    }
                }
            } catch (e: SecurityException) {
                Log.w("PrayerScheduler", "Cannot schedule exact alarm: ${e.message}")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            }
        }
    }

    fun cancelAlarm(prayerType: PrayerType) {
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            action = ACTION_PRAYER_ALARM
            data = Uri.parse("nadaprayer://alarm/${prayerType.id}")
        }
        val requestCode = getRequestCode(prayerType)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null && alarmManager != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun getRequestCode(prayerType: PrayerType): Int {
        return when (prayerType) {
            PrayerType.FAJR -> 101
            PrayerType.SUNRISE -> 102
            PrayerType.DHUHR -> 103
            PrayerType.ASR -> 104
            PrayerType.SUNSET -> 105
            PrayerType.MAGHRIB -> 106
            PrayerType.ISHA -> 107
        }
    }

    private fun formatDayKey(cal: Calendar): String {
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    companion object {
        const val ACTION_PRAYER_ALARM = "com.example.ACTION_PRAYER_ALARM"
        const val EXTRA_PRAYER_ID = "extra_prayer_id"
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        const val EXTRA_OFFSET_MINUTES = "extra_offset_minutes"
        const val EXTRA_SCHEDULED_TIME_MILLIS = "extra_scheduled_time_millis"
        const val EXTRA_PRAYER_DAY_KEY = "extra_prayer_day_key"
    }
}
