package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/**
 * A meeting of a group (organizations/{org}/groups/{group}/meetings/{meeting}): when and where, what
 * was on the agenda, who was there, the decisions, and the minutes. A group's meetings are its own
 * work: its people see them, and others only as the group's monitors, or the group above when the
 * group shares its work (the database rules decide). The annual report counts them, with the
 * number present and the decisions.
 */
data class Meeting(
    val id: String,
    /** "2026-10-26". */
    val date: String,
    /** When it begins (or began), "18:30", or "" when not said. */
    val time: String = "",
    /** [ORDINARY], [SPECIAL], [ANNUAL] (the annual general meeting) or [OTHER]. */
    val kind: String = ORDINARY,
    /**
     * Whether it has taken place. A meeting not yet held is its notice: when, where and the agenda,
     * shown to the group's people as coming up; attendance, decisions and minutes come after.
     */
    val held: Boolean = true,
    val title: String = "",
    val place: String = "",
    /** Agenda items, in order. */
    val agenda: List<String> = emptyList(),
    /** Who was there: the group's people by [GroupPerson.key]. */
    val present: List<String> = emptyList(),
    /** Others who came (guests, observers), by name. */
    val guests: List<String> = emptyList(),
    /** Decisions taken, in order: how each was reached, and whether it is shared. */
    val decisions: List<Decision> = emptyList(),
    /**
     * What was discussed or noted without a decision (reviewer, 2026-12-21: proceedings in three kinds, with decisions and
     * follow-ups). Seen by the group only, never shared, and never counted as decisions.
     */
    val discussed: List<Discussed> = emptyList(),
    /** Other notes from the discussion, written by hand; seen by the group only, never shared. */
    val minutes: String = "",
    /** What was agreed to be done, by whom and when, followed up until done. */
    val followUps: List<FollowUp> = emptyList(),
    /**
     * An official meeting is counted in the annual report and may be shared; an informal one is a
     * working discussion that stays inside the group. Meetings recorded before this was asked
     * were official.
     */
    val official: Boolean = true,
    /** The link to join a meeting held online (any service), or "". */
    val link: String = "",
    /** Where it is held: [IN_PERSON] (a [place]), [ONLINE] (a [link]) or [BOTH]; "" for those before this was asked. */
    val where: String = "",
    /** Who outside the group reads it once held: [ONLY_GROUP] or [EVERYONE]; official meetings only. */
    val audience: String = ONLY_GROUP,
    /** How many were in the group when it was recorded (for "7 of 9 present"); 0 when not known. */
    val total: Int = 0,
    /**
     * How many each committee (by id) needed present, kept when it was held (reviewer, 2026-12-28): a committee changing
     * its quorum later never changes whether a past meeting had one. Empty for meetings from before (counted as now).
     */
    val quorums: Map<String, Int> = emptyMap(),
    /** Its number among the group's official meetings of the year, "2026/01". */
    val number: String = "",
    /** When it ended, "10:22", or "". */
    val endTime: String = "",
    /** Who chaired it, by name. */
    val chair: String = "",
    /** Of those [present], who came late (by key). */
    val late: List<String> = emptyList(),
    /** Who sent apologies: absent, with notice (by key). */
    val apologies: List<String> = emptyList(),
    /** Said at the end of the minutes ("The online meeting cost nothing."). */
    val closingNote: String = "",
    /**
     * [DRAFT] while being recorded, [FOR_APPROVAL] once sent to those who approve ([approvers],
     * [approvalsNeeded] of them), [APPROVED] after: only then are its decisions and minutes
     * shared. Meetings recorded before approval existed count as approved.
     */
    val status: String = DRAFT,
    val approvers: List<String> = emptyList(),
    val approvalsNeeded: Int = 0,
    /** Who has approved it (emails). */
    val approvals: List<String> = emptyList(),
    /** Corrections the group's people asked for before it was approved. */
    val corrections: List<Correction> = emptyList(),
    /** Marked absent (by key): known not to be there, unlike those not yet marked during a live meeting. */
    val absent: List<String> = emptyList(),
    /**
     * Being held now in the app: started by a chair, who runs it ([runner], [runnerName]; the
     * first one is [chair]) until they hand it over or end it.
     */
    val live: Boolean = false,
    val runner: String = "",
    val runnerName: String = "",
    /** The votes taken in it, in order. */
    val votes: List<Vote> = emptyList(),
    /**
     * The vote open now ("" when none), whether it is secret, and when it closes by itself
     * (milliseconds since 1970, 0 for no timer): kept flat for the database rules, which let
     * only those marked present vote, once, while it is open.
     */
    val openVote: String = "",
    val openVoteSecret: Boolean = false,
    val openVoteEnds: Long = 0,
    /** The emails of those marked present who use the app (for the rules: they may vote). */
    val presentEmails: List<String> = emptyList(),
    /** Who may vote in the open vote when only one committee's members do (a joint meeting); empty: everyone present. */
    val openVoteEmails: List<String> = emptyList(),
    /** Cancelled before it took place, or not held after its date ("Not held"), with why. */
    val notHeld: Boolean = false,
    val notHeldReason: String = "",
    /** The ballot choices the open vote takes ([Vote.choices]); the database rules accept only these. */
    val openVoteChoices: List<String> = emptyList(),
    /**
     * Handing the chair over in a live meeting (owner, 2026-10-27): it changes only when the one
     * asked accepts. [chairOfferTo] (an email, with its name): the runner offers it to a chair
     * present. [chairAskedBy]: a chair present asks the runner for it (back).
     */
    val chairOfferTo: String = "",
    val chairOfferToName: String = "",
    val chairAskedBy: String = "",
    val chairAskedByName: String = "",
    /**
     * Recorded before the app and brought in from a file (owner, 2026-11-08): held and approved as it was,
     * [importId] its import (undone together), [importedOn] the day, and [recordedAs] the row as it was
     * written ("Agenda: 1: ..."), kept for audits. Those present no longer in the group are kept by name.
     */
    val imported: Boolean = false,
    val importId: String = "",
    val importedOn: String = "",
    val recordedAs: List<String> = emptyList(),
    /**
     * A joint meeting (agreed with the reviewer, 2026-12-21; owner, 2026-12-26): one record, kept by the committee that
     * organises it, with up to [MOST_JOINT] other committees taking part (ids) and outside organisations by name. Their
     * people are marked present here, each person once; each committee taking part reads it and lists it.
     */
    val jointWith: List<String> = emptyList(),
    val outsideOrgs: List<String> = emptyList(),
    /**
     * Invited from outside the committee (owner, 2026-12-30: "Taking part" is not only committees): up to
     * [MeetingInvites.MOST_SOURCES] groups ([MeetingInvites] sources: a group in People, the students, a quiz's
     * participants), their people as worked out when invited ([invitedPeople], key to name, each person once), and those
     * of them who came ([invitedPresent]). Kept apart from the committee's own attendance: they never count to its
     * quorum or its "present of" figure, and never vote.
     */
    val invited: List<String> = emptyList(),
    val invitedPeople: Map<String, String> = emptyMap(),
    /** The emails of those invited who use the app: they see the invitation on Home ([MeetingInvite]). */
    val invitedEmails: List<String> = emptyList(),
    val invitedPresent: List<String> = emptyList(),
    /** Each guest's person ([MeetingGuests]): id to the name as written in [guests]. */
    val guestIds: Map<String, String> = emptyMap()
) {
    val approved: Boolean get() = status == APPROVED

    /**
     * What approving covers: when and where, who came, the agenda, the decisions and how they
     * were reached, what was discussed, the notes and who took part. Whether a decision is shared,
     * follow-ups being done and corrections are not:
     * changing those needs no new approval.
     */
    val approvedContent: List<Any> get() = listOf(date, time, endTime, number, kind, title, place, agenda, present, late, apologies,
        absent, guests, chair, closingNote, decisions.map { it.copy(shared = true, sharedAlone = false) }, votes,
        // The rest of what the minutes say (reviewer, 2026-12-27): what was discussed, the notes, and who took part.
        discussed, minutes, jointWith, outsideOrgs, invited, invitedPeople, invitedEmails, invitedPresent,
        // Whether it was held, official and brought in from old records (reviewer, 2026-12-27), as the database keeps them.
        held, notHeld, official, imported)

    /** Waiting for its notice to be answered: its date has passed and it was neither held nor called off. */
    fun waitingToBeRecorded(today: String, now: String = ""): Boolean =
        !held && !live && !notHeld && date.isNotEmpty() && (date < today || (date == today && overAt(now)))

    /** How [key] is marked: [PRESENT], [LATE] (present, came late), [APOLOGIES], [ABSENT], or [NOT_MARKED]. */
    fun markOf(key: String): String = when (key) {
        in late -> if (key in present) LATE else NOT_MARKED
        in present -> PRESENT
        in apologies -> APOLOGIES
        in absent -> ABSENT
        else -> NOT_MARKED
    }

    /**
     * This meeting with [key] marked [mark]; those present who use the app ([emailOf]) are kept
     * flat in [presentEmails], so the database lets them vote.
     */
    fun marked(key: String, mark: String, emailOf: Map<String, String>): Meeting {
        val nowPresent = (present - key) + if (mark == PRESENT || mark == LATE) listOf(key) else emptyList()
        return copy(
            present = nowPresent,
            late = (late - key) + if (mark == LATE) listOf(key) else emptyList(),
            apologies = (apologies - key) + if (mark == APOLOGIES) listOf(key) else emptyList(),
            absent = (absent - key) + if (mark == ABSENT) listOf(key) else emptyList(),
            presentEmails = nowPresent.mapNotNull { emailOf[it] }.distinct()
        )
    }

    /**
     * Coming up: not held, not called off, not live, and not over: its date is later than [today], or today and its end
     * time (its start, with no end given) not yet passed at [now] ("14:30"; empty: not known, so all of today counts).
     * Reviewer, 2026-12-21: a meeting earlier today was still "Coming up" in the evening.
     */
    fun comingUp(today: String, now: String = ""): Boolean = !held && !notHeld && (live || date > today || (date == today && !overAt(now)))

    /** Today and already over at [now]: its end time, or its start with no end, is earlier. */
    private fun overAt(now: String): Boolean = now.isNotEmpty() && endTime.ifEmpty { time }.let { it.isNotEmpty() && it < now }

    /**
     * This meeting as saved after changes made on [before]: if what approving covers changed, it
     * goes (back) to those who approve, [approvers] needing [needed]; otherwise it keeps its state.
     */
    fun afterEdit(before: Meeting, approvers: List<String>, needed: Int): Meeting {
        // The database rules look at approved decisions one by one only up to [DECISIONS_CHECKED]; with more, any change
        // to them (sharing one included) goes back for approval, as the rules require.
        val manyChanged = decisions.size > DECISIONS_CHECKED && decisions != before.decisions
        return if (before.status != DRAFT && (approvedContent != before.approvedContent || manyChanged))
            copy(status = FOR_APPROVAL, approvers = approvers, approvalsNeeded = needed, approvals = emptyList())
        else this
    }
    /**
     * Whether something of it is shared outside the group: a held official meeting shared with
     * everyone, or an informal one with a decision shared on its own (the meeting stays private).
     */
    val sharedWithEveryone: Boolean get() = held && ((official && audience == EVERYONE) || (!official && decisions.any { it.sharedAlone }))

    /** Where it is held, worked out from the place and link for meetings recorded before this was asked. */
    val whereKind: String get() = where.ifEmpty {
        when {
            joinLink != null && place.isNotBlank() -> BOTH
            joinLink != null -> ONLINE
            else -> IN_PERSON
        }
    }

    /** The [link] when it can be opened (starts with https:// or http://), else null. */
    val joinLink: String? get() = link.trim().takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }

    companion object {
        /** How many decisions of approved minutes the database rules check one by one (they have no loops). */
        const val DECISIONS_CHECKED = 20
        /** The most committees taking part in a joint meeting besides the one keeping it (the database rules check each). */
        const val MOST_JOINT = 3
        const val ORDINARY = "ordinary"
        const val SPECIAL = "special"
        const val ANNUAL = "annual"
        const val OTHER = "other"
        val KINDS = listOf(ORDINARY, SPECIAL, ANNUAL, OTHER)
        const val ONLY_GROUP = ""
        const val EVERYONE = "@all"
        const val DRAFT = "draft"
        const val FOR_APPROVAL = "approval"
        const val APPROVED = "approved"
        const val PRESENT = "present"
        const val LATE = "late"
        const val APOLOGIES = "apologies"
        const val ABSENT = "absent"
        const val NOT_MARKED = ""
        const val IN_PERSON = "place"
        const val ONLINE = "online"
        const val BOTH = "both"

        /** The next number for an official meeting dated [date] among [existing]: "2026/03". */
        fun nextNumber(existing: List<Meeting>, date: String): String {
            val year = date.take(4)
            val last = existing.mapNotNull { m -> m.number.takeIf { it.startsWith("$year/") }?.substringAfter('/')?.toIntOrNull() }.maxOrNull() ?: 0
            return "$year/" + (last + 1).toString().padStart(2, '0')
        }

        /**
         * Every official meeting of [saved]'s year numbered in date order (owner, 2026-11-03: past meetings recorded
         * later must not take numbers out of order): [saved]'s own number, and the other meetings whose number changes
         * (id to new number). Meetings not official or not held have no number.
         */
        fun numbering(all: List<Meeting>, saved: Meeting): Pair<String, Map<String, String>> {
            if (!saved.held || !saved.official) return saved.number to emptyMap()
            val year = saved.date.take(4)
            val inYear = (all.filter { it.id != saved.id } + saved)
                .filter { it.held && it.official && !it.notHeld && it.date.startsWith(year) }
                .sortedWith(compareBy<Meeting> { it.date }.thenBy { it.time }.thenBy { it.id })
            val numbers = inYear.mapIndexed { i, m -> m.id to "$year/" + (i + 1).toString().padStart(2, '0') }.toMap()
            val changed = inYear.filter { it.id != saved.id && it.number != numbers[it.id] }.associate { it.id to numbers.getValue(it.id) }
            return numbers.getValue(saved.id) to changed
        }

        /**
         * An agenda item as shown, numbered by its place: a number typed at its start ("1. Budget", "2) Trip") is not
         * shown again (reviewer, 2026-12-21: "2. 1." on screen). What was typed is kept as it was.
         */
        fun agendaLine(index: Int, item: String): String = "${index + 1}. " + item.replaceFirst(TYPED_NUMBER, "").ifBlank { item }

        private val TYPED_NUMBER = Regex("""^\s*[0-9٠-٩]{1,3}\s*[.)\-:]\s*""")

        /** Lines typed one per line, without empty ones: agenda items, decisions, guests. */
        fun lines(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }
}

