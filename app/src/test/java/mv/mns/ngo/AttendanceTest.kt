package mv.mns.ngo

import mv.mns.ngo.data.Attendance
import mv.mns.ngo.data.Attendance.Mark
import mv.mns.ngo.data.Attendance.Stint
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.PastHolder
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.data.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Who was at their group's meetings, counted fairly (owner, 2026-11-11). */
class AttendanceTest {
    private fun held(id: String, date: String, present: List<String>, apologies: List<String> = emptyList(), late: List<String> = emptyList(),
                     total: Int = 0, official: Boolean = true) =
        Meeting(id, date, held = true, present = present, apologies = apologies, late = late, total = total, official = official)

    private val stints = listOf(Stint("m:ali", "Ali"), Stint("m:aminath", "Aminath"),
        // Joined in June: the meetings before do not count against her.
        Stint("m:hawwa", "Hawwa", from = "2026-06-01"),
        // Left at the end of March.
        Stint("m:moosa", "Moosa", to = "2026-03-31"))

    private val meetings = listOf(
        held("1", "2026-02-10", listOf("m:ali", "m:aminath", "m:moosa")),
        held("2", "2026-04-12", listOf("m:aminath"), apologies = listOf("m:ali")),
        held("3", "2026-07-01", listOf("m:aminath", "m:hawwa"), late = listOf("m:hawwa")),
        held("4", "2026-08-01", listOf("m:aminath", "m:hawwa")),
        held("5", "2026-09-01", listOf("m:aminath")),
        // A working discussion and a meeting not yet held never count.
        held("6", "2026-09-05", emptyList(), official = false),
        Meeting("7", "2026-12-01", held = false))

    @Test
    fun eachPersonIsCountedOnlyWhileInTheGroup() {
        val byName = Attendance.records(stints, meetings).associateBy { it.name }
        assertEquals(listOf("Ali", "Aminath", "Hawwa", "Moosa"), Attendance.records(stints, meetings).map { it.name })
        with(byName.getValue("Hawwa")) { assertEquals(3, counted); assertEquals(2, present); assertEquals(1, late); assertEquals(67, percent) }
        with(byName.getValue("Moosa")) { assertEquals(1, counted); assertEquals(100, percent) }
        with(byName.getValue("Ali")) {
            assertEquals(5, counted); assertEquals(1, present); assertEquals(1, apologies); assertEquals(3, absent)
            assertEquals(listOf(Mark.ABSENT, Mark.ABSENT, Mark.ABSENT, Mark.APOLOGIES, Mark.PRESENT), lines.map { it.mark })
            assertEquals(4, missedInARow)
        }
    }

    @Test
    fun aMeetingThatNamesSomeoneCountsForThemEvenOutsideTheirKnownTime() {
        // Brought in from a file: Moosa is marked present after the day he is known to have left.
        val r = Attendance.record(setOf("m:moosa"), "Moosa", stints, meetings + held("8", "2026-05-01", listOf("m:moosa")))
        assertEquals(2, r.counted)
        assertEquals(2, r.present)
    }

    @Test
    fun aPersonKnownByTwoKeysIsOnePerson_withTheBestMark() {
        val r = Attendance.record(setOf("e:ali@x.mv", "m:ali"), "Ali", listOf(Stint("e:ali@x.mv", "Ali")),
            listOf(held("1", "2026-01-01", listOf("m:ali"), apologies = listOf("e:ali@x.mv"))))
        assertEquals(Mark.PRESENT, r.lines.single().mark)
    }

