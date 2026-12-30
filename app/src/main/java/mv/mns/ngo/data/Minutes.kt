package mv.mns.ngo.data

/**
 * How a group's minutes are written (owner, 2026-10-26): not one text full of codes, but parts
 * (date, who was present, the decisions...) that are turned on, put in order and given headings
 * in the organisation's own words, and a few sentences: the title, and how a decision was reached.
 * Words in square brackets in those sentences ([proposer], [for]...) are filled in. A group with no
 * template of its own uses the default, made in the app's language.
 */
data class MinutesTemplate(
    val parts: List<TemplatePart>,
    /** "[group] meeting [number]"; also [title]. */
    val title: String,
    /** How a decision by vote is said: [proposer], [seconder], [for], [against], [abstained], [voted], [present], [result]. */
    val byVote: String,
    val byAll: String,
    val byMost: String,
    val passed: String,
    val notPassed: String,
    /** Said after a decision kept within the group, in the group's own copy. */
    val kept: String,
    /**
     * How a choice between options is said: [options], [results], [chosen], [voted], [abstained],
     * [present]. "" (a template saved before these existed): the default's.
     */
    val byChoice: String = "",
    /** Said as [chosen] when two or more options share the most votes. */
    val tie: String = "",
    /** How dates are written ([DATE_FULL], [DATE_DASHES], [DATE_PLAIN]): BVISM writes "19-January-2026" (owner, 2026-12-29). */
    val dateStyle: String = DATE_FULL
) {
    /** Its parts' headings, so a reading page can show them as headings. */
    val headings: Set<String> get() = parts.map { it.heading.trim() }.filter { it.isNotEmpty() }.toSet()

    /** Complete: every part ([withAllParts]) and the sentences added since it was saved, from [default]. */
    fun completed(default: MinutesTemplate): MinutesTemplate = withAllParts(default.parts)
        .copy(byChoice = byChoice.ifBlank { default.byChoice }, tie = tie.ifBlank { default.tie })

    /** Every part, those this template does not know (added to the app later) at the end, turned off. */
    fun withAllParts(defaults: List<TemplatePart>): MinutesTemplate {
        val known = parts.filter { it.part in PARTS }.distinctBy { it.part }
        return copy(parts = known + defaults.filter { d -> known.none { it.part == d.part } }.map { it.copy(on = false) })
    }

    companion object {
        const val TITLE = "title"
        const val DATE = "date"
        /** "Monday, 19 January 2026". */
        const val DATE_FULL = ""
        /** "19-January-2026". */
        const val DATE_DASHES = "dashes"
        /** "19 January 2026". */
        const val DATE_PLAIN = "plain"
        const val BEGAN = "began"
        const val ENDED = "ended"
        const val PLACE = "place"
        const val PRESENT = "present"
        const val LATE = "late"
        const val APOLOGIES = "apologies"
        const val ABSENT = "absent"
        const val GUESTS = "guests"
        const val AGENDA = "agenda"
        const val DECISIONS = "decisions"
        const val FOLLOW_UPS = "followUps"
        const val NOTES = "notes"
        const val CHAIR = "chair"
        const val CLOSING = "closing"

        /** Every part, in the order a new template has them. */
        val PARTS = listOf(TITLE, DATE, BEGAN, PLACE, PRESENT, LATE, APOLOGIES, ABSENT, GUESTS, AGENDA, DECISIONS, FOLLOW_UPS,
            NOTES, ENDED, CHAIR, CLOSING)

        /** Parts kept for the group's own copy: never in what is shared outside it. */
        val GROUP_ONLY = setOf(FOLLOW_UPS, NOTES)

        /** The words that can be filled in, for those writing the sentences. */
        val WORDS = listOf("[group]", "[number]", "[title]", "[proposer]", "[seconder]", "[for]", "[against]", "[abstained]", "[voted]",
            "[present]", "[result]", "[options]", "[results]", "[chosen]")
    }
}