/**
 * A decision of a meeting: what was decided, about which agenda item, and how it was reached:
 * by vote (who proposed and seconded it, and the count), agreed by everyone, or by most without a
 * count. [shared]: shared with those outside the group with the meeting, or kept within it for now.
 */
data class Decision(
    val id: String,
    val text: String,
    /** The agenda item it is about (0 is the first), or -1. */
    val agendaItem: Int = -1,
    val how: String = BY_ALL,
    val proposedBy: String = "",
    val secondedBy: String = "",
    val inFavour: Int = 0,
    val against: Int = 0,
    val abstained: Int = 0,
    val shared: Boolean = true,
    /** Of an informal meeting (never shared itself): this decision is shared with everyone on its own. */
    val sharedAlone: Boolean = false,
    /** Chosen between options ([BY_CHOICE]): each option with who proposed it and its votes. */
    val options: List<VoteOption> = emptyList(),
    /**
     * The year whose annual report this decision approves, or "": marked by the recorder (reviewer, 2026-12-27: the
     * report's approval is linked to its decision, never found by its words).
     */
    val approvesReport: String = ""
) {
    /** A vote passes with more for than against; agreement needs no count. */
    val passed: Boolean get() = how != BY_VOTE || inFavour > against

    /** How many voted, those who abstained included (owner, 2026-10-27). */
    val voted: Int get() = (if (how == BY_CHOICE) options.sumOf { it.votes } else inFavour + against) + abstained

    /** The option chosen between options: the one with the most votes; null when none or a tie. */
    val chosen: VoteOption? get() = VoteOption.winner(options)

    companion object {
        const val BY_VOTE = "vote"
        const val BY_ALL = "all"
        const val BY_MOST = "most"
        /** Chosen between options (which team goes), not for or against one proposal. */
        const val BY_CHOICE = "choice"
        val HOWS = listOf(BY_VOTE, BY_CHOICE, BY_ALL, BY_MOST)

        fun newId(): String = "d" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * A vote in a meeting: what it is about (an agenda item or a few words), who proposed and seconded
 * it, whether it is secret (nobody sees who voted how, only who has voted), whether it is open,
 * and the count once closed. [decision]: the decision made from it, or "".
 */
data class Vote(
    val id: String,
    val about: String,
    val agendaItem: Int = -1,
    val proposedBy: String = "",
    val secondedBy: String = "",
    val secret: Boolean = false,
    val open: Boolean = true,
    val inFavour: Int = 0,
    val against: Int = 0,
    val abstained: Int = 0,
    val decision: String = "",
    /** A vote between these options (owner, 2026-10-27); empty: for or against. */
    val options: List<VoteOption> = emptyList(),
    /** Whether Abstain is offered (the group's setting when it was opened). */
    val abstain: Boolean = true,
    /**
     * At a joint meeting, the committee whose members present vote ("" everyone present; agreed with the reviewer,
     * 2026-12-21: voting per committee), and its name as said in the minutes.
     */
    val committee: String = "",
    val committeeName: String = ""
) {
    val passed: Boolean get() = inFavour > against
    val betweenOptions: Boolean get() = options.isNotEmpty()

    /** What a ballot may say: [FOR] and [AGAINST], or an option's id ([optionId]); and [ABSTAIN] when offered. */
    val choices: List<String> get() =
        (if (betweenOptions) options.indices.map { optionId(it) } else listOf(FOR, AGAINST)) + if (abstain) listOf(ABSTAIN) else emptyList()

    /** The decision this vote makes, said with its count. */
    fun toDecision(id: String = Decision.newId()) =
        if (betweenOptions) Decision(id, about, agendaItem, Decision.BY_CHOICE, abstained = abstained, options = options)
        else Decision(id, about, agendaItem, Decision.BY_VOTE, proposedBy, secondedBy, inFavour, against, abstained)

    companion object {
        const val FOR = "for"
        const val AGAINST = "against"
        const val ABSTAIN = "abstain"

        fun newId(): String = "v" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)

        /** A ballot's word for the option at [index]: "o0", "o1"... */
        fun optionId(index: Int) = "o$index"

        /** The [n]th ballot of vote [voteId] ("v1a2_3"): numbered, so the database rules allow one ballot per write. */
        fun ballotId(voteId: String, n: Long) = "${voteId}_$n"

        /** A vote offers at most this many options (a secret vote's count keeps o0 to o19; the rules check each). */
        const val MOST_OPTIONS = 20

        /** A secret vote's count (choice -> how many, and "n" in all) as the choices cast, for [counted]. */
        fun choicesFromTally(tally: Map<String, Any?>): List<String> =
            tally.filterKeys { it != "n" }.flatMap { (choice, many) -> List(((many as? Number)?.toInt() ?: 0).coerceAtLeast(0)) { choice } }

        /** The count of [ballots] ([FOR], [AGAINST], [ABSTAIN], or an option's id each). */
        fun counted(vote: Vote, ballots: List<String>) = vote.copy(inFavour = ballots.count { it == FOR },
            against = ballots.count { it == AGAINST }, abstained = ballots.count { it == ABSTAIN },
            options = vote.options.mapIndexed { index, o -> o.copy(votes = ballots.count { it == optionId(index) }) })
    }
}

/** One option of a vote between options: its words, who proposed it (optional) and its votes. */
data class VoteOption(val text: String, val proposedBy: String = "", val votes: Int = 0) {
    companion object {
        /** The option with the most votes; null when nobody voted for any, or two or more share the most (a tie). */
        fun winner(options: List<VoteOption>): VoteOption? {
            val most = options.maxOfOrNull { it.votes } ?: return null
            return options.filter { it.votes == most }.singleOrNull()?.takeIf { most > 0 }
        }

        fun write(o: VoteOption): Map<String, Any?> = mapOf("text" to o.text, "proposedBy" to o.proposedBy, "votes" to o.votes)

        fun read(v: Any?): List<VoteOption> = (v as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map {
            VoteOption(it["text"] as? String ?: "", it["proposedBy"] as? String ?: "", (it["votes"] as? Number)?.toInt() ?: 0)
        }
    }
}

/** A correction asked for by someone in the group ([byEmail]), and whether it has been made. */
data class Correction(val id: String, val by: String, val byEmail: String, val text: String, val done: Boolean = false) {
    companion object {
        fun newId(): String = "c" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** Something a meeting agreed to do: what, who does it, by when, and whether it is done. */
/** Something discussed or noted at a meeting: a title, notes, and the agenda item it is about (0 is the first), or -1. */
data class Discussed(val id: String, val title: String, val notes: String = "", val agendaItem: Int = -1) {
    companion object {
        fun newId(): String = "n" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/** [decision]: the id of the decision it carries out, or "" when it stands on its own. */
data class FollowUp(val id: String, val what: String, val who: String = "", val due: String = "", val done: Boolean = false,
                    val decision: String = "") {
    companion object {
        fun newId(): String = "f" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
    }
}

/**
 * How many of a group must be present for its decisions to count. [percent]: [value] is a share
 * of everyone in the group ("half": 50); otherwise a number of people. 0: no quorum is set.
 */
/** How many [groupId] needed present at [m]: as kept when it was held, else from its quorum now out of [total]. */
fun Meeting.neededOf(groupId: String, quorum: Quorum, total: Int): Int = quorums[groupId] ?: quorum.needed(total)

data class Quorum(val value: Int = 0, val percent: Boolean = true) {
    /** How many must be present out of [total]; 0 when no quorum is set. */
    fun needed(total: Int): Int = when {
        value <= 0 -> 0
        percent -> (total * value + 99) / 100
        else -> value
    }
}

/**
 * A meeting notice not yet out to the group (groups/{group}/notices/{id}): asked for by a chair
 * ([ASKED]: what they asked is kept in [asked]) or prepared by a planner and waiting for a chair's
 * approval ([WAITING]). Only the group's planners and chairs see it. Approved, or announced just as
 * a chair asked, it becomes the meeting (same id), in the same step.
 */
data class MeetingNotice(
    val id: String,
    val state: String,
    /** The notice as it stands (a meeting not yet held). */
    val meeting: Meeting,
    /** What the chair asked for, when a chair asked. */
    val asked: Meeting? = null,
    val askedBy: String = "",
    val preparedBy: String = "",
    /** When it was last sent (prepared, changed or asked for), in milliseconds; 0 not known yet. */
    val sentAt: Long = 0
) {
    companion object {
        const val ASKED = "asked"
        const val WAITING = "waiting"

        /**
         * Whether [planned] keeps everything a chair [asked] for: what they left empty the planner
         * fills in freely; what they gave must stay as it was. Then it needs no approval again.
         */
        fun keepsAsked(planned: Meeting, asked: Meeting?): Boolean {
            if (asked == null) return false
            fun same(a: String, p: String) = a.isBlank() || a.trim() == p.trim()
            return same(asked.date, planned.date) && same(asked.time, planned.time) && same(asked.title, planned.title) &&
                same(asked.place, planned.place) && same(asked.link, planned.link) &&
                (asked.agenda.isEmpty() || asked.agenda == planned.agenda)
        }
    }
}

/** A group's meeting, with the group's name, for Home (coming up, and latest). */
data class GroupMeeting(val groupId: String, val groupName: String, val meeting: Meeting)

/**
 * A meeting held lately, for Home: "Hingaa committee: met on 26 Oct 2026. 7 of 9 present. 3
 * decisions", or "minutes to follow" before it is approved.
 */
data class LatestMeeting(val groupId: String, val groupName: String, val meetingId: String, val date: String, val time: String,
    val present: Int, val total: Int, val decisions: Int, val approved: Boolean)

/** What Home shows of meetings: those coming up in this person's groups, and the latest held. */
object HomeMeetings {
    /** Notices of meetings from [today] on in this person's groups, soonest first, at most [count]. */
    fun coming(mine: List<GroupMeeting>, today: String, count: Int): List<GroupMeeting> =
        mine.filter { it.meeting.comingUp(today) }
            .sortedWith(compareBy({ it.meeting.date }, { it.meeting.time })).take(count)

    /**
     * For Home's "Today" (owner, 2026-12-18): meetings of [coming] later [today] that have not started, soonest first, as
     * (group, time); a meeting with no time set comes last.
     */
    fun laterToday(coming: List<GroupMeeting>, today: String): List<Pair<String, String>> =
        coming.filter { !it.meeting.live && it.meeting.date == today }
            .sortedWith(compareBy({ it.meeting.time.isBlank() }, { it.meeting.time }))
            .map { it.groupName to it.meeting.time }

    /**
     * The latest held meetings, newest first, at most [count]: those of this person's own groups
     * ([mine]) and those shared with everyone, each once. A record dated after [today] is a mistake in its date, not a
     * meeting held lately, so it waits for its date to be put right (reviewer, build 306: 8 Jan 2027 was listed in 2026).
     */
    fun latest(mine: List<GroupMeeting>, shared: List<SharedMeeting>, count: Int, today: String): List<LatestMeeting> =
        (mine.filter { it.meeting.held }.map { g ->
            val m = g.meeting
            LatestMeeting(g.groupId, g.groupName, m.id, m.date, m.time, m.present.size, m.total, m.decisions.size, m.approved)
        } + shared.filter { s -> mine.none { it.meeting.id == s.id } }.map { s ->
            LatestMeeting(s.groupId, s.groupName, s.id, s.date, s.time, s.present.size, s.total, s.decisions.size, s.approved)
        }).filter { it.date <= today }.sortedWith(compareByDescending<LatestMeeting> { it.date }.thenByDescending { it.time }).take(count)
}

/**
 * What a group shares of a held official meeting with everyone in the organisation
 * (organizations/{org}/sharedMeetings/{meeting}): when and where and who came, at once; once
 * approved, the decisions it shares and its minutes as written for those outside the group (never
 * the decisions it keeps, its notes or follow-ups).
 */
data class SharedMeeting(
    val id: String,
    val groupId: String,
    val groupName: String,
    val date: String,
    val time: String = "",
    val kind: String = Meeting.ORDINARY,
    val title: String = "",
    val place: String = "",
    /** The names of those present. */
    val present: List<String> = emptyList(),
    val total: Int = 0,
    val decisions: List<String> = emptyList(),
    val number: String = "",
    val approved: Boolean = false,
    /** The minutes, one line each; empty until approved. */
    val minutes: List<String> = emptyList()
)

/** A group's meetings, newest first, and recording, approving and correcting them; see [Meeting]. */
class MeetingsSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun meetings(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/meetings")

    /** The group's meetings, live, newest first. */
    fun watchList(orgId: String, groupId: String): Flow<Result<List<Meeting>>> =
        meetings(orgId, groupId).orderBy("date", Query.Direction.DESCENDING).watch { snapshot ->
            snapshot.documents.map { read(it.id, it.data.orEmpty()) }
        }

    /** The group's meetings dated from [since] on ("2026-09-26"): coming ones and recently held ones, for Home. */
    fun watchRecent(orgId: String, group: Group, since: String): Flow<Result<List<GroupMeeting>>> =
        meetings(orgId, group.id).whereGreaterThanOrEqualTo("date", since).watch { snapshot ->
            snapshot.documents.map { GroupMeeting(group.id, group.name, read(it.id, it.data.orEmpty())) }
        }

    private fun shared(orgId: String) = db.collection("organizations/$orgId/sharedMeetings")

    /** What [groupId] has shared with everyone, live (for those outside the group). */
    fun watchShared(orgId: String, groupId: String): Flow<Result<List<SharedMeeting>>> =
        shared(orgId).whereEqualTo("groupId", groupId).watch { snapshot ->
            snapshot.documents.map { readShared(it.id, it.data.orEmpty()) }.sortedWith(compareByDescending<SharedMeeting> { it.date }.thenByDescending { it.time })
        }

    /** One shared meeting, live (a budget opens the meeting that approved it); null when it is no longer shared. */
    fun watchSharedOne(orgId: String, meetingId: String): Flow<Result<SharedMeeting?>> =
        shared(orgId).document(meetingId).watch { doc -> doc.data?.let { readShared(doc.id, it) } }

    /** The newest meetings shared with everyone, from every group (for Home). */
    fun watchLatestShared(orgId: String, count: Long): Flow<Result<List<SharedMeeting>>> =
        shared(orgId).orderBy("date", Query.Direction.DESCENDING).limit(count).watch { snapshot ->
            snapshot.documents.map { readShared(it.id, it.data.orEmpty()) }
        }

    /**
     * Records a meeting, or saves changes to one, with a history entry naming the group and the
     * date. What is shared with everyone ([outside]: who came by name, and once approved the
     * shared decisions and minutes) is written or taken back with it, in the same step.
     */
    suspend fun save(orgId: String, group: Group, meeting: Meeting, isNew: Boolean, outside: SharedMeeting, actor: Actor,
                     /** Other meetings of the year whose number follows from this one's date (see [Meeting.numbering]), with whether each is shared. */
                     renumber: Map<String, String> = emptyMap(), sharedIds: Set<String> = emptySet(),
                     /** Whose time it takes while planned (see [Clashes]); null: none (held, or no time yet). */
                     busy: Clashes.Busy? = null,
                     /** The committees it was joint with as saved before, so one no longer taking part stops listing it. */
                     wasJointWith: List<String> = emptyList(),
                     /** Whether it invited anyone as saved before, so its invitation is taken off when it no longer does. */
                     wasInvited: Boolean = false,
                     /** Guests who become people in Guests with this meeting ([MeetingGuests]): id to name. */
                     newGuests: Map<String, String> = emptyMap()): ActionResult = try {
        // Offline, a write would be queued silently and finish later; ask the server first.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        val batch = db.batch()
            .set(meetings(orgId, group.id).document(meeting.id), write(meeting) + stamp(actor))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member", when {
                isNew -> "meeting.added"
                meeting.status == Meeting.FOR_APPROVAL && meeting.approvals.isEmpty() -> "meeting.for_approval"
                else -> "meeting.changed"
            }, group.name, listOf(meeting.date)))
        renumber.forEach { (id, number) ->
            batch.update(meetings(orgId, group.id).document(id), mapOf("number" to number) + stamp(actor))
            if (id in sharedIds) batch.update(shared(orgId).document(id), mapOf("number" to number) + stamp(actor))
        }
        if (meeting.sharedWithEveryone) batch.set(shared(orgId).document(meeting.id), writeShared(outside) + stamp(actor))
        else if (!isNew) batch.delete(shared(orgId).document(meeting.id))
        keepBusy(batch, orgId, group.id, meeting.id, busy, actor)
        keepJoint(batch, orgId, group, meeting, wasJointWith, actor)
        MeetingInvites.keep(batch, db, orgId, group, meeting, actor, wasInvited)
        newGuests.forEach { (id, name) -> batch.set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.GUESTS}/people/$id"), newGuest(name, group.id, meeting.id, actor)) }
        batch.commit().await()
        // A meeting planned straight away (not held yet): the group's people hear of it.
        if (isNew && !meeting.held) Push.tell(orgId, Push.MEETING, group.id, meeting.id)
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * Brings in past meetings ([MeetingsImport]), with what each shares with everyone ([outside]), in small batches,
     * and one history line. No notices or alerts go out: they were held long ago.
     */
    suspend fun importMeetings(orgId: String, group: Group, meetings: List<Meeting>, outside: (Meeting) -> SharedMeeting, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        meetings.chunked(200).forEach { chunk ->
            db.batch().apply {
                chunk.forEach { m ->
                    set(meetings(orgId, group.id).document(m.id), write(m) + stamp(actor))
                    if (m.sharedWithEveryone) set(shared(orgId).document(m.id), writeShared(outside(m)) + stamp(actor))
                }
            }.commit().await()
        }
        db.collection("organizations/$orgId/auditLog").document().set(historyEntry(actor, "member", "meetings.imported", group.name,
            listOf(meetings.size.toString()))).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Undoes an import: its meetings and what they shared are removed, with one history line. */
    suspend fun undoImport(orgId: String, group: Group, meetings: List<Meeting>, actor: Actor): ActionResult = try {
        meetings.chunked(200).forEach { chunk ->
            db.batch().apply { chunk.forEach { m -> delete(meetings(orgId, group.id).document(m.id)); delete(shared(orgId).document(m.id)) } }.commit().await()
        }
        db.collection("organizations/$orgId/auditLog").document().set(historyEntry(actor, "member", "meetings.import_undone", group.name,
            listOf(meetings.size.toString()))).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * This person approves the meeting; if theirs makes enough approvals, it is approved, and what
     * is shared with everyone ([outside], made for the approved meeting) is written with it.
     * Read and written in one step, so two people approving at once are both counted.
     */
    suspend fun approve(orgId: String, group: Group, meetingId: String, outside: (Meeting) -> SharedMeeting, actor: Actor): ActionResult = try {
        val ref = meetings(orgId, group.id).document(meetingId)
        db.runTransaction { tx ->
            val now = read(meetingId, tx.get(ref).data.orEmpty())
            if (now.status != Meeting.FOR_APPROVAL || actor.email in now.approvals) return@runTransaction
            val approvals = now.approvals + actor.email
            val done = approvals.size >= now.approvalsNeeded
            tx.update(ref, mapOf("approvals" to approvals, "status" to if (done) Meeting.APPROVED else Meeting.FOR_APPROVAL) + stamp(actor))
            val approved = now.copy(approvals = approvals, status = Meeting.APPROVED)
            if (done && approved.sharedWithEveryone) tx.set(shared(orgId).document(meetingId), writeShared(outside(approved)) + stamp(actor))
            tx.set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", if (done) "meeting.approved" else "meeting.approval", group.name, listOf(now.date)))
        }.await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Someone in the group asks for a correction ([text]) before the meeting is approved. */
    suspend fun askCorrection(orgId: String, group: Group, meetingId: String, by: String, text: String, actor: Actor): ActionResult = try {
        val ref = meetings(orgId, group.id).document(meetingId)
        db.runTransaction { tx ->
            val now = read(meetingId, tx.get(ref).data.orEmpty())
            val all = now.corrections + Correction(Correction.newId(), by, actor.email, text.trim())
            tx.update(ref, mapOf("corrections" to all.map { writeCorrection(it) }) + stamp(actor))
            tx.set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "meeting.correction", group.name, listOf(now.date)))
        }.await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** A new meeting's id, made before saving so the page can keep it. */
    fun newId(orgId: String, groupId: String): String = meetings(orgId, groupId).document().id

    /**
     * A change during a live meeting (attendance, a vote, a decision, handing over): read and
     * written in one step, so the chair and a minute taker changing things at once never undo
     * each other. [action] goes into the history only for starting and ending.
     */
    suspend fun changeLive(orgId: String, group: Group, meetingId: String, actor: Actor, action: String? = null,
                           outside: ((Meeting) -> SharedMeeting)? = null, change: (Meeting) -> Meeting): ActionResult = try {
        val ref = meetings(orgId, group.id).document(meetingId)
        db.runTransaction { tx ->
            val now = read(meetingId, tx.get(ref).data.orEmpty())
            val after = change(now)
            tx.set(ref, write(after) + stamp(actor))
            // Its invitation says what the meeting does (held, its day), in the same step.
            if (after.invited.isNotEmpty()) tx.set(MeetingInvites.doc(db, orgId, group.id, meetingId), MeetingInvites.write(group, after) + stamp(actor))
            // Ended and shared with everyone: who came goes out at once, as for one recorded after.
            if (outside != null && after.sharedWithEveryone) tx.set(shared(orgId).document(meetingId), writeShared(outside(after)) + stamp(actor))
            if (action != null) tx.set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", action, group.name, listOf(after.date)))
        }.await()
        if (action == STARTED) Push.tell(orgId, Push.MEETING, group.id, meetingId)
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** One meeting, live (for a meeting being held). */
    fun watchMeeting(orgId: String, groupId: String, meetingId: String): Flow<Result<Meeting>> =
        meetings(orgId, groupId).document(meetingId).watch { read(meetingId, it.data.orEmpty()) }

    /**
     * Closes the open vote: voting stops first, then the ballots are counted from the server and
     * the count kept with the vote, so no ballot arriving at the last moment is missed.
     */
    suspend fun closeVote(orgId: String, group: Group, meetingId: String, voteId: String, actor: Actor): ActionResult {
        val stopped = changeLive(orgId, group, meetingId, actor) { m -> if (m.openVote == voteId) m.copy(openVote = "", openVoteEnds = 0) else m }
        if (stopped !is ActionResult.Done) return stopped
        val ballots = try {
            val meeting = meetings(orgId, group.id).document(meetingId)
            // Named ballots (and unnamed ones of secret votes from before 2026-12-18), and a secret vote's count, which can
            // be read only now that voting has stopped.
            val named = meeting.collection("ballots").whereEqualTo("vote", voteId).get(Source.SERVER).await()
                .documents.mapNotNull { it.getString("choice") }
            val tally = meeting.collection("tally").document(voteId).get(Source.SERVER).await().data.orEmpty()
            named + Vote.choicesFromTally(tally)
        } catch (error: Exception) {
            return ActionResult.Problem(messageForDatabaseError(error))
        }
        return changeLive(orgId, group, meetingId, actor) { m ->
            m.copy(votes = m.votes.map { if (it.id == voteId) Vote.counted(it, ballots).copy(open = false) else it })
        }
    }

    /**
     * The choices cast so far in named vote [voteId] ([Vote.FOR], an option's id...), for the live count everyone sees,
     * as on a parliament's screen: a named ballot says who chose it anyway. Never for a secret vote (see castVote).
     */
    fun watchNamedChoices(orgId: String, groupId: String, meetingId: String, voteId: String): Flow<Result<List<String>>> =
        meetings(orgId, groupId).document(meetingId).collection("ballots").whereEqualTo("vote", voteId).watch { snapshot ->
            snapshot.documents.mapNotNull { it.getString("choice") }
        }

    /**
     * Checks this person in at a live meeting: their own record under it, never the meeting's (AGM, 2026-12-29), so a
     * hall of people checking in at once never queue on one record. The one running it marks them present from these.
     */
    suspend fun checkIn(orgId: String, groupId: String, meetingId: String, actor: Actor): ActionResult = try {
        meetings(orgId, groupId).document(meetingId).collection("checkins").document(actor.email)
            .set(mapOf("at" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Who has checked themselves in at a meeting (emails), live. */
    fun watchCheckIns(orgId: String, groupId: String, meetingId: String): Flow<Result<Set<String>>> =
        meetings(orgId, groupId).document(meetingId).collection("checkins").watch { snapshot -> snapshot.documents.map { it.id }.toSet() }

    /**
     * Sends this person's apologies for a meeting not yet held, with a reason (owner, 2026-12-29): their own record under
     * it. Sending again (a new reason) asks again: the earlier answer goes.
     */
    suspend fun sendApology(orgId: String, groupId: String, meetingId: String, reason: String, name: String, actor: Actor): ActionResult = try {
        apologies(orgId, groupId, meetingId).document(actor.email)
            .set(mapOf("reason" to reason.trim(), "name" to name, "at" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Takes this person's apologies back (before the meeting). */
    suspend fun withdrawApology(orgId: String, groupId: String, meetingId: String, actor: Actor): ActionResult = try {
        apologies(orgId, groupId, meetingId).document(actor.email).delete().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Accepts or declines [email]'s apologies, in this person's name (those who plan, chair or record its meetings). */
    suspend fun answerApology(orgId: String, groupId: String, meetingId: String, email: String, accepted: Boolean, actor: Actor): ActionResult = try {
        apologies(orgId, groupId, meetingId).document(email).update(mapOf("answer" to if (accepted) Apology.ACCEPTED else Apology.DECLINED,
            "answeredBy" to actor.email, "answeredAt" to FieldValue.serverTimestamp())).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Every apology for a meeting (for those who answer them), live; oldest first. */
    fun watchApologies(orgId: String, groupId: String, meetingId: String): Flow<Result<List<Apology>>> =
        apologies(orgId, groupId, meetingId).watch { snapshot -> snapshot.documents.map { Apology.read(it.id, it.data.orEmpty()) }.sortedBy { it.at } }

    /** This person's own apology for a meeting (null: none sent), live. */
    fun watchMyApology(orgId: String, groupId: String, meetingId: String, email: String): Flow<Result<Apology?>> =
        apologies(orgId, groupId, meetingId).document(email).watch { d -> if (d.exists()) Apology.read(d.id, d.data.orEmpty()) else null }

    private fun apologies(orgId: String, groupId: String, meetingId: String) = meetings(orgId, groupId).document(meetingId).collection("apologies")

    /** Who has voted in [voteId] (emails), not how. */
    fun watchVoters(orgId: String, groupId: String, meetingId: String, voteId: String): Flow<Result<Set<String>>> =
        meetings(orgId, groupId).document(meetingId).collection("voters").whereEqualTo("vote", voteId).watch { snapshot ->
            snapshot.documents.map { it.id.removePrefix(voteId + "_") }.toSet()
        }

    /**
     * Casts this person's vote, written together with their name among those who voted so the rules make sure it
     * happens once. A secret vote adds one to its choice on the vote's count (auditor, 2026-12-18: no ballot of its own
     * that someone watching could match to the voter; the count is read by nobody until the vote closes), added on the
     * server so nothing is read first. A named vote is a ballot with the name, numbered by the vote's count of ballots
     * (one write can hold only one), in a transaction so two people voting at once each get their own number.
     */
    suspend fun castVote(orgId: String, groupId: String, meetingId: String, vote: Vote, choice: String, name: String, actor: Actor): ActionResult = try {
        val meeting = meetings(orgId, groupId).document(meetingId)
        val voter = meeting.collection("voters").document(vote.id + "_" + actor.email)
        if (vote.secret) {
            db.batch()
                .set(voter, mapOf("vote" to vote.id))
                .set(meeting.collection("tally").document(vote.id), mapOf(choice to FieldValue.increment(1), "n" to FieldValue.increment(1)), SetOptions.merge())
                .commit().await()
        } else {
            val count = meeting.collection("ballotCount").document(vote.id)
            db.runTransaction { t ->
                val n = (t.get(count).getLong("n") ?: 0L) + 1
                t.set(voter, mapOf("vote" to vote.id))
                t.set(count, mapOf("n" to n))
                t.set(meeting.collection("ballots").document(Vote.ballotId(vote.id, n)), mapOf("vote" to vote.id, "choice" to choice, "name" to name))
            }.await()
        }
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** A guest of a meeting made a person in Guests, naming the meeting (the database checks the meeting names them). */
    private fun newGuest(name: String, groupId: String, meetingId: String, actor: Actor) = mapOf("name" to name.trim(), "status" to "current",
        "member" to false, "since" to Conditions.today(), "until" to "", "values" to emptyMap<String, Any>(),
        "fromGroup" to groupId, "fromMeeting" to meetingId) + stamp(actor)

    /** A new person's id in People, for a guest. */
    fun newPersonId(orgId: String): String = db.collection("organizations/$orgId/people").document().id

    /**
     * Links the guests of meetings recorded before guests were people ([MeetingGuests]): only the links and the new
     * people, written together, a meeting at a time; nothing else of the meeting changes. Best effort.
     */
    suspend fun linkGuests(orgId: String, group: Group, meeting: Meeting, links: Map<String, String>, made: Map<String, String>, actor: Actor) {
        runCatching {
            db.batch().apply {
                update(meetings(orgId, group.id).document(meeting.id), mapOf("guestIds" to links) + stamp(actor))
                made.forEach { (id, name) -> set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.GUESTS}/people/$id"), newGuest(name, group.id, meeting.id, actor)) }
            }.commit().await()
        }
    }

    /** Removes a meeting created by mistake (a notice not yet held, or a record still a draft), with a history entry. */
    suspend fun remove(orgId: String, group: Group, meeting: Meeting, actor: Actor): ActionResult = try {
        // Online only: removing offline would show it gone, then bring it back when refused.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        db.batch()
            .delete(meetings(orgId, group.id).document(meeting.id))
            .delete(shared(orgId).document(meeting.id))
            .delete(busyOf(orgId, group.id).document(meeting.id))
            .also { b -> meeting.jointWith.forEach { g -> b.delete(joint(orgId, g).document(meeting.id)) } }
            .also { b -> if (meeting.invited.isNotEmpty()) b.delete(MeetingInvites.doc(db, orgId, group.id, meeting.id)) }
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "meeting.removed", group.name, listOf(meeting.date)))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    private fun notices(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/notices")

    /** Where a committee taking part lists the joint meetings kept by others. */
    private fun joint(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/joint")

    /**
     * Lists [meeting] in each committee taking part, in the same step as the meeting itself (the database rules allow it
     * only so), and takes it off those no longer taking part.
     */
    private fun keepJoint(batch: com.google.firebase.firestore.WriteBatch, orgId: String, group: Group, meeting: Meeting,
                          was: List<String>, actor: Actor) {
        meeting.jointWith.forEach { g ->
            batch.set(joint(orgId, g).document(meeting.id), mapOf("from" to group.id, "fromName" to group.name, "date" to meeting.date,
                "title" to meeting.title, "held" to meeting.held) + stamp(actor))
        }
        (was - meeting.jointWith.toSet()).forEach { g -> batch.delete(joint(orgId, g).document(meeting.id)) }
    }

    /** The joint meetings other committees keep that [groupId] takes part in, newest first. */
    fun watchJoint(orgId: String, groupId: String): Flow<Result<List<JointMeeting>>> = joint(orgId, groupId).watch { s ->
        s.documents.map { readJoint(it.id, it.data.orEmpty()) }.sortedByDescending { it.date }
    }

    /** One meeting kept by [groupId], live: a joint meeting opened from a committee taking part. */
    fun watchOne(orgId: String, groupId: String, id: String): Flow<Result<Meeting?>> =
        meetings(orgId, groupId).document(id).watch { d -> d.takeIf { it.exists() }?.let { read(it.id, it.data.orEmpty()) } }

    /** A group's planned meetings' times (see [Clashes]): readable by everyone in the organisation, nothing else in them. */
    private fun busyOf(orgId: String, groupId: String) = db.collection("organizations/$orgId/groups/$groupId/busy")

    /** Writes [busy] for meeting [meetingId], or takes its record away when it no longer takes anyone's time (held, no time). */
    private fun keepBusy(batch: com.google.firebase.firestore.WriteBatch, orgId: String, groupId: String, meetingId: String,
                         busy: Clashes.Busy?, actor: Actor) {
        val doc = busyOf(orgId, groupId).document(meetingId)
        if (busy == null) batch.delete(doc)
        else batch.set(doc, mapOf("date" to busy.date, "from" to busy.from, "until" to busy.until, "people" to busy.people,
            "everyone" to busy.everyone) + stamp(actor))
    }

    /**
     * Planned meetings of [groupIds] from [today] on, live, for checking a new one against: a group whose records
     * cannot be read is left out, never failing the planning.
     */
    fun watchBusyTimes(orgId: String, groupIds: List<String>, today: String): Flow<List<Clashes.Busy>> =
        if (groupIds.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
        else kotlinx.coroutines.flow.combine(groupIds.map { groupId ->
            busyOf(orgId, groupId).whereGreaterThanOrEqualTo("date", today).watch { s ->
                s.documents.map { d ->
                    @Suppress("UNCHECKED_CAST")
                    Clashes.Busy(groupId, d.id, d.getString("date").orEmpty(), d.getString("from").orEmpty(), d.getString("until").orEmpty(),
                        (d.get("people") as? List<String>).orEmpty(), d.getBoolean("everyone") == true)
                }
            }
        }) { all -> all.flatMap { it.getOrNull().orEmpty() } }

    /** Notices not yet out to the group, live: for its planners and chairs only. */
    fun watchNotices(orgId: String, groupId: String): Flow<Result<List<MeetingNotice>>> = notices(orgId, groupId).watch { snapshot ->
        snapshot.documents.map { readNotice(it.id, it.data.orEmpty()) }.sortedWith(compareBy({ it.meeting.date }, { it.meeting.time }))
    }

    /** Saves a notice not yet out (asked for by a chair, or waiting for a chair's approval), with a history entry. */
    suspend fun saveNotice(orgId: String, group: Group, notice: MeetingNotice, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        db.batch()
            .set(notices(orgId, group.id).document(notice.id), writeNotice(notice) + stamp(actor))
            .set(db.collection("organizations/$orgId/auditLog").document(), historyEntry(actor, "member",
                if (notice.state == MeetingNotice.ASKED) "meeting.asked" else "meeting.notice_waiting", group.name, listOf(notice.meeting.date)))
            .commit().await()
        // Its chairs (waiting) or planners (asked) hear of it (owner, 2026-12-30: it showed nowhere).
        Push.tell(orgId, Push.MEETING_NOTICE, group.id, notice.id)
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Sends [meeting] out to the group as its notice; the notice it came from (if any) goes, in the same step. */
    suspend fun announce(orgId: String, group: Group, meeting: Meeting, actor: Actor, busy: Clashes.Busy? = null): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        db.batch()
            .set(meetings(orgId, group.id).document(meeting.id), write(meeting) + stamp(actor))
            .also { keepBusy(it, orgId, group.id, meeting.id, busy, actor) }
            .also { keepJoint(it, orgId, group, meeting, emptyList(), actor) }
            .also { MeetingInvites.keep(it, db, orgId, group, meeting, actor, wasInvited = false) }
            .delete(notices(orgId, group.id).document(meeting.id))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "meeting.announced", group.name, listOf(meeting.date)))
            .commit().await()
        Push.tell(orgId, Push.MEETING, group.id, meeting.id)
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /** Drops a notice that will not go out (no longer needed). */
    suspend fun dropNotice(orgId: String, group: Group, notice: MeetingNotice, actor: Actor): ActionResult = try {
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        db.batch()
            .delete(notices(orgId, group.id).document(notice.id))
            .set(db.collection("organizations/$orgId/auditLog").document(),
                historyEntry(actor, "member", "meeting.notice_dropped", group.name, listOf(notice.meeting.date)))
            .commit().await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    internal companion object {
        /** The history action of starting a live meeting; the group's people are notified of it. */
        const val STARTED = "meeting.started"

        fun stamp(actor: Actor): Map<String, Any> = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

        fun writeNotice(n: MeetingNotice): Map<String, Any?> = mapOf(
            "state" to n.state, "meeting" to write(n.meeting), "asked" to n.asked?.let { write(it) },
            "askedBy" to n.askedBy, "preparedBy" to n.preparedBy,
            // Kept flat for sorting and reading at a glance.
            "date" to n.meeting.date)

        fun readNotice(id: String, d: Map<String, Any?>): MeetingNotice {
            @Suppress("UNCHECKED_CAST")
            fun map(v: Any?) = (v as? Map<String, Any?>)
            return MeetingNotice(id, d["state"] as? String ?: MeetingNotice.WAITING,
                read(id, map(d["meeting"]).orEmpty()).copy(held = false), map(d["asked"])?.let { read(id, it).copy(held = false) },
                d["askedBy"] as? String ?: "", d["preparedBy"] as? String ?: "",
                (d["updatedAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0)
        }

        fun writeCorrection(c: Correction): Map<String, Any?> = mapOf("id" to c.id, "by" to c.by, "byEmail" to c.byEmail, "text" to c.text, "done" to c.done)

        fun writeDecision(d: Decision): Map<String, Any?> = mapOf("id" to d.id, "text" to d.text, "agendaItem" to d.agendaItem, "how" to d.how,
            "proposedBy" to d.proposedBy, "secondedBy" to d.secondedBy, "inFavour" to d.inFavour, "against" to d.against,
            "abstained" to d.abstained, "shared" to d.shared, "sharedAlone" to d.sharedAlone, "options" to d.options.map { VoteOption.write(it) },
            "approvesReport" to d.approvesReport)

        fun write(m: Meeting): Map<String, Any?> = mapOf(
            "date" to m.date, "time" to m.time, "kind" to m.kind, "held" to m.held,
            "title" to m.title, "place" to m.place, "agenda" to m.agenda,
            "present" to m.present, "guests" to m.guests, "decisions" to m.decisions.map { writeDecision(it) },
            "discussed" to m.discussed.map { mapOf("id" to it.id, "title" to it.title, "notes" to it.notes, "agendaItem" to it.agendaItem) },
            "minutes" to m.minutes,
            "followUps" to m.followUps.map { mapOf("id" to it.id, "what" to it.what, "who" to it.who, "due" to it.due, "done" to it.done,
                "decision" to it.decision) },
            "official" to m.official, "link" to m.link, "where" to m.where, "audience" to m.audience, "total" to m.total, "quorums" to m.quorums,
            "number" to m.number, "endTime" to m.endTime, "chair" to m.chair, "late" to m.late, "apologies" to m.apologies,
            "closingNote" to m.closingNote, "status" to m.status, "approvers" to m.approvers, "approvalsNeeded" to m.approvalsNeeded,
            "approvals" to m.approvals, "corrections" to m.corrections.map { writeCorrection(it) },
            "absent" to m.absent, "live" to m.live, "runner" to m.runner, "runnerName" to m.runnerName,
            "votes" to m.votes.map { writeVote(it) }, "openVote" to m.openVote, "openVoteSecret" to m.openVoteSecret, "openVoteEmails" to m.openVoteEmails,
            "openVoteEnds" to m.openVoteEnds, "presentEmails" to m.presentEmails,
            "notHeld" to m.notHeld, "notHeldReason" to m.notHeldReason, "openVoteChoices" to m.openVoteChoices,
            "chairOfferTo" to m.chairOfferTo, "chairOfferToName" to m.chairOfferToName,
            "chairAskedBy" to m.chairAskedBy, "chairAskedByName" to m.chairAskedByName
        ) + (if (m.imported) mapOf("imported" to true, "importId" to m.importId, "importedOn" to m.importedOn, "recordedAs" to m.recordedAs) else emptyMap()) +
            (if (m.jointWith.isNotEmpty() || m.outsideOrgs.isNotEmpty()) mapOf("jointWith" to m.jointWith, "outsideOrgs" to m.outsideOrgs) else emptyMap()) +
            // Written only once someone was invited, so meetings without invitations stay exactly as they were.
            (if (m.invited.isNotEmpty() || m.invitedPeople.isNotEmpty() || m.invitedPresent.isNotEmpty())
                mapOf("invited" to m.invited, "invitedPeople" to m.invitedPeople, "invitedEmails" to m.invitedEmails,
                    "invitedPresent" to m.invitedPresent) else emptyMap()) +
            (if (m.guestIds.isNotEmpty()) mapOf("guestIds" to m.guestIds) else emptyMap())

        fun writeVote(v: Vote): Map<String, Any?> = mapOf("id" to v.id, "about" to v.about, "agendaItem" to v.agendaItem,
            "proposedBy" to v.proposedBy, "secondedBy" to v.secondedBy, "secret" to v.secret, "open" to v.open,
            "inFavour" to v.inFavour, "against" to v.against, "abstained" to v.abstained, "decision" to v.decision,
            "options" to v.options.map { VoteOption.write(it) }, "abstain" to v.abstain) +
            (if (v.committee.isNotEmpty()) mapOf("committee" to v.committee, "committeeName" to v.committeeName) else emptyMap())

        /**
         * What [m] shares with everyone: who came by name ([presentNames]) at once; the decisions
         * it shares and its minutes for those outside ([minutes]) only once approved. Of an
         * informal meeting, only the decisions shared on their own, once approved: not who came,
         * nor minutes.
         */
        fun sharedOf(m: Meeting, group: Group, presentNames: List<String>, minutes: List<String>) =
            if (m.official) SharedMeeting(m.id, group.id, group.name, m.date, m.time, m.kind, m.title, m.place, presentNames, m.total,
                if (m.approved) m.decisions.filter { it.shared }.map { it.text } else emptyList(), m.number, m.approved,
                if (m.approved) minutes else emptyList())
            else SharedMeeting(m.id, group.id, group.name, m.date, m.time, m.kind, m.title,
                decisions = if (m.approved) m.decisions.filter { it.sharedAlone }.map { it.text } else emptyList(), approved = m.approved)

        fun writeShared(s: SharedMeeting): Map<String, Any?> = mapOf(
            "groupId" to s.groupId, "groupName" to s.groupName, "audience" to Meeting.EVERYONE,
            "date" to s.date, "time" to s.time, "kind" to s.kind, "title" to s.title, "place" to s.place,
            "present" to s.present, "total" to s.total, "decisions" to s.decisions,
            "number" to s.number, "approved" to s.approved, "minutes" to s.minutes
        )

        fun readShared(id: String, d: Map<String, Any?>): SharedMeeting {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            return SharedMeeting(id, d["groupId"] as? String ?: "", d["groupName"] as? String ?: "", d["date"] as? String ?: "",
                d["time"] as? String ?: "", d["kind"] as? String ?: Meeting.ORDINARY, d["title"] as? String ?: "",
                d["place"] as? String ?: "", strings(d["present"]), (d["total"] as? Number)?.toInt() ?: 0, strings(d["decisions"]),
                d["number"] as? String ?: "",
                // Shared before approval existed: what was shared then had been decided.
                d["approved"] as? Boolean ?: true,
                strings(d["minutes"]))
        }

        fun read(id: String, d: Map<String, Any?>): Meeting {
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            fun maps(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<Map<String, Any?>>()
            fun int(v: Any?) = (v as? Number)?.toInt() ?: 0
            return Meeting(
                id = id,
                date = d["date"] as? String ?: "",
                time = d["time"] as? String ?: "",
                kind = d["kind"] as? String ?: Meeting.ORDINARY,
                // Meetings recorded before notices existed were all held.
                held = d["held"] as? Boolean ?: true,
                title = d["title"] as? String ?: "",
                place = d["place"] as? String ?: "",
                agenda = strings(d["agenda"]),
                present = strings(d["present"]),
                guests = strings(d["guests"]),
                // Decisions written before they had parts were their words alone, agreed.
                decisions = (d["decisions"] as? List<*>).orEmpty().mapIndexedNotNull { index, v ->
                    when (v) {
                        is String -> Decision("d$index", v)
                        is Map<*, *> -> (v["id"] as? String)?.let {
                            Decision(it, v["text"] as? String ?: "", (v["agendaItem"] as? Number)?.toInt() ?: -1,
                                v["how"] as? String ?: Decision.BY_ALL, v["proposedBy"] as? String ?: "", v["secondedBy"] as? String ?: "",
                                int(v["inFavour"]), int(v["against"]), int(v["abstained"]), v["shared"] as? Boolean ?: true,
                                v["sharedAlone"] == true, VoteOption.read(v["options"]), v["approvesReport"] as? String ?: "")
                        }
                        else -> null
                    }
                },
                discussed = maps(d["discussed"]).mapNotNull { n ->
                    (n["id"] as? String)?.let { Discussed(it, n["title"] as? String ?: "", n["notes"] as? String ?: "", (n["agendaItem"] as? Number)?.toInt() ?: -1) }
                },
                minutes = d["minutes"] as? String ?: "",
                followUps = maps(d["followUps"]).mapNotNull { f ->
                    (f["id"] as? String)?.let {
                        FollowUp(it, f["what"] as? String ?: "", f["who"] as? String ?: "", f["due"] as? String ?: "", f["done"] == true,
                            f["decision"] as? String ?: "")
                    }
                },
                official = d["official"] as? Boolean ?: true,
                link = d["link"] as? String ?: "",
                where = d["where"] as? String ?: "",
                audience = d["audience"] as? String ?: Meeting.ONLY_GROUP,
                total = int(d["total"]),
                quorums = (d["quorums"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.let { key to it.toInt() } } }.toMap(),
                number = d["number"] as? String ?: "",
                endTime = d["endTime"] as? String ?: "",
                chair = d["chair"] as? String ?: "",
                late = strings(d["late"]),
                apologies = strings(d["apologies"]),
                closingNote = d["closingNote"] as? String ?: "",
                // Recorded before approval existed: taken as approved.
                status = d["status"] as? String ?: Meeting.APPROVED,
                approvers = strings(d["approvers"]),
                approvalsNeeded = int(d["approvalsNeeded"]),
                approvals = strings(d["approvals"]),
                corrections = maps(d["corrections"]).mapNotNull { c ->
                    (c["id"] as? String)?.let {
                        Correction(it, c["by"] as? String ?: "", c["byEmail"] as? String ?: "", c["text"] as? String ?: "", c["done"] == true)
                    }
                },
                absent = strings(d["absent"]),
                live = d["live"] == true,
                runner = d["runner"] as? String ?: "",
                runnerName = d["runnerName"] as? String ?: "",
                votes = maps(d["votes"]).mapNotNull { v ->
                    (v["id"] as? String)?.let {
                        Vote(it, v["about"] as? String ?: "", (v["agendaItem"] as? Number)?.toInt() ?: -1, v["proposedBy"] as? String ?: "",
                            v["secondedBy"] as? String ?: "", v["secret"] == true, v["open"] == true, int(v["inFavour"]), int(v["against"]),
                            int(v["abstained"]), v["decision"] as? String ?: "", VoteOption.read(v["options"]), v["abstain"] as? Boolean ?: true,
                            v["committee"] as? String ?: "", v["committeeName"] as? String ?: "")
                    }
                },
                openVote = d["openVote"] as? String ?: "",
                openVoteSecret = d["openVoteSecret"] == true,
                openVoteEmails = strings(d["openVoteEmails"]),
                openVoteEnds = (d["openVoteEnds"] as? Number)?.toLong() ?: 0,
                presentEmails = strings(d["presentEmails"]),
                notHeld = d["notHeld"] == true,
                notHeldReason = d["notHeldReason"] as? String ?: "",
                openVoteChoices = strings(d["openVoteChoices"]),
                chairOfferTo = d["chairOfferTo"] as? String ?: "",
                chairOfferToName = d["chairOfferToName"] as? String ?: "",
                chairAskedBy = d["chairAskedBy"] as? String ?: "",
                chairAskedByName = d["chairAskedByName"] as? String ?: "",
                imported = d["imported"] == true,
                importId = d["importId"] as? String ?: "",
                importedOn = d["importedOn"] as? String ?: "",
                recordedAs = strings(d["recordedAs"]),
                jointWith = strings(d["jointWith"]),
                outsideOrgs = strings(d["outsideOrgs"]),
                invited = strings(d["invited"]),
                invitedPeople = (d["invitedPeople"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }.toMap(),
                invitedEmails = strings(d["invitedEmails"]),
                invitedPresent = strings(d["invitedPresent"]),
                guestIds = (d["guestIds"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? String)?.let { key to it } } }.toMap()
            )
        }

        /** A joint meeting as listed in a committee taking part: kept by [from] (named [fromName]). */
        fun readJoint(id: String, d: Map<String, Any?>): JointMeeting = JointMeeting(id, d["from"] as? String ?: "", d["fromName"] as? String ?: "",
            d["date"] as? String ?: "", d["title"] as? String ?: "", d["held"] != false)
    }
}

/**
 * Something about a committee's meetings waiting for this person (owner, 2026-12-30), shown in Inbox: a notice a planner
 * prepared, for its chairs to approve ([NOTICE]); a meeting a chair asked for, for its planners ([ASKED]); minutes this
 * person is asked to approve and has not ([MINUTES]). [id]: the notice's or the meeting's, opened from Inbox.
 */
data class MeetingWaiting(val kind: String, val groupId: String, val groupName: String, val id: String) {
    companion object {
        const val NOTICE = "notice"
        const val ASKED = "asked"
        const val MINUTES = "minutes"

        /** Of [notices] in [group]: those waiting for a chair, when this person chairs it ([chairs]); asked ones otherwise. */
        fun ofNotices(group: Group, notices: List<MeetingNotice>, chairs: Boolean): List<MeetingWaiting> = notices.mapNotNull { n ->
            when {
                n.state == MeetingNotice.WAITING && chairs -> MeetingWaiting(NOTICE, group.id, group.name, n.id)
                n.state == MeetingNotice.ASKED && !chairs -> MeetingWaiting(ASKED, group.id, group.name, n.id)
                else -> null
            }
        }

        /** Minutes in [meetings] sent for approval that [email] is asked to approve and has not yet. */
        fun ofMinutes(meetings: List<GroupMeeting>, email: String): List<MeetingWaiting> = meetings.filter { g ->
            g.meeting.status == Meeting.FOR_APPROVAL && g.meeting.approvers.any { it.equals(email, true) } &&
                g.meeting.approvals.none { it.equals(email, true) }
        }.map { MeetingWaiting(MINUTES, it.groupId, it.groupName, it.meeting.id) }
    }
}

/** A joint meeting listed in a committee taking part, opened from the committee that keeps it ([from]). */
data class JointMeeting(val id: String, val from: String, val fromName: String, val date: String, val title: String, val held: Boolean)

/** Someone's apologies for a meeting not yet held: why, and the answer of those who plan, chair or record it ("" waiting). */
data class Apology(val email: String, val name: String, val reason: String, val answer: String = "", val at: Long = 0) {
    val accepted: Boolean get() = answer == ACCEPTED
    val waiting: Boolean get() = answer.isEmpty()

    companion object {
        const val ACCEPTED = "accepted"
        const val DECLINED = "declined"

        fun read(email: String, d: Map<String, Any?>) = Apology(email, d["name"] as? String ?: "", d["reason"] as? String ?: "",
            (d["answer"] as? String)?.takeIf { it == ACCEPTED || it == DECLINED }.orEmpty(),
            (d["at"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0)

        /** The group's people (keys) whose apologies were accepted, from [emails] (key -> email): marked when attendance is taken. */
        fun acceptedKeys(apologies: List<Apology>, emails: Map<String, String>): List<String> {
            val accepted = apologies.filter { it.accepted }.map { it.email.lowercase() }.toSet()
            return emails.filterValues { it.lowercase() in accepted }.keys.toList()
        }
    }
}
