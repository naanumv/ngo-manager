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
    Notes("notes", R.string.feature_notes, R.string.feature_notes_description);

    companion object {
        fun byId(id: String): Feature? = entries.firstOrNull { it.id == id }

        /** Whether [permission] belongs to a feature in [features] (null: the organisation has every feature). */
        fun allows(features: List<String>?, permission: String): Boolean {
            val area = permission.substringBefore('.')
            return features == null || entries.none { it.id == area } || area in features
        }
    }
}
