package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.data.OrgRequest
import mv.mns.ngo.data.RegisteredOrganisation
import mv.mns.ngo.ui.platform.OrgRequestsSection
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.welcome.OrgRequestAnswer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Asking to register a new organisation (owner, 2026-11-10): what the requester and the platform admin see. */
@RunWith(RobolectricTestRunner::class)
class OrgRequestsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val asked = OrgRequest("u1", "head@deaf.mv", "Deaf Society", "T/2012/01/01", "Aishath Ali", "7771234")
    private val calls = mutableListOf<String>()
    // The section sits on the platform page, which scrolls; here it is shown alone, so nothing to scroll.
    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()

    private fun showRequests(existing: List<RegisteredOrganisation> = emptyList()) = compose.setContent {
        NgoTheme {
            Column {
                OrgRequestsSection(listOf(asked), existing, busy = false, notice = null,
                    onApprove = { calls += "approve:${it.uid}" }, onDecline = { r, reason -> calls += "decline:${r.uid}:$reason" })
            }
        }
    }

    @Test
    fun theAdminSeesWhoAsksAndHowToReachThem_andApproves() {
        showRequests()
        // Read as one item: who asks, for which organisation, and how to reach them.
        compose.onNode(hasContentDescription("Deaf Society. From Aishath Ali, head@deaf.mv. Phone: 7771234", substring = true)).assertExists()
        tap("Approve and register")
        assertEquals(listOf("approve:u1"), calls)
    }

    @Test
    fun aDeclineNeedsAReason() {
        showRequests()
        tap("Decline")
        tap("Decline with this reason")
        compose.onNodeWithText("Please say why, so they can put it right.").assertExists()
        assertEquals(emptyList<String>(), calls)
        compose.type("Why it is not approved (they will read this)", "Please add the registration number.")
        tap("Decline with this reason")
        assertEquals(listOf("decline:u1:Please add the registration number."), calls)
    }

    @Test
    fun anOrganisationOfThatNameAlreadyRegisteredIsNotRegisteredTwice() {
        showRequests(existing = listOf(RegisteredOrganisation("o1", "deaf society", active = true, firstOwner = "x@y.mv")))
        tap("Approve and register")
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun theRequesterReadsWhyItWasDeclined_andCanSendItAgain() {
        compose.setContent {
            NgoTheme {
                OrgRequestAnswer(asked.copy(status = OrgRequest.DECLINED, reason = "Please add the registration number."),
                    onSendAgain = { calls += "again" }, onSignOut = {})
            }
        }
        compose.onNodeWithText("The reason given: Please add the registration number.", substring = true).assertExists()
        tap("Change it and send again")
        assertEquals(listOf("again"), calls)
    }
}
