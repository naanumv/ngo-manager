package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Correction
import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.FollowUp
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupMeeting
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.HomeMeetings
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.MeetingNotice
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.MinutesTemplate
import mv.mns.ngo.data.TemplatePart
import mv.mns.ngo.data.MeetingsSource
import mv.mns.ngo.data.Quorum
import mv.mns.ngo.data.neededOf
import mv.mns.ngo.data.SharedMeeting
import mv.mns.ngo.data.Vote
import mv.mns.ngo.data.VoteOption
import mv.mns.ngo.data.Places
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Meetings: notices, quorum, follow-ups, and groups of all members. */
class MeetingsTest {

    @Test
    fun theQuorumIsAShareOrANumber() {
        assertEquals(0, Quorum().needed(300))
        assertEquals(150, Quorum(50).needed(300))
        // A share is rounded up: half of 7 is 4 people.
        assertEquals(4, Quorum(50).needed(7))
        assertEquals(5, Quorum(5, percent = false).needed(300))
    }

    /** A chair is written with the position they hold here, from the group or the organisation (owner, 2026-12-29). */
    @Test
    fun aChairIsWrittenWithTheirPosition() {
        val group = mv.mns.ngo.data.Group("b", "Board", positions = listOf(mv.mns.ngo.data.GroupPosition("gp1", "Raees")),
            people = listOf(mv.mns.ngo.data.GroupPerson("k1", "Hussain Shareef", email = "h@x.mv", position = "gp1"),
                mv.mns.ngo.data.GroupPerson("k2", "Ali Sameem", email = "a@x.mv")))
        val holder = mv.mns.ngo.data.OfficeHolder("s@x.mv", "pos1", "Secretary", "Shafiyya Hussain")
        val me = mv.mns.ngo.data.AccessEntry("h@x.mv", active = true, owner = false, permissions = emptyList())
        val rights = mv.mns.ngo.ui.access.meetingRights(group, listOf(holder),
            mv.mns.ngo.data.Membership("org", "BVISM", owner = false, status = mv.mns.ngo.data.Membership.Status.Open), "h@x.mv", me)
        assertEquals("Raees Hussain Shareef", rights.titled("k1", "Hussain Shareef"))
        assertEquals("Ali Sameem", rights.titled("k2", "Ali Sameem"))
        assertEquals("Secretary Shafiyya Hussain", rights.titled(mv.mns.ngo.data.GroupPerson.keyFor(null, "s@x.mv", "Shafiyya Hussain"), "Shafiyya Hussain"))
        assertEquals("Raees Hussain Shareef", rights.myChairName)
        assertEquals("Hussain Shareef", rights.myName)
    }

    /** A quorum kept when held stays the meeting's, whatever the committee's quorum becomes (reviewer, 2026-12-28). */
    @Test
    fun aHeldMeetingKeepsTheQuorumItHad() {
        val held = Meeting("m1", "2026-03-01", held = true, total = 9, quorums = mapOf("board" to 5))
        assertEquals(held, MeetingsSource.read("m1", MeetingsSource.write(held)))
        // The board now asks for every member: the meeting still needed 5.
        assertEquals(5, held.neededOf("board", Quorum(100), 9))
        // From before quorums were kept: counted as now.
        assertEquals(9, held.copy(quorums = emptyMap()).neededOf("board", Quorum(100), 9))
    }

    @Test
    fun everyoneIsInAGroupOfAllMembers_untilItIsClosed() {
        val assembly = Group("a", "General Assembly", allMembers = true)
        val anyone = AccessEntry("x@bvism.mv", true, false, emptyList())
        assertTrue(assembly.includes(anyone))
        assertFalse(assembly.copy(closed = true).includes(anyone))
    }

    @Test
    fun aMeetingKeepsItsNoticeAndFollowUps_andOlderRecordsCountAsHeld() {
        val notice = Meeting("m1", "2026-12-01", time = "20:30", kind = Meeting.ANNUAL, held = false,
            followUps = listOf(FollowUp("f1", "Book the hall", "Ali", "2026-11-20")))
        assertEquals(notice, MeetingsSource.read("m1", MeetingsSource.write(notice)))
        val older = MeetingsSource.read("m0", mapOf("date" to "2026-01-10", "present" to listOf("m:1"), "decisions" to listOf("Hold a camp")))
        assertTrue(older.held)
        assertEquals(Meeting.ORDINARY, older.kind)
    }

