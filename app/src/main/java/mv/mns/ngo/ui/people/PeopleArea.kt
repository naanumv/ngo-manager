package mv.mns.ngo.ui.people

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Everyone
import mv.mns.ngo.data.EveryoneEntry
import mv.mns.ngo.data.FieldInput
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.LikelySame
import mv.mns.ngo.data.MemberFilter
import mv.mns.ngo.data.MemberForm
import mv.mns.ngo.data.Membership
import mv.mns.ngo.data.PeopleAnswers
import mv.mns.ngo.data.PeopleGroups
import mv.mns.ngo.data.PeopleJoin
import mv.mns.ngo.data.PeopleQuestionsSource
import mv.mns.ngo.data.PeopleRole
import mv.mns.ngo.data.PersonAnswers
import mv.mns.ngo.data.PeopleSource
import mv.mns.ngo.data.Permission
import mv.mns.ngo.data.Person
import mv.mns.ngo.data.PersonInput
import mv.mns.ngo.data.RolePerson
import mv.mns.ngo.data.RolesSource
import mv.mns.ngo.data.editsRole
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.data.seesRole
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.DropDownChoice
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.ConfirmDialog
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.members.FieldAnswer
import mv.mns.ngo.ui.members.FieldEditScreen
import mv.mns.ngo.ui.members.Heading
import mv.mns.ngo.ui.members.answersSaver
import mv.mns.ngo.ui.members.asAnswer
import mv.mns.ngo.ui.members.detailRows
import mv.mns.ngo.ui.shown
import mv.mns.ngo.ui.shownChoice
import mv.mns.ngo.ui.spoken

/** Where People is. People, roles and questions are kept by id, so what anyone saves meanwhile shows at once. */
private sealed interface Place {
    data object Everyone : Place
    /** One person: everything they belong to and their details, as far as the reader may see. */
    data class One(val person: String) : Place
    /** A private chat with them, opened from their page; Back returns to it. */
    data class Chat(val person: String, val email: String, val name: String) : Place
    /** Filling in or changing one person's details (the questions asked of their groups). */
    data class Details(val person: String) : Place
    /** Choosing the other record of the same person, to join the two. */
    data class Join(val person: String) : Place
    /** Records that may be one person, found by the app (names written alike), each pair to join or say apart. */
    data object Twice : Place
    /** Keeping the filter of the group shown ([base]) as a group by answers. */
    data class KeepFilter(val base: String) : Place
    /** One group by answers, set up (a new one when its id is not kept yet): its name, whom from, which answers, removing it. */
    data class ByAnswersSetup(val id: String) : Place
    /** Choosing which answers bring people into the group by answers being set up. */
    data class ByAnswersRule(val id: String) : Place
    /** One such pair: [person] and [other]; [from]: the person's page it was opened from, or null from the list. */
    data class SamePair(val person: String, val other: String, val from: String? = null) : Place
    /** One person's place in one role (since when, still in it), from their page. */
    data class InRole(val role: String, val person: String) : Place
    /** One person in a group filled by answers ([group]): why they are in it, from their page. */
    data class InAnswers(val group: String, val person: String) : Place
    /** Adding ([person] null) or changing; [member]: a member being added to the role, who keeps their id and name. */
    data class Edit(val role: String, val person: String?, val member: mv.mns.ngo.data.Person? = null) : Place
    data object Setup : Place
    data class RoleSetup(val role: String) : Place
    /** The questions about people, filtered to one group ([group] "" for all). */
    data class Questions(val group: String) : Place
    /** One question; [members]: one of members' own questions (settings/memberForm). */
    data class Question(val group: String, val field: String?, val members: Boolean) : Place
    /** The list tools of the group shown (the same as members'): its filter, one answer for many, its export. */
    data object GroupFilter : Place
    data object GroupSetAnswer : Place
    data object GroupExport : Place
}

/**
 * People (owner, 2026-12-01: one place; one person, linked everywhere, seen in one view): everyone the organisation
 * keeps, members and the people of its own groups (volunteers, people it serves, donors...), in one list with a filter,
 * each person once with everything they belong to and their details. Each reader sees the groups they were given; those
 * who set up members make the groups and the questions about people, each asked of the groups chosen.
 */
