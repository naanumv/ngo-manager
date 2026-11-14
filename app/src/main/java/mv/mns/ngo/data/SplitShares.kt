package mv.mns.ngo.data

/*
 * Sharing one payment out between lines (owner, 2026-11-14: a 696.00 payback split between two kinds). The payment's
 * total is kept as it was when it was split (typed, or read from the receipt); one line, the one added last until
 * its amount is typed, takes what is left of it, so the lines always add up to the payment unless changed by hand.
 */
object SplitShares {
    /** [amounts] (as typed) with the line at [rest] set to what is left of [total] after the others; empty when nothing is left. */
    fun withRest(amounts: List<String>, total: Long?, rest: Int?): List<String> {
        if (total == null || rest == null || rest !in amounts.indices) return amounts
        val others = amounts.filterIndexed { i, _ -> i != rest }.sumOf { Money.parse(it) ?: 0L }
        val left = total - others
        return amounts.mapIndexed { i, a -> if (i == rest) (if (left > 0) Money.typed(left) else "") else a }
    }

    /** What is still to share out of [total] after [amounts] (below 0: the lines are more than the payment). */
    fun left(total: Long, amounts: List<String>): Long = total - amounts.sumOf { Money.parse(it) ?: 0L }

    /** The line taking the rest once the line at [removed] is taken away (null when it was that one). */
    fun restAfterRemoving(rest: Int?, removed: Int): Int? = when {
        rest == null || rest == removed -> null
        removed < rest -> rest - 1
        else -> rest
    }
}
