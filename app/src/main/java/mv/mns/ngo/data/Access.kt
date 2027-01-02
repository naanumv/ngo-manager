package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import mv.mns.ngo.R
import mv.mns.ngo.auth.SignInInput
import java.util.Locale

/**
 * The permissions an owner or access manager can give. Each id is checked by the database rules
 * (firebase/firestore.rules, can(org, '<id>')), so the app only offers what is really enforced.
 * New modules add their permissions here and in the rules together.
 */
enum class Permission(val id: String, val area: PermissionArea, val title: Int, val description: Int) {
    ListPeople("people.list", PermissionArea.Members, R.string.perm_people_list_title, R.string.perm_people_list_description),
    ViewPeople("people.view", PermissionArea.Members, R.string.perm_people_view_title, R.string.perm_people_view_description),
    EditPeople("people.edit", PermissionArea.Members, R.string.perm_people_edit_title, R.string.perm_people_edit_description),
    DeletePeople("people.delete", PermissionArea.Members, R.string.perm_people_delete_title, R.string.perm_people_delete_description),
    // Members' answers to questions marked sensitive (People's questions); each role has its own (PeopleRole).
    SensitivePeople("people.sensitive", PermissionArea.Members, R.string.perm_people_sensitive_title, R.string.perm_people_sensitive_description),
    WriteLetters("letters.write", PermissionArea.Members, R.string.perm_letters_title, R.string.perm_letters_description),
    // New members while "New members need approval" is on (MemberForm.approval): adding them, or approving others'.
    ApproveMembers("people.approve", PermissionArea.Members, R.string.perm_people_approve_title, R.string.perm_people_approve_description),
    SetUpMembers("people.setup", PermissionArea.Members, R.string.perm_people_setup_title, R.string.perm_people_setup_description),
    ViewActivities("activities.view", PermissionArea.Activities, R.string.perm_activities_view_title, R.string.perm_activities_view_description),
    EditActivities("activities.edit", PermissionArea.Activities, R.string.perm_activities_edit_title, R.string.perm_activities_edit_description),
    ReportActivities("activities.report", PermissionArea.Activities, R.string.perm_activities_report_title, R.string.perm_activities_report_description),
    SetUpActivities("activities.setup", PermissionArea.Activities, R.string.perm_activities_setup_title, R.string.perm_activities_setup_description),
    RecordMeetings("meetings.record", PermissionArea.Meetings, R.string.perm_meetings_record_title, R.string.perm_meetings_record_description),
    AskForMoney("finance.request", PermissionArea.Finance, R.string.perm_finance_request_title, R.string.perm_finance_request_description),
    /**
     * Money levels (owner, 2026-12-18): the totals published for a year or an event, never entries, names or receipts.
     * Included in See finance, so the levels are nothing, summaries, or everything.
     */
    ViewFinanceSummaries("finance.summary", PermissionArea.Finance, R.string.perm_finance_summary_title, R.string.perm_finance_summary_description),
    ViewFinance("finance.view", PermissionArea.Finance, R.string.perm_finance_view_title, R.string.perm_finance_view_description),
    RecordFinance("finance.record", PermissionArea.Finance, R.string.perm_finance_record_title, R.string.perm_finance_record_description),
    ApproveFinance("finance.approve", PermissionArea.Finance, R.string.perm_finance_approve_title, R.string.perm_finance_approve_description),
    ManageBudgets("finance.budget", PermissionArea.Finance, R.string.perm_finance_budget_title, R.string.perm_finance_budget_description),
    SetUpFinance("finance.setup", PermissionArea.Finance, R.string.perm_finance_setup_title, R.string.perm_finance_setup_description),
    /**
     * Export entries as Excel, the audit pack, and copy or share a list (owner, 2026-11-02: not for
     * everyone who sees finance). Included in Record money; may be given alone (an auditor). The app
     * enforces it: the rules cannot, since whoever may read entries could copy them anyway.
     */
    ExportFinance("finance.export", PermissionArea.Finance, R.string.perm_finance_export_title, R.string.perm_finance_export_description),
    /** The annual report (owner, 2026-11-02): read each year's report; make it (write, fill, set the format). */
    ViewReports("reports.view", PermissionArea.Reports, R.string.perm_reports_view_title, R.string.perm_reports_view_description),
    EditReports("reports.edit", PermissionArea.Reports, R.string.perm_reports_edit_title, R.string.perm_reports_edit_description),
    /**
     * Reading the annual reports published to members (owner, 2026-12-29: given to the general assembly): the draft for
     * the general meeting, then the approved report; never the report while it is being written. In "See annual reports".
     */
    ReadPublishedReports("reports.published", PermissionArea.Reports, R.string.perm_reports_published_title, R.string.perm_reports_published_description),
    PostNotices("notices.post", PermissionArea.Notices, R.string.perm_notices_post_title, R.string.perm_notices_post_description),
    /**
     * Posting on the board one kind of notice only (owner, 2026-12-19: as committees choose theirs; class openings only
     * by those who run classes, say), each given to a person, a position or a committee. Ids are "notices." and the
     * kind ([NoticeKinds]). They manage their own notices only; "Post notices" posts and manages every kind.
     */
    PostAnnouncements("notices.announcement", PermissionArea.Notices, R.string.perm_notices_announcement_title, R.string.perm_notices_announcement_description),
    PostForms("notices.form", PermissionArea.Notices, R.string.perm_notices_form_title, R.string.perm_notices_form_description),
    PostClassOpenings("notices.classes", PermissionArea.Notices, R.string.perm_notices_classes_title, R.string.perm_notices_classes_description),
    /** Everyone's responses to the organisation's notices, without posting (owner, 2026-12-07); included in posting. */
    SeeNoticeResponses("notices.responses", PermissionArea.Notices, R.string.perm_notices_responses_title, R.string.perm_notices_responses_description),
    ManagePolicies("policies.manage", PermissionArea.Policies, R.string.perm_policies_manage_title, R.string.perm_policies_manage_description),
    /**
     * Read the policies not published yet and the drafts of new versions, without changing them (owner, 2026-12-12: an
     * executive committee, a designer, or every member before a policy is final). Included in managing policies.
     */
    SeePolicyDrafts("policies.drafts", PermissionArea.Policies, R.string.perm_policies_drafts_title, R.string.perm_policies_drafts_description),
    /**
     * Rules for classes and for quizzes (owner, 2027-01-01): made, changed and published in Policies, and read inside
     * the classes or quizzes they are for, without any other policy. Included in managing classes and quizzes; also given
     * on their own (a policy team, say). The database rules accept the managing permission too, for lists saved before.
     */
    MakeClassRules("policies.class", PermissionArea.Policies, R.string.perm_policies_class_title, R.string.perm_policies_class_description),
    MakeQuizRules("policies.quiz", PermissionArea.Policies, R.string.perm_policies_quiz_title, R.string.perm_policies_quiz_description),
    /**
     * Classes (owner, 2026-11-17): set up classes, their teachers, students and assessment plans, and see everything in
     * them; or only see every class (an education committee), released marks only unless a class lets them see all.
     * Teachers and students need neither: being in a class is enough for it.
     */
    ManageClasses("classes.manage", PermissionArea.Classes, R.string.perm_classes_manage_title, R.string.perm_classes_manage_description),
    ViewClasses("classes.view", PermissionArea.Classes, R.string.perm_classes_view_title, R.string.perm_classes_view_description),
    /** Tasks (owner, 2026-12-18): give tasks to anyone, not only in one's committees; see and manage every task. */
    GiveTasks("tasks.give", PermissionArea.Tasks, R.string.perm_tasks_give_title, R.string.perm_tasks_give_description),
    ManageTasks("tasks.all", PermissionArea.Tasks, R.string.perm_tasks_all_title, R.string.perm_tasks_all_description),
    /** Fees (owner, 2026-12-19): record payments and see everyone's fee cards; set the fees (which includes recording). */
    RecordFees("fees.record", PermissionArea.Fees, R.string.perm_fees_record_title, R.string.perm_fees_record_description),
    SetUpFees("fees.setup", PermissionArea.Fees, R.string.perm_fees_setup_title, R.string.perm_fees_setup_description),
    /** Inventory (owner, 2026-12-28): see all of it; record everything. Holders see and record their own without these. */
    ViewInventory("inventory.view", PermissionArea.Inventory, R.string.perm_inventory_view_title, R.string.perm_inventory_view_description),
    EditInventory("inventory.edit", PermissionArea.Inventory, R.string.perm_inventory_edit_title, R.string.perm_inventory_edit_description),
    /** Quizzes (owner, 2026-12-28): make, open and close them, and see every answer (a quiz committee, say). */
    ManageQuizzes("quizzes.manage", PermissionArea.Quizzes, R.string.perm_quizzes_manage_title, R.string.perm_quizzes_manage_description),
    /** Messages (owner, 2026-12-28): write to anyone in the organisation, whatever the committees and the organisation allow. */
    SendMessages("messages.send", PermissionArea.Messages, R.string.perm_messages_send_title, R.string.perm_messages_send_description),
    // Certificates by kind (owner, 2026-12-18), each given to a person, a position or a committee: those for classes to
    // the education committee, those for places won to the quiz committee... A class's keepers give its students
    // certificates of completion without any of these. Ids are "certificates." and the kind (Certificates.KINDS).
    GiveCourseCertificates("certificates.course", PermissionArea.Certificates, R.string.perm_cert_course_title, R.string.perm_cert_course_description),
    GiveTookPartCertificates("certificates.tookPart", PermissionArea.Certificates, R.string.perm_cert_took_part_title, R.string.perm_cert_took_part_description),
    GiveOrganisedCertificates("certificates.organised", PermissionArea.Certificates, R.string.perm_cert_organised_title, R.string.perm_cert_organised_description),
    GivePlaceCertificates("certificates.place", PermissionArea.Certificates, R.string.perm_cert_place_title, R.string.perm_cert_place_description),
    GiveServiceCertificates("certificates.service", PermissionArea.Certificates, R.string.perm_cert_service_title, R.string.perm_cert_service_description),
    GiveOtherCertificates("certificates.other", PermissionArea.Certificates, R.string.perm_cert_other_title, R.string.perm_cert_other_description),
    // Their standard words, their look and who signs them.
    SetUpCertificates("certificates.setup", PermissionArea.Certificates, R.string.perm_cert_setup_title, R.string.perm_cert_setup_description),
    ViewAccess("access.view", PermissionArea.Access, R.string.perm_access_view_title, R.string.perm_access_view_description),
    ManageAccess("access.manage", PermissionArea.Access, R.string.perm_access_title, R.string.perm_access_description),
    ManageGroups("groups.manage", PermissionArea.Access, R.string.perm_groups_title, R.string.perm_groups_description),
    ViewHistory("audit.view", PermissionArea.Organisation, R.string.perm_history_title, R.string.perm_history_description),
    ManageOrganisation("org.manage", PermissionArea.Organisation, R.string.perm_org_title, R.string.perm_org_description);

