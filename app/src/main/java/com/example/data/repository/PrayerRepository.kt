package com.example.data.repository

import android.content.Context
import com.example.data.model.AdjustedPrayerItem
import com.example.data.model.City
import com.example.data.model.PrayerType
import com.example.data.model.RawDayPrayer
import com.example.data.model.TimeMode
import com.example.data.preferences.PrayerPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class MonthSchedule(
    val monthNumber: Int,
    val monthName: String,
    val baseTimezone: String,
    val days: List<RawDayPrayer>
)

class PrayerRepository(private val context: Context) {

    companion object {
        const val NO_TIME = "--:--"
    }

    private val preferences = PrayerPreferences(context)
    private val cachedMonthSchedules = mutableMapOf<Pair<String, Int>, MonthSchedule>()
    private val allCities: List<City> by lazy { loadCities() }

    fun getCities(): List<City> = allCities

    fun getCity(cityId: String): City = allCities.find { it.id == cityId } ?: City.DEFAULT

    fun getSelectedCity(): City = getCity(preferences.selectedCityId)

    private fun loadCities(): List<City> = try {
        val array = JSONArray(readAsset("cities.json"))
        List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            City(
                id = obj.getString("id"),
                name = obj.getString("name"),
                governorate = obj.getString("governorate"),
                latitude = obj.getDouble("lat"),
                longitude = obj.getDouble("lng")
            )
        }
    } catch (e: Exception) {
        e.printStackTrace()
        listOf(City.DEFAULT)
    }

    private fun readAsset(fileName: String): String =
        context.assets.open(fileName).bufferedReader().use { it.readText() }

    fun getSupportedMonths(): List<Pair<Int, String>> = listOf(
        1 to "يناير",
        2 to "فبراير",
        3 to "مارس",
        4 to "أبريل",
        5 to "مايو",
        6 to "يونيو",
        7 to "يوليو",
        8 to "أغسطس",
        9 to "سبتمبر",
        10 to "أكتوبر",
        11 to "نوفمبر",
        12 to "ديسمبر"
    )

    private fun getAssetFileName(monthNumber: Int): String = when (monthNumber) {
        1 -> "prayer_times_luxor_january.json"
        2 -> "prayer_times_luxor_february.json"
        3 -> "prayer_times_luxor_march.json"
        4 -> "prayer_times_luxor_april.json"
        5 -> "prayer_times_luxor_may.json"
        6 -> "prayer_times_luxor_june.json"
        7 -> "prayer_times_luxor_july.json"
        8 -> "prayer_times_luxor_august.json"
        9 -> "prayer_times_luxor_september.json"
        10 -> "prayer_times_luxor_october.json"
        11 -> "prayer_times_luxor_november.json"
        12 -> "prayer_times_luxor_december.json"
        else -> "prayer_times_luxor_december.json"
    }

    private fun getDefaultBaseTimezone(monthNumber: Int): String =
        if (monthNumber in 5..10) "Summer" else "Winter"

    fun getMonthSchedule(
        monthNumber: Int,
        cityId: String = getSelectedCity().id
    ): MonthSchedule {
        val targetMonth = monthNumber.coerceIn(1, 12)
        val cacheKey = cityId to targetMonth
        cachedMonthSchedules[cacheKey]?.let { return it }

        val days = mutableListOf<RawDayPrayer>()
        var monthName = getSupportedMonths().find { it.first == targetMonth }?.second ?: "ديسمبر"
        var baseTimezone = getDefaultBaseTimezone(targetMonth)

        try {
            if (cityId == City.DEFAULT_ID) {
                // Luxor keeps its own monthly files, which also include the sunset time
                val root = JSONObject(readAsset(getAssetFileName(targetMonth)))
                monthName = root.optString("month_name", monthName)
                baseTimezone = root.optString("base_timezone", baseTimezone)
                val daysArray = root.getJSONArray("days")

                for (i in 0 until daysArray.length()) {
                    val obj = daysArray.getJSONObject(i)
                    days.add(
                        RawDayPrayer(
                            day = obj.getInt("day"),
                            fajr = obj.getString("fajr"),
                            sunrise = obj.getString("sunrise"),
                            dhuhr = obj.getString("dhuhr"),
                            asr = obj.getString("asr"),
                            sunset = obj.getString("sunset"),
                            maghrib = obj.getString("maghrib"),
                            isha = obj.getString("isha")
                        )
                    )
                }
            } else {
                // One file per city: months[month][day] = [fajr, sunrise, dhuhr, asr, maghrib, isha]
                val daysArray = JSONObject(readAsset("cities/$cityId.json"))
                    .getJSONArray("months")
                    .getJSONArray(targetMonth - 1)

                for (i in 0 until daysArray.length()) {
                    val times = daysArray.getJSONArray(i)
                    days.add(
                        RawDayPrayer(
                            day = i + 1,
                            fajr = times.getString(0),
                            sunrise = times.getString(1),
                            dhuhr = times.getString(2),
                            asr = times.getString(3),
                            sunset = null,
                            maghrib = times.getString(4),
                            isha = times.getString(5)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val schedule = MonthSchedule(targetMonth, monthName, baseTimezone, days)
        cachedMonthSchedules[cacheKey] = schedule
        return schedule
    }

    fun getAllDays(monthNumber: Int): List<RawDayPrayer> {
        return getMonthSchedule(monthNumber).days
    }

    fun getDayPrayer(monthNumber: Int, dayNumber: Int): RawDayPrayer {
        val days = getAllDays(monthNumber)
        return days.find { it.day == dayNumber }
            ?: days.lastOrNull()
            ?: RawDayPrayer(1, "04:59", "06:23", "11:54", "14:46", "16:56", "17:05", "18:22")
    }

    /**
     * Applies the timezone mode offset without modifying the original raw storage.
     * - AUTO mode: offset = 0 (each month uses its official Summer/Winter timetable)
     * - If base data is Summer:
     *   - Summer mode: offset = 0
     *   - Winter mode: offset = -60 min
     * - If base data is Winter:
     *   - Winter mode: offset = 0
     *   - Summer mode: offset = +60 min
     */
    fun computeAdjustedTime(rawTime: String, timeMode: TimeMode, baseTimezone: String = "Summer"): AdjustedTimeResult {
        // Some timetables have days with no times at all; they are shown as blank
        if (rawTime.isBlank()) return AdjustedTimeResult(0, 0, NO_TIME, NO_TIME)

        val parts = rawTime.trim().split(":")
        val rawHour = parts[0].toIntOrNull() ?: 0
        val rawMinute = parts[1].toIntOrNull() ?: 0

        val effectiveOffset = when (timeMode) {
            TimeMode.AUTO -> 0
            TimeMode.WINTER -> if (baseTimezone.equals("Summer", ignoreCase = true)) -60 else 0
            TimeMode.SUMMER -> if (baseTimezone.equals("Winter", ignoreCase = true)) 60 else 0
        }

        var totalMinutes = rawHour * 60 + rawMinute + effectiveOffset
        while (totalMinutes < 0) totalMinutes += 24 * 60
        totalMinutes %= (24 * 60)

        val adjustedHour = totalMinutes / 60
        val adjustedMinute = totalMinutes % 60

        val adjustedTime24 = String.format(Locale.US, "%02d:%02d", adjustedHour, adjustedMinute)

        // 12-hour formatted with Arabic period (ص / م)
        val period = if (adjustedHour < 12) "ص" else "م"
        val hour12 = when {
            adjustedHour == 0 -> 12
            adjustedHour > 12 -> adjustedHour - 12
            else -> adjustedHour
        }
        val formatted12h = String.format(Locale.US, "%02d:%02d %s", hour12, adjustedMinute, period)

        return AdjustedTimeResult(
            hour24 = adjustedHour,
            minute = adjustedMinute,
            time24 = adjustedTime24,
            formatted12h = formatted12h
        )
    }

    fun getAdjustedDayPrayers(
        monthNumber: Int,
        dayNumber: Int,
        timeMode: TimeMode
    ): List<AdjustedPrayerItem> {
        val schedule = getMonthSchedule(monthNumber)
        val raw = getDayPrayer(monthNumber, dayNumber)
        return PrayerType.entries.mapNotNull { type ->
            val rawTime = raw.getTimeFor(type)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val adjusted = computeAdjustedTime(rawTime, timeMode, schedule.baseTimezone)
            AdjustedPrayerItem(
                type = type,
                rawTime = rawTime,
                adjustedTime = adjusted.time24,
                hour24 = adjusted.hour24,
                minute = adjusted.minute,
                formatted12h = adjusted.formatted12h
            )
        }
    }
}

data class AdjustedTimeResult(
    val hour24: Int,
    val minute: Int,
    val time24: String,
    val formatted12h: String
)
