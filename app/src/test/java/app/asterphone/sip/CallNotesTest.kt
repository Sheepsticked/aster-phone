package app.asterphone.sip

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.linphone.core.Call
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CallNotesTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun notesSurviveARestart() {
        val full = CallNote("a1", "Office", forwardedFrom = "5550199", tones = ",,12", busy = true, hidden = true)
        CallNotes(context).apply {
            this["one"] = full
            this["two"] = CallNote()
        }
        val again = CallNotes(context)
        assertEquals(full, again["one"])
        assertEquals(CallNote(), again["two"])
        assertNull(again["three"])
        assertNull(again[null])
    }

    @Test
    fun onlyManyNotesArePruned() {
        val notes = CallNotes(context)
        notes["kept"] = CallNote("a1")
        notes.prune(emptySet())
        assertEquals(CallNote("a1"), notes["kept"])
        repeat(1000) { notes["old-$it"] = CallNote() }
        notes.prune(setOf("kept"))
        val again = CallNotes(context)
        assertEquals(CallNote("a1"), again["kept"])
        assertNull(again["old-0"])
    }

    @Test
    fun namesHowAnIncomingCallEnded() {
        assertNull(outcomeOf(Call.Status.Success, busy = false))
        assertNull(outcomeOf(Call.Status.Missed, busy = false))
        assertEquals(CallOutcome.Declined, outcomeOf(Call.Status.Declined, busy = false))
        assertEquals(CallOutcome.Busy, outcomeOf(Call.Status.Declined, busy = true))
        assertEquals(CallOutcome.Busy, outcomeOf(Call.Status.EarlyAborted, busy = false))
        assertEquals(CallOutcome.AnsweredElsewhere, outcomeOf(Call.Status.AcceptedElsewhere, busy = false))
    }

    @Test
    fun recognizesAWithheldNumber() {
        assertTrue(isWithheld("anonymous", "192.0.2.10"))
        assertTrue(isWithheld("Anonymous", "anonymous.invalid"))
        assertFalse(isWithheld("501", "192.0.2.10"))
        assertFalse(isWithheld(null, null))
    }
}
