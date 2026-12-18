package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
}
