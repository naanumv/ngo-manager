package mv.mns.ngo.data

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

/*
 * How the organisation's documents look (owner, 2026-12-18: "different NGOs prefer different colours, layouts, their
 * own logos... a professional default, changed in settings"), as offices brand their letterheads and invoice systems
 * their templates: the organisation's look set once (logo, colours, font, letterhead, footer) and used by every
 * document, and each kind of document's own design (its layout and which parts it shows), set where that document lives.
 * Chosen, never dragged, with a picture of the page after each choice: the same for those who see the screen and those
 * who listen to it.
 */

/**
 * The organisation's look: its [logo] (a small picture kept in the database, like members' photos), its [main] and
 * [accent] colours, its [font] ([Looks.SANS] or [Looks.SERIF]), the [letterhead] lines under its name (address,
 * registration) and the [footer] at the bottom of each page (phone, email, website).
 */
data class OrgLook(
    val logo: ByteArray? = null,
    val main: Int = Looks.NAVY,
    val accent: Int = Looks.TEAL,
    val font: String = Looks.SANS,
    val letterhead: String = "",
    val footer: String = "",
    /** Which kept version this is, when read from one (lookVersions): the look an issued letter was issued with. */
    val version: String = "",
    /** The organisation's own letterhead (owner, 2026-12-20), used on every document instead of a layout's heading. */
    val head: Letterhead = Letterhead()
) {
    override fun equals(other: Any?): Boolean = other is OrgLook && main == other.main && accent == other.accent && font == other.font &&
        letterhead == other.letterhead && footer == other.footer && (logo?.contentEquals(other.logo ?: ByteArray(0)) ?: (other.logo == null)) &&
        head == other.head
    override fun hashCode(): Int = listOf(main, accent, font, letterhead, footer, logo?.contentHashCode(), head).hashCode()
}

/**
 * A letterhead the organisation lays out itself (owner, 2026-12-20: "different NGOs, different letterheads and footers,
 * adjustable as much as they want"), or a picture of the one it already has ([kind]). Its own: an optional line above
 * everything ([top], such as the Bismillah), the logo on the [logoSide], the organisation's names ([names], one per
 * line, the first larger), a block of lines on the left ([left], an address in English, say) and on the right ([right],
 * the same in Dhivehi), then a line in [line] colour, [lineWidth] 1 to 4; and at the foot of each page a [motto] over a
 * line of the same colour. A picture: [picture] across the top of the first page, as it is.
 */
data class Letterhead(val kind: String = "", val top: String = "", val logoSide: String = RIGHT, val names: String = "",
                      val left: String = "", val right: String = "", val line: Int = Looks.ORANGE, val lineWidth: Int = 2,
                      val motto: String = "", val picture: ByteArray? = null,
                      /** Whether the look holds one at all (read from it): a kept version then copies it, as the rules ask. */
                      val kept: Boolean = false,
                      /** What its designer put on the first page of every document, anywhere (owner, 2026-12-20). */
                      val elements: List<DesignElement> = emptyList()) {
    val own: Boolean get() = kind == OWN
    val asPicture: Boolean get() = kind == PICTURE && picture != null

    /** As kept (the picture apart, as bytes). */
    fun stored(): Map<String, Any> = mapOf("kind" to kind, "top" to top, "logoSide" to logoSide, "names" to names, "left" to left,
        "right" to right, "line" to (line.toLong() and 0xFFFFFFFF), "lineWidth" to lineWidth, "motto" to motto,
        "elements" to DesignElement.storedAll(elements))

    override fun equals(other: Any?): Boolean = other is Letterhead && kind == other.kind && top == other.top && logoSide == other.logoSide &&
        names == other.names && left == other.left && right == other.right && line == other.line && lineWidth == other.lineWidth &&
        motto == other.motto && (picture?.contentEquals(other.picture ?: ByteArray(0)) ?: (other.picture == null)) && elements == other.elements
    override fun hashCode(): Int = listOf(kind, top, logoSide, names, left, right, line, lineWidth, motto, picture?.contentHashCode(), elements).hashCode()

    companion object {
        const val OWN = "own"
        const val PICTURE = "picture"
        const val LEFT = "left"
        const val RIGHT = "right"
        const val CENTRE = "centre"
        /** The biggest letterhead picture kept (the app makes it a JPEG about 200 KB); the database rules take no more. */
        const val PICTURE_LIMIT = 307_200

        fun read(value: Any?, picture: ByteArray?): Letterhead {
            val m = value as? Map<*, *> ?: return Letterhead(picture = picture, kept = picture != null)
            fun text(key: String) = m[key] as? String ?: ""
            return Letterhead(text("kind"), text("top"), text("logoSide").takeIf { it in listOf(LEFT, RIGHT, CENTRE) } ?: RIGHT, text("names"),
                text("left"), text("right"), (m["line"] as? Number)?.toLong()?.toInt() ?: Looks.ORANGE,
                ((m["lineWidth"] as? Number)?.toInt() ?: 2).coerceIn(1, 4), text("motto"), picture, kept = true,
                elements = DesignElement.readAll(m["elements"]))
        }
    }
}

