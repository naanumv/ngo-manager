package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import java.util.UUID

/** A position inside a group (Chair, Secretary, Student representative), with what it can do in the app. */
data class GroupPosition(val id: String, val name: String, val permissions: List<String> = emptyList(),
                         /** Its name in other languages ([OtherNames]). */
                         val names: Map<String, String> = emptyMap()) {
    /** Its name in [language], else its main name. */
    fun nameIn(language: String): String = OtherNames.shown(name, names, language)

    companion object {
        fun newId(): String = "gp" + UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * Someone in a group: a member from the register ([memberId]), someone with app access, or
 * someone from outside known only by [name]. App permissions reach them only through an [email]
 * they sign in with.
 */
data class GroupPerson(
    val key: String,
    val name: String,
    val memberId: String? = null,
    val email: String? = null,
    /** Their position in the group ([GroupPosition.id]), if any. */
    val position: String? = null,
    /** When they joined the group, "2026-10-26" ("" for those added before this was kept). */
    val since: String = "",
    /** Someone from outside: the person they are in People (in "In our committees"), never only a name. */
    val personId: String? = null
) {
    companion object {
        fun keyFor(memberId: String?, email: String?, name: String): String =
            memberId?.let { "m:$it" } ?: email?.let { "e:$it" } ?: ("n:" + name.trim().lowercase())
    }
}

/** Someone who was in a group, kept after they left or a term ended: who, in which position, from when to when. */
data class PastPerson(val name: String, val memberId: String?, val email: String?, val position: String, val from: String, val to: String)

/**
 * An earlier term of a group (owner, 2026-12-06: "the system shouldn't make the first term kept in the app the first
 * term of the NGO; this is the 6th or 7th term"): its [name] or number, its days, and who served ([served], as
 * written: names, maybe with their places), kept from the records or when a new term began.
 */
data class GroupTerm(val id: String, val name: String, val from: String, val to: String, val served: List<String> = emptyList()) {
    companion object {
        fun newId(): String = "term" + UUID.randomUUID().toString().replace("-", "").take(8)

        /** Newest first. */
        val ORDER: Comparator<GroupTerm> = compareByDescending<GroupTerm> { it.from }.thenByDescending { it.to }
    }
}

/**
 * A group the organisation makes for itself: a committee, a sub-committee, a team; nothing about
 * groups is named in the code. Groups form a ladder: each may be set up by another ([parent]),
 * like rules made under higher rules, and can never reach more in the app than the group above it
 * ([reach]). A group's work is its own: people outside see it only as [monitors], or when it is
 * shared with the group above ([shareWithParent]). A temporary group ends; a group is closed, not
 * deleted, so its record stays for the annual report.
 */
data class Group(
    val id: String,
    val name: String,
    val purpose: String = "",
    val parent: String? = null,
    /** Every group above this one, nearest first (kept so the database rules can check rank). */
    val ancestors: List<String> = emptyList(),
    val temporary: Boolean = false,
    /** A temporary group's planned end, "2026-12-31", or "". */
    val endsOn: String = "",
    val closed: Boolean = false,
    /** What everyone in the group with app access can do; often nothing (a committee is people). */
    val permissions: List<String> = emptyList(),
    val positions: List<GroupPosition> = emptyList(),
    val people: List<GroupPerson> = emptyList(),
    /** Emails of people who may see the group's work without being in it (a president monitoring). */
    val monitors: List<String> = emptyList(),
    /**
     * Organisation positions whose holders see this group's work, whoever holds them (owner, 2026-11-12: "adding
     * the positions as monitors"): when the holder changes, so does who sees it.
     */
    val monitorPositions: List<String> = emptyList(),
    val shareWithParent: Boolean = false,
    /**
     * Shared not only with the group just above but with every group above it (owner, 2026-12-06: the awareness team
     * under the event committee under the executive committee); the database rules look up to four groups above.
     */
    val shareWithAbove: Boolean = false,
    /**
     * Its terms follow the group above's (owner, 2026-12-06: when the board's term ends, the new board chooses the
     * committees' people at a meeting some days later, and until then the committees do nothing). From the day the
     * group above begins a new term, this group is between terms ([betweenTermsSince]) until its own new term begins.
     */
    val followsParentTerms: Boolean = false,
    /**
     * Organisation positions ([Position.id]) whose holders are in this group by holding them (a
     * governing body whose seats are its membership). Optional: most groups choose their people
     * one by one. A position may give seats in several groups (owner, 2026-12-21).
     */
    val orgPositions: List<String> = emptyList(),
    /**
     * Holders of a position the group uses who are not in the group by it, as "position|email" (owner, 2026-12-22: a
     * position held by several, such as Board members, where only some serve on this committee).
     */
    val positionsLeftOut: List<String> = emptyList(),
    /** When the current term began, "2026-01-01", or "". Said as it really was; saying it moves nobody. */
    val termStartedOn: String = "",
    /** The current term's name or number ("7th term", "2025 to 2028"), or "". */
    val termName: String = "",
    /** Its earlier terms, newest first (see [GroupTerm]). */
    val terms: List<GroupTerm> = emptyList(),
    /** Who was in it before, newest first. */
    val past: List<PastPerson> = emptyList(),
    /**
     * Everyone in the organisation is in it (a General Assembly of all members): its meetings take
     * attendance from the whole members register, and everyone who uses the app sees them.
     */
    val allMembers: Boolean = false,
    /**
     * In a group of all members, only the members whose answers meet these (owner, 2026-12-20: a General Assembly of
     * General members, not Volunteer members; any organisation, any rule: a category, an island, an age). Empty: every
     * member, as before. Worked out from the answers each time, so the group keeps itself right as members join,
     * leave or change category; only questions shown in the members list are used, which everyone who lists members sees.
     */
    val memberConditions: List<Condition> = emptyList(),
    /** How many must be present for its meetings' decisions to count. */
    val quorum: Quorum = Quorum(),
    /**
     * Who its official meetings are usually shared with once held ([Meeting.ONLY_GROUP] or
     * [Meeting.EVERYONE]); each meeting starts with it and may choose otherwise.
     */
    val meetingsAudience: String = Meeting.ONLY_GROUP,
    /**
     * The places (a group position's id, or one of its organisation positions' ids) whose holders
     * chair its meetings, and those who take the minutes. Both record its meetings.
     */
    val chairs: List<String> = emptyList(),
    val minuteTakers: List<String> = emptyList(),
    /**
     * The places whose holders plan and announce its meetings (an organising secretary, a
     * committee's leader). None chosen: those who record its meetings plan them too.
     */
    val planners: List<String> = emptyList(),
    /**
     * Whether a meeting notice needs a chair's approval before the group sees it. A chair may
     * also ask the planners for a meeting; announced as asked, it needs no approval again.
     */
    val noticeApproval: Boolean = false,
    /** During a live meeting, attendance is marked by the chair and (when true) the minute takers too. */
    val minuteTakersMarkAttendance: Boolean = false,
    /** Whether its votes offer Abstain (owner, 2026-10-27: on unless the group turns it off). */
    val offerAbstain: Boolean = true,
    /** The kinds of its meetings ([Meeting.KINDS]) chosen in its settings; empty: as [meetingKindsNow] gives by its place. */
    val meetingKinds: List<String> = emptyList(),
    /** Whether Import meetings shows on its meetings (owner, 2026-12-27: as with members, finance and activities, on
     *  only while past records are being brought in, then turned off). */
    val meetingsImportOn: Boolean = false,
    /** Its own chat for its people (owner, 2026-12-28), turned on in its settings. */
    val chatOn: Boolean = false,
    /**
     * Who in it may start a private chat with its people (owner, 2026-12-28): nobody through it ([MESSAGES_OFF]: only
     * as the organisation allows), [MESSAGES_EVERYONE] in it, or only the places in [messagers] ([MESSAGES_PLACES]).
     */
    val messaging: String = MESSAGES_OFF,
    val messagers: List<String> = emptyList(),
    /** How its meetings are approved: by [MOST] of its people, by [NO_APPROVAL], or by the holder of a place. */
    val approval: String = MOST,
    /** Whether who approves is kept flat for the database rules (groups saved before 2026-12-18 are not, until saved once). */
    val approversFlat: Boolean = true,
    /** How its minutes are written; null: the default. */
    val minutesTemplate: MinutesTemplate? = null,
    /**
     * Who posts its notices ([NoticeAudience.CHAIRS], [NoticeAudience.EVERYONE_IN] or [NoticeAudience.PLACES], then
     * [noticePosterPlaces]), and who its notices reach unless the one posting chooses otherwise ([NoticeAudience]).
     */
    val noticePosters: String = NoticeAudience.CHAIRS,
    val noticePosterPlaces: List<String> = emptyList(),
    val noticesSeenBy: String = NoticeAudience.GROUP,
    /**
     * Posts kept elsewhere may be brought in from a file as its quiet posts, each with its own date and writer (owner,
     * 2026-12-05: the old system's notices, sorted into each committee); off unless the group's set-up allows it.
     */
    val importsPosts: Boolean = false,
    /**
     * Everyone in the group changes its notices, not only whoever posted one and its chairs (owner, 2026-12-13: a
     * committee works on a proposal together); taking one down stays with them. Each notice says who changed it last.
     */
    val noticesChangedByAll: Boolean = false,
    /** The kinds of notice it posts ([NoticeKinds]); empty: every kind. */
    val noticeKinds: List<String> = emptyList(),
    /** Who keeps its rules and procedures: its chairs ([NoticeAudience.CHAIRS]) or the places chosen ([NoticeAudience.PLACES]). */
    val ruleKeepers: String = NoticeAudience.CHAIRS,
    val ruleKeeperPlaces: List<String> = emptyList(),
    /**
     * Who gives tasks to the people in it (owner, 2026-12-18, as teams do at work: anyone may ask a colleague): everyone
     * in it ([NoticeAudience.EVERYONE_IN], the default), its chairs, or the places chosen. A group of all members starts
     * with its chairs.
     */
    val taskGivers: String = if (allMembers) NoticeAudience.CHAIRS else NoticeAudience.EVERYONE_IN,
    val taskGiverPlaces: List<String> = emptyList(),
    /** Its name in other languages ([OtherNames]). */
    val names: Map<String, String> = emptyMap()
) {
    /** Its name in [language] ([OtherNames]), else its main name. */
    fun nameIn(language: String): String = OtherNames.shown(name, names, language)

    /** Its name as shown on screen: in the app's language when given. Never saved (the main name is [name]). */
    val shownName: String get() = nameIn(mv.mns.ngo.Languages.current())

    /**
     * The kinds its meetings may be (reviewer, 2026-12-21): as chosen, or by its place: the general assembly ordinary,
     * special and annual general; a main committee ordinary and special; a group under another just "Meeting", so no
     * question is asked.
     */
    val meetingKindsNow: List<String> get() = meetingKinds.ifEmpty {
        when {
            allMembers -> listOf(Meeting.ORDINARY, Meeting.SPECIAL, Meeting.ANNUAL)
            parent == null -> listOf(Meeting.ORDINARY, Meeting.SPECIAL)
            else -> listOf(Meeting.ORDINARY)
        }
    }

    /** The places whose holders give its tasks when not everyone in it does. */
    val taskGiverPlacesNow: List<String> get() = if (taskGivers == NoticeAudience.PLACES) taskGiverPlaces else chairs

    /** Whether [me] holds one of [places] here: by a group position, or by an organisation position the group uses. */
    fun holds(places: List<String>, me: AccessEntry): Boolean = !closed && (me.email in placeEmails(places) ||
        (byOrgPosition(me) && Places.fills(places, me.position!!, me.email)))

    /** In the group by an organisation position it uses, and not left out of it. */
    fun byOrgPosition(me: AccessEntry): Boolean = me.position != null && me.position in orgPositions && "${me.position}|${me.email}" !in positionsLeftOut

    /** The places whose holders keep its rules: the chosen ones, or its chairs. */
    val ruleKeeperPlacesNow: List<String> get() = if (ruleKeepers == NoticeAudience.PLACES) ruleKeeperPlaces else chairs

    /** Whether [me] keeps this group's rules and procedures (the database rules check the same). */
    fun keepsRules(me: AccessEntry): Boolean = holds(ruleKeeperPlacesNow, me)

    /** Whether [me] may post this group's notices (the database rules check the same). */
    fun postsNotices(me: AccessEntry): Boolean = !closed &&
        if (noticePosters == NoticeAudience.EVERYONE_IN) includes(me) else holds(NoticeAudience.posterPlaces(this), me)


    /** This group with [place] (a position gone from it, and any one holder of it) no longer chairing, taking minutes or approving. */
    fun withoutPlace(place: String): Group {
        fun kept(places: List<String>) = places.filter { Places.positionOf(it) != place }
        return copy(chairs = kept(chairs), minuteTakers = kept(minuteTakers), planners = kept(planners),
            approval = if (approval == place) MOST else approval, taskGiverPlaces = kept(taskGiverPlaces))
    }

    /** The place whose holder approves the minutes, when a place does (not most of the group, nor no approval). */
    val approverPlaces: List<String> get() = if (approval.startsWith("@")) emptyList() else listOf(approval)

    /** Who approves its minutes, kept flat for the database rules as its chairs are (auditor, round 4). */
    fun approverFields(): Map<String, Any?> = mapOf(
        "approverEmails" to placeEmails(approverPlaces), "approverPositions" to positionsIn(approverPlaces),
        "approverHolders" to orgHolders(approverPlaces))

    /** The organisation positions among [places], kept flat for the rules; anyone in the group: all of them. */
    fun positionsIn(places: List<String>): List<String> =
        if (Places.EVERYONE in places) orgPositions else places.filter { it in orgPositions }.distinct()

    /** Emails of those in the group holding one of [places] by a group position added by hand. */
    fun placeEmails(places: List<String>): List<String> =
        people.filter { Places.fills(places, it.position, it.email) }.mapNotNull { it.email }.distinct()

    /** Of [places], the single holders of its organisation positions ("position|email"). */
    fun orgHolders(places: List<String>): List<String> =
        places.filter { Places.emailOf(it) != null && Places.positionOf(it) in orgPositions }.distinct()
    /** The emails of people added to the group who use the app (holders of its organisation positions are found by position). */
    val emails: List<String> get() = people.mapNotNull { it.email }.distinct()

    /**
     * Whether this group of all members takes [person] by its [memberConditions] (their answers in the members list;
     * [form] the member form). While the form is not known yet, a group with conditions takes nobody, never everyone.
     */
    fun takesMember(person: Person, form: MemberForm?, today: String = Conditions.today()): Boolean = allMembers && (memberConditions.isEmpty() ||
        (form != null && memberConditions.all { c -> form.field(c.field)?.let { Conditions.matches(it, c, person.listValues[it.id], today) } ?: true }))

    /** Everything this group can give in the app: to everyone in it, through its positions, and its organisation positions' own. */
    fun reach(orgPositionsAll: List<Position>): List<String> = Permission.withIncluded(permissions + positions.flatMap { it.permissions } +
        orgPositionsAll.filter { it.id in orgPositions }.flatMap { it.permissions })

    /** Those of [holders] in the group by holding one of its organisation positions (and not also added by hand). */
    fun byPosition(holders: List<OfficeHolder>): List<OfficeHolder> =
        holders.filter { it.positionId in orgPositions && it.email !in emails && "${it.positionId}|${it.email}" !in positionsLeftOut }

    /** Whether [entry] is in the group: added to it, or holding one of its organisation positions. */
    fun includes(entry: AccessEntry): Boolean =
        !closed && (allMembers || entry.email in emails || byOrgPosition(entry))

    /**
     * What [entry] can do in the app because of this group: what the group gives everyone in it and
     * what their place in it gives; nothing once it is closed. (An organisation position's own
     * permissions come with the position itself.)
     */
    fun permissionsOf(entry: AccessEntry): List<String> {
        if (!includes(entry)) return emptyList()
        val person = people.firstOrNull { it.email == entry.email }
        return permissions + positions.firstOrNull { it.id == person?.position }?.permissions.orEmpty()
    }

    /**
     * Whether [me] sees this group's work (meetings, decisions, notices, rules): its people, its monitors (by name or
     * by the position they hold), the group above when this group shares its work with it, and those who run the
     * organisation, as if they watched every group (owner, 2026-12-02). Mirrors the database rules.
     */
    fun seesWork(me: AccessEntry, all: List<Group>): Boolean =
        me.owner || Permission.ManageOrganisation.id in me.permissions ||
        includes(me) || me.email in monitors || (me.position != null && me.position in monitorPositions) ||
            (shareWithParent && all.firstOrNull { it.id == parent }?.includes(me) == true) ||
            (shareWithParent && shareWithAbove && ancestors.take(MOST_ABOVE).any { a -> all.firstOrNull { it.id == a }?.includes(me) == true })

    /** [person] taken out of the group today ([today] "2026-10-26"), kept among the past people. */
    fun without(person: GroupPerson, today: String): Group = copy(
        people = people.filter { it.key != person.key },
        past = listOf(pastOf(person, today)) + past
    )

    /**
     * A new term [name] beginning on [from] (the election or general meeting day, not only today): the term before is
     * kept among the earlier terms, ending the day before, with who served in it; everyone now in it becomes past;
     * [keep] carries them into the new term. Its work (notices, notes, meetings) stays as it was, for the new term too.
     */
    /**
     * The day the group above began a term this group has not begun its own after, when its terms follow the group
     * above's: between terms since then, waiting for its new people; null otherwise. Worked out, never kept twice.
     */
    fun betweenTermsSince(all: List<Group>): String? {
        if (!followsParentTerms || closed) return null
        val above = parent?.let { p -> all.firstOrNull { it.id == p } } ?: return null
        return above.termStartedOn.takeIf { it.isNotEmpty() && it > termStartedOn }
    }

    /**
     * A new term from [from], named [name]: everyone now is kept as having served until the day before, and only those
     * whose keys are in [goOn] stay for the new term (owner, 2026-12-06: chosen one by one), with their positions.
     */
    fun newTerm(from: String, name: String, goOn: Set<String>): Group {
        val ended = ClassCalendar.plusDays(from, -1)
        val before = if (termStartedOn.isEmpty() && termName.isEmpty()) null
            else GroupTerm(GroupTerm.newId(), termName, termStartedOn, ended, people.map { p ->
                listOfNotNull(p.name, positions.firstOrNull { it.id == p.position }?.name).joinToString(", ") })
        return copy(
            termStartedOn = from,
            termName = name.trim(),
            terms = (listOfNotNull(before) + terms).sortedWith(GroupTerm.ORDER),
            past = people.map { pastOf(it, ended) } + past,
            people = people.filter { it.key in goOn }.map { it.copy(since = from) }
        )
    }

    private fun pastOf(person: GroupPerson, today: String) = PastPerson(person.name, person.memberId, person.email,
        positions.firstOrNull { it.id == person.position }?.name.orEmpty(), person.since.ifEmpty { termStartedOn }, today)

    companion object {
        fun newId(): String = "grp" + UUID.randomUUID().toString().replace("-", "").take(10)
        /** How many groups above a group's work reaches when shared with all of them (as the database rules look). */
        const val MOST_ABOVE = 4
        const val MOST = "@most"
        const val NO_APPROVAL = "@none"
        const val MESSAGES_OFF = "off"
        const val MESSAGES_EVERYONE = "everyone"
        const val MESSAGES_PLACES = "places"

        /** The groups above the group set up by [parent], nearest first. */
        fun ancestorsOf(parent: String?, all: List<Group>): List<String> {
            val chain = mutableListOf<String>()
            var at = parent
            while (at != null && at !in chain) {
                chain += at
                at = all.firstOrNull { it.id == at }?.parent
            }
            return chain
        }

        /** The groups in ladder order, each after the group that set it up, with its depth; closed ones last. */
        fun inLadderOrder(all: List<Group>): List<Pair<Group, Int>> {
            val ids = all.map { it.id }.toSet()
            val out = mutableListOf<Pair<Group, Int>>()
            fun add(group: Group, depth: Int) {
                if (out.any { it.first.id == group.id }) return
                out += group to depth
                all.filter { it.parent == group.id }.sortedBy { it.name.lowercase() }.forEach { add(it, depth + 1) }
            }
            all.filter { it.parent == null || it.parent !in ids }.sortedBy { it.name.lowercase() }.forEach { add(it, 0) }
            all.filter { g -> out.none { it.first.id == g.id } }.forEach { add(it, 0) }
            return out.filter { !it.first.closed } + out.filter { it.first.closed }
        }

        /** [group] and every group below it: none of them can be the group that sets [group] up. */
        fun withBelow(group: String, all: List<Group>): Set<String> =
            setOf(group) + all.filter { group in ancestorsOf(it.parent, all) }.map { it.id }
    }
}

/**
 * Working out everyone's permissions after positions or groups change. What a person can do is
 * saved on their access entry (the database rules read only that), so each such change rewrites
 * the entries it reaches. Kept apart from the database so it can be tested.
 */
object Roles {
    /**
     * The entries to save: everyone reached by a position or group whose permissions differ
     * between before and after. Their personal extras stay. When a position is removed, what it
     * gave becomes personal, so nobody silently loses access; leaving or closing a group takes
     * away what the group gave (the screen says so first). Owners can do everything and are not
     * changed. Nobody changes their own access ([actorEmail] is left as they are; the rules agree).
     */
    fun updates(
        everyone: List<AccessEntry>,
        positionsBefore: List<Position>,
        positionsAfter: List<Position>,
        groupsBefore: List<Group>,
        groupsAfter: List<Group>,
        actorEmail: String
    ): List<AccessEntry> {
        val positionIds = positionsAfter.map { it.id }.toSet()
        val inGroups = (groupsBefore + groupsAfter).flatMap { it.emails }.toSet()
        return everyone.mapNotNull { entry ->
            if (entry.owner || entry.email == actorEmail) return@mapNotNull null
            // Only people with a position or in a group are reached (this also keeps a save small).
            if (entry.position == null && entry.email !in inGroups) return@mapNotNull null
            var extras = entry.personal(positionsBefore, groupsBefore)
            val positionGone = entry.position != null && entry.position !in positionIds
            if (positionGone) extras = extras + positionsBefore.firstOrNull { it.id == entry.position }?.permissions.orEmpty()
            val now = entry.copy(position = entry.position.takeIf { !positionGone }).withRoles(positionsAfter, groupsAfter, extras.distinct())
            val same = now.permissions.toSet() == entry.permissions.toSet() && now.position == entry.position && entry.extras != null
            if (same) null else now
        }
    }
}

/** The organisation's groups (organizations/{org}/groups/{group}); see the database rules for who may change them. */
class GroupsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    /** The open groups [me] is in (added, by their organisation position, or all members), live, by name (for Home). */
    fun watchMine(orgId: String, me: AccessEntry): Flow<Result<List<Group>>> =
        db.collection("organizations/$orgId/groups").watch { snapshot ->
            snapshot.documents.map { read(it.id, it.data.orEmpty()) }.filter { it.includes(me) }.sortedBy { it.name.lowercase() }
        }

    /** Every group, live, closed ones included. */
    fun watchList(orgId: String): Flow<Result<List<Group>>> = db.collection("organizations/$orgId/groups").watch { snapshot ->
        snapshot.documents.map { read(it.id, it.data.orEmpty()) }.sortedBy { it.name.lowercase() }
    }

    /**
     * Saves [group] (new or changed, closing included) and everyone's permissions it changes, all
     * at once, with a history entry. Changing what people can do in the app needs [canChangeAccess]
     * (Manage access); without it the group is not saved and the reason is said.
     */
    suspend fun save(
        orgId: String,
        group0: Group,
        before: List<Group>,
        everyone: List<AccessEntry>,
        positions: List<Position>,
        actor: Actor,
        canChangeAccess: Boolean,
        /** The group as its page was opened (null: a new one); the save checks it is still stored so. */
        opened: Group? = before.firstOrNull { it.id == group0.id }
    ): ActionResult = try {
        // Someone from outside added by name becomes a person in People, in "In our committees" (owner, 2026-12-03:
        // never a bare name); their key in the group stays.
        val named = group0.people.filter { it.memberId == null && it.email == null && it.personId == null }
        val ids = named.associate { it.key to db.collection("organizations/$orgId/people").document().id }
        val group = group0.copy(people = group0.people.map { p -> ids[p.key]?.let { p.copy(personId = it) } ?: p })
        val existing = before.firstOrNull { it.id == group.id }
        val after = before.filter { it.id != group.id } + group
        val updates = Roles.updates(everyone, positions, positions, before, after, actor.email)
        if (updates.isNotEmpty() && !canChangeAccess) {
            ActionResult.Problem(R.string.error_group_needs_access)
        } else {
            // Offline, a write would be queued silently and finish later; ask the server first.
            db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
            val groupDoc = db.document("organizations/$orgId/groups/${group.id}")
            val history = db.collection("organizations/$orgId/auditLog").document()
            val accounts = updates.map { db.document("organizations/$orgId/accounts/${it.email}") }
            val action = when {
                existing == null -> "group.added"
                group.closed && !existing.closed -> "group.closed"
                else -> "group.saved"
            }
            // Checked inside the save (reviewer, 2026-12-21: "committee and team conflict protection"), as positions
            // are: the group as stored must still be the one this change was made from (none, for a new one), and each
            // person whose permissions it changes as they were; otherwise nothing is saved and nobody's change is lost.
            db.runTransaction { tx ->
                val stored = tx.get(groupDoc).let { d -> if (d.exists()) read(d.id, d.data.orEmpty()) else null }
                val versions = accounts.zip(updates).map { (account, person) ->
                    tx.get(account).getString("auditId") to everyone.firstOrNull { it.email == person.email }?.version
                }
                if (Conflicts.group(stored, opened, versions)) throw AccessConflict()
                tx.set(groupDoc, write(group.copy(ancestors = Group.ancestorsOf(group.parent, after)), positions) + mapOf(
                    "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                accounts.zip(updates).forEach { (account, person) -> tx.update(account, roleFields(person, actor, history.id)) }
                named.forEach { p -> tx.set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.OUTSIDE}/people/${ids.getValue(p.key)}"), outsider(p.name, actor)) }
                tx.set(history, historyEntry(actor, "member", action, group.name, updates.map { it.email }) +
                    ("records" to updates.map { "accounts/${it.email}" }))
            }.await()
            ActionResult.Done
        }
    } catch (error: Exception) {
        if (error.causedBy<AccessConflict>()) ActionResult.Problem(R.string.group_conflict)
        else ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Every group's people given the emails their records have now ([PersonEmails.group]), each group saved with what
     * it now gives them in the app. [canChangeAccess]: without it a group whose people's permissions change is left.
     */
    suspend fun keepReached(orgId: String, groups: List<Group>, emailsOf: Map<String, List<String>>, everyone: List<AccessEntry>,
                            positions: List<Position>, actor: Actor, canChangeAccess: Boolean) {
        val withAccess = everyone.filter { it.active }.map { it.email }.toSet()
        var now = groups
        for (g in groups) {
            val reached = PersonEmails.group(g, emailsOf, withAccess) ?: continue
            if (save(orgId, reached, now, everyone, positions, actor, canChangeAccess) == ActionResult.Done) {
                now = now.map { if (it.id == g.id) reached else it }
            }
        }
    }

    private fun outsider(name: String, actor: Actor) = mapOf("name" to name.trim(), "status" to "current", "member" to false,
        "since" to Conditions.today(), "until" to "", "values" to emptyMap<String, Any>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    /**
     * People from outside added by name before (owner, 2026-12-03), made people in "In our committees" once, by one who
     * manages the organisation: each group says who they are now; their key in the group stays.
     */
    suspend fun keepOutsideNames(orgId: String, groups: List<Group>, actor: Actor) {
        for (g in groups) {
            val named = g.people.filter { it.memberId == null && it.email == null && it.personId == null }
            if (named.isEmpty()) continue
            val ids = named.associate { it.key to db.collection("organizations/$orgId/people").document().id }
            runCatching {
                db.batch().apply {
                    named.forEach { p -> set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.OUTSIDE}/people/${ids.getValue(p.key)}"), outsider(p.name, actor)) }
                    update(db.document("organizations/$orgId/groups/${g.id}"), mapOf("people" to g.people.map { p ->
                        val q = ids[p.key]?.let { p.copy(personId = it) } ?: p
                        mapOf("key" to q.key, "name" to q.name, "memberId" to q.memberId, "email" to q.email, "position" to q.position, "since" to q.since,
                            "personId" to q.personId)
                    }, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()))
                }.commit().await()
            }
        }
    }

    /**
     * Groups saved before 2026-12-18 whose minutes a place approves get who approves kept flat, once, by those who run the
     * organisation: until then the database rules cannot tell the place's holder (auditor, round 4).
     */
    suspend fun keepApproversFlat(orgId: String, groups: List<Group>, actor: Actor) {
        groups.filter { !it.approversFlat && it.approverPlaces.isNotEmpty() }.forEach { g ->
            runCatching {
                db.document("organizations/$orgId/groups/${g.id}")
                    .update(g.approverFields() + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
        }
    }

    internal companion object {
        fun write(g: Group, orgPositions: List<Position>): Map<String, Any?> = mapOf(
            "name" to g.name, "names" to OtherNames.write(g.names), "purpose" to g.purpose, "parent" to g.parent, "ancestors" to g.ancestors,
            "temporary" to g.temporary, "endsOn" to g.endsOn, "closed" to g.closed,
            "permissions" to g.permissions,
            "positions" to g.positions.map { mapOf("id" to it.id, "name" to it.name, "permissions" to it.permissions, "names" to OtherNames.write(it.names)) },
            "people" to g.people.map {
                mapOf("key" to it.key, "name" to it.name, "memberId" to it.memberId, "email" to it.email, "position" to it.position, "since" to it.since,
                    "personId" to it.personId)
            },
            "orgPositions" to g.orgPositions, "positionsLeftOut" to g.positionsLeftOut, "termStartedOn" to g.termStartedOn, "termName" to g.termName,
            "terms" to g.terms.map { mapOf("id" to it.id, "name" to it.name, "from" to it.from, "to" to it.to, "served" to it.served) },
            "allMembers" to g.allMembers, "quorum" to g.quorum.value, "quorumPercent" to g.quorum.percent,
            "memberConditions" to if (g.allMembers) g.memberConditions.map { c ->
                mapOf("field" to c.field, "values" to c.values, "text" to c.text, "from" to c.from, "to" to c.to,
                    "age" to c.age, "presence" to c.presence, "notContains" to c.notContains)
            } else emptyList<Map<String, Any>>(),
            "meetingsAudience" to g.meetingsAudience,
            "chairs" to g.chairs, "minuteTakers" to g.minuteTakers, "planners" to g.planners, "noticeApproval" to g.noticeApproval,
            "minuteTakersMarkAttendance" to g.minuteTakersMarkAttendance, "offerAbstain" to g.offerAbstain, "meetingKinds" to g.meetingKinds, "meetingsImportOn" to g.meetingsImportOn,
            "chatOn" to g.chatOn, "messaging" to g.messaging, "messagers" to g.messagers,
            // Kept flat for the database rules: who may write to its people when only some places may.
            "messagerEmails" to g.placeEmails(g.messagers), "messagerPositions" to g.positionsIn(g.messagers),
            "approval" to g.approval,
            "noticePosters" to g.noticePosters, "noticePosterPlaces" to g.noticePosterPlaces, "noticesSeenBy" to g.noticesSeenBy, "importsPosts" to g.importsPosts,
            "noticesChangedByAll" to g.noticesChangedByAll, "noticeKinds" to g.noticeKinds,
            // Kept flat for the database rules: who posts its notices (as for chairs below), and its chairs, who
            // change or take down any of them.
            "postersAll" to (g.noticePosters == NoticeAudience.EVERYONE_IN),
            "posterEmails" to g.placeEmails(NoticeAudience.posterPlaces(g)),
            "posterPositions" to g.positionsIn(NoticeAudience.posterPlaces(g)),
            "posterHolders" to g.orgHolders(NoticeAudience.posterPlaces(g)),
            "ruleKeepers" to g.ruleKeepers, "ruleKeeperPlaces" to g.ruleKeeperPlaces,
            // Kept flat for the database rules: who gives its tasks.
            "taskGivers" to g.taskGivers, "taskGiverPlaces" to g.taskGiverPlaces,
            "taskGiversAll" to (g.taskGivers == NoticeAudience.EVERYONE_IN),
            "taskGiverEmails" to g.placeEmails(g.taskGiverPlacesNow),
            "taskGiverPositions" to g.positionsIn(g.taskGiverPlacesNow),
            "taskGiverHolders" to g.orgHolders(g.taskGiverPlacesNow),
            // Kept flat for the database rules: who keeps its rules and procedures.
            "keeperEmails" to g.placeEmails(g.ruleKeeperPlacesNow),
            "keeperPositions" to g.positionsIn(g.ruleKeeperPlacesNow),
            "keeperHolders" to g.orgHolders(g.ruleKeeperPlacesNow),
            "minutesTemplate" to g.minutesTemplate?.let { t -> mapOf(
                "parts" to t.parts.map { mapOf("part" to it.part, "on" to it.on, "heading" to it.heading) },
                "title" to t.title, "byVote" to t.byVote, "byAll" to t.byAll, "byMost" to t.byMost,
                "passed" to t.passed, "notPassed" to t.notPassed, "kept" to t.kept, "byChoice" to t.byChoice, "tie" to t.tie, "dateStyle" to t.dateStyle) },
            // Kept flat for the database rules: who records its meetings, by email (group
            // positions) and by organisation position.
            // A whole organisation position goes in ...Positions; one holder of it in ...Holders as
            // "position|email", which the rules match against the account's position and email,
            // so it counts only while that person still holds the position.
            "recorders" to g.placeEmails(g.chairs + g.minuteTakers),
            "recorderPositions" to g.positionsIn(g.chairs + g.minuteTakers),
            "recorderHolders" to g.orgHolders(g.chairs + g.minuteTakers),
            // Who plans its meetings, and who chairs them (they see notices waiting for approval).
            "plannerEmails" to g.placeEmails(g.planners), "plannerPositions" to g.positionsIn(g.planners),
            "plannerHolders" to g.orgHolders(g.planners),
            "chairEmails" to g.placeEmails(g.chairs), "chairPositions" to g.positionsIn(g.chairs),
            "chairHolders" to g.orgHolders(g.chairs),
        ) + g.approverFields() + mapOf(
            "past" to g.past.map {
                mapOf("name" to it.name, "memberId" to it.memberId, "email" to it.email, "position" to it.position, "from" to it.from, "to" to it.to)
            },
            // Kept flat for the database rules: who is in it, who may see its work, and its reach.
            "emails" to g.emails, "monitors" to g.monitors, "monitorPositions" to g.monitorPositions, "shareWithParent" to g.shareWithParent, "shareWithAbove" to g.shareWithAbove,
            "followsParentTerms" to g.followsParentTerms,
            "reach" to g.reach(orgPositions)
        )

        fun read(id: String, d: Map<String, Any?>): Group {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            fun maps(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
            return Group(
                id = id,
                name = d["name"] as? String ?: "",
                names = OtherNames.read(d["names"]),
                purpose = d["purpose"] as? String ?: "",
                parent = d["parent"] as? String,
                ancestors = strings(d["ancestors"]),
                temporary = d["temporary"] == true,
                endsOn = d["endsOn"] as? String ?: "",
                closed = d["closed"] == true,
                permissions = strings(d["permissions"]),
                positions = maps(d["positions"]).mapNotNull { p ->
                    (p["id"] as? String)?.let { GroupPosition(it, p["name"] as? String ?: "", strings(p["permissions"]), OtherNames.read(p["names"])) }
                },
                people = maps(d["people"]).mapNotNull { p ->
                    (p["key"] as? String)?.let {
                        GroupPerson(it, p["name"] as? String ?: "", p["memberId"] as? String, p["email"] as? String, p["position"] as? String,
                            p["since"] as? String ?: "", p["personId"] as? String)
                    }
                },
                monitors = strings(d["monitors"]),
                monitorPositions = strings(d["monitorPositions"]),
                shareWithParent = d["shareWithParent"] == true,
                shareWithAbove = d["shareWithAbove"] == true,
                followsParentTerms = d["followsParentTerms"] == true,
                orgPositions = strings(d["orgPositions"]),
                positionsLeftOut = strings(d["positionsLeftOut"]),
                allMembers = d["allMembers"] == true,
                memberConditions = maps(d["memberConditions"]).mapNotNull { c ->
                    Condition(c["field"] as? String ?: return@mapNotNull null, strings(c["values"]), c["text"] as? String ?: "",
                        c["from"] as? String ?: "", c["to"] as? String ?: "", c["age"] == true, c["presence"] as? String ?: "", c["notContains"] == true)
                },
                quorum = Quorum((d["quorum"] as? Number)?.toInt() ?: 0, d["quorumPercent"] as? Boolean ?: true),
                termStartedOn = d["termStartedOn"] as? String ?: "",
                termName = d["termName"] as? String ?: "",
                terms = maps(d["terms"]).map { t ->
                    GroupTerm(t["id"] as? String ?: GroupTerm.newId(), t["name"] as? String ?: "", t["from"] as? String ?: "", t["to"] as? String ?: "",
                        (t["served"] as? List<*>).orEmpty().filterIsInstance<String>())
                }.sortedWith(GroupTerm.ORDER),
                meetingsAudience = d["meetingsAudience"] as? String ?: Meeting.ONLY_GROUP,
                chairs = strings(d["chairs"]),
                minuteTakers = strings(d["minuteTakers"]),
                planners = strings(d["planners"]),
                noticeApproval = d["noticeApproval"] == true,
                minuteTakersMarkAttendance = d["minuteTakersMarkAttendance"] == true,
                offerAbstain = d["offerAbstain"] != false,
                meetingKinds = strings(d["meetingKinds"]).filter { it in Meeting.KINDS },
                meetingsImportOn = d["meetingsImportOn"] == true,
                chatOn = d["chatOn"] == true,
                messaging = d["messaging"] as? String ?: Group.MESSAGES_OFF,
                messagers = strings(d["messagers"]),
                approval = d["approval"] as? String ?: Group.MOST,
                approversFlat = d.containsKey("approverEmails"),
                noticePosters = (d["noticePosters"] as? String)?.takeIf { it in listOf(NoticeAudience.CHAIRS, NoticeAudience.EVERYONE_IN, NoticeAudience.PLACES) }
                    ?: NoticeAudience.CHAIRS,
                noticePosterPlaces = strings(d["noticePosterPlaces"]),
                noticesSeenBy = (d["noticesSeenBy"] as? String)?.takeIf { it in NoticeAudience.ALL } ?: NoticeAudience.GROUP,
                importsPosts = d["importsPosts"] == true,
                noticesChangedByAll = d["noticesChangedByAll"] == true,
                noticeKinds = strings(d["noticeKinds"]).filter { it in NoticeKinds.ALL },
                ruleKeepers = if (d["ruleKeepers"] == NoticeAudience.PLACES) NoticeAudience.PLACES else NoticeAudience.CHAIRS,
                ruleKeeperPlaces = strings(d["ruleKeeperPlaces"]),
                taskGivers = (d["taskGivers"] as? String)?.takeIf { it in listOf(NoticeAudience.CHAIRS, NoticeAudience.EVERYONE_IN, NoticeAudience.PLACES) }
                    ?: if (d["allMembers"] == true) NoticeAudience.CHAIRS else NoticeAudience.EVERYONE_IN,
                taskGiverPlaces = strings(d["taskGiverPlaces"]),
                minutesTemplate = (d["minutesTemplate"] as? Map<*, *>)?.let { t ->
                    fun text(k: String) = t[k] as? String ?: ""
                    MinutesTemplate(
                        parts = (t["parts"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { p ->
                            (p["part"] as? String)?.let { TemplatePart(it, p["on"] != false, p["heading"] as? String ?: "") }
                        },
                        title = text("title"), byVote = text("byVote"), byAll = text("byAll"), byMost = text("byMost"),
                        passed = text("passed"), notPassed = text("notPassed"), kept = text("kept"),
                        byChoice = text("byChoice"), tie = text("tie"),
                        dateStyle = text("dateStyle").takeIf { it in listOf(MinutesTemplate.DATE_DASHES, MinutesTemplate.DATE_PLAIN) } ?: MinutesTemplate.DATE_FULL)
                },
                past = maps(d["past"]).map { p ->
                    PastPerson(p["name"] as? String ?: "", p["memberId"] as? String, p["email"] as? String, p["position"] as? String ?: "",
                        p["from"] as? String ?: "", p["to"] as? String ?: "")
                }
            )
        }
    }
}

/** The fields of an access entry that positions and groups change. */
internal fun roleFields(entry: AccessEntry, actor: Actor, auditId: String): Map<String, Any?> = mapOf(
    "permissions" to entry.permissions,
    "extras" to entry.extras.orEmpty(),
    "position" to entry.position,
    // The history entry written with it (self-audit 2026-12-18: access changes only with their history).
    "auditId" to auditId,
    "updatedBy" to actor.uid,
    "updatedAt" to FieldValue.serverTimestamp()
)

/**
 * A place chosen for a meeting role (chair, minute taker, planner): a whole position, by its id
 * (whoever holds it, now and after a handover), or one holder of a position held by several
 * (owner, 2026-10-27: one of the additional board members), as "position|email", who counts only
 * while they still hold that position.
 */
object Places {
    private const val SEPARATOR = '|'

    /**
     * Anyone in the group (owner, 2026-12-01: a loose team where anyone plans or starts its meetings): chosen alone,
     * it stands for every place. Not offered for a group of all members, whose people are not listed by email.
     */
    const val EVERYONE = "@everyone"

    fun holder(position: String, email: String) = "$position$SEPARATOR$email"
    fun positionOf(place: String) = place.substringBefore(SEPARATOR)
    fun emailOf(place: String): String? = place.substringAfter(SEPARATOR, "").ifEmpty { null }

    /** Whether someone holding [position], with [email], fills one of [places]. */
    fun fills(places: List<String>, position: String?, email: String?): Boolean = EVERYONE in places || (position != null &&
        places.any { positionOf(it) == position && (emailOf(it) == null || emailOf(it) == email) })
}
