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
}
