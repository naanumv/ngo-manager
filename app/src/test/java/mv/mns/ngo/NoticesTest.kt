package mv.mns.ngo

import mv.mns.ngo.data.BoardNotice
import mv.mns.ngo.data.NoticeText
import mv.mns.ngo.data.NoticeText.Kind
import mv.mns.ngo.data.NoticesSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The notice board's text, read one part at a time with what can be tapped (owner, 2026-11-12). */
class NoticesTest {
    @Test
    fun eachLineIsAParagraphOfItsOwn() {
        assertEquals(listOf("AGM on 20 December.", "Venue: Alunthila."), NoticeText.paragraphs("AGM on 20 December.\n\n  Venue: Alunthila.  \n"))
    }

    @Test
    fun phoneNumbersEmailsAndLinksCanBeTapped() {
        val taps = NoticeText.taps("Call 7553755 or +960 990 0006, write to bvism2010@gmail.com, or see www.bvism.mv.")
        assertEquals(listOf(Kind.PHONE, Kind.PHONE, Kind.EMAIL, Kind.LINK), taps.map { it.kind })
        assertEquals(listOf("tel:7553755", "tel:+9609900006", "mailto:bvism2010@gmail.com", "https://www.bvism.mv"), taps.map { it.target })
        assertEquals("www.bvism.mv", taps.last().text)
    }

    @Test
    fun theOldSystemsListsOfEmailsAndNumbers_eachToTap() {
        // As in the notices brought in from the old system (owner, 2026-12-06): one line, one button for each.
        assertEquals(listOf("mailto:sales@sunsiyam.com", "mailto:book@sunsiyam.com", "mailto:hello@villaresorts.com"),
            NoticeText.taps("sales@sunsiyam.com, book@sunsiyam.com, hello@villaresorts.com").map { it.target })
        assertEquals(listOf("tel:+9603300001", "tel:+9606500002", "tel:+9607300003"),
            NoticeText.taps("Phone: +9603300001, +9606500002, +9607300003").map { it.target })
        assertEquals(listOf("mailto:hello@nova-maldives.com", "tel:+9606600004", "tel:+9607200005"),
            NoticeText.taps("14. hello@nova-maldives.com — +960 66 00 004 / WhatsApp/Viber: +960 720 0005").map { it.target })
    }

    @Test
    fun datesAmountsAndShortNumbersAreNotPhoneNumbers() {
        assertEquals(emptyList<NoticeText.Tap>(), NoticeText.taps("On 2026-12-20, the fee is 1,500.00 MVR, room 204, year 2026."))
        // An email's digits are not a phone number either.
        assertEquals(listOf(Kind.EMAIL), NoticeText.taps("ali1234567@gmail.com").map { it.kind })
    }

    @Test
    fun pinnedFirstThenTheNewest_andAPastNoticeLeavesTheBoard() {
        val a = BoardNotice("a", "Old", "x", postedOn = "2026-11-01")
        val b = BoardNotice("b", "New", "x", postedOn = "2026-11-10")
        val c = BoardNotice("c", "Pinned", "x", postedOn = "2026-10-01", pinned = true)
        assertEquals(listOf("c", "b", "a"), listOf(a, b, c).sortedWith(NoticesSource.ORDER).map { it.id })
        assertTrue(a.copy(until = "2026-11-12").current("2026-11-12"))
        assertFalse(a.copy(until = "2026-11-11").current("2026-11-12"))
        assertEquals(c, NoticesSource.read("c", NoticesSource.write(c)))
    }

    @Test
    fun twoNoticesOfOneDayComeNewestFirst() {
        // Owner, 2026-12-16: the fifth notice of a day showed under the fourth.
        val fourth = BoardNotice("zzz", "Day 4", "x", postedOn = "2026-12-14", postedAt = 1_000L)
        val fifth = BoardNotice("aaa", "Day 5", "x", postedOn = "2026-12-14", postedAt = 2_000L)
        assertEquals(listOf("Day 5", "Day 4"), listOf(fourth, fifth).sortedWith(mv.mns.ngo.data.NoticesSource.ORDER).map { it.title })
    }

    @Test
    fun theTimePostedIsKeptWhenANoticeIsChanged() {
        val n = BoardNotice("n1", "AGM", "x", postedOn = "2026-12-14", postedAt = 1_765_700_000_000L)
        val back = mv.mns.ngo.data.NoticesSource.read("n1", mv.mns.ngo.data.NoticesSource.write(n))
        assertEquals(1_765_700_000_000L, back.postedAt)
    }

    @Test
    fun aNoticeWithoutATitleTakesTheFirstWordsOfItsText() {
        // Owner, 2026-12-27: a committee's notice posted without a title was refused; now it is named as notes are.
        assertEquals("Meeting moved", mv.mns.ngo.data.NoticeInput.titleOf("  Meeting moved ", "Text"))
        assertEquals("The general meeting is on Saturday at the hall", mv.mns.ngo.data.NoticeInput.titleOf("",
            "\nThe general meeting is on Saturday at the hall\nBring your card."))
        assertEquals("Everyone is welcome to the awareness walk along…",
            mv.mns.ngo.data.NoticeInput.titleOf(" ", "Everyone is welcome to the awareness walk along the beach road"))
    }
}