    @Test
    fun othersGetWhoCameAtOnce_andTheSharedDecisionsAndMinutesOnlyOnceApproved() {
        val m = Meeting("m1", "2026-10-26", minutes = "Long notes", present = listOf("m:1"), audience = Meeting.EVERYONE, total = 9,
            decisions = listOf(Decision("d1", "Hold a camp"), Decision("d2", "Buy a laptop", shared = false)),
            followUps = listOf(FollowUp("f1", "Book the hall")))
        assertTrue(m.sharedWithEveryone)
        assertFalse(m.copy(official = false).sharedWithEveryone)
        assertFalse(m.copy(held = false).sharedWithEveryone)
        assertFalse(m.copy(audience = Meeting.ONLY_GROUP).sharedWithEveryone)
        val group = Group("g", "Hingaa committee")
        // A draft: who came, and nothing decided yet.
        val draft = MeetingsSource.readShared("m1", MeetingsSource.writeShared(MeetingsSource.sharedOf(m, group, listOf("Aminath"), listOf("Minutes"))))
        assertEquals(listOf("Aminath"), draft.present)
        assertTrue(draft.decisions.isEmpty())
        assertTrue(draft.minutes.isEmpty())
        assertFalse(draft.approved)
        // Approved: the decisions it shares, never the one kept, and its minutes for outside.
        val written = MeetingsSource.writeShared(MeetingsSource.sharedOf(m.copy(status = Meeting.APPROVED), group, listOf("Aminath"), listOf("Minutes")))
        assertFalse("followUps" in written)
        assertEquals(SharedMeeting("m1", "g", "Hingaa committee", "2026-10-26", present = listOf("Aminath"), total = 9,
            decisions = listOf("Hold a camp"), approved = true, minutes = listOf("Minutes")), MeetingsSource.readShared("m1", written))
    }

    @Test
    fun aMeetingKeepsItsDecisionsAttendanceAndApproval_andOlderDecisionsWereAgreed() {
        val m = Meeting("m1", "2026-10-26", number = "2026/03", endTime = "10:22", chair = "Hussain Shareef", late = listOf("a"),
            apologies = listOf("b"), closingNote = "It cost nothing.", status = Meeting.FOR_APPROVAL, approvers = listOf("x@y.mv"),
            approvalsNeeded = 1, corrections = listOf(Correction("c1", "Ali", "ali@y.mv", "I came late")),
            decisions = listOf(Decision("d1", "Hold the AGM", agendaItem = 0, how = Decision.BY_VOTE, proposedBy = "Sibghathulla",
                secondedBy = "Aminath", inFavour = 5, against = 3, abstained = 1, shared = false)))
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        val older = MeetingsSource.read("m0", mapOf("date" to "2026-01-10", "decisions" to listOf("Hold a camp")))
        assertEquals(Decision.BY_ALL, older.decisions.single().how)
        assertEquals("Hold a camp", older.decisions.single().text)
        // Recorded before approval existed: counted as approved.
        assertTrue(older.approved)
    }

    @Test
    fun aVotePassesWithMoreForThanAgainst_andAgreementNeedsNoCount() {
        assertTrue(Decision("d", "x", how = Decision.BY_VOTE, inFavour = 5, against = 4).passed)
        assertFalse(Decision("d", "x", how = Decision.BY_VOTE, inFavour = 4, against = 4).passed)
        assertTrue(Decision("d", "x", how = Decision.BY_MOST).passed)
    }

    @Test
    fun officialMeetingsAreNumberedWithinTheYear() {
        val list = listOf(Meeting("a", "2026-01-19", number = "2026/01"), Meeting("b", "2026-03-02", number = "2026/02"),
            Meeting("c", "2025-12-01", number = "2025/09"))
        assertEquals("2026/03", Meeting.nextNumber(list, "2026-10-26"))
        assertEquals("2027/01", Meeting.nextNumber(list, "2027-01-05"))
    }

    @Test
    fun changingWhatWasApprovedSendsItBackForApproval_butSharingOrFollowUpsDoNot() {
        val approved = Meeting("m", "2026-10-26", decisions = listOf(Decision("d1", "Hold a camp")), status = Meeting.APPROVED,
            approvals = listOf("a@x.mv"), followUps = listOf(FollowUp("f1", "Book the hall")))
        val released = approved.copy(decisions = listOf(Decision("d1", "Hold a camp", shared = false)),
            followUps = listOf(FollowUp("f1", "Book the hall", done = true)))
        assertEquals(Meeting.APPROVED, released.afterEdit(approved, listOf("a@x.mv"), 1).status)
        val reworded = approved.copy(decisions = listOf(Decision("d1", "Hold a camp in December")))
        val again = reworded.afterEdit(approved, listOf("a@x.mv", "b@x.mv"), 2)
        assertEquals(Meeting.FOR_APPROVAL, again.status)
        assertTrue(again.approvals.isEmpty())
        assertEquals(2, again.approvalsNeeded)
        // A draft stays a draft.
        assertEquals(Meeting.DRAFT, reworded.copy(status = Meeting.DRAFT).afterEdit(approved.copy(status = Meeting.DRAFT), emptyList(), 0).status)
    }

    @Test
    fun auditorRound4_aSecretVotesCountGivesOnlyHowManyChoseEach() {
        val counted = Vote.counted(Vote("v1", "Buy books", secret = true), Vote.choicesFromTally(mapOf("for" to 3L, "against" to 1L, "n" to 4L)))
        assertEquals(3, counted.inFavour)
        assertEquals(1, counted.against)
        assertEquals(0, counted.abstained)
        assertEquals(emptyList<String>(), Vote.choicesFromTally(emptyMap()))
    }

