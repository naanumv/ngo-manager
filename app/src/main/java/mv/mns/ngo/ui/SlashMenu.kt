package mv.mns.ngo.ui

import android.content.Context
import android.text.InputType
import android.widget.EditText
import mv.mns.ngo.R

/**
 * Typing "/" while writing offers what can be put in at the cursor, as Telegram's commands do (owner, 2026-12-06):
 * a policy's points and chapters, and a link, phone number or email anywhere. Only a "/" typed on its own (at the
 * start of a line or after a space, nothing right after it) opens it, so "http://" or "1/2" is written as typed.
 * Chosen: the "/" goes and the choice is put in its place, in the field itself, so a screen reader stays there.
 * Closed without choosing: the "/" stays, as typed.
 */
object SlashMenu {
    /** What can be put in: [POLICY_NEXT], [POLICY_INSIDE] and [POLICY_TOP] only where a policy is written. */
    enum class Item { POLICY_NEXT, POLICY_INSIDE, POLICY_TOP, LINK, PHONE, EMAIL }

    val POLICY = listOf(Item.POLICY_NEXT, Item.POLICY_INSIDE, Item.POLICY_TOP, Item.LINK, Item.PHONE, Item.EMAIL)
    val WRITING = listOf(Item.LINK, Item.PHONE, Item.EMAIL)

    /**
     * Where a "/" was just typed on its own in [after] (the text before was [before]), or null: one character added,
     * a "/", at the start or after a space or new line, and nothing but a space or new line right after it.
     */
    fun typedAt(before: String, after: String): Int? {
        if (after.length != before.length + 1) return null
        val at = after.indices.firstOrNull { i -> i >= before.length || after[i] != before[i] } ?: return null
        if (after[at] != '/' || after.removeRange(at, at + 1) != before) return null
        val startsWord = at == 0 || after[at - 1].isWhitespace()
        val endsWord = at + 1 >= after.length || after[at + 1].isWhitespace()
        return at.takeIf { startsWord && endsWord }
    }

    /** Called with each change of a field's text: opens the list when a "/" was just typed on its own. */
    fun watch(context: Context, focus: InputFocus, before: String, after: String, items: List<Item>) {
        typedAt(before, after)?.let { at -> open(context, focus, at, items) }
    }

    /** What a link, phone number or email typed in the second step reads as in the text ("Phone: 7771234"). */
    fun written(context: Context, item: Item, typed: String): String = typed.trim().let { t ->
        when (item) {
            Item.LINK -> t
            Item.PHONE -> context.getString(R.string.slash_written_phone, t)
            Item.EMAIL -> context.getString(R.string.slash_written_email, t)
            else -> t
        }
    }

    /**
     * Opens the list for the "/" typed at [at] in the field [focus]. [policy]: puts a policy's point or chapter in
     * (given where the "/" was, after it is taken out). Returns nothing; changes are made in the field itself.
     */
    fun open(context: Context, focus: InputFocus, at: Int, items: List<Item>, policy: ((Item, Int) -> Unit)? = null) {
        val names = items.map { context.getString(nameOf(it)) }
        android.app.AlertDialog.Builder(context)
            .setTitle(R.string.slash_title)
            .setItems(names.toTypedArray()) { _, which ->
                val item = items[which]
                focus.insert(at, at + 1, "")
                when (item) {
                    Item.POLICY_NEXT, Item.POLICY_INSIDE, Item.POLICY_TOP -> policy?.invoke(item, at)
                    else -> ask(context, item) { typed -> if (typed.isNotBlank()) focus.insert(at, at, written(context, item, typed)) ; focus.request(showKeyboard = true) }
                }
            }
            .setNegativeButton(R.string.slash_keep, null)
            .show()
            .listView?.accessibilityDelegate = KeepFocusedRow()
    }

    private fun nameOf(item: Item): Int = when (item) {
        Item.POLICY_NEXT -> R.string.policy_insert_next
        Item.POLICY_INSIDE -> R.string.policy_insert_inside
        Item.POLICY_TOP -> R.string.policy_insert_top
        Item.LINK -> R.string.slash_link
        Item.PHONE -> R.string.slash_phone
        Item.EMAIL -> R.string.slash_email
    }

    /** The link, phone number or email itself, typed in a small box of its own, with the right keyboard. */
    private fun ask(context: Context, item: Item, onDone: (String) -> Unit) {
        val box = EditText(context).apply {
            inputType = when (item) {
                Item.PHONE -> InputType.TYPE_CLASS_PHONE
                Item.EMAIL -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
            hint = context.getString(nameOf(item))
        }
        android.app.AlertDialog.Builder(context)
            .setTitle(nameOf(item))
            .setView(box)
            .setPositiveButton(R.string.slash_put_in) { _, _ -> onDone(box.text.toString()) }
            .setNegativeButton(R.string.cancel) { _, _ -> onDone("") }
            .show()
        box.requestFocus()
    }
}
