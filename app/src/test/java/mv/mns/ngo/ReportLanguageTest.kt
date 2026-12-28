package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import mv.mns.ngo.ui.reports.inReportLanguage
import mv.mns.ngo.ui.reports.reportDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Owner, 2026-12-28: the annual report is written in its own language whatever the app's language: with the app in
 * English, a Dhivehi report's headings, filled words and dates are Dhivehi, and the other way round.
 */
@RunWith(RobolectricTestRunner::class)
class ReportLanguageTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theReportsWordsAreInItsLanguage_theAppsStayInTheApps() {
        var dhivehi = listOf<String>()
        var english = listOf<String>()
        var app = ""
        compose.setContent {
            dhivehi = inReportLanguage("dv") { listOf(stringResource(R.string.reports_ministry_1), stringResource(R.string.reports_fill_date, reportDate("2026-01-19"))) }
            english = inReportLanguage("en") { listOf(stringResource(R.string.reports_ministry_1), reportDate("2026-01-19")) }
            app = stringResource(R.string.reports_language)
        }
        compose.waitForIdle()
        assertEquals(listOf("ޖަމްޢިއްޔާއާއި ބެހޭ މައުލޫމާތު", "ބޭއްވުނު ތާރީޚް: 19 ޖެނުއަރީ 2026"), dhivehi)
        assertEquals("About the association", english[0])
        assertEquals("Language of the report", app)
    }
}