    /**
     * Permissions are levels: a permission includes the ones listed here (and theirs), so giving
     * "Add and change members" also gives seeing them. Saved lists always hold the included ones
     * too ([withIncluded]), which is what the database rules check.
     */
    val includes: List<Permission> get() = when (this) {
        ViewPeople -> listOf(ListPeople)
        EditPeople -> listOf(ViewPeople)
        DeletePeople -> listOf(EditPeople)
        SetUpMembers -> listOf(ListPeople)
        WriteLetters -> listOf(ViewPeople)
        SensitivePeople -> listOf(ViewPeople)
        EditActivities, ReportActivities, SetUpActivities -> listOf(ViewActivities)
        ViewFinance -> listOf(ViewFinanceSummaries)
        RecordFinance -> listOf(ViewFinance, ExportFinance)
        ApproveFinance, ManageBudgets, SetUpFinance, ExportFinance -> listOf(ViewFinance)
        EditReports -> listOf(ViewReports)
        ViewReports -> listOf(ReadPublishedReports)
        ManageAccess -> listOf(ViewAccess)
        ManageClasses -> listOf(ViewClasses, MakeClassRules)
        ManageQuizzes -> listOf(MakeQuizRules)
        PostNotices -> listOf(SeeNoticeResponses, PostAnnouncements, PostForms, PostClassOpenings)
        ManagePolicies -> listOf(SeePolicyDrafts)
        ManageTasks -> listOf(GiveTasks)
        SetUpFees -> listOf(RecordFees)
        RecordFees -> listOf(ListPeople)
        EditInventory -> listOf(ViewInventory)
        ViewInventory -> listOf(ListPeople)
        else -> emptyList()
    }

