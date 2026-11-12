package mv.mns.ngo

import mv.mns.ngo.data.PoliciesSource
import mv.mns.ngo.data.Policy
import mv.mns.ngo.data.PolicyInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A policy as kept and read back, and the checks before saving (owner, 2026-11-12). */
class PoliciesTest {
    @Test
    fun aPolicyIsReadBackAsItWasWritten() {
        val p = Policy("p", "Rules", "Of the society", ackRequired = true, version = 2, text = "1. One", effectiveOn = "2026-01-01",
            approvedBy = "General meeting", reviewOn = "2027-01-01", publishedOn = "2025-12-20", publishedByName = "Naanu")
        assertEquals(p, PoliciesSource.read("p", PoliciesSource.write(p)))
    }

    @Test
    fun theReviewIsDueOnlyOnceTheDayHasComeAndOnlyWhenPublished() {
        val p = Policy("p", "Rules", version = 1, reviewOn = "2026-11-12")
        assertFalse(p.reviewDue("2026-11-11"))
        assertTrue(p.reviewDue("2026-11-12"))
        assertFalse(p.copy(version = 0).reviewDue("2026-12-01"))
        assertFalse(p.copy(reviewOn = "").reviewDue("2026-12-01"))
    }

    @Test
    fun aPolicyNeedsANameAndItsTextSomethingToRead() {
        assertEquals(R.string.policy_error_title, PolicyInput.titleProblem("  "))
        assertNull(PolicyInput.titleProblem("Rules"))
        assertEquals(R.string.policy_error_text, PolicyInput.textProblem("\n \n"))
        assertNull(PolicyInput.textProblem("Only a line of text."))
        assertNull(PolicyInput.textProblem("1. One"))
    }
}
