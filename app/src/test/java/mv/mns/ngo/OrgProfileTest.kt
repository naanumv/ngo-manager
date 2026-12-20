package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.data.Achievement
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberCounts
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.OrgProfile
import mv.mns.ngo.data.OrgProfileSource
import mv.mns.ngo.data.Person
import mv.mns.ngo.ui.home.OrgProfilePage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The organisation's profile (owner, 2026-12-20): mission, vision, members by category, achievements. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OrgProfileTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val category = FormField("cat", "Member category", FieldType.Choice, inList = true, choices = listOf("General member", "Volunteer member"))

    @Test
    fun membersAreCountedInEachCategory_currentOnly() {
        val register = listOf(Person("1", "A", listValues = mapOf("cat" to "General member")), Person("2", "B", listValues = mapOf("cat" to "General member")),
            Person("3", "C", listValues = mapOf("cat" to "Volunteer member")), Person("4", "D", current = false, listValues = mapOf("cat" to "General member")))
        val counts = MemberCounts.of(register, MemberForm(listOf(category), categoryField = "cat"), "2026-12-20")
        assertEquals(3, counts.total)
        assertEquals(listOf("General member" to 2, "Volunteer member" to 1), counts.byCategory)
        // No categories (most organisations, BVISM today): only the total.
        assertEquals(emptyList<Pair<String, Int>>(), MemberCounts.of(register, MemberForm(listOf(category)), "2026-12-20").byCategory)
    }

    @Test
    fun theProfileIsKeptAndReadBack() {
        val p = OrgProfile(otherNames = "ބީވިސަމް", mission = "Equal access in all aspects of life.", vision = "A Maldives where…", founded = "2010",
            registration = "R-123", address = "M. Alunthila", contacts = "7553755\nbvism2010@gmail.com",
            achievements = listOf(Achievement("a1", "Annual camp restarted", "June 2026", "After five years.")))
        assertEquals(p, OrgProfileSource.read(OrgProfileSource.write(p)))
        assertTrue(OrgProfile().isEmpty)
        assertFalse(p.isEmpty)
    }

    @Test
    fun everyMemberSeesIt_andThoseWhoRunTheOrganisationMayChangeIt() {
        val p = OrgProfile(mission = "Equal access in all aspects of life.", founded = "2010",
            achievements = listOf(Achievement("a1", "Annual camp restarted", "June 2026")))
        var changing = false
        compose.setContent { NgoTheme { OrgProfilePage("BVISM", p, MemberCounts(3, listOf("General member" to 2, "Volunteer member" to 1), "2026-12-20"),
            canChange = true, notice = null, onChange = { changing = true }, onBack = {}) } }
        assertTrue(compose.classicHeading("Mission"))
        assertTrue("Equal access in all aspects of life." in compose.classicRows())
        assertTrue("Founded 2010." in compose.classicRows())
        assertTrue("3 current members." in compose.classicRows())
        assertTrue("General member: 2." in compose.classicRows())
        assertTrue("Annual camp restarted. June 2026" in compose.classicRows())
        compose.tapRow("Change the profile")
        assertTrue(changing)
    }

    @Test
    fun aMemberWhoMayNotChangeIt_isNotOfferedTo() {
        compose.setContent { NgoTheme { OrgProfilePage("BVISM", OrgProfile(), null, canChange = false, notice = null, onChange = {}, onBack = {}) } }
        assertTrue("Nothing is written about the organisation yet." in compose.classicRows())
        assertFalse(compose.classicRows().any { it.startsWith("Change the profile") })
    }
}
