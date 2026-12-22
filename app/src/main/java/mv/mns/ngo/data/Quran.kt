package mv.mns.ngo.data

/**
 * The surahs of the Quran, for noting what a student recited or memorised by choosing the surah and its verses (owner,
 * 2026-12-12: typed by hand, a surah's name was spelt differently each time). Names as commonly written in English
 * letters; each with how many verses it has (the usual count, 6236 in all).
 */
object Quran {
    data class Surah(val number: Int, val name: String, val verses: Int)

    val SURAHS: List<Surah> = listOf(
        "Al-Fatihah" to 7, "Al-Baqarah" to 286, "Al-Imran" to 200, "An-Nisa" to 176, "Al-Ma'idah" to 120, "Al-An'am" to 165,
        "Al-A'raf" to 206, "Al-Anfal" to 75, "At-Tawbah" to 129, "Yunus" to 109, "Hud" to 123, "Yusuf" to 111, "Ar-Ra'd" to 43,
        "Ibrahim" to 52, "Al-Hijr" to 99, "An-Nahl" to 128, "Al-Isra" to 111, "Al-Kahf" to 110, "Maryam" to 98, "Ta-Ha" to 135,
        "Al-Anbiya" to 112, "Al-Hajj" to 78, "Al-Mu'minun" to 118, "An-Nur" to 64, "Al-Furqan" to 77, "Ash-Shu'ara" to 227,
        "An-Naml" to 93, "Al-Qasas" to 88, "Al-Ankabut" to 69, "Ar-Rum" to 60, "Luqman" to 34, "As-Sajdah" to 30, "Al-Ahzab" to 73,
        "Saba" to 54, "Fatir" to 45, "Ya-Sin" to 83, "As-Saffat" to 182, "Sad" to 88, "Az-Zumar" to 75, "Ghafir" to 85,
        "Fussilat" to 54, "Ash-Shura" to 53, "Az-Zukhruf" to 89, "Ad-Dukhan" to 59, "Al-Jathiyah" to 37, "Al-Ahqaf" to 35,
        "Muhammad" to 38, "Al-Fath" to 29, "Al-Hujurat" to 18, "Qaf" to 45, "Adh-Dhariyat" to 60, "At-Tur" to 49, "An-Najm" to 62,
        "Al-Qamar" to 55, "Ar-Rahman" to 78, "Al-Waqi'ah" to 96, "Al-Hadid" to 29, "Al-Mujadilah" to 22, "Al-Hashr" to 24,
        "Al-Mumtahanah" to 13, "As-Saff" to 14, "Al-Jumu'ah" to 11, "Al-Munafiqun" to 11, "At-Taghabun" to 18, "At-Talaq" to 12,
        "At-Tahrim" to 12, "Al-Mulk" to 30, "Al-Qalam" to 52, "Al-Haqqah" to 52, "Al-Ma'arij" to 44, "Nuh" to 28, "Al-Jinn" to 28,
        "Al-Muzzammil" to 20, "Al-Muddaththir" to 56, "Al-Qiyamah" to 40, "Al-Insan" to 31, "Al-Mursalat" to 50, "An-Naba" to 40,
        "An-Nazi'at" to 46, "Abasa" to 42, "At-Takwir" to 29, "Al-Infitar" to 19, "Al-Mutaffifin" to 36, "Al-Inshiqaq" to 25,
        "Al-Buruj" to 22, "At-Tariq" to 17, "Al-A'la" to 19, "Al-Ghashiyah" to 26, "Al-Fajr" to 30, "Al-Balad" to 20,
        "Ash-Shams" to 15, "Al-Layl" to 21, "Ad-Duha" to 11, "Ash-Sharh" to 8, "At-Tin" to 8, "Al-Alaq" to 19, "Al-Qadr" to 5,
        "Al-Bayyinah" to 8, "Az-Zalzalah" to 8, "Al-Adiyat" to 11, "Al-Qari'ah" to 11, "At-Takathur" to 8, "Al-Asr" to 3,
        "Al-Humazah" to 9, "Al-Fil" to 5, "Quraysh" to 4, "Al-Ma'un" to 7, "Al-Kawthar" to 3, "Al-Kafirun" to 6, "An-Nasr" to 3,
        "Al-Masad" to 5, "Al-Ikhlas" to 4, "Al-Falaq" to 5, "An-Nas" to 6
    ).mapIndexed { i, (name, verses) -> Surah(i + 1, name, verses) }

    /**
     * What was recited: from verse [from] of surah [surah] to verse [to] of surah [toSurah] (numbers). Most days stay in
     * one surah; one can run on into the next ones (owner, 2026-12-16: from Al-Fatihah 2 to Al-Baqarah 10).
     */
    /** A verse of a surah, in the Quran's order. */
    data class Place(val surah: Int, val verse: Int) : Comparable<Place> {
        val fits: Boolean get() = surah in 1..SURAHS.size && verse in 1..SURAHS[surah - 1].verses
        override fun compareTo(other: Place): Int = compareValuesBy(this, other, { it.surah }, { it.verse })
    }