@Composable
fun PeopleArea(
    membership: Membership,
    actor: Actor,
    roles: kotlin.collections.List<PeopleRole>,
    onBack: () -> Unit,
    /** Opens a member's own page in Members; back from there returns here, to that person ([startAt]). */
    onOpenMember: (Person) -> Unit = {},
    startAt: String? = null,
    /** Opens Members at the new members waiting for approval ([mv.mns.ngo.ui.members.START_APPLICATIONS]); back returns here. */
    onOpenMembers: (String) -> Unit = {},
    /** The row to return to when coming back here ("members-list"). */
    startFocus: String? = null,
    /**
     * The group the list was showing, kept by the caller while this person is in People (owner, 2026-12-05: back from a
     * member's page in Members, the list had changed from Members to everyone), and told each time it changes.
     */
    startGroup: String? = null,
    onGroupChosen: (String?) -> Unit = {},
    /** Opens a class from a person's page ([person], [classId]); back from it returns to that person. */
    onOpenClass: (person: String, classId: String) -> Unit = { _, _ -> },
    /** Opens a finance contact from a person's page; back from it returns to that person. */
    onOpenContact: (person: String, contactId: String) -> Unit = { _, _ -> },
    /** Opened at a member just added and someone of another group who may be them; back, joining or saying apart leaves. */
    startPair: Pair<String, String>? = null,
    source: RolesSource = RolesSource(),
    people: PeopleSource = PeopleSource(),
    questions: PeopleQuestionsSource = PeopleQuestionsSource()
) {
    // Messaging someone from their page, the same wherever People is opened from ([mv.mns.ngo.ui.messages.PersonChat]).
    val personChat = mv.mns.ngo.ui.messages.LocalPersonChat.current
    val orgId = membership.orgId
    val canSetUp = membership.can(Permission.SetUpMembers.id)
    val canListMembers = membership.can(Permission.ListPeople.id) || membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id)
    // New members waiting for approval, said at the top of People for those who approve them (owner, 2026-12-02).
    val canApprove = canListMembers && membership.can(Permission.ApproveMembers.id)
    var applicationsWaiting by remember { mutableStateOf(0) }
    LaunchedEffect(membership.orgId, canApprove) {
        if (canApprove) mv.mns.ngo.data.ApplicationsSource().watchWaiting(membership.orgId)
            .collect { a -> a.getOrNull()?.let { applicationsWaiting = it.size } }
    }
    var place by remember { mutableStateOf<Place>(when {
        startPair != null -> Place.SamePair(startPair.first, startPair.second)
        startAt != null -> Place.One(startAt)
        else -> Place.Everyone
    }) }
    // Back from a member's page in Members: focus on their membership line.
    var returnTo by remember { mutableStateOf(if (startAt != null) "member" else startFocus) }
    // Which group the list shows, and whether only those with missing answers; kept while in People.
    // The group the organisation chose for People to open on, until this person chooses another.
    var opensOn by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { source.watchOpensOn(orgId).collect { a -> a.getOrNull()?.let { opensOn = it } } }
    var chosenGroup by rememberSaveable { mutableStateOf(startGroup) }
    LaunchedEffect(chosenGroup) { onGroupChosen(chosenGroup) }
    val group = chosenGroup ?: opensOn ?: Everyone.ALL
    var onlyMissing by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun go(to: Place, focus: String? = null) { notice = null; returnTo = focus; place = to }
    /** The "Same person?" page a person's page was opened from, to go back to it. */
    var pairBack by remember { mutableStateOf<Place?>(null) }
    fun run(success: Int, action: suspend () -> ActionResult, then: () -> Unit) {
        busy = true
        notice = null
        scope.launch {
            when (val result = action()) {
                ActionResult.Done -> { notice = Notice(success, isError = false); then() }
                is ActionResult.Problem -> notice = Notice(result.message, args = result.args, field = result.field)
            }
            busy = false
        }
    }

    // Everyone the reader may see, live: the members (with the right to see them) and each role in use they were given.
    val visible = roles.filter { it.on && membership.seesRole(it) }
    var members by remember { mutableStateOf<kotlin.collections.List<Person>?>(if (canListMembers) null else emptyList()) }
    var rolePeople by remember { mutableStateOf<Map<String, kotlin.collections.List<RolePerson>>?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(reload) {
        if (canListMembers) people.watchList(orgId).collect { a -> a.fold({ members = it }, { problem = messageForDatabaseError(it) }) }
    }
    LaunchedEffect(visible.map { it.id }, reload) {
        if (visible.isEmpty()) { rolePeople = emptyMap(); return@LaunchedEffect }
        kotlinx.coroutines.flow.combine(visible.map { role -> source.watchPeople(orgId, role.id) }) { answers -> answers.toList() }.collect { answers ->
            answers.firstOrNull { it.isFailure }?.exceptionOrNull()?.let { problem = messageForDatabaseError(it) }
            if (answers.all { it.isSuccess }) { problem = null; rolePeople = visible.map { it.id }.zip(answers.map { it.getOrThrow() }).toMap() }
        }
    }
    // Member students added to Students by the classes (owner, 2026-12-30): their answers already kept are shown to
    // Students too, by the first one who may change Students to open People (a class manager may not), once a session.
    val studentsHere = rolePeople?.get(mv.mns.ngo.data.BuiltInGroups.STUDENTS)
    LaunchedEffect(studentsHere?.map { it.id }) {
        if (studentsHere == null || !PeopleGroups.edits(membership, mv.mns.ngo.data.BuiltInGroups.STUDENTS)) return@LaunchedEffect
        studentsHere.filter { it.member && StudentsJoined.firstTime(orgId, it.id) }
            .forEach { questions.join(orgId, it.id, mv.mns.ngo.data.BuiltInGroups.STUDENTS, actor) }
    }
    // Finance contacts, for those who see finance: one linked to someone joins them; the others are listed as they are.
    val canSeeFinance = membership.can(Permission.ViewFinance.id)
    val canSeeActivities = membership.can(Permission.ViewActivities.id) || membership.can(Permission.EditActivities.id)
    var contacts by remember { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.Contact>?>(if (canSeeFinance) null else emptyList()) }
    LaunchedEffect(reload) {
        if (canSeeFinance) mv.mns.ngo.data.FinanceSource().watchContacts(orgId).collect { a -> a.fold({ contacts = it }, { problem = messageForDatabaseError(it) }) }
    }
    // Records joined into others ("Same person": one kept), so what was recorded under either shows as one person.
    val joiner = remember { PeopleJoin() }
    // Null until read (owner, 2026-12-03: answered pairs showed again): People is not put together, nor pairs offered,
    // before who was joined and who was said apart are known.
    var joined by remember { mutableStateOf<Map<String, String>?>(null) }
    // Readable by everyone in the organisation; should it fail, People still opens (without folding).
    LaunchedEffect(reload) { joiner.watchJoined(orgId).collect { a -> joined = a.getOrNull() ?: joined ?: emptyMap() } }
    // Put together once each time one of its parts changes, not on every redraw.
    val everyone = remember(members, rolePeople, visible, contacts, joined) {
        if (members != null && rolePeople != null && contacts != null && joined != null) Everyone.merge(members!!, rolePeople!!, visible, contacts!!, joined!!) else null
    }

    // The questions about people (each asked of the groups chosen), and members' own questions for those who set them up.
    var peopleForm by remember { mutableStateOf(MemberForm(emptyList())) }
    LaunchedEffect(reload) { questions.watchForm(orgId).collect { a -> a.getOrNull()?.let { peopleForm = it } } }
    var memberForm by remember { mutableStateOf<MemberForm?>(null) }
    // Members' own questions: for setting them up, for groups by answers over members, and for those also asked of
    // other groups (everyone in the organisation may read them).
    LaunchedEffect(reload) { people.watchForm(orgId).collect { a -> a.getOrNull()?.let { memberForm = it } } }
    // The questions asked of the groups: People's, and members' own also asked of a group. People's alone are set up as such.
    val form = remember(peopleForm, memberForm) { PeopleAnswers.withShared(peopleForm, memberForm) }
    // Members told apart by their member number wherever people are chosen or compared (owner, 2026-12-03).
    val membersApart = rememberMembersApart(orgId, members.orEmpty(), memberForm)
    @Composable
    fun told(e: EveryoneEntry): String = listOfNotNull(e.member?.id?.let { membersApart[it] }, groupWords(e).ifBlank { null }).joinToString(", ")

    // The groups offered (members, then each role in use), and what this person may do with each.
    val membersName = stringResource(R.string.members_heading)
    val allGroups = buildList { add(Everyone.MEMBERS to membersName); roles.filter { it.on }.forEach { add(it.id to it.name) } }
    fun groupsOf(entry: EveryoneEntry): kotlin.collections.List<String> =
        listOfNotNull(Everyone.MEMBERS.takeIf { entry.member != null }) + entry.roles.map { it.first.id }
    fun editsAny(groups: Collection<String>) = groups.any { PeopleGroups.edits(membership, it) }
    // Joining two records of one person: only by someone who changes every group of both, and never two members.
    fun canJoin(entry: EveryoneEntry) = groupsOf(entry).isNotEmpty() && groupsOf(entry).all { PeopleGroups.edits(membership, it) }
    fun joinable(entry: EveryoneEntry) = everyone.orEmpty().filter { other ->
        other.id != entry.id && canJoin(other) && !(other.member != null && entry.member != null)
    }
    fun seesSensitiveAny(groups: Collection<String>) = groups.any { PeopleGroups.seesSensitive(membership, it) }
    /**
     * Joins [from] into [into] keeping [name]. A member's name lives in Members: changed there afterwards through the
     * same saving as any change (its history says it), their answers as they are.
     */
    suspend fun joinKeeping(from: EveryoneEntry, into: EveryoneEntry, name: String): ActionResult {
        val joinedNow = joiner.join(orgId, from, into, actor, name)
        val member = into.member
        val mf = memberForm
        if (joinedNow != ActionResult.Done || member == null || mf == null || name.trim() == member.name.trim()) return joinedNow
        val d = people.details(orgId, member).getOrElse { return ActionResult.Problem(messageForDatabaseError(it)) }
        return people.save(orgId, mf, member, d.values, name.trim(), member.current, d.values, members.orEmpty(), actor)
    }

    // Records that may be one person (owner, 2026-12-02: "the system is not doing any job here"): names written alike,
    // offered to whoever may join both; a pair said apart is not offered again.
    var apartRead by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(reload) { joiner.watchApart(orgId).collect { a -> a.getOrNull()?.let { apartRead = it } } }
    // A pair said apart stays apart when either is later joined into someone else: kept as the ones kept.
    val apart = remember(apartRead, joined) {
        val j = joined.orEmpty()
        fun kept(id: String): String { var at = id; repeat(10) { at = j[at] ?: return at }; return at }
        apartRead.orEmpty().flatMap { k -> val (a, b) = k.split("|").let { it.first() to it.last() }; listOf(k, LikelySame.key(kept(a), kept(b))) }.toSet()
    }
    // Comparing every name with every other is slow with many people (owner, 2026-12-03: the app froze), so it is
    // done away from the screen's thread, again only when someone is added, renamed or joined; a pair said apart
    // leaves the list at once.
    val likelyAll by androidx.compose.runtime.produceState(emptyList<kotlin.Pair<EveryoneEntry, EveryoneEntry>>(), everyone, membership, apartRead != null) {
        // Nothing offered before what was already answered is known.
        val list = everyone?.takeIf { apartRead != null } ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { LikelySame.pairs(list, emptySet()) { canJoin(it) } }
    }
    val likely = remember(likelyAll, apart) { likelyAll.filter { (a, b) -> LikelySame.key(a.id, b.id) !in apart } }
    fun likelyFor(id: String) = likely.mapNotNull { (a, b) -> when (id) { a.id -> b; b.id -> a; else -> null } }

    // Groups that fill themselves from answers (owner, 2026-12-02): each shown to whoever sees its base group, its
    // people worked out from the answers this person may see (members' private answers only for those who see them).
    val answerGroupsSource = remember { mv.mns.ngo.data.AnswerGroupsSource() }
    var answerGroups by remember { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.AnswerGroup>>(emptyList()) }
    LaunchedEffect(reload) { answerGroupsSource.watch(orgId).collect { a -> a.getOrNull()?.let { answerGroups = it } } }
    fun seesBase(base: String) = when (base) {
        Everyone.ALL -> true
        Everyone.MEMBERS -> canListMembers
        else -> visible.any { it.id == base }
    }
    val shownAnswerGroups = answerGroups.filter { seesBase(it.base) }
    var answerDraft by remember { mutableStateOf<mv.mns.ngo.data.AnswerGroup?>(null) }
    // The group's own page a rule bringing people into it was opened from (owner, 2026-12-03: set up on the group).
    var answerHome by remember { mutableStateOf<String?>(null) }
    val canSeeMemberDetails = membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id)
    // Members' private answers, live (one listener each), restarted only when who is a member changes.
    var memberPrivate by remember { mutableStateOf<Map<String, Map<String, Any>>?>(null) }
    // Needed by the groups shown, and by one being set up (owner, 2026-12-03: a new group's rule counted 0 where the
    // members filter found 42, because only the answers shown in the list were looked at until it was saved).
    val settingUp = place is Place.ByAnswersSetup || place is Place.ByAnswersRule
    // Also when a members' question with the duplicate check is asked of groups: its answers in groups are checked
    // against members' too (owner, 2026-12-03: one ID card number, one person).
    val sharedUnique = memberForm?.inUse.orEmpty().any { it.unique && it.askedOf.isNotEmpty() }
    val needsMemberAnswers = canSeeMemberDetails && (settingUp || sharedUnique ||
        (shownAnswerGroups + listOfNotNull(answerDraft)).any { it.base == Everyone.MEMBERS || it.base == Everyone.ALL })
    val memberIds = remember(members) { members?.map { it.id } }
    LaunchedEffect(needsMemberAnswers, memberIds) {
        if (needsMemberAnswers && memberIds != null) people.watchAnswers(orgId, memberIds).collect { a -> a.getOrNull()?.let { memberPrivate = it } }
    }
    val memberAnswers = remember(members, memberPrivate) { memberPrivate?.let { p -> members.orEmpty().associate { m -> m.id to (m.listValues + p[m.id].orEmpty()) } } }
    // The groups whose People's answers are read: each base, and every group this person may read for "everyone".
    // (A group being set up too, so its count is right before it is saved.)
    val bases = (shownAnswerGroups + listOfNotNull(answerDraft)).flatMap { g -> if (g.base == Everyone.ALL) allGroups.map { it.first } else listOf(g.base) }.distinct()
    var baseAnswers by remember { mutableStateOf<Map<String, Map<String, Map<String, Any>>>>(emptyMap()) }
    LaunchedEffect(bases, reload) {
        val readable = bases.mapNotNull { b -> PeopleGroups.readers(b).firstOrNull { membership.can(it) }?.let { b to it } }
        if (readable.isEmpty()) baseAnswers = emptyMap()
        else kotlinx.coroutines.flow.combine(readable.map { (b, r) -> questions.watchGroup(orgId, b, r) }) { all ->
            readable.mapIndexed { i, (b, _) -> b to all[i].getOrNull().orEmpty() }.toMap()
        }.collect { baseAnswers = it }
    }
    /** Whether this person sees sensitive answers anywhere in [base]. */
    fun seesSensitiveIn(base: String) = if (base == Everyone.ALL) seesSensitiveAny(allGroups.map { it.first }) else PeopleGroups.seesSensitive(membership, base)
    /**
     * The questions a group by answers over [base] can ask about: members' own and People's. Sensitive ones only for
     * those who see sensitive answers there (owner, 2026-12-03): each counts only the sensitive answers they may see.
     */
    fun baseForm(base: String): MemberForm = MemberForm(
        (if (base == Everyone.MEMBERS || (base == Everyone.ALL && canListMembers)) memberForm?.fields.orEmpty() else emptyList()) +
            form.fields.filter { (base == Everyone.ALL || base in it.askedOf) && (!it.sensitive || seesSensitiveIn(base)) })
    // Sensitive answers, read only while a rule asks about one, of the people of the groups whose sensitive answers
    // this person may see (one listener each, as members' answers).
    val sensitiveIds = remember(baseAnswers, shownAnswerGroups, answerDraft, form) {
        val asks = (shownAnswerGroups + listOfNotNull(answerDraft)).any { g -> g.filter.conditions.any { c -> form.field(c.field)?.sensitive == true } }
        if (!asks) emptyList() else baseAnswers.filterKeys { PeopleGroups.seesSensitive(membership, it) }.values.flatMap { it.keys }.distinct()
    }
    var sensitiveAnswers by remember { mutableStateOf<Map<String, Map<String, Any>>>(emptyMap()) }
    LaunchedEffect(sensitiveIds) {
        if (sensitiveIds.isEmpty()) sensitiveAnswers = emptyMap()
        else questions.watchSensitiveOf(orgId, sensitiveIds).collect { a -> a.getOrNull()?.let { sensitiveAnswers = it } }
    }
    // Each group's answers with the sensitive ones of its people, where this person may see that group's.
    val groupAnswersSeen = remember(baseAnswers, sensitiveAnswers) {
        if (sensitiveAnswers.isEmpty()) baseAnswers
        else baseAnswers.mapValues { (b, people) ->
            if (!PeopleGroups.seesSensitive(membership, b)) people else people.mapValues { (id, a) -> a + sensitiveAnswers[id].orEmpty() }
        }
    }
    /** Everyone in a group, each with the answers this person may see, as the parts are now (each group worked out once). */
    val candidates = remember(members, everyone, memberAnswers, groupAnswersSeen) { Candidates(members.orEmpty(), everyone.orEmpty(), memberAnswers, groupAnswersSeen) }
    fun baseCandidates(base: String) = candidates.of(base)
    // Who each group by answers takes in: worked out away from the screen's thread, again only when answers,
    // people, questions or the groups change.
    val worked by androidx.compose.runtime.produceState(emptyMap<String, ByAnswers>(), shownAnswerGroups, candidates, form, memberForm) {
        val groups = shownAnswerGroups
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val today = Conditions.today()
            groups.associate { g -> g.id to ByAnswers(g.name, g.base, mv.mns.ngo.data.AnswerGroup.ids(g, baseForm(g.base), candidates.of(g.base), today)) }
        }
    }
    // Groups of their own; and those bringing people into a group people are also added to by hand.
    val byAnswers = remember(worked, shownAnswerGroups) { shownAnswerGroups.filter { it.into.isEmpty() }.mapNotNull { g -> worked[g.id]?.let { g.id to it } }.toMap() }
    val alsoIn: Map<String, kotlin.collections.List<ByAnswers>> = remember(worked, shownAnswerGroups) {
        shownAnswerGroups.filter { it.into.isNotEmpty() }.mapNotNull { g -> worked[g.id]?.let { g.into to it } }.groupBy({ it.first }, { it.second })
    }

    // Answers that identify a person (an ID card number), as far as this person may see them (owner, 2026-12-02: the
    // same person in different groups): read from every group they may read, only while such a question exists.
    val identifying = form.inUse.filter { it.unique && !it.sensitive }.map { it.id }
    val readable = allGroups.mapNotNull { (g, _) -> PeopleGroups.readers(g).firstOrNull { membership.can(it) }?.let { g to it } }
    var knownAnswers by remember { mutableStateOf<Map<String, Map<String, Any>>>(emptyMap()) }
    LaunchedEffect(identifying, readable, reload) {
        knownAnswers = emptyMap()
        if (identifying.isNotEmpty() && readable.isNotEmpty()) kotlinx.coroutines.flow.combine(readable.map { (g, r) -> questions.watchGroup(orgId, g, r) }) { all ->
            all.fold(emptyMap<String, Map<String, Any>>()) { known, a -> known + a.getOrNull().orEmpty() }
        }.collect { knownAnswers = it }
    }
    /** Who else gave an identifying answer, said as in "Same person?"; [except] is the person being filled in. */
    // Worked out once each time the answers or the people change, not on every letter typed.
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    @Composable
    fun takenFrom(except: String?): Map<String, Map<String, SameCandidate>> = remember(form, knownAnswers, memberAnswers, except, everyone, resources) {
        val byId = everyone.orEmpty().associateBy { it.id }
        // Members' answers too, for members' questions also asked of groups (same id everywhere).
        val sharedIds = form.inUse.filter { it.unique && memberForm?.field(it.id) != null }.map { it.id }.toSet()
        val known = if (sharedIds.isEmpty()) knownAnswers else knownAnswers + memberAnswers.orEmpty().mapValues { (_, a) -> a.filterKeys { it in sharedIds } }
            .filterValues { it.isNotEmpty() }.mapValues { (id, a) -> knownAnswers[id].orEmpty() + a }
        PeopleAnswers.taken(form, known, except).mapValues { (_, given) ->
            given.mapNotNull { (value, id) -> byId[id]?.let { e -> value to SameCandidate(e.id, e.name, groupWords(resources, e), e.member != null) } }.toMap()
        }
    }

    // The open person's answers, live (empty when nothing is kept yet or this person may not see them).
    val personId = when (val p = place) {
        is Place.One -> p.person
        is Place.Details -> p.person
        is Place.InRole -> p.person
        is Place.InAnswers -> p.person
        is Place.Edit -> p.person ?: p.member?.id
        else -> null
    }
    var answers by remember(personId) { mutableStateOf(PersonAnswers()) }
    var sensitive by remember(personId) { mutableStateOf<Pair<Map<String, Any>, String>?>(null) }
    LaunchedEffect(personId, reload) { if (personId != null) questions.watch(orgId, personId).collect { a -> answers = a.getOrNull() ?: PersonAnswers() } }
    val openGroups = everyone?.firstOrNull { it.id == personId }?.let(::groupsOf).orEmpty() +
        listOfNotNull((place as? Place.Edit)?.role, Everyone.MEMBERS.takeIf { (place as? Place.Edit)?.member != null })
    val readsSensitive = personId != null && seesSensitiveAny(openGroups)
    LaunchedEffect(personId, readsSensitive, reload) {
        sensitive = null
        if (personId != null && readsSensitive) questions.watchSensitive(orgId, personId).collect { a -> sensitive = a.getOrNull() ?: (emptyMap<String, Any>() to "") }
    }
    /** Their answers as the forms start from: role answers kept before People's questions, then theirs, then sensitive ones. */
    fun startAnswers(legacy: Map<String, Any>): Map<String, Any> = legacy + answers.values + sensitive?.first.orEmpty()

    // One person, one set of details (owner, 2026-12-05: "if it's the same person, the system should know"): a member's
    // answers live in their member record, so the open person's are read there too and shown with People's, wherever
    // the person is opened from (before, a member's questions said "Not given", or nothing, outside Members).
    val openMember = everyone?.firstOrNull { it.id == personId }?.member
    var memberValues by remember(openMember?.id) { mutableStateOf<Map<String, Any>>(emptyMap()) }
    LaunchedEffect(openMember?.id, openMember?.listValues, canSeeMemberDetails, reload) {
        val m = openMember ?: return@LaunchedEffect
        memberValues = m.listValues
        if (canSeeMemberDetails) people.watchAnswers(orgId, listOf(m.id)).collect { a -> a.getOrNull()?.get(m.id)?.let { memberValues = m.listValues + it } }
    }
    /** Every answer kept for the person: People's (and older role answers), and their member record's, which comes first. */
    fun allAnswers(legacy: Map<String, Any>): Map<String, Any> = startAnswers(legacy) + memberValues.filterValues { v -> v.toString().isNotBlank() }
    /** A member's own questions, as Members shows them to this person (private ones to those who see members' details). */
    fun memberFields(entry: EveryoneEntry): kotlin.collections.List<FormField> {
        val mf = memberForm ?: return emptyList()
        if (entry.member == null) return emptyList()
        return if (canSeeMemberDetails) mf.inUse else mf.listFields
    }
    /** People's questions asked of [groups] that are not a member's own (those are already [memberFields] for a member). */
    fun peopleFields(entry: EveryoneEntry, groups: Collection<String>, withSensitive: Boolean): kotlin.collections.List<FormField> =
        PeopleAnswers.askedFor(form, groups).filter { f -> (entry.member == null || memberForm?.field(f.id) == null) && (!f.sensitive || withSensitive) }
    /** The form both kinds of question are read with (so a question shown only after another's answer is shown rightly). */
    val wholeForm = remember(form, memberForm) { MemberForm(memberForm?.fields.orEmpty() + form.fields.filter { f -> memberForm?.field(f.id) == null }) }

    // A group's answers, for "Missing answers": read with a permission of that group this person has.
    val shownGroup = when {
        group == Everyone.MEMBERS -> if (canListMembers) group else Everyone.ALL
        group == Everyone.ALL || visible.any { it.id == group } || group in byAnswers -> group
        else -> Everyone.ALL
    }
    val groupReader = PeopleGroups.readers(shownGroup).firstOrNull { membership.can(it) }
        .takeIf { shownGroup != Everyone.ALL }
    val requiredHere = PeopleAnswers.askedFor(form, listOf(shownGroup)).any { it.required }
    var groupAnswers by remember(shownGroup) { mutableStateOf<Map<String, Map<String, Any>>?>(null) }
    // A group of People (not members, not everyone) has the list tools, which read its answers.
    val toolGroup = visible.firstOrNull { it.id == shownGroup }
    LaunchedEffect(shownGroup, groupReader, requiredHere, reload) {
        groupAnswers = null
        if (groupReader != null && (requiredHere || toolGroup != null)) questions.watchGroup(orgId, shownGroup, groupReader).collect { a -> groupAnswers = a.getOrNull() }
    }
    // How the list shown is sorted (owner, 2026-12-03): members as members' set-up says; a group as its own set-up says.
    val sortedBy: kotlin.Pair<String, (EveryoneEntry) -> Any?>? = run {
        val mf = memberForm
        if (shownGroup == Everyone.MEMBERS) mf?.field(mf.sortBy)?.takeIf { mf.sortBy != MemberForm.SORT_BY_NAME }?.let { f ->
            f.shown to { e: EveryoneEntry -> e.member?.listValues?.get(f.id) }
        } else visible.firstOrNull { it.id == shownGroup }?.sortBy?.ifEmpty { null }?.let { form.field(it) }?.let { f ->
            val answersNow = groupAnswers.orEmpty()
            f.shown to { e: EveryoneEntry ->
                (e.roles.firstOrNull { it.first.id == shownGroup }?.second?.values.orEmpty() + answersNow[e.id].orEmpty())[f.id]
            }
        }
    }
    // Groups filled by answers each person is in, said with their groups (owner, 2026-12-03): "Blind peoples, by answers".
    val byAnswersWord = stringResource(R.string.people_by_answers_label)
    val answerLabels = remember(worked, shownAnswerGroups, roles, everyone, byAnswersWord) {
        val byId = everyone.orEmpty().associateBy { it.id }
        shownAnswerGroups.flatMap { g ->
            val label = byAnswersWord.format(if (g.into.isEmpty()) g.name else roles.firstOrNull { it.id == g.into }?.name ?: g.name)
            worked[g.id]?.ids.orEmpty().filter { id -> g.into.isEmpty() || byId[id]?.inGroup(g.into) != true }.map { it to (g.id to label) }
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.distinctBy { (_, l) -> l } }
    }
    val missingCounts = remember(groupAnswers, everyone, form, shownGroup, membership) {
        groupAnswers?.let { all ->
            val seesSensitiveHere = PeopleGroups.seesSensitive(membership, shownGroup)
            everyone.orEmpty().filter { it.inGroup(shownGroup) }.associate { e ->
                val legacy = e.roles.firstOrNull { it.first.id == shownGroup }?.second?.values.orEmpty()
                e.id to PeopleAnswers.missing(form, listOf(shownGroup), legacy + all[e.id].orEmpty(), seesSensitiveHere).size
            }
        }
    }

    // The group's list tools (owner, 2026-12-01: "every group can work with it"): members' own filter, one answer for
    // many and export, on the group's everyday questions (sensitive answers are kept apart and not offered here).
    // A group by answers of its own has the same tools (owner, 2026-12-03), over the questions of the group it is taken from.
    val shownByAnswers = byAnswers[shownGroup]
    // People brought into a hand-made group by answers: with the answers they gave where they are recorded.
    val broughtIn = toolGroup?.let { g -> alsoIn[g.id].orEmpty() }.orEmpty()
    val toolForm = when {
        toolGroup != null -> MemberForm((form.fields.filter { toolGroup.id in it.askedOf && !it.sensitive } +
            broughtIn.flatMap { baseForm(it.base).fields }).distinctBy { it.id })
        shownByAnswers != null -> baseForm(shownByAnswers.base)
        else -> null
    }
    var groupFilters by remember { mutableStateOf<Map<String, MemberFilter>>(emptyMap()) }
    val groupFilter = groupFilters[shownGroup].takeIf { toolForm != null } ?: MemberFilter(MemberFilter.EVERYONE)
    val today = remember { Conditions.today() }
    /** Everyone in the group as the tools read them: in it now or not, since and until, their answers. */
    val toolPeople = remember(toolGroup, broughtIn, shownByAnswers, everyone, groupAnswers, candidates) { when {
        toolGroup != null -> {
            val g = toolGroup
            val added = everyone.orEmpty().filter { it.inGroup(g.id) }.map { e ->
                val inIt = e.roles.firstOrNull { it.first.id == g.id }?.second
                Person(e.id, e.name, current = e.currentIn(g.id), joinedOn = inIt?.since.orEmpty(), leftOn = inIt?.until.orEmpty()) to
                    (inIt?.values.orEmpty() + groupAnswers?.get(e.id).orEmpty())
            }
            // Each person once: those added by hand as they were added.
            added + broughtIn.flatMap { b -> baseCandidates(b.base).filter { (p, _) -> p.id in b.ids } }
                .filter { (p, _) -> added.none { it.first.id == p.id } }.distinctBy { it.first.id }
        }
        shownByAnswers != null -> baseCandidates(shownByAnswers.base).filter { (p, _) -> p.id in shownByAnswers.ids }
        else -> null
    } }
    /** Those the group's one-answer-for-many may change: people added to it by hand (others' answers are kept where they are). */
    val addedIds = remember(toolGroup, everyone) { toolGroup?.let { g -> everyone.orEmpty().filter { it.inGroup(g.id) }.map { it.id }.toSet() }.orEmpty() }
    /** Exporting a group by answers: as exporting the group it is taken from (members: those who change members). */
    fun exportsBase(base: String) = when (base) {
        Everyone.ALL, Everyone.MEMBERS -> membership.can(Permission.EditPeople.id)
        else -> PeopleGroups.edits(membership, base)
    }
    val filteredIds = remember(toolPeople, groupFilter, toolForm) { toolPeople?.filter { (p, a) -> groupFilter.matches(toolForm!!, p, a, today) }?.map { it.first.id }?.toSet() }
    fun toolChoices(field: FormField): kotlin.collections.List<Pair<String, String>> = when (field.type) {
        FieldType.Country -> toolPeople.orEmpty().mapNotNull { it.second[field.id] as? String }.distinct()
            .map { it to mv.mns.ngo.ui.Countries.name(it) }.sortedBy { it.second }
        else -> (field.choices + field.choiceGroups.values.flatten()).distinct().map { it to field.shownChoice(it) }
    }
    val exporter = mv.mns.ngo.ui.members.rememberExporter()
    var setResult by remember { mutableStateOf<mv.mns.ngo.data.ImportResult?>(null) }

    // The role open now (adding, changing, setting up).
    val roleId = when (val p = place) {
        is Place.InRole -> p.role
        is Place.Edit -> p.role
        is Place.RoleSetup -> p.role
        else -> null
    }
    val role = roles.firstOrNull { it.id == roleId }
    // A role turned off or out of reach while open: back to everyone.
    if (roleId != null && (role == null || (place !is Place.RoleSetup && !membership.seesRole(role)))) {
        LaunchedEffect(roleId) { place = Place.Everyone }
        return
    }
    val groupRole = visible.firstOrNull { it.id == shownGroup }

    when (val shown = place) {
        // Members shown: the real Members, with all its tools on its list (owner, 2026-12-12: not a copy needing "Filter,
        // import or export members" to reach them), and People's choice of group on it to go on to another.
        Place.Everyone -> if (shownGroup == Everyone.MEMBERS) {
            val all = everyone
            mv.mns.ngo.ui.members.MembersArea(people, membership, actor, onBack = onBack,
                onSamePerson = { m, o -> go(Place.SamePair(m, o)) },
                groupChoice = all?.let { groupChoice(it, canListMembers, visible, byAnswers, alsoIn, shownGroup) { g -> chosenGroup = g; onlyMissing = false } })
        } else {
            // The phone's back leaves People from its list, as the Back button does (owner, 2026-12-01: it closed the app).
            BackHandler(onBack = onBack)
            // The filter in words is said of the group's people, not of members.
            androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.members.LocalToolWords provides mv.mns.ngo.ui.members.ToolWords.GROUP) {
                EveryoneScreen(
                    everyone?.let { list -> if (onlyMissing && missingCounts != null) list.filter { (missingCounts[it.id] ?: 0) > 0 } else list },
                    problem, visible, canListMembers, shownGroup, onGroup = { chosenGroup = it; onlyMissing = false },
                    canSetUp = canSetUp, notice = notice, returnTo = returnTo,
                    onAdd = groupRole?.takeIf { membership.editsRole(it) }?.let { r -> { go(Place.Edit(r.id, null)) } },
                    twice = likely.size, onTwice = { go(Place.Twice) },
                    byAnswers = byAnswers, alsoIn = alsoIn, sortedBy = sortedBy, answerGroupsOf = { e -> answerLabels[e.id].orEmpty().map { it.second } },
                    // A group's filter kept as a group that fills itself, by those who make the groups.
                    onKeepFilter = toolGroup?.takeIf { canSetUp && groupFilter.conditions.isNotEmpty() }?.let { g -> { go(Place.KeepFilter(g.id)) } },
                    onOpen = { go(Place.One(it.id)) },
                    onOpenMembers = onOpenMembers.takeIf { canListMembers },
                    applicationsWaiting = if (canApprove) applicationsWaiting else 0,
                    onSetUp = { go(Place.Setup) },
                    onReload = { problem = null; reload++ },
                    onBack = onBack,
                    missing = missingCounts?.values?.count { it > 0 },
                    onlyMissing = onlyMissing,
                    onOnlyMissing = { onlyMissing = it },
                    filterLine = toolForm?.let { f -> mv.mns.ngo.ui.members.filterSummary(groupFilter, f) },
                    onFilter = { go(Place.GroupFilter) },
                    matches = { filteredIds == null || it.id in filteredIds },
                    onSetAnswer = toolGroup?.takeIf { PeopleGroups.edits(membership, it.id) && toolForm!!.inUse.isNotEmpty() && groupAnswers != null }
                        ?.let { { setResult = null; go(Place.GroupSetAnswer) } },
                    onExport = when {
                        toolGroup != null -> toolGroup.takeIf { PeopleGroups.edits(membership, it.id) && groupAnswers != null }?.let { { exporter.notice = null; go(Place.GroupExport) } }
                        shownByAnswers != null && exportsBase(shownByAnswers.base) -> ({ exporter.notice = null; go(Place.GroupExport) })
                        else -> null
                    })
            }
        }

        Place.GroupFilter, Place.GroupSetAnswer, Place.GroupExport -> {
            // The group shown: one of the organisation's, or one by answers (its id and name are all the tools need).
            val g = toolGroup ?: shownByAnswers?.let { PeopleRole(shownGroup, it.name) }
            val back = { go(Place.Everyone, when (shown) { Place.GroupFilter -> "tools-filter"; Place.GroupSetAnswer -> "tools-set"; else -> "tools-export" }) }
            if (g == null || toolForm == null || toolPeople == null || (shown == Place.GroupSetAnswer && toolGroup == null)) { LaunchedEffect(Unit) { back() }; return }
            val inFilter = toolPeople.filter { it.first.id in filteredIds.orEmpty() && (toolGroup == null || it.first.id in addedIds) }
            androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.members.LocalToolWords provides mv.mns.ngo.ui.members.ToolWords.GROUP) {
                when (shown) {
                    Place.GroupFilter -> {
                        BackHandler(onBack = back)
                        mv.mns.ngo.ui.members.MemberFilterPage(stringResource(R.string.group_tools_filter_heading, g.name), toolForm, toolForm.inUse, groupFilter,
                            count = { f -> toolPeople.count { (p, a) -> f.matches(toolForm, p, a, today) } },
                            choicesFor = ::toolChoices,
                            onDone = { groupFilters = groupFilters + (g.id to it); back() },
                            onCancel = back)
                    }
                    Place.GroupSetAnswer -> mv.mns.ngo.ui.members.SetAnswerScreen(toolForm, inFilter, busy, setResult,
                        onApply = { updates ->
                            busy = true
                            setResult = null
                            scope.launch {
                                var done = 0
                                val refused = mutableListOf<mv.mns.ngo.data.ImportProblem>()
                                // Each person saved as a change by hand: their other answers stay, the history says it.
                                updates.forEach { u ->
                                    when (val r = questions.save(orgId, u.person.id, u.person.name, form, listOf(g.id), u.before + u.changes,
                                        sensitiveToo = false, agreedOn = "", actor = actor)) {
                                        ActionResult.Done -> done++
                                        is ActionResult.Problem -> refused += mv.mns.ngo.data.ImportProblem(u.line, r.message, r.args)
                                    }
                                }
                                setResult = mv.mns.ngo.data.ImportResult(done, refused, null)
                                busy = false
                            }
                        },
                        onBack = back)
                    else -> {
                        BackHandler(enabled = !busy, onBack = back)
                        val key = "$orgId/${g.id}"
                        val file = stringResource(R.string.group_tools_export_file, membership.name.orEmpty(), g.name).trim()
                        mv.mns.ngo.ui.members.ExportScreen(toolForm, toolPeople, groupFilter,
                            start = remember { exporter.start(key) },
                            quick = remember(exporter.notice) { exporter.quick(key) },
                            busy = busy, notice = exporter.notice, choicesFor = ::toolChoices,
                            onExport = { choice, rows, share ->
                                scope.launch { source.recordExport(orgId, actor, g.name, rows.size - 1, rows.first()) }
                                exporter.export(key, choice, rows, share, file, g.name)
                            },
                            onSaveQuick = { name, choice -> exporter.saveQuick(key, name, choice) },
                            onBack = back)
                    }
                }
            }
        }

        is Place.One -> {
            val entry = everyone?.firstOrNull { it.id == shown.person }
            // Opened from a "Same person?" page: back there, on the name opened.
            val back = { pairBack?.let { pair -> pairBack = null; go(pair, "open-${shown.person}") } ?: go(Place.Everyone, shown.person) }
            BackHandler(enabled = !busy, onBack = back)
            if (entry == null) {
                // Not loaded yet, or removed by someone else meanwhile.
                LaunchedEffect(everyone) { if (everyone != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else {
                val groups = groupsOf(entry)
                val legacy = entry.roles.fold(emptyMap<String, Any>()) { all, (_, p) -> all + p.values }
                // Every record of theirs, any of which their access may be linked to.
                val ids = (entry.ids + listOfNotNull(entry.member?.id) + entry.roles.map { it.second.id }).distinct()
                PersonScreen(entry, notice, returnTo,
                    money = personMoney(orgId, entry, canSeeFinance),
                    classes = personClasses(orgId, entry, membership.can(Permission.ViewClasses.id) || membership.can(Permission.ManageClasses.id)),
                    groups = personGroups(orgId, entry),
                    activities = personActivities(orgId, entry, canSeeActivities),
                    details = PersonDetails(wholeForm, memberFields(entry) + peopleFields(entry, groups, seesSensitiveAny(groups)),
                        allAnswers(legacy), sensitive?.second.orEmpty(),
                        PeopleAnswers.missing(form, groups, allAnswers(legacy), seesSensitiveAny(groups))
                            .count { f -> entry.member == null || memberForm?.field(f.id) == null }),
                    onDetails = if (editsAny(groups) && (memberFields(entry).isNotEmpty() && PeopleGroups.edits(membership, Everyone.MEMBERS) ||
                        PeopleAnswers.askedOf(form, groups).isNotEmpty())) ({ go(Place.Details(entry.id)) }) else null,
                    onJoin = if (canJoin(entry) && joinable(entry).isNotEmpty()) ({ go(Place.Join(entry.id)) }) else null,
                    likelySame = likelyFor(entry.id).map { it.id to "${it.name} (${groupWords(it)})" },
                    onLikely = { other -> go(Place.SamePair(entry.id, other, from = entry.id)) },
                    byAnswersOf = answerLabels[entry.id].orEmpty(),
                    // A group by answers opens the person in it (owner, 2026-12-05: it had changed the list to that
                    // group, and Back no longer came to the member's page and the list they came from).
                    onOpenGroup = { id -> go(Place.InAnswers(id, entry.id)) },
                    // Opened only by those who manage classes (owner, 2026-12-05); everyone who sees it reads the line.
                    onOpenClass = if (membership.has(mv.mns.ngo.data.Feature.Classes) && membership.can(Permission.ManageClasses.id))
                        ({ id -> onOpenClass(entry.id, id) }) else null,
                    // A finance contact opens in Finance for those who keep contacts there (as it did before).
                    onOpenContact = if (membership.can(Permission.RecordFinance.id)) ({ id -> onOpenContact(entry.id, id) }) else null,
                    onOpenMember = { entry.member?.let(onOpenMember) },
                    onOpenRole = { r -> go(Place.InRole(r.id, entry.id)) },
                    // Their member record or any of their records in other groups may be the one their access is linked to.
                    onMessage = (personChat?.offer(ids) as? mv.mns.ngo.ui.messages.ChatReach.Offer.Write)
                        ?.let { w -> { go(Place.Chat(entry.id, w.email, w.name)) } },
                    messageNote = mv.mns.ngo.ui.messages.offerNote(personChat?.offer(ids), entry.name),
                    onBack = back)
            }
        }

        is Place.Chat -> {
            val open = personChat?.open ?: return
            open(shown.email, shown.name) { go(Place.One(shown.person), focus = "message") }
        }

        is Place.InAnswers -> {
            val entry = everyone?.firstOrNull { it.id == shown.person }
            val g = shownAnswerGroups.firstOrNull { it.id == shown.group }
            val back = { go(Place.One(shown.person), "by-answers-${shown.group}") }
            BackHandler(onBack = back)
            if (entry == null || g == null) {
                LaunchedEffect(everyone) { if (everyone != null) back() }
            } else {
                val legacy = entry.roles.fold(emptyMap<String, Any>()) { all, (_, p) -> all + p.values }
                val label = answerLabels[entry.id].orEmpty().firstOrNull { it.first == g.id }?.second ?: g.name
                // The group's name as its list is named: the group it fills, or its own.
                val listName = if (g.into.isEmpty()) g.name else roles.firstOrNull { it.id == g.into }?.name ?: g.name
                val values = allAnswers(legacy)
                // Their whole record, as their own page shows it (owner, 2026-12-06: one person, the same from any group).
                // Only the questions of the group it is taken from left "blind peoples" (taken from everyone) empty.
                val base = g.into.ifEmpty { g.base }
                val theirGroups = groupsOf(entry)
                val asked = memberFields(entry) + peopleFields(entry, theirGroups, seesSensitiveAny(theirGroups))
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                // Why they are in it, only for those who set the group up or change its people (not for everyone who looks).
                val why = if (canSetUp || PeopleGroups.edits(membership, base)) g.filter.conditions.mapNotNull { c -> wholeForm.field(c.field) }.distinctBy { it.id }
                    else emptyList()
                val rows = buildList {
                    add(ClassicRow.Line("in", label))
                    val shownFields = asked.distinctBy { it.id }.filter { wholeForm.shows(it, values) }
                    if (shownFields.isNotEmpty()) {
                        add(ClassicRow.Heading("h-details", stringResource(R.string.people_details_heading)))
                        addAll(mv.mns.ngo.ui.members.detailRows(wholeForm, shownFields, values) { runCatching { uriHandler.openUri(it) } })
                    }
                    if (why.isNotEmpty()) {
                        add(ClassicRow.Heading("h-why", stringResource(R.string.people_by_answers_why)))
                        addAll(mv.mns.ngo.ui.members.detailRows(wholeForm, why, values) { runCatching { uriHandler.openUri(it) } }
                            .map { r -> if (r is ClassicRow.Item) r.copy(id = "why-" + r.id) else r })
                    }
                    add(ClassicRow.Action("list", stringResource(R.string.people_by_answers_list, listName)) {
                        chosenGroup = g.into.ifEmpty { g.id }; onlyMissing = false; go(Place.Everyone, entry.id)
                    })
                    add(ClassicRow.Action("back", stringResource(R.string.people_back_to_person), onClick = back))
                }
                ClassicPage(top = { Heading(entry.name) }, rows = rows)
            }
        }

        is Place.Details -> {
            val entry = everyone?.firstOrNull { it.id == shown.person }
            val back = { go(Place.One(shown.person), "details") }
            BackHandler(enabled = !busy, onBack = back)
            if (entry == null) {
                LaunchedEffect(everyone) { if (everyone != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else {
                val groups = groupsOf(entry).filter { PeopleGroups.edits(membership, it) }
                val withSensitive = seesSensitiveAny(groups)
                val legacy = entry.roles.fold(emptyMap<String, Any>()) { all, (_, p) -> all + p.values }
                // A member's own questions are changed here too, saved to their member record as Members saves it.
                val member = entry.member?.takeIf { Everyone.MEMBERS in groups && canSeeMemberDetails }
                val ownFields = if (member != null) memberForm?.inUse.orEmpty() else emptyList()
                val memberIds = ownFields.map { it.id }.toSet()
                key(entry.id, sensitive != null || !withSensitive) {
                    PersonEditScreen(
                        title = entry.name, form = wholeForm,
                        asked = ownFields + peopleFields(entry, groups, withSensitive),
                        start = allAnswers(legacy), agreedOn = sensitive?.second.orEmpty(), busy = busy, notice = notice,
                        taken = takenFrom(entry.id),
                        onSave = { values, agreed ->
                            run(R.string.access_saved, {
                                val mf = memberForm
                                val own = if (member != null && mf != null) {
                                    val d = people.details(orgId, member).getOrElse { return@run ActionResult.Problem(messageForDatabaseError(it)) }
                                    people.save(orgId, mf, member, d.values, member.name, member.current, d.values + values.filterKeys { it in memberIds },
                                        members.orEmpty(), actor)
                                } else ActionResult.Done
                                if (own != ActionResult.Done) own
                                else questions.save(orgId, entry.id, entry.name, form, groups, values.filterKeys { it !in memberIds }, withSensitive, agreed, actor)
                            }) {
                                place = Place.One(entry.id); returnTo = "details"
                            }
                        },
                        onCancel = back)
                }
            }
        }

        is Place.Join -> {
            val entry = everyone?.firstOrNull { it.id == shown.person }
            val back = { go(Place.One(shown.person), "join") }
            BackHandler(enabled = !busy, onBack = back)
            if (entry == null) {
                LaunchedEffect(everyone) { if (everyone != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else {
                // The same name first, then everyone else this person may join, each said with what they belong to.
                // Those whose names are written alike first, said so; then everyone else this person may join.
                val alike = likelyFor(entry.id).map { it.id }.toSet()
                val others = joinable(entry).sortedBy { if (it.id in alike) 0 else 1 }
                val likelyWord = stringResource(R.string.people_likely_same)
                val options = others.map { it.id to (if (it.id in alike) "$likelyWord: " else "") + "${it.name} (${told(it)})" }
                // The pair page: each opened to check, the name chosen, then joined.
                ChoicePage(title = stringResource(R.string.people_join_which, entry.name), options = options, selected = null, noneLabel = null,
                    onPick = { id -> go(Place.SamePair(entry.id, id, from = entry.id)) }, onCancel = back)
            }
        }

        is Place.KeepFilter -> {
            val back = { go(Place.Everyone, "tools-keep") }
            BackHandler(enabled = !busy, onBack = back)
            val base = visible.firstOrNull { it.id == shown.base }
            val f = groupFilters[shown.base]
            if (base == null || f == null || toolForm == null) { LaunchedEffect(Unit) { back() }; return }
            mv.mns.ngo.ui.members.KeepAnswerGroupScreen(base.name, mv.mns.ngo.ui.members.filterSummary(f, toolForm), busy, notice,
                onKeep = { name ->
                    // The same name again over the same group changes that group's rule; otherwise it is a new one.
                    val same = answerGroups.firstOrNull { it.base == base.id && it.name.trim().equals(name.trim(), ignoreCase = true) }
                    mv.mns.ngo.data.AnswerGroup.nameProblem(name, answerGroups.filter { it.id != same?.id }, roles.map { it.name }, null)
                        ?.let { problem -> notice = Notice(problem) }
                        ?: run(R.string.people_kept_filter, {
                            answerGroupsSource.keep(orgId, answerGroups, mv.mns.ngo.data.AnswerGroup(same?.id ?: mv.mns.ngo.data.AnswerGroup.newId(), name.trim(), base.id, f), actor)
                        }) { place = Place.Everyone; returnTo = "tools-keep" }
                },
                onCancel = back)
        }

        is Place.ByAnswersSetup -> {
            val kept = answerGroups.firstOrNull { it.id == shown.id }
            // The group as being set up: kept until saved or left, so choosing its answers does not lose the name.
            val g = answerDraft?.takeIf { it.id == shown.id } ?: kept ?: mv.mns.ngo.data.AnswerGroup(shown.id, "", Everyone.ALL, mv.mns.ngo.data.MemberFilter())
            val home = answerHome
            val back = {
                answerDraft = null; answerHome = null
                if (home != null) go(Place.RoleSetup(home), if (kept != null) shown.id else "rule-add") else go(Place.Setup, if (kept != null) shown.id else "by-answers-add")
            }
            BackHandler(enabled = !busy, onBack = back)
            val bases = buildList {
                add(Everyone.ALL to stringResource(R.string.people_by_answers_from_everyone))
                if (canListMembers) add(Everyone.MEMBERS to membersName)
                visible.forEach { add(it.id to it.name) }
            }
            val baseForm = baseForm(g.base)
            mv.mns.ngo.ui.members.AnswerGroupSetupScreen(g, kept != null, bases, mv.mns.ngo.ui.members.filterSummary(g.filter, baseForm),
                remember(g.filter, g.base, baseForm, candidates) {
                    if (g.filter.conditions.isEmpty()) null else mv.mns.ngo.data.AnswerGroup.ids(g, baseForm, baseCandidates(g.base), Conditions.today()).size
                },
                busy, notice,
                // A group added to by hand can also take people in by these answers.
                into = listOf("" to stringResource(R.string.people_by_answers_own_group)) +
                    visible.filter { !it.id.startsWith("@") && it.id !in mv.mns.ngo.data.BuiltInGroups.IDS }.map { it.id to it.name },
                intoName = roles.firstOrNull { it.id == g.into }?.name,
                onChange = { answerDraft = it },
                onRule = { answerDraft = it; go(Place.ByAnswersRule(g.id)) },
                onSave = { draft ->
                    when {
                        draft.filter.conditions.isEmpty() -> notice = Notice(R.string.people_by_answers_no_rule)
                        // Bringing people into a group needs no name of its own: it is that group.
                        else -> (if (draft.into.isEmpty()) mv.mns.ngo.data.AnswerGroup.nameProblem(draft.name, answerGroups, roles.map { it.name }, draft.id) else null)
                            ?.let { notice = Notice(it) }
                            ?: run(R.string.access_saved, { answerGroupsSource.keep(orgId, answerGroups, draft.copy(name = if (draft.into.isEmpty()) draft.name.trim() else ""), actor) }) {
                                answerDraft = null; answerHome = null
                                place = if (home != null) Place.RoleSetup(home) else Place.Setup; returnTo = draft.id
                            }
                    }
                },
                onRemove = { run(R.string.people_by_answers_removed, { answerGroupsSource.remove(orgId, answerGroups, g, actor) }) {
                    answerDraft = null; answerHome = null; place = if (home != null) Place.RoleSetup(home) else Place.Setup; returnTo = null } },
                onBack = back)
        }

        is Place.ByAnswersRule -> {
            val g = answerDraft?.takeIf { it.id == shown.id }
            val back = { go(Place.ByAnswersSetup(shown.id), "rule") }
            BackHandler(onBack = back)
            if (g == null) { LaunchedEffect(Unit) { back() }; return }
            val ruleForm = baseForm(g.base)
            val inBase = baseCandidates(g.base)
            val heading = roles.firstOrNull { it.id == g.into }?.name?.takeIf { g.name.isBlank() } ?: g.name.ifBlank { stringResource(R.string.people_by_answers_heading) }
            // Said of people, unless the group is taken from members only.
            androidx.compose.runtime.CompositionLocalProvider(mv.mns.ngo.ui.members.LocalToolWords provides
                if (g.base == Everyone.MEMBERS) mv.mns.ngo.ui.members.ToolWords() else mv.mns.ngo.ui.members.ToolWords.GROUP) {
                mv.mns.ngo.ui.members.MemberFilterPage(stringResource(R.string.people_by_answers_rule_heading, heading),
                    ruleForm, ruleForm.inUse, g.filter,
                    count = { f -> inBase.count { (p, a) -> f.matches(ruleForm, p, a, today) } },
                    choicesFor = { field -> (field.choices + field.choiceGroups.values.flatten()).distinct().map { it to field.shownChoice(it) } },
                    onDone = { answerDraft = g.copy(filter = it); back() },
                    onCancel = back)
            }
        }

        Place.Twice -> {
            val back = { go(Place.Everyone, "twice") }
            BackHandler(enabled = !busy, onBack = back)
            TwiceScreen(likely.map { (a, b) -> Triple(a.id, b.id, stringResource(R.string.people_twice_pair, "${a.name} (${groupWords(a)})", "${b.name} (${groupWords(b)})")) },
                notice, returnTo, onOpen = { a, b -> go(Place.SamePair(a, b), LikelySame.key(a, b)) }, onBack = back)
        }

        is Place.SamePair -> {
            val a = everyone?.firstOrNull { it.id == shown.person }
            val b = everyone?.firstOrNull { it.id == shown.other }
            val fromMembers = startPair == shown.person to shown.other
            val back = {
                when {
                    fromMembers -> onBack()
                    shown.from != null -> go(Place.One(shown.from), "same-${shown.other}")
                    else -> go(Place.Twice, LikelySame.key(shown.person, shown.other))
                }
            }
            BackHandler(enabled = !busy, onBack = back)
            // A member just added is read a moment after: wait for them rather than say they were removed.
            if (fromMembers && (a == null || b == null)) {
                StatusText(stringResource(R.string.working), isError = false, Modifier.padding(16.dp))
            } else if (a == null || b == null) {
                LaunchedEffect(everyone) { if (everyone != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else {
                // A member is always the one kept; otherwise the record this was opened from.
                val (from, into) = if (a.member != null) b to a else a to b
                // Its name first; the other spelling may be the right one.
                val names = listOf(into.name.trim(), from.name.trim()).filter { it.isNotEmpty() }.distinct()
                var kept by remember(shown) { mutableStateOf(names.first()) }
                val left = {
                    when {
                        fromMembers -> onBack()
                        shown.from != null -> { place = Place.One(into.id); returnTo = null }
                        else -> { place = Place.Twice; returnTo = null }
                    }
                }
                SamePairScreen(a, b, names, kept, busy, notice, returnTo, canJoin(a) && canJoin(b), mapOf(a.id to told(a), b.id to told(b)),
                    onOpen = { id -> pairBack = shown; go(Place.One(id)) },
                    onName = { kept = it },
                    onJoin = { run(R.string.people_joined, { joinKeeping(from, into, kept) }) { left() } },
                    onApart = { run(R.string.people_said_apart, { joiner.sayApart(orgId, a, b, actor) }) { left() } },
                    onBack = back)
            }
        }

        is Place.InRole -> {
            val person = rolePeople?.get(shown.role)?.firstOrNull { it.id == shown.person }
            val back = { go(Place.One(shown.person), shown.role) }
            BackHandler(enabled = !busy, onBack = back)
            if (person == null) {
                LaunchedEffect(rolePeople) { if (rolePeople != null && !busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
            } else RolePersonScreen(role!!, person, membership.editsRole(role), busy, notice,
                // The person's details asked of this group, whoever's question it is (owner, 2026-12-05).
                details = everyone?.firstOrNull { it.id == shown.person }?.let { e ->
                    val legacy = e.roles.fold(emptyMap<String, Any>()) { all, (_, p) -> all + p.values }
                    Triple(wholeForm, PeopleAnswers.askedFor(form, listOf(role.id)).filter { !it.sensitive || seesSensitiveAny(listOf(role.id)) }, allAnswers(legacy))
                },
                onDetails = everyone?.firstOrNull { it.id == shown.person }?.takeIf { membership.editsRole(role) }?.let { e -> { go(Place.Details(e.id)) } },
                onEdit = { go(Place.Edit(shown.role, person.id)) },
                onDelete = { run(R.string.roles_person_deleted, { source.delete(orgId, role, person, actor) }) { returnTo = null; place = Place.Everyone } },
                onBack = back)
        }

        is Place.Edit -> {
            val existing = shown.person?.let { id -> rolePeople?.get(shown.role)?.firstOrNull { it.id == id } }
            // Removed by someone else while being changed: never saved again as someone new.
            if (shown.person != null && existing == null) {
                LaunchedEffect(rolePeople) { if (!busy) { place = Place.Everyone; notice = Notice(R.string.removed_elsewhere, isError = false) } }
                return
            }
            val back = { if (shown.person != null) go(Place.InRole(shown.role, shown.person)) else go(Place.Everyone) }
            BackHandler(enabled = !busy, onBack = back)
            // Someone new is asked the role's questions with their name; changing their place in the role asks only that.
            val groups = listOf(shown.role) + listOfNotNull(Everyone.MEMBERS.takeIf { shown.member != null })
            val withSensitive = PeopleGroups.seesSensitive(membership, shown.role)
            val asked = if (existing == null) PeopleAnswers.askedFor(form, listOf(shown.role)).filter { !it.sensitive || withSensitive } else emptyList()
            key(sensitive != null || !withSensitive || existing != null) {
                RolePersonEditScreen(role!!, form, asked, existing, shown.member, busy, notice,
                    start = if (shown.member != null) startAnswers(emptyMap()) else emptyMap(),
                    taken = if (existing == null) takenFrom(shown.member?.id) else emptyMap(),
                    otherNames = rolePeople?.get(shown.role).orEmpty().filter { it.id != shown.person }.map { it.name },
                    // Everyone already in People (members and every other group), to choose as the person added
                    // (owner, 2026-12-03: one Add; the same person in two groups, no copy).
                    // A built-in group (Guests, Paid or paying, Students) holds those who are not members: a member is
                    // recorded there as a member by its own area.
                    elsewhere = if (existing != null) emptyList() else everyone.orEmpty().filter { e -> e.roles.none { it.first.id == shown.role } &&
                        !(e.member != null && shown.role in mv.mns.ngo.data.BuiltInGroups.IDS) }
                        .map { e -> SameCandidate(e.id, e.name, told(e), e.member != null) },
                    onSave = { name, current, since, until, values, same, agreed ->
                        val joined = shown.member?.id ?: same?.id
                        val id = existing?.id ?: joined ?: source.newId(orgId)
                        val isMember = shown.member != null || same?.member == true
                        run(if (existing == null) R.string.roles_person_added else R.string.access_saved, {
                            val saved = source.save(orgId, role, existing, id, name, current, since, until, actor, isMember)
                            when {
                                saved != ActionResult.Done || existing != null -> saved
                                else -> {
                                    // Someone already kept elsewhere: this role now sees their details too.
                                    if (joined != null) questions.join(orgId, id, role.id, actor)
                                    if (asked.isEmpty()) saved
                                    else questions.save(orgId, id, name, form, listOf(role.id) + listOfNotNull(Everyone.MEMBERS.takeIf { isMember }),
                                        values, withSensitive, agreed, actor)
                                }
                            }
                        }) {
                            place = if (existing != null) Place.InRole(shown.role, existing.id) else Place.Everyone
                            returnTo = existing?.id ?: joined
                        }
                    },
                    onCancel = back)
            }
        }

        Place.Setup -> {
            BackHandler(enabled = !busy) { go(Place.Everyone, "setup") }
            val openChoices = listOf(Everyone.ALL to stringResource(R.string.people_everyone)) +
                listOf(Everyone.MEMBERS to stringResource(R.string.members_heading)) + roles.filter { it.on }.map { it.id to it.name }
            RolesSetupScreen(roles, busy, notice, returnTo,
                opensOn = opensOn.orEmpty(),
                groups = openChoices,
                onOpensOn = { g -> run(R.string.access_saved, { source.saveOpensOn(orgId, g, openChoices.firstOrNull { it.first == g }?.second.orEmpty(), actor) }) {} },
                onAdd = { name ->
                    val added = PeopleRole(PeopleRole.newId(), name.trim())
                    run(R.string.roles_added, { source.saveRoles(orgId, roles, roles + added, actor) }) { returnTo = added.id; place = Place.RoleSetup(added.id) }
                },
                onOpen = { go(Place.RoleSetup(it.id)) },
                onQuestions = { go(Place.Questions(Everyone.ALL)) },
                answerGroups = answerGroups.filter { g -> g.into.isEmpty() || roles.none { it.id == g.into } }.map { it.id to it.name },
                onAnswerGroup = { answerDraft = null; answerHome = null; go(Place.ByAnswersSetup(it)) },
                onAddAnswerGroup = { answerDraft = null; answerHome = null; go(Place.ByAnswersSetup(mv.mns.ngo.data.AnswerGroup.newId())) },
                onBack = { go(Place.Everyone, "setup") })
        }

        is Place.RoleSetup -> {
            val back = { go(Place.Setup, shown.role) }
            BackHandler(enabled = !busy, onBack = back)
            val baseNames = buildMap { put(Everyone.ALL, stringResource(R.string.people_by_answers_from_everyone)); put(Everyone.MEMBERS, membersName); roles.forEach { put(it.id, it.name) } }
            val rules = answerGroups.filter { it.into == role!!.id }.map { g ->
                val n = worked[g.id]?.ids?.size
                Triple(g.id, mv.mns.ngo.ui.members.filterSummary(g.filter, baseForm(g.base)),
                    stringResource(R.string.people_by_answers_rule_from, baseNames[g.base] ?: g.base) +
                        (n?.let { ". " + pluralStringResource(R.plurals.people_by_answers_now, it, it) } ?: ""))
            }
            RoleSetupScreen(role!!, roles, PeopleAnswers.askedOf(form, listOf(role.id)).size, busy, notice,
                // Built-in groups are filled by their own areas (Activities, Finance), not by answers.
                rules = if (role.id in mv.mns.ngo.data.BuiltInGroups.IDS) null else rules,
                onRule = { id -> answerDraft = null; answerHome = role.id; go(Place.ByAnswersSetup(id)) },
                onAddRule = {
                    val draft = mv.mns.ngo.data.AnswerGroup(mv.mns.ngo.data.AnswerGroup.newId(), "", Everyone.ALL, mv.mns.ngo.data.MemberFilter(), into = role.id)
                    answerDraft = draft; answerHome = role.id; go(Place.ByAnswersSetup(draft.id))
                },
                onRename = { name -> run(R.string.access_saved, { source.saveRoles(orgId, roles, roles.map { if (it.id == role.id) it.copy(name = name.trim()) else it }, actor) }) {} },
                onOn = { on -> run(if (on) R.string.roles_turned_on else R.string.roles_turned_off,
                    { source.saveRoles(orgId, roles, roles.map { if (it.id == role.id) it.copy(on = on) else it }, actor) }) {} },
                onQuestions = { go(Place.Questions(role.id)) },
                // Its list sorted by name or one of its own questions (not sensitive ones: the order would tell).
                sortChoices = PeopleAnswers.askedOf(form, listOf(role.id)).filter { !it.sensitive }.map { it.id to it.shown },
                onSortBy = { by -> run(R.string.access_saved, { source.saveRoles(orgId, roles, roles.map { if (it.id == role.id) it.copy(sortBy = by) else it }, actor) }) {} },
                onBack = back)
        }

        is Place.Questions -> {
            val back = { go(Place.Setup, "questions") }
            BackHandler(enabled = !busy, onBack = back)
            // Questions each role had of its own before (build 183) are taken in once, asked of that role, so none is lost.
            LaunchedEffect(peopleForm.fields.map { it.id }) {
                val earlier = source.earlierRoleQuestions(orgId, roles).filter { f -> peopleForm.field(f.id) == null }
                if (earlier.isNotEmpty()) questions.saveForm(orgId, peopleForm, MemberForm(peopleForm.fields + earlier), actor)
            }
            var focusField by remember { mutableStateOf(returnTo) }
            QuestionsScreen(peopleForm, memberForm, allGroups, shown.group, busy, notice, focusField,
                onGroup = { go(Place.Questions(it)) },
                onField = { field, isMember -> go(Place.Question(shown.group, field?.id, isMember)) },
                onMove = { field, by -> focusField = field.id
                    run(R.string.setup_moved, { questions.saveForm(orgId, peopleForm, QuestionOrder.moved(peopleForm, field.id, by, shown.group), actor) }) {} },
                onMoveMember = { field, by -> focusField = field.id
                    memberForm?.let { mf -> run(R.string.setup_moved, { people.saveForm(orgId, mf, mf.move(field.id, by), actor) }) {} } },
                onBack = back)
        }

        is Place.Question -> {
            val back = { go(Place.Questions(shown.group), shown.field) }
            BackHandler(enabled = !busy, onBack = back)
            val mf = memberForm
            if (shown.members && mf != null) {
                // One of members' own questions: as in Members' set up (shown in the members list, unique answers...).
                FieldEditScreen(
                    form = mf, existing = shown.field?.let { mf.field(it) }, canMoveAnswers = membership.can(Permission.EditPeople.id),
                    busy = busy, notice = notice,
                    // Also asked of other groups, staying members' own (not the built-in ones, filled by their areas).
                    alsoGroups = allGroups.filter { it.first != Everyone.MEMBERS },
                    onSave = { field ->
                        run(R.string.access_saved, { people.saveForm(orgId, mf, mf.withField(field), actor) }) {
                            returnTo = field.id.takeIf { !field.retired }; place = Place.Questions(shown.group)
                        }
                    },
                    onCancel = back)
            } else {
                FieldEditScreen(
                    form = peopleForm, existing = shown.field?.let { peopleForm.field(it) }, canMoveAnswers = false, busy = busy, notice = notice,
                    onSave = { field ->
                        // A new question asked of members only, and not sensitive, is one of members' own: everything
                        // Members does with its questions (the list, filters, unique answers) works with it.
                        val membersOwn = shown.field == null && mf != null && field.askedOf == listOf(Everyone.MEMBERS) && !field.sensitive
                        run(R.string.access_saved, {
                            if (membersOwn) people.saveForm(orgId, mf!!, mf.withField(field.copy(askedOf = emptyList(), requiredOf = emptyList())), actor)
                            else questions.saveForm(orgId, peopleForm, peopleForm.withField(field), actor)
                        }) {
                            returnTo = field.id.takeIf { !field.retired }; place = Place.Questions(shown.group)
                        }
                    },
                    onCancel = back,
                    forMembers = false,
                    requiredHelp = R.string.field_required_person,
                    askGroups = allGroups,
                    startGroups = listOf(shown.group).filter { g -> allGroups.any { it.first == g } },
                    offerSensitive = true,
                    // Paid or paying: a question for a person (an ID card) or for a shop or company (a registration number).
                    fixed = listOf(mv.mns.ngo.data.FixedCondition(mv.mns.ngo.data.FixedCondition.PAYEE_KIND, stringResource(R.string.payee_kind_condition), listOf(
                        mv.mns.ngo.data.FixedCondition.PERSON to stringResource(R.string.payee_kind_person),
                        mv.mns.ngo.data.FixedCondition.COMPANY to stringResource(R.string.payee_kind_company)))))
            }
        }
    }
}

/** Moving one of People's questions while the list shows one group: it changes places with the next one shown. */
internal object QuestionOrder {
    fun moved(form: MemberForm, id: String, by: Int, group: String): MemberForm {
        val shown = form.inUse.filter { group == Everyone.ALL || group in it.askedOf }
        val at = shown.indexOfFirst { it.id == id }
        val other = shown.getOrNull(at + by) ?: return form
        val fields = form.fields.toMutableList()
        val i = fields.indexOfFirst { it.id == id }
        val j = fields.indexOfFirst { it.id == other.id }
        fields[i] = fields[j].also { fields[j] = fields[i] }
        return MemberForm(fields)
    }
}

/**
 * Everyone the organisation keeps that this person may see, each once, with a filter (Everyone, Members, each role)
 * and a search: who is in the group now first, then who left or stopped. Adding is offered while a role is chosen.
 */
/**
 * People's choice of group ("Show"), each group with how many are in it now; null when there is only one to show.
 * Shared by People's own list and by the members' list when Members is chosen.
 */
@Composable
internal fun groupChoice(all: kotlin.collections.List<EveryoneEntry>, canListMembers: Boolean, roles: kotlin.collections.List<PeopleRole>,
                         byAnswers: Map<String, ByAnswers>, alsoIn: Map<String, kotlin.collections.List<ByAnswers>>, group: String,
                         onGroup: (String) -> Unit): ClassicRow.Choice? {
    val options = buildList {
        add(Everyone.ALL to stringResource(R.string.people_all_count, all.count { it.currentIn(Everyone.ALL) }))
        if (canListMembers) add(Everyone.MEMBERS to stringResource(R.string.people_members_count, all.count { it.currentIn(Everyone.MEMBERS) }))
        roles.forEach { r -> add(r.id to stringResource(R.string.people_role_count, r.name, all.count { e ->
            e.currentIn(r.id) || (!e.inGroup(r.id) && alsoIn[r.id].orEmpty().any { e.id in it.ids }) })) }
        byAnswers.forEach { (id, g) -> add(id to stringResource(R.string.people_by_answers_count, g.name, all.count { it.id in g.ids })) }
    }
    return if (options.size > 1) ClassicRow.Choice("group", stringResource(R.string.people_show), options, group, onGroup) else null
}

@Composable
internal fun EveryoneScreen(
    everyone: kotlin.collections.List<EveryoneEntry>?,
    problem: Int?,
    roles: kotlin.collections.List<PeopleRole>,
    canListMembers: Boolean,
    group: String,
    onGroup: (String) -> Unit,
    canSetUp: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: (() -> Unit)?,
    onOpen: (EveryoneEntry) -> Unit,
    /** Opens the members' waiting applications, for those who approve them; null: not offered. */
    onOpenMembers: ((String) -> Unit)? = null,
    /** New members waiting for approval, shown first whatever group is chosen; 0 for none or for those who do not approve. */
    applicationsWaiting: Int = 0,
    onSetUp: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    /** How many in the chosen group have required answers missing; null when not known (no group, nothing required). */
    missing: Int? = null,
    onlyMissing: Boolean = false,
    onOnlyMissing: (Boolean) -> Unit = {},
    /** The group's filter in words ("Everyone. Island: Hithadhoo"), offered while a group of People is shown; null: none. */
    filterLine: String? = null,
    onFilter: () -> Unit = {},
    /** Whether someone in the group passes its filter. */
    matches: (EveryoneEntry) -> Boolean = { true },
    /** One answer for everyone shown, and exporting them, for those who change the group; null: not offered. */
    onSetAnswer: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    /** How many pairs of records may be one person (names written alike), for those who may join them; 0: not said. */
    twice: Int = 0,
    onTwice: () -> Unit = {},
    /** Groups that fill themselves from answers, offered in Show with the others (id to what People shows of them). */
    byAnswers: Map<String, ByAnswers> = emptyMap(),
    /** Keeps the filter of the group shown as a group by answers; null: not offered. */
    onKeepFilter: (() -> Unit)? = null,
    /** People brought into a hand-made group by answers (group id to who), besides those added to it. */
    alsoIn: Map<String, kotlin.collections.List<ByAnswers>> = emptyMap(),
    /**
     * What the list is sorted by besides the name (owner, 2026-12-03: the members' set-up "sort by" did nothing here):
     * each one's answer, and the question's name to say it; null: by name.
     */
    sortedBy: Pair<String, (EveryoneEntry) -> Any?>? = null,
    /** Groups by answers each person is in, said with their groups (owner, 2026-12-03: "how do we know"). */
    answerGroupsOf: (EveryoneEntry) -> kotlin.collections.List<String> = { emptyList() }
) {
    var query by rememberSaveable { mutableStateOf("") }
    val openLabel = stringResource(R.string.org_open)
    val role = roles.firstOrNull { it.id == group }
    // A group by answers: its people are worked out from the answers, and each one its answers bring in is in it now.
    // Each group keeps its own now and before (owner, 2026-12-05: someone who left the members is still blind; being
    // a former member says nothing of another group). Whom its answers look at, current or former, is its own set-up.
    val answers = byAnswers[group]
    val also = alsoIn[group].orEmpty()
    fun inIt(e: EveryoneEntry) = answers?.let { e.id in it.ids } ?: (e.inGroup(group) || also.any { e.id in it.ids })
    // Added by hand: as in the group (since, until); brought in by answers: in it now.
    fun currentIn(e: EveryoneEntry) = when {
        answers != null -> true
        e.inGroup(group) -> e.currentIn(group)
        else -> also.any { e.id in it.ids }
    }
    val wholeGroup = everyone.orEmpty().filter(::inIt)
    val inGroup = wholeGroup.filter(matches)
    val found = Everyone.matching(inGroup, query).let { list ->
        sortedBy?.second?.let { key -> list.sortedWith(Comparator<EveryoneEntry> { a, b -> mv.mns.ngo.data.FieldInput.compare(key(a), key(b)) }
            .thenBy { it.name.lowercase() }) } ?: list
    }
    val now = found.filter(::currentIn)
    val before = found.filter { !currentIn(it) }
    @Composable
    fun row(entry: EveryoneEntry) = ClassicRow.Item(entry.id, entry.name,
        detail = (listOf(groupWords(entry)) + answerGroupsOf(entry)).filter { it.isNotEmpty() }.joinToString("; ").ifEmpty { null },
        clickLabel = openLabel) { onOpen(entry) }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (applicationsWaiting > 0 && onOpenMembers != null) add(ClassicRow.Action("members-${mv.mns.ngo.ui.members.START_APPLICATIONS}",
            pluralStringResource(R.plurals.applications_waiting, applicationsWaiting, applicationsWaiting), ClassicRow.FILLED) {
            onOpenMembers(mv.mns.ngo.ui.members.START_APPLICATIONS) })
        if (twice > 0) add(ClassicRow.Action("twice", pluralStringResource(R.plurals.people_twice_count, twice, twice), onClick = onTwice))
        when {
            problem != null -> {
                add(ClassicRow.Line("problem", stringResource(problem), error = true, live = true))
                add(ClassicRow.Action("retry", stringResource(R.string.check_again), ClassicRow.FILLED, onClick = onReload))
            }
            everyone == null -> add(ClassicRow.Line("working", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            else -> {
                groupChoice(everyone, canListMembers, roles, byAnswers, alsoIn, group, onGroup)?.let { add(it) }
                sortedBy?.let { (by, _) -> add(ClassicRow.Line("sorted", stringResource(R.string.people_sorted_by, by))) }
                // Who still has required answers missing in this group, to complete their details.
                if (missing != null) add(ClassicRow.Toggle("missing", stringResource(R.string.people_only_missing),
                    pluralStringResource(R.plurals.people_missing_count, missing, missing), onlyMissing, onChange = onOnlyMissing))
                // The group's tools, the same as members': filter, one answer for those shown, export.
                if (filterLine != null && wholeGroup.isNotEmpty()) {
                    add(ClassicRow.Action("tools-filter", stringResource(R.string.group_tools_filter, filterLine), dropDown = true, onClick = onFilter))
                    // Those shown include those no longer in it (owner, 2026-12-05: "103" beside "Now, 99" looked wrong): said.
                    val formerShown = inGroup.count { !currentIn(it) }
                    val both = if (formerShown > 0 && formerShown < inGroup.size) " " + stringResource(R.string.group_tools_now_before, inGroup.size - formerShown, formerShown) else ""
                    if (onSetAnswer != null && inGroup.isNotEmpty()) add(ClassicRow.Action("tools-set",
                        pluralStringResource(R.plurals.group_tools_set_open, inGroup.size, inGroup.size) + both, onClick = onSetAnswer))
                    if (onExport != null && inGroup.isNotEmpty()) add(ClassicRow.Action("tools-export",
                        pluralStringResource(R.plurals.group_tools_export_open, inGroup.size, inGroup.size) + both, onClick = onExport))
                    if (onKeepFilter != null) add(ClassicRow.Action("tools-keep", stringResource(R.string.people_keep_filter), onClick = onKeepFilter))
                }
                when {
                    wholeGroup.isNotEmpty() && inGroup.isEmpty() -> add(ClassicRow.Line("none", stringResource(R.string.group_tools_none_match), live = true, tone = ClassicRow.EMPTY))
                    inGroup.isEmpty() -> add(ClassicRow.Line("none", when {
                        role != null -> stringResource(R.string.roles_people_none, role.name)
                        roles.isEmpty() && canSetUp -> stringResource(R.string.roles_none_setup)
                        else -> stringResource(R.string.people_none)
                    }, tone = ClassicRow.EMPTY))
                    query.isNotBlank() -> add(ClassicRow.Line("found", if (found.isEmpty()) stringResource(R.string.members_no_match)
                        else stringResource(R.string.members_found, found.size), live = true))
                }
                if (now.isNotEmpty()) {
                    add(ClassicRow.Heading("h-now", stringResource(R.string.roles_current_count, now.size)))
                    now.forEach { add(row(it)) }
                }
                if (before.isNotEmpty()) {
                    add(ClassicRow.Heading("h-before", stringResource(R.string.roles_former_count, before.size)))
                    before.forEach { add(row(it)) }
                }
            }
        }
        add(ClassicRow.Action("back", stringResource(R.string.back_to_home), onClick = onBack))
    }
    // Adding to the group shown and setting up stay at the top, out of the list, so a long list never has to be
    // scrolled to reach them (owner, 2026-12-01). Back from set-up returns to its button.
    val setUpFocus = remember { FocusRequester() }
    ClassicPage(top = {
        Heading(stringResource(R.string.people_heading))
        if (onAdd != null && role != null) Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.roles_add_person_to, role.name))
        }
        if (canSetUp) {
            OutlinedButton(onClick = onSetUp, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).focusRequester(setUpFocus)) {
                Text(stringResource(R.string.roles_setup_heading))
            }
            LaunchedEffect(returnTo) { if (returnTo == "setup") runCatching { setUpFocus.requestFocus() } }
        }
        if (!everyone.isNullOrEmpty()) TextInput(query, { query = it }, stringResource(R.string.members_search), kind = InputKind.Words)
    }, rows = rows, focusId = returnTo, findable = false)
}

/**
 * One person in one view: everything they belong to that this person may see (their membership, each role), each
 * opening its own details. Finance, activities and classes join here as they are linked to the same person.
 */
@Composable
internal fun PersonScreen(
    entry: EveryoneEntry,
    notice: Notice?,
    returnTo: String?,
    /** Their money in words (a summary, then each entry), for those who see finance; null: not shown. */
    money: PersonMoney? = null,
    /** The activities they took part in, for those who see activities; null: not shown. */
    activities: PersonActivities? = null,
    /** The classes they teach (true) or learn in, for those who see classes; null: not shown. */
    classes: kotlin.collections.List<Pair<mv.mns.ngo.data.SchoolClass, Boolean>>? = null,
    /** The committees and teams they are or were in, with the meetings they were at. */
    groups: kotlin.collections.List<PersonGroup> = emptyList(),
    /** Their answers to the questions asked of their groups; null when none are asked. */
    details: PersonDetails? = null,
    /** Fills in or changes their details, for those who change one of their groups; null: not offered. */
    onDetails: (() -> Unit)? = null,
    /** Joins this record with another of the same person; null: not offered. */
    onJoin: (() -> Unit)? = null,
    /** Records whose names are written like this one's (id to "Name (groups)"), each offered to check. */
    likelySame: kotlin.collections.List<kotlin.Pair<String, String>> = emptyList(),
    onLikely: (String) -> Unit = {},
    /** Groups filled by answers they are in: id and "Blind peoples, by answers"; each opens its list. */
    byAnswersOf: kotlin.collections.List<Pair<String, String>> = emptyList(),
    onOpenGroup: (String) -> Unit = {},
    /** Opens one of their classes in Classes; null: not offered. */
    onOpenClass: ((String) -> Unit)? = null,
    /** Opens one of their finance contacts in Finance; null: not offered. */
    onOpenContact: ((String) -> Unit)? = null,
    onOpenMember: () -> Unit,
    onOpenRole: (PeopleRole) -> Unit,
    onBack: () -> Unit,
    /** Opens a private chat with them, when this person may start one; null: not offered. */
    onMessage: (() -> Unit)? = null,
    /** Why they cannot be written to from here, when that is so; null: nothing to say. */
    messageNote: String? = null
) {
    var showActivities by rememberSaveable(entry.id) { mutableStateOf(false) }
    var showMoney by rememberSaveable(entry.id) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val rows = buildList {
        // First on their page, as on a profile in Telegram (owner, 2026-12-28).
        onMessage?.let { add(ClassicRow.Action("message", stringResource(R.string.person_send_message), ClassicRow.FILLED, onClick = it)) }
        messageNote?.let { add(ClassicRow.Line("message-note", it)) }
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        // Another record that may be them: said first, to check (join, or say they are different people).
        likelySame.forEach { (id, described) -> add(ClassicRow.Action("same-$id", stringResource(R.string.people_maybe_same, described)) { onLikely(id) }) }
        // Their details first: the answers asked of their groups, what is still missing, and filling them in.
        if (details != null && details.asked.isNotEmpty()) {
            add(ClassicRow.Heading("h-details", stringResource(R.string.people_details_heading)))
            if (details.missing > 0) add(ClassicRow.Line("details-missing", pluralStringResource(R.plurals.people_details_missing, details.missing, details.missing)))
            addAll(detailRows(details.form, details.asked.filter { details.form.shows(it, details.values) }, details.values) { runCatching { uriHandler.openUri(it) } })
            if (details.agreedOn.isNotEmpty()) add(ClassicRow.Line("agreed", stringResource(R.string.people_agreed_on, Dates.shown(details.agreedOn))))
            if (onDetails != null) add(ClassicRow.Action("details", stringResource(if (details.missing > 0) R.string.people_fill_details else R.string.people_change_details),
                ClassicRow.FILLED, onClick = onDetails))
        }
        add(ClassicRow.Heading("h-belongs", stringResource(R.string.people_belongs_heading)))
        entry.member?.let { m ->
            add(ClassicRow.Item("member", when {
                m.current && m.joinedOn.isNotEmpty() -> stringResource(R.string.people_member_since, Dates.shown(m.joinedOn))
                m.current -> stringResource(R.string.people_member)
                m.leftOn.isNotEmpty() -> stringResource(R.string.people_member_left, Dates.shown(m.leftOn))
                else -> stringResource(R.string.people_former_member)
            }, clickLabel = stringResource(R.string.people_open_members), onClick = onOpenMember))
        }
        entry.roles.forEach { (role, person) ->
            add(ClassicRow.Item(role.id, when {
                person.current && person.since.isNotEmpty() -> stringResource(R.string.roles_status_since, role.name, Dates.shown(person.since))
                person.current -> stringResource(R.string.roles_status_current, role.name)
                person.until.isNotEmpty() -> stringResource(R.string.roles_status_until, role.name, Dates.shown(person.until))
                else -> stringResource(R.string.roles_status_former, role.name)
            }, clickLabel = stringResource(R.string.org_open)) { onOpenRole(role) })
        }
        byAnswersOf.forEach { (id, label) -> add(ClassicRow.Item("by-answers-$id", label, clickLabel = stringResource(R.string.org_open)) { onOpenGroup(id) }) }
        entry.contacts.forEach { c ->
            val said = stringResource(R.string.people_contact_line, c.described)
            if (onOpenContact != null) add(ClassicRow.Item("contact-" + c.id, said, clickLabel = stringResource(R.string.org_open)) { onOpenContact(c.id) })
            else add(ClassicRow.Line("contact-" + c.id, said))
        }
        // What they took part in and their money, each a count and a summary first, the list opened with one button.
        if (!classes.isNullOrEmpty()) {
            add(ClassicRow.Heading("h-classes", pluralStringResource(R.plurals.people_classes, classes.size, classes.size)))
            classes.forEach { (c, teaches) ->
                val said = stringResource(if (teaches) R.string.people_class_teaches else R.string.people_class_learns, c.name)
                // Each opens its class (owner, 2026-12-05), when this person can open classes.
                if (onOpenClass != null) add(ClassicRow.Item("class-" + c.id, said, clickLabel = stringResource(R.string.class_open_class)) { onOpenClass(c.id) })
                else add(ClassicRow.Line("class-" + c.id, said))
            }
        }
        if (groups.isNotEmpty()) {
            add(ClassicRow.Heading("h-groups", pluralStringResource(R.plurals.people_groups_in, groups.size, groups.size)))
            groups.forEach { g ->
                add(ClassicRow.Line("group-" + g.groupId, listOfNotNull(
                    when {
                        g.key != null -> stringResource(R.string.people_group_now, g.name)
                        g.to.isEmpty() -> stringResource(R.string.people_group_before_undated, g.name)
                        else -> stringResource(R.string.people_group_before, g.name, mv.mns.ngo.ui.Dates.shown(g.to))
                    },
                    g.attended?.takeIf { it.second > 0 }?.let { (at, of) -> pluralStringResource(R.plurals.people_group_meetings, of, at, of) }).joinToString(", ")))
            }
        }
        if (activities != null) addAll(mv.mns.ngo.ui.activities.memberActivityRows(activities.list, activities.settings, showActivities) { showActivities = it })
        if (money != null && money.entries.isNotEmpty()) {
            add(ClassicRow.Heading("h-money", pluralStringResource(R.plurals.member_money_heading, money.entries.size, money.entries.size)))
            money.summary?.let { add(ClassicRow.Line("money-summary", it)) }
            add(ClassicRow.Action("money-show", stringResource(if (showMoney) R.string.section_hide_entries else R.string.section_show_entries)) {
                showMoney = !showMoney
            })
            if (showMoney) money.entries.forEach { (id, words) -> add(ClassicRow.Line("money-$id", words)) }
        }
        if (onJoin != null) add(ClassicRow.Action("join", stringResource(R.string.people_join), onClick = onJoin))
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(entry.name) }, rows = rows, focusId = returnTo)
}

/** Records that may be one person, each pair said in one line ("Ahmed Ali (Guests) and Ahmed Ali (Paid or paying)"). */
@Composable
internal fun TwiceScreen(
    pairs: kotlin.collections.List<Triple<String, String, String>>,
    notice: Notice?,
    returnTo: String?,
    onOpen: (String, String) -> Unit,
    onBack: () -> Unit
) {
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        add(ClassicRow.Line("intro", stringResource(if (pairs.isEmpty()) R.string.people_twice_none else R.string.people_twice_intro), live = pairs.isEmpty()))
        pairs.forEach { (a, b, words) -> add(ClassicRow.Item(LikelySame.key(a, b), words, clickLabel = openLabel) { onOpen(a, b) }) }
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.people_twice_heading)) }, rows = rows, focusId = returnTo)
}

/** Two records that may be one person: join them (everything recorded under either shows as one), or say they are not. */
/**
 * Two records that may be one person (owner, 2026-12-03: "only by the name, how do I know"): each opens that person's
 * page (their money, activities, groups and answers) to check; joining keeps the name chosen ([names], the kept
 * record's first), or says they are different people.
 */
@Composable
internal fun SamePairScreen(
    first: EveryoneEntry,
    second: EveryoneEntry,
    names: List<String>,
    name: String,
    busy: Boolean,
    notice: Notice?,
    focusId: String?,
    /** Whether this person may join the two (they change every group of both). */
    mayJoin: Boolean,
    /** Each one's member number and groups, to tell them apart. */
    about: Map<String, String> = emptyMap(),
    onOpen: (String) -> Unit,
    onName: (String) -> Unit,
    onJoin: () -> Unit,
    onApart: () -> Unit,
    onBack: () -> Unit
) {
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("body", stringResource(R.string.people_pair_body, first.name, second.name)))
        add(ClassicRow.Heading("h-who", stringResource(R.string.people_pair_check)))
        listOf(first, second).forEach { e -> add(ClassicRow.Item("open-${e.id}", e.name, about[e.id] ?: groupWords(e), openLabel) { onOpen(e.id) }) }
        if (mayJoin) {
            if (names.size > 1) add(ClassicRow.Choice("name", stringResource(R.string.people_pair_name), names.map { it to it }, name) { onName(it) })
            add(ClassicRow.Action("join", stringResource(R.string.people_pair_join), ClassicRow.FILLED, enabled = !busy, onClick = onJoin))
        } else add(ClassicRow.Line("no-join", stringResource(R.string.people_pair_no_join)))
        add(ClassicRow.Action("apart", stringResource(R.string.people_pair_apart), enabled = !busy, onClick = onApart))
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { Heading(stringResource(R.string.people_pair_heading)) }, rows = rows, focusId = focusId)
}

/** One person's place in a role: whether they are still in it and since when, changing it, or removing a mistake. */
@Composable
internal fun RolePersonScreen(
    role: PeopleRole,
    person: RolePerson,
    canEdit: Boolean,
    busy: Boolean,
    notice: Notice?,
    /** Their answers to the questions asked of this group (the form they are read with, the questions, the answers). */
    details: Triple<MemberForm, kotlin.collections.List<FormField>, Map<String, Any>>? = null,
    /** Changes their details (the same page as from their own page); null: not offered. */
    onDetails: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {
    var confirming by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("status", when {
            person.current && person.since.isNotEmpty() -> stringResource(R.string.roles_status_since, role.name, Dates.shown(person.since))
            person.current -> stringResource(R.string.roles_status_current, role.name)
            person.until.isNotEmpty() -> stringResource(R.string.roles_status_until, role.name, Dates.shown(person.until))
            else -> stringResource(R.string.roles_status_former, role.name)
        }))
        details?.let { (f, asked, values) ->
            if (asked.isNotEmpty()) {
                add(ClassicRow.Heading("h-details", stringResource(R.string.roles_details_in, role.name)))
                addAll(detailRows(f, asked.filter { f.shows(it, values) }, values) { runCatching { uriHandler.openUri(it) } })
                if (onDetails != null) add(ClassicRow.Action("details", stringResource(R.string.people_change_details), onClick = onDetails))
            }
        }
        if (canEdit) {
            add(ClassicRow.Action("edit", stringResource(R.string.roles_change), ClassicRow.FILLED, enabled = !busy, onClick = onEdit))
            add(ClassicRow.Action("delete", stringResource(R.string.roles_delete), ClassicRow.DANGER, enabled = !busy) { confirming = true })
        }
        add(ClassicRow.Action("back", stringResource(R.string.roles_back_to, person.name), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = { Heading(person.name) }, rows = rows)
    if (confirming) ConfirmDialog(
        title = stringResource(R.string.roles_delete_title, person.name, role.name),
        body = stringResource(R.string.roles_delete_body, role.name),
        yes = stringResource(R.string.roles_delete_yes),
        no = stringResource(R.string.cancel),
        onYes = { confirming = false; onDelete() },
        onDismiss = { confirming = false })
}

/**
 * Adding a person to a role or changing their place in it: the name (a member's comes from Members and is changed
 * there), when they started, whether they are still in the role and until when; someone new is also asked [asked],
 * the questions asked of the role.
 */
@Composable
internal fun RolePersonEditScreen(
    role: PeopleRole,
    form: MemberForm,
    asked: kotlin.collections.List<FormField>,
    existing: RolePerson?,
    member: Person?,
    busy: Boolean,
    notice: Notice?,
    otherNames: kotlin.collections.List<String>,
    onSave: (name: String, current: Boolean, since: String, until: String, answers: Map<String, Any?>, same: SameCandidate?, agreedOn: String) -> Unit,
    onCancel: () -> Unit,
    /** Everyone else in the register this person may see (members, other roles): someone new with one of their names is asked "Same person?". */
    elsewhere: kotlin.collections.List<SameCandidate> = emptyList(),
    /** Answers already kept (a member being added: their answers to questions also asked of members). */
    start: Map<String, Any> = emptyMap(),
    /** Answers that identify a person already given by someone else (see [PersonFormScreen]). */
    taken: Map<String, Map<String, SameCandidate>> = emptyMap()
) = PersonFormScreen(existing?.name ?: member?.name ?: stringResource(R.string.roles_add_person_to, role.name), role, form, asked,
    existing, member, start, "", busy, notice, otherNames, elsewhere, onSave, onCancel, taken)

/** Filling in or changing one person's details: the questions asked of their groups, sensitive ones with their agreement. */
@Composable
internal fun PersonEditScreen(
    title: String,
    form: MemberForm,
    asked: kotlin.collections.List<FormField>,
    start: Map<String, Any>,
    agreedOn: String,
    busy: Boolean,
    notice: Notice?,
    onSave: (answers: Map<String, Any?>, agreedOn: String) -> Unit,
    onCancel: () -> Unit,
    /** Answers that identify a person already given by someone else (see [PersonFormScreen]). */
    taken: Map<String, Map<String, SameCandidate>> = emptyMap()
) = PersonFormScreen(title, null, form, asked, null, null, start, agreedOn, busy, notice, emptyList(), emptyList(),
    { _, _, _, _, answers, _, agreed -> onSave(answers, agreed) }, onCancel, taken)

/**
 * The one form for a person, for both screens above: with a [role], their name and place in it; without, their
 * details only. Answers are checked as everywhere (required, formats), conditions show and hide questions, long lists
 * open as their own page, and focus returns to the question after choosing.
 */
@Composable
private fun PersonFormScreen(
    title: String,
    role: PeopleRole?,
    form: MemberForm,
    asked: kotlin.collections.List<FormField>,
    existing: RolePerson?,
    member: Person?,
    start: Map<String, Any>,
    startAgreedOn: String,
    busy: Boolean,
    notice: Notice?,
    otherNames: kotlin.collections.List<String>,
    elsewhere: kotlin.collections.List<SameCandidate>,
    onSave: (name: String, current: Boolean, since: String, until: String, answers: Map<String, Any?>, same: SameCandidate?, agreedOn: String) -> Unit,
    onCancel: () -> Unit,
    /**
     * Answers that identify a person (an ID card number) already given by someone else: question id -> (answer as
     * compared -> who). Someone new giving one is asked whether they are that person; otherwise two people can't share it.
     */
    taken: Map<String, Map<String, SameCandidate>> = emptyMap()
) {
    val fromMembers = member != null || existing?.member == true
    var name by rememberSaveable { mutableStateOf(existing?.name ?: member?.name.orEmpty()) }
    var current by rememberSaveable { mutableStateOf(existing?.current ?: true) }
    var since by rememberSaveable { mutableStateOf(existing?.since ?: Conditions.today()) }
    var until by rememberSaveable { mutableStateOf(existing?.until.orEmpty()) }
    val answers = rememberSaveable(saver = answersSaver) {
        mutableStateMapOf<String, Any?>().apply { start.forEach { (id, value) -> put(id, asAnswer(value)) } }
    }
    // Sensitive answers are kept only with the person's agreement, recorded with its date.
    val asksSensitive = asked.any { it.sensitive }
    var agreed by rememberSaveable { mutableStateOf(startAgreedOn.isNotEmpty()) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val errors = remember { mutableStateMapOf<String, Int>() }
    val nameFocus = remember { InputFocus() }
    val focuses = remember { mutableMapOf<String, InputFocus>() }
    var summary by remember { mutableStateOf<Notice?>(null) }
    var confirmedName by rememberSaveable { mutableStateOf<String?>(null) }
    // Someone new with the name of someone already in the register: asked whether they are the same person, never joined by itself.
    var asking by remember { mutableStateOf<kotlin.collections.List<SameCandidate>>(emptyList()) }
    var someoneElse by rememberSaveable { mutableStateOf<String?>(null) }
    // Asked because of an answer that identifies a person (question, and who gave it), not because of the name.
    var askedFor by remember { mutableStateOf<Pair<FormField, SameCandidate>?>(null) }
    var notSame by rememberSaveable { mutableStateOf<String?>(null) }
    // Someone already in People chosen while typing: added to this group as that same person.
    var chosen by remember { mutableStateOf<SameCandidate?>(null) }
    val askFocus = remember { FocusRequester() }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedFrom by remember { mutableStateOf<String?>(null) }
    val pickFocus = remember { FocusRequester() }

    fun answer(field: FormField, value: Any?) {
        answers[field.id] = value
        errors.remove(field.id)
        // A choice the new answer no longer offers (an island of another atoll) is cleared.
        form.inUse.filter { it.choicesFrom != null }.forEach { other ->
            val chosen = answers[other.id] as? String
            if (!chosen.isNullOrEmpty() && chosen !in form.options(other, answers)) answers.remove(other.id)
        }
    }

    /** The date they agreed: as recorded before, or today when ticked now; "" when not agreed. */
    fun agreedDate() = if (asksSensitive && agreed) startAgreedOn.ifEmpty { Conditions.today() } else startAgreedOn.takeIf { !asksSensitive }.orEmpty()

    fun save() {
        nameError = if (role != null) PersonInput.nameProblem(name) else null
        errors.clear()
        val shown = asked.filter { form.shows(it, answers) }
        shown.forEach { field -> FieldInput.problem(field, answers[field.id])?.let { errors[field.id] = it } }
        val sensitiveGiven = shown.any { it.sensitive && answers[it.id].let { v -> v != null && v != "" && v != emptyList<String>() } }
        // The same name as someone already in this role is asked once (two people may share a name).
        val sameName = name.trim().takeIf { !fromMembers && !it.equals(existing?.name, ignoreCase = true) }
            ?.let { typed -> otherNames.firstOrNull { it.trim().equals(typed, ignoreCase = true) } }
        // An answer that identifies a person, already given by someone else.
        val sameAnswer = shown.firstNotNullOfOrNull { f -> f.uniqueValue(answers[f.id])?.let { v -> taken[f.id]?.get(v) }?.let { f to it } }
        val asksWhetherSame = role != null && existing == null && !fromMembers
        when {
            nameError != null -> nameFocus.request()
            errors.isNotEmpty() -> {
                summary = Notice(R.string.member_check_answers)
                shown.firstOrNull { it.id in errors }?.let { focuses[it.id]?.request() }
            }
            sensitiveGiven && !agreed -> summary = Notice(R.string.people_agreement_needed)
            chosen != null -> { summary = null; asking = emptyList(); onSave(chosen!!.name, current, since, until, answers.toMap(), chosen, agreedDate()) }
            // Asked only of someone kept elsewhere; one already in this group can't be added to it again.
            sameAnswer != null && asksWhetherSame && notSame != sameAnswer.second.id && elsewhere.any { it.id == sameAnswer.second.id } -> {
                summary = null; askedFor = sameAnswer; asking = listOf(sameAnswer.second)
            }
            sameAnswer != null -> {
                errors[sameAnswer.first.id] = R.string.field_answer_taken
                summary = Notice(R.string.people_answer_taken, args = listOf(sameAnswer.first.shown, sameAnswer.second.name))
                focuses[sameAnswer.first.id]?.request()
            }
            sameName != null && confirmedName != name.trim() -> {
                confirmedName = name.trim()
                summary = Notice(if (existing == null) R.string.member_same_name_add else R.string.member_same_name_save, args = listOf(sameName))
            }
            asksWhetherSame && someoneElse != SamePeople.simple(name) &&
                SamePeople.alike(elsewhere, name).also { asking = it; askedFor = null }.isNotEmpty() -> summary = null
            else -> { summary = null; asking = emptyList(); onSave(name, current, since, until, answers.toMap(), null, agreedDate()) }
        }
    }

    picking?.let { id -> form.field(id) }?.let { field ->
        val options = if (field.type == FieldType.Country) mv.mns.ngo.ui.Countries.all() else form.options(field, answers).map { it to field.shownChoice(it) }
        BackHandler { pickedFrom = field.id; picking = null }
        ChoicePage(
            title = field.shown,
            options = options,
            selected = answers[field.id] as? String,
            noneLabel = if (field.required) null else stringResource(R.string.field_not_chosen),
            onPick = { answer(field, it.ifEmpty { null }); pickedFrom = field.id; picking = null },
            onCancel = { pickedFrom = field.id; picking = null }
        )
        return
    }

    Page {
        Heading(title)
        if (role != null) {
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (fromMembers) Text(stringResource(R.string.roles_name_from_members, name), style = MaterialTheme.typography.bodyLarge)
                    else TextInput(name, { name = it; nameError = null; chosen = null }, stringResource(R.string.member_name),
                        kind = InputKind.Words, error = nameError?.let { stringResource(it) }, enabled = !busy, focus = nameFocus,
                        help = if (existing == null && elsewhere.isNotEmpty()) stringResource(R.string.people_add_type_help) else null)
                    // Already in People: shown while the name is typed, to choose instead of adding a copy.
                    val picked = chosen
                    if (picked != null) {
                        StatusText(stringResource(R.string.people_add_chosen, picked.described), isError = false)
                        OutlinedButton(onClick = { chosen = null }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.people_add_not_chosen))
                        }
                    } else if (existing == null && SamePeople.simple(name).length >= 2) {
                        val matches = SamePeople.matching(elsewhere, name).take(6)
                        if (matches.isNotEmpty()) {
                            Text(pluralStringResource(R.plurals.people_add_matches, matches.size, matches.size), style = MaterialTheme.typography.bodyLarge)
                            matches.forEach { c ->
                                OutlinedButton(onClick = { chosen = c; name = c.name; nameError = null }, enabled = !busy,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.people_add_choose, c.described)) }
                            }
                        }
                    }
                }
            }
            Section { DateChoice(stringResource(R.string.roles_since, role.name), since.ifEmpty { null }, !busy) { since = it.orEmpty() } }
        }
        asked.filter { form.shows(it, answers) }.forEach { field ->
            Section {
                Column(Modifier.padding(vertical = 8.dp)) {
                    FieldAnswer(
                        field = field,
                        options = form.options(field, answers),
                        value = answers[field.id],
                        error = errors[field.id]?.let { stringResource(it) },
                        enabled = !busy,
                        focus = focuses.getOrPut(field.id) { InputFocus() },
                        pickModifier = if (field.id == pickedFrom) Modifier.focusRequester(pickFocus) else Modifier,
                        onPick = { picking = field.id }
                    ) { answer(field, it) }
                }
            }
        }
        if (asksSensitive) {
            Section {
                CheckRow(stringResource(R.string.people_agreed_title),
                    if (startAgreedOn.isNotEmpty()) stringResource(R.string.people_agreed_on, Dates.shown(startAgreedOn)) else stringResource(R.string.people_agreed_description),
                    agreed, !busy) { agreed = it; summary = null }
            }
        }
        if (role != null && existing != null) {
            Section {
                CheckRow(stringResource(R.string.roles_current_title, role.name), stringResource(R.string.roles_current_description), current, !busy) {
                    current = it
                    if (!it && until.isEmpty()) until = Conditions.today()
                }
                if (!current) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DateChoice(stringResource(R.string.roles_until_label), until.ifEmpty { null }, !busy) { until = it.orEmpty() }
                }
            }
        }
        summary?.let { StatusText(it.spoken(), it.isError, modifier = Modifier.padding(horizontal = 4.dp)) }
        if (asking.isNotEmpty()) {
            // Same person? Each one found with that name, said with what they belong to; or someone else.
            Section {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val why = askedFor
                    StatusText(if (why != null) stringResource(R.string.people_same_answer_question, why.second.name, why.first.shown)
                        else stringResource(R.string.people_same_question, name.trim()), isError = false,
                        modifier = Modifier.focusRequester(askFocus))
                    asking.forEach { c ->
                        Button(onClick = { asking = emptyList(); onSave(c.name, current, since, until, answers.toMap(), c, agreedDate()) }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(stringResource(R.string.people_same_yes, c.described))
                        }
                    }
                    OutlinedButton(onClick = {
                        // Not the same: by the name, asked no more; by an answer that identifies a person, it can't be theirs.
                        if (askedFor != null) notSame = askedFor?.second?.id else someoneElse = SamePeople.simple(name)
                        asking = emptyList(); askedFor = null; save()
                    }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.people_same_no))
                    }
                }
            }
            LaunchedEffect(asking) { runCatching { askFocus.requestFocus() } }
        }
        Button(onClick = { save() }, enabled = !busy && asking.isEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(if (role != null && existing == null) R.string.access_add_button else R.string.access_save_button))
        }
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false)
            notice != null -> StatusText(notice.spoken(), notice.isError)
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.cancel))
        }
    }
    // Back from a choice page: focus returns to the question being answered.
    LaunchedEffect(pickedFrom) { if (pickedFrom != null) runCatching { pickFocus.requestFocus() } }
}