    @Test
    fun selfAudit_ballotsAreNumberedByTheVotesCount() {
        assertEquals("v1_1", Vote.ballotId("v1", 1))
        assertEquals("vabc_12", Vote.ballotId("vabc", 12))
    }

    @Test
    fun selfAudit_minutesWithMoreDecisionsThanTheRulesCheckGoBackForApprovalWhenOneIsShared() {
        val many = (1..Meeting.DECISIONS_CHECKED + 1).map { Decision("d$it", "Decision $it") }
        val approved = Meeting("m", "2026-10-26", decisions = many, status = Meeting.APPROVED, approvals = listOf("a@x.mv"))
        val oneKeptInside = approved.copy(decisions = many.mapIndexed { i, d -> if (i == 0) d.copy(shared = false) else d })
        assertEquals(Meeting.FOR_APPROVAL, oneKeptInside.afterEdit(approved, listOf("a@x.mv"), 1).status)
        // Up to the number the rules check, sharing needs no new approval, as before.
        val few = approved.copy(decisions = many.take(Meeting.DECISIONS_CHECKED))
        assertEquals(Meeting.APPROVED, few.copy(decisions = few.decisions.mapIndexed { i, d -> if (i == 0) d.copy(shared = false) else d })
            .afterEdit(few, listOf("a@x.mv"), 1).status)
    }

    private val template = MinutesTemplate(
        parts = MinutesTemplate.PARTS.map { TemplatePart(it, heading = it.replaceFirstChar { c -> c.uppercase() }) },
        title = "[group] meeting [number]",
        byVote = "Proposed by [proposer], seconded by [seconder]: [for] of [present] for, [against] against. [result]",
        byAll = "Agreed by everyone.", byMost = "Agreed by most.", passed = "Passed.", notPassed = "Not passed.", kept = "(Not shared yet)")

    @Test
    fun minutesAreWrittenFromTheRecord_andThoseForOutsideLeaveOutWhatIsKept() {
        val m = Meeting("m", "2026-01-19", time = "09:30", endTime = "10:22", number = "2026/01", chair = "Hussain Shareef",
            present = listOf("a", "b"), late = listOf("b"), apologies = listOf("c"), agenda = listOf("The AGM"),
            minutes = "Talked about the hall.", link = "https://meet.google.com/abc",
            decisions = listOf(Decision("d1", "Hold the AGM on 30 January", how = Decision.BY_VOTE, proposedBy = "Ali", secondedBy = "Aminath",
                inFavour = 2), Decision("d2", "Buy a laptop", shared = false)))
        val names = mapOf("a" to "Ali", "b" to "Aminath", "c" to "Fathimath", "d" to "Moosa")
        val inside = Minutes.write(template, m, "Board", names, { "Monday, 19 January 2026" }, outside = false)
        assertEquals("Board meeting 2026/01", inside.first())
        assertTrue("Date: Monday, 19 January 2026" in inside)
        assertTrue("Place: Google Meet" in inside)
        assertEquals(listOf("Present", "1. Ali", "2. Aminath"), inside.subList(inside.indexOf("Present"), inside.indexOf("Present") + 3))
        assertTrue("1. Aminath" in inside.subList(inside.indexOf("Late"), inside.indexOf("Late") + 2))
        assertTrue("1. Fathimath" in inside.subList(inside.indexOf("Apologies"), inside.indexOf("Apologies") + 2))
        assertTrue("Proposed by Ali, seconded by Aminath: 2 of 2 for, 0 against. Passed." in inside)
        assertTrue("Agreed by everyone. (Not shared yet)" in inside)
        assertTrue("Talked about the hall." in inside)
        assertTrue("Chair: Hussain Shareef" in inside)
        val outside = Minutes.write(template, m, "Board", names, { it }, outside = true)
        assertFalse(outside.any { "laptop" in it })
        assertFalse("Talked about the hall." in outside)
        // Moosa sent no apologies and was not there: absent.
        assertTrue("1. Moosa" in outside.subList(outside.indexOf("Absent"), outside.indexOf("Absent") + 2))
        // A part turned off is not written.
        val noAgenda = template.copy(parts = template.parts.map { if (it.part == MinutesTemplate.AGENDA) it.copy(on = false) else it })
        assertFalse("Agenda" in Minutes.write(noAgenda, m, "Board", names, { it }, outside = false))
    }

    @Test
    fun theServiceIsNamedFromTheLink() {
        assertEquals("Google Meet", Minutes.serviceOf("https://meet.google.com/abc-defg"))
        assertEquals("Zoom", Minutes.serviceOf("https://us02web.zoom.us/j/123"))
        assertEquals("example.org", Minutes.serviceOf("https://www.example.org/room"))
    }

    @Test
    fun aTemplateSavedBeforeAPartExistedGetsItTurnedOff() {
        val old = template.copy(parts = template.parts.filter { it.part != MinutesTemplate.CLOSING })
        val complete = old.withAllParts(template.parts)
        assertEquals(MinutesTemplate.PARTS.size, complete.parts.size)
        assertFalse(complete.parts.last().on)
    }

