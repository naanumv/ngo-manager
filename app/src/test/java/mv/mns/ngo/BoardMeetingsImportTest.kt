package mv.mns.ngo

import mv.mns.ngo.data.Decision
import mv.mns.ngo.data.MeetingsImport
import mv.mns.ngo.data.Minutes
import mv.mns.ngo.data.MinutesTemplate
import mv.mns.ngo.data.TemplatePart
import mv.mns.ngo.data.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * BVISM's board meetings 2026/01, 2026/02 and 2026/03, from the owner's transcripts (2026-12-29), brought in from a sheet and
 * read back as the organisation writes its minutes. The sheet written here is the one given to the owner.
 */
class BoardMeetingsImportTest {
    private val closing = "Jalsaa baavvumah Google Meet ah evves varakah faisaa haradheh nuveeeve."

    private val sheet = listOf(
        MeetingsImport.COLUMN_NAMES,
        listOf("19/01/2026", "09:30", "10:22", "2026/01", "Raees Hussain Shareef",
            "Hussain Shareef, Ali Sameem, Mohamed Nahil, Sibugathullah Ahmed, Abdul Razzag Abdul Samad, Aminath Ali, Abdulla Ziyau, " +
                "Moosa Dawood, Shafiyya Hussain, Fathimath Ibrahim",
            "",
            "1: Jamiyyaage 16 vana aharee aammu jalsaa baavvaane thaareekhakaai vaguthakaai ejenda faaskurumaa medhu gotheh nimmun.\n" +
                "2: Kuriyah oiy 2 aharu jamiyyaage harakaaiythah hingaane gothuge pleyn faaskurumaa medhu gotheh nimmun.",
            "1: Jamiyyaage 16 vana aharee aammu jalsaa, 30 January 2026 vaa hukuru dhuvahuge rey 20:45 gai baavvumashaai, ejendaage gothugai " +
                "(a) Keerithi Quraanuge barakaathun jalsaa feshun, (b) 2025 vana aharu jamiyyaa hingaidhiya gothuge report hushahalhaa faaskurun, " +
                "(c) 2025 vana aharu jamiyyaain kuriyah gendhiya class thakun vana vanayah dhiya dharivarunge nanthah i'ulaanu kurun, " +
                "(d) jamiyyaage raeesge vaahakafulhu dhekkevun, (e) aammu membarehge shuooru faalhukurun himenumah faas kurevuneve. " +
                "Mi hushahelhumakee (Sibugathullah Ahmed) hushahalhaa (Aminath Ali) thaaeedhu koffaivaa hushahelhumekeve. " +
                "Mi hushahelhun faasvefaivanee vote gai baiverivi 9 menbarunge therein 5 menbarunge aglabiyyathunneve.\n" +
                "2: Kuriyah oiy 2 aharu jamiyyaage harakaaiythah hingaane gothuge pleyn gai himeneh 2026 vana aharuge harakaaiythakah badhalu " +
                "nugeneveyne kamashaai, 2027 vana aharuge harakaaiythah hingumah pleyn gai kandaalhaafaivaa thaareekhuthakah badhalu " +
                "genevidhaane kamah faas kurevuneve. Mi hushahelhumakee (Fathimath Ibrahim) hushahalhaa (Ali Sameem) thaaeedhu koffaivaa " +
                "hushahelhumekeve. Mi hushahelhun faasvefaivanee vote gai baiverivi 9 menbarunge therein 8 menbarunge aglabiyyathunneve.",
            "", closing),
        listOf("24/01/2026", "21:32", "23:00", "2026/02", "Raees Hussain Shareef",
            "Hussain Shareef, Ali Sameem, Mohamed Sadhaam, Sibugathullah Ahmed, Abdulla Ziyau, Moosa Dawood, Shafiyya Hussain",
            "Abdul Razzag Abdul Samad",
            "1: 2025 vana aharu jamiyyaa hingaidhiya gothuge aharee report hushahalhaa faaskurun.",
            "1: 2025 vana aharu jamiyyaa hingaidhiya gothuge aharee report, report committee in thayyaaru koffaivaa gothah faas kurevuneve. " +
                "Mi hushahelhumakee riyaasathun hushahalhaafaivaa hushahelhumekeve. " +
                "Mi hushahelhun faasvefaivanee vote gai baiverivi 6 menbarunge ithifaaguneve.",
            "", closing),
        // From the owner's transcript of 1 January 2027.
        listOf("29/01/2026", "22:01", "22:21", "2026/03", "Raees Hussain Shareef",
            "Hussain Shareef, Mohamed Sadhaam, Mohamed Nahil, Sibugathullah Ahmed, Aminath Ali, Abdulla Ziyau, Moosa Dawood, Shafiyya Hussain",
            "Ali Sameem",
            "1: 2025 vana aharu jamiyyaa hingaidhiya gothuge report review kurumaa medhu gotheh nimmun.",
            "1: 2025 vana aharu jamiyyaa hingaidhiya gothuge report gai himeney fen valhu ge budget ge gothugai himenifaivaa 25000 rufiyaa, " +
                "40000 rufiyaa ah bodukurumashaai ehenihen adhi idhaaree budget 45000 rufiyaa ah badhalu kurumah faas kurevuneve. " +
                "Mi hushahelhumakee (Mohamed Nahil) hushahalhaa (Mohamed Sadhaam) thaaeedhu koffaivaa hushahelhumekeve. " +
                "Mi hushahelhun faasvefaivanee vote gai baiverivi 7 menbarunge ithifaaguneve.",
            "", closing))

