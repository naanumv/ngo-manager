package mv.mns.ngo.data

import android.content.Context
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
    }
}

/** Collects the waiting items for one organisation. */
class InboxSource(private val self: SelfServiceSource = SelfServiceSource()) {

    suspend fun load(context: Context, membership: Membership, email: String, linked: Boolean): List<WaitingItem> = buildList {
        if (membership.can(Permission.EditPeople.id)) {
            self.waiting(membership.orgId).getOrNull()?.size?.takeIf { it > 0 }?.let { add(WaitingItem(WaitingItem.REQUESTS, it)) }
        }
        if (linked) {
            val seen = Seen.since(context, membership.orgId)
            val news = self.decided(membership.orgId, email).filter { (it.at?.time ?: 0) > seen }
            if (news.isNotEmpty()) add(WaitingItem(WaitingItem.DECIDED, news.size, news.count { it.status == ChangeRequest.APPROVED }))
        }
    }
}

/** When this person last looked at their decided suggestions, per organisation, on this phone. */
object Seen {
    private const val PREFS = "inbox"
    fun since(context: Context, orgId: String): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("decided_$orgId", 0)
    fun now(context: Context, orgId: String) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("decided_$orgId", Date().time).apply()
}
