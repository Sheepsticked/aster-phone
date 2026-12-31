package app.asterphone.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asterphone.R
import app.asterphone.sip.CallInfo
import app.asterphone.sip.CallPhase
import app.asterphone.ui.AsterPhoneTheme
import app.asterphone.ui.Avatar
import app.asterphone.ui.CallGreen
import app.asterphone.ui.CallGreenDeep
import app.asterphone.ui.CallRed
import app.asterphone.ui.CallTheme
import app.asterphone.ui.CallToggle
import app.asterphone.ui.DialPad
import app.asterphone.ui.KeyRowGap
import app.asterphone.ui.LEADING
import app.asterphone.ui.RoundAction
import app.asterphone.ui.ScreenPadding
import app.asterphone.ui.calmSpring
import app.asterphone.ui.extras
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
    insets: WindowInsets = WindowInsets.systemBars,
) = AsterPhoneTheme { CallTheme {
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var tones by rememberSaveable { mutableStateOf("") }
    val active = call != null && (call.phase == CallPhase.Dialing || call.phase == CallPhase.Connected || call.phase == CallPhase.OnHold)
    val keypadShown = showKeypad && active
    val seconds = rememberElapsedSeconds(call?.connectedAt)
    val failed = call?.endReason != null
    val shownOther = other?.takeIf { call != null && call.phase != CallPhase.Ended }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(extras.callPage))) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(insets), contentAlignment = Alignment.TopCenter) {
            // Smaller keys leave room for the other call's card and fit small screens.
            val keySize = ((maxHeight - (if (shownOther != null) 380.dp else 300.dp)) / 4 - KeyRowGap).coerceIn(44.dp, 76.dp)
            val pictured = if (maxHeight < 620.dp) 88.dp else 136.dp
            Column(Modifier.widthIn(max = 480.dp).fillMaxSize().padding(horizontal = ScreenPadding, vertical = 12.dp)) {
                // The controls below get their space first; what doesn't fit above them scrolls.
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        shownOther == null -> Unit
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
                    if (shownOther != null) Spacer(Modifier.height(if (keypadShown) 8.dp else 20.dp))
                    // On a tall screen the caller stands a little lower, nearer to the buttons.
                    if (shownOther == null && !keypadShown) Spacer(Modifier.height((this@BoxWithConstraints.maxHeight - 620.dp).coerceAtLeast(0.dp) * 0.25f))
                    if (call != null) {
                        // The picture makes way for the keypad.
                        AnimatedVisibility(
                            visible = !keypadShown,
                            enter = fadeIn(tween(200)) + expandVertically(calmSpring()),
                            exit = fadeOut(tween(100)) + shrinkVertically(calmSpring()),
                        ) {
                            CallerPicture(call.name, if (shownOther != null) 64.dp else pictured)
                        }
                    }
                    Text(
                        call?.name.orEmpty(),
                        style = if (keypadShown || shownOther != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!keypadShown && call != null && call.number.isNotEmpty() && call.number != call.name) {
                        Text(call.number, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    call?.forwardedFrom?.takeUnless { keypadShown }?.let {
                        Text(
                            "Forwarded from $it",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("forwarded-from"),
                        )
                    }
                    Spacer(Modifier.height(if (keypadShown) 2.dp else 10.dp))
                    val status = statusText(call, seconds)
                    if (status != null) {
                        Text(
                            status,
                            // Digits of one width keep the running timer still.
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
                            color = if (failed) MaterialTheme.colorScheme.error else if (seconds != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    call?.endReason?.let { reason ->
                        val (text, code) = splitEndReason(reason)
                        if (text != status) Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        code?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (call != null && !keypadShown) AccountLine(call)
                    if (call?.phase == CallPhase.OnHold) {
                        Spacer(Modifier.height(8.dp))
                        HoldLine()
                    }
                    Spacer(Modifier.height(8.dp))
                }

                when {
                    call == null -> Unit
                    call.phase == CallPhase.Ended -> if (failed) FailedActions(canCallAgain = !call.incoming, onClose = onClose, onCallAgain = onCallAgain)
                    call.phase == CallPhase.Ringing -> ActionRow {
                        RoundAction("Decline", painterResource(R.drawable.ic_call_end), CallRed, onDecline, caption = true)
                        RoundAction("Answer", painterResource(R.drawable.ic_call), CallGreen, onAnswer, caption = true, iconModifier = Modifier.ringing())
                    }
                    else -> Column(
                        Modifier.fillMaxWidth().padding(bottom = if (keypadShown) 4.dp else 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AnimatedVisibility(
                            visible = keypadShown,
                            enter = expandVertically(calmSpring(), expandFrom = Alignment.Top) + fadeIn(tween(200)),
                            exit = shrinkVertically(calmSpring(), shrinkTowards = Alignment.Top) + fadeOut(tween(100)),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    tones.takeLast(20),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 32.dp),
                                )
                                DialPad(onKey = {
                                    tones += it
                                    onDtmf(it)
                                }, keySize = keySize)
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                        val held = call.phase == CallPhase.OnHold
                        // Without captions while the keypad needs the height.
                        val size = if (keypadShown) 52.dp else 64.dp
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            val each = Modifier.weight(1f)
                            CallToggle("Speaker", R.drawable.ic_volume_up, call.speaker, { onSpeaker(!call.speaker) }, each, "Speaker".takeUnless { keypadShown }, size)
                            CallToggle("Mute", R.drawable.ic_mic_off, call.muted, { onMute(!call.muted) }, each, (if (call.muted) "Muted" else "Mute").takeUnless { keypadShown }, size)
                            CallToggle("Keypad", R.drawable.ic_dialpad, showKeypad, { showKeypad = !showKeypad }, each, "Keypad".takeUnless { keypadShown }, size)
                            CallToggle("Hold", R.drawable.ic_pause, held, { onHold(!held) }, each, "Hold".takeUnless { keypadShown }, size)
                        }
                        Spacer(Modifier.height(if (keypadShown) 12.dp else 36.dp))
                        RoundAction("Hang up", painterResource(R.drawable.ic_call_end), CallRed, onHangUp, size = if (keypadShown) 64.dp else 76.dp)
                    }
                }
            }
        }
    }
} }

/** Rocks an icon like a ringing phone: a short shake, then a rest. */
@Composable
private fun Modifier.ringing(): Modifier {
    val angle by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1800
                0f at 0
                -14f at 80
                14f at 200
                -12f at 320
                12f at 440
                -6f at 560
                0f at 680
            },
        ),
        label = "ring",
    )
    return graphicsLayer { rotationZ = angle }
}

