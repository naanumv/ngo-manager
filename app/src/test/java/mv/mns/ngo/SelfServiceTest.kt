package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.ChangeRequest
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.SelfChanges
import mv.mns.ngo.ui.members.MemberEditScreen
import mv.mns.ngo.ui.members.RequestsScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Members suggest changes to their own details; someone responsible approves or rejects them. */
@RunWith(RobolectricTestRunner::class)
class SelfServiceTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val phone = FormField("phone", "Phone", FieldType.Phone)
    private val email = FormField("email", "Email", FieldType.Email)
    private val form = MemberForm(listOf(phone, email))
    private val aminath = Person("p1", "Aminath Ali")
    private val before = mapOf<String, Any>("phone" to "7771234", "email" to "aminath@b.mv")

    @Test
    fun onlyWhatChangedIsSuggested_andAClearedAnswerIsSaidAsRemoved() {
        assertEquals(mapOf("phone" to "7779999"), SelfChanges.between(form, "Aminath Ali", "Aminath Ali", before, mapOf("phone" to "7779999", "email" to "aminath@b.mv")))
        assertEquals(mapOf("@name" to "Aminath A. Ali", "email" to ""),
            SelfChanges.between(form, "Aminath Ali", "Aminath A. Ali", before, mapOf("phone" to "7771234", "email" to "")))
    }

    @Test
    fun theMemberFormSendsForApproval_withoutTheActiveCheckbox() {
        var sent: Map<String, Any?>? = null
        compose.setContent {
            NgoTheme {
                MemberEditScreen(form, aminath, before, busy = false, notice = null, selfService = true,
                    onSave = { _, _, answers, _ -> sent = answers }, onCancel = {})
            }
        }
        compose.onNodeWithText("Active member").assertDoesNotExist()
        compose.type("Phone", "7779999")
        compose.onNode(hasText("Send for approval") and hasClickAction()).performScrollTo().performClick()
        assertEquals("7779999", sent?.get("phone"))
    }

    @Test
    fun eachSuggestionSaysWhatChangesAndCanBeApproved() {
        val request = ChangeRequest("r1", "p1", "Aminath Ali", "aminath@b.mv", mapOf("phone" to "7779999"), ChangeRequest.WAITING, null)
        val decided = mutableListOf<Boolean>()
        compose.setContent {
            NgoTheme { RequestsScreen(form, listOf(Triple(request, aminath, before)), busy = false, notice = null, onDecide = { _, ok -> decided += ok }, onBack = {}) }
        }
        compose.onNodeWithText("Phone: 7771234 → 7779999").assertExists()
        compose.onNodeWithText("Asked by aminath@b.mv").assertExists()
        compose.onNode(hasText("Approve for Aminath Ali") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf(true), decided)
    }
}
