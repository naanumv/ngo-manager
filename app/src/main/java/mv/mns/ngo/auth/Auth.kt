package mv.mns.ngo.auth

import android.app.Activity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R

/** Who is signed in, as the screens need it. */
data class SignedInPerson(val email: String, val name: String?, val emailConfirmed: Boolean, val uid: String = "")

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

    /** An account no organisation added is refused before it is signed in or made (see SignInList). */
    private suspend fun refused(email: String): AuthResult? =
        if (signInList.allowed(email)) null else AuthResult.Problem(R.string.signed_out_not_registered, listOf(email.trim().lowercase()))


    fun current(): SignedInPerson? = auth.currentUser?.toPerson()

    /** Calls [onChange] now and whenever someone signs in or out. Returns a function that stops it. */
    fun watch(onChange: (SignedInPerson?) -> Unit): () -> Unit {
        val listener = FirebaseAuth.AuthStateListener { onChange(it.currentUser?.toPerson()) }
        auth.addAuthStateListener(listener)
        return { auth.removeAuthStateListener(listener) }
    }

    /** Shows Google's account picker, then signs in with the chosen account. */
    suspend fun signInWithGoogle(activity: Activity, webClientId: String): AuthResult = attempt {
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
        refused(google.id)?.let { problem ->
            // Forgets the choice, so the next try asks which account to use.
            runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
            return@attempt problem
        }
        auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        AuthResult.Done
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult = attempt {
        refused(SignInInput.cleanEmail(email))?.let { return@attempt it }
        auth.signInWithEmailAndPassword(SignInInput.cleanEmail(email), password).await()
        AuthResult.Done
    }

    /** Creates the account and sends the confirmation email straight away. */
    suspend fun createAccount(email: String, password: String): AuthResult = attempt {
        refused(SignInInput.cleanEmail(email))?.let { return@attempt it }
        val result = auth.createUserWithEmailAndPassword(SignInInput.cleanEmail(email), password).await()
        result.user?.sendEmailVerification()?.await()
        AuthResult.Done
    }

    suspend fun resendConfirmation(): AuthResult = attempt {
        auth.currentUser?.sendEmailVerification()?.await()
        AuthResult.Done
    }

    /** After the person taps the link in the email: refreshes the account so the app sees it. */
    suspend fun refresh(): AuthResult = attempt {
        val user = auth.currentUser
        user?.reload()?.await()
        // The database rules read "email confirmed" from the sign-in token, which still says "no"
        // until it is renewed. Renew it now, or the person's organisations would be refused.
        if (user?.isEmailVerified == true) user.getIdToken(true).await()
        AuthResult.Done
    }

    suspend fun sendPasswordReset(email: String): AuthResult = attempt {
        auth.sendPasswordResetEmail(SignInInput.cleanEmail(email)).await()
        AuthResult.Done
    }

    suspend fun signOut(activity: Activity) {
        // This phone stops getting the person's notifications (done while still signed in).
        mv.mns.ngo.data.Push.forget()
        auth.signOut()
        // Also forgets the Google account choice, so the next sign-in asks which account to use.
        runCatching { CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest()) }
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
        uid = uid
    )

    companion object {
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
