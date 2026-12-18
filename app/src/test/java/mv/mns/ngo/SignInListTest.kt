package mv.mns.ngo

import mv.mns.ngo.data.SignInList
import org.junit.Assert.assertEquals
import org.junit.Test

/** The sign-in list is asked about one email at a time, by the email's fingerprint. */
class SignInListTest {
    @Test
    fun anEmailsFingerprintIgnoresCaseAndSpaces() {
        val expected = "678a1e9ed1dbef5a2604616c42b9362e76ef4478f670861fd9f0208ba1af60c4"
        assertEquals(expected, SignInList.key("naanu@bvism.mv"))
        assertEquals(expected, SignInList.key("  Naanu@BVISM.mv "))
    }

    @Test
    fun selfAudit_removingAccessIsNamedAfterWhenItLastChanged_asTheRulesCount() {
        // Rounded down to the millisecond, as the database rules' toMillis() does.
        assertEquals("a@bvism.mv-removed-1734480000123",
            mv.mns.ngo.data.removedId("a@bvism.mv", com.google.firebase.Timestamp(1734480000, 123_999_999)))
    }
}
