package mv.mns.ngo

import mv.mns.ngo.ui.people.Findable
import mv.mns.ngo.ui.people.PersonSearch
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonSearchTest {
    private val all = listOf(
        Findable("p1", "Mohamed Ali", "Volunteers"),
        Findable("p2", "Aminath Sofaa", "Guests", first = true),
        Findable("p3", "Ali Hassan", "Students"),
        Findable("p4", "aminath ali", "Guests", first = true))

    @Test
    fun everyWordTypedIsInTheName_casesAside() {
        assertEquals(true, PersonSearch.matches("Mohamed Ali", "ali moh"))
        assertEquals(false, PersonSearch.matches("Mohamed Ali", "ali hassan"))
        assertEquals(false, PersonSearch.matches("Mohamed Ali", "  "))
    }

    @Test
    fun theFirstGroupComesFirst_thenTheRest_eachAToZ() {
        assertEquals(listOf("p4", "p2", "p3", "p1"), PersonSearch.find(all, "").map { it.key })
        assertEquals(listOf("p4", "p3", "p1"), PersonSearch.find(all, "ALI").map { it.key })
    }

    @Test
    fun aNewNameLikeSomeonesIsAskedAbout() {
        assertEquals(listOf("p3"), PersonSearch.alike(all, "ali  HASSAN").map { it.key })
        assertEquals(emptyList<String>(), PersonSearch.alike(all, "Hawwa").map { it.key })
        assertEquals("Mohamed Ali, Volunteers", all[0].words)
    }
}
