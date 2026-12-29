package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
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

    /** Owner, 2026-12-21: names smart per language, like a member's name; a short name for Home. */
    @Test
    fun namesInEachLanguage_andAShortNameForHome() {
        val p = OrgProfile(names = mapOf("en" to "Blind and Visually Impaired Society of Maldives", "dv" to "ބީވިސަމް"), shortName = "BVISM")
        assertEquals(p, OrgProfileSource.read(OrgProfileSource.write(p)))
        assertEquals("BVISM", p.homeName("dv", "Blind and visually impaired society of maldives BVISM"))
        assertEquals("ބީވިސަމް", p.copy(shortName = "").homeName("dv", "sign-in name"))
        assertEquals("sign-in name", OrgProfile().homeName("en", "sign-in name"))
        // A name taken out is written empty, so the merging save takes it out too, and it reads back as not given.
        assertEquals(mapOf("en" to "", "dv" to "ބީވިސަމް"), OrgProfileSource.write(p.copy(names = mapOf("dv" to "ބީވިސަމް")))["names"])
        assertEquals(null, OrgProfileSource.read(OrgProfileSource.write(p.copy(names = mapOf("dv" to "ބީވިސަމް")))).nameIn("en"))
    }

    /** A profile saved before names per language: its Thaana line among the other names is its Dhivehi name. */
    @Test
    fun anEarlierProfile_itsThaanaNameBecomesItsDhivehiName() {
        val old = OrgProfileSource.read(mapOf("otherNames" to "ބީވިސަމް\nBVISM Addu", "mission" to "Equal access."))
        assertEquals("ބީވިސަމް", old.nameIn("dv"))
        assertEquals("BVISM Addu", old.otherNames)
        assertEquals("Equal access.", old.mission)
    }

    @Test
    fun theProfileSaysItsNameInTheOtherLanguage_andTheShortName() {
        val p = OrgProfile(names = mapOf("en" to "Blind Society", "dv" to "ބީވިސަމް"), shortName = "BVISM")
        compose.setContent { NgoTheme { OrgProfilePage("BVISM", p, null, canChange = false, notice = null, onChange = {}, onBack = {}) } }
        assertTrue(compose.classicRows().toString(), "ދިވެހި: ބީވިސަމް" in compose.classicRows())
        assertTrue("Short name: BVISM" in compose.classicRows())
    }

    @Test
    fun homeShowsTheShortName() {
        val bvism = mv.mns.ngo.data.Membership("org_bvism", "Blind and visually impaired society of maldives BVISM", owner = true,
            status = mv.mns.ngo.data.Membership.Status.Open)
        compose.setContent { NgoTheme { mv.mns.ngo.ui.home.OrganisationHomeScreen(mv.mns.ngo.auth.SignedInPerson("owner@x.mv", "Owner", emailConfirmed = true), bvism,
            profileGiven = OrgProfile(shortName = "BVISM")) } }
        compose.onNodeWithText("BVISM").assertExists()
        compose.onNodeWithText("Blind and visually impaired society of maldives BVISM").assertDoesNotExist()
    }

    /** The name given at registration is already in its language's box, never asked again (owner, 2026-12-29). */
    @Test
    fun theRegisteredNameIsAlreadyInItsBox() {
        val en = mv.mns.ngo.data.OrgProfile().withRegisteredName("Blind and visually impaired society of maldives BVISM")
        org.junit.Assert.assertEquals(mapOf("en" to "Blind and visually impaired society of maldives BVISM"), en.names)
        org.junit.Assert.assertEquals(mapOf("dv" to "ބީވީއައިއެސްއެމް"), mv.mns.ngo.data.OrgProfile().withRegisteredName("ބީވީއައިއެސްއެމް").names)
        // A name already typed there is kept.
        val typed = mv.mns.ngo.data.OrgProfile(names = mapOf("en" to "BVISM Maldives"))
        org.junit.Assert.assertEquals(typed, typed.withRegisteredName("Blind and visually impaired society"))
    }
}