    companion object {
        fun byId(id: String): Permission? = entries.firstOrNull { it.id == id }

        /** [ids] with everything they include, in the app's order. */
        fun withIncluded(ids: Collection<String>): List<String> {
            val all = mutableSetOf<Permission>()
            fun add(p: Permission) { if (all.add(p)) p.includes.forEach { add(it) } }
            ids.mapNotNull { byId(it) }.forEach { add(it) }
            return entries.filter { it in all }.map { it.id } + ids.filter { byId(it) == null }
        }

        /** The chosen permission that includes [id], when one does ("Included in: Add and change members"). */
        fun includedIn(id: String, chosen: Collection<String>): Permission? =
            chosen.mapNotNull { byId(it) }.filter { it.id != id }.firstOrNull { p -> id in withIncluded(listOf(p.id)) }
    }
}

/** The parts of the app permissions belong to, so long lists stay grouped. */
enum class PermissionArea(val title: Int) {
    Members(R.string.perm_area_members),
    Activities(R.string.perm_area_activities),
    Meetings(R.string.perm_area_meetings),
    Finance(R.string.perm_area_finance),
    Reports(R.string.perm_area_reports),
    Notices(R.string.perm_area_notices),
    Policies(R.string.perm_area_policies),
    Classes(R.string.perm_area_classes),
    Tasks(R.string.perm_area_tasks),
    Fees(R.string.perm_area_fees),
    Inventory(R.string.perm_area_inventory),
    Quizzes(R.string.perm_area_quizzes),
    Messages(R.string.perm_area_messages),
    Certificates(R.string.perm_area_certificates),
    Access(R.string.perm_area_access),
    Organisation(R.string.perm_area_organisation)
}

