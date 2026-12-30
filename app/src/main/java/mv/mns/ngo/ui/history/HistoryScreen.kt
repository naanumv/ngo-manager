package mv.mns.ngo.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import mv.mns.ngo.ui.ClassicList
import mv.mns.ngo.ui.ClassicRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import mv.mns.ngo.R
import mv.mns.ngo.ui.Dates
import mv.mns.ngo.ui.members.reasonName
import mv.mns.ngo.data.HistoryEntry
import mv.mns.ngo.data.HistorySource
import mv.mns.ngo.data.messageForDatabaseError
import mv.mns.ngo.ui.StatusText

/** The activity history, as loaded from the server. */
sealed interface HistoryList {
    data object Loading : HistoryList
    data class Loaded(val list: List<HistoryEntry>) : HistoryList
    data class Problem(val message: Int) : HistoryList
}

/** Loads the history and shows it. */
@Composable
fun HistoryArea(source: HistorySource, orgId: String, onBack: () -> Unit) {
    var state by remember { mutableStateOf<HistoryList>(HistoryList.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        source.watchRecent(orgId).collect { answer ->
            state = answer.fold(
                onSuccess = { HistoryList.Loaded(it) },
                onFailure = { HistoryList.Problem(messageForDatabaseError(it)) }
            )
        }
    }
    BackHandler(onBack = onBack)
    HistoryScreen(state, onReload = { state = HistoryList.Loading; reload++ }, onBack = onBack)
}

/**
 * Every change made in the app, newest first, each as one plain sentence with its date and time:
 * "20 Oct 2026, 10:05. bvism2010@gmail.com gave access to naanu@gmail.com."
 */
@Composable
fun HistoryScreen(
    state: HistoryList,
    onReload: () -> Unit,
    onBack: () -> Unit,
    /** The platform's own history (what platform admins did, across organisations) instead of an organisation's. */
    platform: Boolean = false
) {
    // The entries are Android's own list (ClassicList), which scrolls quickly with screen readers;
    // the heading, introduction and Back stay above it, so they are reached at once.
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                stringResource(if (platform) R.string.platform_history_heading else R.string.history_heading),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() }
            )
            Text(
                stringResource(R.string.history_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            when (state) {
                HistoryList.Loading -> StatusText(stringResource(R.string.working), isError = false)
                is HistoryList.Problem -> {
                    StatusText(stringResource(state.message), isError = true)
                    Button(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.check_again))
                    }
                }
                is HistoryList.Loaded -> if (state.list.isEmpty()) StatusText(stringResource(R.string.history_none), isError = false)
            }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (platform) R.string.back_to_platform else R.string.back_to_home))
            }
        }
        val entries = (state as? HistoryList.Loaded)?.list.orEmpty()
        if (entries.isNotEmpty()) {
            // Who did what first, then when: the date is the least important part to hear.
            val sentences = entries.associateWith { if (platform) platformSentence(it) else historySentence(it) }
            ClassicList(
                entries.mapIndexed { index, entry ->
                    ClassicRow.Item(entry.id.ifEmpty { "row$index" }, sentences.getValue(entry), entry.at?.let { mv.mns.ngo.ui.Dates.moment(it.time) })
                },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        }
    }
}

