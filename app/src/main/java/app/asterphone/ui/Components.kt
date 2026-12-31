package app.asterphone.ui

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asterphone.sip.AccountState
import app.asterphone.sip.RegistrationStatus
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun StatusDot(status: RegistrationStatus, modifier: Modifier = Modifier) {
    Dot(status.dotColor(), modifier)
}

@Composable
fun RegistrationStatus.dotColor(): Color = when (this) {
    RegistrationStatus.Registered -> CallGreen
    RegistrationStatus.Connecting -> OrangeColors.last()
    RegistrationStatus.Failed -> MaterialTheme.colorScheme.error
    RegistrationStatus.Off -> MaterialTheme.colorScheme.outline
}

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

/** Centres a row's avatar, tile or icon in a column of one width, so the text of every row starts at the same place. */
@Composable
fun Leading(content: @Composable () -> Unit) {
    Box(Modifier.size(LEADING), contentAlignment = Alignment.Center) { content() }
}

/** One of a few colours for [key], always the same one for the same key. */
fun colorsFor(key: String): List<Color> {
    val hash = key.trim().lowercase().hashCode()
    return PeopleColors[((hash xor (hash ushr 9)).toUInt() % PeopleColors.size.toUInt()).toInt()]
}

/** Up to two initials of a name, or null for a number. */
fun initialsOf(name: String): String? = name.split(' ', '-', '_', '.')
    .mapNotNull { word -> word.firstOrNull()?.takeIf(Char::isLetter)?.uppercaseChar() }
    .let { if (it.size > 1) "${it.first()}${it.last()}" else it.firstOrNull()?.toString() }

@Composable
private fun Monogram(name: String, size: Dp) {
    val initials = initialsOf(name)
    if (initials != null) {
        // The letters are a picture of the name beside them, so they keep their size when the font grows.
        val fontSize = with(LocalDensity.current) { (size * if (initials.length > 1) 0.36f else 0.42f).toSp() }
        Text(
            initials,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize, lineHeight = fontSize, letterSpacing = 0.sp),
            color = Color.White,
            modifier = Modifier.clearAndSetSemantics {},
        )
    } else {
        Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.54f))
    }
}

/** A person as a round picture with initials, coloured by the name; a bare number gets a grey one. */
@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier) =
    Picture(size, if (initialsOf(name) == null) NobodyColors else colorsFor(name), modifier) { Monogram(name, size) }

/** An account as a round picture with its initials; the registration status sits at its edge, ringed by [ring]. */
@Composable
fun AccountBadge(state: AccountState, size: Dp = LEADING, ring: Color = extras.card) = Box {
    Picture(size, if (state.account.enabled) colorsFor(state.account.label) else NobodyColors) { Monogram(state.account.label, size) }
    CornerDot(ring) { StatusDot(state.status, Modifier.size(10.dp)) }
}

/** A round picture that runs from the first of [colors] at the top to the last at the bottom. */
@Composable
fun Picture(size: Dp, colors: List<Color>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(colors)), contentAlignment = Alignment.Center) { content() }
}

/** A dot over the lower edge of a round picture, set apart from it by a ring in the colour behind both. */
@Composable
fun BoxScope.CornerDot(ring: Color, dot: @Composable () -> Unit) {
    Box(
        Modifier.align(Alignment.BottomEnd).offset(1.dp, 1.dp).size(15.dp).clip(CircleShape).background(ring),
        contentAlignment = Alignment.Center,
    ) { dot() }
}

