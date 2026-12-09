package com.example.util

import java.util.Locale

/** Shows a time of day either as 24-hour (17:05) or 12-hour with ص / م (05:05 م). */
object ClockFormat {

    fun format(hour24: Int, minute: Int, use24Hour: Boolean): String {
        val h = ((hour24 % 24) + 24) % 24
        if (use24Hour) return String.format(Locale.US, "%02d:%02d", h, minute)
        val period = if (h < 12) "ص" else "م"
        val hour12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%02d:%02d %s", hour12, minute, period)
    }

    /** Converts a "HH:mm" text. Anything else (like "--:--") is returned unchanged. */
    fun format(time24: String, use24Hour: Boolean): String {
        val parts = time24.trim().split(":")
        if (parts.size != 2) return time24
        val h = parts[0].toIntOrNull() ?: return time24
        val m = parts[1].toIntOrNull() ?: return time24
        return format(h, m, use24Hour)
    }
}
