package mv.mns.ngo

import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Responding
import mv.mns.ngo.ui.notices.RespondingDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
