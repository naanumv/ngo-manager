package mv.mns.ngo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Updates without Google Play, as MNS TTS has them (owner, 2026-12-07: "so I don't always have to share the APKs").
 *
 * A published version is described by a small public file (ngo/update.json in naanumv/mns-public), written only by
 * this repository's "Publish update" run. The app reads it when it opens (at most every half hour), and twice a day
 * in the background, then says so on Home, in Settings (App updates), and in one notification (each day again for
 * an important update). Updating opens the MNS Technologies bot, which sends the published APK; the person opens it there
 * and Android's own installer updates the app (owner, 2026-12-07: never installed by the app itself, so the app asks
 * for no permission to install apps, as Google Play and Play Protect expect). Everything the person keeps in the app is
 * in the cloud, so nothing is lost by updating.
 */
object AppUpdates {
    private const val UPDATE_URL = "https://raw.githubusercontent.com/naanumv/mns-public/main/ngo/update.json"
    /** The MNS Technologies bot sends the published version as a file (its "ngoapp" start). */
    const val TELEGRAM_LINK = "https://t.me/Mns_technologies_bot?start=ngoapp"

    private const val PREFS = "app_updates"
    private const val KEY_LAST_FETCH = "last_fetch"
    private const val KEY_INFO = "info"
    private const val KEY_NOTIFIED_CODE = "notified_code"
    private const val KEY_NOTIFIED_DAY = "notified_day"
    private const val OPEN_INTERVAL_MS = 30L * 60 * 1000
    private const val CHANNEL = "app_updates"
    private const val NOTIFICATION_ID = 7101
    private const val WORK = "app-update-check"

    /** A published version. */
    data class Info(val versionCode: Long, val versionName: String, val size: Long, val important: Boolean, val notes: String)

    /** The newer version waiting, or null when this phone has the newest (or none is known yet). */
    private val waiting = MutableStateFlow<Info?>(null)
    val available: StateFlow<Info?> = waiting

    /** Reads a published version; null when it is not one. */
    fun parse(body: String): Info? = runCatching {
        val json = JSONObject(body)
        Info(json.getLong("versionCode"), json.getString("versionName"), json.optLong("size"), json.optBoolean("important"),
            json.optString("notes").trim())
    }.getOrNull()

    /** Whether [info] is newer than the version installed ([installed]). */
    fun isNewer(info: Info?, installed: Long): Boolean = info != null && info.versionCode > installed

    @Suppress("DEPRECATION")
    fun installedCode(context: Context): Long = runCatching {
        val p = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    }.getOrDefault(0L)

    fun installedName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * When the app opens: what was last read is said at once, a fresh look is taken unless one was in the last half
     * hour, and the twice-daily background look is set (kept if it is set already).
     */
    suspend fun onAppOpen(context: Context) {
        val app = context.applicationContext
        waiting.value = prefs(app).getString(KEY_INFO, null)?.let { parse(it) }?.takeIf { isNewer(it, installedCode(app)) }
        runCatching {
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CheckWorker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        }
        if (System.currentTimeMillis() - prefs(app).getLong(KEY_LAST_FETCH, 0L) >= OPEN_INTERVAL_MS) check(app)
    }

    /** Reads the published version now. Returns false when it could not be read (no connection, say). */
    suspend fun check(context: Context): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val body = fetch("$UPDATE_URL?t=${System.currentTimeMillis() / 60_000}") ?: return@withContext false
        val info = parse(body) ?: return@withContext false
        prefs(app).edit().putString(KEY_INFO, body).putLong(KEY_LAST_FETCH, System.currentTimeMillis()).apply()
        waiting.value = info.takeIf { isNewer(it, installedCode(app)) }
        if (waiting.value == null) cancelNotification(app) else notifyOnce(app, info)
        true
    }

    private fun fetch(address: String): String? = runCatching {
        val c = (URL(address).openConnection() as HttpURLConnection).apply { connectTimeout = 60_000; readTimeout = 60_000; useCaches = false }
        try { if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null } finally { c.disconnect() }
    }.getOrNull()

    // ---- The one notification ---------------------------------------------------------------------------------------

    private fun notifyOnce(context: Context, info: Info) {
        val p = prefs(context)
        val today = java.time.LocalDate.now().toString()
        val told = p.getLong(KEY_NOTIFIED_CODE, 0L) == info.versionCode
        // Once for a version; an important one again each day until it is installed.
        if (told && (!info.important || p.getString(KEY_NOTIFIED_DAY, null) == today)) return
        if (!Notifications.allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val c = Notifications.inAppLanguage(context)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = c.getString(R.string.update_channel_about) })
        val open = PendingIntent.getActivity(context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_UPDATES, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = c.getString(R.string.update_ready, info.versionName)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(c.getString(if (info.important) R.string.update_title_important else R.string.update_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (info.notes.isBlank()) text else "$text\n${info.notes}"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
        p.edit().putLong(KEY_NOTIFIED_CODE, info.versionCode).putString(KEY_NOTIFIED_DAY, today).apply()
    }

    private fun cancelNotification(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
    }

    /** A tapped update notification opens App updates. */
    const val EXTRA_OPEN_UPDATES = "open_updates"
    /** Set when the app was opened from the update notification; Settings opens App updates, then clears it. */
    val openRequested = MutableStateFlow(false)

    /** The twice-daily look, in the background, only with a connection. */
    class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result { check(applicationContext); return Result.success() }
    }
}
