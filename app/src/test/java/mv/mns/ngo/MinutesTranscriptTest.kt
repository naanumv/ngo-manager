package mv.mns.ngo

import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.Meeting
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.MinutesTemplate
import mv.mns.ngo.data.TemplatePart
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Owner, 2026-12-28: a board meeting's minutes as BVISM writes them (board meeting 2026/01, 19 January 2026), written by
 * the app from a template with the organisation's own headings and vote sentence: the same parts, in the same order.
 */
class MinutesTranscriptTest {
    private val template = MinutesTemplate(
        parts = listOf(
            TemplatePart(MinutesTemplate.TITLE),
            TemplatePart(MinutesTemplate.DATE, heading = "Thaareekh"),
            TemplatePart(MinutesTemplate.BEGAN, heading = "Jalsaa feshi gadi"),
            TemplatePart(MinutesTemplate.PLACE, on = false),
            TemplatePart(MinutesTemplate.PRESENT, heading = "Haaziruvi membarun"),
            TemplatePart(MinutesTemplate.LATE, on = false),
            TemplatePart(MinutesTemplate.APOLOGIES, on = false),
            TemplatePart(MinutesTemplate.ABSENT, on = false),
            TemplatePart(MinutesTemplate.GUESTS, on = false),
            TemplatePart(MinutesTemplate.AGENDA, heading = "Ejenda"),
            TemplatePart(MinutesTemplate.DECISIONS, heading = "Faas kurevunu kankan"),
            TemplatePart(MinutesTemplate.FOLLOW_UPS, on = false),
            TemplatePart(MinutesTemplate.NOTES, on = false),
            TemplatePart(MinutesTemplate.ENDED, heading = "Jalsaa nimunu gadi"),
            TemplatePart(MinutesTemplate.CHAIR, heading = "Riyaasathu belehehtevy"),
            TemplatePart(MinutesTemplate.CLOSING)
        ),
        title = "Bord meeting-[number].",
        byVote = "Mi Hushaaelhumaki ([proposer]) Husha Alha ([seconder]) Thaaeedhu Kofavaa Hushaelhumekeve Mi Hushaelhun Faas Vefavani " +
            "Vote Gai Baiverivi [voted]: Menbarun Ge Therein [for]: menbarun ge agulabiyaathun neve.",
        byAll = "Ehenyeh nuvi.", byMost = "Ehenyeh nuvi.", passed = "", notPassed = "", kept = ""
    )

    private val names = listOf("Hussain Shareef", "Ali Sameem", "Mohamed Nahil", "Sibugathullah Ahmed", "Abdurrazaaq Abdussamaadh",
        "Aiminath Ali", "Abdhullah Ziyyau", "Moosaa Dhawoodh", "Shafiyya Hussain", "Fathimath Ibrahim")
        .mapIndexed { i, n -> "k$i" to n }.toMap()

    private val meeting = Meeting(
        id = "m1", date = "2026-01-19", time = "09:30", endTime = "10:22", number = "2026/01", chair = "raees Hussain Shareef",
        present = names.keys.toList(),
        agenda = listOf(
            "Jamiyyaage 16 vana aharee aammu jalsa baavvaane thaareekhakaai vaguthakaai ejenda faaskuruma medhu gotheh nimmun.",
            "Kuriyah oiy aharu jamiyyaage harakaaiythah hingaane gothuge pleyn faaskuruma medhu gotheh nimmun."),
        decisions = listOf(
            Decision("d1", "Jamiyyaage 16 vana ahary aamu jalsaa, 30-january-2026 vaa Hukuru dhuvahuge rey 20:45 gai bevumah Faas Kurevuneve.",
                how = Decision.BY_VOTE, proposedBy = "Sibugathullah Ahmed", secondedBy = "Aiminath Ali", inFavour = 5, abstained = 4),
            Decision("d2", "2027 vana aharuge harakaaithah pleyn gai kandaalhafai va thaareekhuthah badhal genevidhaane kamah faas kurevuneve.",
                how = Decision.BY_VOTE, proposedBy = "Fathimath Ibrahim", secondedBy = "Ali Sameem", inFavour = 8, abstained = 1)),
        closingNote = "Jalsaa beyvvumah Google Meet ah evves varakah faisa haradheh nuve eve."
    )

