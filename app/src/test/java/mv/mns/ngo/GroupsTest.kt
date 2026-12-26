package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupPosition
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.OfficeHolder
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.data.GroupTerm
import mv.mns.ngo.data.Position
import mv.mns.ngo.data.Roles
import mv.mns.ngo.ui.access.GroupCandidate
import mv.mns.ngo.ui.access.GroupPage
import mv.mns.ngo.ui.access.canChangeGroup
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Groups as a ladder of committees: who is in them, what they reach, and who may change them. */
@RunWith(RobolectricTestRunner::class)
class GroupsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val chair = GroupPosition("gp_chair", "Chair", listOf("activities.edit"))
    private val exec = Group("exec", "Executive committee",
        people = listOf(GroupPerson("m:1", "Ali", "1", "ali@bvism.mv"), GroupPerson("e:me", "me@bvism.mv", email = "me@bvism.mv")))
    private val report = Group("report", "Report committee", parent = "exec", permissions = listOf("activities.report"),
        positions = listOf(chair),
        people = listOf(GroupPerson("m:2", "Sara", "2", "sara@bvism.mv", "gp_chair"), GroupPerson("n:teacher", "A teacher")))
    private val treasurer = Position("pos_t", "Treasurer", listOf("people.view"))
    private val ali = AccessEntry("ali@bvism.mv", true, false, listOf("people.list", "people.view"), position = "pos_t", extras = emptyList())
    private val sara = AccessEntry("sara@bvism.mv", true, false, listOf("audit.view"), extras = listOf("audit.view"))
    private val me = AccessEntry("me@bvism.mv", true, false, listOf("access.manage"), extras = listOf("access.manage"))
    private val boss = AccessEntry("boss@bvism.mv", true, true, emptyList())
    private val everyone = listOf(ali, sara, me, boss)

    @Test
    fun whatAGroupAndItsPositionsGiveReachesOnlyItsPeopleWithAnEmail() {
        assertEquals(listOf("activities.report", "activities.edit"), report.permissionsOf(sara))
        assertEquals(emptyList<String>(), report.permissionsOf(ali))
        // Everything the group can give: to everyone, and through its positions, with what they include.
        assertEquals(listOf("activities.view", "activities.edit", "activities.report"), report.reach(emptyList()))
        // A closed group gives nothing; its record stays.
        assertEquals(emptyList<String>(), report.copy(closed = true).permissionsOf(sara))
    }

    @Test
    fun holdersOfTheGroupsOrganisationPositionsAreInIt_andItReachesWhatThosePositionsDo() {
        val board = exec.copy(people = emptyList(), orgPositions = listOf("pos_t"), permissions = listOf("audit.view"))
        assertTrue(board.includes(ali))
        assertEquals(listOf("audit.view"), board.permissionsOf(ali))
        assertFalse(board.includes(sara))
        assertEquals(listOf("people.list", "people.view", "audit.view"), board.reach(listOf(treasurer)))
    }

    @Test
    fun aCommitteeFollowingTheBoardsTerms_isBetweenTermsUntilItsOwnNewTermBegins() {
        // Owner, 2026-12-06: the new board chooses the committees' people at a meeting some days after its term begins.
        val board = Group("board", "Executive committee", termStartedOn = "2027-01-01")
        val committee = Group("c", "Education committee", parent = "board", termStartedOn = "2025-01-05", followsParentTerms = true)
        assertEquals("2027-01-01", committee.betweenTermsSince(listOf(board, committee)))
        assertEquals(null, committee.copy(termStartedOn = "2027-01-10").betweenTermsSince(listOf(board, committee)))
        assertEquals(null, committee.copy(followsParentTerms = false).betweenTermsSince(listOf(board, committee)))
        assertEquals(null, committee.betweenTermsSince(listOf(board.copy(termStartedOn = ""), committee)))
    }

    @Test
    fun whoServedWhenIsKept_whenSomeoneLeavesOrANewTermStarts() {
        val g = report.copy(termStartedOn = "2026-01-01")
        val left = g.without(g.people.first(), "2026-06-30")
        assertEquals(listOf("A teacher"), left.people.map { it.name })
        assertEquals(PastPerson("Sara", "2", "sara@bvism.mv", "Chair", "2026-01-01", "2026-06-30"), left.past.single())
        val kept = g.copy(termName = "6th term").newTerm("2027-01-01", "7th term", g.people.map { it.key }.toSet())
        assertEquals(2, kept.people.size)
        assertEquals(listOf("2027-01-01", "2027-01-01"), kept.people.map { it.since })
        assertEquals(2, kept.past.size)
        // Those who served until the day before the new term (owner, 2026-12-06: the election day, not only today).
        assertEquals(listOf("2026-12-31", "2026-12-31"), kept.past.map { it.to })
        assertTrue(g.newTerm("2027-01-01", "", emptySet()).people.isEmpty())
        // Chosen one by one: only those ticked go on, all kept as having served.
        val one = g.newTerm("2027-01-01", "", setOf(g.people.last().key))
        assertEquals(listOf(g.people.last().name), one.people.map { it.name })
        assertEquals(2, one.past.size)
        // The term before is kept with its name, days and who served; the new one has its own name.
        assertEquals("7th term", kept.termName)
        val before = kept.terms.single()
        assertEquals(listOf("6th term", "2026-01-01", "2026-12-31"), listOf(before.name, before.from, before.to))
        assertEquals(2, before.served.size)
    }

    @Test
    fun theRunningTermsRealDayAndEarlierTerms_withoutMovingAnyone() {
        // Said as it really was: everyone stays in the group.
        val g = report.copy(termStartedOn = "2025-03-01", termName = "7th term",
            terms = listOf(GroupTerm("t6", "6th term", "2022-03-01", "2025-02-28", listOf("Ahmed, Chair"))))
        assertEquals(report.people, g.people)
        assertTrue(g.past.isEmpty())
        val back = mv.mns.ngo.data.GroupsSource.read(g.id, mv.mns.ngo.data.GroupsSource.write(g, emptyList()))
        assertEquals(listOf("7th term", "2025-03-01"), listOf(back.termName, back.termStartedOn))
        assertEquals(g.terms, back.terms)
    }

    @Test
    fun aGroupsWorkIsSeenByItsPeopleItsMonitorsAndTheGroupAboveWhenShared() {
        val all = listOf(exec, report)
        assertTrue(report.seesWork(sara, all))
        assertFalse(report.seesWork(ali, all))
        assertTrue(report.copy(monitors = listOf("ali@bvism.mv")).seesWork(ali, all))
        // By position (owner, 2026-11-12): whoever holds it, and only while they hold it.
        val president = ali.copy(position = "president")
        assertTrue(report.copy(monitorPositions = listOf("president")).seesWork(president, all))
        assertFalse(report.copy(monitorPositions = listOf("president")).seesWork(ali.copy(position = "treasurer"), all))
        val saved = mv.mns.ngo.data.GroupsSource.read("r", mv.mns.ngo.data.GroupsSource.write(report.copy(monitorPositions = listOf("president")), emptyList()))
        assertEquals(listOf("president"), saved.monitorPositions)
        assertTrue(report.copy(shareWithParent = true).seesWork(ali, all))
        // Those who run the organisation see every group's work (owner, 2026-12-02): the owner, and anyone allowed to
        // manage the organisation; nobody else outside it.
        assertTrue(report.seesWork(boss, all))
        assertTrue(report.seesWork(me.copy(permissions = listOf("org.manage")), all))
        assertFalse(report.seesWork(me, all))
    }

    @Test
    fun savingAGroupUpdatesItsPeople_andKeepsTheirOwn() {
        val updates = Roles.updates(everyone, listOf(treasurer), listOf(treasurer), listOf(exec), listOf(exec, report), "me@bvism.mv")
        val sara = updates.single()
        assertEquals("sara@bvism.mv", sara.email)
        assertEquals(listOf("activities.view", "activities.edit", "activities.report", "audit.view"), sara.permissions)
        assertEquals(listOf("audit.view"), sara.extras)
        // Leaving the group takes away only what it gave.
        val before = everyone.map { if (it.email == "sara@bvism.mv") sara else it }
        val left = report.copy(people = report.people.filter { it.email != "sara@bvism.mv" })
        assertEquals(listOf("audit.view"), Roles.updates(before, listOf(treasurer), listOf(treasurer), listOf(exec, report), listOf(exec, left),
            "me@bvism.mv").single().permissions)
    }

    @Test
    fun theLadderIsInOrder_andAGroupCannotBeSetUpByOneBelowIt() {
        val events = Group("events", "Events team", parent = "report")
        val volunteers = Group("vol", "Volunteers")
        val ladder = Group.inLadderOrder(listOf(events, volunteers, report, exec)).map { (g, depth) -> g.id to depth }
        assertEquals(listOf("exec" to 0, "report" to 1, "events" to 2, "vol" to 0), ladder)
        assertEquals(setOf("report", "events"), Group.withBelow("report", listOf(exec, report, events)))
        assertEquals(listOf("report", "exec"), Group.ancestorsOf("report", listOf(exec, report, events)))
    }

    @Test
    fun peopleInAGroupWithManageGroupsChangeOnlyTheGroupsItSetUp() {
        val manager = Membership("org", "BVISM", owner = false, status = Membership.Status.Open, permissions = listOf("groups.manage"))
        val all = listOf(exec, report)
        assertTrue(canChangeGroup(manager, "me@bvism.mv", report, "exec", all))
        assertTrue(canChangeGroup(manager, "me@bvism.mv", null, "exec", all))
        // Not their own group, nor one at the top.
        assertFalse(canChangeGroup(manager, "me@bvism.mv", exec, null, all))
        assertFalse(canChangeGroup(manager.copy(permissions = emptyList()), "me@bvism.mv", report, "exec", all))
        assertTrue(canChangeGroup(manager.copy(permissions = listOf("org.manage")), "x@bvism.mv", exec, null, all))
    }

    @Test
    fun aGroupIsMadeWithItsPeople_includingSomeoneFromOutside() {
        var saved: Group? = null
        compose.setContent {
            NgoTheme {
                GroupPage(existing = null, all = listOf(exec), aboveOptions = listOf(exec), topAllowed = true, limit = { null },
                    people = listOf(GroupCandidate("m:1", "Ali Hassan", "1", "ali@bvism.mv"),
                        GroupCandidate("p:v1", "Aishath Rasheed", null, null, "Volunteers", personId = "v1")), watchers = emptyList(),
                    busy = false, notice = null, onSave = { saved = it }, onCancel = {})
            }
        }
        // A new group opens on its profile; Done goes back to the parts, where Add saves.
        fun done() = compose.onNode(hasText("Done") and hasClickAction()).performScrollTo().performClick()
        compose.type("Group name", "executive committee")
        done()
        compose.onNode(hasText("Add") and hasClickAction()).performClick()
        // The name is wrong: its part opens again, with the reason on the field.
        assertEquals("There is already a group with this name.", compose.field("Group name").forScreenReaders().error)
        compose.type("Group name", "Class committee")
        compose.chooseFromDropDown("Set up by", "Executive committee")
        done()
        compose.tapRow("People and positions")
        // One search box: members first, then those with access and in People (owner, 2026-12-06).
        compose.onNode(hasText("Add people") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf("Members", "Ali Hassan. ali@bvism.mv", "Others with access and in People", "Aishath Rasheed. Volunteers", "Done"), compose.classicRows())
        compose.type("Name", "ali")
        compose.tapRow("Ali Hassan")
        // Someone new: added by name, a person in People once saved.
        compose.type("Name", "Mariyam, teacher")
        compose.tapRow("Add Mariyam, teacher as someone new")
        // A name like someone's in People asks first, and the same person is linked, never typed again.
        compose.type("Name", "aishath rasheed")
        compose.tapRow("Add aishath rasheed as someone new")
        compose.tapRow("Yes, the same as Aishath Rasheed, Volunteers")
        compose.tapRow("Done")
        done()
        compose.onNode(hasText("Add") and hasClickAction()).performClick()
        assertEquals("Class committee", saved?.name)
        assertEquals("exec", saved?.parent)
        assertEquals(listOf("Ali Hassan", "Mariyam, teacher", "Aishath Rasheed"), saved?.people?.map { it.name })
        assertEquals("v1", saved?.people?.last()?.personId)
        assertEquals(listOf("ali@bvism.mv"), saved?.emails)
    }

    @Test
    fun thoseHoldingAGroupsPositionsAreCountedOnce_evenWhenAlsoAddedByHand() {
        val g = Group("g", "Hingaa committee", orgPositions = listOf("raees", "secretary"),
            people = listOf(GroupPerson("e:ium@x.mv", "ium@x.mv", email = "ium@x.mv")))
        val holders = listOf(
            OfficeHolder("raees@x.mv", "raees", "Raees", "Hussain Shareef", "m1"),
            OfficeHolder("ium@x.mv", "secretary", "Hingaa secretary", "ium@x.mv"),
            OfficeHolder("sadhaam@x.mv", "secretary", "Hingaa secretary", "Mohamed Sadhaam", "m2"),
            OfficeHolder("media@x.mv", "media", "Media coordinator", "Abdul Razzag", "m3"))
        assertEquals(listOf("Hussain Shareef", "Mohamed Sadhaam"), g.byPosition(holders).map { it.name })
    }

    @Test
    fun someoneWhoLeavesAPositionHeldIt_butAnEmailRemovedAsAMistakeNeverDid() {
        val before = mv.mns.ngo.data.OfficeHolders(listOf(
            OfficeHolder("old@x.mv", "secretary", "Secretary", "Ali", "m1", "2025-01-01"),
            OfficeHolder("typo@gmial.com", "raees", "Raees", "typo@gmial.com", null, "2026-10-01")))
        // Ali is still in the list (turned off, or given no position): his time as secretary ended today.
        // The wrong email is gone from the list altogether: it simply goes.
        val after = mv.mns.ngo.data.OfficeHoldersSource.next(before, emptyList(), setOf("old@x.mv"), "2026-10-26")
        assertEquals(listOf("old@x.mv"), after.past.map { it.email })
        assertEquals("2026-10-26", after.past.single().to)
        assertTrue(after.now.isEmpty())
    }

    @Test
    fun aPositionRemovedFromAGroupNoLongerChairsTakesMinutesOrApproves() {
        val g = Group("g", "Board", chairs = listOf("p1", "p2"), minuteTakers = listOf("p1"), approval = "p1")
        val after = g.withoutPlace("p1")
        assertEquals(listOf("p2"), after.chairs)
        assertTrue(after.minuteTakers.isEmpty())
        assertEquals(Group.MOST, after.approval)
    }

    @Test
    fun theGroupKeepsWhoRecordsItsMeetingsFlat_forTheDatabaseRules() {
        val g = Group("g", "Board", positions = listOf(GroupPosition("gp1", "Secretary")),
            people = listOf(GroupPerson("m:1", "Ali", "1", "ali@x.mv", "gp1"), GroupPerson("m:2", "Aminath", "2", "am@x.mv")),
            orgPositions = listOf("raees"), chairs = listOf("raees"), minuteTakers = listOf("gp1"), noticeApproval = true)
        val written = mv.mns.ngo.data.GroupsSource.write(g, emptyList())
        assertEquals(listOf("ali@x.mv"), written["recorders"])
        assertEquals(listOf("raees"), written["recorderPositions"])
        // Nobody chosen to plan: none listed (those who record plan); chairs by position.
        assertEquals(emptyList<String>(), written["plannerEmails"])
        assertEquals(listOf("raees"), written["chairPositions"])
        assertEquals(g.copy(ancestors = emptyList()), mv.mns.ngo.data.GroupsSource.read("g", written))
    }

    @Test
    fun anyoneInTheGroup_chairsAndPlans_asTheRulesReadIt() {
        val team = exec.copy(chairs = listOf(mv.mns.ngo.data.Places.EVERYONE), planners = listOf(mv.mns.ngo.data.Places.EVERYONE),
            orgPositions = listOf("pos_t"))
        // Everyone added to it, with or without a position, and whoever is in it by an organisation position.
        assert(team.holds(team.chairs, me))
        assert(team.holds(team.chairs, ali))
        assert(!team.holds(team.chairs, sara))
        val written = mv.mns.ngo.data.GroupsSource.write(team, emptyList())
        assertEquals(listOf("ali@bvism.mv", "me@bvism.mv"), written["chairEmails"])
        assertEquals(listOf("pos_t"), written["chairPositions"])
        assertEquals(listOf("ali@bvism.mv", "me@bvism.mv"), written["plannerEmails"])
        // A chosen position still means only its holders.
        assert(!report.holds(listOf("gp_chair"), me))
    }

    @Test
    fun leavingAGroupWithChangesNotSaved_asksFirst_andSaveIsAtTheTop() {
        // Owner, 2026-12-02: positions and meeting choices were lost by going back before Save.
        var saved: Group? = null
        var left = false
        compose.setContent {
            NgoTheme {
                GroupPage(existing = exec, all = listOf(exec), aboveOptions = emptyList(), topAllowed = true, limit = { null },
                    people = emptyList(), watchers = emptyList(), busy = false, notice = null,
                    onSave = { saved = it }, onCancel = { left = true })
            }
        }
        compose.tapRow("Group profile")
        compose.type("What it is for (optional)", "Runs the society")
        compose.onNode(hasText("Done") and hasClickAction()).performScrollTo().performClick()
        assert(compose.classicRows().any { it.startsWith("Changes not saved yet") }) { compose.classicRows() }
        compose.tapRow("Cancel")
        assert(!left)
        compose.onNodeWithText("The changes to Executive committee are not saved yet.").assertExists()
        compose.tapRow("Stay here")
        compose.tapRow("Cancel")
        compose.tapRow("Save them")
        assertEquals("Runs the society", saved?.purpose)
        compose.tapRow("Cancel")
        compose.tapRow("Leave without saving")
        assert(left)
    }

    @Test
    fun auditorRound4_whoApprovesTheMinutesIsKeptFlatForTheRules() {
        val g = Group("edu", "Education committee", approval = "gp_sec",
            people = listOf(GroupPerson("k1", "Aisha", email = "aisha@bvism.mv", position = "gp_sec"), GroupPerson("k2", "Ali", email = "ali@bvism.mv")))
        assertEquals(listOf("aisha@bvism.mv"), g.approverFields()["approverEmails"])
        // Most of the group, or no approval: nobody by place.
        assertEquals(emptyList<String>(), g.copy(approval = Group.MOST).approverFields()["approverEmails"])
        assertEquals(emptyList<String>(), g.copy(approval = Group.MOST).approverPlaces)
    }

    /** Owner, 2026-12-21: every screen live. Someone else's change reaches an open group page at once. */
    @Test
    fun someoneElsesChange_reachesTheOpenGroupPageAtOnce() {
        var stored by mutableStateOf(exec)
        var base: Group? = null
        var saved: Group? = null
        compose.setContent {
            NgoTheme {
                GroupPage(existing = stored, all = listOf(stored), aboveOptions = emptyList(), topAllowed = true, limit = { null },
                    people = emptyList(), watchers = emptyList(), busy = false, notice = null,
                    onSave = { saved = it }, onCancel = {}, onBase = { base = it })
            }
        }
        // Nothing changed here: their change is simply taken in.
        stored = exec.copy(purpose = "Runs the society day to day")
        compose.waitForIdle()
        assertEquals(stored, base)
        assert("Show their version" !in compose.classicRows())
        // Changed here, then theirs again: said at once, theirs one tap away.
        compose.tapRow("Group profile")
        compose.type("What it is for (optional)", "Mine")
        compose.onNode(hasText("Done") and hasClickAction()).performScrollTo().performClick()
        stored = stored.copy(name = "Executive board")
        compose.waitForIdle()
        assert("Show their version" in compose.classicRows()) { compose.classicRows() }
        compose.tapRow("Show their version")
        assertEquals("Executive board", base?.name)
        assert("Show their version" !in compose.classicRows())
    }

    @Test
    fun meetingKindsFollowTheGroupsPlaceUntilChosen() {
        // Reviewer, 2026-12-21: the general assembly three kinds, a main committee two, a group under another just one.
        val m = mv.mns.ngo.data.Meeting
        assertEquals(listOf(m.ORDINARY, m.SPECIAL, m.ANNUAL), mv.mns.ngo.data.Group("ga", "General Assembly", allMembers = true).meetingKindsNow)
        assertEquals(listOf(m.ORDINARY, m.SPECIAL), mv.mns.ngo.data.Group("ex", "Executive").meetingKindsNow)
        assertEquals(listOf(m.ORDINARY), mv.mns.ngo.data.Group("w", "Working group", parent = "ex").meetingKindsNow)
        val chosen = mv.mns.ngo.data.Group("w", "Working group", parent = "ex", meetingKinds = listOf(m.ORDINARY, m.OTHER))
        val back = mv.mns.ngo.data.GroupsSource.read("w", mv.mns.ngo.data.GroupsSource.write(chosen, emptyList()))
        assertEquals(listOf(m.ORDINARY, m.OTHER), back.meetingKindsNow)
    }
}
