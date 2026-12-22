package mv.mns.ngo

import mv.mns.ngo.data.ClassesSource
import mv.mns.ngo.data.Quran
import mv.mns.ngo.data.SchoolClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Memorising: the surah and verses chosen, not typed (owner, 2026-12-12), and only in the classes that memorise. */
class QuranTest {

    @Test
    fun theSurahsAndTheirVersesAreComplete() {
        assertEquals(114, Quran.SURAHS.size)
        assertEquals(6236, Quran.SURAHS.sumOf { it.verses })
        assertEquals(Quran.Surah(67, "Al-Mulk", 30), Quran.SURAHS[66])
        assertEquals(Quran.Surah(114, "An-Nas", 6), Quran.SURAHS.last())
    }

    @Test
    fun aNoteWrittenFromTheChoiceIsReadBack_inEitherLanguage() {
        assertEquals(Quran.Recited(67, 1, 10), Quran.recited("Al-Mulk, verses 1 to 10"))
        assertEquals(Quran.Recited(67, 11, 20), Quran.recited("Al-Mulk، އާޔަތް 11 އިން 20 އަށް"))
        // A longer name is not taken for a shorter one that starts it.
        assertEquals(Quran.Recited(110, 1, 3), Quran.recited("An-Nasr, verses 1 to 3"))
        assertEquals(Quran.Recited(114, 2, 2), Quran.recited("An-Nas, verses 2 to 2"))
        // Typed by hand, or verses the surah does not have: not a choice.
        assertNull(Quran.recited("memorized Al-Mulk 1 to 10"))
        assertNull(Quran.recited("Al-Mulk, verses 25 to 40"))
    }

    @Test
    fun theNextDayGoesOnFromTheVerseAfter() {
        assertEquals(Quran.Recited(67, 11, 11), Quran.next(Quran.Recited(67, 1, 10)))
        // The surah finished: the teacher chooses where next.
        assertNull(Quran.next(Quran.Recited(67, 21, 30)))
    }

    @Test
    fun eachVerseIsInItsPart() {
        assertEquals(1, Quran.partOf(1, 1))
        assertEquals(1, Quran.partOf(2, 141))
        assertEquals(2, Quran.partOf(2, 142))
        assertEquals(29, Quran.partOf(67, 1))
        assertEquals(29, Quran.partOf(77, 50))
        assertEquals(30, Quran.partOf(114, 6))
    }

    @Test
    fun whatEachHasMemorisedComesFromTheirDays_widenedByWhatWasNotedBefore() {
        val days = listOf(
            mv.mns.ngo.data.ClassSession("s1", "2026-12-09", present = setOf("a"), notes = mapOf("a" to "An-Naba, verses 1 to 40")),
            mv.mns.ngo.data.ClassSession("s2", "2026-12-12", present = setOf("a", "b"), notes = mapOf("a" to "Al-Mulk, verses 11 to 20", "b" to "worked on tajweed")))
        assertEquals(listOf("2026-12-12" to Quran.Recited(67, 11, 20), "2026-12-09" to Quran.Recited(78, 1, 40)), mv.mns.ngo.data.MemorisedDays.recited("a", days))
        val kept = mapOf("b" to mv.mns.ngo.data.Memorised(30, 30))
        assertEquals(mapOf("a" to mv.mns.ngo.data.Memorised(29, 30, Quran.Place(67, 11), Quran.Place(78, 40)), "b" to mv.mns.ngo.data.Memorised(30, 30)),
            mv.mns.ngo.data.MemorisedDays.ranges(kept, days, listOf("a", "b", "c")))
    }

