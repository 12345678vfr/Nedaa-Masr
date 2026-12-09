package com.example.data.model

import com.example.R

/** The typeface used across the app. */
enum class AppFont(val id: String, val title: String) {
    SYSTEM("system", "الافتراضي"),
    CAIRO("cairo", "كايرو"),
    SERIF("serif", "كلاسيكي");

    companion object {
        fun fromId(id: String?): AppFont = entries.find { it.id == id } ?: SYSTEM
    }
}

/** Text size choices; the value multiplies every text size in the app. */
enum class FontSizeOption(val scale: Float, val title: String) {
    SMALL(0.85f, "صغير"),
    NORMAL(1.0f, "عادي"),
    LARGE(1.15f, "كبير"),
    XLARGE(1.3f, "كبير جدًا");

    companion object {
        /** The option closest to a saved scale. */
        fun fromScale(scale: Float): FontSizeOption =
            entries.minByOrNull { kotlin.math.abs(it.scale - scale) } ?: NORMAL
    }
}

/** When the quiet period begins. */
enum class SilenceStart(val id: String, val title: String) {
    AFTER_ADHAN("adhan", "بعد انتهاء الأذان"),
    AT_IQAMA("iqama", "عند موعد الإقامة");

    companion object {
        fun fromId(id: String?): SilenceStart = entries.find { it.id == id } ?: AFTER_ADHAN
    }
}

/** Turns the phone silent for a while around the prayer. */
data class SilenceSettings(
    val enabled: Boolean = false,
    val minutes: Int = 10,
    val start: SilenceStart = SilenceStart.AFTER_ADHAN
) {
    companion object {
        const val MIN_MINUTES = 1
        const val MAX_MINUTES = 180
        val PRESETS = listOf(5, 10, 15, 20)
    }
}

/** Adhan recordings that ship inside the app, besides the takbeer default. */
object BuiltInSounds {
    data class Sound(val id: String, val title: String, val description: String, val rawRes: Int)

    val all: List<Sound> = listOf(
        Sound(SoundConfig.SOUND_TYPE_MADINAH, "أذان المدينة المنورة كاملًا", "صوت أذان الحرم النبوي الشريف كاملًا بصوت خاشع ومدمج", R.raw.adhan_madinah),
        Sound(SoundConfig.SOUND_TYPE_NAQSHBANDI, "النقشبندى", "", R.raw.naqshbandi),
        Sound(SoundConfig.SOUND_TYPE_ABDELBASET, "عبدالباسط عبدالصمد", "", R.raw.abdulbasit),
        Sound(SoundConfig.SOUND_TYPE_LAST_CALL, "النداء الاخير", "", R.raw.last_call)
    )

    /** The raw resource of a bundled sound, or null for the takbeer default and custom files. */
    fun rawResFor(soundType: String): Int? = all.find { it.id == soundType }?.rawRes
}
