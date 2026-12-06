package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityColumns
import mv.mns.ngo.data.ActivityImport
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.Table
import mv.mns.ngo.data.shownLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The same activities file imported again with a few rows added (owner, 2026-11-15: 61 recorded, a few more to add):
 * the recorded ones are left out and said so; only the new ones are imported.
 */
class ActivityImportAgainTest {
    private val columns = ActivityColumns(setOf("date"), setOf("kind"), setOf("involvement"), setOf("partners"), setOf("place"),
        setOf("members"), setOf("guests"), setOf("series"), setOf("title"), setOf("notes"),
        mapOf("meeting" to "@meeting", "workshop" to "@workshop"), emptyMap())
    private val recorded = listOf(
        Activity("a1", "2026-10-01", "@meeting", Activity.HELD, title = "Board meeting"),
        Activity("a2", "2026-10-05", "@workshop", Activity.HELD, place = "Hithadhoo"))

    private fun check(text: String, existing: List<Activity> = recorded) =
        ActivityImport.check(ActivitySettings(), Table.parse(text), emptyList<Person>(), columns, existing = existing)

    @Test
    fun recordedRowsAreLeftOut_onlyTheNewOneIsReady() {
        val c = check("Date,Kind,Title,Place\n2026-10-01,Meeting,board  MEETING,\n2026-10-05,Workshop,,Hithadhoo\n2026-11-10,Workshop,Braille class,Feydhoo")
        assertEquals(listOf(2, 3), c.already)
        assertEquals(listOf("Braille class"), c.ready.map { it.activity.title })
        assertTrue(c.problems.isEmpty())
    }

    @Test
    fun aRecordedRow_withAMemberNoLongerFound_raisesNoProblem() {
        val c = check("Date,Kind,Title,Members\n2026-10-01,Meeting,Board meeting,Someone gone")
        assertEquals(listOf(2), c.already)
        assertTrue(c.problems.isEmpty())
    }

    @Test
    fun anotherDayOrKind_isNew_theSameDayAndKindUnderAnotherTitle_isAsked() {
        val c = check("Date,Kind,Title,Place\n2026-10-02,Meeting,Board meeting,\n2026-10-01,Workshop,Board meeting,\n2026-10-05,Workshop,,Feydhoo")
        assertTrue(c.already.isEmpty())
        assertEquals(2, c.ready.size)
        // Owner, 2026-12-06: the same day and kind, written otherwise, may be the one recorded: left out unless ticked.
        assertEquals(listOf(4), c.maybe.map { it.line })
        val chosen = ActivityImport.check(ActivitySettings(), Table.parse("Date,Kind,Title,Place\n2026-10-05,Workshop,,Feydhoo"),
            emptyList<Person>(), columns, existing = recorded, includeMaybe = setOf(2))
        assertEquals(listOf(2), chosen.ready.map { it.line })
    }

    @Test
    fun aTitleCorrectedInTheApp_isNotImportedTwice() {
        val corrected = listOf(Activity("v", "2026-01-13", "@workshop", Activity.TOOK_PART, title = "Launch of Male' City's Voluntary Local Review"))
        val c = check("Date,Kind,Title\n2026-01-13,Workshop,VLR launching", existing = corrected)
        assertTrue(c.ready.isEmpty())
        assertEquals("Launch of Male' City's Voluntary Local Review", c.maybe.single().recorded)
    }

    @Test
    fun guestsFoundInPeopleAreLinked_namesakesStayNames() {
        val sofaa = mv.mns.ngo.data.ActivityMember("p1", "Aminath Sofaa") to "Guests, Paid or paying"
        val ali1 = mv.mns.ngo.data.ActivityMember("p2", "Ali") to "Volunteers"
        val ali2 = mv.mns.ngo.data.ActivityMember("p3", "Ali") to "Guests"
        val c = ActivityImport.check(ActivitySettings(), Table.parse("Date,Kind,Title,Guests\n2026-11-12,Meeting,Talk,aminath sofaa; Ali; Hafsee"),
            emptyList<Person>(), columns, existing = emptyList(), people = listOf(sofaa, ali1, ali2))
        val a = c.ready.single()
        assertEquals(listOf("p1"), a.activity.people.map { it.id })
        assertEquals(listOf("Ali", "Hafsee"), a.activity.guests)
        assertEquals(listOf("Ali"), a.sameNamed)
        assertEquals(listOf(2 to "Aminath Sofaa (Guests, Paid or paying)"), c.linkedGuests)
    }

    @Test
    fun twoAlikeRowsAndOneRecorded_oneIsNew() {
        val c = check("Date,Kind,Title\n2026-10-01,Meeting,Board meeting\n2026-10-01,Meeting,Board meeting")
        assertEquals(listOf(2), c.already)
        assertEquals(listOf(3), c.ready.map { it.line })
    }

    @Test
    fun emptyRowsAreSkipped() {
        val c = check("Date,Kind,Title\n2026-11-10,Meeting,Planning\n,,\n", existing = emptyList())
        assertEquals(1, c.ready.size)
        assertTrue(c.problems.isEmpty())
    }

    @Test
    fun aPartnersNameWithCommas_staysOnePartner_severalAreSeparatedBySemicolons() {
        assertEquals(listOf("Ministry of Health, Family and Welfare"), ActivityImport.partners("Ministry of Health, Family and Welfare."))
        assertEquals(listOf("UNDP", "Ministry of Health, Family and Welfare"), ActivityImport.partners(" UNDP ; Ministry of Health, Family and Welfare"))
    }

    @Test
    fun rowNumbersAreSaidInRuns() {
        assertEquals("2 to 62, 64, 70 to 71", shownLines(listOf(70, 2) + (3..62) + listOf(64, 71)) { a, b -> "$a to $b" })
    }
}