    @Test
    fun aMeetingKeepsWhetherItIsOfficial_itsLinkAndWhoReadsIt_andOlderOnesAreOfficial() {
        val m = Meeting("m1", "2026-10-26", official = false, link = "https://meet.example.org/abc", audience = Meeting.EVERYONE, total = 7)
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        val older = MeetingsSource.read("m0", mapOf("date" to "2026-01-10"))
        assertTrue(older.official)
        assertEquals(Meeting.ONLY_GROUP, older.audience)
    }

    @Test
    fun onlyAWebLinkGetsAJoinButton() {
        assertEquals("https://zoom.us/j/1", Meeting("m", "2026-10-26", link = " https://zoom.us/j/1 ").joinLink)
        assertNull(Meeting("m", "2026-10-26", link = "zoom 123").joinLink)
        assertNull(Meeting("m", "2026-10-26").joinLink)
    }

    @Test
    fun aGroupKeepsWhoItsMeetingsAreUsuallySharedWith() {
        val g = Group("g", "Hingaa committee", meetingsAudience = Meeting.EVERYONE)
        assertEquals(Meeting.EVERYONE, GroupsSource.read("g", GroupsSource.write(g, emptyList())).meetingsAudience)
        assertEquals(Meeting.ONLY_GROUP, GroupsSource.read("g", mapOf("name" to "Old")).meetingsAudience)
    }

    @Test
    fun todaySaysTheMeetingsLaterToday_soonestFirst_notThoseOnNowNorOnOtherDays() {
        fun gm(group: String, date: String, time: String, live: Boolean = false) =
            GroupMeeting("g", group, Meeting(group, date, time = time, live = live))
        val coming = listOf(gm("Executive", "2026-12-18", "20:00"), gm("Education", "2026-12-18", "16:30"),
            gm("Quiz", "2026-12-18", ""), gm("Sports", "2026-12-19", "09:00"), gm("Board", "2026-12-18", "10:00", live = true))
        assertEquals(listOf("Education" to "16:30", "Executive" to "20:00", "Quiz" to ""), HomeMeetings.laterToday(coming, "2026-12-18"))
    }

    @Test
    fun homeShowsComingMeetingsSoonestFirst_andTheLatestHeldOnceEach() {
        fun gm(id: String, date: String, held: Boolean) = GroupMeeting("g", "Hingaa committee", Meeting(id, date, held = held, present = listOf("a", "b")))
        val mine = listOf(gm("past", "2026-10-01", true), gm("soon", "2026-11-02", false), gm("later", "2026-12-01", false),
            gm("missed", "2026-10-20", false), gm("new", "2026-10-25", true))
        assertEquals(listOf("soon", "later"), HomeMeetings.coming(mine, "2026-10-26", 5).map { it.meeting.id })
        assertEquals(listOf("soon"), HomeMeetings.coming(mine, "2026-10-26", 1).map { it.meeting.id })
        // A shared meeting of one's own group is said once; others' come in by date.
        val shared = listOf(SharedMeeting("new", "g", "Hingaa committee", "2026-10-25"), SharedMeeting("x", "h", "Media team", "2026-10-10"))
        val latest = HomeMeetings.latest(mine, shared, 5, "2026-10-26")
        assertEquals(listOf("new", "x", "past"), latest.map { it.meetingId })
        assertEquals(2, latest.first().present)
        assertEquals(2, HomeMeetings.latest(mine, shared, 2, "2026-10-26").size)
        // A held record dated after today (a year typed wrong) is not a meeting held lately.
        val mistyped = mine + gm("typo", "2027-01-08", true)
        assertEquals(listOf("new", "x", "past"), HomeMeetings.latest(mistyped, shared, 5, "2026-10-26").map { it.meetingId })
    }

    @Test
    fun anInformalMeetingStaysInTheGroup_butADecisionCanBeSharedOnItsOwn() {
        val m = Meeting("m", "2026-10-26", official = false, present = listOf("a"), total = 5, status = Meeting.APPROVED,
            decisions = listOf(Decision("d1", "Clean the office"), Decision("d2", "Hold a sports day", sharedAlone = true)))
        assertTrue(m.sharedWithEveryone)
        assertFalse(m.copy(decisions = m.decisions.map { it.copy(sharedAlone = false) }).sharedWithEveryone)
        val shared = MeetingsSource.sharedOf(m, Group("g", "Team"), listOf("Ali"), listOf("Minutes"))
        assertEquals(listOf("Hold a sports day"), shared.decisions)
        // Not who came, nor minutes.
        assertTrue(shared.present.isEmpty())
        assertTrue(shared.minutes.isEmpty())
        assertEquals(0, shared.total)
    }

