package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertCountEquals
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Everyone
import mv.mns.ngo.data.EveryoneEntry
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.PeopleRole
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.data.RolesSource
import mv.mns.ngo.ui.access.LocalPeopleRoles
import mv.mns.ngo.ui.access.PermissionChecks
import mv.mns.ngo.ui.people.EveryoneScreen
import mv.mns.ngo.ui.people.PersonScreen
import mv.mns.ngo.ui.people.RolePersonEditScreen
import mv.mns.ngo.ui.people.RolePersonScreen
import mv.mns.ngo.ui.people.RolesSetupScreen
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** People in the organisation's own roles (volunteers, people it serves...), apart from the members register. */
@RunWith(RobolectricTestRunner::class)
class PeopleRolesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val volunteers = PeopleRole("rvol", "Volunteers")
    private val phone = FormField("fphone", "Phone", FieldType.Phone, askedOf = listOf("rvol"))
    private val form = MemberForm(listOf(phone))

    /** The names of the text fields on screen (a member's name is not one: it is changed in Members). */
    private fun fieldNames(): List<String> {
        compose.waitForIdle()
        fun find(v: android.view.View): List<android.widget.EditText> = when (v) {
            is android.widget.EditText -> listOf(v)
            is android.view.ViewGroup -> (0 until v.childCount).flatMap { find(v.getChildAt(it)) }
            else -> emptyList()
        }
        return find(compose.activity.window.decorView).map { it.hint.toString() }
    }

    /** Presses a button; one in a page's fixed top part is not inside the scrolling part. */
    private fun tap(text: String) {
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun aRolesPermissionsAreNamedByItsPermanentId_soRenamingKeepsWhoMaySeeIt() {
        assertEquals("people.role.rvol.view", volunteers.viewPermission)
        assertEquals("people.role.rvol.edit", volunteers.copy(name = "Helpers").editPermission)
        assertEquals("people.role.rvol.sensitive", volunteers.sensitivePermission)
        // A new id is letters and digits only, as permission names and paths need.
        assert(Regex("r[a-z0-9]{10}").matches(PeopleRole.newId()))
    }

    @Test
    fun aRoleNeedsAName_thatNoOtherRoleHas() {
        val roles = listOf(volunteers, PeopleRole("rdon", "Donors"))
        assertEquals(R.string.roles_name_missing, PeopleRole.nameProblem("  ", roles, null))
        assertEquals(R.string.roles_name_taken, PeopleRole.nameProblem(" volunteers ", roles, null))
        // Keeping its own name while renaming is fine.
        assertNull(PeopleRole.nameProblem("Volunteers", roles, "rvol"))
        assertNull(PeopleRole.nameProblem("People we help", roles, null))
    }

    @Test
    fun theHistorySaysWhichRolesWereAddedRenamedOrTurnedOff() {
        val before = listOf(volunteers, PeopleRole("rdon", "Donors"))
        val after = listOf(volunteers.copy(name = "Helpers"), PeopleRole("rdon", "Donors", on = false), PeopleRole("rnew", "People we help"))
        assertEquals(listOf("@role_renamed:Volunteers>Helpers", "@role_off:Donors", "@role_added:People we help"), RolesSource.roleChanges(before, after))
    }

    @Test
    fun rolesAreReadAsSaved_andARoleIsInUseUnlessTurnedOff() {
        val stored = listOf(mapOf("id" to "rvol", "name" to "Volunteers"), mapOf("id" to "rdon", "name" to "Donors", "on" to false), mapOf("name" to "no id"))
        assertEquals(listOf(volunteers, PeopleRole("rdon", "Donors", on = false)), RolesSource.rolesOf(stored))
    }

    @Test
    fun eachRoleHasItsOwnPermissionsWithTheMembers_andChangingIncludesSeeing() {
        val chosen = mutableStateOf(emptyList<String>())
        compose.setContent {
            CompositionLocalProvider(LocalPeopleRoles provides listOf(volunteers, PeopleRole("rold", "Old role", on = false))) {
                NgoTheme { mv.mns.ngo.ui.Page { PermissionChecks(chosen.value, enabled = true) { chosen.value = it } } }
            }
        }
        tap("Members")
        compose.onNode(hasText("Add and change Volunteers") and isToggleable()).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("people.role.rvol.edit"), chosen.value)
        compose.onNode(hasText("See Volunteers") and isToggleable()).assertIsOn().assertIsNotEnabled()
        compose.onAllNodesWithText("Included in: Add and change Volunteers").assertCountEquals(1)
        // A role turned off is not offered (unless someone still has its permission).
        compose.onAllNodesWithText("See Old role").assertCountEquals(0)
    }

    @Test
    fun addingSomeone_asksTheirNameAndTheRolesQuestions_andStartsToday() {
        var saved: List<Any?>? = null
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, form, form.inUse, existing = null, member = null, busy = false, notice = null, otherNames = listOf("Mariyam"),
                    onSave = { name, current, since, until, answers, _, _ -> saved = listOf(name, current, since, until, answers) }, onCancel = {})
            }
        }
        compose.onNodeWithText("Add a person to Volunteers").assertExists()
        tap("Add")
        compose.onNodeWithText("Please enter their full name.").assertExists()
        assertNull(saved)
        compose.type("Full name", "Hassan")
        compose.type("Phone", "7771234")
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf("Hassan", true, Conditions.today(), "", mapOf("fphone" to "7771234")), saved)
    }

    @Test
    fun aMemberAddedToARole_keepsTheirNameFromMembers() {
        var savedName: String? = null
        val member = Person("p1", "Aminath Ali")
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, MemberForm(emptyList()), emptyList(), existing = null, member = member, busy = false, notice = null, otherNames = emptyList(),
                    onSave = { name, _, _, _, _, _, _ -> savedName = name }, onCancel = {})
            }
        }
        compose.onNodeWithText("Name: Aminath Ali. A member's name is changed in Members.").assertExists()
        assertEquals(emptyList<String>(), fieldNames())
        tap("Add")
        compose.waitForIdle()
        assertEquals("Aminath Ali", savedName)
    }

    @Test
    fun someoneWhoStops_isKeptWithTheDateTheyStopped() {
        var saved: List<Any?>? = null
        val existing = RolePerson("v1", "Hassan", since = "2026-01-05")
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, form, emptyList(), existing = existing, member = null, busy = false, notice = null, otherNames = emptyList(),
                    onSave = { name, current, since, until, _, _, _ -> saved = listOf(name, current, since, until) }, onCancel = {})
            }
        }
        compose.onNode(hasText("Now in Volunteers") and isToggleable()).performScrollTo().performClick()
        tap("Save")
        compose.waitForIdle()
        assertEquals(listOf("Hassan", false, "2026-01-05", Conditions.today()), saved)
    }

    private val served = PeopleRole("rserved", "People we help")
    private val aminath = Person("p1", "Aminath")
    private val former = Person("p2", "Ibrahim", current = false)
    private val people = mapOf(
        "rvol" to listOf(RolePerson("p1", "Aminath", member = true), RolePerson("v1", "Hassan"), RolePerson("v2", "Ali", current = false, until = "2026-06-30")),
        "rserved" to listOf(RolePerson("v1", "Hassan")))

    @Test
    fun aMemberStudentIsOnePerson_inMembersAndInStudents_asEveryGroupSwitchShows() {
        // Owner, 2026-12-30: the classes add a member student to Students under their member record.
        val students = PeopleRole(mv.mns.ngo.data.BuiltInGroups.STUDENTS, "Students")
        val all = Everyone.merge(listOf(aminath), mapOf(students.id to listOf(RolePerson("p1", "Aminath", member = true),
            RolePerson("s1", "Zara"))), listOf(students))
        assertEquals(listOf("Aminath", "Zara"), all.map { it.name })
        assertEquals(listOf("Aminath", "Zara"), all.filter { it.inGroup(students.id) }.map { it.name })
        assertEquals(listOf("Aminath"), all.filter { it.inGroup(Everyone.MEMBERS) }.map { it.name })
        assertEquals(listOf("Aminath", "Zara"), all.filter { it.currentIn(Everyone.ALL) }.map { it.name })
        assertEquals(aminath, all.first { it.id == "p1" }.member)
    }

    @Test
    fun onePersonInSeveralPlaces_isOneEntry_withEverythingTheyBelongTo() {
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        assertEquals(listOf("Ali", "Aminath", "Hassan", "Ibrahim"), all.map { it.name })
        val hassan = all.first { it.id == "v1" }
        assertEquals(listOf("Volunteers", "People we help"), hassan.roles.map { it.first.name })
        val member = all.first { it.id == "p1" }
        assertEquals(aminath, member.member)
        assertEquals(listOf("Volunteers"), member.roles.map { it.first.name })
        // In a group now, or left: a former member who is nowhere else has left everything.
        assertEquals(listOf("Aminath", "Hassan"), all.filter { it.currentIn(Everyone.ALL) }.map { it.name })
        assertEquals(listOf("Aminath"), all.filter { it.currentIn(Everyone.MEMBERS) }.map { it.name })
        assertEquals(listOf("Ali", "Aminath", "Hassan"), all.filter { it.inGroup("rvol") }.map { it.name })
        // A finance contact linked to someone joins them (for their money); one linked to no one (a shop) is not a person.
        val withContacts = Everyone.merge(listOf(aminath), people, listOf(volunteers), listOf(
            mv.mns.ngo.data.Contact("c1", "Aminath", detail = "7712345", member = "p1"), mv.mns.ngo.data.Contact("c2", "Ever Fresh")))
        assertEquals(listOf("Ali", "Aminath", "Hassan"), withContacts.map { it.name })
        assertEquals(listOf("c1"), withContacts.first { it.id == "p1" }.contacts.map { it.id })
        // A role the reader may not see adds nobody.
        assertEquals(listOf("Aminath", "Ibrahim"), Everyone.merge(listOf(aminath, former), people, emptyList()).map { it.name })
    }

    @Test
    fun aGroupShown_hasMembersOwnTools_filterOneAnswerAndExport_onThoseItsFilterShows() {
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        val opened = mutableListOf<String>()
        val onlyAli = mutableStateOf(false)
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = "rvol", onGroup = {},
                    canSetUp = false, notice = null, returnTo = null, onAdd = null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {},
                    filterLine = "Everyone", onFilter = { opened += "filter" },
                    matches = { !onlyAli.value || it.name == "Ali" },
                    onSetAnswer = { opened += "set" }, onExport = { opened += "export" })
            }
        }
        val inVolunteers = all.count { it.inGroup("rvol") }
        compose.tapRow("Filter: Everyone")
        compose.tapRow("Set one answer for the $inVolunteers shown")
        compose.tapRow("Export the $inVolunteers shown")
        assertEquals(listOf("filter", "set", "export"), opened)
        // The filter narrows the list and what the tools act on.
        onlyAli.value = true
        compose.waitForIdle()
        assert("Export the 1 shown" in compose.classicRows()) { compose.classicRows() }
        assert(compose.classicRows().none { it.startsWith("Hassan") }) { compose.classicRows() }
    }

    @Test
    fun oneQuestion_canBeRequiredOfOneGroupAndNotAnother_andAnIdentifyingAnswerFindsTheSamePerson() {
        // Owner, 2026-12-02: "ID card required for members, not for others".
        val idCard = mv.mns.ngo.data.FormField("id", "ID card", mv.mns.ngo.data.FieldType.Text, required = true, unique = true,
            askedOf = listOf(Everyone.MEMBERS, "rvol"), requiredOf = listOf(Everyone.MEMBERS))
        val older = idCard.copy(id = "old", requiredOf = emptyList())
        val form = mv.mns.ngo.data.MemberForm(listOf(idCard, older))
        assertEquals(true, mv.mns.ngo.data.PeopleAnswers.askedFor(form, listOf(Everyone.MEMBERS)).first { it.id == "id" }.required)
        assertEquals(false, mv.mns.ngo.data.PeopleAnswers.askedFor(form, listOf("rvol")).first { it.id == "id" }.required)
        // Saved before this: required for every group it is asked of, as it was.
        assertEquals(true, mv.mns.ngo.data.PeopleAnswers.askedFor(form, listOf("rvol")).first { it.id == "old" }.required)
        assertEquals(listOf("old"), mv.mns.ngo.data.PeopleAnswers.missing(form, listOf("rvol"), emptyMap(), true).map { it.id })
        // Who already gave an identifying answer, written however (spaces, case), never the person being filled in.
        val known = mapOf("p1" to mapOf<String, Any>("id" to "A 123456"), "p2" to mapOf<String, Any>("id" to "A999"))
        assertEquals(mapOf("a123456" to "p1", "a999" to "p2"), mv.mns.ngo.data.PeopleAnswers.taken(form, known, null)["id"])
        assertEquals(mapOf("a999" to "p2"), mv.mns.ngo.data.PeopleAnswers.taken(form, known, "p1")["id"])
    }

    @Test
    fun aPersonsDetails_cannotShareAnIdentifyingAnswerWithSomeoneElse() {
        val idCard = mv.mns.ngo.data.FormField("id", "ID card", mv.mns.ngo.data.FieldType.Text, unique = true, askedOf = listOf("rvol"))
        val form = mv.mns.ngo.data.MemberForm(listOf(idCard))
        var saved = false
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.people.PersonEditScreen("Hassan", form, listOf(idCard), emptyMap(), "", busy = false, notice = null,
                    onSave = { _, _ -> saved = true }, onCancel = {},
                    taken = mapOf("id" to mapOf("a123456" to mv.mns.ngo.ui.people.SameCandidate("p1", "Aminath", "Member", true))))
            }
        }
        compose.type("ID card", "a 123456")
        compose.onNodeWithText("Save", substring = false).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(false, saved)
        compose.onNodeWithText("ID card: Aminath already has this answer, and two people can't share it.").assertExists()
    }

    @Test
    fun recordsWithNamesWrittenAlike_areOfferedToJoin_neverTwoMembers_andNotAgainOnceSaidApart() {
        // Owner, 2026-12-02: a guest who is also paid, recorded twice; "the system is not doing any job here".
        val l = mv.mns.ngo.data.LikelySame
        assert(l.alike("Ahmed Ali", "ahmed  ali"))
        // Word order matters (owner, 2026-12-03): two different people.
        assert(!l.alike("Ahmad Muhammad", "Muhammad Ahmad"))
        assert(!l.alike("Ali Ahmed", "Ahmed Ali"))
        assert(l.alike("Abdul Rahman Ali", "Abdulrahman Ali"))
        assert(l.alike("Ahmed Ali", "Ahmed Ali Manik"))
        assert(!l.alike("Ali Manik", "Ahmed Ali Manik")) // not where the longer name starts
        assert(!l.alike("Ahmed Ali", "Ali Ahmed Manik"))
        assert(l.alike("Mr. Ahmed Ali", "Ahmed Ali"))
        assert(l.alike("Aminath Shiyana", "Aminath Shiyaana"))
        assert(l.alike("Abdulla Jinah", "Abdullah Jinah"))
        assert(!l.alike("Ali", "Ali Ahmed")) // one word is too little
        assert(!l.alike("Ahmed Ali", "Hassan Ali"))
        assert(!l.alike("Ali", "Ala"))
        val guestRole = PeopleRole("guests", "Guests")
        val payRole = PeopleRole("payees", "Paid or paying")
        val guest = EveryoneEntry("g1", null, listOf(guestRole to RolePerson("g1", "Ahmed Ali")))
        val paid = EveryoneEntry("p1", null, listOf(payRole to RolePerson("p1", "Ahmed  Ali")))
        val member = EveryoneEntry("m1", Person("m1", "Ahmed Ali"), emptyList())
        val member2 = EveryoneEntry("m2", Person("m2", "Ahmed Ali"), emptyList())
        val all = listOf(guest, paid, member, member2)
        val pairs = l.pairs(all, emptySet()) { true }.map { (a, b) -> l.key(a.id, b.id) }
        assert(l.key("m1", "m2") !in pairs) { pairs }
        assertEquals(5, pairs.size)
        val apart = setOf(l.key("g1", "p1"))
        assert(l.key("g1", "p1") !in l.pairs(all, apart) { true }.map { (a, b) -> l.key(a.id, b.id) })
        // Only records this person may join.
        assertEquals(listOf(l.key("g1", "p1")), l.pairs(all, emptySet()) { it.member == null }.map { (a, b) -> l.key(a.id, b.id) })
    }

    @Test
    fun aGroupByAnswers_fillsItselfFromTheAnswers_andIsShownWithTheOtherGroups() {
        // Owner, 2026-12-02: "blind people shown through the answers of specific questions".
        val sight = mv.mns.ngo.data.FormField("sight", "Sight", FieldType.Choice, choices = listOf("Blind", "Low vision"))
        val form = MemberForm(listOf(sight))
        val blind = mv.mns.ngo.data.AnswerGroup("a1", "Blind people", Everyone.MEMBERS,
            mv.mns.ngo.data.MemberFilter(mv.mns.ngo.data.MemberFilter.CURRENT, listOf(mv.mns.ngo.data.Condition("sight", listOf("Blind")))))
        val candidates = listOf(Person("m1", "Aminath") to mapOf<String, Any>("sight" to "Blind"),
            Person("m2", "Ibrahim") to mapOf<String, Any>("sight" to "Low vision"),
            Person("m3", "Hawwa", current = false) to mapOf<String, Any>("sight" to "Blind"))
        assertEquals(setOf("m1"), mv.mns.ngo.data.AnswerGroup.ids(blind, form, candidates, "2026-12-02"))
        // Kept and read back as it was.
        assertEquals(listOf(blind), mv.mns.ngo.data.AnswerGroup.fromStored(mv.mns.ngo.data.AnswerGroup.toStored(listOf(blind))))
        // A name another group has is refused.
        assertEquals(R.string.roles_name_taken, mv.mns.ngo.data.AnswerGroup.nameProblem("volunteers", emptyList(), listOf("Volunteers"), null))
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        val group = mutableStateOf(Everyone.ALL)
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = group.value,
                    onGroup = { group.value = it }, canSetUp = false, notice = null, returnTo = null, onAdd = null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {},
                    byAnswers = mapOf("a1" to mv.mns.ngo.ui.people.ByAnswers("Blind people", Everyone.MEMBERS, setOf(aminath.id))))
            }
        }
        compose.chooseFromRow("Show", "Blind people (by answers), 1")
        val rows = compose.classicRows()
        assert(rows.any { it.startsWith("Aminath") }) { rows }
        assert(rows.none { it.startsWith("Hassan") }) { rows }
    }

    @Test
    fun aGroupByAnswers_isSetUpDirectly_takenFromEveryoneMembersOrAGroup() {
        // Owner, 2026-12-02: "link the questions to the groups".
        val draft = mutableStateOf(mv.mns.ngo.data.AnswerGroup("a1", "", Everyone.ALL, mv.mns.ngo.data.MemberFilter()))
        var ruleAsked = false
        var saved: mv.mns.ngo.data.AnswerGroup? = null
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.members.AnswerGroupSetupScreen(draft.value, kept = false,
                    bases = listOf(Everyone.ALL to "Everyone, in any group", Everyone.MEMBERS to "Members", "rvol" to "Volunteers"),
                    rule = "", count = null, busy = false, notice = null,
                    onChange = { draft.value = it }, onRule = { ruleAsked = true }, onSave = { saved = it }, onRemove = {}, onBack = {})
            }
        }
        compose.type("Name of the group", "Blind people")
        compose.onNodeWithText("Choose which answers bring people in").performScrollTo().performClick()
        assertEquals(true, ruleAsked)
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("Blind people", saved?.name)
        assertEquals(Everyone.ALL, saved?.base)
    }

    @Test
    fun aGroupAddedToByHand_alsoTakesInThoseWhoseAnswersMatch_eachShownOnce() {
        // Owner, 2026-12-03: "the blind people of the country", members among them, so the count is right.
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = "rserved", onGroup = {},
                    canSetUp = false, notice = null, returnTo = null, onAdd = null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {},
                    alsoIn = mapOf("rserved" to listOf(mv.mns.ngo.ui.people.ByAnswers("Blind members", Everyone.MEMBERS, setOf(aminath.id)))))
            }
        }
        val rows = compose.classicRows()
        assert(rows.any { it.startsWith("Hassan") }) { rows } // added by hand
        assert(rows.any { it.startsWith("Aminath") }) { rows } // brought in by her answers
        assertEquals(1, rows.count { it.startsWith("Aminath") })
    }

    @Test
    fun aGroupByAnswers_hasTheGroupTools_filterAndExport() {
        // Owner, 2026-12-03: the group tools' limits lifted for groups by answers.
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        var exported = false
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = "a1", onGroup = {},
                    canSetUp = false, notice = null, returnTo = null, onAdd = null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {}, filterLine = "everyone", onFilter = {},
                    onExport = { exported = true },
                    byAnswers = mapOf("a1" to mv.mns.ngo.ui.people.ByAnswers("Blind people", Everyone.MEMBERS, setOf(aminath.id))))
            }
        }
        assert("Filter: everyone" in compose.classicRows()) { compose.classicRows() }
        compose.tapRow("Export the 1 shown")
        assertEquals(true, exported)
    }

    @Test
    fun peopleSaysHowManyMayBeRecordedTwice_andOpensThem() {
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        var opened = false
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = Everyone.ALL, onGroup = {},
                    canSetUp = false, notice = null, returnTo = null, onAdd = null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {}, twice = 2, onTwice = { opened = true })
            }
        }
        compose.tapRow("2 pairs may be the same person recorded twice. Check them")
        assertEquals(true, opened)
    }

    @Test
    fun newMembersWaitingForApproval_areFirstInPeople_whateverGroupIsShown() {
        // Owner, 2026-12-02: they were only inside the members' tools, so applications from the website seemed lost.
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        val opened = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = "rvol", onGroup = {},
                    canSetUp = false, notice = null, returnTo = null, onAdd = null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {},
                    onOpenMembers = { opened += it }, applicationsWaiting = 3)
            }
        }
        compose.tapRow("3 new members waiting for approval")
        assertEquals(listOf(mv.mns.ngo.ui.members.START_APPLICATIONS), opened)
    }

    @Test
    fun everyoneIsInOneList_withAFilterByGroup() {
        val group = mutableStateOf(Everyone.ALL)
        val all = Everyone.merge(listOf(aminath, former), people, listOf(volunteers, served))
        compose.setContent {
            NgoTheme {
                EveryoneScreen(all, problem = null, roles = listOf(volunteers, served), canListMembers = true, group = group.value, onGroup = { group.value = it },
                    canSetUp = false, notice = null, returnTo = null,
                    onAdd = if (group.value == "rvol") ({}) else null,
                    onOpen = {}, onSetUp = {}, onReload = {}, onBack = {})
            }
        }
        var rows = compose.classicRows()
        assert(compose.classicHeading("Now, 2")) { rows }
        assert(rows.any { it.startsWith("Hassan") && it.contains("Volunteers; People we help") }) { rows }
        assert(rows.any { it.startsWith("Aminath") && it.contains("Member; Volunteers") }) { rows }
        compose.onAllNodesWithText("Add a person", substring = true).assertCountEquals(0)
        compose.chooseFromRow("Show", "Volunteers, 2")
        rows = compose.classicRows()
        assert(compose.classicHeading("Now, 2")) { rows }
        assert(compose.classicHeading("No longer, 1")) { rows }
        assert(rows.any { it.startsWith("Ali") && it.contains("Volunteers until") }) { rows }
        // Adding to the group shown is at the top, out of the list.
        compose.onNodeWithText("Add a person to Volunteers").assertExists()
        compose.chooseFromRow("Show", "Members, 1")
        rows = compose.classicRows()
        assert(rows.none { it.startsWith("Hassan") }) { rows }
    }

    @Test
    fun aPersonsPage_saysEverythingTheyBelongTo_eachOpeningItsDetails() {
        val opened = mutableListOf<String>()
        val entry = Everyone.merge(listOf(aminath.copy(joinedOn = "2019-03-01")), people, listOf(volunteers)).first { it.id == "p1" }
        compose.setContent {
            NgoTheme {
                PersonScreen(entry, notice = null, returnTo = null, onOpenMember = { opened += "member" }, onOpenRole = { opened += it.id }, onBack = {})
            }
        }
        val rows = compose.classicRows()
        assert(compose.classicHeading("What they belong to")) { rows }
        compose.tapRow("Member since")
        compose.tapRow("In Volunteers")
        assertEquals(listOf("member", "rvol"), opened)
    }

    @Test
    fun removingSomeoneAddedByMistake_isAskedFirst() {
        var deleted = false
        compose.setContent {
            NgoTheme {
                RolePersonScreen(volunteers, RolePerson("v1", "Hassan", since = "2026-01-05"),
                    canEdit = true, busy = false, notice = null, onEdit = {}, onDelete = { deleted = true }, onBack = {})
            }
        }
        compose.tapRow("Remove, added by mistake")
        compose.waitForIdle()
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog() as android.app.AlertDialog
        assertEquals("Remove Hassan from Volunteers?", org.robolectric.Shadows.shadowOf(dialog).title.toString())
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        compose.waitForIdle()
        assertEquals(true, deleted)
    }

    @Test
    fun aNewRoleNeedsANameNoOtherRoleHas() {
        val added = mutableListOf<String>()
        compose.setContent {
            NgoTheme { RolesSetupScreen(listOf(volunteers), busy = false, notice = null, returnTo = null, onAdd = { added += it }, onOpen = {}, onQuestions = {}, onBack = {}) }
        }
        compose.type("New group", "volunteers")
        tap("Add group")
        compose.onNodeWithText("There is already a group with this name.").assertExists()
        assertEquals(emptyList<String>(), added)
    }

    @Test
    fun aFinanceContactIsLinkedToSomeoneInPeople_whoIsNotAMember() {
        var saved: mv.mns.ngo.data.Contact? = null
        val contact = mv.mns.ngo.data.Contact("c1", "hassan")
        val choices = listOf(mv.mns.ngo.data.Contact("@m:v1", "Hassan", "Volunteers", person = "v1"))
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.finance.ContactEditPage(contact, 0, busy = false, notice = null, onSave = { c, _ -> saved = c }, onRemove = {}, onCancel = {},
                    memberChoices = choices, otherOf = { if (it == "v1") "Hassan" to "Volunteers" else null })
            }
        }
        tap("This is someone in People")
        compose.tapRow("Hassan, Volunteers")
        compose.onNodeWithText("This is Hassan, in People (Volunteers). Their record there stays as it is.").assertExists()
        tap("Save")
        compose.waitForIdle()
        // Linked as someone in People, never as a member, and named as there.
        assertEquals(Triple("Hassan", "", "v1"), saved?.let { Triple(it.name, it.member, it.person) })
    }

    @Test
    fun aLinkedFinanceContact_showsTheirDetailsFromTheirRecord_andOpensIt() {
        // Owner, 2026-12-06: Mohamed Rasheed's contact showed its own empty boxes, not his phone and island from People.
        var opened = false
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.finance.ContactEditPage(mv.mns.ngo.data.Contact("c1", "Mohamed Rasheed", person = "v1"), 2, busy = false, notice = null,
                    onSave = { _, _ -> }, onRemove = {}, onCancel = {}, otherOf = { if (it == "v1") "Mohamed Rasheed" to "Volunteers" else null },
                    recordDetails = listOf("Phone" to "7771234", "Island" to "Hithadhoo"), onOpenRecord = { opened = true })
            }
        }
        compose.onNodeWithText("Phone: 7771234").assertExists()
        compose.onNodeWithText("Island: Hithadhoo").assertExists()
        // Only what is Finance's alone is kept on the contact: "Where" is their record's.
        assert(runCatching { compose.field("Where (place)") }.isFailure)
        assert(compose.field("Account or phone number").hint.toString().contains("bank account number"))
        tap("Open their record")
        assert(opened)
    }

    @Test
    fun othersInPeople_areThePeopleInRolesWhoAreNotMembers_eachOnceWithAllTheirRoles() {
        val others = mv.mns.ngo.ui.people.OthersInPeople.of(listOf(volunteers, served), people, memberIds = setOf("p1"))
        assertEquals(setOf("v1", "v2"), others.keys)
        assertEquals("Volunteers, People we help", others.getValue("v1").roles)
        assertEquals(false, others.getValue("v2").current)
    }

    @Test
    fun someoneNewWithTheNameOfSomeoneInTheRecords_isAskedSamePerson_neverJoinedByItself() {
        var saved: Pair<String, String?>? = null
        val elsewhere = listOf(mv.mns.ngo.ui.people.SameCandidate("p1", "Aminath Ali", "Member", member = true))
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, MemberForm(emptyList()), emptyList(), existing = null, member = null, busy = false, notice = null, otherNames = emptyList(),
                    onSave = { name, _, _, _, _, same, _ -> saved = name to same?.id }, onCancel = {}, elsewhere = elsewhere)
            }
        }
        compose.type("Full name", "aminath  ali")
        tap("Add")
        assertNull(saved)
        compose.onNodeWithText("Is aminath  ali someone already in your records?").assertExists()
        tap("Yes, the same as Aminath Ali (Member)")
        compose.waitForIdle()
        // Joined as the same person: their id, and their name as kept.
        assertEquals("Aminath Ali" to "p1", saved)
    }

    @Test
    fun someoneElseWithTheSameName_isAddedAsSomeoneNew() {
        var saved: Pair<String, String?>? = null
        val elsewhere = listOf(mv.mns.ngo.ui.people.SameCandidate("p1", "Aminath Ali", "Member", member = true))
        compose.setContent {
            NgoTheme {
                RolePersonEditScreen(volunteers, MemberForm(emptyList()), emptyList(), existing = null, member = null, busy = false, notice = null, otherNames = emptyList(),
                    onSave = { name, _, _, _, _, same, _ -> saved = name to same?.id }, onCancel = {}, elsewhere = elsewhere)
            }
        }
        compose.type("Full name", "Aminath Ali")
        tap("Add")
        tap("No, someone else")
        compose.waitForIdle()
        assertEquals("Aminath Ali" to null, saved)
    }

    @Test
    fun aPlaceOnHomeGivenToMembers_isPeoplesNow() {
        assertEquals(listOf("notices", "people", "finance"), mv.mns.ngo.ui.home.HomeLayout.movedIntoPeople(listOf("notices", "members", "finance")))
        assertEquals(listOf("people", "finance"), mv.mns.ngo.ui.home.HomeLayout.movedIntoPeople(listOf("people", "members", "finance")))
    }

    @Test
    fun withMembersShown_PeopleShowsTheRealMembersList_withItsToolsAndTheChoiceOfGroup() {
        // Owner, 2026-12-12: People's Members was a copy that needed "Filter, import or export members" to reach them.
        val chosen = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                val choice = mv.mns.ngo.ui.people.groupChoice(listOf(EveryoneEntry("p1", aminath, emptyList())), canListMembers = true,
                    roles = emptyList(), byAnswers = emptyMap(), alsoIn = emptyMap(), group = Everyone.MEMBERS) { chosen += it }
                mv.mns.ngo.ui.members.MembersListScreen(form = MemberForm.starter.copy(importOn = true), state = mv.mns.ngo.ui.members.MembersList.Loaded(listOf(aminath)),
                    canEdit = true, canSetUp = true, notice = null, returnTo = null, onAdd = {}, onOpen = {}, onSetUp = {}, onReload = {}, onBack = {},
                    onImport = {}, onExport = {}, groupChoice = choice)
            }
        }
        val rows = compose.classicRows()
        assertEquals(0, rows.indexOfFirst { it.startsWith("Show:") })
        assertTrue(rows.toString(), rows.containsAll(listOf("Export members", "Import members", "Set up members")))
        compose.chooseFromRow("Show", "Everyone, 1")
        assertEquals(listOf(Everyone.ALL), chosen)
    }

    private val island = FormField("fisland", "Island", FieldType.Text, askedOf = listOf(Everyone.MEMBERS, "rvol"))
    private val health = FormField("fhealth", "Health", FieldType.Text, required = true, askedOf = listOf("rserved"), sensitive = true)
    private val peopleForm = MemberForm(listOf(phone.copy(required = true), island, health))

    @Test
    fun eachQuestionIsAskedOfTheGroupsChosen_andMissingAnswersAreTheRequiredOnesSeen() {
        assertEquals(listOf("fphone", "fisland"), mv.mns.ngo.data.PeopleAnswers.askedOf(peopleForm, listOf("rvol")).map { it.id })
        assertEquals(listOf("fisland"), mv.mns.ngo.data.PeopleAnswers.askedOf(peopleForm, listOf(Everyone.MEMBERS)).map { it.id })
        assertEquals(listOf("fphone"), mv.mns.ngo.data.PeopleAnswers.missing(peopleForm, listOf("rvol"), mapOf("fphone" to " "), seesSensitive = false).map { it.id })
        // A sensitive question counts as missing only for those who may see it.
        assertEquals(emptyList<String>(), mv.mns.ngo.data.PeopleAnswers.missing(peopleForm, listOf("rserved"), emptyMap(), seesSensitive = false).map { it.id })
        assertEquals(listOf("fhealth"), mv.mns.ngo.data.PeopleAnswers.missing(peopleForm, listOf("rserved"), emptyMap(), seesSensitive = true).map { it.id })
    }

    @Test
    fun eachGroupHasItsOwnReadersChangersAndSensitiveReaders() {
        assertEquals(listOf("people.view", "people.edit", "people.sensitive"), mv.mns.ngo.data.PeopleGroups.readers(Everyone.MEMBERS))
        assertEquals(listOf("people.role.rvol.view", "people.role.rvol.edit", "people.role.rvol.sensitive"), mv.mns.ngo.data.PeopleGroups.readers("rvol"))
        assertEquals("people.role.rvol.edit", mv.mns.ngo.data.PeopleGroups.editor("rvol"))
        assertEquals("people.sensitive", mv.mns.ngo.data.PeopleGroups.sensitive(Everyone.MEMBERS))
    }

    @Test
    fun movingAQuestionWhileOneGroupIsShown_swapsItWithTheNextOneShown() {
        // Shown for Volunteers: Phone, then Island; Health (asked of people we help only) is not among them.
        val moved = mv.mns.ngo.ui.people.QuestionOrder.moved(peopleForm, "fisland", -1, "rvol")
        assertEquals(listOf("fisland", "fphone", "fhealth"), moved.fields.map { it.id })
        // The first one shown does not move up.
        assertEquals(peopleForm, mv.mns.ngo.ui.people.QuestionOrder.moved(peopleForm, "fphone", -1, "rvol"))
    }

    @Test
    fun sensitiveAnswersAreKeptOnlyWithThePersonsAgreement_andItsDate() {
        var saved: Pair<Map<String, Any?>, String>? = null
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.people.PersonEditScreen("Ali", peopleForm, listOf(health), start = emptyMap(), agreedOn = "", busy = false, notice = null,
                    onSave = { a, d -> saved = a to d }, onCancel = {})
            }
        }
        compose.type("Health (required)", "Diabetes")
        tap("Save")
        compose.onNodeWithText("Sensitive answers are kept only with the person's agreement. Tick that they agreed, or leave those answers empty.").assertExists()
        assertNull(saved)
        compose.onNode(hasText("They agreed to their sensitive details being kept") and isToggleable()).performScrollTo().performClick()
        tap("Save")
        compose.waitForIdle()
        assertEquals(mapOf<String, Any?>("fhealth" to "Diabetes") to Conditions.today(), saved)
    }

    @Test
    fun aNewQuestion_isAskedOfTheGroupShown_andCanBeAskedOfMoreAndMarkedSensitive() {
        var saved: FormField? = null
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.members.FieldEditScreen(peopleForm, null, canMoveAnswers = false, busy = false, notice = null, onSave = { saved = it }, onCancel = {},
                    forMembers = false, askGroups = listOf(Everyone.MEMBERS to "Members", "rvol" to "Volunteers"), startGroups = listOf("rvol"), offerSensitive = true)
            }
        }
        compose.type("Field name", "Blood group")
        compose.onNode(hasText("Members") and isToggleable()).performScrollTo().performClick()
        compose.onNode(hasText("Sensitive") and isToggleable()).performScrollTo().performClick()
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf("rvol", Everyone.MEMBERS), saved?.askedOf)
        assertEquals(true, saved?.sensitive)
    }

    @Test
    fun aQuestionMustBeAskedOfSomeone() {
        var saved: FormField? = null
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.members.FieldEditScreen(peopleForm, null, canMoveAnswers = false, busy = false, notice = null, onSave = { saved = it }, onCancel = {},
                    forMembers = false, askGroups = listOf(Everyone.MEMBERS to "Members"), startGroups = emptyList(), offerSensitive = true)
            }
        }
        compose.type("Field name", "Blood group")
        tap("Add")
        compose.onNodeWithText("Choose at least one group to ask it of.").assertExists()
        assertNull(saved)
    }

    @Test
    fun aRecordJoinedIntoAnother_isThatPerson_soWhatPointedToItShowsOnTheirPage() {
        // v1 (Hassan, a volunteer) was found to be the member p1 and joined into them; a contact still points to v1.
        val roles = mapOf("rvol" to listOf(RolePerson("p1", "Aminath", member = true)))
        val all = Everyone.merge(listOf(aminath), roles, listOf(volunteers),
            listOf(mv.mns.ngo.data.Contact("c1", "Hassan", person = "v1")), joined = mapOf("v1" to "p1"))
        assertEquals(listOf("p1"), all.map { it.id })
        assertEquals(listOf("p1", "v1"), all.single().ids)
        assertEquals(listOf("c1"), all.single().contacts.map { it.id })
    }

    @Test
    fun aMembersPageInMembers_showsTheirAnswersToQuestionsAskedOfMembersInPeople() {
        val island = FormField("fisland", "Island", FieldType.Text, askedOf = listOf(Everyone.MEMBERS))
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.members.MemberDetailsScreen(MemberForm(emptyList()), aminath,
                    mv.mns.ngo.ui.members.DetailsState.Loaded(mv.mns.ngo.data.PersonDetails(emptyMap(), emptyList())),
                    canEdit = false, notice = null, onEdit = {}, onReload = {}, onBack = {},
                    peopleAnswers = Triple(MemberForm(listOf(island)), listOf(island), mapOf<String, Any>("fisland" to "Hithadhoo")))
            }
        }
        val rows = compose.classicRows()
        assert("Island: Hithadhoo" in rows) { rows }
        assert("More of their details are filled in on their page in People." in rows) { rows }
    }

    @Test
    fun aGuestTypedByName_canBeKeptInPeople_andIsThenLinkedAsThatPerson() {
        var saved: mv.mns.ngo.data.Activity? = null
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.activities.ActivityEditScreen(null, emptyList(), mv.mns.ngo.data.ActivitySettings(kinds = listOf("Workshop"), guests = listOf("Ali Hassan")),
                    emptyList(), busy = false, notice = null, onSave = { saved = it }, onCancel = {},
                    keepIn = listOf("rvol" to "Volunteers"),
                    onKeepGuest = { name, _, kept -> kept(mv.mns.ngo.data.ActivityMember("v7", name)) })
            }
        }
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        tap("Add a guest")
        compose.tapRow("Ali Hassan")
        compose.chooseFromDropDown("Keep Ali Hassan in People as", "Volunteers")
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf(mv.mns.ngo.data.ActivityMember("v7", "Ali Hassan")), saved?.people)
        assertEquals(emptyList<String>(), saved?.guests)
    }

    @Test
    fun eachAreaRecordsPeopleIntoItsOwnGroup_withItsOwnPermission() {
        val recorder = mv.mns.ngo.data.Membership("org", "Org", owner = false, status = mv.mns.ngo.data.Membership.Status.Open, permissions = listOf("activities.edit"))
        assertEquals(true, mv.mns.ngo.data.BuiltInGroups.recordsInto(recorder, mv.mns.ngo.data.BuiltInGroups.GUESTS))
        assertEquals(false, mv.mns.ngo.data.BuiltInGroups.recordsInto(recorder, mv.mns.ngo.data.BuiltInGroups.PAYEES))
        assertEquals(false, mv.mns.ngo.data.BuiltInGroups.recordsInto(recorder, "rvol"))
        // The built-in groups join the organisation's own, and a renamed one keeps its new name.
        val groups = mv.mns.ngo.data.BuiltInGroups.with(listOf(volunteers, PeopleRole("guests", "Visitors")), recorder, "Guests", "Paid or paying")
        // Everyone outside the organisation in its committees has a group too (never a bare name); Students only with classes.
        assertEquals(listOf("Volunteers", "Visitors", "Paid or paying", "In our committees"), groups.map { it.name })
        val classManager = mv.mns.ngo.data.Membership("org", "Org", owner = false, status = mv.mns.ngo.data.Membership.Status.Open,
            permissions = listOf("classes.manage"), features = listOf("classes"))
        assertEquals(true, mv.mns.ngo.data.BuiltInGroups.recordsInto(classManager, mv.mns.ngo.data.BuiltInGroups.STUDENTS))
        assertEquals(false, mv.mns.ngo.data.BuiltInGroups.recordsInto(recorder, mv.mns.ngo.data.BuiltInGroups.STUDENTS))
    }

    @Test
    fun someoneNewTypedAsAGuest_goesStraightIntoGuests_andIsLinked() {
        var saved: mv.mns.ngo.data.Activity? = null
        val keptInto = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.activities.ActivityEditScreen(null, emptyList(), mv.mns.ngo.data.ActivitySettings(kinds = listOf("Workshop")),
                    emptyList(), busy = false, notice = null, onSave = { saved = it }, onCancel = {},
                    newGuestsInto = "guests",
                    onKeepGuest = { name, group, kept -> keptInto += group; kept(mv.mns.ngo.data.ActivityMember("g1", name)) })
            }
        }
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        tap("Add a guest")
        compose.type("Name", "Ali Hassan")
        compose.tapRow("Add Ali Hassan as a new guest")
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf("guests"), keptInto)
        assertEquals(listOf(mv.mns.ngo.data.ActivityMember("g1", "Ali Hassan")), saved?.people)
    }

    @Test
    fun aNewGuestWithTheNameOfSomeoneInPeople_isAskedSamePersonFirst() {
        var saved: mv.mns.ngo.data.Activity? = null
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.activities.ActivityEditScreen(null, emptyList(), mv.mns.ngo.data.ActivitySettings(kinds = listOf("Workshop")),
                    emptyList(), busy = false, notice = null, onSave = { saved = it }, onCancel = {},
                    others = listOf(mv.mns.ngo.data.ActivityMember("v1", "Hassan") to "Volunteers"),
                    newGuestsInto = "guests",
                    onKeepGuest = { _, _, _ -> error("not someone new") })
            }
        }
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        tap("Add a guest")
        compose.type("Name", "hassan")
        // Found as they are typed, said as maybe the same person; adding someone new asks first all the same.
        assert("Maybe the same person, in other groups" in compose.classicRows()) { compose.classicRows() }
        compose.tapRow("Add hassan as a new guest")
        compose.tapRow("Yes, the same as Hassan, Volunteers")
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf(mv.mns.ngo.data.ActivityMember("v1", "Hassan")), saved?.people)
    }

    @Test
    fun aNewFinanceContactSaidToBeAPerson_isKeptInPeopleWhenSaved() {
        var added: mv.mns.ngo.data.Contact? = null
        compose.setContent {
            CompositionLocalProvider(mv.mns.ngo.ui.finance.LocalKeepsNewPeople provides true) {
                NgoTheme {
                    mv.mns.ngo.ui.finance.ContactPage("Paid to", emptyList(), "", onPick = {}, onNew = { added = it }, onNone = {}, onCancel = {})
                }
            }
        }
        compose.type("Name", "Ali Hassan")
        compose.tapRow("Someone new: Ali Hassan")
        compose.onNode(hasText("A person, not a shop or organisation") and isToggleable()).performScrollTo().performClick()
        tap("Add them")
        compose.waitForIdle()
        assertEquals("Ali Hassan" to mv.mns.ngo.data.Contact.NEW_PERSON, added?.let { it.name to it.person })
    }

    @Test
    fun aGroupsQuestions_sayTheNameIsAlwaysAsked() {
        // Owner, 2026-12-02: with no questions yet, the name was nowhere to be seen.
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.people.QuestionsScreen(mv.mns.ngo.data.MemberForm(emptyList()), null, listOf("rblind" to "Blind people"), "rblind",
                    busy = false, notice = null, focusField = null, onGroup = {}, onField = { _, _ -> }, onMove = { _, _ -> }, onMoveMember = { _, _ -> }, onBack = {})
            }
        }
        compose.onNodeWithText("Name is always asked first", substring = true).assertExists()
        compose.onNodeWithText("No other questions asked of Blind people yet.").assertExists()
    }

    @Test
    fun newMembersWaitingForApproval_areAListOfNames_eachOpenedInFull_andRejectedOnlyAfterAsking() {
        val island = mv.mns.ngo.data.FormField("island", "Island", mv.mns.ngo.data.FieldType.Text)
        val form = mv.mns.ngo.data.MemberForm(listOf(island))
        val waiting = mv.mns.ngo.data.Application("a1", "Hawwa Leeshaa", mapOf("island" to "Hithadhoo"), "2026-12-02", "app",
            "ali@bvism.mv", "waiting")
        val view = mv.mns.ngo.data.ApplicationView.of(waiting, null, form)
        val opened = mutableListOf<String>()
        val inFull = mutableStateOf(false)
        var rejected: Pair<String, String>? = null
        compose.setContent {
            NgoTheme {
                if (!inFull.value) mv.mns.ngo.ui.members.ApplicationsScreen(listOf(waiting to view), notice = null, returnTo = null,
                    onOpen = { opened += it.id; inFull.value = true }, onBack = {})
                else mv.mns.ngo.ui.members.ApplicationScreen(form, waiting, view, emptyList(), busy = false, notice = null,
                    onApprove = {}, onReject = { r -> rejected = waiting.id to r }, onBack = {})
            }
        }
        assert("Hawwa Leeshaa. Added by ali@bvism.mv" in compose.classicRows()) { compose.classicRows() }
        compose.tapRow("Hawwa Leeshaa")
        assertEquals(listOf("a1"), opened)
        compose.onNodeWithText("Added by ali@bvism.mv").assertExists()
        compose.onNodeWithText("Island: Hithadhoo").assertExists()
        compose.type("Reason for rejecting (optional)", "Not living in Addu")
        compose.onNodeWithText("Reject Hawwa Leeshaa").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(null, rejected) // asked first
        val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog() as android.app.AlertDialog
        assertEquals("Reject Hawwa Leeshaa?", org.robolectric.Shadows.shadowOf(dialog).title.toString())
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        compose.waitForIdle()
        assertEquals("a1" to "Not living in Addu", rejected)
    }
}
