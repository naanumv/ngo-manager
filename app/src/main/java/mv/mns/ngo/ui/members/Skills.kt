package mv.mns.ngo.ui.members

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import mv.mns.ngo.R
import mv.mns.ngo.data.ActionResult
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.Skill
import mv.mns.ngo.data.SkilledPerson
import mv.mns.ngo.data.Skills
import mv.mns.ngo.data.SkillsSource
import mv.mns.ngo.ui.ChoicePage
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow
import mv.mns.ngo.ui.SectionTitle
import mv.mns.ngo.ui.StatusText

/** A skill's words: a common one in the app's language ("@swimming" -> "Swimming"), one a member added as written. */
@Composable
fun skillWords(name: String): String = when (name) {
    "@braille" -> stringResource(R.string.skill_braille)
    "@sign_language" -> stringResource(R.string.skill_sign_language)
    "@teaching" -> stringResource(R.string.skill_teaching)
    "@music" -> stringResource(R.string.skill_music)
    "@singing" -> stringResource(R.string.skill_singing)
    "@art" -> stringResource(R.string.skill_art)
    "@design" -> stringResource(R.string.skill_design)
    "@photography" -> stringResource(R.string.skill_photography)
    "@writing" -> stringResource(R.string.skill_writing)
    "@translation" -> stringResource(R.string.skill_translation)
    "@computers" -> stringResource(R.string.skill_computers)
    "@driving" -> stringResource(R.string.skill_driving)
    "@swimming" -> stringResource(R.string.skill_swimming)
    "@sports" -> stringResource(R.string.skill_sports)
    "@cooking" -> stringResource(R.string.skill_cooking)
    "@sewing" -> stringResource(R.string.skill_sewing)
    "@first_aid" -> stringResource(R.string.skill_first_aid)
    "@public_speaking" -> stringResource(R.string.skill_public_speaking)
    "@organising_events" -> stringResource(R.string.skill_organising_events)
    "@fundraising" -> stringResource(R.string.skill_fundraising)
    "@accounting" -> stringResource(R.string.skill_accounting)
    "@counselling" -> stringResource(R.string.skill_counselling)
    else -> name
}

/** Every skill known (common ones, then those members added) with its words, for choosing and matching typed names. */
@Composable
private fun knownSkills(added: List<String>): List<Pair<String, String>> =
    (Skills.COMMON + added.filter { it !in Skills.COMMON }).map { it to skillWords(it) }

/** One's skills on My profile, under their heading: "Swimming, can teach", each opening its page; then Add a skill. */
@Composable
fun MySkillsSection(list: List<Skill>, enabled: Boolean, onOpen: (String) -> Unit, onAdd: () -> Unit) {
    SectionTitle(stringResource(R.string.my_skills_heading))
    if (list.isEmpty()) StatusText(stringResource(R.string.my_skills_none), isError = false, Modifier.padding(horizontal = 4.dp))
    list.forEach { s ->
        val words = skillWords(s.name)
        OutlinedButton(onClick = { onOpen(s.name) }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (s.teaches) stringResource(R.string.skill_can_teach, words) else words)
        }
    }
    if (list.size < Skills.MOST) {
        Button(onClick = onAdd, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.my_skills_add))
        }
    } else StatusText(stringResource(R.string.my_skills_most, Skills.MOST), isError = false, Modifier.padding(horizontal = 4.dp))
}

/**
 * Adding a skill: chosen from those known as one types (so everyone writes it one way), or added as typed when nobody
 * has it yet; then whether one can teach it. [onDone] when saved or left.
 */
@Composable
fun AddSkillPage(orgId: String, personId: String, recordName: String, mine: List<Skill>, actor: Actor, source: SkillsSource, onDone: () -> Unit) {
    var added by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(orgId) { source.watchNames(orgId).collect { answer -> answer.getOrNull()?.let { added = it } } }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val known = knownSkills(added)
    val shown: (String) -> String = { name -> known.firstOrNull { it.first == name }?.second ?: name }
    val pick = chosen
    if (pick == null) {
        BackHandler(onBack = onDone)
        ChoicePage(
            title = stringResource(R.string.my_skills_add),
            options = known.filter { (name, _) -> mine.none { it.name == name } },
            selected = null, noneLabel = null,
            onPick = { chosen = it }, onCancel = onDone,
            canAdd = { typed -> Skills.canAdd(typed, known.map { it.first }, shown) },
            onAddTyped = { typed -> chosen = Skills.added(typed, known.map { it.first }, shown) }
        )
    } else {
        BackHandler { chosen = null }
        SkillPage(orgId, personId, recordName, mine, Skill(pick), isNew = true, actor, source, onDone)
    }
}

/**
 * One skill on its own page: whether one can teach it (saved at once), and removing it. For a new one, "Add this skill"
 * saves it with the answer.
 */