    @Test
    fun whatStandsOutForTheLeaders() {
        val records = Attendance.records(stints, meetings)
        val turnouts = Attendance.turnouts(stints, meetings)
        // Meeting 1: 3 of the 3 in the group that day (Hawwa had not joined); meeting 2: 1 of 2 (Moosa had left).
        assertEquals(listOf(3 to 3, 1 to 2, 2 to 3, 2 to 3, 1 to 3), turnouts.map { it.present to it.of })
        val s = Attendance.summary(records, turnouts)
        assertEquals(listOf("Aminath"), s.mostPresent.map { it.name })
        assertEquals("1", s.best?.meeting?.id)
        // 1 of 3 (33%) is lower than 1 of 2 (50%).
        assertEquals("5", s.lowest?.meeting?.id)
        assertEquals(listOf("Ali"), s.missing.map { it.name })
        // The number recorded with the meeting wins over the one worked out; never fewer than came.
        assertEquals(listOf(9, 5), Attendance.turnouts(stints, listOf(held("x", "2026-02-01", listOf("m:ali"), total = 9),
            held("y", "2026-02-02", listOf("a", "b", "c", "d", "e")))).map { it.of })
    }

    @Test
    fun withOneMeetingThereIsNoLowest_andNoOneIsMostPresentWhenNobodyCame() {
        val one = listOf(held("1", "2026-01-01", emptyList()))
        val s = Attendance.summary(Attendance.records(stints, one), Attendance.turnouts(stints, one))
        assertEquals(emptyList<Any>(), s.mostPresent)
        assertNull(s.lowest)
    }

    @Test
    fun yearsAndChoosingOne() {
        val both = meetings + held("old", "2025-11-01", listOf("m:ali"))
        assertEquals(listOf("2026", "2025"), Attendance.years(both))
        assertEquals(listOf("old"), Attendance.of(both, "2025").map { it.id })
        assertEquals(both, Attendance.of(both, ""))
    }

    @Test
    fun whoWasInAGroupAndWhen_andWhichKeysAreOnePersons() {
        val group = Group("exec", "Executive committee", orgPositions = listOf("pres"),
            people = listOf(GroupPerson("m:ali", "Ali", memberId = "ali", since = "2026-01-05"), GroupPerson("e:sara@x.mv", "Sara", email = "sara@x.mv")),
            past = listOf(PastPerson("Moosa", "moosa", null, "", "2025-01-01", "2026-03-31")))
        val holders = OfficeHolders(now = listOf(OfficeHolder("zaid@x.mv", "pres", "President", "Zaid", "zaid", since = "2026-02-01")),
            past = listOf(PastHolder("old@x.mv", "pres", "President", "Old", null, "2024-01-01", "2026-01-31")))
        // The first days recorded (Moosa's in the group, Old's in the position) only say when records began: not known.
        assertEquals(listOf(Stint("m:ali", "Ali", "2026-01-05"), Stint("e:sara@x.mv", "Sara"), Stint("m:moosa", "Moosa", "", "2026-03-31"),
            Stint("m:zaid", "Zaid", "2026-02-01"), Stint("e:old@x.mv", "Old", "", "2026-01-31")),
            Attendance.stintsOf(group, holders, null))
        assertEquals(setOf("e:sara@x.mv"), Attendance.myKeys(group, holders, "sara@x.mv", null))
        assertEquals(setOf("m:zaid"), Attendance.myKeys(group, holders, "zaid@x.mv", "zaid"))
        assertEquals(setOf("m:moosa"), Attendance.myKeys(group, holders, null, "moosa"))
        assertEquals(emptySet<String>(), Attendance.myKeys(group, holders, null, null))
    }

    @Test
    fun inAGroupOfAllMembersTheRegisterSaysWhen() {
        val assembly = Group("ga", "General Assembly", allMembers = true)
        val register = listOf(Person("a", "Aminath", joinedOn = "2021-03-01"), Person("b", "Ibrahim", current = false, leftOn = "2024-06-30"),
            // Left on a day not known: counted only where a meeting names him.
            Person("c", "Hassan", current = false))
        assertEquals(listOf(Stint("m:a", "Aminath", "2021-03-01"), Stint("m:b", "Ibrahim", "", "2024-06-30")),
            Attendance.stintsOf(assembly, OfficeHolders(), register))
        assertEquals(setOf("m:a"), Attendance.myKeys(assembly, OfficeHolders(), "a@x.mv", "a"))
    }

