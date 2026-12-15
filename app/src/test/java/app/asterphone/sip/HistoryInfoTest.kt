package app.asterphone.sip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryInfoTest {
    @Test
    fun theTargetBeforeTheForwardingCauseIsTheNumberForwardedFrom() {
        val header = "<sip:5550199@192.0.2.10>;index=1,<sip:502@192.0.2.10;cause=302>;index=1.1"
        assertEquals("5550199", historyInfoOrigin(header))
        val routed = "<sip:+1234567890@sip.example.com>;index=1, <sip:5550199@192.0.2.10>;index=1.1;rc=1, " +
            "<sip:502@192.0.2.10;cause=408>;index=1.1.1;mp=1.1"
        assertEquals("5550199", historyInfoOrigin(routed))
    }

    @Test
    fun aSingleTargetIsTheNumberForwardedFrom() =
        assertEquals("5550199", historyInfoOrigin("\"Mobile\" <sip:5550199@192.0.2.10>;index=1"))

    @Test
    fun readsTelAndSecureTargets() {
        assertEquals("+1234567890", historyInfoOrigin("<tel:+1234567890;phone-context=example.com>;index=1, <sips:502@sip.example.com;cause=486>;index=1.1"))
        assertEquals("501", historyInfoOrigin("<sips:501@sip.example.com>;index=1, <sip:502@sip.example.com?Reason=SIP%3Bcause%3D480;cause=480>;index=1.1"))
    }

    @Test
    fun routingWithoutACauseIsNotForwarding() =
        assertNull(historyInfoOrigin("<sip:+1234567890@sip.example.com>;index=1, <sip:502@192.0.2.10>;index=1.1;rc=1"))

    @Test
    fun noHeaderNoNumber() {
        assertNull(historyInfoOrigin(null))
        assertNull(historyInfoOrigin(""))
    }
}
