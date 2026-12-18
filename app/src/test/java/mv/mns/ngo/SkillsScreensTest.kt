package mv.mns.ngo

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import mv.mns.ngo.data.Skill
import mv.mns.ngo.data.Skills
import mv.mns.ngo.ui.members.MySkillsSection
import mv.mns.ngo.ui.theme.NgoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "My skills" on My profile: each skill said with whether one teaches it, and opening its page. */
@RunWith(RobolectricTestRunner::class)
class SkillsScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mySkills_saysEachSkillInTheAppsWords_withWhetherOneTeachesIt_andOpensIt() {
        val opened = mutableListOf<String>()
        var adding = false
        compose.setContent { NgoTheme { Column { MySkillsSection(listOf(Skill("@swimming", teaches = true), Skill("Guitar")), true,
            onOpen = { opened += it }, onAdd = { adding = true }) } } }
        compose.onNodeWithText("My skills").assertExists()
        compose.onNode(hasText("Swimming, can teach") and hasClickAction()).performClick()
        compose.onNode(hasText("Guitar") and hasClickAction()).performClick()
        assertEquals(listOf("@swimming", "Guitar"), opened)
        compose.onNodeWithText("Add a skill").performClick()
        assertEquals(true, adding)
    }

    @Test
    fun mySkills_saysWhyToListThemWhenNone_andTheMostOnceFull() {
        compose.setContent { NgoTheme { Column {
            MySkillsSection(emptyList(), true, onOpen = {}, onAdd = {})
            MySkillsSection((1..Skills.MOST).map { Skill("S$it") }, true, onOpen = {}, onAdd = {})
        } } }
        compose.onNode(hasText("No skills listed", substring = true)).assertExists()
        compose.onNodeWithText("You can list up to ${Skills.MOST} skills.").assertExists()
    }
}
