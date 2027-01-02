package mv.mns.ngo.ui.policies

import mv.mns.ngo.ui.forWords
import mv.mns.ngo.ui.meetings.sentences

import android.content.Context
import android.content.Intent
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.ui.SlashMenu
import mv.mns.ngo.ui.ChoiceButton
import mv.mns.ngo.ui.InputFocus
import mv.mns.ngo.ui.WritingHelpPage
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.AccessEntry
import mv.mns.ngo.data.Conditions
import mv.mns.ngo.data.Group
import mv.mns.ngo.data.NoticeAudience
import mv.mns.ngo.data.PoliciesSource
import mv.mns.ngo.data.Policy
import mv.mns.ngo.data.PolicyAck
import mv.mns.ngo.data.PolicyDraft
import mv.mns.ngo.data.PolicyInput
import mv.mns.ngo.data.Paragraphs
import mv.mns.ngo.data.PolicyText
import mv.mns.ngo.data.PolicyVersion
import mv.mns.ngo.ui.CheckRow
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.DateChoice
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.InputKind
import mv.mns.ngo.ui.Notice
import mv.mns.ngo.ui.tapRows
import mv.mns.ngo.ui.Page
import mv.mns.ngo.ui.Section
import mv.mns.ngo.ui.StatusText
import mv.mns.ngo.ui.TextInput
import mv.mns.ngo.ui.spoken

/*
 * Policies (owner, 2026-11-12): a policy opens as a list of its top parts only; each part opens to what is inside it,
 * as a world map opens to continents, then countries, then cities, never one long page. Each part's lines are read
 * one by one. Those who manage policies change one part at a time in the draft (exactly its own lines; see
 * [PolicyText.change]), paste a whole text, and publish the draft as the next version. Every page is live.
 */

@Composable
private fun PolicyHeading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium.forWords(text), modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() })
}

/** What is being read: the version in force, the draft, or an earlier version. */
private const val IN_FORCE = "in-force"
private const val DRAFT = "draft"
private fun versionKey(n: Int) = "v$n"

/**
 * The organisation's policies, or one group's rules and procedures when [group] is given (owner, 2026-11-17). [canManage]:
 * manages the organisation's policies; a group's rules are kept by those the group chooses ([Group.keepsRules]).
 * [me] and [groups] (every group): who reads a group's rule, and through which group of theirs.
 */