/** The organisation's roles, each opening its own set up, and adding a role. Roles are turned off, never removed. */
@Composable
internal fun RolesSetupScreen(
    roles: kotlin.collections.List<PeopleRole>,
    busy: Boolean,
    notice: Notice?,
    returnTo: String?,
    onAdd: (String) -> Unit,
    onOpen: (PeopleRole) -> Unit,
    onQuestions: () -> Unit,
    onBack: () -> Unit,
    /** The group People opens on ("" everyone), the groups to choose from, and choosing. */
    opensOn: String = "",
    groups: kotlin.collections.List<Pair<String, String>> = emptyList(),
    onOpensOn: (String) -> Unit = {},
    /** Groups that fill themselves from answers (id to name), each opened to rename or remove. */
    answerGroups: kotlin.collections.List<Pair<String, String>> = emptyList(),
    onAnswerGroup: (String) -> Unit = {},
    onAddAnswerGroup: () -> Unit = {}
) {
    var newName by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<Int?>(null) }
    val openLabel = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice.spoken(), notice.isError, live = true))
        }
        add(ClassicRow.Line("intro", stringResource(R.string.roles_setup_intro)))
        add(ClassicRow.Action("questions", stringResource(R.string.people_questions_heading), ClassicRow.FILLED, enabled = !busy, onClick = onQuestions))
        if (groups.size > 1) add(ClassicRow.Choice("opens-on", stringResource(R.string.people_opens_on), groups, opensOn, onOpensOn))
        if (roles.isNotEmpty()) add(ClassicRow.Heading("h-roles", stringResource(R.string.roles_list_heading)))
        roles.forEach { add(ClassicRow.Item(it.id, it.name, stringResource(if (it.on) R.string.roles_in_use else R.string.roles_off), openLabel) { onOpen(it) }) }
        // Groups by answers: made from a group's filter (Show the group, Filter, "Keep this filter as a group").
        add(ClassicRow.Heading("h-by-answers", stringResource(R.string.people_by_answers_heading)))
        add(ClassicRow.Line("by-answers-how", stringResource(R.string.people_by_answers_how)))
        answerGroups.forEach { (id, name) -> add(ClassicRow.Item(id, name, clickLabel = openLabel) { onAnswerGroup(id) }) }
        add(ClassicRow.Action("by-answers-add", stringResource(R.string.people_by_answers_add), enabled = !busy, onClick = onAddAnswerGroup))
        add(ClassicRow.Action("back", stringResource(R.string.roles_back), enabled = !busy, onClick = onBack))
    }
    ClassicPage(top = {
        Heading(stringResource(R.string.roles_setup_heading))
        TextInput(newName, { newName = it; nameError = null }, stringResource(R.string.roles_new_name), kind = InputKind.Words,
            help = stringResource(R.string.roles_new_name_help), error = nameError?.let { stringResource(it) }, enabled = !busy)
        Button(onClick = {
            nameError = PeopleRole.nameProblem(newName, roles, null)
            if (nameError == null) { onAdd(newName); newName = "" }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.roles_add)) }
    }, rows = rows, focusId = returnTo, findable = false)
}