/** The person on the call, with a pale ring around the picture. */
@Composable
private fun CallerPicture(name: String, size: Dp) {
    val ring = size * 0.1f
    Box(Modifier.padding(top = 12.dp, bottom = 20.dp).clip(CircleShape).background(extras.key).padding(ring)) { Avatar(name, size) }
}

/** Two round buttons far enough apart that neither is hit for the other. */
@Composable
private fun ActionRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(bottom = 32.dp), horizontalArrangement = Arrangement.SpaceEvenly, content = content)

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
        color = extras.callCard,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("waiting-call"),
    ) {
        Column(Modifier.padding(16.dp)) {
            val kind = waiting.forwardedFrom?.let { "Forwarded from $it" } ?: "Incoming call"
            CallerRow(waiting, listOf(kind, waiting.accountLabel).filter { it.isNotEmpty() }.joinToString(" · "))
            Spacer(Modifier.height(12.dp))
            val holds = current != null && current.phase != CallPhase.OnHold
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardButton("Decline", CARD_RED, onDecline, Modifier.weight(1f))
                CardButton(if (holds) "Hold & answer" else "Answer", CallGreenDeep, onAnswer, Modifier.weight(1f))
            }
            if (current != null) {
                OutlinedButton(
                    onClick = onHangUpAndAnswer,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 48.dp),
                    shape = CARD_BUTTON_SHAPE,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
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
        color = extras.callCard,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .testTag("other-call")
            .clickable(enabled = canSwap, role = Role.Button, onClickLabel = "Swap calls", onClick = onSwap),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                CallerRow(other, listOfNotNull(status, seconds?.let(::formatDuration)).joinToString(" · "))
            }
            if (canSwap) {
                FilledTonalButton(onClick = onSwap, shape = CARD_BUTTON_SHAPE, colors = callButtonColors(), contentPadding = CARD_BUTTON_PADDING) { Text("Swap") }
            }
        }
    }
}

@Composable
private fun CallerRow(call: CallInfo, status: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(call.name, LEADING)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(call.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CardButton(label: String, color: Color, onClick: () -> Unit, modifier: Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CARD_BUTTON_SHAPE,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = CARD_BUTTON_PADDING,
    ) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val CARD_BUTTON_PADDING = PaddingValues(horizontal = 12.dp, vertical = 12.dp)

private val CARD_BUTTON_SHAPE = CircleShape

/** The call red where small white text stands on it. */
private val CARD_RED = Color(0xFFD3342E)

@Composable
private fun callButtonColors() = ButtonDefaults.filledTonalButtonColors(
    containerColor = extras.key,
    contentColor = MaterialTheme.colorScheme.onSurface,
)

/** Which account the call uses: "Office · 501", or just the label when there is no extension to add. */
@Composable
private fun AccountLine(call: CallInfo) {
    val text = listOf(call.accountLabel, call.accountExtension).filter { it.isNotEmpty() }.distinct().joinToString(" · ")
    if (text.isEmpty()) return
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 6.dp).testTag("account-line"),
    )
}

@Composable
private fun HoldLine() {
    val amber = extras.wait
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_pause), contentDescription = null, tint = amber, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text("On hold", style = MaterialTheme.typography.labelLarge, color = amber)
    }
}

/** What follows a failed call: Close, and Call again for an outgoing call. */
@Composable
private fun FailedActions(canCallAgain: Boolean, onClose: () -> Unit, onCallAgain: () -> Unit) {
    ActionRow {
        RoundAction("Close", rememberVectorPainter(Icons.Filled.Close), extras.key, onClose, caption = true)
        if (canCallAgain) RoundAction("Call again", painterResource(R.drawable.ic_call), CallGreen, onCallAgain, caption = true)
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
    // The line below says "On hold"; the timer keeps running underneath.
    CallPhase.Connected -> seconds?.let(::formatDuration) ?: "Connected"
    CallPhase.OnHold -> seconds?.let(::formatDuration)
}
