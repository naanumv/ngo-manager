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
    fun theOwnersDhivehiDraft_twentyChaptersWithTheirPointsAndSubPoints() {
        // Owner's draft rules (2026-12-05): chapters "01." to "20.", points "ހ:" (one "(ހ):"), numbered points under
        // some of them. Before, "ހ:" was only text and chapter 02's lines 1 to 6 came out beside the chapters.
        val text = javaClass.classLoader!!.getResource("policy-dhivehi-draft.txt")!!.readText()
        val r = PolicyText.read(text)
        assertEquals((1..20).map { if (it < 10) "0$it." else "$it." }, r.parts.map { it.mark })
        assertEquals(13, r.at("1")!!.parts.size)
        assertEquals("ހ:", r.at("1.1")!!.mark)
        assertEquals((1..6).map { "$it." }, r.at("2.1")!!.parts.map { it.mark })
        assertEquals(2, r.at("2")!!.parts.size)
        // "(ހ):" and "ށ:" are one list.
        assertEquals(5, r.at("4")!!.parts.size)
        // Chapter 10: seven posts, each with its numbered duties.
        assertEquals(listOf(10, 7, 9, 7, 4, 5, 4), r.at("10")!!.parts.map { it.parts.size })
        // "4 ..." written without its dot stays a line of the part above it.
        assertEquals(1, r.at("10.5.3")!!.body.size)
        assertEquals(8, r.at("12")!!.parts.size)
    }

    @Test
    fun chaptersHoldingArticlesHoldingPoints_andAListStartingAgainUnderItsOwnKind() {
        val rules = """
            Chapter 1: General
            Article 1. Name
            The name is set by the founders.
            (a) In English.
            (1) On letters.
            (2) On the website.
            (b) In Dhivehi.
            Article 2. Office
            Chapter 2: Members
            Article 3. Joining
        """.trimIndent()
        val r = PolicyText.read(rules)
        assertEquals(listOf("Chapter 1", "Chapter 2"), r.parts.map { it.mark })
        assertEquals(listOf("Article 1", "Article 2"), r.at("1")!!.parts.map { it.mark })
        assertEquals(listOf("The name is set by the founders."), r.at("1.1")!!.body)
        assertEquals(listOf("(a)", "(b)"), r.at("1.1")!!.parts.map { it.mark })
        assertEquals(listOf("(1)", "(2)"), r.at("1.1.1")!!.parts.map { it.mark })
        assertEquals(listOf("Article 3"), r.at("2")!!.parts.map { it.mark })
        // "1." straight under "2." is a list inside it.
        val r2 = PolicyText.read("1. Name\n2. Office:\n1. Island\n2. Phone")
        assertEquals(listOf("1.", "2."), r2.parts.map { it.mark })
        assertEquals(listOf("1.", "2."), r2.at("2")!!.parts.map { it.mark })
    }

    @Test
    fun searchingReferencesDefinitionsAndEarlierWording() {
        val law = PolicyText.read("Article 1. Terms\n\"Member\" means a person who joined.\nArticle 2. Members\nA Member may vote, see article 1.\n" +
            "Article 12. Fees\nEach Member pays a yearly fee.")
        // A number, or the word and the number, finds that part first; words find every part holding them.
        assertEquals(listOf("Article 12"), PolicyText.search(law, "article 12").map { it.mark })
        assertEquals("Article 12", PolicyText.search(law, "12").first().mark)
        assertEquals(listOf("Article 12"), PolicyText.search(law, "yearly").map { it.mark })
        // "see article 1" opens article 1; a Dhivehi reference to a top part numbered so, too.
        assertEquals(listOf("Article 1"), PolicyText.references(law, "A Member may vote, see article 1.", "2").map { it.mark })
        val numbered = PolicyText.read("01. Name\n02. Logo\nThe logo is in 01 ވަނަ މާއްދާ.")
        assertEquals(listOf("01."), PolicyText.references(numbered, "The logo is in 01 ވަނަ މާއްދާ.", "2").map { it.mark })
        // Words the definitions explain, where another part uses them.
        val defs = PolicyText.definitions(law)
        assertEquals(setOf("Member"), defs.keys)
        assertEquals(setOf("Member"), PolicyText.wordsUsed(defs, law.at("3")!!).keys)
        assertEquals(emptySet<String>(), PolicyText.wordsUsed(defs, law.at("1")!!).keys)
        // Earlier wording: the latest version in which the part read otherwise.
        val v1 = "1. Name\n2. Office in Male"; val v2 = "1. Name\n2. Office in Addu"
        assertEquals(1 to "2. Office in Male", PolicyText.earlierWording(PolicyText.read(v2), v2, "2", listOf(1 to v1)))
        assertNull(PolicyText.earlierWording(PolicyText.read(v2), v2, "1", listOf(1 to v1)))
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
