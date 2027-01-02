package mv.mns.ngo.ui.classes

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import mv.mns.ngo.R
import mv.mns.ngo.data.Actor
import mv.mns.ngo.data.PoliciesSource
import mv.mns.ngo.data.Policy
import mv.mns.ngo.data.SchoolClass
import mv.mns.ngo.ui.ClassicPage
import mv.mns.ngo.ui.ClassicRow

/**
 * A class's rules (owner, 2026-12-13): the policies published for it, or for every class, by those who look after
 * classes (the organisation's own, or a committee's that runs classes). Read inside the class by its teachers and
 * students, who follow them; null while not known.
 */
@Composable
internal fun rememberClassRules(orgId: String, classId: String, runBy: String? = null): List<Policy>? {
    var rules by remember(orgId, classId, runBy) { mutableStateOf<List<Policy>?>(null) }
    LaunchedEffect(orgId, classId, runBy) {
        PoliciesSource().watch(orgId, all = false).collect { a -> a.getOrNull()?.let { all -> rules = all.filter { it.forClass(classId, runBy) } } }
    }
    return rules
}

/** The class's rules, each opened to read (and confirm, when it asks); Back returns to the class. */
@Composable
internal fun ClassRulesArea(orgId: String, c: SchoolClass, rules: List<Policy>, actor: Actor, myName: String, onBack: () -> Unit) {
    var open by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    var backFrom by rememberSaveable(c.id) { mutableStateOf<String?>(null) }
    val shown = rules.firstOrNull { it.id == open }
    if (shown != null) {
        val leave = { backFrom = "r-${shown.id}"; open = null }
        mv.mns.ngo.ui.policies.PolicyArea(orgId, shown, actor, myName, canManage = false, source = PoliciesSource().of(shown),
            startWriting = false, onWriting = {}, onRemoved = leave, onBack = leave, readsDraft = false)
        return
    }
    BackHandler(onBack = onBack)
    val openWord = stringResource(R.string.org_open)
    val rows = buildList {
        if (rules.isEmpty()) add(ClassicRow.Line("none", stringResource(R.string.class_rules_none), tone = ClassicRow.EMPTY))
        rules.forEach { p ->
            add(ClassicRow.Item("r-${p.id}", p.title, listOfNotNull(p.about.ifBlank { null },
                p.groupName.ifBlank { null }?.let { stringResource(R.string.notice_from_group, it) }).joinToString(" ").ifBlank { null },
                openWord, R.drawable.ic_tool_policies) { open = p.id })
        }
        add(ClassicRow.Action("back", stringResource(R.string.class_back), onClick = onBack))
    }
    ClassicPage(top = { ClassHeading(stringResource(R.string.class_rules_heading, c.name)) }, rows = rows, focusId = backFrom)
}