/** One role's set up: its name, whether it is in use, who may see its people, and the questions asked of it. */
@Composable
internal fun RoleSetupScreen(
    role: PeopleRole,
    roles: kotlin.collections.List<PeopleRole>,
    questionCount: Int,
    busy: Boolean,
    notice: Notice?,
    onRename: (String) -> Unit,
    onOn: (Boolean) -> Unit,
    onQuestions: () -> Unit,
    /** The rules bringing people into this group by their answers (id, the answers, whom from and how many); null: none here. */
    rules: kotlin.collections.List<Triple<String, String, String>>? = null,
    onRule: (String) -> Unit = {},
    onAddRule: () -> Unit = {},
    /** The group's questions its list can be sorted by (id to name). */
    sortChoices: kotlin.collections.List<kotlin.Pair<String, String>> = emptyList(),
    onSortBy: (String) -> Unit = {},
    onBack: () -> Unit
) {
    var name by rememberSaveable(role.id) { mutableStateOf(role.name) }
    var nameError by remember { mutableStateOf<Int?>(null) }
    Page {
        Heading(stringResource(R.string.roles_setup_one, role.name))
        when {
            busy -> StatusText(stringResource(R.string.working), isError = false, modifier = Modifier.padding(horizontal = 4.dp))
            notice != null -> StatusText(notice.spoken(), notice.isError, Modifier.padding(horizontal = 4.dp))
        }
        TextInput(name, { name = it; nameError = null }, stringResource(R.string.roles_name), kind = InputKind.Words,
            error = nameError?.let { stringResource(it) }, enabled = !busy)
        OutlinedButton(onClick = {
            nameError = PeopleRole.nameProblem(name, roles, role.id)
            if (nameError == null && name.trim() != role.name) onRename(name)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.roles_rename)) }
        // How its list is sorted (owner, 2026-12-03: "even from any group... sort in any way I want").
        if (sortChoices.isNotEmpty()) DropDownChoice(stringResource(R.string.roles_sort_by),
            listOf("" to stringResource(R.string.member_name)) + sortChoices, role.sortBy, !busy, onSelect = onSortBy)
        Section {
            CheckRow(stringResource(R.string.roles_on_title), stringResource(R.string.roles_on_description), role.on, !busy, onChange = onOn)
        }
        SectionTitle(stringResource(R.string.roles_who_heading))
        Text(stringResource(R.string.roles_who_intro, role.name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        SectionTitle(stringResource(R.string.roles_questions_heading))
        Text(if (questionCount == 0) stringResource(R.string.roles_questions_none)
            else pluralStringResource(R.plurals.roles_questions_count, questionCount, questionCount, role.name),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Button(onClick = onQuestions, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.roles_questions_open, role.name))
        }
        if (rules != null) {
            // Everyone whose answers match shows here too, beside those added by hand (owner, 2026-12-03).
            SectionTitle(stringResource(R.string.roles_by_answers_heading))
            Text(stringResource(R.string.roles_by_answers_intro, role.name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            rules.forEach { (id, words, detail) ->
                OutlinedButton(onClick = { onRule(id) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("$words. $detail")
                }
            }
            OutlinedButton(onClick = onAddRule, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.roles_by_answers_add))
            }
        }
        OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.roles_back_to_setup))
        }
    }
}

