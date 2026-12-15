package app.asterphone.call

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.asterphone.R
import app.asterphone.sip.CallInfo
import app.asterphone.sip.CallPhase
import app.asterphone.ui.Avatar
import app.asterphone.ui.CallBannerGreen
import app.asterphone.ui.CallGreen
import app.asterphone.ui.CallRed
import app.asterphone.ui.DialPad
import app.asterphone.ui.RoundAction
import app.asterphone.ui.RoundToggle
import app.asterphone.ui.formatDuration
import app.asterphone.ui.rememberElapsedSeconds

@Composable
fun CallScreen(
    call: CallInfo?,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onHangUp: () -> Unit,
    onMute: (Boolean) -> Unit,
    onSpeaker: (Boolean) -> Unit,
    onHold: (Boolean) -> Unit,
    onDtmf: (Char) -> Unit,
    onClose: () -> Unit,
    onCallAgain: () -> Unit,
    other: CallInfo? = null,
    onHangUpAndAnswer: () -> Unit = {},
    onSwap: () -> Unit = {},
) {
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var tones by rememberSaveable { mutableStateOf("") }
    val active = call != null && (call.phase == CallPhase.Dialing || call.phase == CallPhase.Connected || call.phase == CallPhase.OnHold)
    val keypadShown = showKeypad && active
    val seconds = rememberElapsedSeconds(call?.connectedAt)
    val shownOther = other?.takeIf { call != null && call.phase != CallPhase.Ended }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                shownOther == null -> Spacer(Modifier.height(if (keypadShown) 8.dp else 40.dp))
                shownOther.phase == CallPhase.Ringing -> WaitingCallCard(
                    shownOther,
                    // Only a call that has been answered can be ended or held to take the new one.
                    current = call?.takeIf { it.phase != CallPhase.Ringing },
                    onDecline = onDecline,
                    onHangUpAndAnswer = onHangUpAndAnswer,
                    onAnswer = onAnswer,
                )
                else -> OtherCallCard(shownOther, onSwap)
            }
            if (shownOther != null) Spacer(Modifier.height(if (keypadShown) 8.dp else 24.dp))
            if (!keypadShown) {
                Avatar(call?.name.orEmpty(), if (shownOther == null) 112.dp else 72.dp)
                Spacer(Modifier.height(if (shownOther == null) 20.dp else 12.dp))
            }
            if (call != null) AccountChip(call)
            Text(
                call?.name.orEmpty(),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (call != null && call.number.isNotEmpty() && call.number != call.name) {
                Text(call.number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            call?.forwardedFrom?.let {
                Text(
                    "Forwarded from $it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("forwarded-from"),
                )
            }
            Spacer(Modifier.height(12.dp))
            val failed = call?.endReason != null
            val status = statusText(call, seconds)
            if (status != null) {
                Text(
                    status,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            call?.endReason?.let { reason ->
                val (text, code) = splitEndReason(reason)
                if (text != status) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                code?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (call?.phase == CallPhase.OnHold) {
                Spacer(Modifier.height(8.dp))
                HoldChip()
            }
            if (keypadShown) {
                Text(
                    tones.takeLast(20),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 8.dp).height(36.dp),
                )
            }
            Spacer(Modifier.weight(1f))

            when {
                call == null -> Unit
                call.phase == CallPhase.Ended -> if (failed) FailedActions(canCallAgain = !call.incoming, onClose = onClose, onCallAgain = onCallAgain)
                call.phase == CallPhase.Ringing -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundAction("Decline", R.drawable.ic_call_end, CallRed, onDecline)
                    RoundAction("Answer", R.drawable.ic_call, CallGreen, onAnswer)
                }
                else -> {
                    if (keypadShown) {
                        // Smaller keys leave room for the other call's card.
                        DialPad(onKey = {
                            tones += it
                            onDtmf(it)
                        }, keySize = if (shownOther == null) 64.dp else 56.dp)
                        Spacer(Modifier.height(24.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundToggle("Mute", R.drawable.ic_mic_off, call.muted) { onMute(!call.muted) }
                        RoundToggle("Speaker", R.drawable.ic_volume_up, call.speaker) { onSpeaker(!call.speaker) }
                        RoundToggle("Keypad", R.drawable.ic_dialpad, showKeypad) { showKeypad = !showKeypad }
                        RoundToggle("Hold", R.drawable.ic_pause, call.phase == CallPhase.OnHold) { onHold(call.phase != CallPhase.OnHold) }
                    }
                    Spacer(Modifier.height(32.dp))
                    RoundAction("Hang up", R.drawable.ic_call_end, CallRed, onHangUp)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * A second call ringing during this one: decline it, end this call and answer, or put this call on hold and answer.
 * [current] is the call on screen, when there is one to end or hold.
 */
@Composable
private fun WaitingCallCard(
    waiting: CallInfo,
    current: CallInfo?,
    onDecline: () -> Unit,
    onHangUpAndAnswer: () -> Unit,
    onAnswer: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("waiting-call"),
    ) {
        Column(Modifier.padding(16.dp)) {
            val kind = waiting.forwardedFrom?.let { "Forwarded from $it" } ?: "Incoming call"
            CallerRow(waiting, listOf(kind, waiting.accountLabel).filter { it.isNotEmpty() }.joinToString(" · "))
            Spacer(Modifier.height(12.dp))
            val holds = current != null && current.phase != CallPhase.OnHold
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardButton("Decline", CallRed, onDecline, Modifier.weight(1f))
                CardButton(if (holds) "Hold & answer" else "Answer", CallBannerGreen, onAnswer, Modifier.weight(1f))
            }
            if (current != null) {
                OutlinedButton(
                    onClick = onHangUpAndAnswer,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = CARD_BUTTON_PADDING,
                ) {
                    Text("End call & answer", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The other call, on hold while this one goes on. Tapping it, or Swap, switches between the two. */
@Composable
private fun OtherCallCard(other: CallInfo, onSwap: () -> Unit) {
    val seconds = rememberElapsedSeconds(other.connectedAt)
    val canSwap = other.phase == CallPhase.OnHold
    val status = when (other.phase) {
        CallPhase.OnHold -> "On hold"
        CallPhase.Dialing -> "Calling…"
        else -> "On call"
    }
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("other-call")
            .clickable(enabled = canSwap, role = Role.Button, onClickLabel = "Swap calls", onClick = onSwap),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                CallerRow(other, listOfNotNull(status, seconds?.let(::formatDuration)).joinToString(" · "))
            }
            if (canSwap) {
                FilledTonalButton(onClick = onSwap, contentPadding = CARD_BUTTON_PADDING) { Text("Swap") }
            }
        }
    }
}

@Composable
private fun CallerRow(call: CallInfo, status: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The card is tinted, so the avatar takes the plain surface colour to stand out from it.
        Avatar(call.name, 40.dp, containerColor = MaterialTheme.colorScheme.surface, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(call.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CardButton(label: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = CARD_BUTTON_PADDING,
    ) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val CARD_BUTTON_PADDING = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/** Which account the call uses: "Office · 501", or just the label when there is no extension to add. */
@Composable
private fun AccountChip(call: CallInfo) {
    val text = listOf(call.accountLabel, call.accountExtension).filter { it.isNotEmpty() }.distinct().joinToString(" · ")
    if (text.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.testTag("account-chip"),
    ) {
        Box(Modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HoldChip() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("On hold", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** What follows a failed call: Close, and Call again for an outgoing call. */
@Composable
private fun FailedActions(canCallAgain: Boolean, onClose: () -> Unit, onCallAgain: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (canCallAgain) Arrangement.SpaceEvenly else Arrangement.Center,
        verticalAlignment = Alignment.Top,
    ) {
        // Level with the 72 dp call button, not with its label.
        Box(Modifier.height(72.dp), contentAlignment = Alignment.Center) {
            FilledTonalButton(onClick = onClose) { Text("Close") }
        }
        if (canCallAgain) RoundAction("Call again", R.drawable.ic_call, CallGreen, onCallAgain)
    }
}

/** The plain reason and, when the server gave one, its status code only: "Busy · SIP 486 Busy Here" gives "Busy" and "SIP 486". */
internal fun splitEndReason(reason: String): Pair<String, String?> {
    val text = reason.substringBefore(" · ")
    val code = Regex("""SIP \d+""").find(reason.substringAfter(" · ", ""))?.value
    return text to code
}

private fun statusText(call: CallInfo?, seconds: Int?): String? = when (call?.phase) {
    null, CallPhase.Ended -> if (call?.endReason != null) "Call failed" else "Call ended"
    CallPhase.Ringing -> "Incoming call"
    CallPhase.Dialing -> "Calling…"
    // The hold chip says "On hold"; the timer keeps running underneath.
    CallPhase.Connected -> seconds?.let(::formatDuration) ?: "Connected"
    CallPhase.OnHold -> seconds?.let(::formatDuration)
}
