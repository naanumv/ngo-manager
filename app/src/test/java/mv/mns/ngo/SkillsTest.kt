package mv.mns.ngo

import mv.mns.ngo.data.Skill
import mv.mns.ngo.data.Skills
import org.junit.Assert.assertEquals
import org.junit.Test

class SkillsTest {
    private val words = mapOf("@swimming" to "Swimming", "@music" to "Music")
    private val shown: (String) -> String = { words[it] ?: it }
    private val known = listOf("@swimming", "@music", "Guitar")

    @Test
    fun aTypedSkillIsWrittenTheWayItIsAlreadyKnown_soNeverSpeltTwoWays() {
        assertEquals("@swimming", Skills.added("  swimming ", known, shown))
        assertEquals("Guitar", Skills.added("guitar", known, shown))
        assertEquals("Wood carving", Skills.added("Wood   carving", known, shown))
    }

    @Test
    fun onlyANewSkillOfAFittingLengthIsOfferedToAdd() {
        assertEquals(false, Skills.canAdd("SWIMMING", known, shown))
        assertEquals(false, Skills.canAdd("a", known, shown))
        assertEquals(false, Skills.canAdd("x".repeat(Skills.LONGEST + 1), known, shown))
        assertEquals(false, Skills.canAdd("Cooking/Baking", known, shown))
        assertEquals(true, Skills.canAdd("Drums", known, shown))
    }

    @Test
    fun addingAKnownSkillChangesWhetherOneTeachesIt_andTheListStaysWithinTheMost() {
        val mine = listOf(Skill("@music"), Skill("Guitar", teaches = true))
        assertEquals(listOf(Skill("@music", teaches = true), Skill("Guitar", teaches = true)), Skills.with(mine, Skill("@music", teaches = true)))
        val full = (1..Skills.MOST).map { Skill("S$it") }
        assertEquals(Skills.MOST, Skills.with(full, Skill("One more")).size)
    }

    @Test
    fun theCommonSkillsAreAShortList() {
        assertEquals(true, Skills.COMMON.size in 10..30)
        assertEquals(true, Skills.COMMON.all { it.startsWith("@") })
    }
}