/** One person's access to the organisation, keyed by the email they sign in with. */
data class AccessEntry(
    val email: String,
    val active: Boolean,
    val owner: Boolean,
    val permissions: List<String>,
    /** Their position in the organisation ([Position.id]), if any. */
    val position: String? = null,
    /**
     * Permissions given to this person personally, on top of their position's and groups'. Null
     * for entries saved before positions kept the two apart; see [personal].
     */
    val extras: List<String>? = null,
    /**
     * Which saved version this is (the id of the history entry its last change was written with), so a save can tell
     * that someone else changed it meanwhile and stop instead of replacing their change (reviewer, 2026-12-21).
     */
    val version: String? = null
) {
    /** What their position and the groups they are in (and their places in them) give, each permission once. */
    fun fromRoles(positions: List<Position>, groups: List<Group>): List<String> =
        (positions.firstOrNull { it.id == position }?.permissions.orEmpty() + groups.flatMap { it.permissionsOf(this) }).distinct()

    /** The permissions given personally: kept apart, or (older entries) whatever the position and groups do not give. */
    fun personal(positions: List<Position>, groups: List<Group> = emptyList()): List<String> =
        extras ?: (permissions - fromRoles(positions, groups).toSet())

    /**
     * What this person can do: their position's and groups' permissions and their own, each once,
     * with what they include. Saved as [permissions], which is what the database rules check.
     */
    fun withRoles(positions: List<Position>, groups: List<Group> = emptyList(), extras: List<String> = personal(positions, groups)): AccessEntry =
        copy(extras = extras, permissions = Permission.withIncluded(fromRoles(positions, groups) + extras))
}

/**
 * What saving changes in what someone can do (redesign stage 4, "an accurate before-save summary"): how many permissions
 * [after] gives that [before] did not, and how many it takes away, each counted with what it includes.
 */
object PermissionChange {
    data class Counts(val given: Int, val taken: Int) {
        val none get() = given == 0 && taken == 0
    }

    fun of(before: Collection<String>, after: Collection<String>): Counts {
        val was = Permission.withIncluded(before).toSet()
        val now = Permission.withIncluded(after).toSet()
        return Counts((now - was).size, (was - now).size)
    }

    /**
     * What saving [changed] (a position) changes for each person reached, counting everything else they have: other
     * groups, committees and their own permissions (reviewer, 2026-12-21: "the actual effective access changes for
     * affected users"). Worked out by [Roles.updates], the same as the save itself, so the two never differ. Only those
     * whose access changes, by email.
     */
    fun forPeople(changed: Position, positions: List<Position>, everyone: List<AccessEntry>, groups: List<Group>, actorEmail: String): List<Pair<String, Counts>> {
        val after = positions.map { if (it.id == changed.id) changed else it }
        return Roles.updates(everyone, positions, after, groups, groups, actorEmail).map { now ->
            now.email to of(everyone.first { it.email == now.email }.permissions, now.permissions)
        }.filter { !it.second.none }
    }
}