    @Test
    fun onlyAClassThatMemorisesHasIt() {
        assertFalse(ClassesSource.read("c1", ClassesSource.write(SchoolClass("c1", "Arabic"))).recitation)
        assertTrue(ClassesSource.read("c2", ClassesSource.write(SchoolClass("c2", "Hifz", recitation = true))).recitation)
        // Saved before it was a class's own setting: one with guest examiners is the class that memorises.
        val before = ClassesSource.write(SchoolClass("c3", "Hifz", examiners = listOf("examiner@x.mv"))) - "recitation"
        assertTrue(ClassesSource.read("c3", before).recitation)
        assertFalse(ClassesSource.read("c1", ClassesSource.write(SchoolClass("c1", "Arabic")) - "recitation").recitation)
    }

    @Test
    fun aDayCanRunOnIntoALaterSurah() {
        // Owner, 2026-12-16: a student memorised from Al-Fatihah verse 2 to Al-Baqarah verse 10.
        val span = Quran.Recited(1, 2, 10, toSurah = 2)
        assertEquals(span, Quran.recited("Al-Fatihah, verse 2 to Al-Baqarah, verse 10"))
        assertEquals(span, Quran.recited("Al-Fatihah، އާޔަތް 2 އިން Al-Baqarah، އާޔަތް 10 އަށް"))
        // The end's verse counts in its own surah: 10 is past Al-Fatihah's 7 verses, not Al-Baqarah's 286.
        assertTrue(span.fits)
        assertFalse(Quran.Recited(1, 2, 10).fits)
        // Never backwards, and never past the end surah's last verse.
        assertNull(Quran.recited("Al-Baqarah, verse 2 to Al-Fatihah, verse 5"))
        assertNull(Quran.recited("Al-Fatihah, verse 2 to Al-Baqarah, verse 300"))
        // An-Nas is not found inside An-Nasr.
        assertEquals(Quran.Recited(109, 1, 3, toSurah = 110), Quran.recited("Al-Kafirun, verse 1 to An-Nasr, verse 3"))
        // The next day goes on in the surah it ended in.
        assertEquals(Quran.Recited(2, 11, 11), Quran.next(span))
        // What they have memorised reaches the part its end is in.
        val days = listOf(mv.mns.ngo.data.ClassSession("d1", "2026-12-16", notes = mapOf("a" to "Al-Fatihah, verse 1 to Al-Baqarah, verse 150")))
        assertEquals(mapOf("a" to mv.mns.ngo.data.Memorised(1, 2, Quran.Place(1, 1), Quran.Place(2, 150))), mv.mns.ngo.data.MemorisedDays.ranges(emptyMap(), days, listOf("a")))
    }

    @Test
    fun whatWasMemorisedBeforeIsChosenBySurahAndVerse_asEachDayIs() {
        // Owner, 2026-12-22: a student's page chose parts ("Part 1 to 3") while each day chose the surah and verses.
        val before = mv.mns.ngo.data.Memorised.of(Quran.Place(78, 1), Quran.Place(114, 6))
        assertEquals(mv.mns.ngo.data.Memorised(30, 30, Quran.Place(78, 1), Quran.Place(114, 6)), before)
        // Either way round: some memorise from the end.
        assertEquals(29, mv.mns.ngo.data.Memorised.of(Quran.Place(114, 6), Quran.Place(67, 1)).to)
        assertFalse(Quran.Place(1, 8).fits)
        assertTrue(Quran.Place(2, 286).fits)
        // A day goes beyond it: both the parts and where it begins widen.
        val days = listOf(mv.mns.ngo.data.ClassSession("d1", "2026-12-20", notes = mapOf("a" to "Al-Mulk, verses 1 to 30", "b" to "Al-Mulk, verses 1 to 30")))
        val ranges = mv.mns.ngo.data.MemorisedDays.ranges(mapOf("a" to before, "b" to mv.mns.ngo.data.Memorised(30, 30)), days, listOf("a", "b"))
        assertEquals(mv.mns.ngo.data.Memorised(29, 30, Quran.Place(67, 1), Quran.Place(114, 6)), ranges["a"])
        // Noted before by parts only: where it begins is not known, so only the parts are said.
        assertEquals(mv.mns.ngo.data.Memorised(29, 30), ranges["b"])
    }
}
