package com.example.data.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class City(
    val id: String,
    val name: String,
    val governorate: String,
    val latitude: Double,
    val longitude: Double
) {
    /** Qibla bearing in degrees, clockwise from true north (great circle to the Kaaba). */
    val qiblaDegrees: Int
        get() {
            val lat1 = Math.toRadians(latitude)
            val lat2 = Math.toRadians(KAABA_LATITUDE)
            val deltaLng = Math.toRadians(KAABA_LONGITUDE - longitude)
            val y = sin(deltaLng) * cos(lat2)
            val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(deltaLng)
            return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).roundToInt() % 360
        }

    val qiblaDirectionName: String
        get() = when (qiblaDegrees) {
            in 68..112 -> "شرقًا"
            in 113..157 -> "جنوب شرق"
            in 158..202 -> "جنوبًا"
            else -> ""
        }

    fun matches(query: String): Boolean {
        val q = normalizeArabic(query)
        return q.isEmpty() ||
            normalizeArabic(name).contains(q) ||
            normalizeArabic(governorate).contains(q)
    }

    companion object {
        const val DEFAULT_ID = "luxor"
        private const val KAABA_LATITUDE = 21.4225
        private const val KAABA_LONGITUDE = 39.8262

        val DEFAULT = City(DEFAULT_ID, "الأقصر", "الأقصر", 25.687, 32.640)

        /** Makes search tolerant to hamza, taa marbuta and alef maqsura spelling differences. */
        fun normalizeArabic(text: String): String =
            text.trim()
                .replace(Regex("[أإآ]"), "ا")
                .replace('ى', 'ي')
                .replace('ة', 'ه')
                .replace(Regex("\\s+"), " ")
    }
}
