package mv.mns.ngo

import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityMember
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.ApprovalRule
import mv.mns.ngo.data.EntryLine
import mv.mns.ngo.data.FinanceDuties
import mv.mns.ngo.data.FinanceEntry
import mv.mns.ngo.data.FinanceSettings
import mv.mns.ngo.data.MoneyRequest
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.TookPart
import mv.mns.ngo.ui.messages.ChatReach
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What each person is told is theirs to do, and what only waits for someone else (reviewer, build 306: a recorder who
 * may not approve was asked to "open them to approve"), with the smaller fixes of the same build.
 */
class ResponsibilityTest {

    private val settings = FinanceSettings(approveOut = ApprovalRule(on = true), approveRequest = ApprovalRule(on = true))

    private fun waiting(id: String, by: String) = FinanceEntry(id, FinanceEntry.OUT, "2026-12-01", "main",
        listOf(EntryLine(1000, "@travel")), status = FinanceEntry.WAITING).copy(recordedBy = by)

    private fun request(id: String, by: String, status: String = FinanceEntry.WAITING) =
        MoneyRequest(id, MoneyRequest.REQUEST, "2026-12-01", "Banner", listOf(EntryLine(500, "@supplies")), by, by, status = status)

    @Test
    fun aRecorderIsNeverAskedToApprove_theirMoneyOnlyWaitsForSomeoneElse() {
        val entries = listOf(waiting("mine", "ali@x.mv"), waiting("theirs", "aisha@x.mv"),
            waiting("sent back", "ali@x.mv").copy(status = FinanceEntry.NOT_APPROVED))
        val d = FinanceDuties.of(settings, entries, listOf(request("r", "ali@x.mv")), "ali@x.mv", approves = false, records = true)
        assertEquals(0, d.toApprove)
        assertEquals(1, d.toCorrect)
        assertEquals(1, d.mineWaiting)
        assertEquals(1, d.othersWaiting)
        assertEquals(0, d.requestsToDecide)
        assertEquals(1, d.myRequestsWaiting)
        // Only what is theirs to do counts towards what needs them.
        assertEquals(1, d.toDo)
    }

    @Test
    fun anApproverIsAskedOnlyAboutOthersWork() {
        val entries = listOf(waiting("mine", "president@x.mv"), waiting("ali's", "ali@x.mv"))
        val requests = listOf(request("own", "president@x.mv"), request("ali's", "ali@x.mv"), request("to pay", "ali@x.mv", FinanceEntry.APPROVED))
        val d = FinanceDuties.of(settings, entries, requests, "president@x.mv", approves = true, records = false)
        assertEquals(1, d.toApprove)
        assertEquals(1, d.mineWaiting)
        assertEquals(1, d.requestsToDecide)
        assertEquals(1, d.myRequestsWaiting)
        // Paying an approved request is for those who record money.
        assertEquals(0, d.requestsToPay)
        assertEquals(2, d.toDo)
        // Where the organisation lets people approve their own work, it is theirs to approve too.
        assertEquals(2, FinanceDuties.of(settings.copy(notOwn = false), entries, requests, "president@x.mv", true, false).toApprove)
    }

    @Test
    fun onesOwnPageOffersNoChatAndSaysNothingAboutIt() {
        val reach = ChatReach(mapOf("m:2" to ("ali@x.mv" to "Ali")), withAccess = setOf("m:2", "m:3"), mine = setOf("m:1"))
        assertEquals(ChatReach.Offer.Self, reach.offer(listOf("m:1")))
        assertEquals(ChatReach.Offer.Write("ali@x.mv", "Ali"), reach.offer(listOf("m:2")))
        assertEquals(ChatReach.Offer.NotAllowed, reach.offer(listOf("m:3")))
        assertEquals(ChatReach.Offer.NoApp, reach.offer(listOf("m:4")))
    }

    @Test
    fun aGuestWhoJoinedLaterIsOnePerson_countedAsAMember() {
        val asGuest = Activity("a", "2025-06-01", "@workshop", Activity.HELD, guests = listOf("Aminath  Ali", "Hassan"))
        val asMember = Activity("b", "2026-02-01", "@workshop", Activity.HELD, members = listOf(ActivityMember("p1", "Aminath Ali")))
        assertEquals(1 to 1, TookPart.count(listOf(asGuest, asMember)))
        // Within one year alone she was a guest.
        assertEquals(0 to 2, TookPart.count(listOf(asGuest)))
    }

    @Test
    fun aNameNotAMemberThenIsKeptAsAGuest_whenChosen() {
        val table = mv.mns.ngo.data.Table.parse("Date,Kind,Members,Guests\n2025-06-01,Workshop,Aminath Ali; Mariyam,Hassan\n")
        val columns = mv.mns.ngo.data.ActivityColumns(
            date = setOf("date"), kind = setOf("kind"), involvement = setOf("how we were involved"), partners = setOf("partners"),
            place = setOf("place"), members = setOf("members"), guests = setOf("guests"), series = setOf("series"),
            title = setOf("title"), notes = setOf("notes"), kindWords = mapOf("workshop" to "@workshop"), involvementWords = emptyMap())
        val members = listOf(Person("p1", "Aminath Ali"))
        val asked = mv.mns.ngo.data.ActivityImport.check(ActivitySettings(), table, members, columns)
        assertEquals(listOf(R.string.import_problem_unknown_member), asked.problems.map { it.message })
        val chosen = mv.mns.ngo.data.ActivityImport.check(ActivitySettings(), table, members, columns,
            chosenMembers = mapOf(2 to mapOf("mariyam" to mv.mns.ngo.data.ActivityImport.AS_GUEST)))
        val activity = chosen.ready.single().activity
        assertEquals(emptyList<Any>(), chosen.problems)
        assertEquals(listOf(ActivityMember("p1", "Aminath Ali")), activity.members)
        assertEquals(listOf("Hassan", "Mariyam"), activity.guests)
    }

    @Test
    fun aClassRuleIsFoundInTheCommitteeThatRunsItsClasses() {
        // Owner, 2027-01-02: as a committee's notices, found in Policies, in each class and in the committee.
        fun rule(vararg classes: String) = mv.mns.ngo.data.Policy("r", "Class regulation", classes = classes.toList())
        val education = "edu"
        assertEquals(true, rule(mv.mns.ngo.data.Policy.runByAll(education)).forCommittee(education, emptyList(), false))
        assertEquals(true, rule("quran").forCommittee(education, listOf("quran"), false))
        assertEquals(true, rule(mv.mns.ngo.data.Policy.ALL_CLASSES).forCommittee(education, emptyList(), looksAfterClasses = true))
        // Not another committee's classes, and not a committee with no classes at all.
        assertEquals(false, rule(mv.mns.ngo.data.Policy.runByAll("sports")).forCommittee(education, listOf("quran"), true))
        assertEquals(false, rule(mv.mns.ngo.data.Policy.ALL_CLASSES).forCommittee("finance", emptyList(), false))
        assertEquals(false, mv.mns.ngo.data.Policy("p", "Finance policy").forCommittee(education, listOf("quran"), true))
    }
}