/** Checks for the "add a person" form. Returns a text resource, or null when fine. */
object AccessInput {
    fun cleanEmail(email: String): String = SignInInput.cleanEmail(email).lowercase(Locale.ROOT)

    fun emailProblem(email: String, existing: List<AccessEntry>): Int? =
        SignInInput.emailProblem(email)
            ?: if (existing.any { it.email == cleanEmail(email) }) R.string.error_access_exists else null
}

/**
 * Who may use the app in one organisation (organizations/{org}/accounts). The database rules decide
 * who may read or change it: access managers and owners; only owners touch owners; nobody changes
 * their own permissions. Every change is also written to the organisation's history.
 */
class AccessSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    /** Everyone with access, live. */
    fun watchList(orgId: String): Flow<Result<List<AccessEntry>>> = db.collection("organizations/$orgId/accounts").watch { snapshot ->
        snapshot.documents.map {
            @Suppress("UNCHECKED_CAST")
            AccessEntry(
                email = it.id,
                active = it.getBoolean("active") == true,
                owner = it.getBoolean("owner") == true,
                permissions = (it.get("permissions") as? List<String>).orEmpty(),
                position = it.getString("position"),
                extras = (it.get("extras") as? List<*>)?.filterIsInstance<String>(),
                version = it.getString("auditId")
            )
        }.sortedWith(compareByDescending<AccessEntry> { it.active }.thenByDescending { it.owner }.thenBy { it.email })
    }

    /**
     * Adds a person ([isNew]) or changes their access, together with a history entry. [expected]: the version the page
     * was opened with; if the stored entry is another one now (someone else changed it, or added the same person),
     * nothing is saved and the answer is [AccessConflict] (reviewer, 2026-12-21: never replace another administrator's
     * change unseen). Checked inside the save itself, so a change made a moment before cannot slip between.
     */
    suspend fun save(orgId: String, entry: AccessEntry, isNew: Boolean, actor: Actor, expected: String? = entry.version): ActionResult = try {
        val email = AccessInput.cleanEmail(entry.email)
        // Offline, a write would be queued silently and finish later; ask the server first so a
        // change happens now or clearly not at all.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val org = db.document("organizations/$orgId")
        val account = org.collection("accounts").document(email)
        // Written with its history entry, which it names (self-audit 2026-12-18: the rules require both, as for money).
        val history = org.collection("auditLog").document()
        db.runTransaction { tx ->
            val now = tx.get(account)
            if (Conflicts.person(isNew, now.exists(), now.getString("auditId"), expected)) throw AccessConflict()
            tx.set(account, mapOf(
                "email" to email,
                "active" to entry.active,
                "owner" to entry.owner,
                // Owners can do everything; their list stays empty so it cannot mislead later.
                "permissions" to if (entry.owner) emptyList() else entry.permissions,
                "position" to entry.position,
                "extras" to if (entry.owner) emptyList() else entry.extras.orEmpty(),
                "auditId" to history.id,
                "updatedBy" to actor.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            tx.set(history, historyEntry(actor, "member", if (isNew) "access.added" else "access.changed", email) + records(email))
            // This email may sign in (see SignInList).
            SignInList.writes(orgId, email, db).forEach { (doc, data, merge) -> if (merge) tx.set(doc, data, com.google.firebase.firestore.SetOptions.merge()) else tx.set(doc, data) }
        }.await()
        ActionResult.Done
    } catch (error: Exception) {
        if (error.causedBy<AccessConflict>()) ActionResult.Problem(R.string.access_conflict)
        else ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Takes away an entry added by mistake (a wrong or made-up email) completely, not just turned
     * off; the history says who removed it. (Someone who really used the app is turned off
     * instead, so their record stays.)
     */
    suspend fun remove(orgId: String, email: String, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val org = db.document("organizations/$orgId")
        val gone = org.collection("accounts").document(email)
        db.batch()
            .delete(gone)
            .set(org.collection("auditLog").document(removedId(email, gone.get(Source.SERVER).await().getTimestamp("updatedAt"))),
                historyEntry(actor, "member", "access.removed", email) + records(email))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Moves [entry]'s access (position, permissions, owner or not) to the email it should have
     * been, [correct], in one step: the wrong one is taken away and the right one added.
     */
    suspend fun correct(orgId: String, entry: AccessEntry, correct: String, actor: Actor): ActionResult = try {
        val email = AccessInput.cleanEmail(correct)
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val org = db.document("organizations/$orgId")
        val wrong = org.collection("accounts").document(entry.email)
        // One history entry for both: named after the access taken away, and named by the access added.
        val history = org.collection("auditLog").document(removedId(entry.email, wrong.get(Source.SERVER).await().getTimestamp("updatedAt")))
        db.batch()
            .set(org.collection("accounts").document(email), mapOf(
                "email" to email, "active" to entry.active, "owner" to entry.owner,
                "permissions" to entry.permissions, "position" to entry.position, "extras" to entry.extras.orEmpty(),
                "auditId" to history.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
            ))
            .delete(wrong)
            .set(history, historyEntry(actor, "member", "access.corrected", entry.email, listOf(email)) + records(email, entry.email))
            .also { SignInList.add(it, orgId, email, db) }
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Gives app access to many people at once (members chosen in Members), with no permissions:
     * they can sign in and see their own details. People who already have access are left as they
     * are. Saved in groups of up to [BATCH] (the database's limit is 500 writes at once), each
     * group with one history entry, so the history says how many were added, not hundreds of lines.
     */
    suspend fun addMany(orgId: String, emails: List<String>, existing: Set<String>, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val org = db.document("organizations/$orgId")
        // Two writes per person (the access and the sign-in list): groups of half the usual size.
        emails.map { AccessInput.cleanEmail(it) }.distinct().filter { it !in existing }.chunked(BATCH / 2).forEach { group ->
            val batch = db.batch()
            val history = org.collection("auditLog").document()
            group.forEach { email ->
                SignInList.add(batch, orgId, email, db)
                batch.set(org.collection("accounts").document(email), mapOf(
                    "email" to email, "active" to true, "owner" to false, "permissions" to emptyList<String>(),
                    "position" to null, "extras" to emptyList<String>(),
                    "auditId" to history.id, "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            batch.set(history, historyEntry(actor, "member", "access.added_many", group.size.toString(), group) + records(*group.toTypedArray()))
            batch.commit().await()
        }
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private companion object {
        const val BATCH = 400

        /** The accounts a history entry names (the rules check that each one changed with it). */
        fun records(vararg emails: String): Map<String, Any> = mapOf("records" to emails.map { "accounts/$it" })
    }
}

/**
 * The id of the history entry that removes the record [id] (an email's access, a published finance summary) last changed
 * at [changed]: the database rules name it so, as a record may come again later and be removed again (self-audit
 * 2026-12-18). Milliseconds as the rules count them (the server's time, rounded down).
 */
internal fun removedId(id: String, changed: com.google.firebase.Timestamp?): String {
    val at = changed ?: error("A record without its time of change cannot be removed")
    return "$id-removed-${at.seconds * 1000 + at.nanoseconds / 1_000_000}"
}

/**
 * Whether a save would replace someone else's change (reviewer, 2026-12-21), decided inside the save from what is
 * stored at that moment.
 */
object Conflicts {
    /** A person's access: added meanwhile by someone else, or changed since the page was opened ([expected] version). */
    fun person(isNew: Boolean, exists: Boolean, storedVersion: String?, expected: String?): Boolean =
        if (isNew) exists else storedVersion != expected

    /**
     * Positions: the stored list is no longer the one the change was made from ([before]), or the position being saved
     * ([expected], as its page opened; null for a new one) is stored differently now, or someone the change reaches was
     * changed meanwhile ([reached]: each person's stored version against the one the change was worked out from).
     */
    fun positions(stored: List<Position>, before: List<Position>, expected: Position?, reached: List<Pair<String?, String?>>): Boolean =
        stored != before || (expected != null && stored.firstOrNull { it.id == expected.id } != expected) || reached.any { (now, then) -> now != then }

    /**
     * A committee or team: it is stored differently from [opened] (the group as its page had it; null for a new one,
     * which must not exist yet), or someone the change reaches was changed meanwhile ([reached], as in [positions]).
     */
    fun group(stored: Group?, opened: Group?, reached: List<Pair<String?, String?>>): Boolean =
        stored != opened || reached.any { (now, then) -> now != then }
}

/** Someone else changed what was about to be saved (a person's access or a position); nothing was saved. */
class AccessConflict : Exception("changed by someone else")

/** Whether [this] or one of its causes is a [T] (a transaction wraps what its body throws). */
inline fun <reified T : Throwable> Throwable.causedBy(): Boolean = generateSequence(this) { it.cause }.any { it is T }