/** A person's money as their page says it: the summary line, and each entry's words by id. */
internal data class PersonMoney(val summary: String?, val entries: kotlin.collections.List<Pair<String, String>>)

/** The activities a person took part in, and how the organisation shows activities in lists. */
internal data class PersonActivities(val list: kotlin.collections.List<mv.mns.ngo.data.Activity>, val settings: mv.mns.ngo.data.ActivitySettings)

/**
 * The money paid to or received from [entry], live: through the finance contacts linked to them, or the contact itself
 * when it is linked to no one. Approved entries only, as on a member's page. Null while loading or when not seen.
 */
@Composable
private fun personMoney(orgId: String, entry: EveryoneEntry, canSee: Boolean): PersonMoney? {
    if (!canSee || entry.contacts.isEmpty()) return null
    val finance = remember { mv.mns.ngo.data.FinanceSource() }
    var entries by remember(entry.id) { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.FinanceEntry>?>(null) }
    var settings by remember { mutableStateOf<mv.mns.ngo.data.FinanceSettings?>(null) }
    LaunchedEffect(entry.id) {
        kotlinx.coroutines.flow.combine(entry.ids.map { finance.watchForPerson(orgId, it) }) { all ->
            runCatching { mv.mns.ngo.data.FinanceMath.sorted(all.flatMap { it.getOrThrow() }.distinctBy { it.id }) }
        }.collect { entries = it.getOrNull() }
    }
    LaunchedEffect(orgId) { finance.watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
    val s = settings ?: return null
    val list = entries ?: return null
    return PersonMoney(mv.mns.ngo.ui.finance.moneySummary(list, s), list.map { e -> e.id to mv.mns.ngo.ui.finance.entryForMember(e, s, entry.member) })
}

/** The activities [entry] took part in, live, for those who see activities: as a member, or as a guest chosen from People. */
@Composable
private fun personActivities(orgId: String, entry: EveryoneEntry, canSee: Boolean): PersonActivities? {
    if (!canSee) return null
    val source = remember { mv.mns.ngo.data.ActivitiesSource() }
    var list by remember(entry.id) { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.Activity>?>(null) }
    var settings by remember { mutableStateOf(mv.mns.ngo.data.ActivitySettings()) }
    LaunchedEffect(entry.id) {
        kotlinx.coroutines.flow.combine(entry.ids.map { source.watchForPerson(orgId, it) }) { all ->
            runCatching { all.flatMap { it.getOrThrow() }.distinctBy { it.id }.sortedByDescending { it.date } }
        }.collect { list = it.getOrNull() }
    }
    LaunchedEffect(orgId) { source.watchSettings(orgId).collect { a -> a.getOrNull()?.let { settings = it } } }
    return list?.let { PersonActivities(it, settings) }
}

/**
 * The committees and teams [entry] is in or was in, with the meetings they were at (owner, 2026-12-06: one person, one
 * record, everywhere): found by their record (a member, or someone in People added to the group). Groups are read by
 * everyone in the organisation; a group's meetings only by those who see its work, so a count missing is not shown.
 */
@Composable
private fun personGroups(orgId: String, entry: EveryoneEntry): kotlin.collections.List<PersonGroup> {
    var groups by remember(orgId) { mutableStateOf<kotlin.collections.List<mv.mns.ngo.data.Group>>(emptyList()) }
    LaunchedEffect(orgId) { mv.mns.ngo.data.GroupsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { groups = it } } }
    val found = remember(groups, entry.ids) { PersonGroup.of(groups, entry.ids.toSet()) }
    var attended by remember(entry.id) { mutableStateOf<Map<String, Pair<Int, Int>>>(emptyMap()) }
    found.filter { it.key != null }.forEach { g ->
        key(g.groupId) {
            LaunchedEffect(g.groupId, g.key) {
                mv.mns.ngo.data.MeetingsSource().watchList(orgId, g.groupId).collect { a ->
                    a.getOrNull()?.let { list ->
                        val held = list.filter { it.held && !it.notHeld }
                        attended = attended + (g.groupId to (held.count { g.key in it.present } to held.size))
                    }
                }
            }
        }
    }
    return found.map { it.copy(attended = attended[it.groupId]) }
}