/** A white icon on a small coloured tile in front of a row. */
@Composable
fun IconTile(icon: Painter, colors: List<Color>) = Leading {
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(colors)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** A plain icon in front of a row. */
@Composable
fun RowIcon(icon: Painter, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Leading {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
}

/** The spring of everything that answers a touch, and the slower one of things that move across the screen. */
fun <T> quickSpring() = spring<T>(dampingRatio = 0.72f, stiffness = 900f)
fun <T> calmSpring() = spring<T>(dampingRatio = 0.86f, stiffness = 420f)

/** Shrinks a control a little while it is held down. */
@Composable
fun Modifier.pressScale(source: InteractionSource, to: Float = 0.95f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) to else 1f, quickSpring(), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun RegistrationStatus.label(): String = when (this) {
    RegistrationStatus.Registered -> "Registered"
    RegistrationStatus.Connecting -> "Connecting…"
    RegistrationStatus.Failed -> "Not registered"
    RegistrationStatus.Off -> "Off"
}

/** The registration status, with the reason for a failure on its own line. */
@Composable
fun AccountStatus(state: AccountState, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodySmall) {
    val color = if (state.status == RegistrationStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        Text(state.status.label(), style = style, color = color)
        if (state.detail.isNotEmpty()) Text(state.detail, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Large heading at the top of a tab; the screen supplies the side padding. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        color = extras.accent,
        modifier = modifier
            .padding(horizontal = 20.dp)
            .heightIn(min = 64.dp)
            .wrapContentHeight()
            .semantics { heading() },
    )
}

/** Small heading over a list on the plain page. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = ScreenPadding, end = ScreenPadding, top = 14.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** The heading inside a card, as its first row. */
@Composable
fun CardTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** One row of a card made of [count] rows: the first and the last one carry its round corners. */
@Composable
fun GroupRow(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val top = if (index == 0) CARD_CORNER else 0.dp
    val bottom = if (index == count - 1) CARD_CORNER else 0.dp
    Column(
        modifier
            .padding(start = CARD_MARGIN, end = CARD_MARGIN, bottom = if (index == count - 1) 12.dp else 0.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(extras.card),
    ) { content() }
}

private val CARD_CORNER = 20.dp
private val CARD_MARGIN = 14.dp

/** The hairline between the parts of a sheet. */
@Composable
fun RowDivider(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

/** Width of the avatar, tile or icon in front of a row, and where the row's text starts. */
val LEADING = 48.dp
val TEXT_INSET = 80.dp

/** A list row that adds something, with a plus where other rows have their picture. */
@Composable
fun AddRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(rememberVectorPainter(Icons.Filled.Add), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** A call timer such as "2:05" or "1:02:05". */
fun formatDuration(seconds: Int): String =
    if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%d:%02d".format(seconds / 60, seconds % 60)

/** A call length in words, such as "2 min, 5 sec" or "1 hr, 2 min", so it isn't mistaken for a time of day. */
fun formatDurationWords(seconds: Int, locale: Locale = Locale.getDefault()): String {
    val hours = seconds / 3600
    val minutes = seconds / 60 % 60
    val secs = seconds % 60
    // Seconds are left out once a call lasts an hour.
    val parts = when {
        hours > 0 -> listOf(Measure(hours, MeasureUnit.HOUR), Measure(minutes, MeasureUnit.MINUTE))
        minutes > 0 -> listOf(Measure(minutes, MeasureUnit.MINUTE), Measure(secs, MeasureUnit.SECOND))
        else -> listOf(Measure(secs, MeasureUnit.SECOND))
    }.filter { it.number.toInt() > 0 }
    // Non-breaking spaces keep the whole length on one line when a row wraps.
    return MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT).formatMeasures(*parts.toTypedArray()).replace(' ', '\u00A0')
}

/** Whole seconds since [since] (an elapsed-realtime stamp), counted up live; null when there is no start yet. */
@Composable
fun rememberElapsedSeconds(since: Long?): Int? {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(since) {
        while (since != null) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    return since?.let { ((now - it) / 1000).toInt().coerceAtLeast(0) }
}

/** Key feedback through the view, which follows the system's touch-feedback setting. */
class Haptics(private val view: View) {
    fun tap() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/**
 * What a list or screen shows when it has nothing yet: an icon, a title, a line of text and optional buttons,
 * the second one quieter than the first.
 */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionEnabled: Boolean = true,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            Spacer(Modifier.height(24.dp))
            PrimaryButton(actionLabel, onAction, enabled = actionEnabled)
        }
        if (secondaryLabel != null) {
            Spacer(Modifier.height(if (actionLabel != null) 4.dp else 16.dp))
            QuietButton(secondaryLabel, onSecondary)
        }
    }
}

/** The one main action of a screen or row. */
@Composable
fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shape = CircleShape) { Text(label) }
}

/** A filled but quieter action. */
@Composable
fun SecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.primary,
        ),
    ) { Text(label) }
}

