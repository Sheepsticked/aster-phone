package app.asterphone.call

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.PowerManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asterphone.sip.CallInfo
import app.asterphone.sip.CallPhase
import app.asterphone.sip.CallService
import app.asterphone.sip.SipEngine
import app.asterphone.ui.AsterPhoneTheme
import kotlinx.coroutines.delay

/** Incoming and in-call screen. It can show over the lock screen. */
class CallActivity : ComponentActivity() {
    private var answerAfterPermission = false
    private var endCurrentOnAnswer = false
    private var proximityLock: PowerManager.WakeLock? = null

    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (answerAfterPermission) {
            answerAfterPermission = false
            answerNow()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The page is blue in both themes, so the bars over it have light icons.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        if (savedInstanceState == null) {
            handle(intent)
        } else {
            // Recreated, as after a rotation: the intent was dealt with before, but a permission answer may still come.
            answerAfterPermission = savedInstanceState.getBoolean(STATE_ANSWER)
            endCurrentOnAnswer = savedInstanceState.getBoolean(STATE_END_CURRENT)
        }
        setContent {
            AsterPhoneTheme {
                val call by SipEngine.call.collectAsStateWithLifecycle()
                val ended by SipEngine.ended.collectAsStateWithLifecycle()
                val other by SipEngine.otherCall.collectAsStateWithLifecycle()
                var last by remember { mutableStateOf<CallInfo?>(null) }
                LaunchedEffect(call) { call?.let { last = it } }
                // Keep showing the last call as ended for a moment after it goes away.
                val shown = call ?: ended ?: last?.copy(phase = CallPhase.Ended)
                val finished = call == null || call?.phase == CallPhase.Ended
                LaunchedEffect(finished) {
                    if (finished) {
                        // Leave a failure reason on screen long enough to read.
                        delay(if (shown?.endReason != null) FAILED_SCREEN_MILLIS else ENDED_SCREEN_MILLIS)
                        finish()
                    }
                }
                LaunchedEffect(shown?.phase, shown?.speaker) {
                    setProximity(shown != null && !shown.speaker && (shown.phase == CallPhase.Dialing || shown.phase == CallPhase.Connected))
                }
                CallScreen(
                    call = shown,
                    onAnswer = { answer() },
                    onDecline = SipEngine::decline,
                    onHangUp = SipEngine::hangUp,
                    onMute = SipEngine::setMuted,
                    onSpeaker = SipEngine::setSpeaker,
                    onHold = SipEngine::setHeld,
                    onDtmf = SipEngine::sendDtmf,
                    onClose = ::finish,
                    onCallAgain = { shown?.let(::callAgain) },
                    other = other,
                    onHangUpAndAnswer = { answer(endCurrent = true) },
                    onSwap = SipEngine::swap,
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_ANSWER, answerAfterPermission)
        outState.putBoolean(STATE_END_CURRENT, endCurrentOnAnswer)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onDestroy() {
        setProximity(false)
        super.onDestroy()
    }

    /** Calls the number of a failed call again through the same account. */
    private fun callAgain(call: CallInfo) {
        val accountId = call.accountId
        val error = if (accountId == null) "Choose an account" else SipEngine.dial(accountId, call.number + call.tones)
        if (error != null) Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
    }

    private fun handle(intent: Intent?) {
        if (intent?.action == ACTION_ANSWER) answer()
    }

    /** Answers the ringing call; with [endCurrent], ends the call in progress instead of putting it on hold. */
    private fun answer(endCurrent: Boolean = false) {
        endCurrentOnAnswer = endCurrent
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            answerNow()
        } else {
            answerAfterPermission = true
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun answerNow() {
        // This screen is visible, so the call service may now use the microphone in the background too.
        CallService.enableMicrophone(this)
        if (endCurrentOnAnswer) SipEngine.hangUpAndAnswer() else SipEngine.answer()
    }

    /** Turns the screen off when the phone is held to the ear. */
    private fun setProximity(on: Boolean) {
        if (on) {
            if (proximityLock != null) return
            val power = getSystemService(PowerManager::class.java)
            if (!power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
            proximityLock = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "asterphone:proximity")
                .apply { acquire(MAX_CALL_MILLIS) }
        } else {
            proximityLock?.let { if (it.isHeld) it.release() }
            proximityLock = null
        }
    }

    companion object {
        const val ACTION_SHOW = "app.asterphone.action.SHOW_CALL"
        const val ACTION_ANSWER = "app.asterphone.action.ANSWER"
        private const val STATE_ANSWER = "answer_after_permission"
        private const val STATE_END_CURRENT = "end_current_on_answer"
        private const val ENDED_SCREEN_MILLIS = 1200L
        private const val FAILED_SCREEN_MILLIS = 10_000L
        private const val MAX_CALL_MILLIS = 4 * 60 * 60 * 1000L
    }
}
