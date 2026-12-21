package mv.mns.ngo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Updates without Google Play, as MNS TTS has them (owner, 2026-12-07: "so I don't always have to share the APKs").
 *
 * A published version is described by a small public file (ngo/update.json in naanumv/mns-public), written only by
 * this repository's "Publish update" run. The app reads it when it opens (at most every half hour), and twice a day
 * in the background, then says so on Home, in Settings (App updates), and in one notification (each day again for
 * an important update).
 *
 * Updating happens in the app (owner, 2026-12-20: "check for the updates and download and install directly from the
 * app", so updates no longer wait for the bot to wake): the published file is downloaded from GitHub, checked against
 * the size and SHA-256 fingerprint in update.json and against NGO Manager's own signing certificate, then handed to
 * Android's installer, which asks the person to confirm. Android asks once for permission to install. Getting the
 * file from the MNS Technologies bot in Telegram stays as a second way. Everything the person keeps in the app is in
 * the cloud, so nothing is lost by updating.
 *
 * Google Play does not allow apps on Play to update themselves: a version for Play would leave this installer (and
 * its permission) out and let Play update it.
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

    /**
     * NGO Manager's signing certificate (SHA-256), the same one every build is checked for. A downloaded file signed
     * with any other key is never offered to Android's installer.
     */
    private const val CERTIFICATE_SHA256 = "9ECBAA45CF831E456894F1C9CBA9F2140726C00C3CCB7546598023D6D5CAEFDB"

    /**
     * A published version. [notes] in English and [notesDv] in Dhivehi (owner, 2026-12-20: people should know what an
     * update is for); either may be empty.
     */
    data class Info(
        val versionCode: Long,
        val versionName: String,
        val url: String,
        val sha256: String,
        val size: Long,
        val important: Boolean,
        val notes: String,
        val notesDv: String = "",
    ) {
        /** What's new in the app's language ("dv" or another), or in the other language when only that one was written. */
        fun notesIn(language: String): String = if (language == "dv") notesDv.ifBlank { notes } else notes.ifBlank { notesDv }
    }

    /** The newer version waiting, or null when this phone has the newest (or none is known yet). */
    private val waiting = MutableStateFlow<Info?>(null)
    val available: StateFlow<Info?> = waiting

    /** Reads a published version; null when it is not one. */
    fun parse(body: String): Info? = runCatching {
        val json = JSONObject(body)
        // Only a file from a secure address is ever downloaded.
        val url = json.getString("url").takeIf { it.startsWith("https://") } ?: return null
        Info(json.getLong("versionCode"), json.getString("versionName"), url, json.optString("sha256").trim().uppercase(),
            json.optLong("size"), json.optBoolean("important"), json.optString("notes").trim(), json.optString("notesDv").trim())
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

    // ---- Download and install --------------------------------------------------------------------------------------

    /** Where updating is: nothing yet, downloading ([percent]), handed to Android's installer, or a problem. */
    sealed interface Step {
        data object Idle : Step
        data class Downloading(val percent: Int) : Step
        /**
         * Handed to Android's installer. [confirm] is Android's own confirmation screen once it asks for it: the app
         * shows it from its page, because Android may silently refuse to open a screen from the background (the
         * owner's phone, 2026-12-21: "Please confirm" was said, no screen came, and the button stayed unavailable).
         */
        data class Installing(val confirm: Intent? = null) : Step
        data class Failed(val problem: Problem) : Step
    }

    /**
     * NETWORK: the download did not finish; DAMAGED: the file is not the one published; NOT_GENUINE: it is not signed
     * with NGO Manager's key; INSTALLER: Android's installer could not take it, or the person cancelled it.
     */
    enum class Problem { NETWORK, DAMAGED, NOT_GENUINE, INSTALLER }

    private val updating = MutableStateFlow<Step>(Step.Idle)
    val step: StateFlow<Step> = updating

    /** Downloading goes on when the person leaves App updates (the step is shown again when they come back). */
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Android 8 and newer ask the person once to allow NGO Manager to install its updates. */
    fun canInstall(context: Context): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Downloads [info]'s file, checks it, and hands it to Android's installer. Does nothing while one is under way. */
    fun update(context: Context, info: Info) {
        val now = updating.value
        if (now is Step.Downloading) return
        val app = context.applicationContext
        updating.value = Step.Downloading(0)
        work.launch {
            val file = File(app.cacheDir, "update").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                .let { File(it, "NGO-Manager-${info.versionName}.apk") }
            val problem = download(info, file) { updating.value = Step.Downloading(it) }
                ?: if (!isGenuine(app, file)) Problem.NOT_GENUINE else null
            if (problem != null) { file.delete(); updating.value = Step.Failed(problem); return@launch }
            updating.value = if (install(app, file)) Step.Installing() else Step.Failed(Problem.INSTALLER)
        }
    }

    /** Back to nothing under way (the person was told of a problem and may try again). */
    fun clearStep() { if (updating.value is Step.Failed) updating.value = Step.Idle }

    /** Downloads [info] into [file], checking its fingerprint; null when it arrived whole and unchanged. */
    private fun download(info: Info, file: File, progress: (Int) -> Unit): Problem? = runCatching {
        val c = (URL(info.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 60_000; readTimeout = 60_000; instanceFollowRedirects = true
        }
        try {
            if (c.responseCode != 200) return Problem.NETWORK
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.size
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var shown = -1
            c.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        received += read
                        // Said every 10 percent, so a screen reader is not flooded.
                        if (total > 0) (received * 100 / total).toInt().coerceIn(0, 100).let { if (it / 10 != shown) { shown = it / 10; progress(it) } }
                    }
                }
            }
            sameFile(info, received, digest.digest())
        } finally { c.disconnect() }
    }.getOrElse { Problem.NETWORK }

    /** Whether what arrived ([size] bytes, SHA-256 [hash]) is the published file; null when it is. */
    internal fun sameFile(info: Info, size: Long, hash: ByteArray): Problem? {
        val hex = hash.joinToString("") { "%02X".format(it) }
        return when {
            info.size > 0 && size != info.size -> Problem.DAMAGED
            info.sha256.isNotBlank() && hex != info.sha256 -> Problem.DAMAGED
            else -> null
        }
    }

    /** Whether a certificate (its bytes) is NGO Manager's own. */
    internal fun isOurCertificate(certificate: ByteArray): Boolean =
        MessageDigest.getInstance("SHA-256").digest(certificate).joinToString("") { "%02X".format(it) } == CERTIFICATE_SHA256

    /** The downloaded file is NGO Manager itself, signed with NGO Manager's key. */
    @Suppress("DEPRECATION")
    @SuppressLint("PackageManagerGetSignatures")
    private fun isGenuine(context: Context, file: File): Boolean = runCatching {
        val pm = context.packageManager
        val certificates = if (Build.VERSION.SDK_INT >= 28)
            pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)?.signingInfo?.apkContentsSigners?.map { it.toByteArray() }
        else pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)?.signatures?.map { it.toByteArray() }
        pm.getPackageArchiveInfo(file.path, 0)?.packageName == context.packageName && certificates.orEmpty().any { isOurCertificate(it) }
    }.getOrDefault(false)

    /** Hands the file to Android's installer, which asks the person to confirm ([InstallReceiver] shows that). */
    private fun install(context: Context, file: File): Boolean = runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("ngo-manager.apk", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            // Mutable: Android adds the session's answer (and the confirmation to show) to this intent.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), flags).intentSender)
        }
        true
    }.getOrDefault(false)

    /**
     * Shows Android's confirmation from [context], a screen the person is looking at (App updates or Home). Said as a
     * problem when Android's screen cannot be opened at all.
     */
    fun confirm(context: Context, confirm: Intent) {
        if (runCatching { context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure)
            updating.value = Step.Failed(Problem.INSTALLER)
    }

    /**
     * Android's answers while an update installs. When it asks for the person's confirmation, that is kept for the page
     * to show ([confirm]); when the update is installed, Android restarts the app, so success needs nothing more. A
     * refusal or failure is said on App updates.
     */
    class InstallReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    updating.value = if (confirm == null) Step.Failed(Problem.INSTALLER) else Step.Installing(confirm)
                }
                PackageInstaller.STATUS_SUCCESS -> updating.value = Step.Idle
                else -> updating.value = Step.Failed(Problem.INSTALLER)
            }
        }
    }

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
            .setStyle(NotificationCompat.BigTextStyle().bigText(info.notesIn(Languages.current()).let { if (it.isBlank()) text else "$text\n$it" }))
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
