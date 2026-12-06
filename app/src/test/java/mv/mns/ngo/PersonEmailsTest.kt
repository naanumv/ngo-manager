package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.ClassPerson
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.GroupPerson
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.PersonEmails
import mv.mns.ngo.data.Roles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Committees and classes follow each person's one record (owner, 2026-12-06: Ali Amjad, added before he had access). */
class PersonEmailsTest {
    private val form = MemberForm(listOf(FormField("mail", "Email", FieldType.Email), FormField("guardian", "Guardian", FieldType.Text)))

    @Test
    fun emailsComeFromMembersLinksAndPeoplesAnswers() {
        val emails = PersonEmails.of(
            links = mapOf("amjad@bvism.mv" to "m1"),
            answers = mapOf("p1" to mapOf("mail" to " Zara@Mail.com ", "guardian" to "not@an.email.question"), "p2" to mapOf("guardian" to "x")),
            form = form)
        assertEquals(mapOf("m1" to listOf("amjad@bvism.mv"), "p1" to listOf("zara@mail.com")), emails)
    }

    @Test
    fun aMemberAddedToACommitteeBeforeTheirEmailWasKnownGetsItAndItsPermissions() {
        val classes = Group("classes", "Classes committee", permissions = listOf("activities.report"),
            people = listOf(GroupPerson("m:amjad", "Ali Amjad", memberId = "amjad"), GroupPerson("e:sara@bvism.mv", "Sara", email = "sara@bvism.mv")))
        val amjad = AccessEntry("amjad@bvism.mv", true, false, emptyList(), extras = emptyList())
        assertFalse(classes.includes(amjad))
        val reached = PersonEmails.group(classes, mapOf("amjad" to listOf("amjad@bvism.mv")), setOf("amjad@bvism.mv"))!!
        assertEquals("m:amjad", reached.people.first().key)
        assertTrue(reached.includes(amjad))
        val updated = Roles.updates(listOf(amjad), emptyList(), emptyList(), listOf(classes), listOf(reached), "me@bvism.mv")
        assertTrue("activities.report" in updated.single().permissions)
        // Nothing more to follow: nothing saved again; a closed committee is left as it was.
        assertNull(PersonEmails.group(reached, mapOf("amjad" to listOf("amjad@bvism.mv")), emptySet()))
        assertNull(PersonEmails.group(classes.copy(closed = true), mapOf("amjad" to listOf("amjad@bvism.mv")), emptySet()))
    }

    @Test
    fun aStudentFromPeopleFollowsTheirRecordsEmailWhenItChanges() {
        val students = listOf(ClassPerson("p:z", "Zara", personId = "z", email = "old@mail.com"), ClassPerson("e:x@mail.com", "Chosen by email", email = "x@mail.com"))
        val now = PersonEmails.classPeople(students, mapOf("z" to listOf("new@mail.com")), emptySet())!!
        assertEquals("new@mail.com", now[0].email)
        assertEquals("x@mail.com", now[1].email)
        // Their record has no email (any more): the class keeps the one it has.
        assertNull(PersonEmails.classPeople(students, emptyMap(), emptySet()))
    }

    @Test
    fun oneWithAccessIsChosenFirstAndNobodyTakesAnothersEmail() {
        assertEquals("b@x.mv", PersonEmails.forPlace(null, listOf("a@x.mv", "b@x.mv"), setOf("b@x.mv"), emptySet()))
        assertEquals("a@x.mv", PersonEmails.forPlace(null, listOf("a@x.mv", "b@x.mv"), emptySet(), emptySet()))
        assertEquals("b@x.mv", PersonEmails.forPlace(null, listOf("a@x.mv", "b@x.mv"), setOf("a@x.mv"), setOf("a@x.mv")))
        assertEquals("a@x.mv", PersonEmails.forPlace("a@x.mv", listOf("a@x.mv", "b@x.mv"), setOf("b@x.mv"), emptySet()))
    }

    @Test
    fun peopleInPeopleAreLinkedByTheirEmail_membersAndSharedEmailsAreNot() {
        val links = PersonEmails.peopleLinks(
            answers = mapOf("s1" to mapOf("mail" to "Zara@Mail.com"), "m1" to mapOf("mail" to "amjad@bvism.mv"),
                "s2" to mapOf("mail" to "family@mail.com"), "s3" to mapOf("mail" to "family@mail.com")),
            form = form, names = mapOf("s1" to "Zara Ali"), memberIds = setOf("m1"))
        assertEquals(mapOf("zara@mail.com" to ("s1" to "Zara Ali")), links)
    }
}
