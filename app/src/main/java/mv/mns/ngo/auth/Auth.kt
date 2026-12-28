package mv.mns.ngo.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.security.SecureRandom

/** Who is signed in, as the screens need it; [withGoogle] and [withPassword]: the ways this account can sign in. */
data class SignedInPerson(
    val email: String,
    val name: String?,
    val emailConfirmed: Boolean,
    val uid: String = "",
    val withGoogle: Boolean = false,
    val withPassword: Boolean = false
)

/** The outcome of a sign-in action: done, or a message (text resource) to show. */
sealed interface AuthResult {
    data object Done : AuthResult
    data object Cancelled : AuthResult
    /** [args]: names or emails the message says ("… isn't registered"). */
    data class Problem(val message: Int, val args: List<String> = emptyList()) : AuthResult
}

/**
 * Sign-in with Firebase Authentication: Google account or email and password.
 * Access to an organisation is decided later by the database rules (member record with access);
 * signing in alone opens nothing.
 */
class Auth(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val signInList: mv.mns.ngo.data.SignInList = mv.mns.ngo.data.SignInList()
) {

    /**
     * An account no organisation added is refused just after signing in (see SignInList: only the person signed in with an
     * email may ask about it): signed out at once, and an account made by this very sign-in removed, so nothing is kept.
     */
    private suspend fun refused(email: String, madeNow: Boolean): AuthResult? {
        if (signInList.allowed(email)) return null
        if (madeNow) runCatching { auth.currentUser?.delete()?.await() }
        auth.signOut()
        return AuthResult.Problem(R.string.signed_out_not_registered, listOf(email.trim().lowercase()))
    }


    fun current(): SignedInPerson? = auth.currentUser?.toPerson()

    /** Calls [onChange] now and whenever someone signs in or out. Returns a function that stops it. */
    fun watch(onChange: (SignedInPerson?) -> Unit): () -> Unit {
        val listener = FirebaseAuth.AuthStateListener { onChange(it.currentUser?.toPerson()) }
        auth.addAuthStateListener(listener)
        return { auth.removeAuthStateListener(listener) }
    }

    /**
     * Shows Google's account picker, then signs in with the chosen account. [forRequest]: to ask for a new
     * organisation (owner, 2026-11-10), so an account no organisation added yet is let in; it reaches only its
     * own request until the platform admin approves it.
     */
    suspend fun signInWithGoogle(activity: Activity, webClientId: String, forRequest: Boolean = false): AuthResult = attempt {
        val option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (cancelled: GetCredentialCancellationException) {
            return@attempt AuthResult.Cancelled
        } catch (none: NoCredentialException) {
            return@attempt AuthResult.Problem(R.string.error_no_google_account)
        }
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) return@attempt AuthResult.Problem(R.string.error_google_failed)
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        val signedIn = auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        if (!forRequest) refused(google.id, signedIn.additionalUserInfo?.isNewUser == true)?.let { problem ->
            // Forgets the choice, so the next try asks which account to use.
            runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
            return@attempt problem
        }
        AuthResult.Done
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult = attempt {
        auth.signInWithEmailAndPassword(SignInInput.cleanEmail(email), password).await()
        refused(SignInInput.cleanEmail(email), madeNow = false)?.let { return@attempt it }
        AuthResult.Done
    }

    /**
     * One link to choose a password (owner, 2026-11-10): for the first time with an email, a forgotten password, or
     * someone who signs in with Google and wants a password too. When the email has no account yet, one is made
     * first with a long random password nobody knows, on a separate sign-in so this phone stays as it was; then
     * Firebase emails its link to choose a password. Using the link proves the email is the person's, so it is
     * also the confirmation (an account still unconfirmed is asked to confirm after signing in, as before).
     * Google and the password are the same account: Firebase keeps one account per email.
     */
    suspend fun sendPasswordLink(context: Context, email: String): AuthResult = attempt {
        val clean = SignInInput.cleanEmail(email)
        // Not asked here: only the person signed in with a confirmed email may ask about it (see SignInList), and using
        // the link is what confirms it. An account no organisation added is refused when it signs in.
        val setup = FirebaseAuth.getInstance(setupApp(context))
        try {
            setup.createUserWithEmailAndPassword(clean, unknownPassword()).await()
        } catch (exists: FirebaseAuthUserCollisionException) {
            // The email already has an account (a password, Google, or both): only the link is needed.
        } finally {
            setup.signOut()
        }
        auth.sendPasswordResetEmail(clean).await()
        AuthResult.Done
    }

    /** A second connection to the same Firebase project, used only to make an account without signing in to it here. */
    private fun setupApp(context: Context): FirebaseApp =
        FirebaseApp.getApps(context).firstOrNull { it.name == SETUP_APP }
            ?: FirebaseApp.initializeApp(context, FirebaseApp.getInstance().options, SETUP_APP)

    suspend fun resendConfirmation(): AuthResult = attempt {
        auth.currentUser?.sendEmailVerification()?.await()
        AuthResult.Done
    }

    /**
     * Reads the account again, quietly (without a connection it changes nothing): true when how it signs in changed, such as a
     * password added from the emailed link to an account that used Google only. Same account either way.
     */
    suspend fun refreshQuietly(): Boolean = runCatching {
        val user = auth.currentUser ?: return false
        val before = user.toPerson()
        user.reload().await()
        auth.currentUser?.toPerson() != before
    }.getOrDefault(false)

    /** After the person taps the link in the email: refreshes the account so the app sees it. */
    suspend fun refresh(): AuthResult = attempt {
        val user = auth.currentUser
        user?.reload()?.await()
        // The database rules read "email confirmed" from the sign-in token, which still says "no"
        // until it is renewed. Renew it now, or the person's organisations would be refused.
        if (user?.isEmailVerified == true) user.getIdToken(true).await()
        AuthResult.Done
    }

    /**
     * Signs out. [clearPhone]: the database's copy kept on this phone (member records, finance, files) is wiped too and
     * the app starts afresh (independent review, 2026-11-17: on a shared phone the next person must find nothing).
     */
    suspend fun signOut(activity: Activity, clearPhone: Boolean = true) {
        // This phone stops getting the person's notifications (done while still signed in).
        mv.mns.ngo.data.Push.forget()
        // "Last seen" now, said while the sign-in still lets it be written.
        mv.mns.ngo.data.PresenceSource.leaveBeforeSigningOut()
        auth.signOut()
        // Also forgets the Google account choice, so the next sign-in asks which account to use.
        runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
        if (clearPhone) {
            runCatching {
                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                db.terminate().await()
                db.clearPersistence().await()
            }
            // Everything that held the closed database starts again with a new one.
            activity.recreate()
        }
    }

    private inline fun attempt(block: () -> AuthResult): AuthResult = try {
        block()
    } catch (error: Exception) {
        AuthResult.Problem(messageFor(error))
    }

    private fun FirebaseUser.toPerson() = SignedInPerson(
        email = email.orEmpty(),
        name = displayName,
        // Google accounts are confirmed by Google; email accounts must click the link.
        emailConfirmed = isEmailVerified || providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID },
        uid = uid,
        withGoogle = providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID },
        withPassword = providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    )

    companion object {
        private const val SETUP_APP = "account-setup"

        /** 32 random characters of every kind, so any password rule the project sets is met; never shown or kept. */
        internal fun unknownPassword(random: SecureRandom = SecureRandom()): String {
            val kinds = listOf("ABCDEFGHJKLMNPQRSTUVWXYZ", "abcdefghijkmnpqrstuvwxyz", "23456789", "!#%&*+-=?@^_")
            val all = kinds.joinToString("")
            val chars = (kinds.map { it[random.nextInt(it.length)] } + List(28) { all[random.nextInt(all.length)] }).toMutableList()
            java.util.Collections.shuffle(chars, random)
            return chars.joinToString("")
        }

        /** Turns Firebase's technical errors into plain sentences for people. */
        fun messageFor(error: Exception): Int = when (error) {
            is FirebaseAuthWeakPasswordException -> R.string.error_password_short
            is FirebaseAuthUserCollisionException -> R.string.error_account_exists
            is FirebaseAuthInvalidUserException -> R.string.error_wrong_email_or_password
            is FirebaseAuthInvalidCredentialsException -> R.string.error_wrong_email_or_password
            is FirebaseNetworkException -> R.string.error_no_internet
            is FirebaseTooManyRequestsException -> R.string.error_too_many_tries
            else -> R.string.error_something_went_wrong
        }
    }
}
