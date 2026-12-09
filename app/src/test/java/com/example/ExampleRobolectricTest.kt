package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AdjustedPrayerItem
import com.example.data.model.PrayerType
import com.example.data.model.TimeMode
import com.example.data.repository.PrayerRepository
import com.example.util.PrayerDateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("نداء", appName)
    }

    @Test
    fun `load all twelve months prayer times for luxor with valid data and seasons`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PrayerRepository(context)

        val expectedMeta = listOf(
            Triple(1, "Winter", 31),
            Triple(2, "Winter", 29),
            Triple(3, "Winter", 31),
            Triple(4, "Winter", 30),
            Triple(5, "Summer", 31),
            Triple(6, "Summer", 30),
            Triple(7, "Summer", 31),
            Triple(8, "Summer", 31),
            Triple(9, "Summer", 30),
            Triple(10, "Summer", 31),
            Triple(11, "Winter", 30),
            Triple(12, "Winter", 31)
        )

        assertEquals(12, repository.getSupportedMonths().size)

        fun toMinutes(hhmm: String): Int {
            val parts = hhmm.split(":")
            return parts[0].toInt() * 60 + parts[1].toInt()
        }

        for ((monthNum, expectedTz, expectedDays) in expectedMeta) {
            val schedule = repository.getMonthSchedule(monthNum)
            assertEquals("Month $monthNum timezone", expectedTz, schedule.baseTimezone)
            assertEquals("Month $monthNum day count", expectedDays, schedule.days.size)

            for ((index, day) in schedule.days.withIndex()) {
                assertEquals(index + 1, day.day)
                val times = listOf(
                    toMinutes(day.fajr),
                    toMinutes(day.sunrise),
                    toMinutes(day.dhuhr),
                    toMinutes(day.asr),
                    toMinutes(day.sunset!!),
                    toMinutes(day.maghrib),
                    toMinutes(day.isha)
                )
                for (i in 0 until times.size - 1) {
                    assertEquals(
                        "Month $monthNum day ${day.day} time order failed at index $i",
                        true,
                        times[i] < times[i + 1]
                    )
                }
            }
        }

        // Spot check January 1 (Winter)
        val jan1 = repository.getDayPrayer(1, 1)
        assertEquals("05:13", jan1.fajr)
        assertEquals("17:15", jan1.maghrib)

        // Spot check May 1 (Summer)
        val may1 = repository.getDayPrayer(5, 1)
        assertEquals("04:43", may1.fajr)
        assertEquals("19:25", may1.maghrib)
        assertEquals("20:43", may1.isha)

        // Spot check November 1 (Winter)
        val nov1 = repository.getDayPrayer(11, 1)
        assertEquals("04:41", nov1.fajr)
        assertEquals("06:03", nov1.sunrise)
        assertEquals("11:46", nov1.dhuhr)
        assertEquals("14:52", nov1.asr)
        assertEquals("17:06", nov1.sunset)
        assertEquals("17:15", nov1.maghrib)
        assertEquals("18:30", nov1.isha)

        // Spot check December 1 & 31 (Winter)
        val dec1 = repository.getDayPrayer(12, 1)
        assertEquals("04:59", dec1.fajr)
        assertEquals("17:05", dec1.maghrib)
        assertEquals("18:22", dec1.isha)
        val dec31 = repository.getDayPrayer(12, 31)
        assertEquals("05:13", dec31.fajr)
        assertEquals("17:15", dec31.maghrib)

        // Verify AUTO mode preserves official month times while manual overrides shift by ±60 min
        val autoMay = repository.getAdjustedDayPrayers(5, 1, TimeMode.AUTO)
        assertEquals("04:43", autoMay.first { it.type == PrayerType.FAJR }.adjustedTime)
        val winterMay = repository.getAdjustedDayPrayers(5, 1, TimeMode.WINTER)
        assertEquals("03:43", winterMay.first { it.type == PrayerType.FAJR }.adjustedTime)
        val summerDec = repository.getAdjustedDayPrayers(12, 1, TimeMode.SUMMER)
        assertEquals("05:59", summerDec.first { it.type == PrayerType.FAJR }.adjustedTime)
    }

    @Test
    fun `every city has a full year of ordered prayer times`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PrayerRepository(context)
        val cities = repository.getCities()

        assertEquals(78, cities.size)
        assertEquals(78, cities.map { it.id }.toSet().size)

        for (city in cities) {
            for (month in 1..12) {
                val days = repository.getMonthSchedule(month, city.id).days
                val shortestMonth = java.time.Month.of(month).length(false)
                assertEquals("${city.id} month $month", true, days.size >= shortestMonth)
                for (day in days) {
                    val times = listOf(day.fajr, day.sunrise, day.dhuhr, day.asr, day.maghrib, day.isha)
                    if (times.all { it.isEmpty() }) {
                        // The only two days the source spreadsheet leaves empty
                        assertEquals("fifteenth_of_may", city.id)
                        assertEquals(true, (month to day.day) in listOf(3 to 20, 5 to 26))
                        continue
                    }
                    assertEquals("${city.id} $month/${day.day}", times.sorted(), times)
                }
            }
        }
    }

    @Test
    fun `selecting a city changes the times and hides the missing sunset`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = com.example.data.preferences.PrayerPreferences(context)
        val repository = PrayerRepository(context)

        preferences.selectedCityId = "cairo"
        val cairo = repository.getAdjustedDayPrayers(1, 1, TimeMode.AUTO)
        assertEquals("05:18", cairo.first { it.type == PrayerType.FAJR }.adjustedTime)
        assertEquals("17:06", cairo.first { it.type == PrayerType.MAGHRIB }.adjustedTime)
        assertEquals(false, cairo.any { it.type == PrayerType.SUNSET })

        preferences.selectedCityId = "luxor"
        val luxor = repository.getAdjustedDayPrayers(1, 1, TimeMode.AUTO)
        assertEquals("05:13", luxor.first { it.type == PrayerType.FAJR }.adjustedTime)
        assertEquals(true, luxor.any { it.type == PrayerType.SUNSET })
    }

    @Test
    fun `city search ignores hamza differences and qibla follows the city`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = PrayerRepository(context)

        assertEquals(true, repository.getCity("alexandria").matches("الاسكندريه"))
        assertEquals(136, repository.getCity("cairo").qiblaDegrees)
        assertEquals(111, repository.getCity("aswan").qiblaDegrees)
    }

    @Test
    fun `usage payload matches the dashboard fields`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reporter = com.example.telemetry.UsageReporter

        val payload = reporter.buildPayload(context)
        assertEquals(true, Regex("[a-f0-9]{64}").matches(payload.getString("device_id")))
        assertEquals("luxor", payload.getString("city_id"))
        assertNotNull(payload.getString("app_version"))
        assertEquals(true, payload.toString().toByteArray().size < 4096)
    }

    @Test
    fun `announcements parse and unsafe links are dropped`() {
        val repo = com.example.telemetry.AnnouncementRepository
        assertEquals(null, repo.parse("""{"ok":true,"announcement":null}"""))
        assertEquals(null, repo.parse("not json"))
        val text = repo.parse("""{"ok":true,"announcement":{"id":3,"kind":"text","title":"t","body":"b","image_url":null,"link":"https://example.com"}}""")
        assertEquals(3, text?.id)
        assertEquals("https://example.com", text?.link)
        val unsafe = repo.parse("""{"ok":true,"announcement":{"id":4,"kind":"text","title":"","body":"b","image_url":null,"link":"javascript:x"}}""")
        assertEquals(null, unsafe?.link)
        val banner = repo.parse("""{"ok":true,"announcement":{"id":5,"kind":"banner","title":"","body":"","image_url":"https://h/u/a.png","link":null}}""")
        assertEquals(true, banner?.isBanner)
        assertEquals(null, repo.parse("""{"ok":true,"announcement":{"id":6,"kind":"banner","title":"","body":"","image_url":"http://h/a.png","link":null}}"""))
    }

    @Test
    fun `forced update is parsed only with a valid link and version`() {
        val repo = com.example.telemetry.AnnouncementRepository
        assertEquals(null, repo.parseUpdate("""{"ok":true,"announcement":null,"update":null}"""))
        val update = repo.parseUpdate("""{"ok":true,"update":{"required":true,"min_version_code":118,"message":"m","url":"https://e.com/a.apk"}}""")
        assertEquals(118, update?.minVersionCode)
        assertEquals("m", update?.message)
        assertEquals(null, repo.parseUpdate("""{"ok":true,"update":{"required":true,"min_version_code":118,"message":"m","url":"javascript:x"}}"""))
        assertEquals(null, repo.parseUpdate("""{"ok":true,"update":{"required":true,"min_version_code":0,"message":"m","url":"https://e.com"}}"""))
        assertEquals(
            com.example.telemetry.AnnouncementRepository.DEFAULT_UPDATE_MESSAGE,
            repo.parseUpdate("""{"ok":true,"update":{"required":true,"min_version_code":5,"message":"","url":"https://e.com"}}""")?.message
        )
    }

    @Test
    fun `theme mode defaults to system and is remembered`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = com.example.data.preferences.PrayerPreferences(context)
        assertEquals(com.example.data.model.ThemeMode.SYSTEM, preferences.themeMode)
        preferences.themeMode = com.example.data.model.ThemeMode.LIGHT
        assertEquals(com.example.data.model.ThemeMode.LIGHT, com.example.data.preferences.PrayerPreferences(context).themeMode)
        assertEquals(com.example.data.model.ThemeMode.SYSTEM, com.example.data.model.ThemeMode.fromId("nonsense"))
    }

    @Test
    fun `next prayer never selects sunrise or sunset`() {
        val prayers = listOf(
            AdjustedPrayerItem(PrayerType.FAJR, "04:41", "04:41", 4, 41, "04:41 ص"),
            AdjustedPrayerItem(PrayerType.SUNRISE, "06:03", "06:03", 6, 3, "06:03 ص"),
            AdjustedPrayerItem(PrayerType.DHUHR, "11:46", "11:46", 11, 46, "11:46 ص"),
            AdjustedPrayerItem(PrayerType.ASR, "14:52", "14:52", 14, 52, "02:52 م"),
            AdjustedPrayerItem(PrayerType.SUNSET, "17:06", "17:06", 17, 6, "05:06 م"),
            AdjustedPrayerItem(PrayerType.MAGHRIB, "17:15", "17:15", 17, 15, "05:15 م"),
            AdjustedPrayerItem(PrayerType.ISHA, "18:30", "18:30", 18, 30, "06:30 م")
        )

        // At 5:30 AM (before sunrise 6:03, after Fajr 4:41), next prayer should be DHUHR, NOT sunrise!
        val nextAt530 = PrayerDateUtils.findNextPrayer(prayers, 5, 30, 0)
        assertNotNull(nextAt530)
        assertEquals(PrayerType.DHUHR, nextAt530!!.first.type)

        // At 16:00 (before sunset 17:06, after Asr 14:52), next prayer should be MAGHRIB, NOT sunset!
        val nextAt16 = PrayerDateUtils.findNextPrayer(prayers, 16, 0, 0)
        assertNotNull(nextAt16)
        assertEquals(PrayerType.MAGHRIB, nextAt16!!.first.type)
    }

    @Test
    fun `iqama durations match user specifications`() {
        assertEquals(15, PrayerType.FAJR.iqamaMinutes)
        assertEquals(15, PrayerType.DHUHR.iqamaMinutes)
        assertEquals(15, PrayerType.ASR.iqamaMinutes)
        assertEquals(5, PrayerType.MAGHRIB.iqamaMinutes)
        assertEquals(15, PrayerType.ISHA.iqamaMinutes)
    }

    @Test
    fun `widget provider update executes without error and RemoteViews inflates successfully`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.widget.PrayerAppWidgetProvider.updateAllWidgets(context)

        // Also test direct updateAppWidget call
        val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
        com.example.widget.PrayerAppWidgetProvider.updateAppWidget(context, appWidgetManager, 101)

        // Verify RemoteViews can actually be inflated into a real View hierarchy without RemoteViews action exceptions
        val views = android.widget.RemoteViews(context.packageName, com.example.R.layout.widget_prayer_next)
        views.setTextViewText(com.example.R.id.widget_prayer_name, "صلاة المغرب")
        views.setViewVisibility(com.example.R.id.widget_iqama_container, android.view.View.VISIBLE)
        views.setViewVisibility(com.example.R.id.widget_iqama_active_container, android.view.View.GONE)
        val inflatedView = views.apply(context, null)
        assertNotNull(inflatedView)
    }

    @Test
    fun `exact alarm clock schedules prayer at exact zero second and does not reschedule same day after firing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.data.preferences.PrayerPreferences(context)
        prefs.timeMode = TimeMode.AUTO
        prefs.setAlarmConfig(PrayerType.MAGHRIB, true, 0)

        com.example.service.PrayerAlarmDedup.clearAll(context)

        val scheduler = com.example.service.PrayerAlarmScheduler(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAlarmManager = org.robolectric.Shadows.shadowOf(alarmManager)

        scheduler.scheduleAllPrayers()

        val scheduledAlarms = shadowAlarmManager.scheduledAlarms
        val maghribAlarm = scheduledAlarms.find { scheduled ->
            val pendingIntent = scheduled.operation
            val shadowPi = org.robolectric.Shadows.shadowOf(pendingIntent)
            shadowPi.savedIntent?.getStringExtra(com.example.service.PrayerAlarmScheduler.EXTRA_PRAYER_ID) == PrayerType.MAGHRIB.id
        }
        val nonNullMaghrib = requireNotNull(maghribAlarm) { "Maghrib alarm should be scheduled" }

        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = nonNullMaghrib.triggerAtMs
        }
        assertEquals(0, cal.get(java.util.Calendar.SECOND))
        assertEquals(0, cal.get(java.util.Calendar.MILLISECOND))

        val savedIntent = org.robolectric.Shadows.shadowOf(nonNullMaghrib.operation).savedIntent!!
        assertEquals(0, savedIntent.getIntExtra(com.example.service.PrayerAlarmScheduler.EXTRA_OFFSET_MINUTES, -1))
        val dayKey = savedIntent.getStringExtra(com.example.service.PrayerAlarmScheduler.EXTRA_PRAYER_DAY_KEY)!!

        // Simulate receiving the alarm (even if fired slightly early), verify dedup & tomorrow rescheduling
        val firstAllowed = com.example.service.PrayerAlarmDedup.shouldProcessTrigger(
            context, PrayerType.MAGHRIB.id, dayKey, 0, nonNullMaghrib.triggerAtMs, nonNullMaghrib.triggerAtMs - 120_000L
        )
        assertEquals(true, firstAllowed)
        com.example.service.PrayerAlarmDedup.markTriggered(
            context, PrayerType.MAGHRIB.id, dayKey, 0, nonNullMaghrib.triggerAtMs, nonNullMaghrib.triggerAtMs - 120_000L
        )

        // Second trigger 5 minutes later must be suppressed!
        val secondAllowed = com.example.service.PrayerAlarmDedup.shouldProcessTrigger(
            context, PrayerType.MAGHRIB.id, dayKey, 0, 0L, nonNullMaghrib.triggerAtMs + 180_000L
        )
        assertEquals(false, secondAllowed)

        // Rescheduling after Maghrib fired must move Maghrib to tomorrow (strictly > original trigger)
        scheduler.scheduleAllPrayers(excludeTodayForPrayer = PrayerType.MAGHRIB)
        val updatedMaghrib = shadowAlarmManager.scheduledAlarms.findLast { scheduled ->
            val shadowPi = org.robolectric.Shadows.shadowOf(scheduled.operation)
            shadowPi.savedIntent?.getStringExtra(com.example.service.PrayerAlarmScheduler.EXTRA_PRAYER_ID) == PrayerType.MAGHRIB.id
        }
        val nonNullUpdated = requireNotNull(updatedMaghrib)
        assertEquals(true, nonNullUpdated.triggerAtMs > nonNullMaghrib.triggerAtMs + 12 * 3600_000L)
    }

    @Test
    fun `main view model starts without crashing and knows when Ramadan begins`() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.ui.MainViewModel(app)
        val state = vm.uiState.value
        org.junit.Assert.assertTrue(state.hijriDateArabic.isNotEmpty())
        val ramadan = state.ramadan
        org.junit.Assert.assertNotNull(ramadan)
        org.junit.Assert.assertTrue(ramadan!!.inRamadan || ramadan.startDate!!.startsWith("يبدأ رمضان يوم"))
    }
}
