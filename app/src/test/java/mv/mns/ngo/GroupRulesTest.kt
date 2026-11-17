package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.GroupPosition
import mv.mns.ngo.data.GroupsSource
import mv.mns.ngo.data.NoticeAudience
import mv.mns.ngo.data.PoliciesSource
import mv.mns.ngo.data.Policy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A group's own rules and procedures (owner, 2026-11-17): who keeps them, and what is kept of who reads them. */
class GroupRulesTest {
    private val edu = Group("edu", "Education committee", positions = listOf(GroupPosition("gp_chair", "Chair"), GroupPosition("gp_sec", "Secretary")),
        chairs = listOf("gp_chair"), people = listOf(
            GroupPerson("e:c", "Chair", email = "chair@x.mv", position = "gp_chair"),
            GroupPerson("e:s", "Secretary", email = "sec@x.mv", position = "gp_sec"),
            GroupPerson("e:m", "Member", email = "member@x.mv")))
    private fun me(email: String) = AccessEntry(email, true, false, emptyList())

    @Test
    fun theChairsKeepThemUnlessThePositionsAreChosen() {
        assertTrue(edu.keepsRules(me("chair@x.mv")))
        assertFalse(edu.keepsRules(me("sec@x.mv")))
        val chosen = edu.copy(ruleKeepers = NoticeAudience.PLACES, ruleKeeperPlaces = listOf("gp_sec"))
        assertTrue(chosen.keepsRules(me("sec@x.mv")))
        assertFalse(chosen.keepsRules(me("chair@x.mv")))
        assertFalse(chosen.keepsRules(me("member@x.mv")))
        val back = GroupsSource.read("edu", GroupsSource.write(chosen, emptyList()))
        assertEquals(NoticeAudience.PLACES to listOf("gp_sec"), back.ruleKeepers to back.ruleKeeperPlaces)
        assertEquals(listOf("sec@x.mv"), GroupsSource.write(chosen, emptyList())["keeperEmails"])
    }

    @Test
    fun aGroupsRuleIsKeptWithWhoReadsIt_andAnOrganisationPolicyHasNone() {
        val r = Policy("r1", "Assessment", version = 2, text = "1. Tests 30%", from = "edu", audience = NoticeAudience.UP,
            targets = listOf("edu", "exec"), everyone = true, groupName = "Education committee")
        assertEquals(r, PoliciesSource.read("r1", PoliciesSource.write(r)))
        val policy = Policy("p1", "Finance policy", version = 1, text = "1. Two signatures")
        assertFalse("from" in PoliciesSource.write(policy))
        assertEquals(policy, PoliciesSource.read("p1", PoliciesSource.write(policy)))
    }
}