@Composable
fun SkillPage(orgId: String, personId: String, recordName: String, mine: List<Skill>, skill: Skill, isNew: Boolean, actor: Actor,
              source: SkillsSource, onDone: () -> Unit) {
    var teaches by rememberSaveable { mutableStateOf(skill.teaches) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun save(list: List<Skill>, then: () -> Unit) {
        busy = true
        problem = null
        scope.launch {
            when (val result = source.save(orgId, personId, recordName, list, actor)) {
                ActionResult.Done -> { saved = true; then() }
                is ActionResult.Problem -> problem = result.message
            }
            busy = false
        }
    }
    if (!isNew) BackHandler(onBack = onDone)
    val words = skillWords(skill.name)
    ClassicPage(top = { Heading(words) }, rows = buildList {
        problem?.let { add(ClassicRow.Line("problem", stringResource(it), error = true, live = true)) }
        if (saved && !isNew) add(ClassicRow.Line("saved", stringResource(R.string.skill_saved), live = true))
        add(ClassicRow.Toggle("teaches", stringResource(R.string.skill_teaches), checked = teaches, enabled = !busy) { on ->
            teaches = on
            if (!isNew) save(Skills.with(mine, Skill(skill.name, on))) {}
        })
        if (isNew) {
            add(ClassicRow.Action("add", stringResource(R.string.skill_add_this), style = ClassicRow.FILLED, enabled = !busy) {
                save(Skills.with(mine, Skill(skill.name, teaches)), onDone)
            })
            add(ClassicRow.Action("cancel", stringResource(R.string.cancel), enabled = !busy, onClick = onDone))
        } else {
            add(ClassicRow.Action("remove", stringResource(R.string.skill_remove), style = ClassicRow.DANGER, enabled = !busy) {
                save(mine.filter { it.name != skill.name }, onDone)
            })
            add(ClassicRow.Action("done", stringResource(R.string.menu_close), enabled = !busy, onClick = onDone))
        }
    })
}

/**
 * Finding people by a skill (those who see members' details, or every member where the organisation allows it): choose
 * the skill as one types, then who listed it, those who can teach it first. [onOpenPerson] opens a person's record, for
 * those who may; [canOpenToAll] offers letting every member search (those who set up members).
 */
@Composable
fun SkillSearchArea(orgId: String, actor: Actor, source: SkillsSource, onBack: () -> Unit,
                    onOpenPerson: ((String) -> Unit)? = null, canOpenToAll: Boolean = false) {
    var added by remember { mutableStateOf<List<String>>(emptyList()) }
    var openToAll by remember { mutableStateOf(false) }
    LaunchedEffect(orgId) { source.watchNames(orgId).collect { answer -> answer.getOrNull()?.let { added = it } } }
    LaunchedEffect(orgId) { source.watchOpenToAll(orgId).collect { answer -> answer.getOrNull()?.let { openToAll = it } } }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var skill by rememberSaveable { mutableStateOf<String?>(null) }
    var teachOnly by rememberSaveable { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<SkilledPerson>?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(skill) {
        found = null
        problem = null
        skill?.let { s -> source.find(orgId, s).fold({ found = it }, { problem = mv.mns.ngo.data.messageForDatabaseError(it) }) }
    }
    val known = knownSkills(added)
    if (choosing) {
        BackHandler { choosing = false }
        ChoicePage(stringResource(R.string.skills_find), known, skill, null, onPick = { skill = it; choosing = false }, onCancel = { choosing = false })
        return
    }
    BackHandler(onBack = onBack)
    val words = skill?.let { skillWords(it) }
    ClassicPage(top = { Heading(stringResource(R.string.skills_find)) }, rows = buildList {
        problem?.let { add(ClassicRow.Line("problem", stringResource(it), error = true, live = true)) }
        add(ClassicRow.Line("help", stringResource(R.string.skills_find_help)))
        add(ClassicRow.Action("skill", if (words == null) stringResource(R.string.skills_find) else words, dropDown = true) { choosing = true })
        if (skill != null) add(ClassicRow.Toggle("teach-only", stringResource(R.string.skills_teach_only), checked = teachOnly) { teachOnly = it })
        val list = found?.filter { !teachOnly || it.teaches }
        if (words != null && list != null) {
            if (list.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.skills_found_none, words), live = true, tone = ClassicRow.EMPTY))
            else {
                add(ClassicRow.Line("count", stringResource(R.string.members_found, list.size), live = true))
                list.forEach { p ->
                    val line = if (p.teaches) stringResource(R.string.skill_can_teach, p.name) else p.name
                    add(ClassicRow.Item("p-${p.personId}", line, onClick = onOpenPerson?.let { open -> { open(p.personId) } }))
                }
            }
        }
        if (canOpenToAll) {
            add(ClassicRow.Toggle("open-to-all", stringResource(R.string.skills_open_to_all), stringResource(R.string.skills_open_to_all_help),
                checked = openToAll, enabled = !busy) { on ->
                busy = true
                scope.launch {
                    (source.openToAll(orgId, on, actor) as? ActionResult.Problem)?.let { problem = it.message }
                    busy = false
                }
            })
        }
        add(ClassicRow.Action("back", stringResource(R.string.menu_close), onClick = onBack))
    })
}
