package mv.mns.ngo.data

import com.google.firebase.firestore.FieldValue
import mv.mns.ngo.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.tasks.await

/**
 * What a student sees of their own class, kept for them at classes/{class}/mine/{email} by their teachers' saves:
 * each session's date and whether they were there (when the class shows attendance), their participation marks, and
 * the marks of tests released. Turned into sessions and tests for [ClassResults], as if they were the whole class.
 */
data class MyClassRecord(val sessions: List<ClassSession>, val tests: List<ClassTest>, val report: StudentReport? = null,
                         /** Their lessons as the teachers noted them, newest first: (day, note). */
                         val lessons: List<Pair<String, String>> = emptyList(),
                         /** Work given to them (see [MyWork]). */
                         val work: List<MyWork> = emptyList(),
                         /** The day they left the class ("" still in it): after it, their history only. */
                         val leftOn: String = "")

/** Work as a student sees it: what it is, under which part ("" not counted), given and due when, and what to do. */
data class MyWork(val id: String, val name: String, val part: String, val date: String, val dueOn: String,
                  val instructions: String, val link: String, val noted: Boolean,
                  /** Answered in the app: its questions, without their right answers. */
                  val questions: List<WorkQuestion> = emptyList(),
                  /** Its part's id ("" none), and whether the teacher let them sit it though they did not meet its rule. */
                  val partId: String = "",
                  val allowed: Boolean = false,
                  /** Who gave it and when (null: given before this was kept). */
                  val posted: Signature? = null)

/** A report card as released: each part's score (by part id), the total and the grade, worked out by the teacher's app. */
data class StudentReport(val parts: Map<String, Double?>, val total: Double, val grade: String, val attendance: Int?, val on: String,
                         /** Their place (1 first), when the class gives places and they have one. */
                         val place: Int? = null,
                         /**
                          * The card's design and the organisation's look (a kept version's id) when it was released: a
                          * released card never changes when the design changes later (owner, 2026-12-18). Null and ""
                          * for one released before designs: it is shown in today's.
                          */
                         val design: DocDesign? = null,
                         val lookVersion: String = "",
                         /** Who released it (owner, 2026-12-20): name, position and committee, and their signature as it was. */
                         val signer: Signer? = null)

/**
 * Classes kept at organizations/{org}/classes/{class}, with sessions/{session}, tests/{test} and mine/{email} (each
 * student's own view). A session or a test is saved with every student's own view in the same step, so what a student
 * sees never differs from what was saved.
 */
