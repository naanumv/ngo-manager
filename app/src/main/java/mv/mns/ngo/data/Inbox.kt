package mv.mns.ngo.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.Date

/**
 * "Waiting for you" on Home: what needs this person now, worked out from what they may do.
 * [kind]: REQUESTS (members' suggested changes to approve, for people.edit) or DECIDED (one's own
 * suggestions approved or rejected since last looked at). New kinds (expenses to approve, tasks,
 * meetings) are added here as the modules come.
 */
data class WaitingItem(val kind: String, val count: Int, val approved: Int = 0, val money: MyMoney? = null) {
    companion object {
        const val REQUESTS = "requests"
        const val DECIDED = "decided"
        /** Money entries this person may approve now. */
        const val FINANCE = "finance"
        /** For those who record money: entries to correct, theirs decided since they looked, theirs waiting. */
        const val MY_MONEY = "my_money"
        /** New members waiting for approval (from the app or a website form), for those who approve them. */
        const val APPLICATIONS = "applications"
        /** Tasks given to this person to accept or decline (or sent back), and tasks they gave to check. */
        const val TASKS = "tasks"
        /** This person's own tasks due today or already late. */
        const val TASKS_DUE = "tasks_due"
        /** Signatures waiting for approval, for those who approve them (owner, 2026-12-20). */
        const val SIGNATURES = "signatures"
        /** Meetings sent from committees to be added to Activities, for those who record activities (owner, 2026-12-27). */
        const val ACTIVITIES = "activities"
        /** Chats with something new from the other person (owner, 2026-12-28: messages arrive in Inbox). */
        const val MESSAGES = "messages"
    }
}

/**
 * Collects the waiting items for one organisation, live: a member's new suggestion or an answer
 * to one's own appears on Home at once. [seen] is when the person last looked at their answers.
 */
class InboxSource(private val self: SelfServiceSource = SelfServiceSource(), private val finance: FinanceSource = FinanceSource(),
                  private val applications: ApplicationsSource = ApplicationsSource(), private val tasks: TasksSource = TasksSource(),
                  private val signatures: SignaturesSource = SignaturesSource(), private val activities: ActivitiesSource = ActivitiesSource(),
                  private val messages: MessagesSource = MessagesSource()) {

    fun watch(membership: Membership, email: String, linked: Boolean, seen: Long, moneySeen: Long = 0): Flow<List<WaitingItem>> {
        val requests: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.EditPeople.id)) flowOf(emptyList())
            else self.watchWaiting(membership.orgId).map { answer ->
                listOfNotNull(answer.getOrNull()?.size?.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.REQUESTS, it) })
            }
        val decided: Flow<List<WaitingItem>> =
            if (!linked) flowOf(emptyList())
            else self.watchDecided(membership.orgId, email).map { answer ->
                val news = answer.getOrNull().orEmpty().filter { (it.at?.time ?: 0) > seen }
                listOfNotNull(news.takeIf { it.isNotEmpty() }?.let { list ->
                    WaitingItem(WaitingItem.DECIDED, list.size, list.count { it.status == ChangeRequest.APPROVED })
                })
            }
        val money: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.ApproveFinance.id)) flowOf(emptyList())
            else combine(finance.watchWaiting(membership.orgId), finance.watchWaitingRequests(membership.orgId),
                finance.watchSettings(membership.orgId)) { entries, requests, settings ->
                val s = settings.getOrNull() ?: FinanceSettings()
                // Entries and requests this person may approve now.
                val mine = entries.getOrNull().orEmpty().count { FinanceMath.mayApprove(s, it, email) } +
                    requests.getOrNull().orEmpty().count { FinanceMath.mayApprove(s, it, email) }
                listOfNotNull(mine.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.FINANCE, it) })
            }
        val myMoney: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.RecordFinance.id)) flowOf(emptyList())
            else combine(finance.watchSentBack(membership.orgId), finance.watchRecordedBy(membership.orgId, email)) { back, mine ->
                val m = MyMoney.of(back.getOrNull().orEmpty(), mine.getOrNull().orEmpty(), moneySeen)
                listOfNotNull(m.takeIf { !it.isEmpty }?.let { WaitingItem(WaitingItem.MY_MONEY, it.toCorrect.size + it.decided.size + it.waiting.size, money = it) })
            }
        val newMembers: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.ApproveMembers.id) || !(membership.can(Permission.ListPeople.id) ||
                    membership.can(Permission.ViewPeople.id) || membership.can(Permission.EditPeople.id))) flowOf(emptyList())
            else applications.watchWaiting(membership.orgId).map { answer ->
                listOfNotNull(answer.getOrNull()?.size?.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.APPLICATIONS, it) })
            }
        val myTasks: Flow<List<WaitingItem>> =
            if (!membership.has(Feature.Tasks)) flowOf(emptyList())
            else combine(tasks.watchMine(membership.orgId, email), tasks.watchGiven(membership.orgId, email)) { mine, given ->
                val all = (mine.getOrNull().orEmpty() + given.getOrNull().orEmpty()).distinctBy { it.id }
                val n = TaskMath.toAnswer(all, email).size + TaskMath.forGiver(all, email).size
                val today = Conditions.today()
                val due = TaskMath.myOpen(all, email, today).count { it.dueOf(email).let { d -> d.isNotEmpty() && d <= today } }
                listOfNotNull(n.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.TASKS, it) },
                    due.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.TASKS_DUE, it) })
            }
        val toApprove: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.ManageAccess.id) && !membership.can(Permission.ManageOrganisation.id)) flowOf(emptyList())
            else signatures.watchAll(membership.orgId, approvedOnly = false).map { answer ->
                listOfNotNull(answer.getOrNull().orEmpty().count { !it.approved }.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.SIGNATURES, it) })
            }
        val meetingsToAdd: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.EditActivities.id)) flowOf(emptyList())
            else activities.watchRequests(membership.orgId).map { answer ->
                listOfNotNull(answer.getOrNull()?.size?.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.ACTIVITIES, it) })
            }
        val newMessages: Flow<List<WaitingItem>> =
            if (!membership.has(Feature.Messages)) flowOf(emptyList())
            else messages.watchMine(membership.orgId, email.lowercase()).map { answer ->
                listOfNotNull(answer.getOrNull()?.count { it.unread(email.lowercase()) }?.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.MESSAGES, it) })
            }
        // Shown once every part is known, so Home knows whether an item has gone (see HomeWaiting.wasDone).
        return combine(listOf(newMembers, requests, decided, money, myMoney, myTasks, toApprove, meetingsToAdd, newMessages)) { parts -> parts.flatMap { it } }
    }
}

/** When this person last looked at their decided suggestions, per organisation, on this phone. */
object Seen {
    private const val PREFS = "inbox"
    fun since(context: Context, orgId: String): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("decided_$orgId", 0)
    fun now(context: Context, orgId: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("decided_$orgId", Date().time).apply()

    /** When this person last opened "Your money entries" in [orgId], on this phone. */
    fun moneySince(context: Context, orgId: String): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("money_$orgId", 0)
    fun moneyNow(context: Context, orgId: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("money_$orgId", Date().time).apply()
}
