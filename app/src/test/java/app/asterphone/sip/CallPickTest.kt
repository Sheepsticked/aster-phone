package app.asterphone.sip

import app.asterphone.sip.CallPhase.Connected
import app.asterphone.sip.CallPhase.Dialing
import app.asterphone.sip.CallPhase.Ended
import app.asterphone.sip.CallPhase.OnHold
import app.asterphone.sip.CallPhase.Ringing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallPickTest {
    private fun pick(focused: String?, vararg calls: Pair<String, CallPhase>): CallPick<String> {
        val phases = calls.toMap()
        return pickCalls(calls.map { it.first }, focused) { phases.getValue(it) }
    }

    @Test
    fun noCallsShowNothing() = assertEquals(CallPick<String>(null, null), pick(null))

    @Test
    fun aSingleCallIsShownWhateverItsPhase() {
        assertEquals(CallPick("a", null), pick(null, "a" to Ringing))
        assertEquals(CallPick("a", null), pick("a", "a" to Connected))
        assertEquals(CallPick("a", null), pick("a", "a" to Ended))
    }

    @Test
    fun aCallRingingDuringAnotherWaitsBesideIt() {
        assertEquals(CallPick("a", "b"), pick("a", "a" to Connected, "b" to Ringing))
        // Before anything is focused, the answered call still comes first.
        assertEquals(CallPick("a", "b"), pick(null, "b" to Ringing, "a" to Connected))
    }

    @Test
    fun theFocusedCallStaysShownWhileTheOtherIsHeld() {
        assertEquals(CallPick("b", "a"), pick("b", "a" to OnHold, "b" to Connected))
        assertEquals(CallPick("a", "b"), pick("a", "a" to Connected, "b" to OnHold))
    }

    @Test
    fun whenTheShownCallEndsTheOtherTakesItsPlace() {
        assertEquals(CallPick("a", null), pick("b", "a" to OnHold, "b" to Ended))
        assertEquals(CallPick("b", null), pick("a", "a" to Ended, "b" to Ringing))
    }

    @Test
    fun anEndedCallIsNeverTheOtherCall() = assertEquals(CallPick("a", null), pick("a", "a" to Connected, "b" to Ended))

    @Test
    fun aNewCallRingsOnlyWhenTheOtherCanBeHeld() {
        assertFalse(turnAway(emptyList()))
        assertFalse(turnAway(listOf(Connected)))
        assertFalse(turnAway(listOf(OnHold)))
        assertFalse(turnAway(listOf(Connected, Ended)))
        assertTrue(turnAway(listOf(Ringing)))
        assertTrue(turnAway(listOf(Dialing)))
        assertTrue(turnAway(listOf(Connected, OnHold)))
    }
}