@Composable
fun PoliciesArea(orgId: String, actor: Actor, myName: String, canManage: Boolean, onBack: () -> Unit,
                 group: Group? = null, me: AccessEntry? = null, groups: List<Group> = emptyList(),
                 /** Reads the organisation's drafts without changing them ([mv.mns.ngo.data.Permission.SeePolicyDrafts]). */
                 readsDrafts: Boolean = canManage,
                 /**
                  * The organisation's policies: this person makes rules for the classes, or for the quizzes (Make class
                  * rules, Make quiz rules, or managing them), with or without managing the other policies.
                  */
                 makesClassRules: Boolean = false,
                 makesQuizRules: Boolean = false,
                 /** The committees this person is in: a policy opened for their comments is found through them. */
                 myGroups: List<String> = emptyList(),
                 /** A document shared into the app (title, text): a new policy is started with it (owner, 2026-12-16). */
                 startShared: Pair<String, String>? = null) {
    val source = remember(group?.id) { PoliciesSource(group = group?.id) }
    // The organisation's committees, by name, for who is asked to comment (the organisation's own policies only).
    var orgGroups by remember(orgId) { mutableStateOf<List<Group>>(emptyList()) }
    if (group == null) LaunchedEffect(orgId) { mv.mns.ngo.data.GroupsSource().watchList(orgId).collect { a -> a.getOrNull()?.let { orgGroups = it } } }
    // Policies open for this person's comments (owner, 2026-12-13), found even while still drafts nobody else reads.
    var invites by remember(orgId) { mutableStateOf<List<mv.mns.ngo.data.CommentInvite>>(emptyList()) }
    if (group == null) LaunchedEffect(orgId, myGroups) { source.watchInvites(orgId, myGroups).collect { a -> a.getOrNull()?.let { invites = it } } }
    fun asked(p: Policy) = group == null && p.from == null && (p.commentsEveryone || p.commentsGroups.any { it in myGroups })
    var invitedOpen by rememberSaveable { mutableStateOf<String?>(null) }
    // The classes a rule here may be for (owner, 2026-12-13: only where classes are looked after): every class, for the
    // organisation's policies by one who manages classes; a group's own classes (it runs them), or every class when the
    // group itself is given Manage classes. None: not offered.
    val classesHere = group == null && makesClassRules ||
        group != null && (mv.mns.ngo.data.Permission.ManageClasses.id in group.permissions || group.positions.any { mv.mns.ngo.data.Permission.ManageClasses.id in it.permissions })
    var allClasses by remember(orgId) { mutableStateOf<List<mv.mns.ngo.data.SchoolClass>>(emptyList()) }
    LaunchedEffect(orgId, group?.id) {
        mv.mns.ngo.data.ClassesSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { allClasses = it.filter { c -> !c.finished } } }
    }
    val ownClasses = allClasses.filter { group != null && it.runBy == group.id }
    // A committee that runs classes may make one rule for all of them, those it starts later too (owner, 2027-01-01).
    val runByChoice = group?.takeIf { g -> allClasses.any { it.runBy == g.id } }?.let { g -> Policy.runByAll(g.id) to stringResource(R.string.policy_classes_all_run_by) }
    val classChoices: List<Pair<String, String>>? = when {
        classesHere -> listOf(Policy.ALL_CLASSES to stringResource(R.string.policy_classes_all)) + listOfNotNull(runByChoice) + allClasses.map { it.id to it.name }
        ownClasses.isNotEmpty() -> listOfNotNull(runByChoice) + ownClasses.map { it.id to it.name }
        else -> null
    }
    // The quizzes a rule may be for (owner, 2027-01-01), for the organisation's policies by one who makes quiz rules:
    // every quiz, and each quiz when this person may see them.
    var allQuizzes by remember(orgId) { mutableStateOf<List<mv.mns.ngo.data.Quiz>>(emptyList()) }
    if (group == null && makesQuizRules) LaunchedEffect(orgId) {
        mv.mns.ngo.data.QuizSource().watchAll(orgId).collect { a -> a.getOrNull()?.let { allQuizzes = it } }
    }
    val quizChoices: List<Pair<String, String>>? = if (group == null && makesQuizRules)
        listOf(Policy.ALL_QUIZZES to stringResource(R.string.policy_quizzes_all)) + allQuizzes.map { it.id to it.title } else null
    // A class or quiz rule this person keeps without managing the other policies (the database rules say the same).
    fun keepsArea(p: Policy) = group == null && p.from == null &&
        ((p.area == Policy.AREA_CLASSES && makesClassRules) || (p.area == Policy.AREA_QUIZZES && makesQuizRules))
    val keeps = group != null && me != null && group.keepsRules(me)
    // Kept by one who makes class rules, also from a committee that
    // runs its classes; every class may be chosen there, as in Policies.
    fun keepsOrgClassRule(p: Policy) = group != null && p.from == null && p.area == Policy.AREA_CLASSES && makesClassRules
    // What may be changed here: the organisation's own policies, or this group's own rules (never a copy from elsewhere).
    fun manages(p: Policy) = if (group == null) (canManage && p.from == null) || keepsArea(p) else (keeps && p.from == group.id) || keepsOrgClassRule(p)
    val seesDrafts = if (group == null) canManage || readsDrafts else keeps
    // A draft this person may read: the organisation's own (not a group's copy) for those given drafts, or one they change.
    fun readsDraftOf(p: Policy) = manages(p) || (group == null && readsDrafts && p.from == null)
    var policies by remember(orgId, group?.id) { mutableStateOf<List<Policy>?>(null) }
    var failed by remember(orgId, group?.id) { mutableStateOf(false) }
    LaunchedEffect(orgId, group?.id, seesDrafts, makesClassRules, makesQuizRules) {
        val areas = if (group != null || seesDrafts) emptyList() else listOfNotNull(Policy.AREA_CLASSES.takeIf { makesClassRules }, Policy.AREA_QUIZZES.takeIf { makesQuizRules })
        if (areas.isEmpty()) source.watch(orgId, seesDrafts).collect { a -> a.onSuccess { policies = it; failed = false }.onFailure { failed = true } }
        // Someone who makes class or quiz rules only: the published policies, and every rule of their areas, drafts too.
        else kotlinx.coroutines.flow.combine(listOf(source.watch(orgId, false)) + areas.map { source.watchArea(orgId, it) }) { parts -> parts.toList() }.collect { parts ->
            if (parts.all { it.isSuccess }) { policies = parts.flatMap { it.getOrThrow() }.distinctBy { it.id }.sortedBy { it.title.lowercase() }; failed = false }
            else failed = true
        }
    }
    // A committee's door to the organisation's class rules for its classes (owner, 2027-01-02: as a committee's notices
    // are found in My notes, the notice board and the committee, a rule for its classes is found in Policies, in each
    // class and here). Published ones for everyone in it; drafts too for those who make class rules.
    val orgSource = remember { PoliciesSource() }
    var orgClassRules by remember(orgId, group?.id) { mutableStateOf<List<Policy>>(emptyList()) }
    if (group != null) LaunchedEffect(orgId, group.id, makesClassRules) {
        val parts = listOf(orgSource.watch(orgId, false)) + listOfNotNull(orgSource.watchArea(orgId, Policy.AREA_CLASSES).takeIf { makesClassRules })
        kotlinx.coroutines.flow.combine(parts) { it.toList() }.collect { r ->
            if (r.all { it.isSuccess }) orgClassRules = r.flatMap { it.getOrThrow() }
                .filter { it.from == null && it.area == Policy.AREA_CLASSES }.distinctBy { it.id }.sortedBy { it.title.lowercase() }
        }
    }
    // The ones for this committee's classes: all of them, those it runs, or one of its classes by name.
    val forOurClasses = if (group == null) emptyList() else orgClassRules.filter { it.forCommittee(group.id, ownClasses.map { c -> c.id }, classesHere) }
    val orgClassChoices = listOf(Policy.ALL_CLASSES to stringResource(R.string.policy_classes_all)) + listOfNotNull(runByChoice) + allClasses.map { it.id to it.name }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(startShared != null && canManage) }
    // Adding a class rule or a quiz rule, for one who makes them without managing the other policies.
    var addingArea by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    // A policy just added opens straight on the page to write it (owner, 2026-11-17: no hunting for the text box).
    var justAdded by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = Conditions.today()

    if (adding || addingArea != null) {
        PolicyDetailsPage(null, busy, notice, group = group, groups = groups, startTitle = startShared?.first.orEmpty(),
            classChoices = classChoices.takeIf { addingArea != Policy.AREA_QUIZZES }, quizChoices = quizChoices.takeIf { addingArea != Policy.AREA_CLASSES },
            requiredArea = addingArea, onSave = { p ->
            busy = true; notice = null
            scope.launch {
                when (val r = source.saveDetails(orgId, p, null, actor)) {
                    ActionResult.Done -> { adding = false; addingArea = null; open = p.id; justAdded = p.id }
                    is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                }
                busy = false
            }
        }, onCancel = { adding = false; addingArea = null; notice = null })
        return
    }
    // A draft this person does not otherwise read, opened from "Open for your comments".
    invitedOpen?.takeIf { id -> policies?.none { it.id == id } != false }?.let { id ->
        key(id) {
            InvitedPolicy(orgId, id, actor, myName, source, orgGroups, myGroups,
                onBack = { returnTo = "invite-$id"; invitedOpen = null; notice = null })
        }
        return
    }
    val policy = policies?.firstOrNull { it.id == open } ?: forOurClasses.firstOrNull { it.id == open }
    if (open != null && policy != null) {
        key(policy.id) {
            PolicyArea(orgId, policy, actor, myName, manages(policy), source.of(policy), startWriting = justAdded == policy.id,
                startText = startShared?.second?.takeIf { justAdded == policy.id },
                readsDraft = readsDraftOf(policy) || (asked(policy) && policy.openForComments),
                // One who keeps only class or quiz rules changes only that: a class rule stays one, a quiz rule too.
                classChoices = if (keepsOrgClassRule(policy)) orgClassChoices else classChoices.takeIf { canManage || group != null || policy.area == Policy.AREA_CLASSES },
                quizChoices = quizChoices.takeIf { canManage || policy.area == Policy.AREA_QUIZZES },
                requiredArea = policy.area.takeIf { (!canManage && group == null && keepsArea(policy)) || keepsOrgClassRule(policy) },
                asked = asked(policy), allGroups = if (group == null) orgGroups else groups,
                via = policy.from?.let { home -> policy.targets.ifEmpty { listOf(home) }
                    .firstOrNull { t -> me != null && groups.any { it.id == t && it.includes(me) } } },
                group = group, groups = groups,
                onWriting = { justAdded = null },
                onRemoved = { open = null; returnTo = "add"; notice = Notice(R.string.policy_removed, isError = false) },
                onBack = { returnTo = "p-${policy.id}"; open = null; notice = null })
        }
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    // Members see only what is published (also kept so by the rules); drafts are for those who manage policies, and
    // those given the drafts to read.
    val shown = policies.orEmpty().filter { (readsDraftOf(it) || it.version > 0) &&
        // A group's rule copied here only for classes is read inside the classes, not among the organisation's policies.
        (group != null || it.from == null || it.everyone) }
    // Each policy open for comments, with how many there are and when the last came (reviewer, 2026-12-27: the list was
    // only long titles), followed live; a few at most, so one listener each.
    val openIds = (invites.map { it.policyId } + shown.filter { it.openForComments }.map { it.id }).distinct()
    val talk = remember { androidx.compose.runtime.mutableStateMapOf<String, List<mv.mns.ngo.data.PolicyComment>>() }
    openIds.forEach { id ->
        androidx.compose.runtime.key(id) {
            LaunchedEffect(id) { source.watchComments(orgId, id).collect { a -> a.getOrNull()?.let { talk[id] = it } } }
        }
    }
    @Composable
    fun talkWords(id: String): String? = talk[id]?.let { list ->
        if (list.isEmpty()) stringResource(R.string.policy_comments_none_yet)
        else sentences(listOf(pluralStringResource(R.plurals.policy_comments_said, list.size, list.size),
            stringResource(R.string.policy_comments_latest, Dates.shown(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
                .format(java.util.Date(list.maxOf { it.at }))))))
    }
    val rows = buildList {
        notice?.let { add(ClassicRow.Line("notice", it.spoken(), it.isError, live = true)) }
        if (if (group == null) canManage else keeps) add(ClassicRow.Action("add",
            stringResource(if (group == null) R.string.policy_add else R.string.rule_add), ClassicRow.FILLED) { adding = true; notice = null })
        // Class and quiz rules for those who make them without managing the other policies (owner, 2027-01-01).
        if (group == null && !canManage) {
            if (makesClassRules) add(ClassicRow.Action("add-class-rule", stringResource(R.string.policy_add_class_rule), ClassicRow.FILLED) { addingArea = Policy.AREA_CLASSES; notice = null })
            if (makesQuizRules) add(ClassicRow.Action("add-quiz-rule", stringResource(R.string.policy_add_quiz_rule), ClassicRow.FILLED) { addingArea = Policy.AREA_QUIZZES; notice = null })
        }
        // A committee that runs classes: its rules for them are made here, where its teachers and students read them.
        if (group != null && keeps && runByChoice != null) add(ClassicRow.Line("class-rules-here", stringResource(R.string.rule_classes_here)))
        when {
            policies == null && failed -> add(ClassicRow.Line("failed", stringResource(R.string.policies_failed), error = true))
            policies == null -> add(ClassicRow.Line("loading", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            shown.isEmpty() && invites.isEmpty() && forOurClasses.none { readsDraftOf(it) || it.version > 0 } -> add(ClassicRow.Line("none", stringResource(R.string.policies_none), tone = ClassicRow.EMPTY))
        }
        // Asked for one's comments first, so it is not missed among the policies in force.
        if (invites.isNotEmpty()) {
            add(ClassicRow.Heading("h-invites", stringResource(R.string.policy_comments_invited_heading)))
            invites.forEach { inv ->
                add(ClassicRow.Item("invite-${inv.policyId}", inv.title, talkWords(inv.policyId), openWord, R.drawable.ic_tool_policies,
                    mv.mns.ngo.ui.home.toolAccent("policies")) {
                    if (policies?.any { it.id == inv.policyId } == true) open = inv.policyId else invitedOpen = inv.policyId
                    notice = null
                })
            }
            if (shown.isNotEmpty()) add(ClassicRow.Heading("h-policies", stringResource(R.string.policies_heading)))
        }
        shown.forEach { p ->
            add(ClassicRow.Item("p-${p.id}", p.title, listOfNotNull(statusWords(p, today), if (p.openForComments) talkWords(p.id) else null)
                .joinToString("\n"), openWord) { open = p.id; notice = null })
        }
        // The organisation's rules for this committee's classes, the same ones read in Policies and in each class.
        val classRules = forOurClasses.filter { readsDraftOf(it) || it.version > 0 }
        if (classRules.isNotEmpty()) {
            add(ClassicRow.Heading("h-class-rules", stringResource(R.string.rules_for_our_classes_heading)))
            classRules.forEach { p ->
                add(ClassicRow.Item("p-${p.id}", p.title, statusWords(p, today), openWord) { open = p.id; notice = null })
            }
        }
        add(ClassicRow.Action("back", stringResource(if (group == null) R.string.notices_back_home else R.string.group_notices_back), onClick = onBack))
    }
    ClassicPage(top = { PolicyHeading(group?.let { stringResource(R.string.rules_heading, it.name) } ?: stringResource(R.string.policies_heading)) },
        rows = rows, focusId = returnTo)
}

/** "Version 2, in force since 1 Jan 2026. Review due." or "Not published yet." */
@Composable
private fun statusWords(p: Policy, today: String): String = if (p.version == 0) stringResource(R.string.policy_not_published) else listOfNotNull(
    p.groupName.ifBlank { null }?.let { stringResource(R.string.rule_kept_by, it) },
    stringResource(R.string.policy_in_force, p.version, Dates.shown(p.effectiveOn.ifEmpty { p.publishedOn })),
    if (p.reviewDue(today)) stringResource(R.string.policy_review_due) else null
).joinToString(" ")

/** One policy: what is read (in force, draft, an earlier version), the part open, and the pages that change it. */
@Composable
internal fun PolicyArea(orgId: String, p: Policy, actor: Actor, myName: String, canManage: Boolean, source: PoliciesSource,
                       startWriting: Boolean, onWriting: () -> Unit, onRemoved: () -> Unit, onBack: () -> Unit,
                       /** A group's rule: the group of theirs it is confirmed through, and the groups (to change who reads it). */
                       via: String? = null, group: Group? = null, groups: List<Group> = emptyList(),
                       /** The classes its rules may be for, when this person may choose them (null: not offered). */
                       classChoices: List<Pair<String, String>>? = null,
                       /** The quizzes its rules may be for, as [classChoices]; and the area it must stay in (see PolicyDetailsPage). */
                       quizChoices: List<Pair<String, String>>? = null,
                       requiredArea: String? = null,
                       /** Reads its draft, without changing it unless [canManage]. */
                       readsDraft: Boolean = canManage,
                       /** Asked for comments now (every member, or a committee of theirs): reads the draft and comments. */
                       asked: Boolean = false,
                       /** The organisation's committees, by name, for who is asked to comment. */
                       allGroups: List<Group> = groups,
                       /** The text to start writing it with (a document shared into the app), with [startWriting]. */
                       startText: String? = null) {
    val context = LocalContext.current
    val today = Conditions.today()
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<PolicyDraft?>(null) }
    var versions by remember { mutableStateOf<List<PolicyVersion>>(emptyList()) }
    var acks by remember { mutableStateOf<List<PolicyAck>>(emptyList()) }
    var mine by remember { mutableStateOf<PolicyAck?>(null) }
    if (readsDraft) LaunchedEffect(p.id) { source.watchDraft(orgId, p.id).collect { a -> a.onSuccess { draft = it } } }
    if (canManage) LaunchedEffect(p.id) { source.watchAcks(orgId, p.id).collect { a -> a.getOrNull()?.let { acks = it } } }
    LaunchedEffect(p.id) { source.watchVersions(orgId, p.id).collect { a -> a.getOrNull()?.let { versions = it } } }
    LaunchedEffect(p.id) { source.watchMyAck(orgId, p.id, actor.email).collect { a -> mine = a.getOrNull() } }
    // Comments (the organisation's own policies): seen by those asked, those who manage and those who read the drafts.
    val commentable = source.group == null && p.from == null
    val canComment = commentable && asked && p.openForComments
    val seesComments = commentable && (canManage || readsDraft || asked)
    var comments by remember { mutableStateOf<List<mv.mns.ngo.data.PolicyComment>>(emptyList()) }
    if (seesComments) LaunchedEffect(p.id) { source.watchComments(orgId, p.id).collect { a -> a.getOrNull()?.let { comments = it } } }
    // The part a comment is about (its heading), and whether the comments page opens on writing one.
    var commentPart by rememberSaveable { mutableStateOf<String?>(null) }
    var commentStart by rememberSaveable { mutableStateOf(false) }
    // Those who manage start on the draft while there is no version yet; those asked for comments read the draft.
    var viewing by rememberSaveable { mutableStateOf(if (readsDraft && (p.version == 0 || canComment)) DRAFT else IN_FORCE) }
    var path by rememberSaveable { mutableStateOf<String?>(null) }
    var readingAll by rememberSaveable { mutableStateOf<String?>(null) }
    // Searching this policy (owner, 2026-12-05): what is written, and the results opening each part.
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var editPath by rememberSaveable { mutableStateOf<String?>(null) }
    var editAfter by rememberSaveable { mutableStateOf(false) }
    // The draft as it was when a change was started; the change is made on it, and saved only if no one changed it since.
    var editBase by rememberSaveable { mutableStateOf("") }
    var returnTo by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var busy by remember { mutableStateOf(false) }
    // What only those who manage do, behind one button so readers of the policy see the policy first.
    var managing by rememberSaveable { mutableStateOf(false) }

    // The draft starts as the version in force until something in it is changed.
    val draftText = draft?.text ?: p.text
    val text = when {
        viewing == DRAFT -> draftText
        viewing.startsWith("v") -> versions.firstOrNull { versionKey(it.version) == viewing }?.text.orEmpty()
        else -> p.text
    }
    val editable = canManage && viewing == DRAFT
    // The words a shared document starts the draft with, until saved or left.
    var pastePrefill by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(startWriting) {
        if (startWriting && canManage) { viewing = DRAFT; editBase = draftText; pastePrefill = startText; page = PAGE_PASTE; onWriting() }
    }
    fun saveDraft(base: String, newText: String, done: () -> Unit) {
        busy = true; notice = null
        scope.launch {
            when (val r = source.saveDraft(orgId, p, base, newText, actor, myName, today)) {
                ActionResult.Done -> { done(); notice = Notice(R.string.policy_draft_saved, isError = false) }
                is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
            }
            busy = false
        }
    }

    when (page) {
        PAGE_DETAILS -> {
            PolicyDetailsPage(p, busy, notice, group = group, groups = groups, classChoices = classChoices, quizChoices = quizChoices,
                requiredArea = requiredArea, onSave = { changed ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.saveDetails(orgId, changed, p, actor)) {
                        ActionResult.Done -> { page = null; returnTo = "details" }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            }, onCancel = { page = null; notice = null })
            return
        }
        PAGE_PASTE -> {
            PolicyPastePage(editBase, busy, notice, prefill = pastePrefill,
                onSave = { pasted -> saveDraft(editBase, pasted) { page = null; path = null; viewing = DRAFT; returnTo = "paste"; pastePrefill = null } },
                onCancel = { page = null; notice = null; pastePrefill = null })
            return
        }
        PAGE_PUBLISH -> {
            PolicyPublishPage(p, busy, notice, onPublish = { from, by, review ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.publish(orgId, p, editBase, from, by, review, actor, myName, today)) {
                        ActionResult.Done -> { page = null; viewing = IN_FORCE; path = null; notice = Notice(R.string.policy_published, isError = false) }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            }, onCancel = { page = null; notice = null })
            return
        }
        PAGE_ACKS -> { AcksPage(p, acks) { page = null; returnTo = "acks" }; return }
        PAGE_COMMENTS -> {
            val leave = { page = null; notice = null; returnTo = if (commentPart != null) "comment-part" else "comments"; commentStart = false }
            PolicyCommentsPage(p, allGroups, comments, actor.email, canComment, canManage, commentPart, busy, notice,
                startWriting = commentStart,
                onAdd = { text, part, replyTo, done ->
                    busy = true; notice = null
                    scope.launch {
                        when (val r = source.addComment(orgId, p, text, part, replyTo, actor, myName)) {
                            ActionResult.Done -> { done(); notice = Notice(R.string.policy_comments_sent, isError = false) }
                            is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                },
                onChange = { c, text, done ->
                    busy = true; notice = null
                    scope.launch {
                        when (val r = source.changeComment(orgId, p, c, text, actor)) {
                            ActionResult.Done -> done()
                            is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                },
                onRemove = { c ->
                    busy = true; notice = null
                    scope.launch {
                        when (val r = source.removeComment(orgId, p, c, actor)) {
                            ActionResult.Done -> notice = Notice(R.string.policy_comments_removed, isError = false)
                            is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                },
                onBack = leave)
            return
        }
        PAGE_OPEN_COMMENTS -> {
            OpenForCommentsPage(p, allGroups, busy, notice, onSave = { everyone, chosen ->
                busy = true; notice = null
                scope.launch {
                    when (val r = source.openForComments(orgId, p, everyone, chosen, actor)) {
                        ActionResult.Done -> { page = null; returnTo = "open-comments" }
                        is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                    }
                    busy = false
                }
            }, onCancel = { page = null; notice = null })
            return
        }
        PAGE_VERSIONS -> {
            VersionsPage(p, versions, onOpen = { n -> viewing = versionKey(n); path = null; page = null }) { page = null; returnTo = "versions" }
            return
        }
    }
    if (editPath != null) {
        val at = editPath.orEmpty()
        PartEditPage(if (editAfter) "" else PolicyText.ownText(editBase, at), editAfter, busy, notice,
            onSave = { written ->
                val newText = if (editAfter) PolicyText.addAfter(editBase, at, written) else PolicyText.change(editBase, at, written)
                saveDraft(editBase, newText) { editPath = null; returnTo = if (editAfter) "add-after" else "change" }
            },
            onCancel = { editPath = null; notice = null })
        return
    }
    val read = PolicyText.read(text)
    val part = path?.let { read.at(it) }
    if (searching) {
        val done = { searching = false; returnTo = "search" }
        BackHandler(onBack = done)
        val found = PolicyText.search(read, query)
        val rows = buildList {
            add(ClassicRow.Line("help", stringResource(R.string.policy_search_help)))
            if (query.isNotBlank()) add(ClassicRow.Line("count", pluralStringResource(R.plurals.policy_search_found, found.size, found.size), live = true))
            found.take(50).forEach { q -> add(partItem(q, stringResource(R.string.org_open), editable, withPlace = trail(read, q.path)) { searching = false; path = q.path; notice = null }) }
            add(ClassicRow.Action("back", stringResource(R.string.policy_part_back), onClick = done))
        }
        ClassicPage(top = {
            Column {
                PolicyHeading(stringResource(R.string.policy_search))
                Column(Modifier.padding(horizontal = 16.dp)) { TextInput(query, { query = it }, stringResource(R.string.policy_search_box)) }
            }
        }, rows = rows, findable = false)
        return
    }
    // "Read all of it" (owner, 2026-12-05): the policy or a part with everything inside, line by line, in one go.
    if (readingAll != null) {
        val whole = readingAll.orEmpty().ifEmpty { null }?.let { read.at(it) }
        val done = { returnTo = "read-all"; readingAll = null }
        BackHandler(onBack = done)
        val lines = buildList {
            fun walk(q: PolicyText.Part) {
                add(ClassicRow.Line("l-${q.path}", listOf(q.mark, q.title).filter { it.isNotBlank() }.joinToString(" ")))
                q.body.forEachIndexed { i, line -> add(textRow("l-${q.path}-$i", line)) }
                q.parts.forEach { walk(it) }
            }
            if (whole == null) {
                read.intro.forEachIndexed { i, line -> add(textRow("intro-$i", line)) }
                read.parts.forEach { walk(it) }
            } else {
                whole.body.forEachIndexed { i, line -> add(textRow("l-${whole.path}-$i", line)) }
                whole.parts.forEach { walk(it) }
            }
            add(ClassicRow.Action("back", stringResource(R.string.policy_part_back), onClick = done))
        }
        val named = whole?.let { listOf(it.mark, it.title).filter { s -> s.isNotBlank() }.joinToString(" ") } ?: p.title
        ClassicPage(top = { PolicyHeading(stringResource(R.string.policy_read_all_heading, named)) }, rows = lines, findable = true)
        return
    }
    // The part open was removed or the version changed under it: back to the policy's own page.
    LaunchedEffect(path, part == null) { if (path != null && part == null) path = null }
    // The policy's definitions, and the part open's earlier wording (versions older than the one read, newest first).
    val definitions = remember(text) { PolicyText.definitions(read) }
    val readingVersion = when { viewing == DRAFT -> p.version + 1; viewing == IN_FORCE -> p.version; else -> viewing.removePrefix("v").toIntOrNull() ?: p.version }
    val earlier = part?.let { pt -> remember(text, pt.path, versions) {
        PolicyText.earlierWording(read, text, pt.path, versions.filter { it.version < readingVersion }.sortedByDescending { it.version }.map { it.version to it.text })
    } }
    val back: () -> Unit = {
        notice = null
        when {
            path == null -> onBack()
            path.orEmpty().contains('.') -> { returnTo = "part-$path"; path = path.orEmpty().substringBeforeLast('.') }
            else -> { returnTo = "part-$path"; path = null }
        }
    }
    BackHandler(onBack = back)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        when {
            busy -> add(ClassicRow.Line("busy", stringResource(R.string.working), live = true, tone = ClassicRow.WAIT))
            notice != null -> add(ClassicRow.Line("notice", notice!!.spoken(), notice!!.isError, live = true))
        }
        if (part == null) {
            // The policy's own page: what it is, what is read, then its top parts.
            add(ClassicRow.Line("status", listOfNotNull(p.about.ifBlank { null }, statusWords(p, today),
                p.approvedBy.ifBlank { null }?.let { stringResource(R.string.policy_approved_by, it) },
                p.reviewOn.ifBlank { null }?.takeIf { p.version > 0 }?.let { stringResource(R.string.policy_review_on, Dates.shown(it)) }).joinToString(" ")))
            // Open for comments: said to everyone who sees the comments, with the way in.
            if (seesComments && (p.openForComments || comments.isNotEmpty())) {
                add(ClassicRow.Line("comments-open", commentsWords(p, allGroups)))
                add(ClassicRow.Action("comments", pluralStringResource(R.plurals.policy_comments_count, comments.size, comments.size),
                    if (canComment) ClassicRow.FILLED else ClassicRow.OUTLINED) { commentPart = null; commentStart = false; page = PAGE_COMMENTS; notice = null })
            }
            if (readsDraft || versions.size > 1 || viewing != IN_FORCE) {
                val choices = buildList {
                    if (p.version > 0) add(IN_FORCE to stringResource(R.string.policy_view_in_force, p.version))
                    if (readsDraft) add(DRAFT to stringResource(R.string.policy_view_draft))
                    versions.filter { it.version != p.version }.forEach { add(versionKey(it.version) to stringResource(R.string.policy_view_version, it.version)) }
                }
                if (choices.size > 1) add(ClassicRow.Choice("viewing", stringResource(R.string.policy_viewing), choices, viewing) { viewing = it; path = null })
            }
            if (viewing == DRAFT) add(ClassicRow.Line("draft-about", draft?.let { stringResource(R.string.policy_draft_changed, it.changedByName, Dates.shown(it.changedOn)) }
                ?: stringResource(R.string.policy_draft_same)))
            // A group's rule is confirmed through a group of theirs it reaches (one only looking in confirms nothing).
            if (p.ackRequired && p.version > 0 && viewing == IN_FORCE && (source.group == null || via != null)) {
                if (mine?.version == p.version) add(ClassicRow.Line("ack-done", stringResource(R.string.policy_ack_done, p.version, Dates.shown(mine?.on.orEmpty())), tone = ClassicRow.GOOD))
                else add(ClassicRow.Action("ack", stringResource(R.string.policy_ack, p.version), ClassicRow.FILLED, enabled = !busy) {
                    busy = true; notice = null
                    scope.launch {
                        when (val r = source.acknowledge(orgId, p, actor, myName, today, via)) {
                            // Focus goes to the line that replaces the button (independent review, 2026-11-17).
                            ActionResult.Done -> { notice = Notice(R.string.policy_ack_saved, isError = false); returnTo = "ack-done" }
                            is ActionResult.Problem -> notice = Notice(r.message, args = r.args)
                        }
                        busy = false
                    }
                })
            }
            read.intro.forEachIndexed { i, line -> add(textRow("intro-$i", line)) }
            if (read.parts.isEmpty() && read.intro.isEmpty()) add(ClassicRow.Line("empty", stringResource(R.string.policy_empty), tone = ClassicRow.EMPTY))
            val empty = read.parts.isEmpty() && read.intro.isEmpty()
            // Nothing written yet: writing it is the one thing to do, at once.
            if (editable && empty) add(ClassicRow.Action("write", stringResource(R.string.policy_write), ClassicRow.FILLED, enabled = !busy) {
                editBase = draftText; page = PAGE_PASTE; notice = null
            })
            if (read.parts.isNotEmpty()) add(ClassicRow.Action("search", stringResource(R.string.policy_search)) { query = ""; searching = true; notice = null })
            if (read.parts.isNotEmpty()) add(ClassicRow.Heading("h-contents", stringResource(R.string.policy_contents)))
            read.parts.forEach { part1 -> add(partItem(part1, openWord, editable) { path = part1.path; notice = null }) }
            if (read.parts.any { it.parts.isNotEmpty() }) add(ClassicRow.Action("read-all", stringResource(R.string.policy_read_all)) { readingAll = ""; notice = null })
            if (versions.isNotEmpty()) add(ClassicRow.Action("versions", pluralStringResource(R.plurals.policy_versions_open, versions.size, versions.size)) { page = PAGE_VERSIONS })
            if (!empty) add(ClassicRow.Action("share-all", stringResource(R.string.policy_share_all)) { share(context, p.title, text) })
            if (canManage) add(ClassicRow.Action("manage", stringResource(if (managing) R.string.policy_manage_close else R.string.policy_manage_open)) { managing = !managing })
            if (canManage && managing) {
                // Changes are made in the draft; reading another version, this goes to it.
                if (!editable) add(ClassicRow.Action("to-draft", stringResource(R.string.policy_manage), enabled = !busy) { viewing = DRAFT; notice = null })
                if (editable && !empty) {
                    add(ClassicRow.Action("paste", stringResource(R.string.policy_paste), enabled = !busy) { editBase = draftText; page = PAGE_PASTE; notice = null })
                    add(ClassicRow.Action("publish", stringResource(R.string.policy_publish, p.version + 1), enabled = !busy) {
                        editBase = draftText; page = PAGE_PUBLISH; notice = null
                    })
                }
                add(ClassicRow.Action("details", stringResource(R.string.policy_details), enabled = !busy) { page = PAGE_DETAILS; notice = null })
                if (commentable) add(ClassicRow.Action("open-comments", stringResource(R.string.policy_comments_open_action), enabled = !busy) {
                    page = PAGE_OPEN_COMMENTS; notice = null
                })
                if (p.ackRequired && p.version > 0) add(ClassicRow.Action("acks",
                    pluralStringResource(R.plurals.policy_acks_open, acks.count { it.version == p.version }, acks.count { it.version == p.version }, p.version)) { page = PAGE_ACKS })
            }
            if (canManage && managing) RemoveRows(busy) {
                busy = true
                scope.launch {
                    when (val r = source.remove(orgId, p, actor)) {
                        ActionResult.Done -> onRemoved()
                        is ActionResult.Problem -> { notice = Notice(r.message, args = r.args); busy = false }
                    }
                }
            }.forEach { add(it) }
            add(ClassicRow.Action("back", stringResource(R.string.policies_back), onClick = back))
        } else {
            // A part: its own lines one by one, then the parts inside it, each opening further in.
            // Each line, and what it refers to opening there ("see article 21", "21 ވަނަ މާއްދާ").
            (listOf(part.title) + part.body).forEachIndexed { i, line ->
                if (i > 0) add(textRow("body-${i - 1}", line))
                addAll(tapRows("tap-$i", line) { notice = Notice(R.string.notice_tap_no_app) })
                PolicyText.references(read, line, part.path).forEach { ref ->
                    add(ClassicRow.Item("ref-$i-${ref.path}", stringResource(R.string.policy_open_ref, listOf(ref.mark, ref.title).filter { it.isNotBlank() }.joinToString(" ")),
                        clickLabel = openWord) { path = ref.path; notice = null })
                }
            }
            // Words the policy's definitions explain, where this part uses them.
            PolicyText.wordsUsed(definitions, part).forEach { (word, line) -> add(ClassicRow.Line("word-$word", stringResource(R.string.policy_word_said, word, line))) }
            // When it last changed, and how it read before (owner, 2026-12-05).
            earlier?.let { (n, was) ->
                add(ClassicRow.Line("earlier", if (was.isEmpty()) stringResource(R.string.policy_part_new_in, n)
                    else stringResource(R.string.policy_part_changed, n, was.replace("\n", " "))))
            }
            part.parts.forEach { inner -> add(partItem(inner, openWord, editable) { path = inner.path; notice = null }) }
            if (part.parts.any { it.parts.isNotEmpty() || it.body.isNotEmpty() }) add(ClassicRow.Action("read-all", stringResource(R.string.policy_read_all)) {
                readingAll = part.path; notice = null
            })
            if (canComment) add(ClassicRow.Action("comment-part", stringResource(R.string.policy_comments_about_part), enabled = !busy) {
                commentPart = listOf(part.mark, part.title).filter { it.isNotBlank() }.joinToString(" ").ifBlank { part.body.firstOrNull().orEmpty() }.take(300)
                commentStart = true; page = PAGE_COMMENTS; notice = null
            })
            add(ClassicRow.Action("share", stringResource(R.string.policy_share_part)) {
                share(context, p.title + ", " + trail(read, part.path), PolicyText.ownText(text, part.path))
            })
            if (editable) {
                add(ClassicRow.Action("change", stringResource(R.string.policy_part_change), enabled = !busy) { editBase = draftText; editPath = part.path; editAfter = false; notice = null })
                add(ClassicRow.Action("add-after", stringResource(R.string.policy_part_add_after), enabled = !busy) { editBase = draftText; editPath = part.path; editAfter = true; notice = null })
                RemoveRows(busy, R.string.policy_part_remove, R.string.policy_part_remove_ask) {
                    val at = part.path
                    saveDraft(draftText, PolicyText.remove(draftText, at)) { path = at.substringBeforeLast('.', "").ifEmpty { null } }
                }.forEach { add(it) }
            }
            add(ClassicRow.Action("back", stringResource(R.string.policy_part_back), onClick = back))
        }
    }
    val title = part?.let { listOf(it.mark, it.title).filter { s -> s.isNotBlank() }.joinToString(" ") } ?: p.title
    ClassicPage(top = { PolicyHeading(title) }, rows = rows, focusId = returnTo, findable = true)
}

/**
 * A part as an entry: its mark and title. One with parts inside says how many, to open (owner, 2026-12-05: in his old
 * system sub-points were easily missed); one without is read whole in the list, opened only to share or change it.
 */
@Composable
private fun partItem(part: PolicyText.Part, openWord: String, editable: Boolean, withPlace: String? = null, onOpen: () -> Unit): ClassicRow {
    // Only a separator line ("-----"): drawn as a line, not an entry with an arrow (reviewer, 2026-12-21).
    if (part.mark.isBlank() && part.title.isBlank() && part.parts.isEmpty() && part.body.isNotEmpty() && part.body.all { Paragraphs.isSeparator(it) })
        return ClassicRow.Divider("part-${part.path}")
    val name = listOfNotNull(withPlace?.takeIf { it.contains('›') }?.substringBeforeLast(" › "),
        listOf(part.mark, part.title).filter { it.isNotBlank() }.joinToString(" ").ifBlank { part.body.firstOrNull().orEmpty() }).joinToString(" › ")
    if (part.parts.isEmpty()) {
        val rest = (if (part.title.isBlank()) part.body.drop(1) else part.body).filterNot { Paragraphs.isSeparator(it) }
        return ClassicRow.Item("part-${part.path}", name, rest.joinToString(" "),
            stringResource(if (editable) R.string.policy_part_more else R.string.policy_part_share_word), onClick = onOpen)
    }
    // Counted in the document's own words: "20 inside, 01. to 20." (any language, any numbering); one alone is said once
    // ("1 inside: 6 ވަނަ މާއްދާ", owner, 2026-12-31). The marks keep their own direction in the sentence.
    val first = mv.mns.ngo.ui.isolated(part.parts.first().mark)
    val detail = if (part.parts.size == 1) stringResource(R.string.policy_part_inside_one, first)
        else pluralStringResource(R.plurals.policy_parts_inside_named, part.parts.size, part.parts.size, first, mv.mns.ngo.ui.isolated(part.parts.last().mark))
    return ClassicRow.Item("part-${part.path}", name, detail, openWord, onClick = onOpen)
}

/** A line of a policy's text: a separator line is drawn as a line, never read out as marks. */
private fun textRow(id: String, line: String): ClassicRow = if (Paragraphs.isSeparator(line)) ClassicRow.Divider(id) else ClassicRow.Line(id, line, paragraph = true)

/** "Chapter 1 › 2. › A." for a part's place, as said when it is shared. */
private fun trail(read: PolicyText.Read, path: String): String {
    val segments = path.split(".")
    return segments.indices.mapNotNull { k -> read.at(segments.take(k + 1).joinToString("."))?.mark }.joinToString(" › ")
}

/** "Remove ...", then asked to be sure. */
@Composable
private fun RemoveRows(busy: Boolean, label: Int = R.string.policy_remove, ask: Int = R.string.policy_remove_ask, onYes: () -> Unit): List<ClassicRow> {
    var asking by rememberSaveable { mutableStateOf(false) }
    return if (!asking) listOf(ClassicRow.Action("remove", stringResource(label), enabled = !busy) { asking = true })
    else listOf(
        ClassicRow.Line("remove-ask", stringResource(ask), live = true),
        ClassicRow.Action("remove-yes", stringResource(R.string.policy_remove_yes), enabled = !busy) { asking = false; onYes() },
        ClassicRow.Action("remove-no", stringResource(R.string.notice_remove_no)) { asking = false }
    )
}

private fun share(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, "$subject\n\n$text")
    context.startActivity(Intent.createChooser(send, subject))
}

private const val PAGE_DETAILS = "details"
private const val PAGE_PASTE = "paste"
private const val PAGE_PUBLISH = "publish"
private const val PAGE_ACKS = "acks"
private const val PAGE_VERSIONS = "versions"
private const val PAGE_COMMENTS = "comments"
private const val PAGE_OPEN_COMMENTS = "open-comments"

/**
 * A policy this person is asked to comment on but does not otherwise read (a draft, not published yet), read live by
 * its id; gone or closed meanwhile, it says so.
 */
@Composable
private fun InvitedPolicy(orgId: String, id: String, actor: Actor, myName: String, source: PoliciesSource, groups: List<Group>,
                          myGroups: List<String>, onBack: () -> Unit) {
    var p by remember { mutableStateOf<Policy?>(null) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(id) { source.watchOne(orgId, id).collect { a -> a.onSuccess { p = it; gone = it == null }.onFailure { gone = true } } }
    val shown = p
    if (shown == null || gone) {
        BackHandler(onBack = onBack)
        ClassicPage(top = { PolicyHeading(stringResource(R.string.policies_heading)) }, rows = listOf(
            ClassicRow.Line("state", stringResource(if (gone) R.string.policy_comments_gone else R.string.working), live = true),
            ClassicRow.Action("back", stringResource(R.string.policies_back), onClick = onBack)))
        return
    }
    val asked = shown.commentsEveryone || shown.commentsGroups.any { it in myGroups }
    PolicyArea(orgId, shown, actor, myName, canManage = false, source = source, startWriting = false, onWriting = {}, onRemoved = onBack,
        onBack = onBack, readsDraft = true, asked = asked, allGroups = groups)
}

/** A new policy, or its details: its title, what it is about, and whether members confirm they have read it. */
@Composable
private fun PolicyDetailsPage(p: Policy?, busy: Boolean, notice: Notice?, onSave: (Policy) -> Unit, onCancel: () -> Unit,
                              group: Group? = null, groups: List<Group> = emptyList(),
                              /** The classes it may be a rule for ([Policy.ALL_CLASSES] first when every class); null: not offered. */
                              classChoices: List<Pair<String, String>>? = null,
                              /** The quizzes it may be a rule for ([Policy.ALL_QUIZZES] first); null: not offered. */
                              quizChoices: List<Pair<String, String>>? = null,
                              /**
                               * [Policy.AREA_CLASSES] or [Policy.AREA_QUIZZES] when it must be a rule for classes or quizzes
                               * (made by one who keeps only those rules): choosing them is then required.
                               */
                              requiredArea: String? = null,
                              /** A new policy's name to start with (a shared document's title). */
                              startTitle: String = "") {
    var forClasses by rememberSaveable { mutableStateOf(p?.classes.orEmpty()) }
    var forQuizzes by rememberSaveable { mutableStateOf(p?.quizzes.orEmpty()) }
    var title by rememberSaveable { mutableStateOf(p?.title ?: startTitle) }
    var about by rememberSaveable { mutableStateOf(p?.about.orEmpty()) }
    var ack by rememberSaveable { mutableStateOf(p?.ackRequired ?: false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    // A group's rule: who reads it, as for its notices, and whether everyone in the organisation does too.
    val home = p?.from?.let { id -> groups.firstOrNull { it.id == id } } ?: group.takeIf { p == null || p.from != null }
    val audiences = home?.let { h -> buildList {
        add(NoticeAudience.GROUP)
        if (h.parent != null) add(NoticeAudience.UP)
        if (groups.any { !it.closed && it.parent == h.id }) add(NoticeAudience.DOWN)
        if (groups.any { !it.closed && it.id != h.id }) add(NoticeAudience.CHOSEN)
    } }.orEmpty()
    var audience by rememberSaveable { mutableStateOf((p?.audience ?: NoticeAudience.GROUP).takeIf { it in audiences } ?: NoticeAudience.GROUP) }
    var chosen by rememberSaveable { mutableStateOf(p?.takeIf { it.audience == NoticeAudience.CHOSEN }?.targets.orEmpty().filter { it != home?.id }) }
    var everyone by rememberSaveable { mutableStateOf(p?.everyone ?: false) }
    BackHandler(enabled = !busy, onBack = onCancel)
    val problem = PolicyInput.titleProblem(title)
    val targets = home?.let { NoticeAudience.targets(audience, it, groups, chosen) }.orEmpty()
    val audienceProblem = if (home != null && audience == NoticeAudience.CHOSEN && targets.size < 2) R.string.notice_audience_choose_error else null
    // A rule is for classes or for quizzes, never both (the database rules say so); one who keeps only those must choose.
    val areaProblem = when {
        forClasses.isNotEmpty() && forQuizzes.isNotEmpty() -> R.string.policy_area_both
        requiredArea == Policy.AREA_CLASSES && forClasses.isEmpty() -> R.string.policy_classes_required
        requiredArea == Policy.AREA_QUIZZES && forQuizzes.isEmpty() -> R.string.policy_quizzes_required
        else -> null
    }
    Page(top = { PolicyHeading(stringResource(when {
        p != null -> R.string.policy_details
        home != null -> R.string.rule_add
        requiredArea == Policy.AREA_CLASSES -> R.string.policy_add_class_rule
        requiredArea == Policy.AREA_QUIZZES -> R.string.policy_add_quiz_rule
        else -> R.string.policy_add
    })) }) {
        Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(title, { title = it }, stringResource(R.string.policy_title), kind = InputKind.Words, enabled = !busy,
                    error = if (checked) problem?.let { stringResource(it) } else null)
                TextInput(about, { about = it }, stringResource(R.string.policy_about), kind = InputKind.Lines, enabled = !busy)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.policy_ack_required), stringResource(R.string.policy_ack_required_help), ack, !busy) { ack = it }
        }
        if (home != null) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                mv.mns.ngo.ui.DropDownChoice(stringResource(R.string.rule_audience), audiences.map { it to stringResource(when (it) {
                    NoticeAudience.UP -> R.string.notice_audience_up
                    NoticeAudience.DOWN -> R.string.notice_audience_down
                    NoticeAudience.CHOSEN -> R.string.notice_audience_chosen
                    else -> R.string.notice_audience_group
                }) }, audience, enabled = !busy) { audience = it }
                if (audience == NoticeAudience.CHOSEN) {
                    mv.mns.ngo.ui.MultiDropDownChoice(stringResource(R.string.notice_audience_groups),
                        Group.inLadderOrder(groups).map { it.first }.filter { !it.closed && it.id != home.id }.map { it.id to it.name },
                        chosen.toSet(), enabled = !busy) { picked -> chosen = picked.toList() }
                }
                StatusText(stringResource(R.string.notice_audience_said, targets.mapNotNull { id -> groups.firstOrNull { it.id == id }?.name }.joinToString(", ")),
                    isError = checked && audienceProblem != null)
                if (checked && audienceProblem != null) StatusText(stringResource(audienceProblem), isError = true)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CheckRow(stringResource(R.string.rule_everyone), stringResource(R.string.rule_everyone_help), everyone, !busy) { everyone = it }
        }
        // A rule for classes, read inside each by their teachers and students (owner, 2026-12-13).
        if (classChoices != null) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                mv.mns.ngo.ui.MultiDropDownChoice(stringResource(R.string.policy_classes), classChoices,
                    forClasses.filter { id -> classChoices.any { it.first == id } }.toSet(), enabled = !busy) { picked ->
                    forClasses = if (Policy.ALL_CLASSES in picked) listOf(Policy.ALL_CLASSES) else classChoices.map { it.first }.filter { it in picked }
                }
                Text(stringResource(R.string.policy_classes_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (checked && areaProblem != null && requiredArea != Policy.AREA_QUIZZES) StatusText(stringResource(areaProblem), isError = true)
            }
        }
        // A rule for quizzes, read before each of them (owner, 2027-01-01).
        if (quizChoices != null) Section {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                mv.mns.ngo.ui.MultiDropDownChoice(stringResource(R.string.policy_quizzes), quizChoices,
                    forQuizzes.filter { id -> quizChoices.any { it.first == id } }.toSet(), enabled = !busy) { picked ->
                    forQuizzes = if (Policy.ALL_QUIZZES in picked) listOf(Policy.ALL_QUIZZES) else quizChoices.map { it.first }.filter { it in picked }
                }
                Text(stringResource(R.string.policy_quizzes_help), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (checked && areaProblem != null && (requiredArea == Policy.AREA_QUIZZES || classChoices == null)) StatusText(stringResource(areaProblem), isError = true)
            }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = {
            checked = true
            if (problem == null && audienceProblem == null && areaProblem == null) {
                // Classes no longer offered here (a class finished, or not this group's) are kept as they were.
                val classes = if (classChoices == null) p?.classes.orEmpty()
                    else forClasses + p?.classes.orEmpty().filter { id -> classChoices.none { it.first == id } && id != Policy.ALL_CLASSES }
                val quizzes = if (quizChoices == null) p?.quizzes.orEmpty()
                    else forQuizzes + p?.quizzes.orEmpty().filter { id -> quizChoices.none { it.first == id } && id != Policy.ALL_QUIZZES }
                val made = (p ?: Policy(Policy.newId(), "")).copy(title = title.trim(), about = about.trim(), ackRequired = ack,
                    classes = classes.distinct(), quizzes = quizzes.distinct())
                onSave(if (home == null) made else made.copy(from = home.id, audience = audience, targets = targets, everyone = everyone,
                    groupName = home.name))
            }
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_save)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

/** The whole text pasted (written in a document first), with how it was read, before it is saved as the draft. */
@Composable
private fun PolicyPastePage(current: String, busy: Boolean, notice: Notice?, onSave: (String) -> Unit, onCancel: () -> Unit,
                            /** Words to start with instead of the draft's (a document shared into the app). */
                            prefill: String? = null) {
    var text by rememberSaveable { mutableStateOf(prefill ?: current) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var helping by rememberSaveable { mutableStateOf(false) }
    if (helping) { WritingHelpPage(forPolicy = true, onBack = { helping = false }); return }
    val focus = remember { InputFocus() }
    val context = LocalContext.current
    BackHandler(enabled = !busy, onBack = onCancel)
    /** A point or chapter put in at [cursor], made in the field itself, as typing does, so a screen reader stays there. */
    fun insertPart(what: PolicyText.Insert, cursor: Int) {
        val now = focus.text() ?: text
        val edits = PolicyText.insert(now, cursor.coerceIn(0, now.length), what)
        if (!edits.all { e -> focus.insert(e.from, e.to, e.text) }) text = PolicyText.apply(now, edits)
        focus.request(showKeyboard = true)
    }
    val read = PolicyText.read(text)
    val problem = PolicyInput.textProblem(text)
    val levels = read.levels()
    Page(top = { PolicyHeading(stringResource(if (current.isBlank()) R.string.policy_write else R.string.policy_paste)) }) {
        Text(stringResource(R.string.policy_paste_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp)) {
                // Typing "/" on its own offers the same as Insert, and a link, phone number or email (owner, 2026-12-06).
                TextInput(text, { new ->
                    val at = SlashMenu.typedAt(text, new)
                    text = new
                    if (at != null) SlashMenu.open(context, focus, at, SlashMenu.POLICY) { item, pos ->
                        insertPart(when (item) { SlashMenu.Item.POLICY_INSIDE -> PolicyText.Insert.INSIDE; SlashMenu.Item.POLICY_TOP -> PolicyText.Insert.TOP
                            else -> PolicyText.Insert.NEXT }, pos)
                    }
                }, stringResource(R.string.policy_text), kind = InputKind.Lines, enabled = !busy,
                    error = if (checked) problem?.let { stringResource(it) } else null, focus = focus,
                    help = stringResource(R.string.slash_help))
            }
            // Insert at the cursor (owner, 2026-12-06): the right mark and number, for those who do not know the rules.
            val insertWhat = listOf(PolicyText.Insert.NEXT to stringResource(R.string.policy_insert_next),
                PolicyText.Insert.INSIDE to stringResource(R.string.policy_insert_inside), PolicyText.Insert.TOP to stringResource(R.string.policy_insert_top))
            val insertTitle = stringResource(R.string.policy_insert)
            val cancelWord = stringResource(R.string.cancel)
            ChoiceButton(insertTitle, stringResource(R.string.policy_insert_where), enabled = !busy, error = null, dropDown = true) {
                mv.mns.ngo.ui.Dialogs.builder(context)
                    .setTitle(insertTitle)
                    .setItems(insertWhat.map { it.second }.toTypedArray()) { _, which ->
                        insertPart(insertWhat[which].first, focus.cursor() ?: text.length)
                    }
                    .setNegativeButton(cancelWord, null)
                    .show()
                    .listView?.accessibilityDelegate = mv.mns.ngo.ui.KeepFocusedRow()
            }
        }
        OutlinedButton(onClick = { helping = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.writing_help_open))
        }
        // How it was read, level by level, so a mistake shows before saving.
        StatusText(if (levels.isEmpty()) stringResource(R.string.policy_read_none)
            else stringResource(R.string.policy_read_as, levels.mapIndexed { i, n -> stringResource(R.string.policy_read_level, i + 1, n) }.joinToString(", ")), isError = false, live = false)
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = { checked = true; if (problem == null) onSave(text.trim()) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.policy_save_draft)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

/** One part's own lines changed, or a new part written to go after it ([adding]). */
@Composable
private fun PartEditPage(start: String, adding: Boolean, busy: Boolean, notice: Notice?, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var helping by rememberSaveable { mutableStateOf(false) }
    if (helping) { WritingHelpPage(forPolicy = true, onBack = { helping = false }); return }
    BackHandler(enabled = !busy, onBack = onCancel)
    val empty = text.isBlank()
    Page(top = { PolicyHeading(stringResource(if (adding) R.string.policy_part_add_after else R.string.policy_part_change)) }) {
        Text(stringResource(R.string.policy_part_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            Column(Modifier.padding(16.dp)) {
                val slashContext = LocalContext.current
                val partFocus = remember { InputFocus() }
                TextInput(text, { new -> SlashMenu.watch(slashContext, partFocus, text, new, SlashMenu.WRITING); text = new },
                    stringResource(R.string.policy_part_text), kind = InputKind.Lines, enabled = !busy,
                    error = if (checked && empty) stringResource(R.string.policy_error_text) else null, focus = partFocus,
                    help = stringResource(R.string.slash_help_short))
            }
        }
        OutlinedButton(onClick = { helping = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.writing_help_open))
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = { checked = true; if (!empty) onSave(text) }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.policy_save_draft)) }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

/** Publishing the draft as the next version: from when, passed by whom, and when to look at it again. */
@Composable
private fun PolicyPublishPage(p: Policy, busy: Boolean, notice: Notice?, onPublish: (String, String, String) -> Unit, onCancel: () -> Unit) {
    val today = Conditions.today()
    var from by rememberSaveable { mutableStateOf(today) }
    var by by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = !busy, onBack = onCancel)
    Page(top = { PolicyHeading(stringResource(R.string.policy_publish, p.version + 1)) }) {
        Text(stringResource(R.string.policy_publish_help), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Section {
            DateChoice(stringResource(R.string.policy_effective_on), from, enabled = !busy) { picked -> picked?.let { from = it } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(16.dp)) {
                TextInput(by, { by = it }, stringResource(R.string.policy_approved_by_field), kind = InputKind.Words, enabled = !busy,
                    help = stringResource(R.string.policy_approved_by_help))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DateChoice(stringResource(R.string.policy_review_on_field), review.ifEmpty { null }, enabled = !busy) { picked -> review = picked.orEmpty() }
        }
        if (notice != null) StatusText(notice.spoken(), isError = notice.isError)
        Button(onClick = { onPublish(from, by, review) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.policy_publish_now))
        }
        OutlinedButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.notice_cancel)) }
    }
}

/** Who has confirmed the version in force, and who confirmed only an earlier one. */
@Composable
private fun AcksPage(p: Policy, acks: List<PolicyAck>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val now = acks.filter { it.version == p.version }
    val before = acks.filter { it.version != p.version }
    val rows = buildList {
        add(ClassicRow.Heading("h-now", pluralStringResource(R.plurals.policy_acks_now, now.size, now.size, p.version)))
        now.forEach { add(ClassicRow.Line("a-${it.email}", stringResource(R.string.notice_read_line, it.name.ifBlank { it.email }, Dates.shown(it.on)))) }
        if (before.isNotEmpty()) {
            add(ClassicRow.Heading("h-before", pluralStringResource(R.plurals.policy_acks_before, before.size, before.size)))
            before.forEach { add(ClassicRow.Line("b-${it.email}", stringResource(R.string.policy_ack_before_line, it.name.ifBlank { it.email }, it.version))) }
        }
        add(ClassicRow.Action("back", stringResource(R.string.policies_back_policy), onClick = onBack))
    }
    ClassicPage(top = { PolicyHeading(p.title) }, rows = rows)
}

/** The versions published, newest first; one opens to be read. */
@Composable
private fun VersionsPage(p: Policy, versions: List<PolicyVersion>, onOpen: (Int) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        versions.forEach { v ->
            add(ClassicRow.Item("v-${v.version}", stringResource(R.string.policy_view_version, v.version), listOfNotNull(
                stringResource(R.string.policy_version_from, Dates.shown(v.effectiveOn.ifEmpty { v.publishedOn })),
                v.approvedBy.ifBlank { null }?.let { stringResource(R.string.policy_approved_by, it) }).joinToString(" "), openWord) { onOpen(v.version) })
        }
        add(ClassicRow.Action("back", stringResource(R.string.policies_back_policy), onClick = onBack))
    }
    ClassicPage(top = { PolicyHeading(p.title) }, rows = rows)
}
