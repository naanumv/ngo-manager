package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.classes.ClassRole
import mv.mns.ngo.ui.classes.roleIn
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What each person is in each class, for every mix of roles the reviewer asked about (2026-12-27): class manager only,
 * teacher only, student only, manager and teacher, teacher in one class and student in another, manager and student,
 * and different roles across classes. The class page and Home follow this role (the most first, never two).
 */
class ClassRolesTest {
    private val me = "aisha@example.org"
    private fun member(vararg permissions: String) = Membership("org", "BVISM", owner = false, status = Membership.Status.Open,
        permissions = permissions.toList(), features = mv.mns.ngo.data.Feature.entries.map { it.id })
    private fun entry(m: Membership) = AccessEntry(me, true, false, m.permissions)
    private val student = ClassPerson("m:1", "Aisha", "1", me)
    private val arabic = SchoolClass("c1", "Arabic class")
    private val quran = SchoolClass("c2", "Quran class")

    private fun role(c: SchoolClass, m: Membership) = roleIn(c, m, entry(m), emptyList())

    @Test
    fun managerOnly() = assertEquals(ClassRole.MANAGER, role(arabic, member(Permission.ManageClasses.id)))

    @Test
    fun keeperChosenForOneClassOnly() {
        val m = member()
        assertEquals(ClassRole.MANAGER, role(arabic.copy(keepers = listOf(me)), m))
        assertEquals(ClassRole.STUDENT, role(quran, m))
    }

    @Test
    fun teacherOnly() = assertEquals(ClassRole.TEACHER, role(arabic.copy(teachers = listOf(ClassPerson("t:1", "Aisha", email = me))), member()))

    @Test
    fun studentOnly() = assertEquals(ClassRole.STUDENT, role(arabic.copy(students = listOf(student)), member()))

    @Test
    fun managerAndTeacher_isOneRole_theManagers() =
        assertEquals(ClassRole.MANAGER, role(arabic.copy(keepers = listOf(me), teachers = listOf(ClassPerson("t:1", "Aisha", email = me))), member()))

    @Test
    fun teacherInOneClass_studentInAnother() {
        val m = member()
        assertEquals(ClassRole.TEACHER, role(arabic.copy(teachers = listOf(ClassPerson("t:1", "Aisha", email = me))), m))
        assertEquals(ClassRole.STUDENT, role(quran.copy(students = listOf(student)), m))
    }

    @Test
    fun managerAndStudent_managesAndHasTheirOwnRecordApart() {
        // Managing every class, and learning in one: the class page is the manager's, with "your own record" offered
        // (learnsHere), so marks are never given to oneself unnoticed.
        assertEquals(ClassRole.MANAGER, role(quran.copy(students = listOf(student)), member(Permission.ManageClasses.id)))
    }

    @Test
    fun differentRolesAcrossClasses() {
        val m = member(Permission.ViewClasses.id)
        assertEquals(ClassRole.TEACHER, role(arabic.copy(teachers = listOf(ClassPerson("t:1", "Aisha", email = me))), m))
        assertEquals(ClassRole.VIEWER, role(quran, m))
        assertEquals(ClassRole.MANAGER, role(quran.copy(keepers = listOf(me)), m))
    }
}
