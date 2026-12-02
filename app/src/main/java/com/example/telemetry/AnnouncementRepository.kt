package com.example.telemetry

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.widget.PrayerAppWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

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

/** A forced update: versions below minVersionCode cannot be used until the app is updated from url. */
data class ForceUpdate(val minVersionCode: Int, val message: String, val url: String)

/** Everything the dashboard tells the app in one request. */
data class DashboardConfig(val announcement: Announcement?, val update: ForceUpdate?)

object AnnouncementRepository {

    const val DEFAULT_UPDATE_MESSAGE =
        "تتوفر نسخة جديدة من تطبيق نداء، ولا يمكن متابعة استخدام النسخة الحالية.\n" +
            "اضغط على الزر أدناه لتحميل النسخة الجديدة وتثبيتها فوق القديمة، وستبقى إعداداتك كما هي."

    private const val ENDPOINT = "https://nedaa-dashboard.tgseed.net/api/announcement.php"
    private const val PREFS_NAME = "nada_announcement"
    private const val KEY_CACHED = "cached"
    private const val KEY_DISMISSED = "dismissed_id"
    private const val KEY_WIDGET_DISMISSED = "widget_dismissed_id"
    private const val KEY_LAST_FETCH = "last_fetch"
    private const val MAX_IMAGE_BYTES = 3 * 1024 * 1024
    private const val BANNER_FILE_PREFIX = "ad_banner_"

    private val executor = Executors.newSingleThreadExecutor()

    private val _config = MutableStateFlow<DashboardConfig?>(null)

    /** Latest answer from the server in this run; null until the first successful check. */
    val config: StateFlow<DashboardConfig?> get() = _config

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

    /** Returns null unless the response demands an update with a valid web link. */
    fun parseUpdate(json: String): ForceUpdate? {
        return try {
            val root = JSONObject(json)
            if (!root.optBoolean("ok")) return null
            val update = root.optJSONObject("update") ?: return null
            if (!update.optBoolean("required")) return null
            val url = update.optString("url")
            val min = update.optInt("min_version_code", 0)
            if (min <= 0 || !(url.startsWith("https://") || url.startsWith("http://"))) return null
            ForceUpdate(min, update.optString("message").ifBlank { DEFAULT_UPDATE_MESSAGE }, url)
        } catch (e: Exception) {
            null
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Last announcement seen, so it appears instantly and works offline. */
    fun cached(context: Context): Announcement? =
        prefs(context).getString(KEY_CACHED, null)?.let { parse(it) }

    /** Last forced-update requirement seen, so it still applies when the phone is offline. */
    fun cachedUpdate(context: Context): ForceUpdate? =
        prefs(context).getString(KEY_CACHED, null)?.let { parseUpdate(it) }

    fun dismissedId(context: Context): Int = prefs(context).getInt(KEY_DISMISSED, -1)

    fun dismiss(context: Context, id: Int) {
        prefs(context).edit().putInt(KEY_DISMISSED, id).apply()
    }

    /** The widget has its own close button, so closing it there leaves the in-app card alone. */
    fun widgetDismissedId(context: Context): Int = prefs(context).getInt(KEY_WIDGET_DISMISSED, -1)

    fun dismissInWidget(context: Context, id: Int) {
        prefs(context).edit().putInt(KEY_WIDGET_DISMISSED, id).apply()
    }

    /**
     * Asks the server for the live announcement and update requirement. Blocking: call from a
     * background thread. Returns a failure when offline.
     */
    fun fetch(context: Context): Result<DashboardConfig> {
        return try {
            val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                if (connection.responseCode != 200) return Result.failure(IllegalStateException("HTTP ${connection.responseCode}"))
                val text = connection.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                if (!root.optBoolean("ok")) return Result.failure(IllegalStateException("server"))

                val before = cached(context)?.id
                val beforeUpdate = cachedUpdate(context)?.minVersionCode
                val result = DashboardConfig(parse(text), parseUpdate(text))
                prefs(context).edit()
                    .putString(KEY_CACHED, text)
                    .putLong(KEY_LAST_FETCH, System.currentTimeMillis())
                    .apply()
                // Download the picture now, so the app card and the widget both have it
                result.announcement?.takeIf { it.isBanner && !bannerFile(context, it.id).exists() }?.let { bannerFor(context, it) }
                _config.value = result
                if (before != result.announcement?.id || beforeUpdate != result.update?.minVersionCode) {
                    PrayerAppWidgetProvider.updateAllWidgets(context.applicationContext)
                }
                Result.success(result)
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Used by the home-screen widget, which can run without the app being open. */
    fun refreshInBackground(context: Context, minAgeMillis: Long) {
        val app = context.applicationContext
        val age = System.currentTimeMillis() - prefs(app).getLong(KEY_LAST_FETCH, 0L)
        if (age in 0 until minAgeMillis) return
        // Mark first so a burst of widget updates sends one request
        prefs(app).edit().putLong(KEY_LAST_FETCH, System.currentTimeMillis()).apply()
        executor.execute { fetch(app) }
    }

    private fun bannerFile(context: Context, id: Int) = File(context.filesDir, "$BANNER_FILE_PREFIX$id.jpg")

    /** The banner picture: from disk if already downloaded, otherwise downloaded and kept. Blocking. */
    fun bannerFor(context: Context, announcement: Announcement): Bitmap? {
        val file = bannerFile(context, announcement.id)
        if (file.exists()) {
            BitmapFactory.decodeFile(file.path)?.let { return it }
        }
        val bitmap = announcement.imageUrl?.let { loadImage(it) } ?: return null
        try {
            context.filesDir.listFiles { f -> f.name.startsWith(BANNER_FILE_PREFIX) }?.forEach { it.delete() }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return bitmap
    }

    /** A small copy of the saved banner for the widget (its views have a size limit). */
    fun widgetBanner(context: Context, announcement: Announcement): Bitmap? {
        val file = bannerFile(context, announcement.id)
        val full = (if (file.exists()) BitmapFactory.decodeFile(file.path) else null) ?: return null
        val width = 480
        if (full.width <= width) return full
        return Bitmap.createScaledBitmap(full, width, full.height * width / full.width, true)
    }

    /** Downloads a banner image, scaled down to save memory. Blocking. */
    private fun loadImage(url: String): Bitmap? {
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8_000
                connection.readTimeout = 10_000
                if (connection.responseCode != 200) return null
                val bytes = connection.inputStream.use { stream ->
                    val out = ByteArrayOutputStream()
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
