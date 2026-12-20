package mv.mns.ngo.data

/*
 * Which notifications this person gets, and how (owner, 2026-11-11). Some always come, so nobody misses what they
 * must not miss: a meeting of their group announced, or starting now. Everything else is their choice, part by part.
 * Quiet hours make ordinary notifications come without sound or vibration (they still wait in the phone's list);
 * urgent ones (a meeting starting now, or announced for today) still sound. Decided on the phone, from what the
 * helper server sends, so nothing about these choices leaves the phone.
 */
object NotifyRules {

    /** A part of the app whose notifications can be turned off together. */
    enum class Part(val kinds: Set<String>) {
        MONEY_WAITING(setOf("entry_waiting", "request_waiting")),
        MONEY_ANSWERS(setOf("entry_decided", "request_decided")),
        MEETINGS_TO_RECORD(setOf("meeting_unrecorded")),
        MEMBER_CHANGES(setOf("change_waiting", "change_answered", "application_waiting", "signature_waiting", "signature_approved")),
        FEATURES(setOf("feature_asked")),
        TASKS(setOf("task_given", "task_changed", "task_cancelled", "task_answered", "task_decided", "task_comment", "task_reminded", "task_due",
            "task_late", "task_late_giver", "task_escalated")),
        CLASSES(setOf("class_work", "class_marks", "class_due", "class_approval", "class_excuse_asked", "class_excuse_answered",
            "class_unmarked", "teachers_unmarked", "class_behind"))
    }

    /** A reminder of one's class, set on the phone (its own choices are under Classes in Settings). */
    const val CLASS_REMINDER = "class_reminder"

    /** Always shown, whatever is chosen. */
    val ALWAYS = setOf("meeting_announced", "meeting_live",
        // A class of one's own cancelled or moved (owner, 2026-12-03): nobody should come to a class that is not held.
        "class_changed",
        // A notice its poster chose to send with a notification (owner, 2026-12-16): quiet posts are the other way.
        "notice_posted")

    /** This person's choices: parts turned off, and quiet hours ("22:00" to "07:00"; off when [quietOn] is false). */
    data class Choices(val off: Set<Part> = emptySet(), val quietOn: Boolean = false, val quietFrom: String = "22:00", val quietTo: String = "07:00")

    enum class How { LOUD, QUIET, NOT_SHOWN }

    fun partOf(kind: String): Part? = Part.entries.firstOrNull { kind in it.kinds }

    /** Whether [kind] (with its [date], "2026-11-11" or "") is urgent at [today]. */
    fun urgent(kind: String, date: String, today: String): Boolean = kind == "meeting_live" || kind == CLASS_REMINDER ||
        (kind == "meeting_announced" && date == today)

    /** Whether [now] ("23:15") is within quiet hours from [from] to [to], which may run past midnight. */
    fun inQuietHours(now: String, from: String, to: String): Boolean = when {
        from == to -> false
        from < to -> now >= from && now < to
        else -> now >= from || now < to
    }

    /**
     * How a notification of [kind] comes: not at all when its part is turned off (never one that always comes), quietly
     * in quiet hours unless urgent, else as its own kind would ([loud]: an important one; the others are quiet anyway).
     */
    fun how(kind: String, date: String, loud: Boolean, choices: Choices, now: String, today: String): How = when {
        kind !in ALWAYS && partOf(kind) in choices.off -> How.NOT_SHOWN
        !loud -> How.QUIET
        choices.quietOn && inQuietHours(now, choices.quietFrom, choices.quietTo) && !urgent(kind, date, today) -> How.QUIET
        else -> How.LOUD
    }
}
