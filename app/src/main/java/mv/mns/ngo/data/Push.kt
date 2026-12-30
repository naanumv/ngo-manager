package mv.mns.ngo.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Notifications (owner, 2026-11-01: sent from the MNS bot on Render through Firebase Cloud
 * Messaging). Two jobs here:
 *  - this phone's address for notifications is kept in pushDevices/{email} (only that person may
 *    read or change it), and taken away on sign out, so a shared phone stops getting someone's news;
 *  - after something is saved that others should hear about, [tell] says to the bot only what was
 *    done and on which record. The bot checks the sign-in and access, reads the record itself and
 *    decides who hears; nothing about who or what is trusted from the phone.
 * Live screens (meetings, votes) stay direct and instant through the database; this is for people
 * who do not have the app open.
 */
object Push {

    /** The MNS bot (Render), the helper server. It may sleep: the first message after a quiet time waits up to a minute. */
    const val HELPER = "https://mns-tts-bot.onrender.com"
    private const val SENDER = "$HELPER/ngo/notify"

    // Events the bot understands (its ngo_notify.py).
    const val ENTRY = "entry"
    const val REQUEST = "request"
    const val MEETING = "meeting"
    /** A meeting notice not yet out, waiting for a chair or asked for by one: ids are the group and the notice. */
    const val MEETING_NOTICE = "meeting_notice"
    const val CHANGE = "change"
    const val FEATURES = "features"
    /** Work given to a class, or its marks reaching the students: ids are the class and the work. */
    const val CLASS_WORK = "class_work"
    /** A request to be excused asked or answered: ids are the class and the request. */
    const val CLASS_EXCUSE = "class_excuse"
    /** A class's day cancelled, moved or added: ids are the class and the change. */
    const val CLASS_CHANGE = "class_change"
    /**
     * A notice posted with a notification (owner, 2026-12-16: none ever reached the phones): ids are the notice, or the
     * group and its notice. Quiet posts never ask.
     */
    const val NOTICE = "notice"
    /**
     * A task (owner, 2026-12-18): ids are the task and what happened ("given", "changed", "cancelled", "answered",
     * "comment"), or the task, "decided" and the part decided. Through this same bot, as every notification.
     */
    const val TASK = "task"
    /**
     * A signature (owner, 2026-12-20: a class manager's signature waited and nobody was told): ids are the signer's
     * email. Saved by its owner, those who approve hear; approved, its owner hears.
     */
    const val SIGNATURE = "signature"
    /**
     * A message (owner, 2026-12-28): ids are "conversation" and its id (a private chat: the other person hears), or
     * "chat" and a committee's id (its chat: its people hear, but the one who wrote).
     */
    const val MESSAGE = "message"
    /** A quiz opened ("opened", id) or closed ("closed", id): those it asks hear (owner, 2026-12-28). */
    const val QUIZ = "quiz"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db get() = FirebaseFirestore.getInstance()

    // Never fails: where Firebase is not set up (screen tests), there is simply nobody signed in.
    private fun user() = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    private fun email(): String? = user()?.takeIf { it.isEmailVerified }?.email?.trim()?.lowercase()

    /** A short, fixed name for a token, used as its key (tokens are long and contain ":"). */
    internal fun keyOf(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)

    /** Keeps this phone's address for the signed-in person (after sign-in, and when Firebase changes it). */
    fun register(token: String? = null) {
        val email = email() ?: return
        scope.launch {
            runCatching {
                val current = token ?: FirebaseMessaging.getInstance().token.await()
                db.collection("pushDevices").document(email).set(
                    mapOf("tokens" to mapOf(keyOf(current) to mapOf("token" to current, "updatedAt" to FieldValue.serverTimestamp()))),
                    SetOptions.merge()
                ).await()
            }
        }
    }

    /** Takes this phone off the signed-in person's notifications. Called before signing out. */
    suspend fun forget() {
        val email = email() ?: return
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            db.collection("pushDevices").document(email).update(FieldPath.of("tokens", keyOf(token)), FieldValue.delete()).await()
        }
    }

    /** The app, once it has started (MainActivity), so sending can be handed to Android's background work. */
    @Volatile private var app: android.content.Context? = null

    fun init(context: android.content.Context) { app = context.applicationContext }

    /**
     * Tells the bot what was just saved ([event] on the record [ids]). Handed to Android's background work (owner,
     * 2026-11-15: a message was lost when the app closed while the bot was waking): it keeps going after the app closes,
     * waits for internet and tries again, so the news reaches people even from a weak connection. If it still cannot
     * be sent, nothing is lost: the item shows in Waiting for you.
     */
    fun tell(orgId: String, event: String, vararg ids: String) {
        if (user() == null) return
        val context = app
        if (context == null) {
            // Before the app has started (never in use): sent from here, as before.
            scope.launch { runCatching { send(orgId, event, ids.toList()) } }
            return
        }
        runCatching {
            val work = androidx.work.OneTimeWorkRequestBuilder<NotifyWorker>()
                .setInputData(androidx.work.workDataOf(NotifyWorker.ORG to orgId, NotifyWorker.EVENT to event, NotifyWorker.IDS to ids))
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            androidx.work.WorkManager.getInstance(context).enqueue(work)
        }
    }

    /** What sending gave: sent, worth trying again (no internet, the bot asleep or busy), or refused for good. */
    internal enum class Sent { DONE, AGAIN, REFUSED }

    /** Tells the bot once. The sign-in token is fresh each time, so a retry an hour later still signs in. */
    internal suspend fun send(orgId: String, event: String, ids: List<String>): Sent {
        val user = user() ?: return Sent.REFUSED
        val token = runCatching { user.getIdToken(false).await().token }.getOrNull() ?: return Sent.AGAIN
        val body = JSONObject().put("org", orgId).put("event", event).put("ids", JSONArray(ids)).toString()
        return runCatching {
            val connection = (URL(SENDER).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 90_000 // the bot may need up to a minute to wake up
                readTimeout = 90_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                outcome(connection.responseCode)
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(Sent.AGAIN)
    }

    /** A reply's meaning: 2xx sent; refused (signed out, no access, a mistake in what was sent) is not tried again. */
    internal fun outcome(code: Int): Sent = when (code) {
        in 200..299 -> Sent.DONE
        400, 401, 403, 404, 422 -> Sent.REFUSED
        else -> Sent.AGAIN
    }
}

/** Sends one notification request for [Push.tell], in Android's background work; tried again a few times, then left. */
class NotifyWorker(context: android.content.Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val org = inputData.getString(ORG) ?: return Result.failure()
        val event = inputData.getString(EVENT) ?: return Result.failure()
        val ids = inputData.getStringArray(IDS)?.toList().orEmpty()
        return when (Push.send(org, event, ids)) {
            Push.Sent.DONE -> Result.success()
            Push.Sent.REFUSED -> Result.failure()
            // About half an hour of trying at most (30 s, 1, 2, 4, 8, 16 min): news older than that is in Waiting for you.
            Push.Sent.AGAIN -> if (runAttemptCount < MAX_TRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val ORG = "org"
        const val EVENT = "event"
        const val IDS = "ids"
        const val MAX_TRIES = 6
    }
}
