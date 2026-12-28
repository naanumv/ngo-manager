package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.home.PrivacyPage
import mv.mns.ngo.ui.home.SettingsSectionsPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings as a page of sections (owner, 2026-12-28): the language right there, privacy and the password together. */
@RunWith(RobolectricTestRunner::class)
class SettingsSectionsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun eachSectionIsOneTapAway() {
        var opened = ""
        compose.setContent { NgoTheme { SettingsSectionsPage(withHome = true, withPrivacy = true, returnTo = null, onOpen = { opened = it }, onBack = {}) } }
        val rows = compose.classicRows().map { it.substringBefore(".") }
        assertEquals(listOf("Appearance", "Accessibility", "Notifications"), rows.take(3))
        assertTrue(rows.toString(), "Privacy and security" in rows)
        compose.tapRow("Privacy and security")
        assertEquals("privacy", opened)
    }

    @Test
    fun privacyHoldsHowOneSignsInAndThePassword() {
        val person = mv.mns.ngo.auth.SignedInPerson("x@bvism.mv", "Naanu", emailConfirmed = true, withGoogle = true, withPassword = true)
        compose.setContent { NgoTheme { PrivacyPage(person, onPasswordLink = { mv.mns.ngo.auth.AuthResult.Done }, messagesIn = null, onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), "Change your password" in rows)
        assertTrue(rows.toString(), rows.indexOf("Signing in") < rows.indexOf("Change your password"))
    }
}
