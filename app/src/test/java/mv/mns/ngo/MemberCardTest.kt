package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.OrgLook
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.members.CheckMemberPage
import mv.mns.ngo.ui.members.MemberCardWords
import mv.mns.ngo.ui.members.memberCardPicture
import mv.mns.ngo.ui.members.membersFor
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The member card (owner, 2026-12-18): read aloud as one line, drawn as a card, and checked by number or name. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MemberCardTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val number = FormField("no", "Member number", FieldType.Text, inList = true)
    private val form = MemberForm(listOf(number), numberField = "no")
    private val aishath = Person("m1", "Aishath Ali", listValues = mapOf("no" to "214"), joinedOn = "2019")
    private val hassan = Person("m2", "Hassan Ali", current = false, listValues = mapOf("no" to "88"))

    @Test
    fun aCardIsSaidAsOneLine_withoutWhatIsNotKnown() {
        val card = MemberCardWords("BVISM", "Aishath Ali", "214", "2019", "Current member")
        assertEquals("Aishath Ali, member 214, since 2019, Current member.", card.spoken({ "member $it" }, { "since $it" }))
        assertEquals("Hassan Ali, Former member.", MemberCardWords("BVISM", "Hassan Ali", null, null, "Former member").spoken({ it }, { it }))
    }

    @Test
    fun aCardIsDrawnTheSizeOfABankCard_inTheOrganisationsColours() {
        val look = OrgLook(main = 0xFF087F80.toInt())
        val picture = memberCardPicture(MemberCardWords("BVISM", "Aishath Ali", "214", null, "Current member"), look, "Member No. 214", null)
        assertEquals(1012, picture.width)
        assertEquals(638, picture.height)
        assertEquals(look.main, picture.getPixel(500, 20))
    }

    @Test
    fun aMemberIsFoundByTheirNumberExactly_orByTheWordsOfTheirName() {
        val numberOf = { p: Person -> p.listValues["no"] as? String }
        assertEquals(listOf(aishath), membersFor("214", listOf(aishath, hassan), numberOf))
        assertEquals(listOf(aishath, hassan), membersFor("ali", listOf(aishath, hassan), numberOf))
        assertEquals(listOf(hassan), membersFor("hassan ali", listOf(aishath, hassan), numberOf))
        assertEquals(emptyList<Person>(), membersFor("999", listOf(aishath), numberOf))
    }

    @Test
    fun checkingSaysWhoItIs_andAFormerMemberIsSaidSo() {
        compose.setContent { NgoTheme { CheckMemberPage("BVISM", listOf(aishath, hassan), form, onBack = {}) } }
        compose.type("Member number or name", "88")
        compose.onNode(hasText("Check") and hasClickAction()).performClick()
        compose.onNodeWithText("Hassan Ali, member 88, Former member.").assertExists()
        compose.type("Member number or name", "999")
        compose.onNode(hasText("Check") and hasClickAction()).performClick()
        compose.onNodeWithText("Nobody in the members list has the number or name 999.").assertExists()
    }

    @Test
    fun theOrganisationsDesign_addsItsTitle_chosenAnswers_validUntil_andALine() {
        // Owner, 2026-12-20: each organisation decides what its card shows.
        val card = MemberCardWords("BVISM", "Aishath Ali", "214", null, "Current member", title = "Membership card",
            details = listOf("Island" to "Hithadhoo"), validUntil = "31 Dec 2026", back = "If found, please return to the office.")
        assertEquals("Membership card, Aishath Ali, member 214, Island: Hithadhoo, valid until 31 Dec 2026, Current member, If found, please return to the office.",
            card.spoken({ "member $it" }, { it }, { "valid until $it" }))
        // Drawn with all of it, the same size.
        val picture = memberCardPicture(card, OrgLook(), "Member No. 214", null, "Valid until 31 Dec 2026")
        assertEquals(1012, picture.width)
    }

    @Test
    fun theDesignIsKeptWithTheForm_validUntilTheEndOfEachYear_orADate() {
        val d = mv.mns.ngo.data.MemberCardDesign("Membership card", listOf("no"), photo = true, validUntil = mv.mns.ngo.data.MemberCardDesign.END_OF_YEAR, back = "Return to the office")
        assertEquals(d, mv.mns.ngo.data.MemberCardDesign.read(d.stored()))
        assertEquals("2026-12-31", d.validOn("2026-12-20"))
        assertEquals("2027-06-30", d.copy(validUntil = "2027-06-30").validOn("2026-12-20"))
        assertEquals(null, mv.mns.ngo.data.MemberCardDesign().validOn("2026-12-20"))
        // Changing it is said in the history.
        assertEquals(listOf("@card"), MemberForm.changes(form, form.copy(card = d)))
    }

    @Test
    fun designingTheCard_noAnswerIsShownUntilChosen_aPrivateOneSaysSo() {
        val island = FormField("is", "Island", FieldType.Text, inList = true)
        val idCard = FormField("id", "ID card number", FieldType.Text)
        var saved: mv.mns.ngo.data.MemberCardDesign? = null
        compose.setContent { NgoTheme { mv.mns.ngo.ui.members.MemberCardDesignPage("BVISM", MemberForm(listOf(number, island, idCard), numberField = "no"),
            OrgLook(), busy = false, notice = null, onSave = { saved = it }, onBack = {}) } }
        compose.onNodeWithText("A private detail: everyone the card is shared with will see it.", substring = true).assertExists()
        compose.onNode(hasText("Island") and hasClickAction()).also { runCatching { it.performScrollTo() } }.performClick()
        compose.onNode(hasText("Save the card") and hasClickAction()).also { runCatching { it.performScrollTo() } }.performClick()
        assertEquals(listOf("is"), saved?.fields)
    }
}
