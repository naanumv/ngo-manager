package mv.mns.ngo.data

import mv.mns.ngo.R

/**
 * The big parts of the app the platform gives each organisation as it needs them (Members,
 * Activities; Finance, Meetings, Reports... as they are built). [id] is the start of the
 * permissions that belong to it ("people.edit" belongs to Members), so a feature turned off takes
 * its tools away everywhere, in the app ([Membership.can]) and in the database rules (featureOn).
 * People with access, history and the organisation's own settings are always there.
 */
enum class Feature(val id: String, val title: Int, val description: Int) {
    Members("people", R.string.feature_members, R.string.feature_members_description),
    Activities("activities", R.string.feature_activities, R.string.feature_activities_description),
    Meetings("meetings", R.string.feature_meetings, R.string.feature_meetings_description),
    Finance("finance", R.string.feature_finance, R.string.feature_finance_description),
    Reports("reports", R.string.feature_reports, R.string.feature_reports_description),
    Notices("notices", R.string.feature_notices, R.string.feature_notices_description),
    Policies("policies", R.string.feature_policies, R.string.feature_policies_description),
    Notes("notes", R.string.feature_notes, R.string.feature_notes_description),
    Classes("classes", R.string.feature_classes, R.string.feature_classes_description),
    /** Recitation tests in classes (owner, 2026-12-03: Hifz exams), for organisations whose classes memorise a text. */
    Recitation("recitation", R.string.feature_recitation, R.string.feature_recitation_description),
    /** Tasks given and followed as at work (owner, 2026-12-18): to oneself, in committees, or across the organisation. */
    Tasks("tasks", R.string.feature_tasks, R.string.feature_tasks_description),
    /** Fees members pay (owner, 2026-12-19): the same for everyone or by kind of member, for any period; a fee card each. */
    Fees("fees", R.string.feature_fees, R.string.feature_fees_description),
    /** The things the organisation has besides money, who holds them and every movement (owner, 2026-12-28). */
    Inventory("inventory", R.string.feature_inventory, R.string.feature_inventory_description),
    /** Quizzes of the organisation's own, with results and winners (owner, 2026-12-28). */
    Quizzes("quizzes", R.string.feature_quizzes, R.string.feature_quizzes_description),
    /** Private messages and committees' chats (owner, 2026-12-28). */
    Messages("messages", R.string.feature_messages, R.string.feature_messages_description);

    companion object {
        fun byId(id: String): Feature? = entries.firstOrNull { it.id == id }

        /**
         * What an organisation whose features the platform has not chosen yet has: the features there were before
         * features could be chosen. Any feature added later is off until the platform gives it (owner, 2026-11-14:
         * the notice board and policies appeared at BVISM without being turned on). Same list in the database rules.
         */
        val FROM_THE_START = listOf(Members, Activities, Meetings, Finance, Reports).map { it.id }

        /** The features an organisation has: [features] as the platform chose them, or [FROM_THE_START] when it has not. */
        fun given(features: List<String>?): List<String> = features ?: FROM_THE_START

        /** Whether [permission] belongs to a feature the organisation has (always, when it belongs to no feature). */
        fun allows(features: List<String>?, permission: String): Boolean {
            val area = permission.substringBefore('.')
            return entries.none { it.id == area } || area in given(features)
        }
    }
}
