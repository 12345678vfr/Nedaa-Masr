package com.example.util

import android.os.Build
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.temporal.ChronoField
import java.util.Calendar

/** What to show about the time left until Ramadan. */
data class RamadanInfo(
    /** Main line, e.g. "متبقي على رمضان: 61 يومًا". */
    val headline: String,
    /** The same distance in months and days, e.g. "أي ما يعادل: شهران ويوم". Null when under a month. */
    val monthsLine: String?,
    /** When Ramadan begins, e.g. "يبدأ رمضان يوم الإثنين 8 فبراير 2027 م". */
    val startDate: String? = null,
    val inRamadan: Boolean
)

data class HijriDate(val year: Int, val month: Int, val day: Int)

object HijriUtils {

    val monthNames = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    private const val RAMADAN = 9

    /** The same day moved by [days] (the user's correction of the Hijri date). */
    private fun shifted(calendar: Calendar, days: Int): Calendar =
        if (days == 0) calendar else (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, days) }

    fun hijriOf(calendar: Calendar, offsetDays: Int = 0): HijriDate? = try {
        val day = shifted(calendar, offsetDays)
        hijriAt(day)
    } catch (e: Exception) {
        null
    }

    private fun hijriAt(calendar: Calendar): HijriDate? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val date = HijrahChronology.INSTANCE.date(
                LocalDate.of(
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH) + 1,
                    calendar.get(Calendar.DAY_OF_MONTH)
                )
            )
            HijriDate(
                date.get(ChronoField.YEAR),
                date.get(ChronoField.MONTH_OF_YEAR),
                date.get(ChronoField.DAY_OF_MONTH)
            )
        } else {
            val islamic = android.icu.util.IslamicCalendar()
            islamic.timeInMillis = calendar.timeInMillis
            HijriDate(
                islamic.get(android.icu.util.Calendar.YEAR),
                islamic.get(android.icu.util.Calendar.MONTH) + 1,
                islamic.get(android.icu.util.Calendar.DAY_OF_MONTH)
            )
        }
    } catch (e: Exception) {
        null
    }

    /** The Gregorian day (at midnight) of a Hijri date, or null when it cannot be worked out. */
    fun gregorianOf(year: Int, month: Int, day: Int): Calendar? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val date = LocalDate.from(HijrahChronology.INSTANCE.date(year, month, day))
            Calendar.getInstance().apply {
                clear()
                set(date.year, date.monthValue - 1, date.dayOfMonth, 0, 0, 0)
            }
        } else {
            val islamic = android.icu.util.IslamicCalendar()
            islamic.clear()
            islamic.set(android.icu.util.Calendar.YEAR, year)
            islamic.set(android.icu.util.Calendar.MONTH, month - 1)
            islamic.set(android.icu.util.Calendar.DAY_OF_MONTH, day)
            val converted = Calendar.getInstance().apply { timeInMillis = islamic.timeInMillis }
            Calendar.getInstance().apply {
                clear()
                set(
                    converted.get(Calendar.YEAR),
                    converted.get(Calendar.MONTH),
                    converted.get(Calendar.DAY_OF_MONTH),
                    0, 0, 0
                )
            }
        }
    } catch (e: Exception) {
        null
    }

    fun format(date: HijriDate): String = "${date.day} ${monthNames[date.month - 1]} ${date.year} هـ"

    fun ramadanInfo(today: Calendar = Calendar.getInstance(), offsetDays: Int = 0): RamadanInfo? {
        val moved = shifted(today, offsetDays)
        val hijri = hijriAt(moved) ?: return null
        if (hijri.month == RAMADAN) {
            return RamadanInfo("نحن في رمضان — اليوم ${hijri.day} من الشهر الكريم", null, inRamadan = true)
        }
        val targetYear = if (hijri.month < RAMADAN) hijri.year else hijri.year + 1
        val target = gregorianOf(targetYear, RAMADAN, 1) ?: return null
        val start = midnight(moved)
        val days = daysBetween(start, target)
        if (days <= 0) return null
        return RamadanInfo(
            headline = "متبقي على رمضان: " + countText(days, "يوم واحد", "يومان", "أيام", "يومًا"),
            monthsLine = monthsAndDays(start, target),
            startDate = startDateText(target, offsetDays),
            inRamadan = false
        )
    }

    private fun startDateText(target: Calendar, offsetDays: Int): String {
        // With the user's correction the month arrives that many days earlier (or later)
        val real = shifted(target, -offsetDays)
        return "يبدأ رمضان يوم " + PrayerDateUtils.getDayOfWeekArabic(real) + " " + PrayerDateUtils.getGregorianDateArabic(real)
    }

    private fun monthsAndDays(start: Calendar, target: Calendar): String? {
        var months = 0
        while (true) {
            val next = (start.clone() as Calendar).apply { add(Calendar.MONTH, months + 1) }
            if (next.after(target)) break
            months++
        }
        if (months == 0) return null
        val rest = (start.clone() as Calendar).apply { add(Calendar.MONTH, months) }
        val days = daysBetween(rest, target).coerceAtLeast(0)
        val parts = mutableListOf(countText(months, "شهر", "شهران", "أشهر", "شهرًا"))
        if (days > 0) parts += countText(days, "يوم", "يومان", "أيام", "يومًا")
        return "أي ما يعادل: " + parts.joinToString(" و")
    }

    /** Arabic number-noun agreement: one, two, 3-10 plural, 11+ singular accusative. */
    fun countText(n: Int, one: String, two: String, few: String, many: String): String = when {
        n == 1 -> one
        n == 2 -> two
        n in 3..10 -> "$n $few"
        else -> "$n $many"
    }

    private fun midnight(c: Calendar): Calendar = Calendar.getInstance().apply {
        clear()
        set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
    }

    private fun daysBetween(from: Calendar, to: Calendar): Int {
        // Rounded, so a daylight saving change inside the range cannot shift the answer by a day
        val diff = to.timeInMillis - from.timeInMillis
        return Math.round(diff / 86_400_000.0).toInt()
    }
}