/** A part of the minutes: whether it is written, and its heading. */
data class TemplatePart(val part: String, val on: Boolean = true, val heading: String = "")

/**
 * Writes a meeting's minutes, one line each. [names]: key -> name of the group's people;
 * [date] says a date in the reader's words. [outside]: for those outside the group: the decisions
 * kept within it, the notes and the follow-ups are left out. A part with nothing to say is left out.
 */
object Minutes {
    fun write(
        template: MinutesTemplate,
        meeting: Meeting,
        groupName: String,
        names: Map<String, String>,
        date: (String) -> String,
        outside: Boolean,
        /** The tasks given from this meeting (owner, 2026-12-18): what, for whom, by when; listed with its follow-ups. */
        tasks: List<WorkTask> = emptyList(),
        /** A joint meeting: "Held together with ..." in the reader's words, said under its title; "" for others. */
        together: String = ""
    ): List<String> = buildList {
        fun name(key: String) = names[key] ?: key
        val presentNames = meeting.present.map { name(it) }
        // Absent: those of the group not present and who sent no apologies.
        val absentNames = if (meeting.imported) emptyList() // the group then is not the group now
            else names.keys.filter { it !in meeting.present && it !in meeting.apologies }.map { name(it) }
        fun one(heading: String, value: String) { if (value.isNotBlank()) add(if (heading.isBlank()) value else "$heading: $value") }
        fun many(heading: String, values: List<String>) {
            if (values.isEmpty()) return
            if (heading.isNotBlank()) add(heading)
            values.forEachIndexed { index, v -> add(Meeting.agendaLine(index, v)) }
        }
        template.parts.filter { it.on && !(outside && it.part in MinutesTemplate.GROUP_ONLY) }.forEach { p ->
            when (p.part) {
                MinutesTemplate.TITLE -> add(fill(template.title, mapOf("[group]" to groupName, "[number]" to meeting.number,
                    "[title]" to meeting.title)).replace(Regex("\\s+"), " ").trim()).also { if (together.isNotBlank()) add(together) }
                MinutesTemplate.DATE -> one(p.heading, if (meeting.date.isEmpty()) "" else date(meeting.date))
                MinutesTemplate.BEGAN -> one(p.heading, meeting.time)
                MinutesTemplate.ENDED -> one(p.heading, meeting.endTime)
                MinutesTemplate.PLACE -> one(p.heading, listOf(meeting.place, meeting.joinLink?.let { serviceOf(it) }.orEmpty())
                    .filter { it.isNotBlank() }.joinToString(", "))
                MinutesTemplate.PRESENT -> many(p.heading, presentNames)
                MinutesTemplate.LATE -> many(p.heading, meeting.late.filter { it in meeting.present }.map { name(it) })
                MinutesTemplate.APOLOGIES -> many(p.heading, meeting.apologies.map { name(it) })
                MinutesTemplate.ABSENT -> many(p.heading, absentNames)
                // Those invited who came are the meeting's guests too (owner, 2026-12-30), named as kept when invited.
                MinutesTemplate.GUESTS -> many(p.heading, meeting.invitedPresent.mapNotNull { meeting.invitedPeople[it] } + meeting.guests)
                MinutesTemplate.AGENDA -> many(p.heading, meeting.agenda)
                MinutesTemplate.DECISIONS -> {
                    val shown = meeting.decisions.filter { !outside || it.shared }
                    if (shown.isNotEmpty()) {
                        if (p.heading.isNotBlank()) add(p.heading)
                        shown.forEachIndexed { index, d ->
                            add("${index + 1}. ${d.text}")
                            // A decision brought in from old minutes is read as it was written, its vote in its own words
                            // (owner, 2026-12-29): no sentence is added unless its way was recorded since.
                            val asWritten = meeting.imported && d.how == Decision.BY_ALL
                            val said = if (asWritten) "" else how(template, d, meeting.present.size)
                            val line = listOf(said, if (!d.shared) template.kept else "").filter { it.isNotBlank() }.joinToString(" ")
                            if (line.isNotEmpty()) add(line)
                        }
                    }
                }
                MinutesTemplate.FOLLOW_UPS -> many(p.heading, meeting.followUps.map { f ->
                    listOf(f.what, f.who, if (f.due.isEmpty()) "" else date(f.due)).filter { it.isNotBlank() }.joinToString(", ")
                } + tasks.filter { !it.cancelled }.sortedBy { it.createdAt }.map { t ->
                    listOf(t.title, t.toNames.joinToString(", "), if (t.due.isEmpty()) "" else date(t.due)).filter { it.isNotBlank() }.joinToString(", ")
                })
                // What was discussed or noted, then the notes written by hand: both for the group only (GROUP_ONLY).
                MinutesTemplate.NOTES -> if (meeting.minutes.isNotBlank() || meeting.discussed.isNotEmpty()) {
                    if (p.heading.isNotBlank()) add(p.heading)
                    meeting.discussed.forEachIndexed { index, n ->
                        // Numbered once, even when the title came from the agenda with its own number (reviewer, 2026-12-27).
                        add(Meeting.agendaLine(index, n.title))
                        if (n.notes.isNotBlank()) add(n.notes.trim())
                    }
                    if (meeting.minutes.isNotBlank()) add(meeting.minutes.trim())
                }
                MinutesTemplate.CHAIR -> one(p.heading, meeting.chair)
                MinutesTemplate.CLOSING -> one(p.heading, meeting.closingNote.trim())
            }
        }
    }

