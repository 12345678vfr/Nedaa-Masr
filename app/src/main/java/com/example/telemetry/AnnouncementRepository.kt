package com.example.telemetry

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** An announcement published from the Nada dashboard: a text message or a banner image. */
data class Announcement(
    val id: Int,
    val kind: String,
    val title: String,
    val body: String,
    val imageUrl: String?,
    val link: String?
) {
    val isBanner: Boolean get() = kind == "banner" && imageUrl != null
}

object AnnouncementRepository {

    private const val ENDPOINT = "https://nedaa-dashboard.tgseed.net/api/announcement.php"
    private const val PREFS_NAME = "nada_announcement"
    private const val KEY_CACHED = "cached"
    private const val KEY_DISMISSED = "dismissed_id"
    private const val MAX_IMAGE_BYTES = 3 * 1024 * 1024

    /** Returns null when the text is not a valid live announcement. */
    fun parse(json: String): Announcement? {
        return try {
            val root = JSONObject(json)
            if (!root.optBoolean("ok")) return null
            val ad = root.optJSONObject("announcement") ?: return null
            val link = ad.optString("link").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            val image = ad.optString("image_url").takeIf { it.startsWith("https://") }
            val announcement = Announcement(
                id = ad.getInt("id"),
                kind = ad.optString("kind"),
                title = ad.optString("title"),
                body = ad.optString("body"),
                imageUrl = image,
                link = link
            )
            // A message with nothing to show is ignored
            if (announcement.isBanner || announcement.body.isNotBlank() || announcement.title.isNotBlank()) announcement else null
        } catch (e: Exception) {
            null
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Last announcement seen, so it appears instantly and works offline. */
    fun cached(context: Context): Announcement? =
        prefs(context).getString(KEY_CACHED, null)?.let { parse(it) }

    fun dismissedId(context: Context): Int = prefs(context).getInt(KEY_DISMISSED, -1)

    fun dismiss(context: Context, id: Int) {
        prefs(context).edit().putInt(KEY_DISMISSED, id).apply()
    }

    /**
     * Asks the server for the live announcement. Blocking: call from a background thread.
     * Returns Result.success(null) when there is none, and a failure when offline.
     */
    fun fetch(context: Context): Result<Announcement?> {
        return try {
            val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                if (connection.responseCode != 200) return Result.failure(IllegalStateException("HTTP ${connection.responseCode}"))
                val text = connection.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                if (!root.optBoolean("ok")) return Result.failure(IllegalStateException("server"))
                val announcement = parse(text)
                prefs(context).edit().apply {
                    if (announcement == null) remove(KEY_CACHED) else putString(KEY_CACHED, text)
                }.apply()
                Result.success(announcement)
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Downloads a banner image, scaled down to save memory. Blocking. */
    fun loadImage(url: String): Bitmap? {
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8_000
                connection.readTimeout = 10_000
                if (connection.responseCode != 200) return null
                val bytes = connection.inputStream.use { stream ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() > MAX_IMAGE_BYTES) return null
                    }
                    out.toByteArray()
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1600) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }
}
