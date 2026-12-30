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
        // Classes in three parts (owner, 2026-12-26): a teacher or class manager turns requests to be excused on or off by
        // themselves, apart from the reminders to mark attendance; a student has only their own part.
        /** A student's own: work given, work due tomorrow, their marks, and the answer to their request to be excused. */
        CLASS_MINE(setOf("class_work", "class_marks", "class_due", "class_excuse_answered")),
        /** For those who teach or look after a class: a student asks to be excused. */
        CLASS_EXCUSES(setOf("class_excuse_asked")),
        /** For those who teach, mark or look after a class: attendance not marked, days behind, marks to approve. */
        CLASS_ATTENDANCE(setOf("class_unmarked", "teachers_unmarked", "class_behind", "class_approval"))
    }

    /** What this person does, for which notifications may reach them at all. */
    data class Roles(
        val approvesMoney: Boolean = false,
        /** Records money or asks for it: hears the answer. */
        val recordsOrAsksMoney: Boolean = false,
        /** Records, plans or chairs a group's meetings. */
        val recordsMeetings: Boolean = false,
        /** Has their own member record (suggests changes to it) or approves members' changes and signatures. */
        val memberOrApprover: Boolean = false,
        val platformAdmin: Boolean = false,
        val tasksOn: Boolean = false,
        val inGroups: Boolean = false,
        val studies: Boolean = false,
        /** Teaches or looks after a class. */
        val teachesOrKeeps: Boolean = false,
        /** Teaches, marks or looks after a class. */
        val marksOrKeeps: Boolean = false
    )

    /**
     * The parts that may reach someone with [roles] (owner, 2026-12-26: "someone who doesn't record the finance doesn't need
     * a setting for finance"), so the settings offer only those; as the helper server decides who hears.
     */
    fun receivable(roles: Roles): Set<Part> = buildSet {
        if (roles.approvesMoney) add(Part.MONEY_WAITING)
        if (roles.recordsOrAsksMoney) add(Part.MONEY_ANSWERS)
        if (roles.recordsMeetings) add(Part.MEETINGS_TO_RECORD)
        if (roles.memberOrApprover) add(Part.MEMBER_CHANGES)
        if (roles.platformAdmin) add(Part.FEATURES)
        if (roles.tasksOn) add(Part.TASKS)
        if (roles.studies) add(Part.CLASS_MINE)
        if (roles.teachesOrKeeps) add(Part.CLASS_EXCUSES)
        if (roles.marksOrKeeps) add(Part.CLASS_ATTENDANCE)
    }

    /** A reminder of one's class, set on the phone (its own choices are under Classes in Settings). */
    const val CLASS_REMINDER = "class_reminder"

    /** Always shown, whatever is chosen. */
    val ALWAYS = setOf("meeting_announced", "meeting_live",
        // A meeting notice waiting for its chair, or asked of its planners (owner, 2026-12-30): a meeting waits on them.
        "meeting_notice_waiting", "meeting_asked",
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
