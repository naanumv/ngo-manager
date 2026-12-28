package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import mv.mns.ngo.data.Activity
import mv.mns.ngo.data.ActivityMember
import mv.mns.ngo.data.ActivityRules
import mv.mns.ngo.data.ActivitySettings
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.activities.ActivitiesList
import mv.mns.ngo.ui.activities.ActivitiesListScreen
import mv.mns.ngo.ui.activities.ActivityDetailsScreen
import mv.mns.ngo.ui.activities.ActivityEditScreen
import mv.mns.ngo.ui.activities.draftFor
import mv.mns.ngo.ui.activities.summaryLines
import mv.mns.ngo.ui.activities.wordDocument
import mv.mns.ngo.data.ReportBuilder
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The activity log: recorded with choices, remembered names, and series suggested for related sessions. */
@RunWith(RobolectricTestRunner::class)
class ActivitiesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
    private val session1 = Activity("a1", "2026-09-01", "@workshop", Activity.HELD, partners = listOf("Elections Commission"),
        series = "Disability Act validation", members = listOf(ActivityMember("p1", "Aminath Ali")))
    private val meeting = Activity("a2", "2026-10-05", "@meeting", Activity.ATTENDED, title = "Board meeting", place = "Hithadhoo")
    private val settings = ActivitySettings(partners = listOf("Elections Commission", "Addu City Council"), places = listOf("Hithadhoo"))
    private val members = listOf(Person("p1", "Aminath Ali"), Person("p2", "Hassan Moosa"))

    /** Taps a button; buttons in a page's fixed top area are not in the scrolling part, so they are not scrolled to. */
    private fun tap(text: String) {
        val node = compose.onNode(hasText(text) and hasClickAction())
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    @Test
    fun theReportAreaIsSuggestedFromThePartnerThenTheKind_andRemembered() {
        val withArea = session1.copy(area = "Advocacy")
        assertEquals("Advocacy", ActivityRules.suggestedArea(listOf(withArea, meeting), "@meeting", listOf("Elections Commission")))
        assertEquals("Advocacy", ActivityRules.suggestedArea(listOf(withArea), withArea.kind, emptyList()))
        assertNull(ActivityRules.suggestedArea(listOf(withArea), "@meeting", emptyList()))
        assertEquals(listOf("Advocacy"), settings.remembering(withArea).areas)
    }

    @Test
    fun theReportAreaIsAskedWhenSetUp() {
        compose.setContent { NgoTheme { ActivityEditScreen(null, emptyList(), settings.copy(askArea = true, areas = listOf("Advocacy")), members, false, null, {}, {}) } }
        // Areas used before, a new one, or none (sorted at the year's end).
        assertEquals(listOf("Not said (sorted at the year's end)", "Advocacy", "A new area…"), compose.chooseFromDropDown("Report area (if you want)", null))
    }

    @Test
    fun relatedSessionsAreSuggestedAsOneSeries() {
        assertEquals("Disability Act validation", ActivityRules.suggestedSeries(listOf(session1, meeting), "@workshop", listOf("elections commission")))
        assertNull(ActivityRules.suggestedSeries(listOf(session1), "@meeting", listOf("Elections Commission")))
        assertEquals(listOf("Disability Act validation"), ActivityRules.seriesNames(listOf(meeting, session1)))
    }

    @Test
    fun searchFindsNamesPartnersAndPlaces() {
        assertEquals(listOf(session1), ActivityRules.matching(listOf(session1, meeting), "aminath"))
        assertEquals(listOf(meeting), ActivityRules.matching(listOf(session1, meeting), "hithadhoo"))
    }

    @Test
    fun repeatingKeepsEverythingButTheDateAndNotes() {
        val again = ActivityRules.repeat(session1.copy(notes = "Went well"), "2026-10-24")
        assertEquals(session1.copy(id = "", date = "2026-10-24"), again)
    }

    @Test
    fun partnersAndPlacesAreRemembered_mostRecentFirst() {
        val after = settings.remembering(meeting.copy(partners = listOf("Police"), place = "Feydhoo"))
        assertEquals(listOf("Police", "Elections Commission", "Addu City Council"), after.partners)
        assertEquals(listOf("Feydhoo", "Hithadhoo"), after.places)
    }

    @Test
    fun recordingIsDoneWithChoices_andTheSeriesIsSuggested() {
        var saved: Activity? = null
        compose.setContent {
            NgoTheme { ActivityEditScreen(null, listOf(session1), settings, members, busy = false, notice = null, onSave = { saved = it }, onCancel = {}) }
        }
        tap("Add")
        compose.onNodeWithText("Please choose the kind of activity.").assertExists()
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        compose.chooseFromDropDown("Add a partner", "Elections Commission")
        compose.onNodeWithText("Chosen as part of Disability Act validation, like earlier ones of this kind with this partner. Change it below if not.")
            .assertExists()
        tap("We took part")
        compose.onNode(hasText("0 members chosen") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Hassan Moosa") and isToggleable()).performScrollTo().performClick()
        tap("Done, 1 chosen")
        tap("Add")
        val activity = saved!!
        assertEquals("@workshop", activity.kind)
        assertEquals(Activity.TOOK_PART, activity.involvement)
        assertEquals(listOf("Elections Commission"), activity.partners)
        assertEquals(listOf(ActivityMember("p2", "Hassan Moosa")), activity.members)
        assertEquals("Disability Act validation", activity.series)
    }

    @Test
    fun theListGroupsByMonthAndOpensEachActivity() {
        val opened = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                ActivitiesListScreen(ActivitiesList.Loaded(listOf(session1, meeting)), canEdit = true, notice = null, returnTo = null,
                    onAdd = {}, onOpen = { opened += it.id }, onKinds = {}, onReload = {}, onBack = {})
            }
        }
        compose.onNode(hasText("Activities") and isHeading).assertExists()
        compose.onNode(hasText("Record an activity") and hasClickAction()).assertExists()
        // The list opens on this year; the test's activities are from 2026, so the filter is set to all years.
        compose.tapRow("Filter:")
        compose.chooseFromRow("Year", "All years")
        // On the filter page the number found is its status line, at the top.
        compose.onNodeWithText("Showing 2 of 2 activities").assertExists()
        // A condition narrows it, and the number shown says so before going back.
        compose.chooseFromRow("Kind of activity", "Meeting")
        compose.onNodeWithText("Showing 1 of 2 activities").assertExists()
        compose.tapRow("Show 1 activity")
        assertTrue(compose.classicRows().toString(), compose.classicRows().contains("Filter: Meeting"))
        assertTrue(compose.classicRows().toString(), compose.classicRows().contains("Showing 1 of 2 activities"))
        assertEquals(true, compose.classicHeading(compose.classicRows().first { it.startsWith("October 2026") }))
        compose.tapRow(compose.classicRows().first { it.contains("We attended") })
        assertEquals(listOf("a2"), opened)
    }

    @Test
    fun anActivityReadsAsOneLinePerPart() {
        compose.setContent {
            NgoTheme { ActivityDetailsScreen(session1, canEdit = true, busy = false, notice = null, onEdit = {}, onRepeat = {}, onDelete = {}, onBack = {}) }
        }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Members who took part: Aminath Ali")).assertExists()
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Part of a series: Disability Act validation")).assertExists()
        tap("Record it again for today")
    }

    private val camp1 = Activity("c1", "2026-03-01", "@awareness", Activity.HELD, place = "Sh. Atoll")
    private val camp2 = Activity("c2", "2026-05-01", "@awareness", Activity.HELD, place = "Addu City")
    private val session2 = session1.copy(id = "a3", date = "2026-10-15", involvement = Activity.ATTENDED)

    @Test
    fun aReportMakesEachSeriesOneItem_andGroupsRepeatedKinds() {
        val groups = ReportBuilder.groups(listOf(session2, camp2, meeting, session1, camp1))
        assertEquals(listOf(listOf("c1", "c2"), listOf("a1", "a3"), listOf("a2")), groups.map { g -> g.activities.map { it.id } })
        // Sessions held one way and attended another: said as "took part".
        assertNull(groups[1].involvement)
        assertEquals(listOf("Sh. Atoll", "Addu City"), groups[0].places)
    }

    @Test
    fun eachItemGetsAFirstWording() {
        var camps = ""
        var series = ""
        compose.setContent {
            NgoTheme {
                val groups = ReportBuilder.groups(listOf(camp1, camp2, session1, session2))
                camps = draftFor(groups[0])
                series = draftFor(groups[1])
            }
        }
        compose.waitForIdle()
        // Dates are written in the phone's own date style, so only the words around them are checked.
        assertTrue(camps.startsWith("Held 2 awareness programmes in Sh. Atoll and Addu City ("))
        assertTrue(series.startsWith("Took part in 2 sessions of Disability Act validation with Elections Commission ("))
        assertTrue(series.endsWith(")."))
    }

    @Test
    fun differentMeetingsAreWrittenByTheirTitles_andRowsShowThePartsChosen() {
        var meetings = ""
        var row = "" to ""
        val board = meeting.copy(id = "m2", title = "Planning meeting", date = "2026-10-20", place = "Malé")
        compose.setContent {
            NgoTheme {
                meetings = draftFor(ReportBuilder.groups(listOf(meeting, board)).single())
                // Title first, then how many people; no date (the owner's own choice, as an example).
                row = summaryLines(session1, ActivitySettings(listParts = listOf(ActivitySettings.PART_TITLE, ActivitySettings.PART_KIND,
                    ActivitySettings.PART_PEOPLE)))
            }
        }
        compose.waitForIdle()
        assertTrue(meetings.startsWith("Attended 2 meetings: Board meeting ("))
        assertTrue(meetings.contains("Planning meeting ("))
        assertTrue(!meetings.contains("Malé"))
        assertEquals("Workshop", row.first)
        assertEquals("1 person", row.second)
    }

    @Test
    fun thePlaceUsedWithAPartnerIsSuggestedNextTime() {
        val withPlace = session1.copy(place = "Malé")
        assertEquals("Malé", ActivityRules.suggestedPlace(listOf(withPlace, meeting), listOf("Elections Commission")))
        assertNull(ActivityRules.suggestedPlace(listOf(withPlace), listOf("Police")))
    }

    @Test
    fun theDocumentHasARealHeadingAndList() {
        assertEquals("<html><head><meta charset=\"utf-8\"><title>R &amp; D</title></head><body><h1>R &amp; D</h1><ul><li>A &lt;b&gt;</li></ul></body></html>",
            wordDocument("R & D", listOf("A <b>")))
    }

    private val columns = mv.mns.ngo.data.ActivityColumns(
        date = setOf("date"), kind = setOf("kind"), involvement = setOf("how we were involved"), partners = setOf("partners"),
        place = setOf("place"), members = setOf("members"), guests = setOf("guests"), series = setOf("series"),
        title = setOf("title"), notes = setOf("notes"),
        kindWords = mapOf("workshop" to "@workshop", "meeting" to "@meeting"), involvementWords = mapOf("we attended" to Activity.ATTENDED)
    )

    @Test
    fun activitiesAreImportedWithTheirPeople_andProblemsAreListed() {
        val people = listOf(Person("p1", "Aminath Ali"), Person("p2", "Ali"), Person("p3", "Ali"))
        val table = mv.mns.ngo.data.Table.parse(
            "Date,Kind,How we were involved,Partners,Members,Topic\n" +
                "3/1/2026,Workshop,we attended,Police; Council,aminath ali,Roads\n" +
                "2026-02-30,Picnic,,,Ali; Mariyam,\n"
        )
        val topic = mv.mns.ngo.data.FormField("topic", "Topic", mv.mns.ngo.data.FieldType.Text)
        val result = mv.mns.ngo.data.ActivityImport.check(ActivitySettings(form = mv.mns.ngo.data.MemberForm(listOf(topic))), table, people, columns)
        val first = result.ready.single().activity
        assertEquals("2026-01-03", first.date)
        assertEquals(Activity.ATTENDED, first.involvement)
        assertEquals(listOf("Police", "Council"), first.partners)
        assertEquals(listOf(ActivityMember("p1", "Aminath Ali")), first.members)
        assertEquals(mapOf("topic" to "Roads"), first.values)
        assertEquals(listOf(R.string.import_problem_date, R.string.import_problem_choice, R.string.import_problem_many_named,
            R.string.import_problem_unknown_member), result.problems.map { it.message })
    }

    @Test
    fun activitiesExportedComeBackTheSame() {
        val people = listOf(Person("p1", "Aminath Ali"), Person("p2", "Hassan Ali"))
        val topic = mv.mns.ngo.data.FormField("topic", "Topic", mv.mns.ngo.data.FieldType.Text)
        val form = mv.mns.ngo.data.MemberForm(listOf(topic))
        val held = Activity("", "2026-01-03", "@workshop", Activity.HELD, title = "Braille", partners = listOf("Police", "Council"), place = "Malé",
            members = listOf(ActivityMember("p1", "Aminath Ali"), ActivityMember("p2", "Hassan Ali")), guests = listOf("A guest"),
            series = "Braille classes", notes = "Went well", values = mapOf("topic" to "Reading"))
        val visit = Activity("", "2025-12-01", "Sports day", Activity.TOOK_PART)
        val file = mv.mns.ngo.data.ActivityImport.asFile(listOf(held, visit), form)
        val english = mv.mns.ngo.data.ActivityColumns(
            date = setOf("date"), kind = setOf("kind of activity"), involvement = setOf("how we were involved"), partners = setOf("partners"),
            place = setOf("place"), members = setOf("members who took part"), guests = setOf("guests from outside"), series = setOf("part of a series"),
            title = setOf("short title"), notes = setOf("notes"),
            kindWords = mv.mns.ngo.data.ActivityImport.ENGLISH_KINDS, involvementWords = mv.mns.ngo.data.ActivityImport.ENGLISH_INVOLVEMENT)
        val back = mv.mns.ngo.data.ActivityImport.check(ActivitySettings(form = form, kinds = listOf("Sports day")), file, people, english)
        assertEquals(emptyList<Any>(), back.problems + back.unusedColumns)
        assertEquals(listOf(visit, held), back.ready.map { it.activity })
    }

    @Test
    fun aTableWithoutDatesOrKindsIsRefusedAsAWhole() {
        val result = mv.mns.ngo.data.ActivityImport.check(settings, mv.mns.ngo.data.Table.parse("Title\nSomething"), members, columns)
        assertEquals(listOf("date", "kind"), result.missingColumns)
    }

    @Test
    fun theOrganisationsOwnQuestionsAreAskedAndSaved() {
        var saved: Activity? = null
        val count = mv.mns.ngo.data.FormField("count", "Number of participants", mv.mns.ngo.data.FieldType.Number, required = true)
        compose.setContent {
            NgoTheme {
                ActivityEditScreen(null, emptyList(), settings.copy(form = mv.mns.ngo.data.MemberForm(listOf(count))), members, busy = false,
                    notice = null, onSave = { saved = it }, onCancel = {})
            }
        }
        compose.chooseFromDropDown("Kind of activity", "Meeting")
        tap("Add")
        compose.onNodeWithText("Please answer this.").assertExists()
        assertNull(saved)
        compose.type("Number of participants (required)", "25")
        tap("Add")
        assertEquals(mapOf("count" to 25.0), saved?.values)
    }

    @Test
    fun choosingWhoTookPart_officeHoldersFirst_thenThoseWhoOftenTakePart_eachToldApart() {
        val island = mv.mns.ngo.data.FormField("island", "Island", mv.mns.ngo.data.FieldType.Text, inList = true)
        val people = listOf(
            Person("p1", "Aminath Ali", listValues = mapOf("island" to "Hithadhoo")),
            Person("p2", "Hassan Moosa"),
            Person("p3", "Zahir Ahmed"),
            Person("p4", "Aminath Ali", listValues = mapOf("island" to "Maradhoo"))
        )
        compose.setContent {
            NgoTheme {
                ActivityEditScreen(null, listOf(session1), settings, people, busy = false, notice = null, onSave = {}, onCancel = {},
                    memberForm = mv.mns.ngo.data.MemberForm(listOf(island)), officeHolders = mapOf("p3" to "President"))
            }
        }
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        compose.onNode(hasText("0 members chosen") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Office holders") and isHeading).assertExists()
        compose.onNode(hasText("Zahir Ahmed") and hasText("President") and isToggleable()).assertExists()
        // Aminath of Hithadhoo took part in the earlier workshop; her namesake is told apart by island.
        compose.onNode(hasText("Often take part") and isHeading).assertExists()
        compose.onNode(hasText("Hithadhoo") and isToggleable()).assertExists()
        compose.onNode(hasText("Maradhoo") and isToggleable()).assertExists()
        compose.onNode(hasText("Everyone else") and isHeading).assertExists()
        assertEquals(listOf("p1"), ActivityRules.oftenTakePart(listOf(session1, meeting), "@workshop", emptyList(), setOf("p3")))
    }

    @Test
    fun aGuestChosenFromPeople_isLinkedByTheirId_andCountedAsAGuestNotAMember() {
        var saved: Activity? = null
        val hassan = ActivityMember("v1", "Hassan")
        compose.setContent {
            NgoTheme {
                ActivityEditScreen(null, emptyList(), settings, members, busy = false, notice = null, onSave = { saved = it }, onCancel = {},
                    others = listOf(hassan to "Volunteers"))
            }
        }
        compose.chooseFromDropDown("Kind of activity", "Workshop")
        // Chosen on a page with a search box, said with their groups (owner, 2026-12-06).
        tap("Add a guest")
        assertEquals(listOf("Others, in People or named before", "Hassan. Volunteers", "Cancel"), compose.classicRows())
        compose.tapRow("Hassan")
        compose.onNodeWithText("Hassan, Volunteers").assertExists()
        tap("Add")
        compose.waitForIdle()
        assertEquals(listOf(hassan), saved?.people)
        assertEquals(emptyList<ActivityMember>(), saved?.members)
        assertEquals(listOf("Hassan"), saved?.guestNames)
    }

    @Test
    fun pastGuestsAreEachNameOnceWithHowManyActivitiesNameThem() {
        val all = listOf(
            Activity("1", "2026-01-02", "k", "", guests = listOf("Aiminath Sofaa", " ", "Hafsee Abdulla")),
            Activity("2", "2026-02-03", "k", "", guests = listOf("aiminath sofaa ", "Aiminath Sofaa")),
            Activity("3", "2026-03-04", "k", ""))
        assertEquals(listOf("Aiminath Sofaa" to 2, "Hafsee Abdulla" to 1), mv.mns.ngo.data.PastGuests.of(all))
        assertEquals(emptyList<Pair<String, Int>>(), mv.mns.ngo.data.PastGuests.of(listOf(all[2])))
    }

    @Test
    fun pastGuestsStartTickedAndAnUntickedNameIsNotKept() {
        val all = listOf(Activity("1", "2026-01-02", "k", "", guests = listOf("Aiminath Sofaa", "Hafsee Abdulla")),
            Activity("2", "2026-02-03", "k", "", guests = listOf("Aiminath Sofaa")))
        val kept = mutableListOf<List<String>>()
        compose.setContent {
            NgoTheme { mv.mns.ngo.ui.activities.PastGuestsPage(all, busy = false, notice = null, onKeep = { kept += it }, onBack = {}) }
        }
        compose.onNode(hasText("Bring in past guests") and isHeading).assertExists()
        // The button is at the top, out of the list.
        compose.onNodeWithText("Keep the 2 ticked in People").assertExists()
        compose.tapRow("Hafsee Abdulla")
        compose.onNodeWithText("Keep the 1 ticked in People").performClick()
        assertEquals(listOf(listOf("Aiminath Sofaa")), kept)
    }

    @Test
    fun aMeetingBecomesAnActivityFilledInFromIt() {
        // Owner, 2026-12-27: kind Meeting, the members present (any committee at a joint meeting), others present as
        // guests, and its decisions and discussions as the notes; never its own private notes. One link per meeting.
        val m = mv.mns.ngo.data.Meeting("m1", "2026-12-20", held = true, place = "Hithadhoo hall", outsideOrgs = listOf("Ministry of Education"),
            minutes = "Private notes", present = listOf("m:p1", "m:p2", "e:guest@x.mv", "m:gone"),
            decisions = listOf(mv.mns.ngo.data.Decision("d1", "Keep the budget"), mv.mns.ngo.data.Decision("d2", "Hold the camp in March")),
            discussed = listOf(mv.mns.ngo.data.Discussed("n1", "Staff matter", "Noted for next time")))
        val people = listOf("m:p1" to "Aminath Ali", "m:p2" to "Ali Sameem", "e:guest@x.mv" to "Hussain Shareef")
        val draft = ActivityRules.fromMeeting(m, "ex", "Executive meeting", people, "Decisions", "Discussed or noted")
        assertEquals("", draft.id)
        assertEquals("2026-12-20", draft.date)
        assertEquals("@meeting", draft.kind)
        assertEquals("Executive meeting", draft.title)
        assertEquals("Hithadhoo hall", draft.place)
        assertEquals(listOf("Ministry of Education"), draft.partners)
        assertEquals("ex/m1", draft.fromMeeting)
        assertEquals(listOf(ActivityMember("p1", "Aminath Ali"), ActivityMember("p2", "Ali Sameem")), draft.members)
        assertEquals(listOf("Hussain Shareef"), draft.guests)
        assertEquals("Decisions\n1. Keep the budget\n2. Hold the camp in March\n\nDiscussed or noted\n1. Staff matter: Noted for next time", draft.notes)
        org.junit.Assert.assertFalse(draft.notes.contains("Private notes"))
        // Nothing decided or discussed: no notes, not empty headings.
        assertEquals("", ActivityRules.fromMeeting(m.copy(decisions = emptyList(), discussed = emptyList()), "ex", "x", people, "Decisions", "Discussed").notes)
        // Repeating an activity made from a meeting is not that meeting.
        assertEquals("", ActivityRules.repeat(draft.copy(id = "a1"), "2026-12-27").fromMeeting)
    }

    @Test
    fun meetingsSentFromCommitteesWaitFirstAndOpenFilledInWithALetGo() {
        // Owner, 2026-12-27: those who record activities find them first, each opening already filled in.
        val draft = Activity("", "2026-12-21", "@meeting", Activity.HELD, title = "Keerithi Quraana", fromMeeting = "tc/m1",
            members = listOf(ActivityMember("p1", "Aminath Ali")), notes = "Decisions\n1. Hold it")
        val request = mv.mns.ngo.data.ActivityRequest("meeting_tc_m1", draft, "thauleemee committee", "Ali Sameem", "ali@x.mv")
        val opened = mutableListOf<String>()
        compose.setContent {
            NgoTheme {
                ActivitiesListScreen(ActivitiesList.Loaded(emptyList()), canEdit = true, notice = null, returnTo = null,
                    onAdd = {}, onOpen = {}, onKinds = {}, onReload = {}, onBack = {}, requests = listOf(request), onRequest = { opened += it.id })
            }
        }
        org.junit.Assert.assertTrue(compose.classicHeading("1 meeting sent to be added"))
        compose.tapRow("Keerithi Quraana")
        assertEquals(listOf("meeting_tc_m1"), opened)
    }

    @Test
    fun aMeetingSentToActivitiesCanBeLetGoFromItsForm() {
        var dropped = false
        val draft = Activity("", "2026-12-21", "@meeting", Activity.HELD, title = "Keerithi Quraana", fromMeeting = "tc/m1")
        compose.setContent {
            NgoTheme {
                mv.mns.ngo.ui.activities.ActivityEditScreen(draft, emptyList(), mv.mns.ngo.data.ActivitySettings(), emptyList(), false, null,
                    onSave = {}, onCancel = {}, onDrop = { dropped = true })
            }
        }
        compose.onNodeWithText("Don't add it").performScrollTo().performClick()
        org.junit.Assert.assertTrue(dropped)
    }

    @Test
    fun anActivityShowsWhatInventoryRecordedAtIt() {
        // Owner, 2026-12-28: one central record, read here rather than copied.
        val activity = Activity("a1", "2026-12-21", "@meeting", Activity.HELD, title = "Awareness day")
        compose.setContent { NgoTheme { mv.mns.ngo.ui.activities.ActivityDetailsScreen(activity, false, false, null, {}, {}, {}, {},
            things = listOf("T-shirts: 5 given out")) } }
        compose.onNodeWithText("Things from the inventory", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("T-shirts: 5 given out", useUnmergedTree = true).assertExists()
    }
}
