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
import org.junit.Assert.assertTrue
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

    /** The designer offers the band's place, never a sensitive answer, and says whether everything fits. */
    @Test
    fun designingTheCard_layout_noSensitiveAnswers_andWhetherItFits() {
        val health = FormField("h", "Health", FieldType.Text, sensitive = true)
        val island = FormField("is", "Island", FieldType.Text, inList = true)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.members.MemberCardDesignPage("BVISM", MemberForm(listOf(number, island, health), numberField = "no"),
            OrgLook(), busy = false, notice = null, onSave = {}, onBack = {}) } }
        compose.onNodeWithText("Everything chosen fits on the card.").assertExists()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Where your name and logo go: Across the top")).assertExists()
        compose.onNodeWithText("Sensitive answers, such as health details, are never put on the card.").assertExists()
        compose.onNode(hasText("Health") and hasClickAction()).assertDoesNotExist()
    }

    private fun eight(answer: String) = (1..8).map { "Question $it" to answer }

    /** Owner, 2026-12-21: "only 4 fields". Eight answers, the photo and a bottom line all fit, in either layout. */
    @Test
    fun theCardFitsItself_eightAnswers_photo_andALine_inBothLayouts() {
        val photo = java.io.ByteArrayOutputStream().also {
            android.graphics.Bitmap.createBitmap(10, 10, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(120, 140, 160)) }.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        for (side in listOf(false, true)) {
            val card = MemberCardWords("Blind and Visually Impaired Society of Maldives", "Aishath Ali", "214", "2019", "Current member",
                title = "Membership card", details = eight("Hithadhoo, Addu City"), validUntil = "31 Dec 2026",
                back = "If found, please return to the office.", photo = photo, side = side)
            val lines = listOf("Member No. 214", "Member since 2019", "Valid until 31 Dec 2026")
            assertEquals("side=$side", 0, mv.mns.ngo.ui.members.memberCardLeftOut(card, OrgLook(), lines[0], lines[1], lines[2]))
            val picture = memberCardPicture(card, OrgLook(), lines[0], lines[1], lines[2])
            assertEquals(1012, picture.width)
            assertTrue("side=$side ${picture.height}", picture.height in 639..1012)
            java.io.File("build/shots").mkdirs()
            java.io.FileOutputStream("build/shots/member-card-eight-${if (side) "side" else "top"}.png").use { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        // A card with little on it keeps a bank card's shape.
        assertEquals(638, memberCardPicture(MemberCardWords("BVISM", "Aishath Ali", "214", "2019", "Current member"), OrgLook(), "Member No. 214", "Member since 2019").height)
    }

    /** What truly cannot fit is counted, so the designer warns instead of the card quietly losing a line. */
    @Test
    fun whatCannotFit_isCounted() {
        val long = "A very long answer that keeps going and going so that it needs two whole lines on the card at any size"
        val card = MemberCardWords("BVISM", "Aishath Ali", "214", "2019", "Current member", details = eight(long) + eight(long),
            back = "If found, please return to the office. Thank you for helping one of our members get it back.")
        assertEquals(true, mv.mns.ngo.ui.members.memberCardLeftOut(card, OrgLook(), "Member No. 214", "Member since 2019") > 0)
    }

    /** A sensitive answer (health) is never put on a card, even if an older design chose it. */
    @Test
    fun aSensitiveAnswer_isNeverOnTheCard() {
        val health = FormField("h", "Health", FieldType.Text, sensitive = true)
        val island = FormField("is", "Island", FieldType.Text, inList = true)
        val f = MemberForm(listOf(number, island, health), numberField = "no", card = mv.mns.ngo.data.MemberCardDesign(fields = listOf("is", "h")))
        var card: MemberCardWords? = null
        compose.setContent { NgoTheme { card = mv.mns.ngo.ui.members.memberCardOf("BVISM", aishath, mapOf("is" to "Hithadhoo", "h" to "Asthma"), f) } }
        compose.waitForIdle()
        assertEquals(listOf("Island" to "Hithadhoo"), card!!.details)
    }

    @Test
    fun theLayoutIsKept_andOnlyKnownLayouts() {
        val d = mv.mns.ngo.data.MemberCardDesign(layout = mv.mns.ngo.data.MemberCardDesign.SIDE)
        assertEquals(d, mv.mns.ngo.data.MemberCardDesign.read(d.stored()))
        assertEquals("", mv.mns.ngo.data.MemberCardDesign.read(mapOf("layout" to "diagonal")).layout)
    }

    /** A private answer on the card is known, so sharing asks first (reviewer, 2026-12-21). */
    @Test
    fun privateAnswersOnTheCard_areKnownBeforeSharing() {
        val island = FormField("is", "Island", FieldType.Text, inList = true)
        val idCard = FormField("id", "ID card number", FieldType.Text)
        val f = MemberForm(listOf(number, island, idCard), numberField = "no", card = mv.mns.ngo.data.MemberCardDesign(fields = listOf("is", "id")))
        var card: MemberCardWords? = null
        compose.setContent { NgoTheme { card = mv.mns.ngo.ui.members.memberCardOf("BVISM", aishath, mapOf("is" to "Hithadhoo", "id" to "A123456"), f) } }
        compose.waitForIdle()
        assertEquals(listOf("ID card number"), card!!.privateShown)
    }

    /** Reviewer, 2026-12-21: long names, long addresses, English and Thaana together, at a readable size. */
    @Test
    fun longNames_longAddresses_andThaana_fitAtAReadableSize() {
        val card = MemberCardWords("ބީވިސަމް - Blind and Visually Impaired Society of Maldives", "Aishath Mohamed Ibrahim Didi Hithadhoo",
            "1214", "2019", "Current member", title = "Membership card",
            details = listOf("Address" to "Maavaidhoo, Magu 12, Hithadhoo, Addu City, Maldives", "ރަށް" to "ހިތަދޫ، އައްޑޫ",
                "Phone" to "7771234", "Blood group" to "O+", "Emergency contact" to "Mohamed Ibrahim, 7779876", "Atoll" to "Seenu"),
            validUntil = "31 Dec 2026", back = "If found, please return to the BVISM office in Hithadhoo.")
        assertEquals(0, mv.mns.ngo.ui.members.memberCardLeftOut(card, OrgLook(), "Member No. 1214", "Member since 2019", "Valid until 31 Dec 2026"))
        val picture = memberCardPicture(card, OrgLook(), "Member No. 1214", "Member since 2019", "Valid until 31 Dec 2026")
        assertTrue(picture.height <= 1012)
        java.io.FileOutputStream("build/shots/member-card-long-thaana.png").use { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