/** An action that is only its label. */
@Composable
fun QuietButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier, shape = CircleShape) { Text(label) }
}

/** Asks before something that can't be undone. */
@Composable
fun ConfirmDialog(title: String, text: String, action: String, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    onConfirm()
                },
                shape = CircleShape,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(action) }
        },
        dismissButton = { QuietButton("Cancel", onClose) },
    )
}

/** A round button of a call: call, answer, decline, hang up. With [caption] its label stands under it. */
@Composable
fun RoundAction(
    label: String,
    icon: Painter,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    enabled: Boolean = true,
    caption: Boolean = false,
    iconModifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (enabled) color else extras.key, tween(180), label = "enabled")
    Column(
        modifier
            .pressScale(source)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(fill).indication(source, ripple()), contentAlignment = Alignment.Center) {
            val tint = if (enabled) Color.White else MaterialTheme.colorScheme.outline
            Icon(icon, contentDescription = null, tint = tint, modifier = iconModifier.size(size * 0.45f))
        }
        if (caption) Caption(label)
    }
}

/** An on/off control of a call, such as mute or speaker: a pale circle that turns white when it is on. */
@Composable
fun CallToggle(
    label: String,
    @DrawableRes icon: Int,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = label,
    size: Dp = 64.dp,
) {
    val source = remember { MutableInteractionSource() }
    val color by animateColorAsState(if (checked) Color.White else extras.key, tween(150), label = "toggle")
    val content by animateColorAsState(if (checked) MaterialTheme.colorScheme.surface else Color.White, tween(150), label = "toggle")
    Column(
        modifier
            .pressScale(source)
            .toggleable(checked, source, indication = null, role = Role.Switch, onValueChange = { onToggle() })
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(color).indication(source, ripple()), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(28.dp))
        }
        if (caption != null) Caption(caption)
    }
}

/** What a round button does, under it. The button's description says it already, so it isn't read twice. */
@Composable
private fun Caption(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.padding(top = 9.dp).clearAndSetSemantics {},
)

/** A bar that floats over the page: round ends, a soft shadow and a hairline. */
@Composable
fun Modifier.floatingBar(): Modifier {
    val shape = RoundedCornerShape(BAR_HEIGHT / 2)
    return dropShadow(shape, Shadow(radius = 14.dp, color = extras.shadow, offset = DpOffset(0.dp, 2.dp)))
        .clip(shape)
        .background(extras.floating)
        .border(Dp.Hairline, Color.Black.copy(alpha = 0.07f), shape)
}

val BAR_HEIGHT = 64.dp

/**
 * The bar at the top of a page that belongs to one account or server: its [picture], [title] with [detail] beside it, and how it
 * stands under that. Tapping it opens the list of others; [trailing] is a control of its own before the arrow.
 */
@Composable
fun SwitcherBar(
    title: String,
    detail: String,
    status: String,
    statusColor: Color,
    chevronLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    picture: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(start = ScreenPadding, end = ScreenPadding, top = 6.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().floatingBar().then(modifier)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = BAR_HEIGHT)
                .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            picture()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    val style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 24.sp)
                    Text(title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (detail.isNotEmpty() && detail != title) {
                        Text("\u00A0·\u00A0", style = style, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
                        Text(detail, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
                    }
                }
                Text(status, style = MaterialTheme.typography.bodyMedium, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(4.dp))
            trailing()
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = chevronLabel, tint = extras.accent, modifier = Modifier.size(26.dp))
        }
    }
}

