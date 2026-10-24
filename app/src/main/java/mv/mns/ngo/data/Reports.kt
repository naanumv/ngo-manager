package mv.mns.ngo.data

/**
 * One item of an activities report: activities that read best as one sentence. A series (the
 * sessions validating one law) is one item; activities of the same kind with the same involvement
 * and no series ("held 4 awareness programmes") are one item; anything else stands alone.
 */
data class ReportGroup(val key: String, val activities: List<Activity>) {
    val first: Activity get() = activities.first()
    val series: String get() = first.series
    val dates: List<String> get() = activities.map { it.date }.sorted()
    val partners: List<String> get() = activities.flatMap { it.partners }.distinctBy { it.lowercase() }
    val places: List<String> get() = activities.map { it.place }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    /** How the organisation was involved, when the same for all; otherwise null (said as "took part"). */
    val involvement: String? get() = activities.map { it.involvement }.distinct().singleOrNull()
}

/** Groups activities for a report, in the order of their first date. */
object ReportBuilder {
    fun groups(activities: List<Activity>): List<ReportGroup> {
        val bySeries = activities.filter { it.series.isNotBlank() }.groupBy { "s:" + it.series.lowercase() }
        val rest = activities.filter { it.series.isBlank() }.groupBy { "k:" + it.kind + ":" + it.involvement }
        return (bySeries + rest).map { (key, list) -> ReportGroup(key, list.sortedBy { it.date }) }.sortedBy { it.dates.first() }
    }

    /** Activities between two stored dates (both included), of the chosen kinds and involvements. */
    fun select(all: List<Activity>, from: String, to: String, kinds: Set<String>, involvements: Set<String>): List<Activity> =
        all.filter { it.date in from..to && it.kind in kinds && it.involvement in involvements }
}