/**
 * One kind of document's design: its [layout] ([Looks.CLASSIC], [Looks.MODERN] or [Looks.SIMPLE]) and the parts it
 * shows, each on unless turned off ([Looks.PART_LOGO], [Looks.PART_FOOTER] and the document's own, such as a report
 * card's attendance).
 */
data class DocDesign(val layout: String = Looks.CLASSIC, val hidden: Set<String> = emptySet(),
                     /** Its own colours (owner, 2026-12-20: each kind of certificate in its own colours), or null: the organisation's. */
                     val main: Int? = null, val accent: Int? = null,
                     /** What its designer added on the first page, anywhere on it (owner, 2026-12-20): words, lines, shapes, pictures. */
                     val elements: List<DesignElement> = emptyList()) {
    fun shows(part: String) = part !in hidden
    fun showing(part: String, on: Boolean) = copy(hidden = if (on) hidden - part else hidden + part)

    /** The organisation's look in this design's own colours where it has them (logo, font and letterhead stay). */
    fun on(look: OrgLook): OrgLook = if (main == null && accent == null) look else look.copy(main = main ?: look.main, accent = accent ?: look.accent)

    /** As kept; the parts always, so taking the last one off is kept too. */
    fun stored(): Map<String, Any> = mapOf("layout" to layout, "hidden" to hidden.sorted()) +
        listOfNotNull(main?.let { "main" to (it.toLong() and 0xFFFFFFFF) }, accent?.let { "accent" to (it.toLong() and 0xFFFFFFFF) },
            "elements" to DesignElement.storedAll(elements))

    companion object {
        fun read(value: Any?): DocDesign {
            val m = value as? Map<*, *> ?: return DocDesign()
            return DocDesign((m["layout"] as? String)?.takeIf { it in Looks.LAYOUTS } ?: Looks.CLASSIC,
                (m["hidden"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
                (m["main"] as? Number)?.toLong()?.toInt(), (m["accent"] as? Number)?.toLong()?.toInt(), DesignElement.readAll(m["elements"]))
        }
    }
}

/**
 * One thing a designer put on a document's pages (the first, every one, or every one after the first) (owner, 2026-12-20: "draw something, write something, anywhere,
 * any font, as other design tools do"): words in a box ([TEXT]), a line, a box or a circle ([LINE], [BOX], [CIRCLE]) or
 * a picture ([PICTURE]). [x], [y], [w] and [h] are in points from the page's top left (an A4 page is 595 by 842). Words have
 * a [font] (one of [Looks.FONTS]), a [size], [bold], [italic], a [colour] and an [align]ment; shapes a line [colour] and
 * [thickness], and a [fill] (null: none). Moved and sized by dragging on the page, or by buttons in the list of parts.
 */
data class DesignElement(val id: String, val kind: String, val x: Float, val y: Float, val w: Float, val h: Float,
                         val text: String = "", val font: String = Looks.SANS, val size: Float = 14f, val bold: Boolean = false,
                         val italic: Boolean = false, val colour: Int = 0xFF000000.toInt(), val align: String = START,
                         val thickness: Float = 1.5f, val fill: Int? = null, val picture: ByteArray? = null,
                         /**
                          * A drawing's strokes ([DRAWING]), each its points as 0 to 1 across and down its box, so it moves and
                          * sizes with the box.
                          */
                         val strokes: List<List<Pair<Float, Float>>> = emptyList(),
                         /** On which pages (owner, 2026-12-20: designing after the first page too): [FIRST], [EVERY] or [AFTER_FIRST]. */
                         val pages: String = FIRST) {
    /** Whether it is drawn on page [number] (counted from 1). */
    fun on(number: Int): Boolean = when (pages) { EVERY -> true; AFTER_FIRST -> number > 1; else -> number == 1 }

    override fun equals(other: Any?): Boolean = other is DesignElement && id == other.id && kind == other.kind && x == other.x && y == other.y &&
        w == other.w && h == other.h && text == other.text && font == other.font && size == other.size && bold == other.bold &&
        italic == other.italic && colour == other.colour && align == other.align && thickness == other.thickness && fill == other.fill &&
        (picture?.contentEquals(other.picture ?: ByteArray(0)) ?: (other.picture == null)) && strokes == other.strokes && pages == other.pages
    override fun hashCode(): Int = listOf(id, kind, x, y, w, h, text, font, size, bold, italic, colour, align, thickness, fill, picture?.contentHashCode(), strokes, pages).hashCode()

    /** Kept inside the page: never outside it, never smaller than a few points. */
    /**
     * Placed on the page by an edge or its middle (reviewer, 2026-12-27: alignment tools), within [MARGIN] of the
     * paper's edge; [how]: one of the ALIGN_ values.
     */
    fun aligned(how: String): DesignElement = when (how) {
        ALIGN_LEFT -> copy(x = MARGIN)
        ALIGN_CENTRE -> copy(x = (PAGE_W - w) / 2)
        ALIGN_RIGHT -> copy(x = PAGE_W - MARGIN - w)
        ALIGN_TOP -> copy(y = MARGIN)
        ALIGN_MIDDLE -> copy(y = (PAGE_H - h) / 2)
        ALIGN_BOTTOM -> copy(y = PAGE_H - MARGIN - h)
        else -> this
    }.placed()

    fun placed(): DesignElement {
        val width = w.coerceIn(4f, PAGE_W); val height = h.coerceIn(if (kind == LINE) 0f else 4f, PAGE_H)
        return copy(w = width, h = height, x = x.coerceIn(0f, PAGE_W - width), y = y.coerceIn(0f, PAGE_H - height))
    }

    companion object {
        const val TEXT = "text"
        const val LINE = "line"
        const val BOX = "box"
        const val CIRCLE = "circle"
        const val PICTURE = "picture"
        const val DRAWING = "drawing"
        const val FIRST = "first"
        const val EVERY = "every"
        const val AFTER_FIRST = "after"
        val KINDS = listOf(TEXT, LINE, BOX, CIRCLE, PICTURE, DRAWING)
        /** A drawing keeps at most this many points in all, enough for a sketch or a signature-like flourish. */
        const val MOST_POINTS = 1500
        const val START = "start"
        const val CENTRE = "centre"
        const val END = "end"
        const val PAGE_W = 595f
        const val PAGE_H = 842f
        /** The usual space left at the paper's edges, as documents print it. */
        const val MARGIN = 40f
        const val ALIGN_LEFT = "left"
        const val ALIGN_CENTRE = "centre"
        const val ALIGN_RIGHT = "right"
        const val ALIGN_TOP = "top"
        const val ALIGN_MIDDLE = "middle"
        const val ALIGN_BOTTOM = "bottom"
        val ALIGNS = listOf(ALIGN_LEFT, ALIGN_CENTRE, ALIGN_RIGHT, ALIGN_TOP, ALIGN_MIDDLE, ALIGN_BOTTOM)
        /** At most this many on one page, and pictures this big (kept with the design, and with each document given with it). */
        const val MOST = 40
        const val PICTURE_LIMIT = 61_440

        fun newId(): String = "e" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)

        fun storedAll(list: List<DesignElement>): List<Map<String, Any>> = list.take(MOST).map { e ->
            mapOf("id" to e.id, "kind" to e.kind, "x" to e.x.toDouble(), "y" to e.y.toDouble(), "w" to e.w.toDouble(), "h" to e.h.toDouble(),
                "text" to e.text.take(1000), "font" to e.font, "size" to e.size.toDouble(), "bold" to e.bold, "italic" to e.italic,
                "colour" to (e.colour.toLong() and 0xFFFFFFFF), "align" to e.align, "thickness" to e.thickness.toDouble(), "pages" to e.pages) +
                listOfNotNull(e.fill?.let { "fill" to (it.toLong() and 0xFFFFFFFF) },
                    e.picture?.let { "picture" to com.google.firebase.firestore.Blob.fromBytes(it) },
                    // Each stroke as one list of numbers, across then down, three decimals (the database keeps no lists in lists).
                    e.strokes.takeIf { it.isNotEmpty() }?.let { "strokes" to it.map { st -> st.joinToString(" ") { (a, b) -> "%.3f,%.3f".format(java.util.Locale.ROOT, a, b) } } })
        }

        fun readAll(value: Any?): List<DesignElement> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull { m ->
            fun f(key: String, default: Float) = (m[key] as? Number)?.toFloat() ?: default
            val kind = (m["kind"] as? String)?.takeIf { it in KINDS } ?: return@mapNotNull null
            DesignElement(m["id"] as? String ?: newId(), kind, f("x", 0f), f("y", 0f), f("w", 100f), f("h", 20f), m["text"] as? String ?: "",
                (m["font"] as? String)?.takeIf { it in Looks.FONTS } ?: Looks.SANS, f("size", 14f), m["bold"] == true, m["italic"] == true,
                (m["colour"] as? Number)?.toLong()?.toInt() ?: 0xFF000000.toInt(), (m["align"] as? String)?.takeIf { it in listOf(START, CENTRE, END) } ?: START,
                f("thickness", 1.5f), (m["fill"] as? Number)?.toLong()?.toInt(),
                (m["picture"] as? com.google.firebase.firestore.Blob)?.toBytes() ?: (m["picture"] as? ByteArray),
                (m["strokes"] as? List<*>).orEmpty().filterIsInstance<String>().map { st ->
                    st.split(' ').mapNotNull { p -> p.split(',').takeIf { it.size == 2 }?.let { (a, b) -> a.toFloatOrNull()?.let { x -> b.toFloatOrNull()?.let { y -> x to y } } } }
                }.filter { it.size > 1 },
                (m["pages"] as? String)?.takeIf { it in listOf(FIRST, EVERY, AFTER_FIRST) } ?: FIRST)
        }.take(MOST)
    }
}

object Looks {
    const val CLASSIC = "classic"
    const val MODERN = "modern"
    const val SIMPLE = "simple"
    val LAYOUTS = listOf(CLASSIC, MODERN, SIMPLE)

    const val SANS = "sans"
    const val SERIF = "serif"
    /** Fonts for a designer's words (owner, 2026-12-20: "any font, handwriting"), all carried in the app. */
    const val SCRIPT = "script"
    const val HANDWRITING = "handwriting"
    const val CASUAL = "casual"
    const val MONO = "mono"
    val FONTS = listOf(SANS, SERIF, SCRIPT, HANDWRITING, CASUAL, MONO)

    const val PART_LOGO = "logo"
    const val PART_FOOTER = "footer"
    const val PART_SIGNATURES = "signatures"
    const val PART_ATTENDANCE = "attendance"
    const val PART_GRADE = "grade"
    const val PART_PLACE = "place"
    const val PART_TESTS = "tests"
    /** What a report card's design may leave out, in the order its page offers them. */
    val CARD_PARTS = listOf(PART_LOGO, PART_PLACE, PART_GRADE, PART_ATTENDANCE, PART_TESTS, PART_FOOTER)

    /** The biggest logo kept (the app makes it about 60 KB); the database rules take no more. */
    const val LOGO_LIMIT = 153_600

    const val NAVY = 0xFF143047.toInt()
    const val TEAL = 0xFF087F80.toInt()
    // Dark enough to read on white paper (4.5 to 1); a brighter brand orange is typed as its code.
    const val ORANGE = 0xFFB85A0A.toInt()

    /** Colours offered by name (the app's words for each are in [mv.mns.ngo.ui.documents]); any other by its code. */
    val COLOURS: List<Pair<String, Int>> = listOf(
        "navy" to NAVY, "teal" to TEAL, "maroon" to 0xFF7A1F2B.toInt(), "forest" to 0xFF22613A.toInt(),
        "royal" to 0xFF1F4FA8.toInt(), "purple" to 0xFF5B2C83.toInt(), "gold" to 0xFF8A6A12.toInt(), "orange" to ORANGE, "charcoal" to 0xFF333333.toInt(),
        "black" to 0xFF000000.toInt())

    /** "#087F80" for [colour]; and a typed code back to a colour (null when not a colour). */
    fun code(colour: Int): String = "#%06X".format(colour and 0xFFFFFF)
    fun parse(code: String): Int? = code.trim().removePrefix("#").takeIf { it.length == 6 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }
        ?.toLong(16)?.let { (0xFF000000 or it).toInt() }

    private fun channel(c: Int): Double = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
    private fun luminance(colour: Int): Double =
        0.2126 * channel((colour shr 16) and 0xFF) + 0.7152 * channel((colour shr 8) and 0xFF) + 0.0722 * channel(colour and 0xFF)

    /** How readable [a] is on [b] (or the other way): 1 to 21, as the web's accessibility guidelines count it. */
    fun contrast(a: Int, b: Int): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    /** Black or white, whichever reads better on [colour]: the words on a coloured band are always readable. */
    fun textOn(colour: Int): Int = if (contrast(colour, 0xFF000000.toInt()) >= contrast(colour, 0xFFFFFFFF.toInt())) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()

    /** A colour used for words on white paper (headings, table heads) is readable there: at least 4.5 to 1. */
    fun readableOnPaper(colour: Int): Boolean = contrast(colour, 0xFFFFFFFF.toInt()) >= 4.5
}

/**
 * Reads and changes the organisation's look (settings/look, by those who run the organisation). Live (owner, 2026-12-18):
 * each change is saved at once, only the part changed, so two people choosing together see each other's choices and
 * never undo them. The look a letter is issued with is kept as a version that never changes (lookVersions).
 */
class LookSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun doc(orgId: String) = db.document("organizations/$orgId/settings/look")

    fun watch(orgId: String): Flow<Result<OrgLook>> = doc(orgId).watch { lookOf(it) }

    /** A kept version (an issued letter's look); null when it cannot be read (the letter is then shown with today's). */
    suspend fun version(orgId: String, id: String): OrgLook? = runCatching {
        db.document("organizations/$orgId/lookVersions/$id").get().await().takeIf { it.exists() }?.let { lookOf(it).copy(version = id) }
    }.getOrNull()

    /**
     * Changes the parts of the look in [changes] (keys as stored: "logo", "main", "accent", "font", "letterhead",
     * "footer"; a null logo takes it off), the rest as the others left it.
     */
    suspend fun change(orgId: String, changes: Map<String, Any?>, actor: Actor): ActionResult = try {
        val fields = changes.mapValues { (key, value) ->
            when {
                key == "logo" || key == "headPicture" -> (value as? ByteArray)?.let { Blob.fromBytes(it) } ?: FieldValue.delete()
                value is Int -> value.toLong() and 0xFFFFFFFF
                value is String -> value.trim().take(if (key == "letterhead") 500 else 300)
                else -> value
            }
        }
        // The first change makes the look: its standard parts come with it, so the rules see a whole look.
        val start = if (doc(orgId).get().await().exists()) emptyMap() else mapOf("main" to (Looks.NAVY.toLong() and 0xFFFFFFFF),
            "accent" to (Looks.TEAL.toLong() and 0xFFFFFFFF), "font" to Looks.SANS, "letterhead" to "", "footer" to "")
        doc(orgId).set(start + fields + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()),
            com.google.firebase.firestore.SetOptions.merge()).await()
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    /**
     * The look as it is now, kept as a version for a letter being issued: its id is drawn from its contents, so the same
     * look is kept once however many letters use it. Null when it could not be kept (the letter then shows today's look).
     */
    suspend fun keep(orgId: String, look: OrgLook, actor: Actor, forClass: String? = null, forCertificate: String? = null): String? = runCatching {
        val id = idOf(look)
        val ref = db.document("organizations/$orgId/lookVersions/$id")
        if (!ref.get().await().exists()) {
            ref.set(buildMap {
                look.logo?.let { put("logo", Blob.fromBytes(it)) }
                put("main", look.main.toLong() and 0xFFFFFFFF)
                put("accent", look.accent.toLong() and 0xFFFFFFFF)
                put("font", look.font)
                put("letterhead", look.letterhead)
                put("footer", look.footer)
                if (look.head.kept) put("head", look.head.stored())
                look.head.picture?.let { put("headPicture", Blob.fromBytes(it)) }
                // A class's report cards released by its teachers: the rules let them keep the look for that class.
                forClass?.let { put("cls", it) }
                // A certificate's look kept by one who gives that kind of certificate (the rules ask about that kind).
                forCertificate?.let { put("kind", it) }
                put("updatedBy", actor.uid)
                put("updatedAt", FieldValue.serverTimestamp())
            }).await()
        }
        id
    }.getOrNull()

    companion object {
        fun lookOf(d: DocumentSnapshot): OrgLook = if (!d.exists()) OrgLook() else OrgLook(
            logo = d.getBlob("logo")?.toBytes(),
            main = d.getLong("main")?.toInt() ?: Looks.NAVY,
            accent = d.getLong("accent")?.toInt() ?: Looks.TEAL,
            font = d.getString("font")?.takeIf { it == Looks.SERIF } ?: Looks.SANS,
            letterhead = d.getString("letterhead").orEmpty(),
            footer = d.getString("footer").orEmpty(),
            head = Letterhead.read(d.get("head"), d.getBlob("headPicture")?.toBytes()))

        /** A look's version id, from its contents: the same look always has the same id. */
        fun idOf(look: OrgLook): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            digest.update(listOf(look.main, look.accent, look.font, look.letterhead, look.footer).joinToString("\u0000").toByteArray())
            look.logo?.let { digest.update(it) }
            // The letterhead only when the organisation has one, so looks kept before it have the same id as before.
            if (look.head.kept) {
                digest.update(look.head.stored().toSortedMap().toString().toByteArray())
                look.head.picture?.let { digest.update(it) }
            }
            return "v" + digest.digest().joinToString("") { "%02x".format(it) }.take(24)
        }
    }
}

