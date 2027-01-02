package mv.mns.ngo

import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingsImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Past meetings from old minutes sheets (owner, 2026-11-08): split, matched and built as the app keeps them. */
class MeetingsImportTest {

    @Test
    fun numberedTextBecomesItems_andANumberInsideAnItemStaysInIt() {
        val agenda = "Agenda. 1: Annual meeting and the committee's 6. Vana dhauru meeting dates. 2: Budget for the annual meeting."
        assertEquals(listOf("Annual meeting and the committee's 6. Vana dhauru meeting dates.", "Budget for the annual meeting."),
            MeetingsImport.numbered(agenda))
        // Times inside an item do not split it; text without numbers is one item per line.
        assertEquals(listOf("Meeting on 13 Feb at 20:45 3: no"), MeetingsImport.numbered("1: Meeting on 13 Feb at 20:45 3: no"))
        assertEquals(listOf("First", "Second"), MeetingsImport.numbered("First\nSecond"))
        assertEquals(emptyList<String>(), MeetingsImport.numbered("  "))
    }

    @Test
    fun whoProposedAndSecondedIsTakenFromTheWords() {
        assertEquals("Mohamed Saddam" to "Ahmed Nasheed",
            MeetingsImport.proposers("40000 ge budget eh Faas kurevuneve. Mi hushaaelhumaki (Mohamed Saddam) husha alha (Ahmed Nasheed) thaaeedhu"))
        assertEquals("Ali" to "Aminath", MeetingsImport.proposers("Budget passed, proposed by Ali, seconded by Aminath."))
        assertEquals("" to "", MeetingsImport.proposers("Budget passed."))
    }

    @Test
    fun timesAreReadInEveryUsualWay() {
        assertEquals("16:41", MeetingsImport.time("4:41:00 PM"))
        assertEquals("09:05", MeetingsImport.time("9.05 am"))
        assertEquals("16:41", MeetingsImport.time("16:41"))
        assertEquals("12:00", MeetingsImport.time("0.5"))
        assertEquals(null, MeetingsImport.time("evening"))
    }

    @Test
    fun aRowBecomesAnApprovedPastMeeting_peopleMatchedOrKeptByName() {
        val people = listOf("m:1" to "Hussain Shareef", "m:2" to "Ali Sameem")
        val table = listOf(
            listOf("Timestamp", "Date", "Start time", "End time", "Present", "Agenda", "Decisions", "Remarks"),
            listOf("4/8/2025", "27/01/2025", "4:41:00 PM", "5:03:00 PM", "Hussain Shareef, ali  sameem, Ahmed Fayaz",
                "1: AGM date. 2: AGM budget.", "1: AGM on 13 Feb. 2: Budget 40,000 passed. Mi hushaaelhumaki (Ali Sameem) husha alha (Hussain Shareef)", "x"),
            listOf("", "not a date", "", "", "", "", "", ""),
            listOf("", "13/02/2025", "1:12 PM", "", "Ali Sameem", "", "1: Report passed.", ""))
        var n = 0
        val existing = listOf(Meeting("old", "2025-02-13", time = "13:12"))
        val c = MeetingsImport.check(table, people, existing, "i1", "2026-11-08", Meeting.EVERYONE, newId = { "new${n++}" })
        // The unknown column is for the person to match; the form's timestamp is left out on its own.
        assertEquals(listOf("Remarks"), c.unknownColumns)
        assertEquals(listOf(3), c.problems.map { it.line })
        assertEquals(listOf(4), c.duplicates)
        val row = c.ready.single()
        val m = row.meeting
        assertEquals("2025-01-27", m.date)
        assertEquals("16:41", m.time)
        assertEquals("17:03", m.endTime)
        assertEquals(listOf("m:1", "m:2", "Ahmed Fayaz"), m.present)
        assertEquals(listOf("Ahmed Fayaz"), row.notInGroup)
        // Someone kept by name was there too: never more present than counted (reviewer, build 306: "Present: 6 of 4").
        assertEquals(3, m.total)
        assertEquals(listOf("AGM date.", "AGM budget."), m.agenda)
        assertEquals(1, m.decisions[1].agendaItem)
        assertEquals("Ali Sameem", m.decisions[1].proposedBy)
        assertEquals("Hussain Shareef", m.decisions[1].secondedBy)
        assertTrue(m.imported && m.held && m.approved && m.official)
        assertEquals("i1", m.importId)
        assertTrue(m.recordedAs.contains("Start time: 4:41:00 PM"))
        assertTrue(m.recordedAs.none { it.startsWith("Timestamp") })
        // Matched by the person, the column is read: "Remarks" left out.
        assertEquals(emptyList<String>(), MeetingsImport.check(table, people, existing, "i1", "2026-11-08", Meeting.EVERYONE, newId = { "x" },
            columns = mapOf("remarks" to "")).unknownColumns)
        // Kept when saved and read back.
        assertEquals(m, mv.mns.ngo.data.MeetingsSource.read(m.id, mv.mns.ngo.data.MeetingsSource.write(m)))
        // Imports done, newest first, undone together.
        assertEquals(listOf("i1"), MeetingsImport.batches(listOf(m, existing.single())).map { it.first })
    }