    @Test
    fun whereAMeetingIsHeldIsWorkedOutForOlderOnes() {
        assertEquals(Meeting.IN_PERSON, Meeting("m", "2026-10-26", place = "Office").whereKind)
        assertEquals(Meeting.ONLINE, Meeting("m", "2026-10-26", link = "https://meet.google.com/x").whereKind)
        assertEquals(Meeting.BOTH, Meeting("m", "2026-10-26", place = "Office", link = "https://meet.google.com/x").whereKind)
        assertEquals(Meeting.ONLINE, Meeting("m", "2026-10-26", place = "Office", where = Meeting.ONLINE).whereKind)
    }

    @Test
    fun aNoticeAnnouncedAsTheChairAskedNeedsNoApprovalAgain_butAChangeDoes() {
        val asked = Meeting("m", "2026-11-02", time = "20:30", held = false, title = "Budget")
        // What the chair left empty, the planner fills in freely.
        assertTrue(MeetingNotice.keepsAsked(asked.copy(place = "Office", agenda = listOf("Budget 2027")), asked))
        assertFalse(MeetingNotice.keepsAsked(asked.copy(time = "21:00"), asked))
        assertFalse(MeetingNotice.keepsAsked(asked.copy(date = "2026-11-03"), asked))
        // Nothing asked (a planner's own notice): it needs approval.
        assertFalse(MeetingNotice.keepsAsked(asked, null))
        // Only the date asked: any time will do.
        assertTrue(MeetingNotice.keepsAsked(asked, Meeting("m", "2026-11-02", held = false)))
    }

    @Test
    fun aNoticeKeepsWhatWasAskedAndWhoAskedAndPreparedIt() {
        val n = MeetingNotice("m", MeetingNotice.WAITING, Meeting("m", "2026-11-02", time = "20:30", held = false, agenda = listOf("Budget")),
            asked = Meeting("m", "2026-11-02", held = false), askedBy = "Hussain Shareef", preparedBy = "Ali Sameem")
        assertEquals(n, MeetingsSource.readNotice("m", MeetingsSource.writeNotice(n)))
    }

    @Test
    fun markingSomeoneMovesThemBetweenTheLists_andThosePresentWithTheAppCanVote() {
        val emails = mapOf("a" to "a@x.mv", "b" to "b@x.mv")
        var m = Meeting("m1", "2026-11-02")
        assertEquals(Meeting.NOT_MARKED, m.markOf("a"))
        m = m.marked("a", Meeting.LATE, emails).marked("b", Meeting.PRESENT, emails).marked("c", Meeting.APOLOGIES, emails)
        assertEquals(Meeting.LATE, m.markOf("a"))
        assertEquals(listOf("a", "b"), m.present)
        assertEquals(listOf("a@x.mv", "b@x.mv"), m.presentEmails)
        // Marked again, a person is only in one list; no longer present, they can no longer vote.
        m = m.marked("a", Meeting.ABSENT, emails)
        assertEquals(Meeting.ABSENT, m.markOf("a"))
        assertEquals(listOf("b"), m.present)
        assertTrue(m.late.isEmpty())
        assertEquals(listOf("b@x.mv"), m.presentEmails)
        assertEquals(Meeting.NOT_MARKED, m.marked("c", Meeting.NOT_MARKED, emails).markOf("c"))
    }

    @Test
    fun aVoteIsCountedFromItsBallots_andBecomesADecisionByVote() {
        val v = Vote.counted(Vote("v1", "Approve the budget", proposedBy = "Aminath", secondedBy = "Ali"),
            listOf(Vote.FOR, Vote.FOR, Vote.AGAINST, Vote.ABSTAIN, Vote.FOR))
        assertEquals(3, v.inFavour); assertEquals(1, v.against); assertEquals(1, v.abstained)
        assertTrue(v.passed)
        val d = v.toDecision("d1")
        assertEquals(Decision("d1", "Approve the budget", -1, Decision.BY_VOTE, "Aminath", "Ali", 3, 1, 1), d)
        assertTrue(d.passed)
    }

    @Test
    fun aPlannedMeetingPastItsDateWaitsToBeRecorded_unlessLiveOrCalledOff() {
        val planned = Meeting("m1", "2026-11-02", held = false)
        assertTrue(planned.comingUp("2026-11-02"))
        assertFalse(planned.waitingToBeRecorded("2026-11-02"))
        assertTrue(planned.waitingToBeRecorded("2026-11-03"))
        assertFalse(planned.comingUp("2026-11-03"))
        // Live goes on past midnight; called off, it is neither.
        assertTrue(planned.copy(live = true).comingUp("2026-11-03"))
        assertFalse(planned.copy(live = true).waitingToBeRecorded("2026-11-03"))
        assertFalse(planned.copy(notHeld = true).waitingToBeRecorded("2026-11-03"))
        assertFalse(planned.copy(notHeld = true).comingUp("2026-11-01"))
    }