    @Test
    fun theBoardMeetingIsWrittenAsTheOrganisationWritesIt() {
        val lines = Minutes.write(template, meeting, "Board", names, date = { "19-January-2026" }, outside = false)
        assertEquals(listOf(
            "Bord meeting-2026/01.",
            "Thaareekh: 19-January-2026",
            "Jalsaa feshi gadi: 09:30",
            "Haaziruvi membarun",
            "1. Hussain Shareef", "2. Ali Sameem", "3. Mohamed Nahil", "4. Sibugathullah Ahmed", "5. Abdurrazaaq Abdussamaadh",
            "6. Aiminath Ali", "7. Abdhullah Ziyyau", "8. Moosaa Dhawoodh", "9. Shafiyya Hussain", "10. Fathimath Ibrahim",
            "Ejenda",
            "1. Jamiyyaage 16 vana aharee aammu jalsa baavvaane thaareekhakaai vaguthakaai ejenda faaskuruma medhu gotheh nimmun.",
            "2. Kuriyah oiy aharu jamiyyaage harakaaiythah hingaane gothuge pleyn faaskuruma medhu gotheh nimmun.",
            "Faas kurevunu kankan",
            "1. Jamiyyaage 16 vana ahary aamu jalsaa, 30-january-2026 vaa Hukuru dhuvahuge rey 20:45 gai bevumah Faas Kurevuneve.",
            "Mi Hushaaelhumaki (Sibugathullah Ahmed) Husha Alha (Aiminath Ali) Thaaeedhu Kofavaa Hushaelhumekeve Mi Hushaelhun Faas Vefavani " +
                "Vote Gai Baiverivi 9: Menbarun Ge Therein 5: menbarun ge agulabiyaathun neve.",
            "2. 2027 vana aharuge harakaaithah pleyn gai kandaalhafai va thaareekhuthah badhal genevidhaane kamah faas kurevuneve.",
            "Mi Hushaaelhumaki (Fathimath Ibrahim) Husha Alha (Ali Sameem) Thaaeedhu Kofavaa Hushaelhumekeve Mi Hushaelhun Faas Vefavani " +
                "Vote Gai Baiverivi 9: Menbarun Ge Therein 8: menbarun ge agulabiyaathun neve.",
            "Jalsaa nimunu gadi: 10:22",
            "Riyaasathu belehehtevy: raees Hussain Shareef",
            "Jalsaa beyvvumah Google Meet ah evves varakah faisa haradheh nuve eve."
        ), lines)
    }

    /** The result's own words may hold numbers: passed by a majority, or not passed, each said as the organisation says it. */
    @Test
    fun theResultSaysHowManyWhetherItPassedOrNot() {
        val t = template.copy(byVote = "Mi hushahelhumakee ([proposer]) hushahalhaa ([seconder]) thaaeedhu koffaivaa hushahelhumekeve. [result]",
            passed = "Mi hushahelhun faasvefaivanee vote gai baiverivi [voted] menbarunge therein [for] menbarunge aglabiyyathunneve.",
            notPassed = "Mi hushahelhu vote gai baiverivi [voted] menbarunge therein [against] menbarun dhekolhah vote dhinumun faasnuvee eve.")
        val yes = Decision("y", "A", how = Decision.BY_VOTE, proposedBy = "Sibugathullah Ahmed", secondedBy = "Aiminath Ali", inFavour = 5, abstained = 4)
        assertEquals("Mi hushahelhumakee (Sibugathullah Ahmed) hushahalhaa (Aiminath Ali) thaaeedhu koffaivaa hushahelhumekeve. " +
            "Mi hushahelhun faasvefaivanee vote gai baiverivi 9 menbarunge therein 5 menbarunge aglabiyyathunneve.", Minutes.how(t, yes, 10))
        val no = yes.copy(inFavour = 2, against = 6, abstained = 1)
        assertEquals(true, Minutes.how(t, no, 10).endsWith("vote gai baiverivi 9 menbarunge therein 6 menbarun dhekolhah vote dhinumun faasnuvee eve."))
    }
}
