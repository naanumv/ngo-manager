package mv.mns.ngo.data

/**
 * A record's name in other languages (owner, 2026-12-29: committees, positions, budgets, members, as the organisation's
 * profile has had since 2026-12-21). One main name as typed, and any language the app offers its own name, kept by
 * language code ("dv", "en", later "hi", "ar"...), so adding a language to the app adds a box everywhere and no form
 * changes. Each screen and document shows the name in its own language, the main name when that one is empty.
 */
object OtherNames {
    const val LIMIT = 200
    /** At most this many languages kept on one record (the database rules hold the same). */
    const val MOST = 12

    /** The saved form: trimmed, empty ones left out. */
    fun write(names: Map<String, String>): Map<String, String> =
        names.mapValues { it.value.trim().take(LIMIT) }.filterValues { it.isNotEmpty() }.entries.take(MOST).associate { it.key to it.value }

    fun read(value: Any?): Map<String, String> = (value as? Map<*, *>).orEmpty().entries
        .mapNotNull { (k, v) -> if (k is String && v is String && v.isNotBlank()) k to v else null }.toMap()

    /** The name in [language], else the main name. */
    fun shown(main: String, names: Map<String, String>, language: String): String = names[language]?.trim()?.ifEmpty { null } ?: main
}