/** A short row of choices on a floating bar; the chosen one is tinted. */
@Composable
fun PillTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.floatingBar().padding(4.dp).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val chosen = index == selected
            val back by animateColorAsState(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (chosen) 1f else 0f), tween(150), label = "pill")
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(back)
                    // The tint answers the touch, so there is no ripple over it.
                    .selectable(chosen, interactionSource = null, indication = null, role = Role.Tab, onClick = { onSelect(index) })
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Two or more choices in one track; the chosen one is marked by a tile that slides between them. */
@Composable
fun SegmentedTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val track = extras.key
    val tile = if (extras.dark) Color(0xFF3B4C5E) else Color.White
    val position by animateFloatAsState(selected.toFloat(), calmSpring(), label = "segment")
    Row(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(track)
            .drawBehind {
                val gap = 4.dp.toPx()
                val width = (size.width - gap * 2) / labels.size
                val at = if (layoutDirection == LayoutDirection.Ltr) position else labels.size - 1 - position
                drawRoundRect(tile, Offset(gap + at * width, gap), Size(width, size.height - gap * 2), CornerRadius(9.dp.toPx()))
            }
            .padding(4.dp)
            .selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val color by animateColorAsState(
                if (index == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                tween(150),
                label = "segment",
            )
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    // The sliding mark answers the touch, so there is no ripple over it.
                    .selectable(index == selected, interactionSource = null, indication = null, role = Role.Tab, onClick = { onSelect(index) })
                    .heightIn(min = 40.dp)
                    .align(Alignment.CenterVertically)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1) }
        }
    }
}

/** A page opened from a tab: its title and a way back above [content]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubPage(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = extras.groupedPage,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = extras.groupedPage, scrolledContainerColor = extras.groupedPage),
                title = { Text(title) },
                navigationIcon = { BackButton(onBack) },
                actions = actions,
            )
        },
    ) { padding ->
        // The page runs down behind the gesture bar; its lists leave that room at their end.
        CompositionLocalProvider(LocalDockSpace provides padding.calculateBottomPadding()) {
            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).consumeWindowInsets(padding)) { content() }
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
}

private val KEYS = listOf("123", "456", "789", "*0#")

/** Space between the columns and the rows of a [DialPad]. */
val KeyColumnGap = 32.dp
val KeyRowGap = 9.dp

/** Phone keypad of round keys, used by the dialer and for in-call tones. With [allowPlus], holding 0 types "+". */
@Composable
fun DialPad(onKey: (Char) -> Unit, modifier: Modifier = Modifier, allowPlus: Boolean = false, keySize: Dp = 76.dp) {
    val haptics = rememberHaptics()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(KeyRowGap)) {
        KEYS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(KeyColumnGap)) {
                row.forEach { key ->
                    val plus = allowPlus && key == '0'
                    DialKey(
                        key = key,
                        size = keySize,
                        label = if (plus) "+" else "",
                        onClick = {
                            haptics.tap()
                            onKey(key)
                        },
                        // combinedClickable gives the long-press feedback itself.
                        onLongClick = if (plus) ({ onKey('+') }) else null,
                        longClickLabel = if (plus) "Type plus" else null,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialKey(key: Char, size: Dp, label: String, onClick: () -> Unit, onLongClick: (() -> Unit)?, longClickLabel: String?) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // A press shows at once and fades out, so quick typing stays visible.
    val fill by animateColorAsState(if (pressed) extras.keyPressed else extras.key, if (pressed) snap() else tween(220), label = "key")
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .combinedClickable(source, indication = null, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = longClickLabel)
            .testTag("key-$key"),
        contentAlignment = Alignment.Center,
    ) {
        // Keys keep their size when the font grows, so what is on them does too.
        val digit = with(LocalDensity.current) { (size * 0.44f).toSp() }
        Text(
            key.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = digit, lineHeight = digit * 1.2f),
            color = MaterialTheme.colorScheme.onSurface,
            // The font draws the star high, like a footnote mark; on a key it belongs in the middle.
            modifier = if (key == '*') Modifier.graphicsLayer { translationY = 5.dp.toPx() } else Modifier,
        )
        // The label sits under the digit so the digit stays in the middle, as on keys without one.
        if (label.isNotEmpty()) {
            val small = with(LocalDensity.current) { (size * 0.18f).toSp() }
            Text(
                label,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = small, lineHeight = small),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.08f),
            )
        }
    }
}
