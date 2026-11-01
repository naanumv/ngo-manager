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

    /** The MNS bot (Render). It may sleep: the first message after a quiet time waits up to a minute. */
    private const val SENDER = "https://mns-tts-bot.onrender.com/ngo/notify"

    // Events the bot understands (its ngo_notify.py).
    const val ENTRY = "entry"
    const val REQUEST = "request"
    const val MEETING = "meeting"
    const val CHANGE = "change"
    const val FEATURES = "features"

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

    /**
     * Tells the bot what was just saved ([event] on the record [ids]), in the background. A failure
     * (no internet, the bot asleep too long) only means no notification: the item still shows in
     * Waiting for you, so nothing is lost.
     */
    fun tell(orgId: String, event: String, vararg ids: String) {
        val user = user() ?: return
        scope.launch {
            runCatching {
                val token = user.getIdToken(false).await().token ?: return@runCatching
                val body = JSONObject().put("org", orgId).put("event", event).put("ids", JSONArray(ids.toList())).toString()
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
                    connection.responseCode
                } finally {
                    connection.disconnect()
                }
            }
        }
    }
}
