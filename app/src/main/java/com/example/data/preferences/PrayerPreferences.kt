package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.AppFont
import com.example.data.model.AppThemePalette
import com.example.data.model.SilenceSettings
import com.example.data.model.SilenceStart
import com.example.data.model.ThemeMode
import com.example.data.model.City
import com.example.data.model.PrayerAlarmConfig
import com.example.data.model.PrayerType
import com.example.data.model.SoundConfig
import com.example.data.model.TimeMode

class PrayerPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("luxor_prayer_prefs", Context.MODE_PRIVATE)

    var timeMode: TimeMode
        get() = TimeMode.AUTO
        set(value) {
            prefs.edit().putString(KEY_TIME_MODE, TimeMode.AUTO.name).apply()
        }

    var selectedCityId: String
        get() = prefs.getString(KEY_CITY_ID, City.DEFAULT_ID) ?: City.DEFAULT_ID
        set(value) {
            prefs.edit().putString(KEY_CITY_ID, value).apply()
        }

    var appTheme: AppThemePalette
        get() {
            val id = prefs.getString(KEY_APP_THEME, AppThemePalette.EMERALD.id) ?: AppThemePalette.EMERALD.id
            return AppThemePalette.fromId(id)
        }
        set(value) {
            prefs.edit().putString(KEY_APP_THEME, value.id).apply()
        }

    var themeMode: ThemeMode
        get() = ThemeMode.fromId(prefs.getString(KEY_THEME_MODE, null))
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.id).apply()
        }

    /** True = 17:05, false = 05:05 م. */
    var use24HourClock: Boolean
        get() = prefs.getBoolean(KEY_CLOCK_24H, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CLOCK_24H, value).apply()
        }

    /** Days to add to the calculated Hijri date (-1, 0 or 1) when the official announcement differs. */
    var hijriOffsetDays: Int
        get() = prefs.getInt(KEY_HIJRI_OFFSET, 0).coerceIn(-1, 1)
        set(value) {
            prefs.edit().putInt(KEY_HIJRI_OFFSET, value.coerceIn(-1, 1)).apply()
        }

    /** Multiplier applied to every text size in the app. */
    var fontScale: Float
        get() = prefs.getFloat(KEY_FONT_SCALE, 1.0f)
        set(value) {
            prefs.edit().putFloat(KEY_FONT_SCALE, value).apply()
        }

    var appFont: AppFont
        get() = AppFont.fromId(prefs.getString(KEY_APP_FONT, null))
        set(value) {
            prefs.edit().putString(KEY_APP_FONT, value.id).apply()
        }

    var silenceSettings: SilenceSettings
        get() = SilenceSettings(
            enabled = prefs.getBoolean(KEY_SILENCE_ENABLED, false),
            minutes = prefs.getInt(KEY_SILENCE_MINUTES, 10)
                .coerceIn(SilenceSettings.MIN_MINUTES, SilenceSettings.MAX_MINUTES),
            start = SilenceStart.fromId(prefs.getString(KEY_SILENCE_START, null))
        )
        set(value) {
            prefs.edit()
                .putBoolean(KEY_SILENCE_ENABLED, value.enabled)
                .putInt(KEY_SILENCE_MINUTES, value.minutes)
                .putString(KEY_SILENCE_START, value.start.id)
                .apply()
        }

    // State of a quiet period that is running right now (so it can be ended even after a restart)
    var silenceActive: Boolean
        get() = prefs.getBoolean(KEY_SILENCE_ACTIVE, false)
        set(value) { prefs.edit().putBoolean(KEY_SILENCE_ACTIVE, value).apply() }

    var silenceEndMillis: Long
        get() = prefs.getLong(KEY_SILENCE_END, 0L)
        set(value) { prefs.edit().putLong(KEY_SILENCE_END, value).apply() }

    /** The ringer mode the phone had before the quiet period began. */
    var silencePreviousMode: Int
        get() = prefs.getInt(KEY_SILENCE_PREV_MODE, -1)
        set(value) { prefs.edit().putInt(KEY_SILENCE_PREV_MODE, value).apply() }

    /** The ringer mode this app switched to, used to tell whether the user changed it meanwhile. */
    var silenceAppliedMode: Int
        get() = prefs.getInt(KEY_SILENCE_APPLIED_MODE, -1)
        set(value) { prefs.edit().putInt(KEY_SILENCE_APPLIED_MODE, value).apply() }

    fun getAlarmConfig(prayer: PrayerType): PrayerAlarmConfig {
        val enabledKey = "alarm_enabled_${prayer.id}"
        val offsetKey = "alarm_offset_${prayer.id}"

        val defaultOffset = when (prayer) {
            PrayerType.FAJR -> 10
            PrayerType.DHUHR -> 5
            PrayerType.ASR -> 10
            PrayerType.MAGHRIB -> 10
            PrayerType.ISHA -> 15
            else -> 0
        }

        val enabled = prefs.getBoolean(enabledKey, true)
        val offset = prefs.getInt(offsetKey, defaultOffset)
        return PrayerAlarmConfig(prayer, enabled, offset)
    }

    fun setAlarmConfig(prayer: PrayerType, enabled: Boolean, offsetMinutes: Int) {
        prefs.edit()
            .putBoolean("alarm_enabled_${prayer.id}", enabled)
            .putInt("alarm_offset_${prayer.id}", offsetMinutes)
            .apply()
    }

    var soundConfig: SoundConfig
        get() {
            val soundType = prefs.getString(KEY_SOUND_TYPE, SoundConfig.SOUND_TYPE_TAKBEER) ?: SoundConfig.SOUND_TYPE_TAKBEER
            val isCustom = prefs.getBoolean(KEY_IS_CUSTOM_SOUND, false)
            val uri = prefs.getString(KEY_CUSTOM_SOUND_URI, null)
            val name = prefs.getString(KEY_CUSTOM_SOUND_NAME, null)
            return SoundConfig(soundType, isCustom, uri, name)
        }
        set(value) {
            prefs.edit()
                .putString(KEY_SOUND_TYPE, value.soundType)
                .putBoolean(KEY_IS_CUSTOM_SOUND, value.isCustom)
                .putString(KEY_CUSTOM_SOUND_URI, value.customUriString)
                .putString(KEY_CUSTOM_SOUND_NAME, value.customFileName)
                .apply()
        }

    companion object {
        private const val KEY_TIME_MODE = "time_mode"
        private const val KEY_CITY_ID = "selected_city_id"
        private const val KEY_APP_THEME = "app_theme_palette"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_CLOCK_24H = "clock_24h"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_HIJRI_OFFSET = "hijri_offset_days"
        private const val KEY_APP_FONT = "app_font"
        private const val KEY_SILENCE_ENABLED = "silence_enabled"
        private const val KEY_SILENCE_MINUTES = "silence_minutes"
        private const val KEY_SILENCE_START = "silence_start"
        private const val KEY_SILENCE_ACTIVE = "silence_active"
        private const val KEY_SILENCE_END = "silence_end_millis"
        private const val KEY_SILENCE_PREV_MODE = "silence_prev_mode"
        private const val KEY_SILENCE_APPLIED_MODE = "silence_applied_mode"
        private const val KEY_SOUND_TYPE = "sound_type"
        private const val KEY_IS_CUSTOM_SOUND = "is_custom_sound"
        private const val KEY_CUSTOM_SOUND_URI = "custom_sound_uri"
        private const val KEY_CUSTOM_SOUND_NAME = "custom_sound_name"
    }
}
