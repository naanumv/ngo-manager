package mv.mns.ngo

import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.PastPerson
import mv.mns.ngo.ui.people.PersonGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonGroupsTest {
    @Test
    fun aPersonsCommitteesAreFoundByTheirRecord_nowAndBefore() {
        // Owner, 2026-12-06: one person, one record, everywhere: their committees show on their page.
        val exec = Group("exec", "Executive committee", people = listOf(GroupPerson("m:m1", "Ali", memberId = "m1")))
        val edu = Group("edu", "Education committee", people = listOf(GroupPerson("p:v1", "Hawwa", personId = "v1")),
            past = listOf(PastPerson("Ali", "m1", null, "Chair", "2024-01-01", "2025-12-31")))
        assertEquals(listOf(PersonGroup("exec", "Executive committee", "m:m1"), PersonGroup("edu", "Education committee", null, "2025-12-31")),
            PersonGroup.of(listOf(edu, exec), setOf("m1")))
        assertEquals(listOf(PersonGroup("edu", "Education committee", "p:v1")), PersonGroup.of(listOf(edu, exec), setOf("v1")))
    }
}
