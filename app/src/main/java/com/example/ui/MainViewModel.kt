package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdjustedPrayerItem
import com.example.data.model.AppFont
import com.example.data.model.AppThemePalette
import com.example.data.model.SilenceSettings
import com.example.data.model.ThemeMode
import com.example.data.model.City
import com.example.data.model.IqamaState
import com.example.data.model.PrayerAlarmConfig
import com.example.data.model.PrayerType
import com.example.data.model.RawDayPrayer
import com.example.data.model.SoundConfig
import com.example.data.model.TimeMode
import com.example.data.preferences.PrayerPreferences
import com.example.data.repository.PrayerRepository
import com.example.service.PrayerAlarmScheduler
import com.example.util.AudioPlayerHelper
import com.example.util.PrayerDateUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

data class MainUiState(
    val selectedCity: City = City.DEFAULT,
    val cities: List<City> = emptyList(),
    val selectedMonth: Int = 12,
    val selectedDay: Int = 1,
    val selectedMonthBaseTimezone: String = "Winter",
    val supportedMonths: List<Pair<Int, String>> = emptyList(),
    val timeMode: TimeMode = TimeMode.AUTO,
    val appPalette: AppThemePalette = AppThemePalette.EMERALD,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val use24HourClock: Boolean = false,
    val fontScale: Float = 1.0f,
    val hijriOffsetDays: Int = 0,
    val appFont: AppFont = AppFont.SYSTEM,
    val silence: SilenceSettings = SilenceSettings(),
    val ramadan: com.example.util.RamadanInfo? = null,
    val dayPrayers: List<AdjustedPrayerItem> = emptyList(),
    val nextPrayer: AdjustedPrayerItem? = null,
    val iqamaState: IqamaState? = null,
    val remainingSeconds: Long = 0L,
    val remainingTimeFormatted: String = "00:00:00",
    val dayOfWeekArabic: String = "",
    val gregorianDateArabic: String = "",
    val hijriDateArabic: String = "",
    val allMonthDays: List<RawDayPrayer> = emptyList(),
    val alarmConfigs: Map<PrayerType, PrayerAlarmConfig> = emptyMap(),
    val soundConfig: SoundConfig = SoundConfig(),
    val isTestingSound: Boolean = false,
    val isTodayView: Boolean = true
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PrayerRepository(application)
    private val preferences = PrayerPreferences(application)
    private val scheduler = PrayerAlarmScheduler(application)

    // Must be declared before init{}: the first countdown update runs inside it
    private var lastDateKey = ""

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        val now = Calendar.getInstance()
        val currentMonth = (now.get(Calendar.MONTH) + 1).coerceIn(1, 12)
        val schedule = repository.getMonthSchedule(currentMonth)
        val allDays = schedule.days
        val maxDays = allDays.size.coerceAtLeast(1)
        val currentDay = now.get(Calendar.DAY_OF_MONTH).coerceIn(1, maxDays)

        val initialTimeMode = preferences.timeMode
        val initialPalette = preferences.appTheme

        val initialAlarmConfigs = PrayerType.obligatoryPrayers.associateWith {
            preferences.getAlarmConfig(it)
        }
        val initialSound = preferences.soundConfig

        _uiState.update {
            it.copy(
                selectedCity = repository.getSelectedCity(),
                cities = repository.getCities(),
                selectedMonth = currentMonth,
                selectedDay = currentDay,
                selectedMonthBaseTimezone = schedule.baseTimezone,
                supportedMonths = repository.getSupportedMonths(),
                timeMode = initialTimeMode,
                appPalette = initialPalette,
                themeMode = preferences.themeMode,
                use24HourClock = preferences.use24HourClock,
                fontScale = preferences.fontScale,
                hijriOffsetDays = preferences.hijriOffsetDays,
                appFont = preferences.appFont,
                silence = preferences.silenceSettings,
                ramadan = com.example.util.HijriUtils.ramadanInfo(now, preferences.hijriOffsetDays),
                allMonthDays = allDays,
                alarmConfigs = initialAlarmConfigs,
                soundConfig = initialSound,
                dayOfWeekArabic = PrayerDateUtils.getDayOfWeekArabic(now),
                gregorianDateArabic = PrayerDateUtils.getGregorianDateArabic(now),
                hijriDateArabic = PrayerDateUtils.getHijriDateArabic(now, preferences.hijriOffsetDays)
            )
        }

        refreshPrayerTimes()
        scheduler.scheduleAllPrayers()
        startCountdownTicker()
    }

    private fun startCountdownTicker() {
        viewModelScope.launch {
            while (isActive) {
                updateCountdown()
                delay(1000L)
            }
        }
    }

    /** Dates and the Ramadan counter change at midnight, so refresh them when the day changes. */
    private fun refreshDatesIfDayChanged(now: Calendar) {
        val key = "${now.get(Calendar.YEAR)}-${now.get(Calendar.DAY_OF_YEAR)}"
        if (key == lastDateKey) return
        val first = lastDateKey.isEmpty()
        lastDateKey = key
        if (first) return // the initial values were just set in init
        _uiState.update {
            it.copy(
                dayOfWeekArabic = PrayerDateUtils.getDayOfWeekArabic(now),
                gregorianDateArabic = PrayerDateUtils.getGregorianDateArabic(now),
                hijriDateArabic = PrayerDateUtils.getHijriDateArabic(now, preferences.hijriOffsetDays),
                ramadan = com.example.util.HijriUtils.ramadanInfo(now, preferences.hijriOffsetDays)
            )
        }
    }

    private fun updateCountdown() {
        val now = Calendar.getInstance()
        refreshDatesIfDayChanged(now)
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        val currentMinute = now.get(Calendar.MINUTE)
        val currentSecond = now.get(Calendar.SECOND)

        val currentCalMonth = (now.get(Calendar.MONTH) + 1).coerceIn(1, 12)
        val todayMaxDays = repository.getAllDays(currentCalMonth).size.coerceAtLeast(1)
        val currentCalDay = now.get(Calendar.DAY_OF_MONTH).coerceIn(1, todayMaxDays)

        val state = _uiState.value
        val todayAdjusted = repository.getAdjustedDayPrayers(currentCalMonth, currentCalDay, state.timeMode)

        // Find next obligatory prayer (Fajr, Dhuhr, Asr, Maghrib, Isha)
        val nextPair = PrayerDateUtils.findNextPrayer(
            todayAdjusted,
            currentHour,
            currentMinute,
            currentSecond
        )

        // Find active Iqama if right now is within the prayer's iqama window
        val activeIqama = PrayerDateUtils.findActiveIqama(
            todayAdjusted,
            currentHour,
            currentMinute,
            currentSecond
        )

        val nextPrayerItem: AdjustedPrayerItem?
        val remainingSecs: Long

        if (nextPair != null) {
            nextPrayerItem = nextPair.first
            remainingSecs = nextPair.second
        } else if (todayAdjusted.isEmpty()) {
            // The timetable has no times for today, so there is nothing to count down to
            remainingSecs = 0L
            nextPrayerItem = null
        } else {
            // After Isha: next prayer is tomorrow's Fajr (Calendar handles month/year rollover automatically)
            val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrowMonth = (tomorrowCal.get(Calendar.MONTH) + 1).coerceIn(1, 12)
            val tomorrowMaxDays = repository.getAllDays(tomorrowMonth).size.coerceAtLeast(1)
            val tomorrowDay = tomorrowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, tomorrowMaxDays)

            val tomorrowAdjusted = repository.getAdjustedDayPrayers(tomorrowMonth, tomorrowDay, state.timeMode)
            val tomorrowFajr = tomorrowAdjusted.find { it.type == PrayerType.FAJR }

            if (tomorrowFajr != null) {
                val currentTotalSec = currentHour * 3600L + currentMinute * 60L + currentSecond
                val tomorrowFajrTotalSec = (24 * 3600L) + (tomorrowFajr.hour24 * 3600L + tomorrowFajr.minute * 60L)
                remainingSecs = (tomorrowFajrTotalSec - currentTotalSec).coerceAtLeast(0L)
                nextPrayerItem = tomorrowFajr
            } else {
                remainingSecs = 0L
                nextPrayerItem = null
            }
        }

        // Highlight next prayer in current day prayers
        val isViewingToday = (state.selectedMonth == currentCalMonth && state.selectedDay == currentCalDay)
        val updatedPrayers = state.dayPrayers.map { item ->
            val isNext = (isViewingToday && nextPrayerItem?.type == item.type)
            val currentTotalSec = currentHour * 3600L + currentMinute * 60L + currentSecond
            val itemTotalSec = item.hour24 * 3600L + item.minute * 60L
            val isPassed = (state.selectedMonth < currentCalMonth) ||
                    (state.selectedMonth == currentCalMonth && state.selectedDay < currentCalDay) ||
                    (isViewingToday && itemTotalSec <= currentTotalSec)
            item.copy(isNext = isNext, isPassed = isPassed)
        }

        _uiState.update {
            it.copy(
                nextPrayer = nextPrayerItem,
                iqamaState = activeIqama,
                remainingSeconds = remainingSecs,
                remainingTimeFormatted = PrayerDateUtils.formatSecondsToCountdown(remainingSecs),
                dayPrayers = updatedPrayers,
                isTestingSound = AudioPlayerHelper.isPlaying()
            )
        }
    }

    fun selectMonth(month: Int) {
        val targetMonth = month.coerceIn(1, 12)
        val schedule = repository.getMonthSchedule(targetMonth)
        val allDays = schedule.days
        val maxDays = allDays.size.coerceAtLeast(1)
        val newDay = _uiState.value.selectedDay.coerceIn(1, maxDays)

        val now = Calendar.getInstance()
        val currentCalMonth = now.get(Calendar.MONTH) + 1
        val currentCalDay = now.get(Calendar.DAY_OF_MONTH)

        _uiState.update {
            it.copy(
                selectedMonth = targetMonth,
                selectedDay = newDay,
                selectedMonthBaseTimezone = schedule.baseTimezone,
                allMonthDays = allDays,
                isTodayView = (targetMonth == currentCalMonth && newDay == currentCalDay)
            )
        }
        refreshPrayerTimes()
    }

    fun selectDay(day: Int) {
        val maxDays = _uiState.value.allMonthDays.size.coerceAtLeast(1)
        val bounded = day.coerceIn(1, maxDays)
        val now = Calendar.getInstance()
        val currentCalMonth = now.get(Calendar.MONTH) + 1
        val currentCalDay = now.get(Calendar.DAY_OF_MONTH)

        _uiState.update {
            it.copy(
                selectedDay = bounded,
                isTodayView = (_uiState.value.selectedMonth == currentCalMonth && bounded == currentCalDay)
            )
        }
        refreshPrayerTimes()
    }

    fun selectCity(cityId: String) {
        val city = repository.getCity(cityId)
        if (city.id == _uiState.value.selectedCity.id) return

        preferences.selectedCityId = city.id
        // Times differ between cities, so previously handled alarms no longer apply
        com.example.service.PrayerAlarmDedup.clearAll(getApplication())
        _uiState.update { it.copy(selectedCity = city) }
        selectMonth(_uiState.value.selectedMonth) // reloads the days and refreshes widgets
        scheduler.scheduleAllPrayers()
        com.example.telemetry.UsageReporter.report(getApplication())
    }

    fun setTimeMode(mode: TimeMode) {
        preferences.timeMode = mode
        _uiState.update { it.copy(timeMode = mode) }
        com.example.service.PrayerAlarmDedup.clearAll(getApplication())
        refreshPrayerTimes()
        scheduler.scheduleAllPrayers()
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setUse24HourClock(use24: Boolean) {
        preferences.use24HourClock = use24
        _uiState.update { it.copy(use24HourClock = use24) }
        com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(getApplication())
    }

    fun setHijriOffsetDays(days: Int) {
        preferences.hijriOffsetDays = days
        val now = Calendar.getInstance()
        _uiState.update {
            it.copy(
                hijriOffsetDays = preferences.hijriOffsetDays,
                hijriDateArabic = PrayerDateUtils.getHijriDateArabic(now, preferences.hijriOffsetDays),
                ramadan = com.example.util.HijriUtils.ramadanInfo(now, preferences.hijriOffsetDays)
            )
        }
        com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(getApplication())
    }

    fun setFontScale(scale: Float) {
        preferences.fontScale = scale
        _uiState.update { it.copy(fontScale = scale) }
    }

    fun setAppFont(font: AppFont) {
        preferences.appFont = font
        _uiState.update { it.copy(appFont = font) }
    }

    fun setSilenceSettings(settings: SilenceSettings) {
        preferences.silenceSettings = settings
        _uiState.update { it.copy(silence = settings) }
        // Turning it off also gives the ringer back at once
        if (!settings.enabled) com.example.service.PrayerSilence.cancelAll(getApplication())
    }

    fun setAppPalette(palette: AppThemePalette) {
        preferences.appTheme = palette
        _uiState.update { it.copy(appPalette = palette) }
    }

    fun updateAlarmConfig(prayer: PrayerType, enabled: Boolean, offsetMinutes: Int) {
        preferences.setAlarmConfig(prayer, enabled, offsetMinutes)
        com.example.service.PrayerAlarmDedup.clearForPrayer(getApplication(), prayer)
        val updatedMap = _uiState.value.alarmConfigs.toMutableMap().apply {
            put(prayer, PrayerAlarmConfig(prayer, enabled, offsetMinutes))
        }
        _uiState.update { it.copy(alarmConfigs = updatedMap) }
        refreshPrayerTimes()
        scheduler.scheduleAllPrayers()
    }

    fun setSoundType(soundType: String) {
        val newConfig = SoundConfig(soundType = soundType, isCustom = false, customUriString = null, customFileName = null)
        preferences.soundConfig = newConfig
        _uiState.update { it.copy(soundConfig = newConfig) }
    }

    fun setCustomSound(uriString: String, fileName: String?) {
        val newConfig = SoundConfig(
            soundType = SoundConfig.SOUND_TYPE_CUSTOM,
            isCustom = true,
            customUriString = uriString,
            customFileName = fileName
        )
        preferences.soundConfig = newConfig
        _uiState.update { it.copy(soundConfig = newConfig) }
    }

    fun setDefaultSound() {
        setSoundType(SoundConfig.SOUND_TYPE_TAKBEER)
    }

    fun startSoundTest() {
        _uiState.update { it.copy(isTestingSound = true) }
        AudioPlayerHelper.playSound(getApplication(), _uiState.value.soundConfig) {
            _uiState.update { it.copy(isTestingSound = false) }
        }
    }

    fun stopSoundTest() {
        AudioPlayerHelper.stopSound()
        _uiState.update { it.copy(isTestingSound = false) }
    }

    private fun refreshPrayerTimes() {
        val state = _uiState.value
        val rawAdjusted = repository.getAdjustedDayPrayers(state.selectedMonth, state.selectedDay, state.timeMode)

        val mergedPrayers = rawAdjusted.map { item ->
            val alarm = state.alarmConfigs[item.type]
            item.copy(
                alarmEnabled = alarm?.enabled ?: false,
                alarmOffsetMinutes = alarm?.offsetMinutes ?: 0
            )
        }

        _uiState.update { it.copy(dayPrayers = mergedPrayers) }
        updateCountdown()
        com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(getApplication())
    }

    fun updateWidgets() {
        com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(getApplication())
    }

    override fun onCleared() {
        super.onCleared()
        AudioPlayerHelper.stopSound()
    }
}