/** A group [PersonScreen] lists for a person: in it now ([key] their place in it) or before (until [to]). */
internal data class PersonGroup(val groupId: String, val name: String, val key: String?, val to: String = "", val attended: Pair<Int, Int>? = null) {
    companion object {
        /** The groups the person with [ids] is in now, then those they were in before (by member number), A to Z. */
        fun of(groups: kotlin.collections.List<mv.mns.ngo.data.Group>, ids: Set<String>): kotlin.collections.List<PersonGroup> {
            val now = groups.mapNotNull { g ->
                g.people.firstOrNull { p -> p.memberId in ids || p.personId in ids }?.let { p -> PersonGroup(g.id, g.name, p.key) }
            }
            val before = groups.filter { g -> now.none { it.groupId == g.id } }.mapNotNull { g ->
                g.past.filter { it.memberId in ids }.maxByOrNull { it.to }?.let { p -> PersonGroup(g.id, g.name, null, p.to) }
            }
            return now.sortedBy { it.name.lowercase() } + before.sortedBy { it.name.lowercase() }
        }
    }
}

/** The classes [entry] teaches or learns in, live, for those who see classes. */
@Composable
private fun personClasses(orgId: String, entry: EveryoneEntry, canSee: Boolean): kotlin.collections.List<Pair<mv.mns.ngo.data.SchoolClass, Boolean>>? {
    if (!canSee) return null
    var found by remember(entry.id) { mutableStateOf<kotlin.collections.List<Pair<mv.mns.ngo.data.SchoolClass, Boolean>>?>(null) }
    LaunchedEffect(entry.ids) {
        // A member is in classes by their member key; someone in People by their person key.
        val keys = entry.ids.flatMap { listOf(mv.mns.ngo.data.ClassPerson.keyFor(it, null, ""), mv.mns.ngo.data.ClassPerson.keyForPerson(it)) }.toSet()
        mv.mns.ngo.data.ClassesSource().watchClassesOf(orgId, keys).collect { a -> a.getOrNull()?.let { found = it } }
    }
    return found
}