    @Test
    fun meetingsExportedComeBackWithTheirAgendaDecisionsAndPeople() {
        val people = listOf("m:1" to "Hussain Shareef", "m:2" to "Ali Sameem")
        val held = Meeting("a", "2025-01-27", time = "16:41", endTime = "17:03", number = "2025/01", chair = "Hussain Shareef",
            present = listOf("m:1", "m:2", "Ahmed Fayaz"), agenda = listOf("AGM date.", "AGM budget."), minutes = "Closed at 5.",
            decisions = listOf(Decision("d1", "AGM on 13 Feb.", agendaItem = 0),
                Decision("d2", "Budget 40,000 passed.", agendaItem = 1, proposedBy = "Ali Sameem", secondedBy = "Hussain Shareef")))
        val planned = Meeting("b", "2025-03-01", held = false, agenda = listOf("Not yet"))
        val file = MeetingsImport.asFile(listOf(planned, held)) { key -> people.firstOrNull { it.first == key }?.second ?: key }
        assertEquals(2, file.size)
        val back = MeetingsImport.check(file, people, emptyList(), "i", "2026-11-12", Meeting.EVERYONE, newId = { "x" })
        assertEquals(emptyList<Any>(), back.problems + back.unknownColumns)
        val m = back.ready.single().meeting
        assertEquals(listOf(held.date, held.time, held.endTime, held.number, held.chair, held.minutes), listOf(m.date, m.time, m.endTime, m.number, m.chair, m.minutes))
        assertEquals(held.present, m.present)
        assertEquals(held.agenda, m.agenda)
        assertEquals(listOf(0, 1), m.decisions.map { it.agendaItem })
        assertEquals("Ali Sameem" to "Hussain Shareef", m.decisions[1].proposedBy to m.decisions[1].secondedBy)
        assertEquals("AGM on 13 Feb.", m.decisions[0].text)
        // Already in the group: not brought in twice.
        assertEquals(listOf(2), MeetingsImport.check(file, people, listOf(held), "i", "2026-11-12", Meeting.EVERYONE, newId = { "x" }).duplicates)
    }