/** One part of what changed (see HistoryEntry.details), in words. */
@Composable
private fun detailName(detail: String): String = when {
    detail == "@name" -> stringResource(R.string.member_name)
    detail == "@reasons" -> stringResource(R.string.history_detail_reasons)
    detail == "@kinds" -> stringResource(R.string.history_detail_kinds)
    detail == "@list" -> stringResource(R.string.history_detail_list)
    detail == "@area" -> stringResource(R.string.history_detail_area)
    detail == "@reach" -> stringResource(R.string.history_detail_reach)
    detail == "@category" -> stringResource(R.string.history_detail_category)
    detail == "@card" -> stringResource(R.string.history_detail_card)
    detail == "@reportfields" -> stringResource(R.string.history_detail_report_fields)
    detail == "@listorder" -> stringResource(R.string.history_detail_list_order)
    detail.startsWith("@request:") -> stringResource(R.string.history_detail_request, detail.removePrefix("@request:"))
    detail.startsWith("@reason:") -> stringResource(R.string.history_detail_reason, reasonName(detail.removePrefix("@reason:")))
    detail == "@order" -> stringResource(R.string.history_detail_order)
    detail == "@sort" -> stringResource(R.string.history_detail_sort)
    detail == "@import:on" -> stringResource(R.string.history_detail_import_on)
    detail == "@import:off" -> stringResource(R.string.history_detail_import_off)
    detail == "@approval:on" -> stringResource(R.string.history_detail_approval_on)
    detail == "@approval:off" -> stringResource(R.string.history_detail_approval_off)
    detail == "@name:on" -> stringResource(R.string.history_detail_name_check_on)
    detail == "@name:off" -> stringResource(R.string.history_detail_name_check_off)
    detail == "@photos:on" -> stringResource(R.string.history_detail_photos_on)
    detail == "@photos:off" -> stringResource(R.string.history_detail_photos_off)
    detail == "@photoapproval:on" -> stringResource(R.string.history_detail_photo_approval_on)
    detail == "@photoapproval:off" -> stringResource(R.string.history_detail_photo_approval_off)
    detail == "@photorules" -> stringResource(R.string.history_detail_photo_rules)
    detail.startsWith("@role_added:") -> stringResource(R.string.history_detail_role_added, detail.removePrefix("@role_added:"))
    detail.startsWith("@role_renamed:") -> detail.removePrefix("@role_renamed:").split(">", limit = 2).let {
        stringResource(R.string.history_detail_role_renamed, it.first(), it.getOrElse(1) { "" })
    }
    detail.startsWith("@role_on:") -> stringResource(R.string.history_detail_role_on, detail.removePrefix("@role_on:"))
    detail.startsWith("@role_off:") -> stringResource(R.string.history_detail_role_off, detail.removePrefix("@role_off:"))
    detail.startsWith("+") -> stringResource(R.string.history_detail_added, detail.drop(1))
    detail.startsWith("-") -> stringResource(R.string.history_detail_retired, detail.drop(1))
    else -> stringResource(R.string.history_detail_changed, detail)
}

/** One entry of the platform history, naming the organisation or person it was about. */
@Composable
internal fun platformSentence(entry: HistoryEntry): String {
    val who = entry.byEmail
    val about = entry.about.orEmpty()
    return when (entry.action) {
        "organisation.registered" -> stringResource(R.string.platform_log_registered, who, about, entry.details.firstOrNull().orEmpty())
        "organisation.request.declined" -> stringResource(R.string.platform_log_request_declined, who, about,
            entry.details.getOrNull(0).orEmpty(), entry.details.getOrNull(1).orEmpty())
        "organisation.paused" -> stringResource(R.string.platform_log_paused, who, about)
        "organisation.resumed" -> stringResource(R.string.platform_log_resumed, who, about)
        "organisation.features" -> stringResource(R.string.platform_log_features, who, about,
            entry.details.mapNotNull { mv.mns.ngo.data.Feature.byId(it) }.map { stringResource(it.title) }.joinToString(", ")
                .ifEmpty { stringResource(R.string.platform_no_features) })
        "admin.added" -> stringResource(R.string.platform_log_admin_added, who, about)
        "admin.removed" -> stringResource(R.string.platform_log_admin_removed, who, about)
        else -> stringResource(R.string.history_other, who, entry.action)
    }
}