/** What someone belongs to, as far as this person may see: "Member; Volunteers until 30 Jun 2026; Finance contact". */
@Composable
internal fun groupWords(entry: EveryoneEntry): String = groupWords(androidx.compose.ui.platform.LocalContext.current.resources, entry)

/** The same, outside a screen's drawing (worked out once and kept). */
internal fun groupWords(res: android.content.res.Resources, entry: EveryoneEntry): String = (listOfNotNull(entry.member?.let {
    res.getString(if (it.current) R.string.people_member else R.string.people_former_member)
}) + entry.roles.map { (r, p) ->
    when {
        p.current -> r.name
        p.until.isNotEmpty() -> res.getString(R.string.people_role_until, r.name, Dates.shown(p.until))
        else -> res.getString(R.string.people_role_stopped, r.name)
    }
}).joinToString("; ")

/** Someone already in the register, offered when someone new has their name: their id, name, what they belong to, and whether a member. */
/** A group by answers as People shows it: its name, the group it is taken from, and who is in it now. */
data class ByAnswers(val name: String, val base: String, val ids: Set<String>)

/**
 * Everyone in each group, each with the answers the reader may see: [memberAnswers] (members' answers, when read),
 * the answers recorded in each group ([groupAnswers], by group), and those kept with their place in a group. Each
 * group is worked out the first time it is asked for and kept; a new one is made whenever any part changes. Safe to
 * read from more than one thread (worst case a group is worked out twice).
 */