    /** How [d] was reached, in the template's sentence, with names and numbers filled in. */
    fun how(template: MinutesTemplate, d: Decision, present: Int): String = when (d.how) {
        // The result's own words first, so they may hold numbers too (owner, 2026-12-29, BVISM's minutes: "passed by a
        // majority of [for] of the [voted] who voted", and other words when it did not pass).
        Decision.BY_VOTE -> fill(fill(template.byVote, mapOf("[result]" to if (d.passed) template.passed else template.notPassed)), mapOf(
            "[proposer]" to d.proposedBy.ifBlank { "—" }, "[seconder]" to d.secondedBy.ifBlank { "—" },
            "[for]" to d.inFavour.toString(), "[against]" to d.against.toString(), "[abstained]" to d.abstained.toString(),
            "[voted]" to d.voted.toString(), "[present]" to present.toString()))
        // "Team A (proposed by Ali), Team B"; "Team A 5, Team B 3".
        Decision.BY_CHOICE -> fill(template.byChoice, mapOf(
            "[options]" to d.options.joinToString(", ") { o -> if (o.proposedBy.isBlank()) o.text else "${o.text} (${o.proposedBy})" },
            "[results]" to d.options.joinToString(", ") { "${it.text} ${it.votes}" },
            "[chosen]" to (d.chosen?.text ?: template.tie), "[voted]" to d.voted.toString(),
            "[abstained]" to d.abstained.toString(), "[present]" to present.toString()))
        Decision.BY_MOST -> template.byMost
        else -> template.byAll
    }

    private fun fill(text: String, words: Map<String, String>): String =
        words.entries.fold(text) { acc, (word, value) -> acc.replace(word, value, ignoreCase = true) }

    /** The service a meeting link is on, said by name ("Google Meet"); else the site's address. */
    fun serviceOf(link: String): String {
        val host = link.substringAfter("://").substringBefore('/').lowercase().removePrefix("www.")
        return when {
            host == "meet.google.com" -> "Google Meet"
            host.endsWith("zoom.us") -> "Zoom"
            host == "teams.microsoft.com" || host == "teams.live.com" -> "Microsoft Teams"
            host.endsWith("webex.com") -> "Webex"
            host == "meet.jit.si" -> "Jitsi Meet"
            host.endsWith("whatsapp.com") -> "WhatsApp"
            host.endsWith("t.me") || host.endsWith("telegram.me") -> "Telegram"
            else -> host
        }
    }
}