    private val template = MinutesTemplate(
        parts = listOf(
            TemplatePart(MinutesTemplate.TITLE), TemplatePart(MinutesTemplate.DATE, heading = "Thaareekh"),
            TemplatePart(MinutesTemplate.BEGAN, heading = "Jalsaa feshi gadi"), TemplatePart(MinutesTemplate.PLACE, on = false),
            TemplatePart(MinutesTemplate.PRESENT, heading = "Haaziruvi membarun"), TemplatePart(MinutesTemplate.LATE, on = false),
            TemplatePart(MinutesTemplate.APOLOGIES, heading = "Salaamugai"), TemplatePart(MinutesTemplate.ABSENT, on = false),
            TemplatePart(MinutesTemplate.GUESTS, on = false), TemplatePart(MinutesTemplate.AGENDA, heading = "Ejenda"),
            TemplatePart(MinutesTemplate.DECISIONS, heading = "Faas kurevunu kankan"), TemplatePart(MinutesTemplate.FOLLOW_UPS, on = false),
            TemplatePart(MinutesTemplate.NOTES, on = false), TemplatePart(MinutesTemplate.ENDED, heading = "Jalsaa nimunu gadi"),
            TemplatePart(MinutesTemplate.CHAIR, heading = "Riyaasathu belehehtevy"), TemplatePart(MinutesTemplate.CLOSING)),
        title = "[group] meeting [number]",
        byVote = "Mi hushahelhumakee ([proposer]) hushahalhaa ([seconder]) thaaeedhu koffaivaa hushahelhumekeve. [result]",
        byAll = "Mi hushahelhun faasvefaivanee vote gai baiverivi hurihaa menbarunge ithifaaguneve.",
        byMost = "Mi hushahelhun faasvefaivanee menbarunge aglabiyyathunneve.",
        passed = "Mi hushahelhun faasvefaivanee vote gai baiverivi [voted] menbarunge therein [for] menbarunge aglabiyyathunneve.",
        notPassed = "Mi hushahelhu vote gai baiverivi [voted] menbarunge therein [against] menbarun dhekolhah vote dhinumun faasnuvee eve.",
        kept = "")

    private val people = listOf("k1" to "Moosa Dawood", "k2" to "Ali Sameem", "k3" to "Abdul Razzag Abdul Samad", "k4" to "Aminath Ali",
        "k5" to "Fathimath Ibrahim")

    @Test
    fun theBoardMeetingsComeInAndReadAsTheTranscripts() {
        File("build/shots").mkdirs()
        File("build/shots/BVISM board meetings 2026.xlsx").writeBytes(Xlsx.write(sheet, "Meetings"))
        var n = 0
        val check = MeetingsImport.check(sheet, people, emptyList(), "imp", "2026-12-29", "", { "m${n++}" })
        assertEquals(emptyList<Any>(), check.problems)
        assertEquals(3, check.ready.size)
        val (first, second, third) = check.ready.map { it.meeting }
        assertEquals("2026-01-29", third.date)
        assertEquals(listOf("k2"), third.apologies)
        assertEquals(listOf("Mohamed Nahil" to "Mohamed Sadhaam"), third.decisions.map { it.proposedBy to it.secondedBy })
        assertEquals(listOf("Sibugathullah Ahmed" to "Aminath Ali", "Fathimath Ibrahim" to "Ali Sameem"), first.decisions.map { it.proposedBy to it.secondedBy })
        assertEquals(listOf("k3"), second.apologies)
        val names = people.toMap()
        val lines = Minutes.write(template, second, "Board", names, date = { "24 January 2026" }, outside = false)
        assertEquals(listOf(
            "Board meeting 2026/02", "Thaareekh: 24 January 2026", "Jalsaa feshi gadi: 21:32", "Haaziruvi membarun",
            "1. Hussain Shareef", "2. Ali Sameem", "3. Mohamed Sadhaam", "4. Sibugathullah Ahmed", "5. Abdulla Ziyau", "6. Moosa Dawood",
            "7. Shafiyya Hussain", "Salaamugai", "1. Abdul Razzag Abdul Samad", "Ejenda",
            "1. 2025 vana aharu jamiyyaa hingaidhiya gothuge aharee report hushahalhaa faaskurun.", "Faas kurevunu kankan",
            "1. " + second.decisions.single().text, // as written: no sentence added after it
            "Jalsaa nimunu gadi: 23:00", "Riyaasathu belehehtevy: Raees Hussain Shareef", closing), lines)
        // Recorded since with its way (by vote), the template's sentence follows, as for any meeting.
        val voted = second.copy(decisions = second.decisions.map { it.copy(how = Decision.BY_VOTE, proposedBy = "Riyaasathu", inFavour = 6) })
        assertEquals(true, Minutes.write(template, voted, "Board", names, date = { "" }, outside = false).any { it.startsWith("Mi hushahelhumakee (Riyaasathu)") })
    }
}
