package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Application
import mv.mns.ngo.data.Connection
import mv.mns.ngo.data.ConnectionMatch
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.ApplicationView
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.members.ApplicationScreen
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.data.ActionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A website form's answers matched to member questions, and approved as new members (owner, 2026-12-02). */
@RunWith(RobolectricTestRunner::class)
class ConnectionsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val island = FormField("island", "Island", FieldType.Choice, choices = listOf("Hithadhoo", "Male"))
    private val phone = FormField("phone", "Phone", FieldType.Text)
    private val form = MemberForm(listOf(island, phone))
    private val website = Connection("c1", "Website membership form", "https://www.example.org/api/public/forms/responses",
        mapping = mapOf("full_name" to Connection.NAME, "atoll_island" to "island", "mobile" to "phone", "notes" to Connection.NOT_USED),
        fieldsSeen = listOf("full_name", "atoll_island", "mobile", "notes", "blood_group"))
    private val received = mapOf("full_name" to "Ahmed Ali", "atoll_island" to "Hithadhoo", "mobile" to "7771234",
        "notes" to "Hi", "blood_group" to "O+")

    @Test
    fun answersAreMatchedToQuestions_nothingSentIsLost() {
        assertEquals("Ahmed Ali", ConnectionMatch.name(website, received, ""))
        val (values, unread) = ConnectionMatch.values(website, received, form)
        assertEquals(mapOf("island" to "Hithadhoo", "phone" to "7771234"), values)
        assertEquals(emptyList<String>(), unread)
        // Not matched yet (not "not used"): kept and said.
        assertEquals(mapOf("blood_group" to "O+"), ConnectionMatch.notMatched(website, received))
        assertEquals(listOf("blood_group"), website.unmatched)
        // An answer that fits no choice of its question is said, not guessed.
        assertEquals(listOf("atoll_island"), ConnectionMatch.values(website, received + ("atoll_island" to "Mars"), form).second)
        // Matching starts from the names: a name field, and a field named as a question.
        assertEquals(Connection.NAME, ConnectionMatch.guess("full_name", form))
        assertEquals("island", ConnectionMatch.guess("Island", form))
        assertNull(ConnectionMatch.guess("blood_group", form))
    }

    @Test
    fun theHelpersAnswer_saysHowTheWebsiteAnswered_andAChangeInWhatIsAskedIsChecked() {
        assertEquals(ActionResult.Done, Connection.checked("""{"added": 2, "state": "ok", "wait": 0}"""))
        assertEquals(ActionResult.Problem(R.string.connection_state_not_found), Connection.checked("""{"state": "not_found"}"""))
        // A check skipped within the minute is said, not shown as done (owner, 2026-12-02).
        assertEquals(ActionResult.Problem(R.string.connection_state_wait), Connection.checked("""{"state": "wait", "wait": 40}"""))
        assertEquals(ActionResult.Done, Connection.checked("not json"))
        assertTrue(website.asksLike(website.copy(name = "Renamed", mapping = emptyMap())))
        assertFalse(website.asksLike(website.copy(query = mapOf("form" to "membership"))))
        assertFalse(website.asksLike(website.copy(startAt = "2026-12-01")))
    }

    @Test
    fun anApplicationFromTheWebsite_isShownMatched_andApprovingOpensTheMemberFormFilledIn() {
        val a = Application("w1", "", emptyMap(), "", Application.FROM_WEBSITE, "", Application.WAITING, received = received,
            email = "p@example.com", connection = "c1", connectionName = "Website membership form", receivedOn = "2026-09-12")
        val view = ApplicationView.of(a, website, form)
        assertEquals("Ahmed Ali", view.name)
        assertEquals(mapOf<String, Any>("island" to "Hithadhoo", "phone" to "7771234"), view.values)
        // Someone already a member (the old system handled them): by the name, or by an answer no two members share.
        val ahmed = Person("m1", "ahmed  ali")
        val idForm = MemberForm(listOf(island, phone.copy(unique = true)))
        assertEquals(listOf(ahmed), ApplicationView.maybeMembers(view, form, listOf(ahmed, Person("m2", "Sara"))))
        assertEquals(listOf("m3"), ApplicationView.maybeMembers(view.copy(name = "Someone"), idForm,
            listOf(Person("m3", "Other", listValues = mapOf("phone" to "777 1234")))).map { it.id })
        var approving = false
        compose.setContent {
            NgoTheme {
                ApplicationScreen(form, a, view, listOf(ahmed), busy = false, notice = null, onApprove = { approving = true },
                    onReject = {}, onBack = {})
            }
        }
        compose.onNodeWithText("This may already be a member: ahmed  ali", substring = true).assertExists()
        compose.onNodeWithText("From Website membership form, 2026-09-12, p@example.com").assertExists()
        compose.onNodeWithText("Island: Hithadhoo. Phone: 7771234").assertExists()
        compose.onNodeWithText("Also sent, not matched to a question: blood_group: O+").assertExists()
        compose.onNodeWithText("Approve: check and add Ahmed Ali").performScrollTo().performClick()
        assertEquals(true, approving)
    }
}
