package mv.mns.ngo

import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.ui.access.AccessSections
import org.junit.Assert.assertEquals
import org.junit.Test

/** People with access in sections, each A to Z by name (owner, 2026-12-07). */
class AccessSectionsTest {
    private fun e(email: String, position: String? = null, permissions: List<String> = emptyList(), owner: Boolean = false, active: Boolean = true) =
        AccessEntry(email, active, owner, permissions, position = position, extras = permissions)

    @Test
    fun eachPersonIsInTheFirstSectionThatFitsThem_eachSectionAtoZByName() {
        val everyone = listOf(
            e("zara@x.mv"), e("teacher@x.mv"), e("student@x.mv"), e("owner@x.mv", owner = true),
            e("treasurer@x.mv", position = "pos_t"), e("ali@x.mv", permissions = listOf("audit.view")),
            e("gone@x.mv", active = false), e("teach-and-learn@x.mv"), e("aisha@x.mv"))
        val names = mapOf("zara@x.mv" to "Zara", "aisha@x.mv" to "Aisha", "teacher@x.mv" to "Mohamed")
        val sections = AccessSections.of(everyone, names, teachers = setOf("teacher@x.mv", "teach-and-learn@x.mv"),
            students = setOf("student@x.mv", "teach-and-learn@x.mv"))
            .map { (title, people) -> title to people.map { it.email } }
        assertEquals(listOf(
            R.string.access_group_owners to listOf("owner@x.mv"),
            R.string.access_group_positions to listOf("treasurer@x.mv"),
            R.string.access_group_permissions to listOf("ali@x.mv"),
            R.string.access_group_teachers to listOf("teacher@x.mv", "teach-and-learn@x.mv"),
            R.string.access_group_students to listOf("student@x.mv"),
            R.string.access_group_sign_in_only to listOf("aisha@x.mv", "zara@x.mv"),
            R.string.access_group_off to listOf("gone@x.mv")
        ), sections)
    }
}