private class Candidates(
    private val members: kotlin.collections.List<Person>,
    private val everyone: kotlin.collections.List<EveryoneEntry>,
    private val memberAnswers: Map<String, Map<String, Any>>?,
    private val groupAnswers: Map<String, Map<String, Map<String, Any>>>
) {
    private val kept = java.util.concurrent.ConcurrentHashMap<String, kotlin.collections.List<Pair<Person, Map<String, Any>>>>()

    fun of(base: String): kotlin.collections.List<Pair<Person, Map<String, Any>>> = kept[base] ?: work(base).also { kept[base] = it }

    private fun work(base: String): kotlin.collections.List<Pair<Person, Map<String, Any>>> = when (base) {
        Everyone.MEMBERS -> members.map { m -> m to ((memberAnswers?.get(m.id) ?: m.listValues) + groupAnswers[base]?.get(m.id).orEmpty()) }
        // Everyone in any group: one person's answers from wherever they are recorded (one answer per question and person).
        Everyone.ALL -> everyone.map { e ->
            val m = e.member
            val own = if (m != null) (memberAnswers?.get(m.id) ?: m.listValues) else emptyMap()
            Person(e.id, e.name, current = e.currentIn(Everyone.ALL)) to
                (own + e.roles.flatMap { it.second.values.entries }.associate { it.key to it.value } + groupAnswers.values.mapNotNull { it[e.id] }.fold(emptyMap()) { a, b -> a + b })
        }
        else -> everyone.filter { it.inGroup(base) }.map { e ->
            val inIt = e.roles.firstOrNull { it.first.id == base }?.second
            Person(e.id, e.name, current = e.currentIn(base)) to (inIt?.values.orEmpty() + groupAnswers[base]?.get(e.id).orEmpty())
        }
    }
}

data class SameCandidate(val id: String, val name: String, val belongs: String, val member: Boolean) {
    /** "Aminath Ali (Member; Volunteers)". */
    val described: String get() = if (belongs.isEmpty()) name else "$name ($belongs)"
}

object SamePeople {
    /** A name as compared: case, spaces around and between words aside. */
    fun simple(name: String): String = name.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")

    /** Those in [elsewhere] with [name], or a name written alike (word order kept); nobody for an empty name. */
    fun alike(elsewhere: kotlin.collections.List<SameCandidate>, name: String): kotlin.collections.List<SameCandidate> =
        simple(name).takeIf { it.isNotEmpty() }?.let { n -> elsewhere.filter { simple(it.name) == n || LikelySame.alike(it.name, name) } }.orEmpty()

    /** While a name is typed: those whose name holds what is typed, or is written alike, the closest first. */
    fun matching(elsewhere: kotlin.collections.List<SameCandidate>, typed: String): kotlin.collections.List<SameCandidate> {
        val t = simple(typed)
        if (t.isEmpty()) return emptyList()
        return elsewhere.filter { simple(it.name).contains(t) || LikelySame.alike(it.name, typed) }
            .sortedWith(compareBy({ if (simple(it.name).startsWith(t)) 0 else 1 }, { it.name.lowercase() }))
    }
}

/** Member students whose answers were shown to Students this session (see [PeopleArea]), so each is done once. */
internal object StudentsJoined {
    private val done = mutableSetOf<String>()
    @Synchronized fun firstTime(orgId: String, id: String): Boolean = done.add("$orgId|$id")
}
