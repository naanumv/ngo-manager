package mv.mns.ngo.data

/**
 * How a report puts activities together into parts. Each activity is in exactly one part.
 * [KindAndInvolvement]: same kind and same involvement ("Meetings we attended"; a series stays
 * one part); [Kind]: same kind; [Involvement]: same involvement ("Everything we held");
 * [Partner]: the first partner named (or none); [Month]; [None]: one part per activity.
 */
enum class GroupBy(val id: String) {
    KindAndInvolvement("kind_involvement"), Kind("kind"), Involvement("involvement"), Partner("partner"), Month("month"), None("none");

    companion object {
        fun byId(id: String?): GroupBy = entries.firstOrNull { it.id == id } ?: KindAndInvolvement
    }
}

/**
 * One part of an activities report: activities that read best as one paragraph. [by] is how the
 * report was grouped and [label] what this part has in common under it (a kind, an involvement, a
 * partner's name, a month "2026-01", a series name, or an activity's id).
 */
data class ReportGroup(
    val key: String,
    val activities: List<Activity>,
    val by: GroupBy = GroupBy.KindAndInvolvement,
    val label: String = "",
    /** The name of the report point these activities were joined into (see [SectionChoices.points]); "" for none. */
    val point: String = ""
) {
    val first: Activity get() = activities.first()
    val series: String get() = first.series
    val dates: List<String> get() = activities.map { it.date }.sorted()
    val partners: List<String> get() = activities.flatMap { it.partners }.distinctBy { it.lowercase() }
    val places: List<String> get() = activities.map { it.place }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    /** How the organisation was involved, when the same for all; otherwise null (said as "took part"). */
    val involvement: String? get() = activities.map { it.involvement }.distinct().singleOrNull()

    /**
     * What the part holds, by involvement and kind, most first: ("attended", "@meeting") to 26.
     * Used to word parts that mix kinds or involvements ("Attended 26 meetings and held 5").
     */
    val counts: List<Pair<Pair<String, String>, Int>>
        get() = activities.groupingBy { it.involvement to it.kind }.eachCount().toList().sortedByDescending { it.second }
}

object ReportBuilder {
    /** Puts [activities] into parts by [by], in the order of each part's first date. */
    fun groups(activities: List<Activity>, by: GroupBy = GroupBy.KindAndInvolvement): List<ReportGroup> {
        // Partners are typed by people, so "UNDP" and "undp" are one partner.
        fun firstPartner(a: Activity) = a.partners.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val keyOf: (Activity) -> String = when (by) {
            GroupBy.KindAndInvolvement -> { a -> if (a.series.isNotBlank()) "s:" + a.series.lowercase() else "k:" + a.kind + ":" + a.involvement }
            GroupBy.Kind -> { a -> "k:" + a.kind }
            GroupBy.Involvement -> { a -> "i:" + a.involvement }
            GroupBy.Partner -> { a -> "p:" + firstPartner(a).lowercase() }
            GroupBy.Month -> { a -> "m:" + a.date.take(7) }
            GroupBy.None -> { a -> "a:" + a.id }
        }
        return activities.groupBy(keyOf).map { (key, found) ->
            val list = found.sortedBy { it.date }
            val first = list.first()
            val label = when (by) {
                GroupBy.KindAndInvolvement -> first.series.ifBlank { first.kind }
                GroupBy.Kind -> first.kind
                GroupBy.Involvement -> first.involvement
                GroupBy.Partner -> firstPartner(first)
                GroupBy.Month -> first.date.take(7)
                GroupBy.None -> first.id
            }
            ReportGroup(by.id + "|" + key, list, by, label)
        }.sortedBy { it.dates.first() }
    }

    /**
     * Activities between two stored dates (both included), of the chosen kinds and involvements,
     * and, when [partners] is not empty, with one of those partners ([NO_PARTNER]: with none).
     */
    fun select(
        all: List<Activity>,
        from: String,
        to: String,
        kinds: Set<String>,
        involvements: Set<String>,
        partners: Set<String> = emptySet()
    ): List<Activity> = all.filter { a ->
        a.date in from..to && a.kind in kinds && a.involvement in involvements &&
            (partners.isEmpty() || partnerKeys(a).any { it in partners })
    }

    /** The partners an activity can be chosen by, in lower case; [NO_PARTNER] when it has none. */
    fun partnerKeys(activity: Activity): List<String> =
        activity.partners.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.ifEmpty { listOf(NO_PARTNER) }

    /** Every partner in [activities], once each (as first written), by name; [NO_PARTNER] last if any have none. */
    fun partnerChoices(activities: List<Activity>): List<String> {
        val named = activities.sortedBy { it.date }.flatMap { it.partners }.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        return named + if (activities.any { it.partners.none { p -> p.isNotBlank() } }) listOf(NO_PARTNER) else emptyList()
    }

    const val NO_PARTNER = ""
}
