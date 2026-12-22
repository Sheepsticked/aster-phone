package app.asterphone.sip

import app.asterphone.data.SipAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MatchAccountTest {
    private val office = SipAccount("a1", "Office", "501", "secret", "192.0.2.10")
    private val line = SipAccount("a2", "Line", "502", "secret", "192.0.2.10")
    private val home = SipAccount("a3", "Home", "501", "secret", "sip.example.com")

    @Test
    fun matchesTheUsernameOnTheSameServerFirst() {
        assertEquals(home, matchAccount(listOf(office, line, home), "501", "sip.example.com"))
        assertEquals(office, matchAccount(listOf(office, line, home), "501", "192.0.2.10"))
    }

    @Test
    fun matchesTheUsernameOnAnyServer() = assertEquals(line, matchAccount(listOf(office, line, home), "502", "198.51.100.1"))

    @Test
    fun aForwardedCallGoesToTheOnlyAccountOnItsServer() =
        assertEquals(home, matchAccount(listOf(office, line, home), "+1234567890", "sip.example.com"))

    @Test
    fun aForwardedCallGoesToTheOnlyAccount() = assertEquals(office, matchAccount(listOf(office), "+1234567890", "127.0.0.1"))

    @Test
    fun aLoggedCallWithoutANoteOnlyGetsAnAccountThatSurelyFits() {
        val all = listOf(office, line, home)
        assertEquals(home, accountWithoutNote(all, "501", "sip.example.com", incoming = false))
        assertEquals(line, accountWithoutNote(all, "502", "198.51.100.1", incoming = true))
        assertNull("two servers have a 501", accountWithoutNote(all, "501", "198.51.100.1", incoming = true))
        assertNull("the account that called is gone", accountWithoutNote(listOf(home), "501", "192.0.2.10", incoming = false))
        assertNull("the only account isn't the one", accountWithoutNote(listOf(line), "501", "192.0.2.10", incoming = true))
    }

    @Test
    fun anUnclearCallMatchesNothing() {
        assertNull(matchAccount(listOf(office, line), "+1234567890", "192.0.2.10"))
        assertNull(matchAccount(listOf(office, line), "+1234567890", null))
        assertNull(matchAccount(emptyList(), "501", "192.0.2.10"))
    }
}
