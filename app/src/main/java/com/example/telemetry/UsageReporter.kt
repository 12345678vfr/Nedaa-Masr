package com.example.telemetry

import android.app.ActivityManager
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.example.BuildConfig
import com.example.data.preferences.PrayerPreferences
import com.example.data.repository.PrayerRepository
import com.example.widget.PrayerAppWidgetProvider
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Sends technical information about the device to the Nada dashboard, only after the user agrees.
 * No name, phone number, contacts, location or hardware serial numbers are read.
 */
object UsageReporter {

    const val PRIVACY_URL = "https://nedaa-dashboard.tgseed.net/privacy.php"
    private const val ENDPOINT = "https://nedaa-dashboard.tgseed.net/api/ping.php"
    private const val MIN_INTERVAL_MILLIS = 6 * 60 * 60 * 1000L

    private const val PREFS_NAME = "nada_usage_sharing"
    private const val KEY_CONSENT = "consent"
    private const val KEY_LAST_SENT = "last_sent"
    private const val KEY_LAST_STATE = "last_state"
    private const val KEY_DELETE_PENDING = "delete_pending"

    private val executor = Executors.newSingleThreadExecutor()

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** null means the user has not been asked yet. */
    fun consent(context: Context): Boolean? {
        val prefs = prefs(context)
        return if (prefs.contains(KEY_CONSENT)) prefs.getBoolean(KEY_CONSENT, false) else null
    }

    fun setConsent(context: Context, granted: Boolean) {
        val wasGranted = consent(context) == true
        prefs(context).edit()
            .putBoolean(KEY_CONSENT, granted)
            // Withdrawing consent also removes what was already sent
            .putBoolean(KEY_DELETE_PENDING, !granted && wasGranted)
            .remove(KEY_LAST_SENT)
            .apply()
        report(context)
    }

    /**
     * Call whenever the app is active. Sends at most once every few hours, or sooner when
     * something visible on the dashboard (version, city, permissions) has changed.
     */
    fun report(context: Context) {
        val appContext = context.applicationContext
        val prefs = prefs(appContext)
        val deletePending = prefs.getBoolean(KEY_DELETE_PENDING, false)
        if (consent(appContext) != true && !deletePending) return

        executor.execute {
            try {
                if (consent(appContext) != true) {
                    val body = JSONObject()
                        .put("action", "delete")
                        .put("device_id", deviceId(appContext))
                    // Stays pending until the server confirms, e.g. when offline now
                    if (post(body)) prefs.edit().putBoolean(KEY_DELETE_PENDING, false).apply()
                    return@execute
                }

                val payload = buildPayload(appContext)
                val state = listOf(
                    "app_version", "city_id", "notifications", "exact_alarms", "widgets"
                ).joinToString("|") { payload.opt(it).toString() }
                val now = System.currentTimeMillis()
                val sinceLast = now - prefs.getLong(KEY_LAST_SENT, 0L)
                val recentlySent = sinceLast in 0 until MIN_INTERVAL_MILLIS
                if (recentlySent && state == prefs.getString(KEY_LAST_STATE, null)) return@execute

                if (post(payload)) {
                    prefs.edit()
                        .putLong(KEY_LAST_SENT, now)
                        .putString(KEY_LAST_STATE, state)
                        .apply()
                }
            } catch (e: Exception) {
                Log.w("UsageReporter", "Usage report skipped: ${e.message}")
            }
        }
    }

    private fun post(body: JSONObject): Boolean {
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            connection.responseCode == 200
        } finally {
            connection.disconnect()
        }
    }

    /** An anonymous identifier: a hash that stays the same if the app is reinstalled. */
    fun deviceId(context: Context): String {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val seed = "nada:${context.packageName}:$androidId"
        return MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.US, it) }
    }

    /** Field names match device_fields() in the dashboard; a value that cannot be read is left out. */
    fun buildPayload(context: Context): JSONObject {
        val json = JSONObject()
        fun add(name: String, value: () -> Any?) {
            try {
                value()?.let { json.put(name, it) }
            } catch (e: Exception) {
                Log.w("UsageReporter", "Cannot read $name: ${e.message}")
            }
        }

        val resources = context.resources
        val metrics = resources.displayMetrics
        val configuration = resources.configuration
        val preferences = PrayerPreferences(context)

        add("device_id") { deviceId(context) }
        add("app_version") { BuildConfig.VERSION_NAME }
        add("version_code") { BuildConfig.VERSION_CODE }

        add("manufacturer") { Build.MANUFACTURER }
        add("brand") { Build.BRAND }
        add("model") { Build.MODEL }
        add("device") { Build.DEVICE }
        add("android_version") { Build.VERSION.RELEASE }
        add("sdk") { Build.VERSION.SDK_INT }
        add("security_patch") { Build.VERSION.SECURITY_PATCH }
        add("abi") { Build.SUPPORTED_ABIS.firstOrNull() }

        add("language") { Locale.getDefault().toLanguageTag() }
        add("country") { Locale.getDefault().country }
        add("timezone") { TimeZone.getDefault().id }

        add("screen") { "${metrics.widthPixels}x${metrics.heightPixels}" }
        add("density") { metrics.densityDpi }
        add("font_scale") { configuration.fontScale.toString() }
        add("dark_mode") {
            configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        add("is_tablet") { configuration.smallestScreenWidthDp >= 600 }

        add("ram_mb") {
            val info = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
            (info.totalMem / (1024 * 1024)).toInt()
        }
        val storage = { StatFs(Environment.getDataDirectory().path) }
        add("storage_total_gb") { (storage().totalBytes / 1e9).roundToInt() }
        add("storage_free_gb") { (storage().availableBytes / 1e9).roundToInt() }

        add("carrier") {
            (context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.networkOperatorName
        }
        add("network") { networkType(context) }

        val city = PrayerRepository(context).getSelectedCity()
        add("city_id") { city.id }
        add("city_name") { city.name }
        add("theme") { preferences.appTheme.id }
        add("sound") { preferences.soundConfig.soundType }

        add("notifications") {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        add("exact_alarms") {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        }
        add("battery_unrestricted") {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .isIgnoringBatteryOptimizations(context.packageName)
        }
        add("widgets") {
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, PrayerAppWidgetProvider::class.java))?.size ?: 0
        }

        val packageInfo = { context.packageManager.getPackageInfo(context.packageName, 0) }
        add("installed_at") { packageInfo().firstInstallTime / 1000 }
        add("updated_at") { packageInfo().lastUpdateTime / 1000 }
        add("install_source") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }

        return json
    }

    private fun networkType(context: Context): String {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return "none"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
    }
}