class ClassesSource(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {
    private fun classes(orgId: String) = db.collection("organizations/$orgId/classes")
    private fun sessions(orgId: String, c: String) = classes(orgId).document(c).collection("sessions")
    private fun tests(orgId: String, c: String) = classes(orgId).document(c).collection("tests")
    private fun changes(orgId: String, c: String) = classes(orgId).document(c).collection("changes")
    private fun excuses(orgId: String, c: String) = classes(orgId).document(c).collection("excuses")
    private fun mine(orgId: String, c: String, email: String) = classes(orgId).document(c).collection("mine").document(email)
    // The students, kept apart from the class itself, which its students read too (2026-11-17 review: a student must
    // not see classmates' emails); read by its teachers and those who look after or watch it.
    private fun roster(orgId: String, c: String) = classes(orgId).document(c).collection("roster").document("current")
    private fun answers(orgId: String, c: String) = classes(orgId).document(c).collection("answers")
    private fun history(orgId: String) = db.collection("organizations/$orgId/auditLog").document()

    /**
     * The classes someone in the register teaches or learns in, live (for a person's page in People, for those who
     * manage or view classes): each class with whether they teach it. [keys]: their keys in classes ("m:" member, "p:"
     * person). A class whose students cannot be read counts only by its teachers.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun watchClassesOf(orgId: String, keys: Set<String>): Flow<Result<List<Pair<SchoolClass, Boolean>>>> = watchAll(orgId).flatMapLatest { all ->
        val list = all.getOrNull()
        when {
            list == null -> kotlinx.coroutines.flow.flowOf(Result.failure(all.exceptionOrNull()!!))
            list.isEmpty() -> kotlinx.coroutines.flow.flowOf(Result.success(emptyList()))
            else -> combine(list.map { c -> watchRoster(orgId, c.id) }) { rosters ->
                Result.success(list.mapIndexedNotNull { i, c ->
                    when {
                        c.teachers.any { it.key in keys } -> c to true
                        // Their key in the class, or the person they were made (a student added by name before).
                        rosters[i].getOrNull().orEmpty().any { it.key in keys || it.personId?.let { id -> ClassPerson.keyForPerson(id) in keys } == true } -> c to false
                        else -> null
                    }
                })
            }
        }
    }

    /** Every class (for those who manage or view classes), newest first. */
    fun watchAll(orgId: String): Flow<Result<List<SchoolClass>>> = classes(orgId).watch { s ->
        s.documents.map { read(it.id, it.data.orEmpty()) }.sortedWith(ORDER)
    }

    /** A class's students, for its teachers and those who look after or watch it. */
    fun watchRoster(orgId: String, c: String): Flow<Result<List<ClassPerson>>> = roster(orgId, c).watch { d ->
        (d.get("students") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapNotNull(::readPerson)
    }

    /**
     * The classes [email] learns in: found by their own views (one per class, kept for them), each class then read on
     * its own. A student never reads the class's list of students.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun watchLearning(orgId: String, email: String): Flow<Result<List<SchoolClass>>> =
        db.collectionGroup("mine").whereEqualTo("email", email).watch { s ->
            // One's own views in every organisation: this one's only (organizations/{org}/classes/{class}/mine/{email}).
            s.documents.filter { it.getString("org") == orgId }.mapNotNull { it.reference.parent.parent?.id }
        }.flatMapLatest { found ->
            val ids = found.getOrNull()
            when {
                ids == null -> kotlinx.coroutines.flow.flowOf(Result.failure(found.exceptionOrNull()!!))
                ids.isEmpty() -> kotlinx.coroutines.flow.flowOf(Result.success(emptyList()))
                else -> combine(ids.distinct().map { id -> classes(orgId).document(id).watch { d -> if (d.exists()) read(d.id, d.data.orEmpty()) else null } }) { all ->
                    Result.success(all.mapNotNull { it.getOrNull() })
                }
            }
        }

    /**
     * The classes [email] is in, each once: as a teacher, a student, one who looks after or watches it or marks the
     * teachers' attendance, by holding a position chosen to watch it ([position]), or through a committee of theirs
     * that runs it ([committees]).
     */
    fun watchMine(orgId: String, email: String, position: String?, committees: List<String>): Flow<Result<List<SchoolClass>>> {
        fun list(q: com.google.firebase.firestore.Query) = q.watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } }
        val searches = listOf("teacherEmails", "keeperEmails", "monitorEmails", "markerEmails", "examinerEmails")
            .map { list(classes(orgId).whereArrayContains(it, email)) } + watchLearning(orgId, email) +
            listOfNotNull(position?.let { list(classes(orgId).whereArrayContains("monitorPositions", it)) }) +
            committees.distinct().map { list(classes(orgId).whereEqualTo("runBy", it)) }
        return combine(searches) { answers ->
            // Any one search is enough: one may teach without learning, or watch without teaching.
            if (answers.all { it.isFailure }) answers.first()
            else Result.success(answers.flatMap { it.getOrNull().orEmpty() }.distinctBy { it.id }.sortedWith(ORDER))
        }
    }

    /** The classes [email] teaches or learns in (for Home's "on now": those who are in the class itself). */
    fun watchTeachOrLearn(orgId: String, email: String): Flow<Result<List<SchoolClass>>> =
        combine(classes(orgId).whereArrayContains("teacherEmails", email).watch { s -> s.documents.map { read(it.id, it.data.orEmpty()) } },
            watchLearning(orgId, email)) { taught, learnt ->
            if (taught.isFailure && learnt.isFailure) taught
            else Result.success((taught.getOrNull().orEmpty() + learnt.getOrNull().orEmpty()).distinctBy { it.id }.filter { !it.finished })
        }

    /**
     * The class's days, oldest first: the students' days, or ([withTeachersOnly]) with the days that hold only the
     * teachers' attendance too (for its pages alone: they never count for a student).
     */
    fun watchSessions(orgId: String, c: String, withTeachersOnly: Boolean = false): Flow<Result<List<ClassSession>>> = sessions(orgId, c).watch { s ->
        s.documents.map { readSession(it.id, it.data.orEmpty()) }.filter { withTeachersOnly || !it.teachersOnly }
            .sortedWith(compareBy<ClassSession> { it.date }.thenBy { it.id })
    }

    /** The tests: all of them, or ([releasedOnly]) those released (for those who may only view a class that shows no more). */
    fun watchTests(orgId: String, c: String, releasedOnly: Boolean = false, recitationOnly: Boolean = false): Flow<Result<List<ClassTest>>> =
        // A guest examiner may read only the recitation tests: asked for just those.
        (when {
            recitationOnly -> tests(orgId, c).whereEqualTo("how", ClassTest.HOW_RECITATION)
            releasedOnly -> tests(orgId, c).whereEqualTo("released", true)
            else -> tests(orgId, c)
        }).watch { s ->
            s.documents.map { readTest(it.id, it.data.orEmpty()) }.sortedWith(compareBy<ClassTest> { it.date }.thenBy { it.name.lowercase() })
        }

    /** A student's own view, as sessions and tests about them alone (their key in the class is kept in it). */
    fun watchMyRecord(orgId: String, c: String, email: String): Flow<Result<Pair<MyClassRecord, String>>> = mine(orgId, c, email).watch { d ->
        val key = d.getString("key").orEmpty()
        readMine(d.data.orEmpty(), key) to key
    }

    /**
     * A class added or changed (its details, people, plan or settings), with its students apart, and each student's
     * own view made (or, for one taken off, removed) in the same step. [before]: the students as they were.
     */
    suspend fun save(orgId: String, c0: SchoolClass, before: List<ClassPerson>?, actor: Actor): ActionResult = attempt(orgId, actor) {
        val isNew = before == null
        // A student added by name only becomes a person in People, in Students (owner, 2026-12-03: never a bare name);
        // their key in the class stays, so nothing already kept about them moves.
        val named = c0.students.filter { it.memberId == null && it.personId == null }
        val ids = named.associate { it.key to db.collection("organizations/$orgId/people").document().id }
        // One joining a class already under way is counted from today (owner, 2026-12-03), not from its first day.
        val newcomers = if (before == null) emptySet() else c0.students.map { it.key }.toSet() - before.map { it.key }.toSet()
        val c = c0.copy(students = c0.students.map { p ->
            (ids[p.key]?.let { p.copy(personId = it) } ?: p).let { q -> if (q.key in newcomers && q.joinedOn.isEmpty()) q.copy(joinedOn = Conditions.today()) else q }
        })
        db.batch().apply {
            set(classes(orgId).document(c.id), write(c) + stamp(actor))
            set(roster(orgId, c.id), writeRoster(c) + stamp(actor))
            named.forEach { p -> set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.STUDENTS}/people/${ids.getValue(p.key)}"),
                newStudent(p.name, actor)) }
            c.students.forEach { p ->
                val email = p.email ?: return@forEach
                set(mine(orgId, c.id, email), mapOf("email" to email, "org" to orgId, "key" to p.key, "name" to p.name, "leftOn" to p.leftOn) + stamp(actor),
                    SetOptions.merge())
            }
            before.orEmpty().mapNotNull { it.email }.filter { e -> c.students.none { it.email == e } }.forEach { delete(mine(orgId, c.id, it)) }
            set(history(orgId), historyEntry(actor, "member", if (isNew) "class.added" else "class.changed", c.name.trim()))
        }.commit().await()
        if (c.students.any { it.memberId != null }) keepMemberStudents(orgId, listOf(c), actor, mapOf(c.id to c.students))
        ActionResult.Done
    }

    /**
     * A class's details changed live (owner, 2026-12-18: every screen live): only the fields that differ from [before]
     * are written, so two people changing different things at once never undo each other. A change of its students
     * goes the whole way a save does (their own views, new people in Students).
     */
    suspend fun saveLive(orgId: String, before: SchoolClass, after: SchoolClass, actor: Actor): ActionResult {
        if (after.students != before.students) return save(orgId, after, before.students, actor)
        return attempt(orgId, actor) {
            val was = write(before)
            val changed = write(after).filter { (key, value) -> was[key] != value }
            if (changed.isNotEmpty()) classes(orgId).document(after.id).update(changed + stamp(actor)).await()
            ActionResult.Done
        }
    }

    /** One history entry for a visit in which this person changed the class's details live. */
    suspend fun noteChanged(orgId: String, c: SchoolClass, actor: Actor): ActionResult = attempt(orgId, actor) {
        history(orgId).set(historyEntry(actor, "member", "class.changed", c.name.trim())).await()
        ActionResult.Done
    }

    /**
     * [from] joined into [into] on [on] (owner, 2026-12-03): its students come over from that day (as people already
     * there where they are), and [from] ends the day before, its history kept. Both are written as the classes' own
     * saves write them (students' own views made in the class joined into).
     */
    suspend fun join(orgId: String, into: SchoolClass, from: SchoolClass, on: String, actor: Actor): ActionResult {
        val (joined, left) = ClassJoins.combine(into, from, on)
        val first = save(orgId, joined, into.students, actor)
        if (first is ActionResult.Problem) return first
        return save(orgId, left, from.students, actor)
    }

    /**
     * One who responded to a notice opening the class (owner, 2026-12-03) added as a student: a member by their email
     * when it is linked to one, otherwise a person in Students with that email; nobody twice.
     */
    suspend fun addStudent(orgId: String, classId: String, name: String, email: String, actor: Actor): ActionResult {
        val doc = runCatching { classes(orgId).document(classId).get(Source.SERVER).await() }.getOrNull()
            ?: return ActionResult.Problem(R.string.class_join_no_class)
        if (!doc.exists()) return ActionResult.Problem(R.string.class_join_no_class)
        val c = read(doc.id, doc.data.orEmpty())
        val students = watchRoster(orgId, classId).first().getOrNull() ?: return ActionResult.Problem(R.string.class_join_no_class)
        val e = email.trim().lowercase()
        val memberId = PeopleSource().watchLinks(orgId).first().getOrNull()?.get(e)
        if (students.any { it.email == e || (memberId != null && it.memberId == memberId) }) return ActionResult.Problem(R.string.class_join_already)
        val p = ClassPerson(ClassPerson.keyFor(memberId, e, name), name.trim().ifEmpty { e }, memberId, e)
        return save(orgId, c.copy(students = students + p), students, actor)
    }

    /**
     * Every class's teachers and students given the emails their records have now ([PersonEmails.classPeople]): the
     * class saved as its own saves write it, and each student with a new email given their whole own view there (their
     * days, marks, work and report card as released), so nothing of theirs is missing under the new email.
     */
    suspend fun keepReached(orgId: String, all: List<SchoolClass>, emailsOf: Map<String, List<String>>, withAccess: Set<String>, actor: Actor) {
        for (c0 in all) {
            val students = watchRoster(orgId, c0.id).first().getOrNull() ?: continue
            val teachers = PersonEmails.classPeople(c0.teachers, emailsOf, withAccess)
            val reached = PersonEmails.classPeople(students, emailsOf, withAccess)
            if (teachers == null && reached == null) continue
            val c = c0.copy(teachers = teachers ?: c0.teachers, students = reached ?: students)
            val moved = c.students.filter { p -> p.email != null && students.firstOrNull { it.key == p.key }?.email != p.email }
            // A report card released to an email before keeps its place among the class when it moves.
            val released = moved.associate { p ->
                val before = students.firstOrNull { it.key == p.key }?.email
                p.key to before?.let { e -> runCatching { mine(orgId, c.id, e).get(Source.SERVER).await().get("report") }.getOrNull() }
            }
            if (save(orgId, c, students, actor) != ActionResult.Done || moved.isEmpty()) continue
            runCatching { fillViews(orgId, c, moved, released, actor) }
        }
    }

    /** The whole own view of each of [who] in [c], as the teachers' saves would have written it, day by day. */
    private suspend fun fillViews(orgId: String, c: SchoolClass, who: List<ClassPerson>, released: Map<String, Any?>, actor: Actor) {
        val sessions = watchSessions(orgId, c.id).first().getOrNull() ?: return
        val tests = watchTests(orgId, c.id).first().getOrNull() ?: return
        val results = if (c.reportsReleased) ClassResults.table(c, sessions, tests).map { it.second } else emptyList()
        db.batch().apply {
            who.forEach { p ->
                val email = p.email ?: return@forEach
                val view = mutableMapOf<String, MutableMap<String, Any?>>()
                fun put(field: String, id: String, value: Any?) { if (value != null && value !is FieldValue) view.getOrPut(field) { mutableMapOf() }[id] = value }
                sessions.forEach { s ->
                    mineOfSession(c, s, p.key).forEach { (field, byId) -> (byId as? Map<*, *>)?.forEach { (id, v) -> put(field, id as String, v) } }
                }
                tests.forEach { t ->
                    val theirs = t.date.isEmpty() || p.inClassOn(t.date)
                    if (theirs && t.released && t.marked) put("marks", t.id, mineOfTest(t, p.key))
                    if (t.given) put("work", t.id, mineOfWork(t, c.plan.parts.firstOrNull { it.id == t.part }?.name.orEmpty(), p.key))
                }
                val report: Any? = if (!c.reportsReleased) null else released[p.key] ?: results.firstOrNull { it.key == p.key }?.let { r ->
                    mapOf("parts" to r.parts, "total" to r.total, "grade" to r.grade, "attendance" to r.attendance, "on" to c.reportsReleasedOn)
                }
                set(mine(orgId, c.id, email), view + listOfNotNull(report?.let { "report" to it }).toMap() + stamp(actor), SetOptions.merge())
            }
        }.commit().await()
    }

    private fun newStudent(name: String, actor: Actor) = mapOf("name" to name.trim(), "status" to "current", "member" to false,
        "since" to Conditions.today(), "until" to "", "values" to emptyMap<String, Any>(), "updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    /**
     * Students added by name before (owner, 2026-12-03), made people in Students once, by one who manages classes: each
     * class's roster says who they are now; their key in the class stays, so their attendance, notes and marks stay.
     */
    suspend fun keepNamedStudents(orgId: String, all: List<SchoolClass>, actor: Actor): Int {
        var made = 0
        for (c in all) {
            val students = watchRoster(orgId, c.id).first().getOrNull() ?: continue
            val named = students.filter { it.memberId == null && it.personId == null }
            if (named.isEmpty()) continue
            val ids = named.associate { it.key to db.collection("organizations/$orgId/people").document().id }
            runCatching {
                db.batch().apply {
                    named.forEach { p -> set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.STUDENTS}/people/${ids.getValue(p.key)}"),
                        newStudent(p.name, actor)) }
                    set(roster(orgId, c.id), mapOf("students" to students.map { p -> person(ids[p.key]?.let { p.copy(personId = it) } ?: p) }) + stamp(actor),
                        SetOptions.merge())
                }.commit().await()
                made += named.size
            }
        }
        return made
    }

    /**
     * Member students are in Students too (owner, 2026-12-30: one person, one record, seen through every group they are
     * in): each member in a class is added to People's Students under their own member record (never a copy), as a
     * member given any group is, by one who manages classes; one already there is left as it is. The answers already
     * kept about them are then shown to Students too, as People does when it adds someone kept elsewhere (the database
     * allows it only to those who may change Students; for others it is done when one of them opens People). Best
     * effort: a class is saved whatever happens here. Returns how many were added.
     */
    suspend fun keepMemberStudents(orgId: String, all: List<SchoolClass>, actor: Actor,
                                   rosters: Map<String, List<ClassPerson>> = emptyMap()): Int = runCatching {
        val inStudents = db.collection("organizations/$orgId/roleMembers/${BuiltInGroups.STUDENTS}/people").get(Source.SERVER).await()
            .documents.map { it.id }.toSet()
        val students = all.flatMap { c -> rosters[c.id] ?: watchRoster(orgId, c.id).first().getOrNull().orEmpty() }
        val missing = students.filter { it.memberId != null && it.memberId !in inStudents }.distinctBy { it.memberId }
        missing.chunked(400).forEach { chunk ->
            db.batch().apply {
                chunk.forEach { p ->
                    set(db.document("organizations/$orgId/roleMembers/${BuiltInGroups.STUDENTS}/people/${p.memberId}"),
                        newStudent(p.name, actor) + mapOf("member" to true, "since" to p.joinedOn.ifEmpty { Conditions.today() }))
                }
            }.commit().await()
        }
        missing.forEach { p -> PeopleQuestionsSource(db).join(orgId, p.memberId!!, BuiltInGroups.STUDENTS, actor) }
        missing.size
    }.getOrDefault(0)

    /** How the class is assessed, saved alone (its students and everything else as they are). */
    suspend fun savePlan(orgId: String, c0: SchoolClass, plan: AssessmentPlan, actor: Actor, term: ClassTerm? = null): ActionResult = attempt(orgId, actor) {
        // The plan of the term it was opened in (owner, 2026-12-03: a decision for one term never changes another's).
        val c = if (term == null || term.id == c0.terms.lastOrNull()?.id) c0.copy(plan = plan)
            else c0.copy(terms = c0.terms.map { if (it.id == term.id) it.copy(plan = plan) else it })
        db.batch().apply {
            update(classes(orgId).document(c.id), mapOf("plan" to planField(c), "terms" to termsField(c)) + stamp(actor))
            set(history(orgId), historyEntry(actor, "member", "class.plan", c.name))
        }.commit().await()
        ActionResult.Done
    }

    /**
     * The class's terms saved (set up, renamed, or the next one begun); with [students] when those going on or leaving
     * were said (each one's dates in the class), their history kept either way.
     */
    suspend fun saveTerms(orgId: String, c: SchoolClass, terms: List<ClassTerm>, students: List<ClassPerson>?, actor: Actor): ActionResult = attempt(orgId, actor) {
        val after = c.copy(terms = terms)
        db.batch().apply {
            update(classes(orgId).document(c.id), mapOf("plan" to planField(after), "terms" to termsField(after)) + stamp(actor))
            if (students != null) set(roster(orgId, c.id), mapOf("students" to students.map(::person)) + stamp(actor), SetOptions.merge())
            set(history(orgId), historyEntry(actor, "member", "class.terms", c.name))
        }.commit().await()
        ActionResult.Done
    }

    /** Students' joined dates moved back ([joinedOn] by key), the rest of the class's students as they are. */
    suspend fun saveStudentDates(orgId: String, c: SchoolClass, joinedOn: Map<String, String>, actor: Actor): ActionResult = attempt(orgId, actor) {
        val students = watchRoster(orgId, c.id).first().getOrNull() ?: return@attempt ActionResult.Problem(R.string.class_join_no_class)
        roster(orgId, c.id).set(mapOf("students" to students.map { p -> person(joinedOn[p.key]?.let { p.copy(joinedOn = it) } ?: p) }) + stamp(actor),
            SetOptions.merge()).await()
        ActionResult.Done
    }

    /**
     * The day a student left the class ("" still in it; owner, 2026-12-05: students removed at the class test, or who
     * left before classes were combined): not counted on any day after it, their days before it kept; combining the
     * class does not bring them over.
     */
    suspend fun saveStudentLeft(orgId: String, c: SchoolClass, key: String, leftOn: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        val students = watchRoster(orgId, c.id).first().getOrNull() ?: return@attempt ActionResult.Problem(R.string.class_join_no_class)
        db.batch().apply {
            set(roster(orgId, c.id), mapOf("students" to students.map { p -> person(if (p.key == key) p.copy(leftOn = leftOn) else p) }) + stamp(actor),
                SetOptions.merge())
            // Their own view knows it too: after it, they keep their history only.
            students.firstOrNull { it.key == key }?.email?.let { e -> set(mine(orgId, c.id, e), mapOf("email" to e, "org" to orgId, "leftOn" to leftOn) + stamp(actor), SetOptions.merge()) }
            set(history(orgId), historyEntry(actor, "member", "class.left", c.name,
                listOf(students.firstOrNull { it.key == key }?.name.orEmpty(), leftOn)))
        }.commit().await()
        // The count the class's list shows: those still in it. Changed by those who may change the class (a teacher
        // marking someone left may not; it is then counted again when the class is next saved).
        val still = students.map { p -> if (p.key == key) p.copy(leftOn = leftOn) else p }.count { it.leftOn.isEmpty() || it.leftOn >= Conditions.today() }
        runCatching { classes(orgId).document(c.id).update(mapOf("studentCount" to still) + stamp(actor)).await() }
        ActionResult.Done
    }

    /** A session saved, with each student's own view of it (attendance only when the class shows it). */
    suspend fun saveSession(orgId: String, c: SchoolClass, s0: ClassSession, actor: Actor, myName: String): ActionResult = attempt(orgId, actor) {
        // Signed by whoever changed its students' marks (owner, 2026-12-12), judged against the day as it is kept now.
        val before = sessions(orgId, c.id).document(s0.id).get().await().takeIf { it.exists() }?.let { readSession(it.id, it.data.orEmpty()) }
        val s = Signature.session(s0, before, Signature.of(c, actor.email, myName, System.currentTimeMillis()))
        db.batch().apply {
            set(sessions(orgId, c.id).document(s.id), writeSession(s) + stamp(actor))
            c.students.forEach { p ->
                val email = p.email ?: return@forEach
                set(mine(orgId, c.id, email), mineOfSession(c, s, p.key) + stamp(actor), SetOptions.merge())
            }
        }.commit().await()
        ActionResult.Done
    }

    /**
     * The teachers' attendance of [s] saved by one who marks it (and may do nothing else with the class): a day they add
     * holds only its date and the teachers' attendance, never a day of the students.
     */
    suspend fun saveTeacherAttendance(orgId: String, c: SchoolClass, s: ClassSession, isNew: Boolean, actor: Actor): ActionResult = attempt(orgId, actor) {
        val doc = sessions(orgId, c.id).document(s.id)
        if (isNew) doc.set(writeSession(ClassSession(s.id, s.date, teachersPresent = s.teachersPresent, teachersExcused = s.teachersExcused,
            teachersAbsent = s.teachersAbsent, teachersOnly = true)) + stamp(actor)).await()
        else doc.update(teacherFields(s) + stamp(actor)).await()
        ActionResult.Done
    }

    /**
     * A day holding only the teachers' attendance moved to its right date (owner, 2026-12-07). [onto]: the class's day on
     * that date with the marks joined, and [from] goes in the same step, so the marks are never on two days or on none;
     * with no day there ([intoAnother] false), [from] itself takes the new date.
     */
    suspend fun moveTeacherDay(orgId: String, c: SchoolClass, from: ClassSession, onto: ClassSession, intoAnother: Boolean, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            db.batch().apply {
                if (intoAnother) {
                    update(sessions(orgId, c.id).document(onto.id), teacherFields(onto) + stamp(actor))
                    delete(sessions(orgId, c.id).document(from.id))
                } else update(sessions(orgId, c.id).document(from.id), teacherFields(onto) + mapOf("date" to onto.date) + stamp(actor))
            }.commit().await()
            ActionResult.Done
        }

    /**
     * Teachers' attendance brought in from a file (owner, 2026-12-07): [fresh] days holding only it, and on [kept] days
     * only the teachers' attendance changed (their students' marks and views stay as they are). In parts, as the database
     * takes at most 500 changes at once.
     */
    suspend fun saveTeacherDays(orgId: String, c: SchoolClass, fresh: List<ClassSession>, kept: List<ClassSession>, actor: Actor): ActionResult = attempt(orgId, actor) {
        (fresh.map { it to true } + kept.map { it to false }).chunked(400).forEach { part ->
            db.batch().apply {
                part.forEach { (s, isNew) ->
                    val doc = sessions(orgId, c.id).document(s.id)
                    if (isNew) set(doc, writeSession(s.copy(teachersOnly = true)) + stamp(actor)) else update(doc, teacherFields(s) + stamp(actor))
                }
            }.commit().await()
        }
        ActionResult.Done
    }

    /** Every request to be excused from the class's days (its teachers and those who look after it). */
    fun watchExcuses(orgId: String, c: String): Flow<Result<List<ExcuseRequest>>> = excuses(orgId, c).watch { s ->
        s.documents.map { readExcuse(it.id, it.data.orEmpty()) }.sortedBy { it.date }
    }

    /** A student's own requests to be excused. */
    fun watchMyExcuses(orgId: String, c: String, email: String): Flow<Result<List<ExcuseRequest>>> =
        excuses(orgId, c).whereEqualTo("email", email).watch { s -> s.documents.map { readExcuse(it.id, it.data.orEmpty()) }.sortedBy { it.date } }

    /**
     * A student asks to be excused on [date] (or changes what they asked, while it is not answered): who they are in the
     * class (key and name) is read from their own view of it, never typed.
     */
    suspend fun askExcuse(orgId: String, c: SchoolClass, id: String, date: String, reason: String, askedOn: String, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            val me = mine(orgId, c.id, actor.email).get(Source.SERVER).await()
            val e = ExcuseRequest(id, date, reason, me.getString("key").orEmpty(), me.getString("name").orEmpty().ifBlank { actor.email }, actor.email,
                askedOn = askedOn.ifEmpty { Conditions.today() })
            excuses(orgId, c.id).document(id).set(writeExcuse(e) + stamp(actor)).await()
            Push.tell(orgId, Push.CLASS_EXCUSE, c.id, id)
            ActionResult.Done
        }

    /**
     * One of the class's teachers asks to be excused on [date] (owner, 2026-12-29), as students do; who they are is the
     * class's own record of its teachers. Those who look after the class answer and arrange cover.
     */
    suspend fun askTeacherExcuse(orgId: String, c: SchoolClass, id: String, date: String, reason: String, askedOn: String, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            val me = c.teachers.first { it.email.equals(actor.email, ignoreCase = true) }
            val e = ExcuseRequest(id, date, reason, me.key, me.name.ifBlank { actor.email }, actor.email,
                askedOn = askedOn.ifEmpty { Conditions.today() }, teacher = true)
            excuses(orgId, c.id).document(id).set(writeExcuse(e) + stamp(actor)).await()
            Push.tell(orgId, Push.CLASS_EXCUSE, c.id, id)
            ActionResult.Done
        }

    /** A student takes back a request not answered yet. */
    suspend fun withdrawExcuse(orgId: String, c: SchoolClass, e: ExcuseRequest, actor: Actor): ActionResult = attempt(orgId, actor) {
        excuses(orgId, c.id).document(e.id).delete().await()
        ActionResult.Done
    }

    /** A teacher or one who looks after the class accepts or declines; the student is told. */
    suspend fun answerExcuse(orgId: String, c: SchoolClass, e: ExcuseRequest, accepted: Boolean, answer: String, by: String, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            excuses(orgId, c.id).document(e.id).update(mapOf("status" to if (accepted) ExcuseRequest.ACCEPTED else ExcuseRequest.DECLINED,
                "answer" to answer.trim(), "answeredBy" to by) + stamp(actor)).await()
            Push.tell(orgId, Push.CLASS_EXCUSE, c.id, e.id)
            ActionResult.Done
        }

    /** A class's days changed (cancelled, moved, extra), soonest first; read by its students too. */
    fun watchChanges(orgId: String, c: String): Flow<Result<List<ClassChange>>> = changes(orgId, c).watch { s ->
        s.documents.map { readChange(it.id, it.data.orEmpty()) }.sortedBy { it.heldOn ?: it.date }
    }

    /** One day changed, by a teacher or one who looks after the class; kept with who did it. */
    suspend fun saveChange(orgId: String, c: SchoolClass, ch: ClassChange, actor: Actor): ActionResult = attempt(orgId, actor) {
        changes(orgId, c.id).document(ch.id).set(writeChange(ch) + stamp(actor)).await()
        // Its students and teachers hear of it (an important notification), whoever has the app closed.
        Push.tell(orgId, Push.CLASS_CHANGE, c.id, ch.id)
        ActionResult.Done
    }

    /** A change taken back (the class is held as usual after all). */
    suspend fun removeChange(orgId: String, c: SchoolClass, ch: ClassChange, actor: Actor): ActionResult = attempt(orgId, actor) {
        changes(orgId, c.id).document(ch.id).delete().await()
        ActionResult.Done
    }

    /** A session taken off (entered by mistake), from each student's view too. */
    suspend fun removeSession(orgId: String, c: SchoolClass, s: ClassSession, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch().apply {
            delete(sessions(orgId, c.id).document(s.id))
            c.students.forEach { p ->
                val email = p.email ?: return@forEach
                set(mine(orgId, c.id, email), mapOf("attendance" to mapOf(s.id to FieldValue.delete()),
                    "participation" to mapOf(s.id to FieldValue.delete()), "notes" to mapOf(s.id to FieldValue.delete())) + stamp(actor), SetOptions.merge())
            }
        }.commit().await()
        ActionResult.Done
    }

    /** A test saved; once released, each student's mark goes to their own view in the same step. */
    suspend fun saveTest(orgId: String, c: SchoolClass, t0: ClassTest, actor: Actor, myName: String): ActionResult = attempt(orgId, actor) {
        // Who gave it and who marked it (owner, 2026-12-12), judged against the test as it is kept now.
        val before = tests(orgId, c.id).document(t0.id).get().await().takeIf { it.exists() }?.let { readTest(it.id, it.data.orEmpty()) }
        val t = Signature.test(t0, before, Signature.of(c, actor.email, myName, System.currentTimeMillis()))
        db.batch().apply {
            set(tests(orgId, c.id).document(t.id), writeTest(t) + stamp(actor))
            c.students.forEach { p ->
                val email = p.email ?: return@forEach
                val partName = c.plan.parts.firstOrNull { it.id == t.part }?.name.orEmpty()
                // Someone not in the class on its day has nothing of it in their own view (owner, 2026-12-06).
                val theirs = t.date.isEmpty() || p.inClassOn(t.date)
                set(mine(orgId, c.id, email), mapOf("marks" to mapOf(t.id to (if (theirs && t.released && t.marked) mineOfTest(t, p.key) else FieldValue.delete())),
                    "work" to mapOf(t.id to (if (t.given) mineOfWork(t, partName, p.key) else FieldValue.delete()))) + stamp(actor), SetOptions.merge())
            }
            if (t.released) set(history(orgId), historyEntry(actor, "member", "class.released", c.name, listOf(t.name)))
        }.commit().await()
        ActionResult.Done
    }

    private fun memorised(orgId: String, c: String) = classes(orgId).document(c).collection("roster").document("memorised")

    /** How much each student has memorised (by key), for recitation tests; kept with the students, not in the class. */
    fun watchMemorised(orgId: String, c: String): Flow<Result<Map<String, Memorised>>> = memorised(orgId, c).watch { d ->
        (d.get("ranges") as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) ->
            val m = v as? Map<*, *> ?: return@mapNotNull null
            val from = (m["from"] as? Number)?.toInt(); val to = (m["to"] as? Number)?.toInt()
            fun place(s: String, v: String) = (m[s] as? Number)?.toInt()?.let { a -> (m[v] as? Number)?.toInt()?.let { b -> Quran.Place(a, b) } }
            if (k is String && from != null && to != null) k to Memorised(from, to, place("startSurah", "startVerse"), place("endSurah", "endVerse")) else null
        }.toMap()
    }

    /** Keeps how much each student has memorised (teachers and those who look after the class); [ranges] replaces it whole. */
    suspend fun saveMemorised(orgId: String, c: SchoolClass, ranges: Map<String, Memorised>, actor: Actor): ActionResult = attempt(orgId, actor) {
        memorised(orgId, c.id).set(mapOf("ranges" to ranges.mapValues { (_, m) -> mapOf("from" to m.from, "to" to m.to) +
            listOfNotNull(m.start, m.end).takeIf { it.size == 2 }?.let { mapOf("startSurah" to m.start!!.surah, "startVerse" to m.start.verse,
                "endSurah" to m.end!!.surah, "endVerse" to m.end.verse) }.orEmpty() }) + stamp(actor)).await()
        ActionResult.Done
    }

    /**
     * One student's recitation sheet and its mark, saved as the examiner goes (a guest examiner may change only these),
     * so nothing is lost in the middle of an exam. The mark reaches the student when the test is saved and released.
     */
    suspend fun saveSheet(orgId: String, c: SchoolClass, test: ClassTest, key: String, sheet: RecitationSheet, actor: Actor): ActionResult = attempt(orgId, actor) {
        val rules = test.recitation ?: RecitationRules()
        // By field path: a student's key may hold an email, whose dots a dotted path would split.
        val stamped = stamp(actor).entries.flatMap { listOf(it.key, it.value) }.toTypedArray()
        tests(orgId, c.id).document(test.id).update(com.google.firebase.firestore.FieldPath.of("sheets", key), RecitationSheet.write(sheet),
            com.google.firebase.firestore.FieldPath.of("marks", key), if (sheet.finished) sheet.mark(rules) else FieldValue.delete(), *stamped).await()
        ActionResult.Done
    }

    /** Every student's answers to [work] done in the app (teachers and those who look after the class). */
    fun watchAnswers(orgId: String, c: String, work: String): Flow<Result<List<WorkAnswers>>> =
        answers(orgId, c).whereEqualTo("work", work).watch { s -> s.documents.map { readAnswers(it.data.orEmpty()) } }

    /** A student's own answers to [work] (none yet: empty). */
    fun watchMyAnswers(orgId: String, c: String, work: String, email: String): Flow<Result<WorkAnswers>> =
        answers(orgId, c).document(WorkAnswers.idOf(work, email)).watch { d -> d.data?.let(::readAnswers) ?: WorkAnswers(work, email) }

    /** A student keeps their answers, or hands them in (then they no longer change). */
    suspend fun saveAnswers(orgId: String, c: SchoolClass, a: WorkAnswers, actor: Actor): ActionResult = attempt(orgId, actor) {
        answers(orgId, c.id).document(WorkAnswers.idOf(a.work, a.email)).set(mapOf("work" to a.work, "email" to a.email,
            "answers" to a.answers, "handedIn" to a.handedIn, "handedInOn" to a.handedInOn) + stamp(actor)).await()
        ActionResult.Done
    }

    /** A test taken off, from each student's view too. */
    suspend fun removeTest(orgId: String, c: SchoolClass, t: ClassTest, actor: Actor): ActionResult = attempt(orgId, actor) {
        db.batch().apply {
            delete(tests(orgId, c.id).document(t.id))
            c.students.forEach { p ->
                val email = p.email ?: return@forEach
                set(mine(orgId, c.id, email), mapOf("marks" to mapOf(t.id to FieldValue.delete()), "work" to mapOf(t.id to FieldValue.delete())) +
                    stamp(actor), SetOptions.merge())
            }
        }.commit().await()
        ActionResult.Done
    }

    /**
     * Report cards released to the students (or taken back), approved by [approvedBy] when the class needs it: each
     * student's [results] go to their own view, as worked out from everything the teachers recorded.
     */
    suspend fun releaseReports(orgId: String, c: SchoolClass, release: Boolean, results: List<StudentResult>, approvedBy: String, today: String,
                               actor: Actor, places: Map<String, Int> = emptyMap(), design: DocDesign = DocDesign(), lookVersion: String = "",
                               signer: Signer? = null): ActionResult =
        attempt(orgId, actor) {
            val signed = signer?.takeIf { release }?.let { mapOf("name" to it.name, "position" to it.position, "signature" to it.version) }
            db.batch().apply {
                update(classes(orgId).document(c.id), mapOf("reportsReleased" to release, "reportsReleasedOn" to if (release) today else "",
                    "reportsApprovedBy" to if (release) approvedBy else "", "reportsSigner" to (signed ?: FieldValue.delete())) + stamp(actor))
                c.students.forEach { p ->
                    val email = p.email ?: return@forEach
                    val r = results.firstOrNull { it.key == p.key }
                    set(mine(orgId, c.id, email), mapOf("report" to (if (release && r != null) mapOf("parts" to r.parts, "total" to r.total,
                        "grade" to r.grade, "attendance" to r.attendance, "on" to today, "place" to places[p.key], "design" to design.stored(),
                        "look" to lookVersion) + listOfNotNull(signed?.let { "signer" to it }) else FieldValue.delete())) + stamp(actor), SetOptions.merge())
                }
                set(history(orgId), historyEntry(actor, "member", if (release) "class.reports" else "class.reports_back", c.name))
            }.commit().await()
            ActionResult.Done
        }

    private fun draws(orgId: String) = db.collection("organizations/$orgId/classDraws")

    /** Lots drawn for places, kept for all to see (never changed). */
    fun watchDraws(orgId: String): Flow<Result<List<PlacesDraw>>> = draws(orgId).watch { s ->
        s.documents.map { d -> PlacesDraw(d.id, (d.get("among") as? List<*>).orEmpty().filterIsInstance<String>(),
            (d.get("order") as? List<*>).orEmpty().filterIsInstance<String>(), d.getString("by").orEmpty(), d.getString("on").orEmpty()) }
    }

    /** Lots drawn among [among] (equal totals), by one who manages classes, written in the history too. */
    /** The class's online link, changed by its teachers or those who look after it ("" for none; owner, 2026-12-05). */
    suspend fun saveLink(orgId: String, c: SchoolClass, link: String, actor: Actor): ActionResult = attempt(orgId, actor) {
        classes(orgId).document(c.id).update(mapOf("onlineLink" to link.trim()) + stamp(actor)).await()
        ActionResult.Done
    }

    suspend fun saveDraw(orgId: String, className: String, among: List<String>, order: List<String>, by: String, today: String, actor: Actor): ActionResult =
        attempt(orgId, actor) {
            db.batch().apply {
                set(draws(orgId).document(), mapOf("among" to among.sorted(), "order" to order, "by" to by, "byEmail" to actor.email, "on" to today) + stamp(actor))
                set(history(orgId), historyEntry(actor, "member", "class.draw", className))
            }.commit().await()
            ActionResult.Done
        }

    private fun stamp(actor: Actor) = mapOf("updatedBy" to actor.uid, "updatedAt" to FieldValue.serverTimestamp())

    private suspend fun attempt(orgId: String, actor: Actor, write: suspend () -> ActionResult): ActionResult = try {
        // Ask the server first, so that offline a change is refused now instead of queued silently.
        db.document("organizations/$orgId/accounts/${actor.email}").get(Source.SERVER).await()
        write()
    } catch (error: Exception) {
        ActionResult.Problem(messageForDatabaseError(error))
    }

    companion object {
        /** Classes still running first, then the newest. */
        val ORDER: Comparator<SchoolClass> = compareBy<SchoolClass> { it.finished }.thenByDescending { it.startsOn }.thenBy { it.name.lowercase() }

        private fun person(p: ClassPerson) = mapOf("key" to p.key, "name" to p.name, "memberId" to p.memberId, "email" to p.email, "personId" to p.personId,
            "joinedOn" to p.joinedOn, "leftOn" to p.leftOn)
        private fun readPerson(m: Map<*, *>) = (m["key"] as? String)?.let {
            ClassPerson(it, m["name"] as? String ?: "", m["memberId"] as? String, m["email"] as? String, m["personId"] as? String,
                m["joinedOn"] as? String ?: "", m["leftOn"] as? String ?: "")
        }

        fun write(c: SchoolClass): Map<String, Any?> = mapOf(
            "name" to c.name.trim(), "about" to c.about.trim(), "startsOn" to c.startsOn, "endsOn" to c.endsOn, "schedule" to c.schedule.trim(),
            "slots" to ClassSlot.sorted(c.slots).map { mapOf("day" to it.day, "from" to it.from, "to" to it.to, "place" to it.place.trim(),
                "subject" to it.subject.trim(), "online" to it.online) },
            "onlineLink" to c.onlineLink.trim(), "ownDates" to c.ownDates, "leastClasses" to c.leastClasses, "leastHours" to c.leastHours,
            "joinedFrom" to c.joinedFrom.map(::writeJoin), "joinedInto" to c.joinedInto?.let(::writeJoin),
            "teachers" to c.teachers.map(::person), "studentCount" to c.currentStudents(Conditions.today()).size,
            // Kept flat for the database rules and for finding one's own classes.
            "teacherEmails" to c.teacherEmails,
            "plan" to planField(c),
            "terms" to termsField(c),
            "finished" to c.finished, "studentsSeeAttendance" to c.studentsSeeAttendance, "attendanceImport" to c.attendanceImport, "manyDaysParticipation" to c.manyDaysParticipation, "viewersSeeAll" to c.viewersSeeAll,
            "reportsNeedApproval" to c.reportsNeedApproval, "reportsReleased" to c.reportsReleased, "reportsReleasedOn" to c.reportsReleasedOn,
            "reportsApprovedBy" to c.reportsApprovedBy,
            "reportsSigner" to c.reportsSigner?.let { mapOf("name" to it.name, "position" to it.position, "signature" to it.version) },
            "runBy" to c.runBy, "committeeKeeps" to (c.runBy != null && c.committeeKeeps),
            // Kept flat for the database rules and for finding one's own classes.
            "keeperEmails" to c.keepers.distinct(), "monitorEmails" to c.monitors.distinct(), "monitorPositions" to c.monitorPositions.distinct(),
            "teacherAttendance" to c.teacherAttendance, "markerEmails" to if (c.teacherAttendance) c.teacherMarkers.distinct() else emptyList(),
            "examinerEmails" to c.examiners.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct(),
            "recitation" to c.recitation
        )

        /** The class's plan, with the parts needing approval in any term's plan, for the database's rules (tests keep their part). */
        fun planField(c: SchoolClass): Map<String, Any?> = writePlan(c.plan) + mapOf("approvalParts" to (listOf(c.plan) + c.terms.mapNotNull { it.plan })
            .flatMap { p -> p.parts.filter { it.kind == AssessmentPart.MARKS && it.release == AssessmentPart.RELEASE_APPROVAL }.map { it.id } }.distinct())

        fun termsField(c: SchoolClass): List<Map<String, Any?>> =
            c.terms.map { t -> mapOf("id" to t.id, "name" to t.name.trim(), "from" to t.from, "to" to t.to, "plan" to t.plan?.let(::writePlan)) }

        fun writePlan(plan: AssessmentPlan): Map<String, Any?> = mapOf(
            "parts" to plan.parts.map { mapOf("id" to it.id, "name" to it.name.trim(), "kind" to it.kind, "weight" to it.weight, "release" to it.release) },
            // For the database's rules: a teacher may not release these parts' marks themselves.
            "approvalParts" to plan.parts.filter { it.kind == AssessmentPart.MARKS && it.release == AssessmentPart.RELEASE_APPROVAL }.map { it.id },
            "participationOutOf" to plan.participationOutOf,
            "sitRules" to plan.sitRules.map { r -> mapOf("part" to r.part, "conditions" to r.conditions.map { mapOf("source" to it.source, "min" to it.min) }) },
            "grades" to plan.grades.map { mapOf("grade" to it.grade.trim(), "from" to it.from) },
            "excused" to plan.excused,
            "places" to plan.places.let { r -> mapOf("count" to r.count, "from" to r.from.take(r.count), "ties" to r.ties, "tiePart" to r.tiePart,
                "rankedWith" to r.rankedWith, "way" to r.way, "onReport" to r.onReport) },
            "completion" to plan.completion.let { c -> mapOf("minAttendance" to c.minAttendance, "mustSit" to c.mustSit, "passMark" to c.passMark) })

        /** The students, kept apart from the class (see roster). */
        fun writeRoster(c: SchoolClass): Map<String, Any?> = mapOf("students" to c.students.map(::person), "studentEmails" to c.studentEmails)

        /** A plan as kept (the class's own, or a term's). */
        fun readPlan(plan: Map<*, *>?): AssessmentPlan {
            fun maps(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            fun int(v: Any?) = (v as? Number)?.toInt() ?: 0
            return AssessmentPlan(
                parts = maps(plan?.get("parts")).mapNotNull { p ->
                    (p["id"] as? String)?.let { AssessmentPart(it, p["name"] as? String ?: "",
                        (p["kind"] as? String)?.takeIf { k -> k in AssessmentPart.KINDS } ?: AssessmentPart.MARKS, int(p["weight"]),
                        (p["release"] as? String)?.takeIf { r -> r in AssessmentPart.RELEASES } ?: AssessmentPart.RELEASE_TEACHER) }
                },
                participationOutOf = (plan?.get("participationOutOf") as? Number)?.toInt() ?: 10,
                sitRules = maps(plan?.get("sitRules")).mapNotNull { r -> (r["part"] as? String)?.let { part ->
                    SitRule(part, maps(r["conditions"]).mapNotNull { c -> (c["source"] as? String)?.let { SitCondition(it, int(c["min"])) } }
                        // A rule kept before conditions could be any component: attendance only.
                        .ifEmpty { listOfNotNull((r["minAttendance"] as? Number)?.let { SitCondition(SitCondition.ATTENDANCE, it.toInt()) }) })
                } }.filter { it.conditions.isNotEmpty() },
                grades = maps(plan?.get("grades")).mapNotNull { g -> (g["grade"] as? String)?.let { GradeBand(it, int(g["from"])) } }
                    .ifEmpty { AssessmentPlan.DEFAULT_GRADES },
                excused = (plan?.get("excused") as? String)?.takeIf { it in AssessmentPlan.EXCUSED_WAYS } ?: AssessmentPlan.EXCUSED_LEFT_OUT,
                completion = (plan?.get("completion") as? Map<*, *>)?.let { c ->
                    Completion(int(c["minAttendance"]).coerceIn(0, 100), (c["mustSit"] as? List<*>).orEmpty().filterIsInstance<String>(),
                        int(c["passMark"]).coerceIn(0, 100))
                } ?: Completion(),
                places = (plan?.get("places") as? Map<*, *>)?.let { r -> val count = int(r["count"])
                    PlacesRule(count,
                        // Kept before each place had its own: one least total for every place.
                        (r["from"] as? List<*>)?.map(::int) ?: int(r["least"]).takeIf { it > 0 }?.let { least -> List(count) { least } }.orEmpty(),
                        (r["ties"] as? String)?.takeIf { it in PlacesRule.TIES } ?: PlacesRule.SHARED, r["tiePart"] as? String ?: "",
                        (r["rankedWith"] as? List<*>).orEmpty().filterIsInstance<String>(),
                        (r["way"] as? String)?.takeIf { it in PlacesRule.WAYS } ?: PlacesRule.RANKED,
                        r["onReport"] as? Boolean ?: false) } ?: PlacesRule())
        }

        fun read(id: String, d: Map<String, Any?>): SchoolClass {
            fun maps(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            fun int(v: Any?) = (v as? Number)?.toInt() ?: 0
            fun strings(v: Any?) = (v as? List<*>).orEmpty().filterIsInstance<String>()
            val plan = d["plan"] as? Map<*, *>
            return SchoolClass(
                id = id,
                name = d["name"] as? String ?: "",
                about = d["about"] as? String ?: "",
                startsOn = d["startsOn"] as? String ?: "",
                endsOn = d["endsOn"] as? String ?: "",
                schedule = d["schedule"] as? String ?: "",
                slots = (d["slots"] as? List<*>).orEmpty().mapNotNull { v -> (v as? Map<*, *>)?.let { m ->
                    val day = (m["day"] as? Number)?.toInt()?.takeIf { it in ClassSlot.DAYS } ?: return@let null
                    ClassSlot(day, m["from"] as? String ?: "", m["to"] as? String ?: "", m["place"] as? String ?: "",
                        m["subject"] as? String ?: "", m["online"] == true)
                } },
                onlineLink = d["onlineLink"] as? String ?: "",
                ownDates = d["ownDates"] == true,
                joinedFrom = maps(d["joinedFrom"]).mapNotNull(::readJoin),
                joinedInto = (d["joinedInto"] as? Map<*, *>)?.let(::readJoin),
                leastClasses = (d["leastClasses"] as? Number)?.toInt() ?: 0,
                leastHours = (d["leastHours"] as? Number)?.toInt() ?: 0,
                teachers = maps(d["teachers"]).mapNotNull(::readPerson),
                // The students are read apart (watchRoster), by those who may; only their number is here.
                studentCount = int(d["studentCount"]),
                plan = readPlan(plan),
                terms = maps(d["terms"]).mapNotNull { t -> (t["id"] as? String)?.let { ClassTerm(it, t["name"] as? String ?: "", t["from"] as? String ?: "",
                    t["to"] as? String ?: "", (t["plan"] as? Map<*, *>)?.let(::readPlan)) } },
                finished = d["finished"] == true,
                studentsSeeAttendance = d["studentsSeeAttendance"] != false,
                attendanceImport = d["attendanceImport"] == true,
                manyDaysParticipation = d["manyDaysParticipation"] == true,
                viewersSeeAll = d["viewersSeeAll"] != false,
                reportsNeedApproval = d["reportsNeedApproval"] == true,
                reportsReleased = d["reportsReleased"] == true,
                reportsReleasedOn = d["reportsReleasedOn"] as? String ?: "",
                reportsApprovedBy = d["reportsApprovedBy"] as? String ?: "",
                reportsSigner = signerOf(d["reportsSigner"]),
                runBy = (d["runBy"] as? String)?.ifBlank { null },
                committeeKeeps = d["committeeKeeps"] == true,
                keepers = strings(d["keeperEmails"]),
                monitors = strings(d["monitorEmails"]),
                monitorPositions = strings(d["monitorPositions"]),
                examiners = strings(d["examinerEmails"]),
                teacherAttendance = d["teacherAttendance"] == true,
                teacherMarkers = strings(d["markerEmails"]),
                // Saved before it was a class's own setting: a class with guest examiners is one that memorises.
                recitation = d["recitation"] as? Boolean ?: strings(d["examinerEmails"]).isNotEmpty()
            )
        }

        fun writeSession(s: ClassSession): Map<String, Any?> = mapOf("date" to s.date, "topic" to s.topic.trim(),
            "present" to s.present.toList().sorted(), "participation" to s.participation,
            "notes" to s.notes.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() },
            "excused" to (s.excused - s.present).toList().sorted(), "away" to (s.away - s.present).toList().sorted(),
            "reasons" to s.reasons.filterKeys { it in s.excused && it !in s.present }.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }) +
            teacherFields(s) + ("teachersOnly" to s.teachersOnly) + listOfNotNull(Signature.write(s.marked)?.let { "marked" to it })

        /** A day's teachers' attendance as kept: each teacher in one of the three at most, present first, and who marked it. */
        fun teacherFields(s: ClassSession): Map<String, Any> = mapOf("teachersPresent" to s.teachersPresent.toList().sorted(),
            "teachersExcused" to (s.teachersExcused - s.teachersPresent).toList().sorted(),
            "teachersAbsent" to (s.teachersAbsent - s.teachersPresent - s.teachersExcused).toList().sorted()) +
            (if (s.teachersMarkedBy.isNotEmpty()) mapOf("teachersMarkedBy" to s.teachersMarkedBy, "teachersMarkedAt" to s.teachersMarkedAt) else emptyMap())

        fun readSession(id: String, d: Map<String, Any?>) = ClassSession(id, d["date"] as? String ?: "", d["topic"] as? String ?: "",
            (d["present"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            (d["participation"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v is Number) k to v.toInt() else null }.toMap(),
            (d["notes"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap(),
            (d["teachersPresent"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            (d["excused"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            (d["away"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            (d["reasons"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap(),
            (d["teachersExcused"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            (d["teachersAbsent"] as? List<*>).orEmpty().filterIsInstance<String>().toSet(),
            d["teachersOnly"] == true,
            d["teachersMarkedBy"] as? String ?: "",
            (d["teachersMarkedAt"] as? Number)?.toLong() ?: 0L,
            Signature.read(d["marked"]))

        fun writeExcuse(e: ExcuseRequest): Map<String, Any> = mapOf("date" to e.date, "reason" to e.reason.trim(), "key" to e.key, "name" to e.name,
            "email" to e.email, "status" to e.status, "answer" to e.answer.trim(), "answeredBy" to e.answeredBy, "askedOn" to e.askedOn, "teacher" to e.teacher)

        fun readExcuse(id: String, d: Map<String, Any?>) = ExcuseRequest(id, d["date"] as? String ?: "", d["reason"] as? String ?: "",
            d["key"] as? String ?: "", d["name"] as? String ?: "", d["email"] as? String ?: "",
            (d["status"] as? String)?.takeIf { it in ExcuseRequest.STATUSES } ?: ExcuseRequest.ASKED, d["answer"] as? String ?: "",
            d["answeredBy"] as? String ?: "", d["askedOn"] as? String ?: "", d["teacher"] == true)

        private fun writeJoin(j: ClassJoin) = mapOf("classId" to j.classId, "name" to j.name, "on" to j.on, "keys" to j.keys)
        private fun readJoin(m: Map<*, *>) = (m["classId"] as? String)?.let { id -> ClassJoin(id, m["name"] as? String ?: "", m["on"] as? String ?: "",
            (m["keys"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap()) }

        fun writeChange(ch: ClassChange): Map<String, Any> = mapOf("kind" to ch.kind, "date" to ch.date,
            "toDate" to (if (ch.kind == ClassChange.MOVED) ch.toDate else ""), "from" to ch.from, "to" to ch.to, "online" to ch.online,
            "place" to ch.place.trim(), "link" to ch.link.trim(), "reason" to ch.reason.trim(), "by" to ch.by, "byEmail" to ch.byEmail)

        fun readChange(id: String, d: Map<String, Any?>) = ClassChange(id, (d["kind"] as? String)?.takeIf { it in ClassChange.KINDS } ?: ClassChange.CANCELLED,
            d["date"] as? String ?: "", d["toDate"] as? String ?: "", d["from"] as? String ?: "", d["to"] as? String ?: "", d["online"] == true,
            d["place"] as? String ?: "", d["link"] as? String ?: "", d["reason"] as? String ?: "", d["by"] as? String ?: "", d["byEmail"] as? String ?: "")

        fun writeTest(t: ClassTest): Map<String, Any?> = mapOf("name" to t.name.trim(), "part" to t.part, "date" to t.date, "outOf" to t.outOf,
            "marks" to t.marks, "allowed" to t.allowed, "released" to t.released, "releasedOn" to t.releasedOn, "how" to t.how,
            "instructions" to t.instructions.trim(), "link" to t.link.trim(), "dueOn" to t.dueOn, "given" to t.given, "releaseAsked" to t.releaseAsked,
            "questions" to t.questions.map(WorkQuestion::write), "written" to t.written,
            "recitation" to t.recitation?.let(RecitationRules::write), "sheets" to t.sheets.mapValues { RecitationSheet.write(it.value) }) +
            listOfNotNull(Signature.write(t.posted)?.let { "posted" to it }, Signature.write(t.marksBy)?.let { "marksBy" to it })

        fun readTest(id: String, d: Map<String, Any?>) = ClassTest(id, d["name"] as? String ?: "", d["part"] as? String ?: "",
            d["date"] as? String ?: "", (d["outOf"] as? Number)?.toDouble() ?: 0.0,
            (d["marks"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v is Number) k to v.toDouble() else null }.toMap(),
            (d["allowed"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }.toMap(),
            d["released"] == true, d["releasedOn"] as? String ?: "",
            (d["how"] as? String)?.takeIf { it in ClassTest.HOWS } ?: ClassTest.HOW_MARKED,
            d["instructions"] as? String ?: "", d["link"] as? String ?: "", d["dueOn"] as? String ?: "",
            // Saved before work was given: tests the students only met through their marks.
            d["given"] == true, d["releaseAsked"] == true, WorkQuestion.readAll(d["questions"]),
            (d["written"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (k as? String)?.let { key -> key to (v as? Map<*, *>).orEmpty().entries
                .mapNotNull { (q, m) -> if (q is String && m is Number) q to m.toDouble() else null }.toMap() } }.toMap(),
            RecitationRules.read(d["recitation"]),
            (d["sheets"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (k as? String)?.let { key -> RecitationSheet.read(v)?.let { key to it } } }.toMap(),
            posted = Signature.read(d["posted"]), marksBy = Signature.read(d["marksBy"]))

        /**
         * What given work puts in student [key]'s own view: what it is and when it is due (not anyone's marks), its part (to
         * judge whether they may sit it), and whether the teacher let them sit it though they did not meet its rule.
         */
        fun mineOfWork(t: ClassTest, partName: String, key: String): Map<String, Any?> = mapOf("name" to t.name, "part" to partName,
            "partId" to t.part, "allowed" to (key in t.allowed), "date" to t.date,
            "dueOn" to t.dueOn, "instructions" to t.instructions, "link" to t.link, "how" to t.how,
            // Answered in the app: the questions without their right answers.
            "questions" to t.questions.map { WorkQuestion.write(it.forStudents()) }, "posted" to Signature.forStudents(t.posted))

        /** What a session puts in student [key]'s own view: their attendance (when shown) and their participation mark. */
        fun mineOfSession(c: SchoolClass, s: ClassSession, key: String): Map<String, Any> = buildMap {
            // A day they were not in the class is not theirs to see; an excused one is said as such.
            if (c.studentsSeeAttendance) put("attendance", mapOf(s.id to (if (key in s.away && key !in s.present) FieldValue.delete()
                else mapOf("date" to s.date, "present" to (key in s.present), "excused" to (key in s.excused && key !in s.present),
                    "reason" to (s.reasons[key]?.takeIf { key in s.excused && key !in s.present }?.trim().orEmpty()),
                    "by" to Signature.forStudents(s.marked)))))
            // With its day, so it is theirs to see even where the class does not show attendance.
            put("participation", mapOf(s.id to (s.participation[key]?.takeIf { key in s.present }
                ?.let { mapOf("date" to s.date, "mark" to it, "by" to Signature.forStudents(s.marked)) } ?: FieldValue.delete())))
            // Their lesson of the day, so they too know where they stopped.
            put("notes", mapOf(s.id to (s.notes[key]?.trim()?.ifEmpty { null }?.let { mapOf("date" to s.date, "note" to it) } ?: FieldValue.delete())))
        }

        /** What a released test puts in student [key]'s own view: the test and their mark (none: not sat). */
        fun mineOfTest(t: ClassTest, key: String): Map<String, Any?> = mapOf("name" to t.name, "part" to t.part, "date" to t.date,
            "outOf" to t.outOf, "mark" to t.marks[key], "by" to Signature.forStudents(t.marksBy))

        fun readAnswers(d: Map<String, Any?>) = WorkAnswers(d["work"] as? String ?: "", d["email"] as? String ?: "",
            (d["answers"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (k as? String)?.let { it to (v as? List<*>).orEmpty().filterIsInstance<String>() } }.toMap(),
            d["handedIn"] == true, d["handedInOn"] as? String ?: "")

        /** A student's own view read back as sessions and tests about [key] alone. */
        fun readMine(d: Map<String, Any?>, key: String): MyClassRecord {
            val attendance = (d["attendance"] as? Map<*, *>).orEmpty()
            val participation = (d["participation"] as? Map<*, *>).orEmpty()
            val notes = (d["notes"] as? Map<*, *>).orEmpty()
            // A mark: saved before build 219 as the number alone, since then with its day.
            fun markOf(v: Any?): Int? = (v as? Number)?.toInt() ?: ((v as? Map<*, *>)?.get("mark") as? Number)?.toInt()
            val seen = attendance.entries.mapNotNull { (id, v) ->
                val m = v as? Map<*, *> ?: return@mapNotNull null
                val present = m["present"] == true
                val excused = !present && m["excused"] == true
                ClassSession(id as String, m["date"] as? String ?: "", present = if (present) setOf(key) else emptySet(),
                    participation = markOf(participation[id])?.let { mapOf(key to it) }.orEmpty(),
                    excused = if (excused) setOf(key) else emptySet(),
                    reasons = (m["reason"] as? String)?.ifBlank { null }?.takeIf { excused }?.let { mapOf(key to it) }.orEmpty(),
                    marked = Signature.read(m["by"]) ?: Signature.read((participation[id] as? Map<*, *>)?.get("by")))
            }
            // Where the class does not show attendance, their marks alone, each on a day they were there.
            val marked = participation.entries.mapNotNull { (id, v) ->
                if (id !is String || attendance.containsKey(id)) return@mapNotNull null
                val date = (v as? Map<*, *>)?.get("date") as? String ?: return@mapNotNull null
                markOf(v)?.let { ClassSession(id, date, present = setOf(key), participation = mapOf(key to it), marked = Signature.read((v as? Map<*, *>)?.get("by"))) }
            }
            val sessions = (seen + marked).sortedBy { it.date }
            // Their lessons, newest first, kept apart from attendance (which a class may not show).
            val lessons = notes.values.mapNotNull { v -> (v as? Map<*, *>)?.let { m ->
                (m["note"] as? String)?.let { (m["date"] as? String ?: "") to it } } }.sortedByDescending { it.first }
            val tests = (d["marks"] as? Map<*, *>).orEmpty().entries.mapNotNull { (id, v) ->
                val m = v as? Map<*, *> ?: return@mapNotNull null
                ClassTest(id as String, m["name"] as? String ?: "", m["part"] as? String ?: "", m["date"] as? String ?: "",
                    (m["outOf"] as? Number)?.toDouble() ?: 0.0, (m["mark"] as? Number)?.let { mapOf(key to it.toDouble()) }.orEmpty(),
                    released = true, marksBy = Signature.read(m["by"]))
            }.sortedBy { it.date }
            val report = (d["report"] as? Map<*, *>)?.let { r ->
                StudentReport((r["parts"] as? Map<*, *>).orEmpty().entries.associate { (k, v) -> k as String to (v as? Number)?.toDouble() },
                    (r["total"] as? Number)?.toDouble() ?: 0.0, r["grade"] as? String ?: "", (r["attendance"] as? Number)?.toInt(),
                    r["on"] as? String ?: "", (r["place"] as? Number)?.toInt(), r["design"]?.let { DocDesign.read(it) }, r["look"] as? String ?: "",
                    signerOf(r["signer"]))
            }
            // Work given to them, the next due first, then the rest newest first.
            val work = (d["work"] as? Map<*, *>).orEmpty().entries.mapNotNull { (id, v) ->
                val m = v as? Map<*, *> ?: return@mapNotNull null
                MyWork(id as String, m["name"] as? String ?: "", m["part"] as? String ?: "", m["date"] as? String ?: "",
                    m["dueOn"] as? String ?: "", m["instructions"] as? String ?: "", m["link"] as? String ?: "",
                    (m["how"] as? String) == ClassTest.HOW_NOTED, WorkQuestion.readAll(m["questions"]),
                    m["partId"] as? String ?: "", m["allowed"] == true, Signature.read(m["posted"]))
            }.sortedWith(compareBy<MyWork> { it.dueOn.isEmpty() }.thenBy { it.dueOn }.thenByDescending { it.date })
            return MyClassRecord(sessions, tests, report, lessons, work, d["leftOn"] as? String ?: "")
        }
    }
}

/** A signer kept with released report cards: name, position (and committee) and their signature's kept version. */
internal fun signerOf(value: Any?): Signer? = (value as? Map<*, *>)?.let { m ->
    Signer(m["name"] as? String ?: "", m["position"] as? String ?: "", m["signature"] as? String ?: "").takeIf { it.name.isNotBlank() }
}