/** One history entry as a plain sentence. Unknown actions still say who did what. */
@Composable
fun historySentence(entry: HistoryEntry): String {
    val who = if (entry.role == "platform") stringResource(R.string.history_platform, entry.byEmail) else entry.byEmail
    val about = entry.about.orEmpty()
    return when (entry.action) {
        "organisation.registered" -> stringResource(R.string.history_registered, who, about)
        "organisation.paused" -> stringResource(R.string.history_paused, who)
        "organisation.resumed" -> stringResource(R.string.history_resumed, who)
        "organisation.asked_feature" -> stringResource(R.string.history_asked_feature, who,
            mv.mns.ngo.data.Feature.byId(about)?.let { stringResource(it.title) } ?: about)
        "organisation.features" -> stringResource(R.string.history_features, who,
            entry.details.mapNotNull { mv.mns.ngo.data.Feature.byId(it) }.map { stringResource(it.title) }.joinToString(", ")
                .ifEmpty { stringResource(R.string.platform_no_features) })
        "access.added" -> stringResource(R.string.history_access_added, who, about)
        "access.changed" -> stringResource(R.string.history_access_changed, who, about)
        "access.added_many" -> stringResource(R.string.history_access_added_many, who, about)
        "access.removed" -> stringResource(R.string.history_access_removed, who, about)
        "access.corrected" -> stringResource(R.string.history_access_corrected, who, about, entry.details.firstOrNull().orEmpty())
        "member.added", "member.joined", "member.entered" -> stringResource(R.string.history_member_added, who, about)
        "member.applied" -> stringResource(R.string.history_member_applied, who, about)
        "answer_group.added" -> stringResource(R.string.history_answer_group_added, who, about)
        "answer_group.changed" -> stringResource(R.string.history_answer_group_changed, who, about)
        "answer_group.removed" -> stringResource(R.string.history_answer_group_removed, who, about)
        "connection.added" -> stringResource(R.string.history_connection_added, who, about)
        "connection.changed" -> stringResource(R.string.history_connection_changed, who, about)
        "connection.removed" -> stringResource(R.string.history_connection_removed, who, about)
        "member.application_rejected" -> stringResource(R.string.history_member_application_rejected, who, about,
            entry.details.firstOrNull() ?: stringResource(R.string.history_no_reason_given))
        "member.changed" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_member_changed, who, about)
            else stringResource(R.string.history_member_changed_what, who, about, entry.details.map { detailName(it) }.joinToString(", "))
        "member.left" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_member_left, who, about)
            else stringResource(R.string.history_member_left_what, who, about, entry.details.map { reasonName(it.removePrefix("@reason:")) }.joinToString(", "))
        "member.deleted" -> stringResource(R.string.history_member_deleted, who, about)
        "member.request_rejected" -> stringResource(R.string.history_request_rejected, who, about,
            entry.details.firstOrNull()?.removePrefix("@request:").orEmpty())
        "member.photo_approved" -> stringResource(R.string.history_photo_approved, who, about,
            entry.details.firstOrNull()?.removePrefix("@request:").orEmpty())
        "position.saved" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_position_saved, who, about)
            else stringResource(R.string.history_position_saved_applied, who, about, entry.details.joinToString(", "))
        "position.removed" -> stringResource(R.string.history_position_removed, who, about)
        "position.pastRemoved" -> stringResource(R.string.history_position_past_removed, who, about)
        "group.added", "group.saved" ->
            if (entry.details.isEmpty()) stringResource(if (entry.action == "group.added") R.string.history_group_added else R.string.history_group_saved, who, about)
            else stringResource(R.string.history_group_saved_applied, who, about, entry.details.joinToString(", "))
        "group.closed" -> stringResource(R.string.history_group_closed, who, about)
        "service.changed" -> stringResource(R.string.history_service_changed, who, about)
        "letter.issued" -> stringResource(R.string.history_letter_issued, who, entry.details.firstOrNull().orEmpty(), about)
        "meeting.added" -> stringResource(R.string.history_meeting_added, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.changed" -> stringResource(R.string.history_meeting_changed, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.for_approval" -> stringResource(R.string.history_meeting_for_approval, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.approval" -> stringResource(R.string.history_meeting_approval, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.approved" -> stringResource(R.string.history_meeting_approved, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.asked" -> stringResource(R.string.history_meeting_asked, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.notice_waiting" -> stringResource(R.string.history_meeting_notice_waiting, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.announced" -> stringResource(R.string.history_meeting_announced, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.notice_dropped" -> stringResource(R.string.history_meeting_notice_dropped, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.taken" -> stringResource(R.string.history_meeting_taken, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.started" -> stringResource(R.string.history_meeting_started, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.ended" -> stringResource(R.string.history_meeting_ended, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.cancelled" -> stringResource(R.string.history_meeting_cancelled, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.removed" -> stringResource(R.string.history_meeting_removed, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "meeting.correction" -> stringResource(R.string.history_meeting_correction, who, about, entry.details.firstOrNull()?.let { Dates.shown(it) }.orEmpty())
        "finance.added" -> stringResource(R.string.history_finance_added, who, about)
        "finance.changed" -> stringResource(R.string.history_finance_changed, who, about)
        "finance.corrected" -> stringResource(R.string.history_finance_corrected, who, about) +
            entry.details.firstOrNull()?.let { " " + stringResource(R.string.history_reason, it) }.orEmpty()
        "finance.approval" -> stringResource(R.string.history_finance_approval, who, about)
        "finance.approved" -> stringResource(R.string.history_finance_approved, who, about)
        "finance.not_approved" -> stringResource(R.string.history_finance_not_approved, who, about) +
            entry.details.firstOrNull()?.let { " " + stringResource(R.string.history_reason, it) }.orEmpty()
        "finance.rejected" -> stringResource(R.string.history_finance_rejected, who, about) +
            entry.details.firstOrNull()?.let { " " + stringResource(R.string.history_reason, it) }.orEmpty()
        "finance.budgets.imported" -> pluralStringResource(R.plurals.history_budgets_imported, about.toIntOrNull() ?: 0, who, about.toIntOrNull() ?: 0)
        "meetings.imported" -> stringResource(R.string.history_meetings_imported, who, about, entry.details.firstOrNull().orEmpty())
        "meetings.import_undone" -> stringResource(R.string.history_meetings_import_undone, who, about, entry.details.firstOrNull().orEmpty())
        "finance.account.removed" -> stringResource(R.string.history_finance_account_removed, who, about) +
            entry.details.firstOrNull()?.toIntOrNull()?.takeIf { it > 0 }?.let { " " + pluralStringResource(R.plurals.history_with_entries, it, it) }.orEmpty()
        "finance.cancelled" -> stringResource(R.string.history_finance_cancelled, who, about) +
            entry.details.firstOrNull()?.let { " " + stringResource(R.string.history_reason, it) }.orEmpty()
        "finance.removed" -> stringResource(R.string.history_finance_removed, who, about)
        "notice.posted" -> stringResource(R.string.history_notice_posted, who, about)
        "notice.changed" -> stringResource(R.string.history_notice_changed, who, about)
        "notice.removed" -> stringResource(R.string.history_notice_removed, who, about)
        "policy.added" -> stringResource(R.string.history_policy_added, who, about)
        "policy.changed" -> stringResource(R.string.history_policy_changed, who, about)
        "policy.published" -> stringResource(R.string.history_policy_published, who, about, entry.details.firstOrNull().orEmpty())
        "policy.removed" -> stringResource(R.string.history_policy_removed, who, about)
        "policy.comments.opened" -> stringResource(R.string.history_policy_comments_opened, who, about)
        "policy.comments.closed" -> stringResource(R.string.history_policy_comments_closed, who, about)
        "finance.receipt_added" -> stringResource(R.string.history_finance_receipt_added, who, about)
        "finance.contact_renamed" -> stringResource(R.string.history_finance_contact_renamed, who, entry.details.getOrNull(0).orEmpty(), about,
            entry.details.getOrNull(1).orEmpty())
        "finance.summary_published" -> stringResource(R.string.history_finance_summary_published, who, about)
        "finance.summary_withdrawn" -> stringResource(R.string.history_finance_summary_withdrawn, who, about)
        "finance.document_added" -> stringResource(R.string.history_finance_document_added, who, about)
        "finance.document_removed" -> stringResource(R.string.history_finance_document_removed, who, about)
        "report.started" -> stringResource(R.string.history_report_started, who, about)
        "report.format" -> stringResource(R.string.history_report_format, who)
        "report.section" -> stringResource(R.string.history_report_section, who, entry.details.firstOrNull().orEmpty(), about)
        "request.added" -> stringResource(R.string.history_request_added, who, about)
        "request.changed" -> stringResource(R.string.history_request_changed, who, about)
        "request.approval" -> stringResource(R.string.history_request_approval, who, about)
        "request.approved" -> stringResource(R.string.history_request_approved, who, about)
        "request.not_approved" -> stringResource(R.string.history_request_not_approved, who, about) +
            entry.details.firstOrNull()?.let { " " + stringResource(R.string.history_reason, it) }.orEmpty()
        "request.closed" -> stringResource(R.string.history_request_closed, who, about)
        "request.removed" -> stringResource(R.string.history_request_removed, who, about)
        "finance.imported" -> stringResource(R.string.history_finance_imported, who, about)
        "finance.import_undone" -> stringResource(R.string.history_finance_import_undone, who, about, entry.details.firstOrNull().orEmpty())
        "finance.linked" -> stringResource(R.string.history_finance_linked, who, about, entry.details.firstOrNull().orEmpty())
        // "members:12": what was cleared and how much, in the reader's words; "@live": real use started.
        "tests.cleared" -> {
            // Names first (a list's joinToString cannot call for words itself): a module, or "Finance: budgets".
            val names = mv.mns.ngo.data.TestPart.entries.associate { it.id to mv.mns.ngo.ui.home.partName(it) } +
                mv.mns.ngo.data.TestPiece.entries.filter { it.part.pieces.size > 1 }
                    .associate { it.id to "${mv.mns.ngo.ui.home.partName(it.part)}: ${mv.mns.ngo.ui.home.pieceName(it)}" }
            val live = stringResource(R.string.history_tests_live)
            stringResource(R.string.history_tests_cleared, who, about, entry.details.filter { it != "@live" }.joinToString(", ") { d ->
                "${names[d.substringBefore(':')] ?: d.substringBefore(':')} ${d.substringAfter(':', "")}".trim()
            }) + if ("@live" in entry.details) " $live" else ""
        }
        "finance.contact_removed" -> stringResource(R.string.history_finance_contact_removed, who, about)
        "finance.contacts_removed" -> stringResource(R.string.history_finance_contacts_removed, who, about)
        "budget.added" -> stringResource(R.string.history_budget_added, who, about)
        "budget.changed" -> stringResource(R.string.history_budget_changed, who, about)
        "budget.moved" -> stringResource(R.string.history_budget_moved, who, about)
        "budget.removed" -> stringResource(R.string.history_budget_removed, who, about)
        "finance.setup" -> if (about.isBlank()) stringResource(R.string.history_finance_setup, who)
            else stringResource(R.string.history_finance_setup_account, who, about)
        "activity.added" -> stringResource(R.string.history_activity_added, who, about)
        "activity.changed" -> stringResource(R.string.history_activity_changed, who, about)
        "activity.deleted" -> stringResource(R.string.history_activity_deleted, who, about)
        "activity.requested" -> stringResource(R.string.history_activity_requested, who, about)
        "inventory.added" -> stringResource(R.string.history_inventory_added, who, about)
        "home.default" -> stringResource(R.string.history_home_default, who)
        "inventory.import.on" -> stringResource(R.string.history_inventory_import_on, who)
        "inventory.import.off" -> stringResource(R.string.history_inventory_import_off, who)
        "quiz.saved" -> stringResource(R.string.history_quiz_saved, who, about)
        "quiz.opened" -> stringResource(R.string.history_quiz_opened, who, about)
        "quiz.closed" -> stringResource(R.string.history_quiz_closed, who, about)
        "quiz.detailsRemoved" -> stringResource(R.string.history_quiz_details_removed, who, about)
        "inventory.changed" -> stringResource(R.string.history_inventory_changed, who, about)
        "inventory.moved" -> stringResource(R.string.history_inventory_moved, who, about)
        "inventory.linked" -> stringResource(R.string.history_inventory_linked, who, about)
        "activity.request_dropped" -> stringResource(R.string.history_activity_request_dropped, who, about)
        "activity.partner_renamed" -> stringResource(R.string.history_partner_renamed, who, about, entry.details.firstOrNull().orEmpty())
        "activity.kinds" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_activity_kinds, who)
            else stringResource(R.string.history_activity_setup_what, who, entry.details.map { detailName(it) }.joinToString("; "))
        "activities.imported" -> stringResource(R.string.history_activities_imported, who, about)
        "members.exported" -> stringResource(R.string.history_members_exported, who, about, entry.details.joinToString(", "))
        "member.rejoined" -> stringResource(R.string.history_member_rejoined, who, about)
        "form.changed" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_form_changed, who)
            else stringResource(R.string.history_form_changed_what, who, entry.details.map { detailName(it) }.joinToString("; "))
        "members.imported" -> stringResource(R.string.history_members_imported, who, about)
        // People in roles: the role's name comes first in the details, then what changed.
        "person.added" -> stringResource(R.string.history_person_added, who, about, entry.details.firstOrNull().orEmpty())
        "person.changed" -> entry.details.drop(1).let { what ->
            if (what.isEmpty()) stringResource(R.string.history_person_changed, who, about, entry.details.firstOrNull().orEmpty())
            else stringResource(R.string.history_person_changed_what, who, about, entry.details.first(), what.map { detailName(it) }.joinToString(", "))
        }
        "person.ended" -> stringResource(R.string.history_person_ended, who, about, entry.details.firstOrNull().orEmpty())
        "person.again" -> stringResource(R.string.history_person_again, who, about, entry.details.firstOrNull().orEmpty())
        "person.deleted" -> stringResource(R.string.history_person_deleted, who, about, entry.details.firstOrNull().orEmpty())
        "people.opensOn" -> stringResource(R.string.history_people_opens_on, who, about)
        "guests.kept" -> stringResource(R.string.history_guests_kept, who, about)
        "people.exported" -> stringResource(R.string.history_people_exported, who, about, entry.details.firstOrNull().orEmpty(),
            entry.details.drop(1).joinToString(", "))
        "contacts.kept" -> stringResource(R.string.history_contacts_kept, who, about)
        "person.joined" -> stringResource(R.string.history_person_joined, who, entry.details.firstOrNull().orEmpty(), about)
        "person.details" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_person_details, who, about)
            else stringResource(R.string.history_person_details_what, who, about, entry.details.map { detailName(it) }.joinToString(", "))
        "peopleForm.changed" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_people_form_changed, who)
            else stringResource(R.string.history_people_form_changed_what, who, entry.details.map { detailName(it) }.joinToString("; "))
        "roles.changed" -> stringResource(R.string.history_roles_changed, who, entry.details.map { detailName(it) }.joinToString("; "))
        "roleForm.changed" ->
            if (entry.details.isEmpty()) stringResource(R.string.history_role_form_changed, who, about)
            else stringResource(R.string.history_role_form_changed_what, who, about, entry.details.map { detailName(it) }.joinToString("; "))
        // Classes: marks and report cards released, and lots drawn for places (said in words, not by their code).
        "class.released" -> stringResource(R.string.history_class_released, who, entry.details.firstOrNull().orEmpty(), about)
        "class.reports" -> stringResource(R.string.history_class_reports, who, about)
        "class.reports_back" -> stringResource(R.string.history_class_reports_back, who, about)
        "class.draw" -> stringResource(R.string.history_class_draw, who, about)
        "class.left" -> entry.details.getOrNull(1).orEmpty().let { on ->
            if (on.isEmpty()) stringResource(R.string.history_class_back_in, who, entry.details.firstOrNull().orEmpty(), about)
            else stringResource(R.string.history_class_left, who, entry.details.firstOrNull().orEmpty(), about, mv.mns.ngo.ui.Dates.shown(on))
        }
        else -> stringResource(R.string.history_other, who, entry.action)
    }
}
