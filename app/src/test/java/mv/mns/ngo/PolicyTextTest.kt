package mv.mns.ngo

import mv.mns.ngo.data.PolicyText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A policy's text read into its parts, for any organisation and country, and one part changed at a time (owner, 2026-11-12). */
class PolicyTextTest {

    // BVISM's way: chapters, points, A, then numbers again under A.
    private val bvism = """
        The rules of the society, passed by the general meeting.

        Chapter 1: Name and purpose
        1. The society is called the Blind and Visually Impaired Society of Maldives.
        2. Its short name is BVISM.
        A. In Dhivehi documents its name is written in full.
        1. On letters.
        2. On the seal.
        B. In English documents the short name may be used.
        3. Its office is in Addu City.
        Chapter 2: Members
        1. Anyone over 18 may join.
        It is open to everyone, with or without a disability.
        2. Members pay a yearly fee.
    """.trimIndent()

    @Test
    fun theLevelsComeFromTheDocument_withNumbersStartingAgainDeeper() {
        val r = PolicyText.read(bvism)
        assertEquals(listOf("The rules of the society, passed by the general meeting."), r.intro)
        assertEquals(listOf("Chapter 1", "Chapter 2"), r.parts.map { it.mark })
        assertEquals("Name and purpose", r.parts[0].title)
        assertEquals(listOf("1.", "2.", "3."), r.parts[0].parts.map { it.mark })
        val two = r.at("1.2")!!
        assertEquals("Its short name is BVISM.", two.title)
        assertEquals(listOf("A.", "B."), two.parts.map { it.mark })
        assertEquals(listOf("1.", "2."), r.at("1.2.1")!!.parts.map { it.mark })
        assertEquals("On the seal.", r.at("1.2.1.2")!!.title)
        // A line with no mark belongs to the part above.
        assertEquals(listOf("It is open to everyone, with or without a disability."), r.at("2.1")!!.body)
        assertEquals(listOf(2, 5, 2, 2), r.levels())
        assertNull(r.at("3"))
    }

    @Test
    fun aLawsWay_numberFirstInDhivehi_andThaanaLetters() {
        val law = """
            1 ވަނަ ބާބު: ތަޢާރަފު
            1. މި ޤާނޫނަކީ ...
            (ހ) ފުރަތަމަ ...
            (ށ) ދެވަނަ ...
            (1) ...
            (2) ...
            (ނ) ތިންވަނަ ...
            2. ...
            2 ވަނަ ބާބު: ޙައްޤުތައް
            3. ...
        """.trimIndent()
        val r = PolicyText.read(law)
        assertEquals(2, r.parts.size)
        assertEquals("ތަޢާރަފު", r.parts[0].title)
        assertEquals(listOf("(ހ)", "(ށ)", "(ނ)"), r.at("1.1")!!.parts.map { it.mark })
        assertEquals(listOf("(1)", "(2)"), r.at("1.1.2")!!.parts.map { it.mark })
        assertEquals(listOf("3."), r.parts[1].parts.map { it.mark })
    }

    @Test
    fun partsSectionsAndLetters_andWhatIsOnlyText() {
        val act = """
            Part I: General
            Section 1. Short title
            (1) This Act may be cited as ...
            (a) first;
            (h) eighth;
            (i) ninth, a letter after h;
            (ii) a number, not a letter.
            Part of the money goes to the fund.
            Part II: Rights
            Section 2. Equality
            - Everyone is equal.
            - No one is left out.
        """.trimIndent()
        val r = PolicyText.read(act)
        assertEquals(listOf("Part I", "Part II"), r.parts.map { it.mark })
        val first = r.at("1.1.1")!!
        assertEquals(listOf("(a)", "(h)", "(i)"), first.parts.map { it.mark })
        // "(ii)" after "(i)" goes under it as roman numbering; "Part of ..." is text of the part above.
        assertEquals(listOf("(ii)"), r.at("1.1.1.3")!!.parts.map { it.mark })
        assertEquals(listOf("Part of the money goes to the fund."), r.at("1.1.1.3.1")!!.body)
        assertEquals(listOf("-", "-"), r.at("2.1")!!.parts.map { it.mark })
    }

    @Test
    fun changingOnePartChangesExactlyItsOwnLines() {
        // The old system's mistake: changing "apple" changed "ball", or kept the old line and added a new one.
        val list = "1. Apple\n2. Ball\n3. Cat"
        assertEquals("1. Mango\n2. Ball\n3. Cat", PolicyText.change(list, "1", "1. Mango"))
        assertEquals("1. Apple\n2. Bat\n3. Cat", PolicyText.change(list, "2", "2. Bat"))
        assertEquals("1. Apple\n2. Ball\n3. Cow", PolicyText.change(list, "3", "3. Cow"))
        // A part with its own parts: only its own lines change; its parts stay.
        val changed = PolicyText.change(bvism, "1.2", "2. Its short name is BVISM, written in capitals.\nAs agreed in 2010.")
        val r = PolicyText.read(changed)
        assertEquals("Its short name is BVISM, written in capitals.", r.at("1.2")!!.title)
        assertEquals(listOf("As agreed in 2010."), r.at("1.2")!!.body)
        assertEquals(listOf("A.", "B."), r.at("1.2")!!.parts.map { it.mark })
        assertEquals(PolicyText.read(bvism).at("1.1"), r.at("1.1"))
        assertEquals(PolicyText.read(bvism).at("2")!!.parts.map { it.title }, r.at("2")!!.parts.map { it.title })
        // Its own text, to change, is its first line and its own lines only.
        assertEquals("1. Anyone over 18 may join.\nIt is open to everyone, with or without a disability.", PolicyText.ownText(bvism, "2.1"))
    }

    @Test
    fun addingAfterAndRemovingTakeTheWholePart() {
        val list = "1. Apple\na. Red\n2. Ball"
        assertEquals("1. Apple\na. Red\n2. Bat\n2. Ball", PolicyText.addAfter(list, "1", "2. Bat"))
        assertEquals("2. Ball", PolicyText.remove(list, "1"))
        assertEquals("1. Apple\na. Red", PolicyText.remove(list, "2"))
        // Nothing at that place: the text stays as it is.
        assertEquals(list, PolicyText.change(list, "9", "x"))
    }
}
