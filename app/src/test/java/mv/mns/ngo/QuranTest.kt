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
    fun onlyAClassThatMemorisesHasIt() {
        assertFalse(ClassesSource.read("c1", ClassesSource.write(SchoolClass("c1", "Arabic"))).recitation)
        assertTrue(ClassesSource.read("c2", ClassesSource.write(SchoolClass("c2", "Hifz", recitation = true))).recitation)
        // Saved before it was a class's own setting: one with guest examiners is the class that memorises.
        val before = ClassesSource.write(SchoolClass("c3", "Hifz", examiners = listOf("examiner@x.mv"))) - "recitation"
        assertTrue(ClassesSource.read("c3", before).recitation)
        assertFalse(ClassesSource.read("c1", ClassesSource.write(SchoolClass("c1", "Arabic")) - "recitation").recitation)
    }
}