    @Test
    fun aLiveMeetingKeepsItsVotesRunnerAndAttendance_andACalledOffOneItsReason() {
        val m = Meeting("m1", "2026-11-02", held = false, present = listOf("a"), absent = listOf("b"), live = true,
            runner = "a@x.mv", runnerName = "Aminath", presentEmails = listOf("a@x.mv"), openVote = "v2", openVoteSecret = true,
            openVoteEnds = 1_800_000_000_000L,
            votes = listOf(Vote("v1", "Hold a camp", 0, "Aminath", "Ali", false, false, 4, 1, 0, "d1"), Vote("v2", "Buy a boat", secret = true, open = true)))
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        val off = Meeting("m2", "2026-11-02", held = false, notHeld = true, notHeldReason = "Not enough members could come")
        assertEquals(off, MeetingsSource.read("m2", MeetingsSource.write(off)))
    }

    @Test
    fun aGroupKeepsWhetherItsMinuteTakersMarkAttendance() {
        val g = Group("g", "Executive Committee", minuteTakersMarkAttendance = true)
        assertTrue(GroupsSource.read("g", GroupsSource.write(g, emptyList())).minuteTakersMarkAttendance)
        assertFalse(GroupsSource.read("g", GroupsSource.write(g.copy(minuteTakersMarkAttendance = false), emptyList())).minuteTakersMarkAttendance)
    }

    @Test
    fun votedCountsEveryoneWhoVoted_thoseWhoAbstainedIncluded() {
        val d = Decision("d1", "Approve the budget", how = Decision.BY_VOTE, proposedBy = "Ali", secondedBy = "Aminath",
            inFavour = 6, against = 2, abstained = 1)
        assertEquals(9, d.voted)
        val sentence = template.copy(byVote = "Of [present] present, [voted] voted, [for] in favour. [result]")
        assertEquals("Of 10 present, 9 voted, 6 in favour. Passed.", Minutes.how(sentence, d, 10))
    }

    @Test
    fun aChoiceBetweenOptionsIsCountedAndWritten_andATieIsSaidAsOne() {
        val vote = Vote("v1", "Which team goes to the camp", options = listOf(VoteOption("Team A", "Ali"), VoteOption("Team B")))
        assertEquals(listOf("o0", "o1", Vote.ABSTAIN), vote.choices)
        assertEquals(listOf("o0", "o1"), vote.copy(abstain = false).choices)
        assertEquals(listOf(Vote.FOR, Vote.AGAINST), Vote("v2", "Buy a boat", abstain = false).choices)
        val counted = Vote.counted(vote, listOf("o0", "o1", "o0", Vote.ABSTAIN))
        assertEquals(listOf(2, 1), counted.options.map { it.votes })
        assertEquals(1, counted.abstained)
        val d = counted.toDecision("d1")
        assertEquals(Decision.BY_CHOICE, d.how)
        assertEquals("Team A", d.chosen?.text)
        assertEquals(4, d.voted)
        val sentence = template.copy(byChoice = "Between [options]: [results], [abstained] abstained. Chosen: [chosen]", tie = "a tie")
        assertEquals("Between Team A (Ali), Team B: Team A 2, Team B 1, 1 abstained. Chosen: Team A", Minutes.how(sentence, d, 5))
        val tied = d.copy(options = d.options.map { it.copy(votes = 1) })
        assertNull(tied.chosen)
        assertTrue(Minutes.how(sentence, tied, 5).endsWith("Chosen: a tie"))
    }

    @Test
    fun optionsAbstainAndTheChairBeingHandedOverAreKept() {
        val vote = Vote("v1", "Which team", options = listOf(VoteOption("Team A", "Ali", 3), VoteOption("Team B", votes = 1)), abstain = false)
        val m = Meeting("m1", "2026-11-02", held = false, live = true, votes = listOf(vote), openVote = "v1", openVoteChoices = vote.choices,
            decisions = listOf(vote.toDecision("d1")), chairOfferTo = "b@x.mv", chairOfferToName = "Aminath",
            chairAskedBy = "c@x.mv", chairAskedByName = "Hussain")
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        // Kept before options and the abstain setting: for or against, with Abstain.
        val older = MeetingsSource.read("m0", mapOf("date" to "2026-01-10", "votes" to listOf(mapOf("id" to "v0", "about" to "Hold a camp"))))
        assertTrue(older.votes.single().abstain)
        assertFalse(older.votes.single().betweenOptions)
    }

    @Test
    fun aTemplateSavedBeforeTheChoiceSentenceGetsTheDefaultOne() {
        val default = template.copy(byChoice = "Between [options]", tie = "a tie")
        val saved = template.copy(byChoice = "", tie = "")
        assertEquals("Between [options]", saved.completed(default).byChoice)
        assertEquals("a tie", saved.completed(default).tie)
        assertEquals("Mine", saved.copy(byChoice = "Mine").completed(default).byChoice)
        val g = Group("g", "Board", minutesTemplate = default, offerAbstain = false)
        val read = GroupsSource.read("g", GroupsSource.write(g, emptyList()))
        assertEquals("Between [options]", read.minutesTemplate?.byChoice)
        assertFalse(read.offerAbstain)
        assertTrue(GroupsSource.read("g", mapOf("name" to "Board")).offerAbstain)
    }

