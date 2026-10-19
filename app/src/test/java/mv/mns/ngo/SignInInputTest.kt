package mv.mns.ngo

import com.google.firebase.FirebaseNetworkException
import mv.mns.ngo.auth.Auth
import mv.mns.ngo.auth.SignInInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric, because Firebase's error types use Android classes when they are created.
@RunWith(RobolectricTestRunner::class)
class SignInInputTest {

    @Test
    fun emailChecks() {
        assertEquals(R.string.error_email_missing, SignInInput.emailProblem("   "))
        assertEquals(R.string.error_email_invalid, SignInInput.emailProblem("aminath"))
        assertEquals(R.string.error_email_invalid, SignInInput.emailProblem("a b@x.mv"))
        assertNull(SignInInput.emailProblem(" aminath@bvism.mv "))
    }

    @Test
    fun spacesAroundTheEmailAreRemoved() {
        assertEquals("aminath@bvism.mv", SignInInput.cleanEmail("  aminath@bvism.mv "))
    }

    @Test
    fun signInAcceptsAnyExistingPassword() {
        assertEquals(R.string.error_password_missing, SignInInput.passwordProblem(""))
        assertNull(SignInInput.passwordProblem("abc"))
    }

    @Test
    fun newPasswordsNeedEightCharacters() {
        assertEquals(R.string.error_password_short, SignInInput.newPasswordProblem("1234567"))
        assertNull(SignInInput.newPasswordProblem("12345678"))
    }

    @Test
    fun technicalErrorsBecomePlainSentences() {
        assertEquals(R.string.error_no_internet, Auth.messageFor(FirebaseNetworkException("offline")))
        assertEquals(R.string.error_something_went_wrong, Auth.messageFor(IllegalStateException("x")))
    }
}