    @Test
    fun aCloseSpellingIsTakenAndOthersAreAsked() {
        // Owner's 2026/02 import: "Sibugathullah Ahmed" came in as typed text though he is in the committee.
        val people = listOf("m:1" to "Sibugathulla Ahmed", "m:2" to "Shafiya Hussain", "m:3" to "Mohamed Saddam", "m:4" to "Hussain Shareef")
        val table = listOf(listOf("Date", "Present", "Apologies"),
            listOf("05/01/2026", "Hussain Shareef, Sibugathullah Ahmed, Visitor Ali", "Shafiyya Hussain"))
        val c = MeetingsImport.check(table, people, emptyList(), "i", "2026-12-29", Meeting.EVERYONE, newId = { "n" })
        assertEquals(listOf("Sibugathullah Ahmed" to "m:1", "Visitor Ali" to null, "Shafiyya Hussain" to "m:2"), c.who)
        assertEquals(listOf("m:4", "m:1", "Visitor Ali"), c.ready.single().meeting.present)
        assertEquals(listOf("m:2"), c.ready.single().meeting.apologies)
        assertEquals(listOf("Visitor Ali"), c.ready.single().notInGroup)
        // The person corrects a guess and keeps another as written.
        val chosen = MeetingsImport.check(table, people, emptyList(), "i", "2026-12-29", Meeting.EVERYONE, newId = { "n" },
            chosen = mapOf("sibugathullah ahmed" to MeetingsImport.AS_WRITTEN, "visitor ali" to "m:3"))
        assertEquals(listOf("m:4", "Sibugathullah Ahmed", "m:3"), chosen.ready.single().meeting.present)
        assertEquals(listOf("Sibugathullah Ahmed"), chosen.ready.single().notInGroup)
    }

    @Test
    fun theChairIsWrittenAsThePersonTheAppKnows() {
        // Owner, 2026-12-30: the meeting page showed the chair as the sheet spelt it, the minutes the right name.
        val people = listOf("m:1" to "Hussain Shareef", "m:2" to "Aminath Ali")
        val table = listOf(listOf("Date", "Chaired by", "Present"), listOf("19/01/2026", "Husain Shareef", "Husain Shareef, Aminath Ali"))
        val c = MeetingsImport.check(table, people, emptyList(), "i", "2026-12-29", Meeting.EVERYONE, newId = { "n" })
        assertEquals("Hussain Shareef", c.ready.single().meeting.chair)
        // Kept as written when the person says it is no one of the committee.
        val kept = MeetingsImport.check(table, people, emptyList(), "i", "2026-12-29", Meeting.EVERYONE, newId = { "n" },
            chosen = mapOf(MeetingsImport.simple("Husain Shareef") to MeetingsImport.AS_WRITTEN))
        assertEquals("Husain Shareef", kept.ready.single().meeting.chair)
    }

    @Test
    fun attendanceIsCountedOutOfTheCommitteeNotOnlyThoseWhoCame() {
        // Owner, 2026-12-29: board meeting 2026/02 read "7 of 7" in the report for a committee of 11.
        val people = (1..11).map { "m:$it" to "Member $it" }
        val table = listOf(listOf("Date", "Present", "Apologies"), listOf("24/01/2026", (1..7).joinToString(", ") { "Member $it" }, "Member 8"))
        val c = MeetingsImport.check(table, people, emptyList(), "i", "2026-12-29", Meeting.EVERYONE, newId = { "n" })
        assertEquals(7, c.ready.single().meeting.present.size)
        assertEquals(11, c.ready.single().meeting.total)
        // Counted from who was in it that day, as the committee's records say.
        val then = MeetingsImport.check(table, people, emptyList(), "i", "2026-12-29", Meeting.EVERYONE, newId = { "n" },
            membersOn = { date, marked -> if (date == "2026-01-24" && "m:8" in marked) 10 else 0 })
        assertEquals(10, then.ready.single().meeting.total)
    }

    @Test
    fun aDayStillToComeIsAMistakeInTheSheet_notAMeetingHeld() {
        val table = listOf(listOf("Date", "Present"), listOf("08/01/2027", "Ali Sameem"), listOf("08/01/2026", "Ali Sameem"))
        val c = MeetingsImport.check(table, listOf("m:2" to "Ali Sameem"), emptyList(), "i", "2026-12-31", Meeting.EVERYONE, newId = { "x" })
        assertEquals(listOf(2), c.problems.map { it.line })
        assertEquals(mv.mns.ngo.R.string.meetings_import_problem_later, c.problems.single().message)
        assertEquals(listOf("2026-01-08"), c.ready.map { it.meeting.date })
    }
}