    @Test
    fun acceptedApologiesAreMarkedWhenAttendanceIsTaken() {
        val a = mv.mns.ngo.data.Apology.read("Ali@bvism.mv", mapOf("reason" to "Travelling", "name" to "Ali", "answer" to "accepted"))
        val b = mv.mns.ngo.data.Apology.read("sara@bvism.mv", mapOf("reason" to "Ill", "name" to "Sara"))
        val c = mv.mns.ngo.data.Apology.read("adam@bvism.mv", mapOf("reason" to "Work", "answer" to "declined"))
        assertTrue(a.accepted && b.waiting && !c.accepted && !c.waiting)
        // Never another answer than the two.
        assertTrue(mv.mns.ngo.data.Apology.read("x@y", mapOf("answer" to "maybe")).waiting)
        val emails = mapOf("m:1" to "ali@bvism.mv", "m:2" to "sara@bvism.mv", "m:3" to "adam@bvism.mv")
        assertEquals(listOf("m:1"), mv.mns.ngo.data.Apology.acceptedKeys(listOf(a, b, c), emails))
    }

    @Test
    fun minutesWriteDatesInTheTemplatesStyle() {
        // BVISM's minutes: "19-January-2026" (owner, 2026-12-29); kept when saved, full by default.
        assertEquals("19-January-2026", mv.mns.ngo.ui.Dates.inMinutes("2026-01-19", MinutesTemplate.DATE_DASHES, false))
        assertEquals("19-ޖެނުއަރީ-2026", mv.mns.ngo.ui.Dates.inMinutes("2026-01-19", MinutesTemplate.DATE_DASHES, true))
        assertEquals("19 January 2026", mv.mns.ngo.ui.Dates.inMinutes("2026-01-19", MinutesTemplate.DATE_PLAIN, false))
        assertTrue(mv.mns.ngo.ui.Dates.inMinutes("2026-01-19", MinutesTemplate.DATE_FULL, false).startsWith("Monday"))
        val g = Group("g", "Board", minutesTemplate = template.copy(dateStyle = MinutesTemplate.DATE_DASHES))
        assertEquals(MinutesTemplate.DATE_DASHES, GroupsSource.read("g", GroupsSource.write(g, emptyList())).minutesTemplate?.dateStyle)
        assertEquals(MinutesTemplate.DATE_FULL, GroupsSource.read("g", GroupsSource.write(g.copy(minutesTemplate = template), emptyList())).minutesTemplate?.dateStyle)
    }

    @Test
    fun aRoleCanGoToAWholePositionOrToOneOfItsHolders_whileTheyHoldIt() {
        val ali = Places.holder("pos_extra", "ali@x.mv")
        assertTrue(Places.fills(listOf("pos_extra"), "pos_extra", "anyone@x.mv"))
        assertTrue(Places.fills(listOf(ali), "pos_extra", "ali@x.mv"))
        assertFalse(Places.fills(listOf(ali), "pos_extra", "aisha@x.mv"))
        // Ali no longer holds it: the choice no longer counts for him.
        assertFalse(Places.fills(listOf(ali), "pos_president", "ali@x.mv"))
        assertFalse(Places.fills(listOf(ali), null, "ali@x.mv"))
        val g = Group("g", "Board", orgPositions = listOf("pos_extra"), chairs = listOf(ali), planners = listOf("pos_extra"))
        val written = GroupsSource.write(g, emptyList())
        assertEquals(listOf(ali), written["chairHolders"])
        assertEquals(emptyList<String>(), written["chairPositions"])
        assertEquals(listOf("pos_extra"), written["plannerPositions"])
        // The position leaving the group takes its single holders with it.
        assertTrue(g.withoutPlace("pos_extra").chairs.isEmpty())
    }

    /** Reviewer, 2026-12-21: "2. 1." when an item was typed with its own number; shown once, kept as typed. */
    @Test
    fun anAgendaItemsOwnNumberIsNotShownTwice() {
        assertEquals("2. Budget", Meeting.agendaLine(1, "1. Budget"))
        assertEquals("1. Trip", Meeting.agendaLine(0, "1) Trip"))
        assertEquals("3. 2026 plan", Meeting.agendaLine(2, "2026 plan"))
        assertEquals("1. 1.", Meeting.agendaLine(0, "1."))
    }

    /** Reviewer, 2026-12-21: a meeting earlier today was still "Coming up" in the evening. */
    @Test
    fun aMeetingOverByTheClock_isNoLongerComingUp() {
        val m = Meeting(id = "m", date = "2026-12-21", time = "10:00", endTime = "11:30", held = false)
        assertTrue(m.comingUp("2026-12-21", "09:00"))
        assertFalse(m.comingUp("2026-12-21", "12:00"))
        assertTrue(m.waitingToBeRecorded("2026-12-21", "12:00"))
        assertTrue(m.comingUp("2026-12-21"))
        assertTrue(m.comingUp("2026-12-20", "23:00"))
    }

