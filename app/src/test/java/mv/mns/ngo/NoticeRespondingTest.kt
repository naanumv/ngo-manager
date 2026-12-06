package mv.mns.ngo

import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.NoticesSource
import mv.mns.ngo.data.Responding
import mv.mns.ngo.ui.notices.RespondingDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Asking for responses on a notice (owner, 2026-11-16): what the form makes, and what it refuses. */
class NoticeRespondingTest {
    private val phone = FormField("phone", "Phone", FieldType.Phone)
    private val island = FormField("island", "Island", FieldType.Text)
    private val form = MemberForm(listOf(phone, island))
    private val size = FormField("size", "T-shirt size", FieldType.Choice, required = true, choices = listOf("S", "M", "L"))

    @Test
    fun offAsksNothing_andAChangeKeepsWhatWasAsked() {
        assertNull(RespondingDraft(null).made(form))
        val asked = Responding(listOf("island"), listOf(size), "2026-12-01", 20)
        assertEquals(asked, RespondingDraft(asked).made(form))
    }

    @Test
    fun detailsFollowTheRecordsOrder_andTheMostIsANumber() {
        val d = RespondingDraft(null).apply { on = true; fromRecord = setOf("island", "phone"); most = "" }
        assertEquals(listOf("phone", "island"), d.made(form)!!.fromRecord)
        assertEquals(0, d.made(form)!!.most)
        assertNull(d.problem(form))
        d.most = "0"
        assertEquals(R.string.notice_respond_error_most, d.problem(form))
    }

    @Test
    fun askingNeedsADetailOrAQuestion() {
        val d = RespondingDraft(null).apply { on = true }
        assertEquals(R.string.notice_respond_error_nothing, d.problem(form))
        d.questions = listOf(size.copy(retired = true))
        assertEquals(R.string.notice_respond_error_nothing, d.problem(form))
        d.questions = listOf(size)
        assertNull(d.problem(form))
    }

    @Test
    fun filesAloneAreSomethingAsked_andOffTheyAskNothing() {
        val d = RespondingDraft(null).apply { on = true; files = 2; filesAsk = " Your CV "; fileRequired = true }
        assertNull(d.problem(form))
        assertEquals(Triple(2, "Your CV", true), d.made(form)!!.let { Triple(it.files, it.filesAsk, it.fileRequired) })
        // No files: what to attach and "needed" are dropped, not kept hidden.
        d.files = 0
        assertEquals(Triple(0, "", false), d.made(form)!!.let { Triple(it.files, it.filesAsk, it.fileRequired) })
    }

    @Test
    fun aResponseChangesOnlyWhenAllowed_andUntilTheLastDay() {
        val r = Responding(questions = listOf(size), closesOn = "2026-12-01")
        assertTrue(r.changeable("2026-11-30"))
        assertFalse(r.changeable("2026-12-02"))
        assertFalse(r.copy(canChange = false).changeable("2026-11-30"))
    }

    @Test
    fun anEarliersQuestionsAreCopied_butNotItsDayOrItsMost() {
        val earlier = Responding(listOf("island"), listOf(size, island.copy(id = "old", retired = true)), "2025-12-01", 50,
            canChange = false, files = 1, filesAsk = "A photo")
        val d = RespondingDraft(null).apply { on = true; closesOn = "2026-12-10"; copyFrom(earlier) }
        val made = d.made(form)!!
        assertEquals(listOf("island") to listOf(size), made.fromRecord to made.questions)
        assertEquals("2026-12-10" to 0, made.closesOn to made.most)
        assertEquals(Triple(false, 1, "A photo"), Triple(made.canChange, made.files, made.filesAsk))
    }

    @Test
    fun storedAndReadBack_andAnOlderNoticeStillLetsResponsesChange() {
        val n = BoardNotice("n1", "Jobs", "We are hiring.", responding = Responding(listOf("phone"), closesOn = "2026-12-01", canChange = false, files = 3,
            filesAsk = "Your CV", fileRequired = true))
        assertEquals(n.responding, NoticesSource.read("n1", NoticesSource.write(n)).responding)
        val old = NoticesSource.write(n).toMutableMap().apply {
            put("responding", mapOf("fromRecord" to emptyList<String>(), "questions" to emptyList<Any>(), "closesOn" to "", "most" to 0))
        }
        assertEquals(Responding(), NoticesSource.read("n1", old).responding)
    }

    @Test
    fun severalClassesAndSharedCommittees_storedAndReadBack_andAnOlderOneClassNoticeStillReads() {
        val n = BoardNotice("n1", "Classes open", "Apply now.", responding = Responding(joinsClasses = listOf("c1" to "Hifz 1", "c2" to "Arabic"),
            sharedWith = listOf("g1", "g2", "g3", "g4")))
        val back = NoticesSource.read("n1", NoticesSource.write(n)).responding!!
        assertEquals(listOf("c1" to "Hifz 1", "c2" to "Arabic"), back.joinsClasses)
        // As many committees as the database rules look through.
        assertEquals(listOf("g1", "g2", "g3"), back.sharedWith)
        val old = NoticesSource.write(n).toMutableMap().apply {
            put("responding", mapOf("fromRecord" to emptyList<String>(), "questions" to emptyList<Any>(), "closesOn" to "", "most" to 0,
                "joinsClass" to "c1", "joinsClassName" to "Hifz 1"))
        }
        assertEquals(listOf("c1" to "Hifz 1"), NoticesSource.read("n1", old).responding!!.joinsClasses)
    }

    @Test
    fun aResponseSaysTheClassesItAsksToJoin_anOlderOneTheOnlyClassOpened() {
        val two = Responding(joinsClasses = listOf("c1" to "Hifz 1", "c2" to "Arabic"))
        val one = mv.mns.ngo.data.NoticeResponse("a@x.mv", "Aisha", emptyList(), emptyMap(), "2026-12-07", classes = listOf("c2"))
        assertEquals(listOf("c2" to "Arabic"), mv.mns.ngo.ui.notices.askedClasses(one, two))
        val older = one.copy(classes = emptyList())
        assertEquals(listOf("c1" to "Hifz 1"), mv.mns.ngo.ui.notices.askedClasses(older, Responding(joinsClasses = listOf("c1" to "Hifz 1"))))
        assertEquals(emptyList<Pair<String, String>>(), mv.mns.ngo.ui.notices.askedClasses(older, two))
        val read = NoticesSource.readResponse("a@x.mv", mapOf("name" to "Aisha", "classes" to listOf("c1", "c2")))
        assertEquals(listOf("c1", "c2"), read.classes)
    }
}
