package mv.mns.ngo

import mv.mns.ngo.data.Attendance
import mv.mns.ngo.data.Condition
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.OfficeHolders
import mv.mns.ngo.data.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A group of all members may take only the members whose answers match (owner, 2026-12-20: BVISM's General Assembly
 * of General members, not Volunteer members; any organisation, any rule). With no rule, every member, as before.
 */
class GroupMembersRuleTest {
    private val category = FormField("cat", "Member category", FieldType.Choice, inList = true, choices = listOf("General member", "Volunteer member"))
    private val form = MemberForm(listOf(category))
    private val general = Person("m1", "Aishath Ali", listValues = mapOf("cat" to "General member"))
    private val volunteer = Person("m2", "Ahmed Naseem", listValues = mapOf("cat" to "Volunteer member"))
    private val noAnswer = Person("m3", "Mariyam Zahir")
    private val assembly = Group("ga", "General Assembly", allMembers = true,
        memberConditions = listOf(Condition("cat", values = listOf("General member"))))

    @Test
    fun withARule_onlyTheMembersItTakes() {
        assertTrue(assembly.takesMember(general, form))
        assertFalse(assembly.takesMember(volunteer, form))
        assertFalse(assembly.takesMember(noAnswer, form))
        // Until the form is known, a group with a rule takes nobody, never everyone.
        assertFalse(assembly.takesMember(general, null))
    }

    @Test
    fun withNoRule_everyMember_asBefore() {
        val everyone = assembly.copy(memberConditions = emptyList())
        listOf(general, volunteer, noAnswer).forEach { assertTrue(everyone.takesMember(it, form)); assertTrue(everyone.takesMember(it, null)) }
        // Not a group of all members: nobody by the register.
        assertFalse(Group("c", "Committee").takesMember(general, form))
    }

    @Test
    fun attendanceCountsOnlyThoseTheRuleTakes() {
        val stints = Attendance.stintsOf(assembly, OfficeHolders(), listOf(general.copy(joinedOn = "2020-01-01"), volunteer.copy(joinedOn = "2020-01-01")), form)
        assertEquals(listOf("Aishath Ali"), stints.map { it.name })
    }

    @Test
    fun theRuleIsKeptAndReadBack_onlyForAGroupOfAllMembers() {
        val stored = mv.mns.ngo.data.GroupsSource.write(assembly, emptyList())
        assertEquals(assembly.memberConditions, mv.mns.ngo.data.GroupsSource.read("ga", stored).memberConditions)
        assertEquals(emptyList<Any>(), mv.mns.ngo.data.GroupsSource.write(assembly.copy(allMembers = false), emptyList())["memberConditions"])
    }
}