    data class Recited(val surah: Int, val from: Int, val to: Int, val toSurah: Int = surah) {
        /** Whether it is a real stretch: each verse within its surah, and the end not before the start. */
        val fits: Boolean get() = surah in 1..SURAHS.size && toSurah in surah..SURAHS.size && from in 1..SURAHS[surah - 1].verses &&
            to in 1..SURAHS[toSurah - 1].verses && (toSurah > surah || to >= from)
    }

    /**
     * What a note says was recited, when it begins with a surah's name followed by its verses ("Al-Mulk, verses 1 to
     * 10"), or runs on into another surah ("Al-Fatihah, verse 2 to Al-Baqarah, verse 10"), in any language the app writes
     * it in, so the next day can start where the student stopped; null otherwise.
     */
    fun recited(note: String): Recited? {
        val t = note.trim()
        val s = SURAHS.sortedByDescending { it.name.length }.firstOrNull { t.startsWith(it.name, ignoreCase = true) } ?: return null
        val rest = t.substring(s.name.length)
        fun numbers(text: String) = Regex("\\d+").findAll(text).map { it.value.toInt() }.toList()
        // A second surah named after the first verse: where it ends. A name followed by a letter is part of a longer one
        // (An-Nas in An-Nasr).
        val later = SURAHS.mapNotNull { x -> Regex(Regex.escape(x.name) + "(?![\\p{L}'])", RegexOption.IGNORE_CASE).find(rest)?.let { it.range.first to x } }
            .minWithOrNull(compareBy<Pair<Int, Surah>> { it.first }.thenByDescending { it.second.name.length })
        if (later != null) {
            val from = numbers(rest.substring(0, later.first)).firstOrNull()
            val to = numbers(rest.substring(later.first + later.second.name.length)).firstOrNull()
            val run = if (from != null && to != null) Recited(s.number, from, to, later.second.number) else null
            // A second surah named: the day runs on into it, or the note is not understood (never read as one surah).
            return run?.takeIf { it.fits }
        }
        val n = numbers(rest).take(2)
        val from = n.getOrNull(0) ?: return null
        return Recited(s.number, from, n.getOrNull(1) ?: from).takeIf { it.fits }
    }

    /** Where to go on from after [last]: the next verse of the surah it ended in; null once that surah is finished (the teacher chooses). */
    fun next(last: Recited): Recited? = SURAHS[last.toSurah - 1].takeIf { last.to < it.verses }?.let { Recited(it.number, last.to + 1, last.to + 1) }

    /** Where each of the 30 parts (juz) begins: its surah and verse, the usual division. */
    private val PART_STARTS = listOf(1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148, 5 to 82, 6 to 111, 7 to 88, 8 to 41,
        9 to 93, 11 to 6, 12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1, 25 to 21, 27 to 56, 29 to 46, 33 to 31, 36 to 28,
        39 to 32, 41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1)

    /** The part (juz, 1 to 30) verse [verse] of surah [surah] is in. */
    fun partOf(surah: Int, verse: Int): Int =
        PART_STARTS.indexOfLast { (s, v) -> s < surah || (s == surah && v <= verse) } + 1
}

/**
 * What each student has memorised, from the days (owner, 2026-12-13: noted once, on each day, never typed again): the
 * parts each day's surah and verses are in, together with what was noted as memorised before (from part, to part).
 */
object MemorisedDays {
    /** [key]'s days with a surah and verses chosen, newest first: the day and what was recited. */
    fun recited(key: String, sessions: List<ClassSession>): List<Pair<String, Quran.Recited>> =
        sessions.sortedByDescending { it.date }.mapNotNull { s -> s.notes[key]?.let { Quran.recited(it) }?.let { s.date to it } }

    /** Each of [keys]' memorised parts: [kept] (noted before) widened by the parts of their days; none for neither. */
    fun ranges(kept: Map<String, Memorised>, sessions: List<ClassSession>, keys: List<String>): Map<String, Memorised> =
        keys.mapNotNull { k ->
            val days = recited(k, sessions).flatMap { (_, r) -> listOf(Quran.Place(r.surah, r.from), Quran.Place(r.toSurah, r.to)) }
            val before = kept[k]
            val parts = days.map { Quran.partOf(it.surah, it.verse) } + before?.let { listOf(it.low, it.high) }.orEmpty()
            // Where it begins and ends is known when what was noted before says it too (or nothing was noted before).
            val places = if (before == null || before.start != null && before.end != null) days + listOfNotNull(before?.start, before?.end) else emptyList()
            if (parts.isEmpty()) null else k to Memorised(parts.min(), parts.max(), places.minOrNull(), places.maxOrNull())
        }.toMap()
}
