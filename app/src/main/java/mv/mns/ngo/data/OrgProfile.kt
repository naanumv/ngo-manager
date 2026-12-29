package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * The organisation's profile (owner, 2026-12-20): what every member sees about their organisation, opened from Home.
 * Written by those who run the organisation; nothing in it is fixed for one organisation or country. The member
 * counts are kept here too ([counts]), by those who may list members, so every member sees them without seeing anyone's
 * record: only numbers, never names.
 */
data class OrgProfile(
    /** Other names it is known by, one per line, besides its name in each language ([names]). */
    val otherNames: String = "",
    val mission: String = "",
    val vision: String = "",
    /** When it was founded, as written ("2010", "15 March 2010"). */
    val founded: String = "",
    val registration: String = "",
    val address: String = "",
    /** Phone, email, website, one per line. */
    val contacts: String = "",
    val achievements: List<Achievement> = emptyList(),
    val counts: MemberCounts = MemberCounts(),
    /**
     * Its name in each of the app's languages ("en", "dv"), as the member form gives a person's name in each (owner,
     * 2026-12-21: "names smart per language"); the app shows the one in the language it is in.
     */
    val names: Map<String, String> = emptyMap(),
    /** A short name for the top of Home ("BVISM"); empty: the name in the app's language. */
    val shortName: String = ""
) {
    val isEmpty: Boolean get() = listOf(otherNames, mission, vision, founded, registration, address, contacts, shortName).all { it.isBlank() } &&
        achievements.isEmpty() && names.values.all { it.isBlank() }

    /**
     * The name given when the organisation was registered, already in its language's box when that box is empty
     * (owner, 2026-12-29: the profile asked again for a name already given): Thaana letters are Dhivehi, others English.
     */
    fun withRegisteredName(registered: String): OrgProfile {
        val name = registered.trim()
        if (name.isEmpty() || names.values.any { it.trim() == name }) return this
        val language = if (name.any { it in '\u0780'..'\u07BF' }) "dv" else "en"
        return if (names[language].isNullOrBlank()) copy(names = names + (language to name)) else this
    }

    /** Its name in [language], or null when not given. */
    fun nameIn(language: String): String? = names[language]?.trim()?.ifEmpty { null }

    /** What the top of Home says: the short name, or the name in [language], or [signInName]. */
    fun homeName(language: String, signInName: String): String = shortName.trim().ifEmpty { null } ?: nameIn(language) ?: signInName

    companion object {
        const val TEXT_LIMIT = 1000
        const val MOST_ACHIEVEMENTS = 100
        const val NAME_LIMIT = 150
        const val SHORT_NAME_LIMIT = 20
    }
}

/** Something the organisation achieved: a title, when ("2024", "June 2026"), and a line about it. */
data class Achievement(val id: String, val title: String, val date: String = "", val about: String = "") {
    companion object {
        fun newId(): String = "a" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * How many current members, and how many in each category ([byCategory], in the categories' order) when the member form
 * has categories; [on]: the day they were counted ("" never).
 */
data class MemberCounts(val total: Int = 0, val byCategory: List<Pair<String, Int>> = emptyList(), val on: String = "") {
    companion object {
        /** The counts of [register] now, by [form]'s categories. */
        fun of(register: List<Person>, form: MemberForm?, today: String): MemberCounts {
            val current = register.filter { it.current }
            val category = form?.categories?.takeIf { it.inList }
            val byCategory = category?.let { f ->
                (f.choices + f.choiceGroups.values.flatten()).distinct().map { c ->
                    c to current.count { p -> (p.listValues[f.id] as? String).equals(c, ignoreCase = true) }
                }
            }.orEmpty()
            return MemberCounts(current.size, byCategory, today)
        }
    }
}

class OrgProfileSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/profile")

    fun watch(orgId: String): Flow<Result<OrgProfile>> = doc(orgId).watch { d -> read(d.data.orEmpty()) }

    /** Saves the profile's words and achievements (those who run the organisation). */
    suspend fun save(orgId: String, p: OrgProfile, actor: Actor): ActionResult = try {
        doc(orgId).set(write(p) + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Keeps the member counts up to date (those who may list members), only when they changed. */
    suspend fun keepCounts(orgId: String, now: MemberCounts, kept: MemberCounts, actor: Actor) {
        if (now.total == kept.total && now.byCategory == kept.byCategory) return
        runCatching {
            doc(orgId).set(mapOf("counts" to countsStored(now), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()).await()
        }
    }

    companion object {
        fun write(p: OrgProfile): Map<String, Any> = mapOf(
            "otherNames" to p.otherNames.trim().take(300), "mission" to p.mission.trim().take(OrgProfile.TEXT_LIMIT),
            "vision" to p.vision.trim().take(OrgProfile.TEXT_LIMIT), "founded" to p.founded.trim().take(100),
            "registration" to p.registration.trim().take(200), "address" to p.address.trim().take(300),
            "contacts" to p.contacts.trim().take(500),
            // Every language written, an empty one too: the save merges, so a name taken out must be written empty.
            "names" to mv.mns.ngo.Languages.supported.associate { it.tag to (p.names[it.tag]?.trim()?.take(OrgProfile.NAME_LIMIT) ?: "") },
            "shortName" to p.shortName.trim().take(OrgProfile.SHORT_NAME_LIMIT),
            "achievements" to p.achievements.take(OrgProfile.MOST_ACHIEVEMENTS).map {
                mapOf("id" to it.id, "title" to it.title.trim().take(200), "date" to it.date.trim().take(100), "about" to it.about.trim().take(500))
            })

        fun countsStored(c: MemberCounts): Map<String, Any> = mapOf("total" to c.total, "on" to c.on,
            "byCategory" to c.byCategory.map { (name, n) -> mapOf("name" to name, "n" to n) })

        fun read(d: Map<String, Any?>): OrgProfile {
            fun text(key: String) = d[key] as? String ?: ""
            val counts = d["counts"] as? Map<*, *>
            return OrgProfile(text("otherNames"), text("mission"), text("vision"), text("founded"), text("registration"), text("address"),
                text("contacts"),
                (d["achievements"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { a ->
                    Achievement(a["id"] as? String ?: return@mapNotNull null, a["title"] as? String ?: "", a["date"] as? String ?: "", a["about"] as? String ?: "")
                },
                MemberCounts((counts?.get("total") as? Number)?.toInt() ?: 0,
                    (counts?.get("byCategory") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { c ->
                        (c["name"] as? String)?.let { it to ((c["n"] as? Number)?.toInt() ?: 0) }
                    }, counts?.get("on") as? String ?: ""))
                .let { p -> withNames(p, (d["names"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (k as? String)?.let { it to (v as? String ?: "") } }.toMap(),
                    text("shortName")) }
        }

        /**
         * [names] and [shortName] put in; a profile from before names were given per language (2026-12-21) had its
         * Dhivehi name among its other names, so a line in Thaana there is its Dhivehi name until one is given.
         */
        private fun withNames(p: OrgProfile, names: Map<String, String>, shortName: String): OrgProfile {
            if (names.isNotEmpty()) return p.copy(names = names.filterValues { it.isNotBlank() }, shortName = shortName)
            val lines = p.otherNames.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val thaana = lines.firstOrNull { line -> line.any { it in '\u0780'..'\u07BF' } } ?: return p.copy(shortName = shortName)
            return p.copy(names = mapOf("dv" to thaana), otherNames = (lines - thaana).joinToString("\n"), shortName = shortName)
        }
    }
}
