package mv.mns.ngo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import android.text.InputType
import androidx.activity.ComponentActivity
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.account.ConfirmEmailScreen
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.welcome.SignInSection
import mv.mns.ngo.ui.welcome.WelcomeScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Sign-in screens as TalkBack users meet them: labelled fields, spoken errors, nothing sent by mistake. */
@RunWith(RobolectricTestRunner::class)
class SignInScreensTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val calls = mutableListOf<String>()

    private fun showSignIn(busy: Boolean = false, notice: Notice? = null) {
        compose.setContent {
            NgoTheme {
                WelcomeScreen("0.1.9", "en", {}) {
                    SignInSection(
                        busy = busy,
                        notice = notice,
                        onGoogle = { calls += "google" },
                        onSignIn = { e, p -> calls += "signIn:$e:$p" },
                        onPasswordLink = { e -> calls += "link:$e" }
                    )
                }
            }
        }
    }

    // Buttons only: "Sign in" is both the section heading and the button.
    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performScrollTo().performClick()

    @Test
    fun googleIsOneTap() {
        showSignIn()
        tap("Continue with Google")
        assertEquals(listOf("google"), calls)
    }

    @Test
    fun eachPartHasItsOwnHeadingAndMakesSenseAlone() {
        showSignIn()
        compose.onNode(hasText("Sign in") and isHeading).assertExists()
        compose.onNode(hasText("Sign in with email and password") and isHeading).assertExists()
        compose.onNodeWithText("Or use your email").assertDoesNotExist()
        // Nothing is registered here: no "Create account" to mistake for registering.
        compose.onNodeWithText("Create account", substring = true).assertDoesNotExist()
    }

    @Test
    fun everyScreenReaderIsToldWhatEachFieldIsFor() {
        showSignIn()
        // The hint is the name every screen reader reads for an edit field (TalkBack, Jieshuo...).
        assertEquals("Email", compose.field("Email").forScreenReaders().hintText.toString())
        assertEquals("Password", compose.field("Password").forScreenReaders().hintText.toString())
        // The password field hides what is typed, also from screen readers.
        assertTrue(compose.field("Password").forScreenReaders().isPassword)
        compose.type("Email", "aminath@bvism.mv")
        assertEquals("aminath@bvism.mv", compose.field("Email").text.toString())
        assertEquals("Email", compose.field("Email").forScreenReaders().hintText.toString())
    }

    @Test
    fun theKeyboardSuitsEachField() {
        showSignIn()
        val email = compose.field("Email").inputType
        assertEquals(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, email and InputType.TYPE_MASK_VARIATION)
    }

    @Test
    fun showPasswordIsItsOwnButton() {
        showSignIn()
        tap("Show password")
        compose.onNode(hasText("Hide password") and hasClickAction()).assertExists()
        assertTrue(!compose.field("Password").forScreenReaders().isPassword)
    }

    @Test
    fun emptyFormExplainsTheProblemAndSendsNothing() {
        showSignIn()
        tap("Sign in")
        // Told by the field itself and by a status line that is read out when it appears.
        assertEquals("Please enter your email.", compose.field("Email").forScreenReaders().error)
        compose.onNodeWithText("Please enter your email.").assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun validEmailAndPasswordSignIn() {
        showSignIn()
        compose.type("Email", "aminath@bvism.mv")
        compose.type("Password", "secret12")
        tap("Sign in")
        assertEquals(listOf("signIn:aminath@bvism.mv:secret12"), calls)
    }

    @Test
    fun theFirstTimeAndAForgottenPasswordAreOneLink_needingOnlyTheEmail() {
        val link = "First time with this email, or forgot your password? Get a link to choose one"
        showSignIn()
        tap(link)
        assertEquals("Please enter your email.", compose.field("Email").forScreenReaders().error)
        assertEquals(emptyList<String>(), calls)
        compose.type("Email", "aminath@bvism.mv")
        tap(link)
        assertEquals(listOf("link:aminath@bvism.mv"), calls)
    }

    @Test
    fun theLinkSaysWhereItWent() {
        showSignIn(notice = Notice(R.string.password_link_sent, isError = false, args = listOf("aminath@bvism.mv")))
        compose.onNodeWithText("We have sent a link to aminath@bvism.mv", substring = true).assertExists()
    }

    @Test
    fun serverMessageIsShown() {
        showSignIn(notice = Notice(R.string.error_wrong_email_or_password))
        compose.onNodeWithText("The email or password isn't right.").assertExists()
    }

    @Test
    fun busyDisablesTheButtons() {
        showSignIn(busy = true)
        compose.onNodeWithText("Please wait…").assertExists()
        compose.onNodeWithText("Continue with Google").assertIsNotEnabled()
    }

    @Test
    fun confirmEmailScreen() {
        val person = SignedInPerson("aminath@bvism.mv", null, emailConfirmed = false)
        compose.setContent {
            NgoTheme {
                ConfirmEmailScreen(person, busy = false, notice = null,
                    onConfirmed = { calls += "confirmed" }, onResend = { calls += "resend" }, onSignOut = { calls += "out" })
            }
        }
        compose.onNode(hasText("Confirm your email") and isHeading).assertExists()
        compose.onNodeWithText("aminath@bvism.mv", substring = true).assertExists()
        tap("I have confirmed")
        tap("Send the email again")
        assertEquals(listOf("confirmed", "resend"), calls)
    }
}