    @org.junit.Test
    fun aPastMeetingCountsWhoWasInTheGroupThatDay_whateverChangedSince() {
        // Reviewer, 2026-12-27: the 21 December meeting read "2 of 4", then "2 of 5" once someone was added on the 27th.
        fun key(name: String) = mv.mns.ngo.data.GroupPerson.keyFor(name.lowercase(), null, name)
        fun person(name: String, since: String = "") = mv.mns.ngo.data.GroupPerson(key(name), name, name.lowercase(), since = since)
        val group = mv.mns.ngo.data.Group("ed", "Education committee", people = listOf(person("Aminath", "2026-01-01"),
            person("Ali", "2026-01-01"), person("Sara", "2026-01-01"), person("Hussain"), person("Naanu", "2026-12-27")))
        val now = group.people.map { it.key to it.name }
        fun on(g: mv.mns.ngo.data.Group, day: String, marked: List<String> = emptyList()) = mv.mns.ngo.data.Attendance.membersOn(
            mv.mns.ngo.data.Attendance.stintsOf(g, mv.mns.ngo.data.OfficeHolders(), null), day, marked, now).map { it.second }.toSet()
        // Added after the meeting: not counted. No joining day kept (Hussain): counted all along, nothing invented.
        org.junit.Assert.assertEquals(setOf("Aminath", "Ali", "Sara", "Hussain"), on(group, "2026-12-21", listOf(key("Aminath"), key("Ali"))))
        // Removed after the meeting: still counted for it.
        val left = group.copy(people = group.people.filter { it.name != "Sara" },
            past = listOf(mv.mns.ngo.data.PastPerson("Sara", "sara", null, "", "2026-01-01", "2026-12-25")))
        org.junit.Assert.assertEquals(setOf("Aminath", "Ali", "Sara", "Hussain"), on(left, "2026-12-21"))
        // A meeting after the change: the one who left is not counted, the one who came is.
        org.junit.Assert.assertEquals(setOf("Aminath", "Ali", "Hussain", "Naanu"), on(left, "2026-12-28"))
        // Someone marked at the meeting counts for it, even without a day in the group's record.
        org.junit.Assert.assertTrue("Naanu" in on(group, "2026-12-21", listOf(key("Naanu"))))
    }

    @org.junit.Test
    fun peopleEnteredWhenRecordsBeganCountForEarlierMeetings() {
        // Owner, 2026-12-29: the board's 11 position holders were entered in the app in November 2026, and its January
        // 2026 meetings read "10 of 10" and "7 of 7". Only a later change (a position passed on) has a real day.
        val holders = OfficeHolders(now = (1..11).map { OfficeHolder("p$it@x.mv", "pos$it", "Position $it", "P$it", "p$it",
            since = if (it == 11) "2026-12-28" else "2026-11-0${it % 9 + 1}") },
            past = listOf(PastHolder("old@x.mv", "pos11", "Position 11", "Old", "old", "2026-11-01", "2026-12-28")))
        val board = Group("exec", "Board", orgPositions = (1..11).map { "pos$it" })
        val now = holders.now.map { GroupPerson.keyFor(it.memberId, it.email, it.name) to it.name }
        val jan = Attendance.membersOn(Attendance.stintsOf(board, holders, null), "2026-01-19", emptyList(), now)
        // The 10 first holders count; position 11 was held by Old then (left 28 Dec), its new holder came after.
        assertEquals(11, jan.size)
        org.junit.Assert.assertTrue(jan.any { it.second == "Old" } && jan.none { it.second == "P11" })
    }

    @Test
    fun onePersonUnderTwoKeysCountsOnce() {
        // In the committee by their email and holding one of its positions by their member record.
        val board = Group("exec", "Board", people = listOf(GroupPerson("e:a@x.mv", "Aminath Ali", email = "a@x.mv")), orgPositions = listOf("pres"))
        val holders = OfficeHolders(now = listOf(OfficeHolder("a@x.mv", "pres", "President", "Aminath  Ali", "7")))
        val day = Attendance.membersOn(Attendance.stintsOf(board, holders, null), "2026-01-19", listOf("m:7"), listOf("e:a@x.mv" to "Aminath Ali"))
        assertEquals(listOf("m:7"), day.map { it.first })
    }
}
