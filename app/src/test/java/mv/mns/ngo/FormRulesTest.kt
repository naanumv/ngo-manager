package mv.mns.ngo

import mv.mns.ngo.data.ChoiceRename
import mv.mns.ngo.data.ChoiceText
import mv.mns.ngo.data.FieldType
import mv.mns.ngo.data.FormField
import mv.mns.ngo.data.MemberForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The member form's rules: unique answers, conditions, and choices that depend on another answer. */
class FormRulesTest {

    private val country = FormField("country", "Country", FieldType.Country)
    private val atoll = FormField("atoll", "Atoll", FieldType.Choice, choices = listOf("Seenu", "Laamu"),
        showWhenField = "country", showWhenValue = "MV")
    private val island = FormField("island", "Island", FieldType.Choice, choices = listOf("Hithadhoo", "Maradhoo", "Gan"),
        choicesFrom = "atoll", choiceGroups = linkedMapOf("Seenu" to listOf("Hithadhoo", "Maradhoo"), "Laamu" to listOf("Gan", "Hithadhoo")))
    private val form = MemberForm(listOf(country, atoll, island))

    @Test
    fun pastedChoicesAreReadByLine() {
        assertEquals(listOf("Hithadhoo", "Maradhoo", "Feydhoo"), ChoiceText.list("Hithadhoo\n Maradhoo, Feydhoo\n\nHithadhoo"))
        val parsed = ChoiceText.groups("seenu: Hithadhoo, Maradhoo\nLaamu: Gan\n", "Atoll", atoll.choices)
        assertEquals(ChoiceText.Parsed.Groups(linkedMapOf("Seenu" to listOf("Hithadhoo", "Maradhoo"), "Laamu" to listOf("Gan"))), parsed)
        assertEquals("Seenu: Hithadhoo, Maradhoo\nLaamu: Gan, Hithadhoo", ChoiceText.of(island))
    }

    @Test
    fun pastedGroupsExplainTheirMistakes() {
        assertEquals(ChoiceText.Parsed.Problem(R.string.error_choices_colon, listOf("Seenu Hithadhoo")),
            ChoiceText.groups("Seenu Hithadhoo", "Atoll", atoll.choices))
        assertEquals(ChoiceText.Parsed.Problem(R.string.error_choices_unknown_group, listOf("Addu", "Atoll")),
            ChoiceText.groups("Addu: Hithadhoo", "Atoll", atoll.choices))
        assertEquals(ChoiceText.Parsed.Problem(R.string.error_choices_group_empty, listOf("Seenu")),
            ChoiceText.groups("Seenu: ", "Atoll", atoll.choices))
        assertEquals(ChoiceText.Parsed.Problem(R.string.error_choices_groups_missing, listOf("Atoll")),
            ChoiceText.groups(" \n", "Atoll", atoll.choices))
    }

    @Test
    fun fieldsAppearOnlyWhenTheirConditionIsMet() {
        assertFalse(form.shows(atoll, mapOf("country" to "IN")))
        assertTrue(form.shows(atoll, mapOf("country" to "MV")))
        // Island waits for an atoll, and disappears with the atoll when the country is not the Maldives.
        assertFalse(form.shows(island, mapOf("country" to "MV")))
        assertTrue(form.shows(island, mapOf("country" to "MV", "atoll" to "Laamu")))
        assertFalse(form.shows(island, mapOf("country" to "IN", "atoll" to "Laamu")))
        assertEquals(listOf("Gan", "Hithadhoo"), form.options(island, mapOf("atoll" to "Laamu")))
    }

    @Test
    fun aRetiredConditionNeverHidesAField() {
        val withoutCountry = form.withField(country.copy(retired = true))
        assertTrue(withoutCountry.shows(withoutCountry.field("atoll")!!, emptyMap()))
    }

    @Test
    fun noTwoFieldsCanWaitForEachOther() {
        assertEquals(listOf("country"), form.possibleConditions("atoll").map { it.id })
        assertEquals(emptyList<String>(), form.possibleChoiceSources("atoll").map { it.id })
        assertEquals(listOf("atoll"), form.possibleChoiceSources("island").map { it.id })
    }

    @Test
    fun aCorrectedSpellingCarriesOver() {
        val fixed = atoll.copy(choices = listOf("Seenu", "Laamu Atoll"))
        assertEquals(listOf(ChoiceRename("atoll", "Laamu", "Laamu Atoll")), ChoiceRename.between(atoll, fixed))
        val after = form.withField(fixed)
        assertEquals(listOf("Seenu", "Laamu Atoll"), after.field("island")!!.choiceGroups.keys.toList())
        // Replacing several choices at once is not a spelling fix: no answers change.
        assertEquals(emptyList<ChoiceRename>(), ChoiceRename.between(atoll, atoll.copy(choices = listOf("A", "B"))))
        val islandFixed = island.copy(choiceGroups = linkedMapOf("Seenu" to listOf("Hithadhu", "Maradhoo"), "Laamu" to listOf("Gan", "Hithadhoo")))
        assertEquals(listOf(ChoiceRename("island", "Hithadhoo", "Hithadhu", "atoll", "Seenu")), ChoiceRename.between(island, islandFixed))
    }

    @Test
    fun uniqueAnswersAreComparedLoosely() {
        val card = FormField("card", "ID card", FieldType.Text, unique = true)
        assertEquals("a123456", card.uniqueValue(" A 123456 "))
        assertNull(card.copy(unique = false).uniqueValue("A123456"))
        assertNull(card.uniqueValue("  "))
        assertFalse(atoll.canBeUnique)
    }

    @Test
    fun theHistorySaysWhatChanged() {
        val after = form.move("island", -1).withField(FormField("card", "ID card", FieldType.Text))
            .withField(country.copy(retired = true)).copy(importOn = true)
        assertEquals(listOf("-Country", "+ID card", "@order", "@import:on"), MemberForm.changes(form, after))
        assertEquals(listOf("@name", "Island"), MemberForm.answerChanges(form, "Ali", "Ali Moosa",
            mapOf("atoll" to "Seenu", "island" to "Hithadhoo"), mapOf("atoll" to "Seenu", "island" to "Maradhoo")))
    }

    @Test
    fun questionsCanDependOnMoneyInOrOutAndTheKind() {
        val shop = FormField("shop", "Which shop?", FieldType.Text, showWhenField = "@type", showWhenValue = "out")
        val trip = FormField("trip", "Which trip?", FieldType.Text, showWhenField = "@kind", showWhenValue = "@travel")
        val money = MemberForm(listOf(shop, trip))
        val out = mapOf("@type" to "out", "@kind" to setOf("@travel", "@meals"))
        assertTrue(money.shows(shop, out))
        assertTrue(money.shows(trip, out))
        assertFalse(money.shows(shop, mapOf("@type" to "in", "@kind" to setOf("@donation"))))
        assertFalse(money.shows(trip, mapOf("@type" to "out", "@kind" to setOf("@meals"))))
        // Forms that do not answer it (members, activities) never show such a question.
        assertFalse(money.shows(shop, emptyMap()))
        // A fixed condition is not one of the form's questions, so nothing waits for it.
        assertTrue(money.possibleConditions(null).isEmpty())
    }
}
