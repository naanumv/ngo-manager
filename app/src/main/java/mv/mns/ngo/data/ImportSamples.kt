package mv.mns.ngo.data

/**
 * A sample file for every import (owner, 2026-12-27: "each import page explains how to make the file, with a sample").
 * Each is the column names the import reads, then example rows written as people write them (dates as 13/02/2025,
 * several names in one cell). Tests run every sample through its own import, so a sample always imports as it is.
 * Names come from the organisation where they must match (a class's students, a group's people); otherwise examples.
 */
object ImportSamples {
    private const val PERSON_A = "Aminath Ali"
    private const val PERSON_B = "Ibrahim Hassan"
    private const val PERSON_C = "Mariyam Saeed"

    /** One example answer for a question of the organisation's own form, as the import reads it. */
    fun answer(field: FormField): String = when (field.type) {
        FieldType.Number -> "3"
        FieldType.Date -> "13/02/2025"
        FieldType.Choice, FieldType.Choices -> field.choices.firstOrNull().orEmpty()
        FieldType.YesNo -> "Yes"
        FieldType.Phone -> "7771234"
        FieldType.Email -> "name@example.com"
        FieldType.Link -> "https://example.com"
        FieldType.Country -> "Maldives"
        FieldType.Time -> "14:30"
        FieldType.Text -> "Example"
    }

    /**
     * Members: [columns] as the import page shows them (full name, the form's questions, current, joined, left), with
     * two people. [yes]: the word for yes in the person's language.
     */
    fun members(columns: List<String>, form: MemberForm, yes: String): List<List<String>> {
        val questions = form.inUse
        fun row(name: String, joined: String) = listOf(name) + questions.map { answer(it) } + listOf(yes, joined, "")
        return listOf(columns, row(PERSON_A, "13/02/2025"), row(PERSON_B, "01/06/2024"))
    }

    /**
     * Activities, in the columns their export writes (so a backup and a new file look alike). [members]: members'
     * full names, as the register has them, so those who took part are found (none: the cell stays empty).
     */
    fun activities(form: MemberForm, members: List<String>): List<List<String>> {
        val questions = form.inUse
        val took = members.take(2).joinToString("; ")
        fun row(vararg cells: String) = cells.toList() + questions.map { answer(it) }
        return listOf(ActivityImport.ENGLISH_COLUMNS + questions.map { it.label },
            row("08/03/2025", "Awareness", "We held it", "Island Council", "Beach road", took, "", "",
                "Awareness walk", "A walk along the beach road for White Cane Day.", "about 200", "Women 120; Men 80"),
            row("15/04/2025", "Workshop", "We attended", "", "Community hall", members.getOrNull(2).orEmpty(), "", "", "Braille workshop", "", "", ""))
    }

    /** Money entries kept before the app, such as an old cash book. */
    fun finance(): List<List<String>> = listOf(
        listOf("Date", "Remark", "Contact", "Category", "Cash in", "Cash out", "Mode", "Budget", "Reference"),
        listOf("05/01/2025", "Membership fees", PERSON_A, "Membership fees", "500", "", "Cash", "", "R-001"),
        listOf("12/01/2025", "Banners for the awareness walk", "Island Print", "Printing", "", "1200", "Bank", "", "INV-77"))

    /** Budgets: one row for the budget, then one row for each of its lines. */
    /** Inventory: a thing counted by size, kept by two, and one kept one by one with its number. */
    fun inventory(): List<List<String>> {
        fun row(vararg cells: Pair<String, String>) = InventoryImport.COLUMN_NAMES.map { c -> cells.firstOrNull { it.first == c }?.second.orEmpty() }
        return listOf(InventoryImport.COLUMN_NAMES,
            row(InventoryImport.THING to "T-shirts", InventoryImport.SIZE to "Large", InventoryImport.COUNT to "24",
                InventoryImport.KEPT_BY to PERSON_A, InventoryImport.FROM to "Bought for fundraising", InventoryImport.RECEIVED_ON to "10/02/2025", InventoryImport.UNIT to "pieces"),
            row(InventoryImport.THING to "T-shirts", InventoryImport.SIZE to "Small", InventoryImport.COUNT to "14", InventoryImport.KEPT_BY to PERSON_B),
            row(InventoryImport.THING to "Laptop", InventoryImport.COUNT to "1", InventoryImport.KEPT_BY to PERSON_C,
                InventoryImport.NUMBER to "LT-02", InventoryImport.NOTE to "Charger included"))
    }

    fun budgets(): List<List<String>> {
        fun row(vararg cells: Pair<String, String>) = BudgetsImport.COLUMN_NAMES.map { c -> cells.firstOrNull { it.first == c }?.second.orEmpty() }
        return listOf(BudgetsImport.COLUMN_NAMES,
            row(BudgetsImport.BUDGET to "Awareness walk", BudgetsImport.FOR to "Event", BudgetsImport.FROM to "01/03/2025",
                BudgetsImport.TO to "31/03/2025", BudgetsImport.AMOUNT to "1700", BudgetsImport.PASSED_BY to "Executive committee",
                BudgetsImport.DESCRIPTION to "The walk along the beach road"),
            row(BudgetsImport.BUDGET to "Awareness walk", BudgetsImport.LINE to "Banners", BudgetsImport.KIND to "Printing",
                BudgetsImport.LINE_AMOUNT to "1200"),
            row(BudgetsImport.BUDGET to "Awareness walk", BudgetsImport.LINE to "Water", BudgetsImport.KIND to "Refreshments",
                BudgetsImport.COUNT to "100", BudgetsImport.UNIT to "bottles", BudgetsImport.EACH to "5",
                BudgetsImport.TIMES to "1", BudgetsImport.TIMES_UNIT to "day"))
    }

    /** Past meetings, one row each; [people]: the group's people's names, so those present are found. */
    fun meetings(people: List<String>): List<List<String>> {
        val names = people.take(3).ifEmpty { listOf(PERSON_A, PERSON_B, PERSON_C) }
        return listOf(MeetingsImport.COLUMN_NAMES,
            listOf("13/02/2025", "16:00", "17:30", "3", names.first(), names.joinToString(", "), "",
                "1: Plans for the awareness walk\n2: Next year's budget",
                "1: The walk is held on 8 March, proposed by ${names.first()}, seconded by ${names.last()}.",
                "More volunteers are needed for the walk.", "The meeting cost nothing."))
    }

    /** Class attendance as a register: a Name column, then one column for each day, each cell P or A. */
    fun attendance(students: List<String>): List<List<String>> {
        val names = students.take(3).ifEmpty { listOf(PERSON_A, PERSON_B) }
        return listOf(listOf("Name", "05/01/2025", "12/01/2025")) +
            names.mapIndexed { i, n -> listOf(n, "P", if (i == 1) "A" else "P") }
    }

    /** Teachers' attendance as a register, as the class's. */
    fun teachers(teachers: List<String>): List<List<String>> = attendance(teachers)

    /** What each student memorised before: a Name column and the parts, such as 1-7. */
    fun memorised(students: List<String>): List<List<String>> {
        val names = students.take(2).ifEmpty { listOf(PERSON_A, PERSON_B) }
        return listOf(listOf("Name", "Memorised")) + names.mapIndexed { i, n -> listOf(n, if (i == 0) "1-7" else "30") }
    }

    /** A group's posts kept elsewhere. */
    fun posts(): List<List<String>> = listOf(
        listOf("Title", "Text", "Writer", "Date"),
        listOf("Awareness walk", "The walk is on 8 March at 4 in the afternoon, from the council office.", PERSON_A, "01/03/2025"))
}
