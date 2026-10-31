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
data class WaitingItem(val kind: String, val count: Int, val approved: Int = 0) {
    companion object {
        const val REQUESTS = "requests"
        const val DECIDED = "decided"
        /** Money entries this person may approve now. */
        const val FINANCE = "finance"
    }
}

/**
 * Collects the waiting items for one organisation, live: a member's new suggestion or an answer
 * to one's own appears on Home at once. [seen] is when the person last looked at their answers.
 */
class InboxSource(private val self: SelfServiceSource = SelfServiceSource(), private val finance: FinanceSource = FinanceSource()) {

    fun watch(membership: Membership, email: String, linked: Boolean, seen: Long): Flow<List<WaitingItem>> {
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
        // Shown once every part is known, so Home knows whether an item has gone (see HomeWaiting.wasDone).
        return combine(requests, decided, money) { a, b, c -> a + b + c }
    }
}

/** When this person last looked at their decided suggestions, per organisation, on this phone. */
object Seen {
    private const val PREFS = "inbox"
    fun since(context: Context, orgId: String): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("decided_$orgId", 0)
    fun now(context: Context, orgId: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("decided_$orgId", Date().time).apply()
}
