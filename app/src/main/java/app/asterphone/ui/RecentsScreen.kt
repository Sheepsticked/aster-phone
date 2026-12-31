package app.asterphone.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asterphone.R
import app.asterphone.sip.AccountState
import app.asterphone.sip.CallOutcome
import app.asterphone.sip.HistoryEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Call history. Tapping an entry shows its number in the dialer through [onOpenInDialer], with the entry's account
 * or null when that account is gone or off; holding it opens a menu, and the phone icon calls back at once through [onCallBack].
 */
@Composable
fun RecentsScreen(
    history: List<HistoryEntry>,
    accounts: List<AccountState>,
    onCallBack: (accountId: String, number: String) -> Unit,
    onOpenInDialer: (accountId: String?, number: String) -> Unit,
) {
    if (history.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle("Recents")
            EmptyState(
                icon = R.drawable.ic_history_outlined,
                title = "No calls yet",
                text = "Calls you make and receive show up here.",
                modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = LocalDockSpace.current),
            )
        }
        return
    }
    val context = LocalContext.current
    var missedOnly by rememberSaveable { mutableStateOf(false) }
    val enabled = accounts.filter { it.account.enabled }
    val enabledIds = enabled.map { it.account.id }
    val shown = if (missedOnly) history.filter { it.missed } else history
    val groups = shown.groupBy { dayLabel(context, it.startMillis) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp + LocalDockSpace.current),
    ) {
        item(key = "title") { ScreenTitle("Recents") }
        item(key = "filter") {
            PillTabs(
                listOf("All", "Missed"),
                if (missedOnly) 1 else 0,
                { missedOnly = it == 1 },
                Modifier.padding(start = ScreenPadding, bottom = 6.dp),
                counts = listOf(0, history.count { it.missed }),
            )
        }
        if (shown.isEmpty()) {
            item(key = "none") {
                EmptyState(R.drawable.ic_call_missed, "No missed calls", "Calls you didn't answer show up here.", Modifier.fillMaxWidth().animateItem())
            }
        }
        groups.forEach { (day, entries) ->
            item(key = "day-$day") { GroupTitle(day, Modifier.animateItem()) }
            // A row keeps its key when the filter changes, so it slides to its new place; a count tells equal ones apart.
            val seen = HashMap<String, Int>()
            val keys = entries.map { entry ->
                val key = "${entry.startMillis}-${entry.dialString}"
                "$key-${seen.merge(key, 1, Int::plus)}"
            }
            itemsIndexed(entries, key = { index, _ -> keys[index] }) { _, entry ->
                // Call back through the same account when it is still enabled.
                val sameAccount = entry.accountId?.takeIf { it in enabledIds }
                val accountId = sameAccount ?: enabledIds.firstOrNull()
                val callable = entry.number.isNotEmpty()
                // Rows slide over each other when the list changes, so each has the page's colour behind it.
                Box(Modifier.animateItem().background(MaterialTheme.colorScheme.background)) {
                    RecentRow(
                        context = context,
                        entry = entry,
                        onOpen = if (callable) ({ onOpenInDialer(sameAccount, entry.dialString) }) else null,
                        onCall = accountId?.takeIf { callable }?.let { { onCallBack(it, entry.dialString) } },
                        // Other accounts to call back through, for the menu.
                        others = if (callable) enabled.filter { it.account.id != accountId } else emptyList(),
                        onCallVia = { onCallBack(it, entry.dialString) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRow(
    context: Context,
    entry: HistoryEntry,
    onOpen: (() -> Unit)?,
    onCall: (() -> Unit)?,
    others: List<AccountState>,
    onCallVia: (accountId: String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        CallRow(
            entry,
            time = clockTime(context, entry.startMillis),
            onCall = onCall,
            modifier = if (onOpen == null) Modifier
            else Modifier.combinedClickable(
                onClickLabel = "Show in dialer",
                onLongClickLabel = "More options",
                onLongClick = { menuOpen = true },
                onClick = onOpen,
            ),
        )
        RowMenu(context, menuOpen, onClose = { menuOpen = false }, entry.number, others, onCallVia)
    }
}

/** A call: who with, which way it went, through which account and for how long, [time], and calling back. */
@Composable
private fun CallRow(entry: HistoryEntry, time: String, onCall: (() -> Unit)?, modifier: Modifier) {
    val details = listOfNotNull(
        entry.accountLabel.unbroken().ifEmpty { null },
        entry.outcome?.label(),
        entry.forwardedFrom?.let { "Forwarded from $it" },
        entry.durationSeconds.takeIf { it > 0 }?.let { formatDurationWords(it).unbroken() },
    )
    Row(
        modifier.fillMaxWidth().heightIn(min = 68.dp).padding(start = ScreenPadding, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(entry.name.takeIf { entry.number.isNotEmpty() }.orEmpty(), 52.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name.ifEmpty { "Unknown" },
                style = MaterialTheme.typography.titleMedium,
                color = if (entry.missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(top = 1.dp)) {
                DirectionIcon(entry)
                Spacer(Modifier.width(6.dp))
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            time,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = if (onCall == null) Modifier.padding(end = 10.dp) else Modifier,
        )
        if (onCall != null) {
            val source = remember { MutableInteractionSource() }
            IconButton(onClick = onCall, interactionSource = source, modifier = Modifier.pressScale(source, 0.88f)) {
                Icon(Icons.Outlined.Call, contentDescription = "Call back", tint = extras.accent, modifier = Modifier.size(24.dp))
            }
        }
    }
}

// The narrow space some locales put before AM and PM is too thin to see at this size.
private fun clockTime(context: Context, millis: Long): String =
    DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME).replace('\u202F', '\u00A0')

private fun CallOutcome.label(): String = when (this) {
    CallOutcome.Busy -> "Missed while busy"
    CallOutcome.Declined -> "Declined"
    CallOutcome.AnsweredElsewhere -> "Answered on another phone"
    CallOutcome.DeclinedElsewhere -> "Declined on another phone"
}

/** "Call via" each other account, and copying the number. */
@Composable
private fun RowMenu(context: Context, open: Boolean, onClose: () -> Unit, number: String, others: List<AccountState>, onCallVia: (String) -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onClose, offset = DpOffset(TEXT_INSET, 0.dp), shape = MaterialTheme.shapes.small) {
        others.forEach { state ->
            DropdownMenuItem(
                text = { Text("Call via ${state.account.label}") },
                leadingIcon = { StatusDot(state.status) },
                onClick = {
                    onClose()
                    onCallVia(state.account.id)
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Copy number") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null) },
            onClick = {
                onClose()
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Phone number", number))
            },
        )
    }
}

@Composable
private fun DirectionIcon(entry: HistoryEntry) {
    val (icon, label) = when {
        entry.missed -> R.drawable.ic_call_missed to "Missed call"
        entry.incoming -> R.drawable.ic_call_received to "Incoming call"
        else -> R.drawable.ic_call_made to "Outgoing call"
    }
    val tint = if (entry.missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Icon(painterResource(icon), contentDescription = label, tint = tint, modifier = Modifier.size(17.dp).offset(y = 1.dp))
}

/** "Today", "Yesterday", or a date such as "Mon, 12 Oct" for older calls. */
private fun dayLabel(context: Context, millis: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> {
            var flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL
            if (day.year == today.year) flags = flags or DateUtils.FORMAT_NO_YEAR
            DateUtils.formatDateTime(context, millis, flags)
        }
    }
}

/** The text with spaces that a line never breaks at. */
private fun String.unbroken() = replace(' ', '\u00A0')