/**
 * Each class's report card design (owner, 2026-12-18: "for every class a setting"), at cardDesigns/{class}. Live: a
 * change saves only what changed (the layout, or one part shown or left out), so two people choosing together never
 * undo each other; using a design for other classes copies it whole.
 */
class CardDesignSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun designs(orgId: String) = db.collection("organizations/$orgId/cardDesigns")

    /** Every class's design that has one (the others have the standard design). */
    fun watchAll(orgId: String): Flow<Result<Map<String, DocDesign>>> = designs(orgId).watch { s ->
        s.documents.associate { it.id to DocDesign.read(it.data) }
    }

    suspend fun layout(orgId: String, classId: String, layout: String, actor: Actor): ActionResult =
        write(orgId, listOf(classId), mapOf("layout" to layout), actor)

    suspend fun part(orgId: String, classId: String, part: String, shown: Boolean, actor: Actor): ActionResult =
        write(orgId, listOf(classId), mapOf("hidden" to if (shown) FieldValue.arrayRemove(part) else FieldValue.arrayUnion(part)), actor)

    /** The design's own colours, or null for the organisation's again. */
    suspend fun colours(orgId: String, classId: String, main: Int?, accent: Int?, actor: Actor): ActionResult =
        write(orgId, listOf(classId), mapOf("main" to (main?.let { it.toLong() and 0xFFFFFFFF } ?: FieldValue.delete()),
            "accent" to (accent?.let { it.toLong() and 0xFFFFFFFF } ?: FieldValue.delete())), actor)

    /** The parts the class's designer put on the page, the whole list. */
    suspend fun elements(orgId: String, classId: String, elements: List<DesignElement>, actor: Actor): ActionResult =
        write(orgId, listOf(classId), mapOf("elements" to DesignElement.storedAll(elements)), actor)

    /** [design] used for each of [classIds] too, whole. */
    suspend fun useFor(orgId: String, classIds: List<String>, design: DocDesign, actor: Actor): ActionResult =
        write(orgId, classIds, design.stored(), actor)

    private suspend fun write(orgId: String, classIds: List<String>, fields: Map<String, Any>, actor: Actor): ActionResult = try {
        // At most 500 writes go together; a design is used for far fewer classes than that.
        classIds.chunked(400).forEach { some ->
            db.batch().apply {
                some.forEach { id -> set(designs(orgId).document(id), fields + mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp()),
                    com.google.firebase.firestore.SetOptions.merge()) }
            }.commit().await()
        }
        ActionResult.Done
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }
}
