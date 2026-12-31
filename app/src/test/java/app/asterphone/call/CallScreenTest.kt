package app.asterphone.call

import android.app.Application
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.asterphone.sip.CallInfo
import app.asterphone.sip.CallPhase
import app.asterphone.ui.AsterPhoneTheme
import app.asterphone.ui.Samples
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp", application = Application::class)
class CallScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(call: CallInfo?, other: CallInfo? = null) {
        compose.setContent {
            AsterPhoneTheme {
                CallScreen(
                    call = call,
                    onAnswer = { events += "answer" },
                    onDecline = { events += "decline" },
                    onHangUp = { events += "hangup" },
                    onMute = { events += "mute=$it" },
                    onSpeaker = { events += "speaker=$it" },
                    onHold = { events += "hold=$it" },
                    onDtmf = { events += "dtmf=$it" },
                    onClose = { events += "close" },
                    onCallAgain = { events += "again" },
                    other = other,
                    onHangUpAndAnswer = { events += "end+answer" },
                    onSwap = { events += "swap" },
                )
            }
        }
    }

    @Test
    fun ringingCallCanBeAnsweredOrDeclined() {
        show(Samples.incoming)
        compose.onNodeWithText("Incoming call").assertExists()
        compose.onNodeWithText("Office · 501").assertExists()
        compose.onNodeWithText("via Office").assertDoesNotExist()
        compose.onNodeWithContentDescription("Hang up").assertDoesNotExist()
        compose.onNodeWithContentDescription("Answer").performClick()
        compose.onNodeWithContentDescription("Decline").performClick()
        assertEquals(listOf("answer", "decline"), events)
    }

    @Test
    fun connectedCallShowsTimerAndControls() {
        show(Samples.connected)
        compose.onNodeWithText("1:2", substring = true).assertExists()
        compose.onNodeWithContentDescription("Mute").assertIsOn()
        compose.onNodeWithContentDescription("Speaker").assertIsOff()
        compose.onNodeWithContentDescription("Mute").performClick()
        compose.onNodeWithContentDescription("Speaker").performClick()
        compose.onNodeWithContentDescription("Hang up").performClick()
        assertEquals(listOf("mute=false", "speaker=true", "hangup"), events)
    }

    @Test
    fun keypadSendsTonesAndShowsThem() {
        show(Samples.connected)
        compose.onNodeWithTag("key-5").assertDoesNotExist()
        compose.onNodeWithContentDescription("Keypad").performClick()
        "12#".forEach { compose.onNodeWithTag("key-$it").performClick() }
        // Holding 0 sends a 0 tone; "+" is not a DTMF digit.
        compose.onNodeWithTag("key-0").performTouchInput { longClick() }
        assertEquals(listOf("dtmf=1", "dtmf=2", "dtmf=#", "dtmf=0"), events)
        compose.onNodeWithText("12#0").assertExists()
        listOf("ABC", "WXYZ").forEach { compose.onNodeWithText(it, substring = true).assertDoesNotExist() }
        compose.onNodeWithTag("key-0", useUnmergedTree = true).onChildren().assertAll(hasText("0"))
    }

    @Test
    fun holdTogglesAndHeldCallSaysSo() {
        show(Samples.connected)
        compose.onNodeWithContentDescription("Hold").assertIsOff().performClick()
        assertEquals(listOf("hold=true"), events)
    }

    @Test
    fun heldCallCanBeTakenOffHold() {
        show(Samples.onHold)
        compose.onNodeWithText("On hold").assertExists()
        compose.onNodeWithContentDescription("Hold").assertIsOn().performClick()
        compose.onNodeWithContentDescription("Hang up").assertExists()
        assertEquals(listOf("hold=false"), events)
    }

    @Test
    fun heldCallKeepsTheTimerVisible() {
        show(Samples.onHold)
        compose.onNodeWithText("1:2", substring = true).assertExists()
        compose.onNodeWithText("On hold").assertExists()
    }

    @Test
    fun accountLineNamesTheAccountAndItsExtension() {
        show(Samples.connected)
        compose.onNodeWithTag("account-line").assertExists()
        compose.onNodeWithText("GSM line · 502").assertExists()
    }

    @Test
    fun accountLineShowsOnlyTheLabelWithoutAnExtension() {
        show(Samples.incoming.copy(accountExtension = ""))
        compose.onNodeWithText("Office").assertExists()
        compose.onNodeWithText("Office · 501").assertDoesNotExist()
    }

    @Test
    fun accountLineDoesNotRepeatAnExtensionUsedAsTheLabel() {
        show(Samples.incoming.copy(accountLabel = "501", accountExtension = "501"))
        compose.onNodeWithText("501").assertExists()
        compose.onNodeWithText("501 · 501").assertDoesNotExist()
    }

    @Test
    fun noAccountLineWithoutAnAccount() {
        show(Samples.incoming.copy(accountLabel = "", accountExtension = "", accountId = null))
        compose.onNodeWithTag("account-line").assertDoesNotExist()
    }

    @Test
    fun failedCallShowsTheReasonAndTheCodeOnSeparateLines() {
        show(Samples.failed)
        compose.onNodeWithText("Call failed").assertExists()
        compose.onNodeWithText("Number not found").assertExists()
        compose.onNodeWithText("SIP 404").assertExists()
        compose.onNodeWithText("Number not found · SIP 404 Not Found").assertDoesNotExist()
        compose.onNodeWithContentDescription("Hang up").assertDoesNotExist()
    }

    @Test
    fun failedCallOffersCloseAndCallAgain() {
        show(Samples.failed)
        compose.onNodeWithContentDescription("Close").assertExists()
        compose.onNodeWithContentDescription("Call again").assertExists()
        compose.onNodeWithContentDescription("Call again").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("again", "close"), events)
    }

    @Test
    fun failedIncomingCallOffersOnlyClose() {
        show(Samples.failed.copy(incoming = true))
        compose.onNodeWithContentDescription("Call again").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("close"), events)
    }

    @Test
    fun aGenericReasonIsNotShownTwice() {
        show(Samples.failed.copy(endReason = "Call failed · SIP 500 Server Error"))
        compose.onAllNodesWithText("Call failed").assertCountEquals(1)
        compose.onNodeWithText("SIP 500").assertExists()
    }

    @Test
    fun endReasonSplitsIntoReasonAndCode() {
        assertEquals("Busy" to "SIP 486", splitEndReason("Busy · SIP 486 Busy Here"))
        assertEquals("Network error" to null, splitEndReason("Network error"))
    }

    @Test
    fun normalEndSaysCallEndedWithoutButtons() {
        show(Samples.connected.copy(phase = CallPhase.Ended, connectedAt = null))
        compose.onNodeWithText("Call ended").assertExists()
        compose.onNodeWithContentDescription("Close").assertDoesNotExist()
        compose.onNodeWithContentDescription("Call again").assertDoesNotExist()
    }

    @Test
    fun aWaitingCallCanBeDeclinedOrAnswered() {
        show(Samples.connected, other = Samples.waiting)
        compose.onNodeWithTag("waiting-call").assertExists()
        compose.onNodeWithText("Alice Smith").assertExists()
        compose.onNodeWithText("Incoming call · Office").assertExists()
        // The call in progress keeps its controls.
        compose.onNodeWithText("+1234567890").assertExists()
        compose.onNodeWithContentDescription("Hang up").assertExists()
        compose.onNodeWithText("Decline").performClick()
        compose.onNodeWithText("Hold & answer").performClick()
        compose.onNodeWithText("End call & answer").performClick()
        assertEquals(listOf("decline", "answer", "end+answer"), events)
    }

    @Test
    fun aWaitingCallDuringAHeldCallIsJustAnswered() {
        show(Samples.onHold, other = Samples.waiting)
        compose.onNodeWithText("Hold & answer").assertDoesNotExist()
        compose.onNodeWithText("Answer").performClick()
        assertEquals(listOf("answer"), events)
    }

    @Test
    fun aHeldCallCanBeSwappedIn() {
        show(Samples.waiting.copy(phase = CallPhase.Connected), other = Samples.onHold)
        compose.onNodeWithTag("other-call").assertExists()
        compose.onNodeWithText("On hold · 1:2", substring = true).assertExists()
        compose.onNodeWithText("Swap").performClick()
        compose.onNodeWithTag("other-call").performClick()
        assertEquals(listOf("swap", "swap"), events)
    }

    @Test
    fun anOtherCallThatIsNotHeldCannotBeSwapped() {
        show(Samples.onHold, other = Samples.connected.copy(name = "Alice Smith"))
        compose.onNodeWithText("On call", substring = true).assertExists()
        compose.onNodeWithText("Swap").assertDoesNotExist()
    }

    @Test
    fun noOtherCallCardOnceTheCallEnded() {
        show(Samples.failed, other = Samples.waiting)
        compose.onNodeWithTag("waiting-call").assertDoesNotExist()
        compose.onNodeWithTag("other-call").assertDoesNotExist()
    }
}