    @Test
    fun aJointMeetingKeepsItsCommitteesAndOutsideBodiesAndSaysThemInItsMinutes() {
        // Owner, 2026-12-26: two committees met with an outside body; one record, kept by the committee organising it.
        val joint = Meeting("j1", "2026-12-20", jointWith = listOf("edu"), outsideOrgs = listOf("Ministry of Education"))
        assertEquals(joint, MeetingsSource.read("j1", MeetingsSource.write(joint)))
        // A meeting of one committee writes no joint fields (the database rules check them only when said).
        assertFalse("jointWith" in MeetingsSource.write(Meeting("m1", "2026-12-20")))
        val lines = mv.mns.ngo.data.Minutes.write(template, joint, "Board", emptyMap(), { it }, outside = false,
            together = "Held together with Education committee, Ministry of Education.")
        assertEquals("Held together with Education committee, Ministry of Education.", lines[1])
    }

    @Test
    fun discussedItemsAreKeptWithinTheGroupAndFollowUpsCanCarryOutADecision() {
        // Reviewer, 2026-12-21: proceedings in three kinds; discussed items are not decisions and never leave the group.
        val m = Meeting("m1", "2026-12-20", held = true,
            decisions = listOf(mv.mns.ngo.data.Decision("d1", "Hold the camp in March")),
            discussed = listOf(mv.mns.ngo.data.Discussed("n1", "Camp places", "Three islands offered.", agendaItem = 0)),
            followUps = listOf(mv.mns.ngo.data.FollowUp("f1", "Book the boat", decision = "d1")))
        assertEquals(m, MeetingsSource.read("m1", MeetingsSource.write(m)))
        val inside = mv.mns.ngo.data.Minutes.write(template, m, "Board", emptyMap(), { it }, outside = false)
        assertTrue("1. Camp places" in inside && "Three islands offered." in inside)
        val outside = mv.mns.ngo.data.Minutes.write(template, m, "Board", emptyMap(), { it }, outside = true)
        assertFalse(outside.any { "Camp places" in it || "Three islands" in it })
        // Records written before stay as they were: no discussed items, follow-ups on their own.
        val old = MeetingsSource.read("m2", mapOf("date" to "2025-01-01", "followUps" to listOf(mapOf("id" to "f", "what" to "Call"))))
        assertEquals(emptyList<mv.mns.ngo.data.Discussed>(), old.discussed)
        assertEquals("", old.followUps.single().decision)
    }

    @Test
    fun guestsWhoAreTheAddedCommitteesPeopleBecomeItsPeople() {
        // Owner, 2026-12-26: a meeting recorded as one committee's, the other's people typed as guests.
        val (were, left) = mv.mns.ngo.ui.meetings.guestsAmong(listOf("Ali  Hassan", "Ministry officer"),
            listOf("m:1" to "Ali Hassan", "m:2" to "Aishath Ahmed"))
        assertEquals(listOf("m:1" to "Ali Hassan"), were)
        assertEquals(listOf("Ministry officer"), left)
    }

    @Test
    fun wordsWithTheirOwnNumberAreNotNumberedAgain() {
        // Reviewer, 2026-12-27: "1. 1. Budget" read in the recording.
        assertEquals("1. Budget approved", mv.mns.ngo.ui.meetings.numbered(0, "1. Budget approved"))
        assertEquals("3) Camp", mv.mns.ngo.ui.meetings.numbered(1, " 3) Camp"))
        assertEquals("2. Camp", mv.mns.ngo.ui.meetings.numbered(1, "Camp"))
    }

    @Test
    fun aPartIsSummedUpInWordsNotABareNumber() {
        assertEquals(null, mv.mns.ngo.ui.meetings.partSummary(emptyList()))
        assertEquals("Book the boat; Call the council …", mv.mns.ngo.ui.meetings.partSummary(listOf("Book the boat", "Call  the council", "Pay")))
    }

    @org.junit.Test
    fun discussedItemsTakenFromTheAgendaAreNumberedOnceInTheMinutes() {
        // Reviewer, 2026-12-27 (19:10 in the recording): "1. 1. Plans" when the title came with the agenda's number.
        val m = mv.mns.ngo.data.Meeting("m", "2026-12-21", held = true, discussed = listOf(mv.mns.ngo.data.Discussed("a", "1. Plans for the walk"),
            mv.mns.ngo.data.Discussed("b", "Budget")))
        val lines = mv.mns.ngo.data.Minutes.write(template, m, "Board", emptyMap(), { it }, false)
        org.junit.Assert.assertTrue(lines.toString(), "1. Plans for the walk" in lines && "2. Budget" in lines)
        org.junit.Assert.assertFalse(lines.toString(), lines.any { it.startsWith("1. 1.") })
        org.junit.Assert.assertEquals("Special meeting. Present: 2 of 5. Minutes approved.",
            mv.mns.ngo.ui.meetings.sentences(listOf("Special meeting", "Present: 2 of 5.", "Minutes approved.")))
    }

}
