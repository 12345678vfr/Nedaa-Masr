package com.example.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.Brightness5
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.ui.graphics.vector.ImageVector

enum class PrayerType(
    val id: String,
    val arabicName: String,
    val isObligatory: Boolean
) {
    FAJR("fajr", "الفجر", true),
    SUNRISE("sunrise", "الشروق", false),
    DHUHR("dhuhr", "الظهر", true),
    ASR("asr", "العصر", true),
    SUNSET("sunset", "الغروب", false),
    MAGHRIB("maghrib", "المغرب", true),
    ISHA("isha", "العشاء", true);

    val icon: ImageVector
        get() = when (this) {
            FAJR -> Icons.Default.Brightness2
            SUNRISE -> Icons.Default.WbSunny
            DHUHR -> Icons.Default.Brightness5
            ASR -> Icons.Default.Brightness6
            SUNSET -> Icons.Default.WbTwilight
            MAGHRIB -> Icons.Default.Brightness7
            ISHA -> Icons.Default.NightsStay
        }

    val iqamaMinutes: Int
        get() = when (this) {
            FAJR -> 15
            DHUHR -> 15
            ASR -> 15
            MAGHRIB -> 5
            ISHA -> 15
            else -> 0
        }

    companion object {
        fun fromId(id: String): PrayerType = entries.find { it.id.equals(id, ignoreCase = true) } ?: FAJR
        val obligatoryPrayers = listOf(FAJR, DHUHR, ASR, MAGHRIB, ISHA)
    }
}

enum class TimeMode(val displayName: String, val offsetMinutes: Int) {
    AUTO("تلقائي حسب الشهر", 0),
    SUMMER("التوقيت الصيفي", 0),
    WINTER("التوقيت الشتوي", -60)
}

enum class AppThemePalette(
    val id: String,
    val title: String,
    val description: String
) {
    EMERALD("emerald", "واحة الزمرد", "أخضر زمردي هادئ ومريح للعين"),
    SAPPHIRE("sapphire", "سكون الليل", "أزرق كحلي ونيلي هادئ"),
    AMBER_SAND("amber_sand", "رمال الأقصر", "كهرماني وبيج ترابي مريح"),
    OLIVE("olive", "الزيتوني الوادع", "أخضر زيتي ناعم للأعصاب");

    companion object {
        fun fromId(id: String): AppThemePalette =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: EMERALD
    }
}

/** Light or dark appearance: follow the phone, or force one. */
enum class ThemeMode(val id: String, val title: String) {
    SYSTEM("system", "حسب الهاتف"),
    LIGHT("light", "فاتح"),
    DARK("dark", "داكن");

    companion object {
        fun fromId(id: String?): ThemeMode = entries.find { it.id == id } ?: SYSTEM
    }
}

data class RawDayPrayer(
    val day: Int,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val sunset: String?, // null for cities whose timetable has no sunset column
    val maghrib: String,
    val isha: String
) {
    fun getTimeFor(prayer: PrayerType): String? = when (prayer) {
        PrayerType.FAJR -> fajr
        PrayerType.SUNRISE -> sunrise
        PrayerType.DHUHR -> dhuhr
        PrayerType.ASR -> asr
        PrayerType.SUNSET -> sunset
        PrayerType.MAGHRIB -> maghrib
        PrayerType.ISHA -> isha
    }
}

data class AdjustedPrayerItem(
    val type: PrayerType,
    val rawTime: String,
    val adjustedTime: String,
    val hour24: Int,
    val minute: Int,
    val formatted12h: String,
    val isNext: Boolean = false,
    val isPassed: Boolean = false,
    val isCurrent: Boolean = false,
    val alarmEnabled: Boolean = false,
    val alarmOffsetMinutes: Int = 0
)

data class IqamaState(
    val prayer: PrayerType,
    val remainingSeconds: Long,
    val formattedRemaining: String,
    val totalIqamaMinutes: Int
)

data class PrayerAlarmConfig(
    val prayerType: PrayerType,
    val enabled: Boolean = true,
    val offsetMinutes: Int = 0 // 0 = at prayer time, 5, 10, 15, 20, 30
)

data class SoundConfig(
    val soundType: String = SOUND_TYPE_TAKBEER,
    val isCustom: Boolean = false,
    val customUriString: String? = null,
    val customFileName: String? = null
) {
    companion object {
        const val SOUND_TYPE_TAKBEER = "takbeer"
        const val SOUND_TYPE_MADINAH = "madinah"
        const val SOUND_TYPE_NAQSHBANDI = "naqshbandi"
        const val SOUND_TYPE_ABDELBASET = "abdulbasit"
        const val SOUND_TYPE_LAST_CALL = "last_call"
        const val SOUND_TYPE_CUSTOM = "custom"
    }
}
