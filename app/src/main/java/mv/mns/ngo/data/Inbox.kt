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
data class WaitingItem(val kind: String, val count: Int, val approved: Int = 0, val money: MyMoney? = null,
                       val group: String = ACTION) {
    companion object {
        /**
         * What the item asks of this person (reviewer, build 306: what someone else must do is not "waiting for you").
         * ACTION: theirs to do now (Home's "Needs you today", Inbox's "Needs your action"). UPDATE: something decided or
         * new for them to know. AWAITING: theirs, waiting for someone else; seen, never counted on the Inbox badge.
         */
        const val ACTION = "action"
        const val UPDATE = "update"
        const val AWAITING = "awaiting"
        const val REQUESTS = "requests"
        const val DECIDED = "decided"
        /** Money entries this person may approve now. */
        const val FINANCE = "finance"
        /** For those who record money: entries to correct, or theirs decided since they looked. */
        const val MY_MONEY = "my_money"
        /** For those who record money: theirs waiting for someone's approval (AWAITING). */
        const val MY_MONEY_WAITING = "my_money_waiting"
        /** Approved requests for money, to pay, for those who record money. */
        const val TO_PAY = "to_pay"
        /** One's own requests for money waiting for someone's approval (AWAITING). */
        const val MY_REQUESTS = "my_requests"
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
                    WaitingItem(WaitingItem.DECIDED, list.size, list.count { it.status == ChangeRequest.APPROVED }, group = WaitingItem.UPDATE)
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
                // To correct is theirs to do; decided is news; their waiting ones wait for someone else.
                listOfNotNull(
                    (m.toCorrect.size + m.decided.size).takeIf { it > 0 }?.let {
                        WaitingItem(WaitingItem.MY_MONEY, it, money = m, group = if (m.toCorrect.isNotEmpty()) WaitingItem.ACTION else WaitingItem.UPDATE)
                    },
                    m.waiting.size.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.MY_MONEY_WAITING, it, group = WaitingItem.AWAITING) })
            }
        // Requests for money: approved ones to pay (those who record money), one's own waiting (anyone who asks).
        val requestsNow: Flow<List<WaitingItem>> =
            if (!membership.can(Permission.RecordFinance.id) && !membership.can(Permission.AskForMoney.id)) flowOf(emptyList())
            else finance.watchRequests(membership.orgId, onlyBy = if (membership.can(Permission.RecordFinance.id)) null else email).map { answer ->
                val all = answer.getOrNull().orEmpty()
                val toPay = if (membership.can(Permission.RecordFinance.id)) all.count { it.status == FinanceEntry.APPROVED } else 0
                val mine = all.count { it.status == FinanceEntry.WAITING && it.by == email }
                listOfNotNull(toPay.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.TO_PAY, it) },
                    mine.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.MY_REQUESTS, it, group = WaitingItem.AWAITING) })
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
                listOfNotNull(answer.getOrNull()?.count { it.unread(email.lowercase()) }?.takeIf { it > 0 }?.let { WaitingItem(WaitingItem.MESSAGES, it, group = WaitingItem.UPDATE) })
            }
        // Shown once every part is known, so Home knows whether an item has gone (see HomeWaiting.wasDone).
        return combine(listOf(newMembers, requests, decided, money, myMoney, requestsNow, myTasks, toApprove, meetingsToAdd, newMessages)) { parts -> parts.flatMap { it } }
    }
}

/**
 * When this person last looked at their decided suggestions and their money entries, per organisation and account on
 * this phone: two accounts signed in on one phone each keep their own (owner, 2027-01-01: items seemed to come back).
 */
object Seen {
    private const val PREFS = "inbox"
    private fun key(what: String, orgId: String, email: String) = "${what}_${orgId}_${email.lowercase()}"
    fun since(context: Context, orgId: String, email: String): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key("decided", orgId, email), 0)
    fun now(context: Context, orgId: String, email: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(key("decided", orgId, email), Date().time).apply()

    /** When this person last opened "Your money entries" in [orgId], on this phone. */
    fun moneySince(context: Context, orgId: String, email: String): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(key("money", orgId, email), 0)
    fun moneyNow(context: Context, orgId: String, email: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(key("money", orgId, email), Date().time).apply()
}

/**
 * The Inbox as messaging and social apps keep it (owner, 2027-01-01, as Facebook's notifications): opening the Inbox
 * sees everything in it, so the badge on Home counts only what came since; each item says "Unread" until it is opened,
 * and "Mark all as read" opens them all at once. Things to do stay under "Needs your action" until they are done:
 * reading one does not remove it. An item is known by what it says ([InboxRead.mark]), so the same item with something
 * new in it (one more entry to approve) is new again. Kept per organisation and account on this phone.
 */
object InboxRead {
    private const val PREFS = "inbox_read"

    /** What makes an item itself: its place and its words (a count that changes makes it new). */
    fun mark(id: String, words: String): String = id + "|" + words.hashCode()

    private fun key(what: String, orgId: String, email: String) = "${what}_${orgId}_${email.lowercase()}"
    private fun get(context: Context, what: String, orgId: String, email: String): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(key(what, orgId, email), emptySet()).orEmpty()
    private fun put(context: Context, what: String, orgId: String, email: String, marks: Set<String>) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(key(what, orgId, email), marks).apply()

    fun seen(context: Context, orgId: String, email: String): Set<String> = get(context, "seen", orgId, email)
    fun opened(context: Context, orgId: String, email: String): Set<String> = get(context, "opened", orgId, email)

    /** The Inbox was opened with [marks] in it: all seen. Only what is there now is kept, so the list never grows. */
    fun sawAll(context: Context, orgId: String, email: String, marks: Set<String>) = put(context, "seen", orgId, email, marks)

    fun open(context: Context, orgId: String, email: String, mark: String, now: Set<String>) =
        put(context, "opened", orgId, email, (opened(context, orgId, email) + mark).intersect(now + mark))

    fun openAll(context: Context, orgId: String, email: String, marks: Set<String>) = put(context, "opened", orgId, email, marks)

    /** How many of [marks] came since the Inbox was last opened: the number on its badge. */
    fun unseen(marks: Collection<String>, seen: Set<String>): Int = marks.count { it !in seen }
}
