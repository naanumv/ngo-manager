package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.auth.SignedInPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.ui.home.MeActions
import mv.mns.ngo.ui.home.MePage
import mv.mns.ngo.ui.home.OrgSettingsActions
import mv.mns.ngo.ui.home.OrgSettingsPage
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import mv.mns.ngo.data.Permission
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The organisation's settings, grouped, only what the person may change (redesign stage 2). */
@RunWith(RobolectricTestRunner::class)
class OrgSettingsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val person = SignedInPerson("aminath@bvism.mv", "Aminath Ali", emailConfirmed = true)
    private val bvism = Membership("org_bvism", "BVISM", owner = true, status = Membership.Status.Open)

    @Test
    fun groupedInOrder_withTheDangerZoneLast() {
        compose.setContent { NgoTheme { OrgSettingsPage("BVISM", OrgSettingsActions(onProfile = {}, onFeatures = {}, onLook = {},
            onAccess = {}, onSignatures = {}, onHistory = {}, onClearTests = {}), onBack = {}) } }
        // An entry is said with its detail after its name.
        val rows = compose.classicRows().map { r -> r.substringBefore(". ").substringBefore(", ") }
        val order = listOf("Organisation", "About BVISM", "Features", "Organisation's look", "People and access", "People with access",
            "Signatures", "Records and history", "Activity history", "Danger zone", "Clear test entries")
        assertEquals(order, rows.filter { it in order })
        listOf("Organisation", "People and access", "Records and history", "Danger zone").forEach { assertTrue(it, compose.classicHeading(it)) }
    }

    @Test
    fun onlyWhatThePersonMayChange() {
        // Someone who only sees the history: no other group, no danger zone.
        compose.setContent { NgoTheme { OrgSettingsPage("BVISM", OrgSettingsActions(onHistory = {}), onBack = {}) } }
        val rows = compose.classicRows()
        assertTrue(rows.toString(), rows.any { it.startsWith("Activity history") })
        listOf("Organisation", "People and access", "Danger zone", "Features", "Signatures").forEach { assertFalse(it, rows.contains(it)) }
    }

    @Test
    fun eachRowOpensItsPage_andBackReturns() {
        var opened = ""
        var back = false
        compose.setContent { NgoTheme { OrgSettingsPage("BVISM", OrgSettingsActions(onSignatures = { opened = "signatures" }),
            onBack = { back = true }) } }
        compose.tapRow("Signatures")
        assertEquals("signatures", opened)
        compose.tapRow("Back to Me")
        assertTrue(back)
    }

    @Test
    fun meOffersOrganisationSettings_onlyToThoseAllowed() {
        var opened = false
        compose.setContent { NgoTheme { MePage(person, bvism, MeActions(onOrgSettings = { opened = true })) } }
        assertTrue(compose.classicRows().toString(), compose.classicHeading("Organisation"))
        assertFalse(compose.classicRows().contains("Danger zone"))
        compose.tapRow("Organisation settings")
        assertTrue(opened)
    }

    @Test
    fun meWithoutOrganisationSettings() {
        compose.setContent { NgoTheme { MePage(person, bvism.copy(owner = false), MeActions()) } }
        assertFalse(compose.classicRows().any { it.startsWith("Organisation settings") })
    }

    /** Me says how much someone may do in one short line, and every permission only when asked (reviewer, 2026-12-21). */
    @Test
    fun meSaysAccessShortly_andAllOnAsking() {
        val helper = bvism.copy(owner = false, permissions = listOf("people.list", "people.view"))
        compose.setContent { NgoTheme { MePage(person, helper, MeActions()) } }
        val short = compose.classicRows().first { it.startsWith("Your access in BVISM") }
        assertTrue(short, short.contains("2 permissions in all"))
        assertFalse(compose.classicRows().any { it.startsWith(compose.activity.getString(Permission.byId("people.view")!!.area.title) + ": ") })
        compose.tapRow("Your access in BVISM")
        val area = compose.activity.getString(Permission.byId("people.view")!!.area.title)
        val all = compose.classicRows().first { it.startsWith("$area: ") }
        assertTrue(all, all.contains(compose.activity.getString(Permission.byId("people.view")!!.title)))
    }
}
