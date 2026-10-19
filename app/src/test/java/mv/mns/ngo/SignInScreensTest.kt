package mv.mns.ngo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
    val compose = createComposeRule()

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
                        onCreateAccount = { e, p -> calls += "create:$e:$p" },
                        onForgotPassword = { e -> calls += "reset:$e" }
                    )
                }
            }
        }
    }

    // A field is found by the name TalkBack hears (its label, then what was typed).
    private fun field(label: String) =
        compose.onNode(hasSetTextAction() and hasContentDescription(label, substring = true)).performScrollTo()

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
        tap("New here? Create an account")
        compose.onNode(hasText("Create an account with your email") and isHeading).assertExists()
    }

    // TalkBack reads an edit field's own description, not the label text drawn next to it, so the
    // field itself must carry its label (and, once typed, the value, but never the password).
    private fun fieldNamed(description: String) =
        compose.onNode(hasSetTextAction() and hasContentDescription(description), useUnmergedTree = true)

    @Test
    fun fieldsTellTalkBackWhatTheyAreFor() {
        showSignIn()
        fieldNamed("Email").assertExists()
        fieldNamed("Password").assertExists()
        field("Email").performTextInput("aminath@bvism.mv")
        field("Password").performTextInput("secret12")
        fieldNamed("Email, aminath@bvism.mv").assertExists()
        fieldNamed("Password").assertExists()
        compose.onNode(hasContentDescription("secret12", substring = true), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun fieldsKeepTheirNameWhenHandedToTalkBack() {
        showSignIn()
        // Android drops a field's name if the field merges inner parts (as Material's labelled
        // field does). This is the exact condition it checks, so the name always reaches TalkBack.
        for (name in listOf("Email", "Password")) {
            val node = fieldNamed(name).fetchSemanticsNode()
            assertTrue("$name field has inner parts", !node.config.isMergingSemanticsOfDescendants || node.children.isEmpty())
        }
    }

    @Test
    fun showPasswordIsItsOwnButton() {
        showSignIn()
        tap("Show password")
        compose.onNode(hasText("Hide password") and hasClickAction()).assertExists()
    }

    @Test
    fun emptyFormExplainsTheProblemAndSendsNothing() {
        showSignIn()
        tap("Sign in")
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Please enter your email.")).assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun validEmailAndPasswordSignIn() {
        showSignIn()
        field("Email").performTextInput("aminath@bvism.mv")
        field("Password").performTextInput("secret12")
        tap("Sign in")
        assertEquals(listOf("signIn:aminath@bvism.mv:secret12"), calls)
    }

    @Test
    fun newAccountNeedsALongerPassword() {
        showSignIn()
        tap("New here? Create an account")
        field("Email").performTextInput("aminath@bvism.mv")
        field("Choose a password (at least 8 characters)").performTextInput("short")
        tap("Create account")
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Please use at least 8 characters.")).assertExists()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun forgotPasswordUsesTheTypedEmail() {
        showSignIn()
        field("Email").performTextInput("aminath@bvism.mv")
        tap("Forgot your password?")
        assertEquals(listOf("reset:aminath@bvism.mv"), calls)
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
