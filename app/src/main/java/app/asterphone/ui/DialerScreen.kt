package app.asterphone.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asterphone.R
import app.asterphone.data.ContactDirectory
import app.asterphone.data.SimLine
import app.asterphone.data.SipAccount
import app.asterphone.data.grouped
import app.asterphone.data.numberGaps
import app.asterphone.sip.AccountState
import app.asterphone.sip.CallInfo
import app.asterphone.sip.CallPhase
import app.asterphone.sip.RegistrationStatus
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

@Composable
fun DialerScreen(
    accounts: List<AccountState>,
    call: CallInfo?,
    selectedAccountId: String?,
    lastDialed: String?,
    onSelectAccount: (String) -> Unit,
    onDial: (accountId: String, number: String) -> Unit,
    onOpenCall: () -> Unit,
    onAddAccount: () -> Unit,
    onManageAccounts: () -> Unit,
    onEditAccount: (String) -> Unit,
    contacts: ContactDirectory = ContactDirectory(emptyList()),
    onAllowContacts: (() -> Unit)? = null,
    prefill: String? = null,
    onPrefillConsumed: () -> Unit = {},
    simLine: SimLine? = null,
    onOpenSimLine: (SimLine) -> Unit = {},
    copied: (() -> String?)? = rememberCopiedNumber(),
) {
    val usable = accounts.filter { it.account.enabled }
    val selected = dialerAccount(accounts, selectedAccountId)
    val number = rememberTextFieldState()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var listingContacts by rememberSaveable { mutableStateOf(false) }
    val matches = remember(number.text, contacts) { contacts.search(number.text.toString()) }
    val fill: (String) -> Unit = { number.setTextAndPlaceCursorAtEnd(SipAccount.cleanNumber(it)) }
    val pickContact = rememberContactPicker(fill)
    val context = LocalContext.current
    val saver = remember(context) { ContactSaver(context) }
    val country = rememberCountry()
    val haptics = rememberHaptics()
    // A number sent from elsewhere, such as a Recents entry, lands in the field once.
    LaunchedEffect(prefill) {
        if (prefill != null) {
            fill(prefill)
            onPrefillConsumed()
        }
    }

    if (selected == null) {
        NoAccounts(anyAccounts = accounts.isNotEmpty(), onAddAccount = onAddAccount)
        return
    }

    val empty = number.text.isBlank()
    val dock = LocalDockSpace.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // The keys take their full size when the space above them still holds a number and a contact; on very small
        // screens the dialer scrolls instead.
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val fixed = BAR_SPACE * fontScale + dock + KEYS_BOTTOM + (if (call != null) BANNER_SPACE else 0.dp)
        val numberSpace = (if (maxHeight < 700.dp) 64.dp else 96.dp) * fontScale
        val rowSpace = 72.dp * fontScale
        val aboveKeys = numberSpace + rowSpace
        val keySize = ((maxHeight - fixed - aboveKeys - KeyRowGap * 4) / 5).coerceIn(MIN_KEY, MAX_KEY)
        val space = (maxHeight - fixed - (keySize + KeyRowGap) * 4 - keySize).coerceAtLeast(aboveKeys)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            AccountSwitcher(selected, simLine, onOpenSimLine) { choosing = true }
            if (call != null) ActiveCallBanner(call, onOpenCall)
            // The number stands in the middle, with what can be done about it right below; neither moves while typing.
            val aboveNumber = minOf((space - numberSpace) / 2, space - numberSpace - rowSpace)
            Box(Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth().height(space)) {
                NumberField(number, country, Modifier.padding(top = aboveNumber).height(numberSpace))
                if (empty && onAllowContacts != null) {
                    Box(Modifier.padding(top = aboveNumber).height(numberSpace).align(Alignment.TopCenter), contentAlignment = Alignment.Center) {
                        QuietButton("Show contacts as you type", onAllowContacts)
                    }
                }
                Box(
                    Modifier.padding(top = aboveNumber + numberSpace, start = ScreenPadding, end = ScreenPadding).height(rowSpace).padding(bottom = 8.dp).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val typed = SipAccount.cleanNumber(number.text.toString())
                    when {
                        matches.isNotEmpty() -> ContactSuggestion(
                            match = matches.first(),
                            more = matches.size - 1,
                            onPick = { fill(matches.first().contact.number) },
                            onMore = { listingContacts = true },
                        )
                        empty -> StartActions(
                            redial = lastDialed?.takeIf { call == null }?.let { grouped(it, country) },
                            redialName = lastDialed?.let(contacts::nameFor),
                            onRedial = { lastDialed?.let(fill) },
                            onPaste = copied?.let { read -> { read()?.let(fill) } },
                        )
                        typed.count { it.isDigit() } >= MIN_TO_SAVE -> SaveActions(onCreate = { saver.create(typed) }, onUpdate = { saver.update(typed) })
                    }
                }
            }
            DialPad(onKey = number::type, allowPlus = true, keySize = keySize)
            Spacer(Modifier.height(KeyRowGap))
            // The bottom row, where the thumb reaches easily: contacts, call and delete, each under a column of keys.
            Row(horizontalArrangement = Arrangement.spacedBy(KeyColumnGap), verticalAlignment = Alignment.CenterVertically) {
                RowButton("Contacts", R.drawable.ic_contacts_outlined, onClick = pickContact, modifier = Modifier.size(keySize))
                // With an empty field, the first press brings back the last number dialled.
                RoundAction(
                    label = if (empty && lastDialed != null) "Call last number" else "Call",
                    icon = painterResource(R.drawable.ic_call),
                    color = CallGreen,
                    enabled = call == null && (!empty || lastDialed != null),
                    size = keySize,
                    onClick = {
                        haptics.tap()
                        if (empty) lastDialed?.let { number.setTextAndPlaceCursorAtEnd(it) }
                        else onDial(selected.account.id, SipAccount.cleanNumber(number.text.toString()))
                    },
                )
                // Tap deletes one character; holding clears the number. It only shows while there is something to delete.
                RowButton(
                    "Delete",
                    R.drawable.ic_backspace,
                    enabled = !empty,
                    onClick = {
                        haptics.tap()
                        number.deleteBack()
                    },
                    onLongClick = { number.clearText() },
                    onLongClickLabel = "Clear number",
                    modifier = Modifier.size(keySize),
                )
            }
            Spacer(Modifier.height(KEYS_BOTTOM + dock))
        }
    }

    if (listingContacts) {
        ContactMatchesSheet(matches = matches, onPick = { fill(it.number) }, onDismiss = { listingContacts = false })
    }

    if (choosing) {
        AccountSheet(
            usable = usable,
            selectedId = selected.account.id,
            offCount = accounts.size - usable.size,
            onSelect = onSelectAccount,
            onAdd = onAddAccount,
            onManage = onManageAccounts,
            onEdit = onEditAccount,
            onDismiss = { choosing = false },
        )
    }
}

/** The account the dialer calls through: the chosen one if it is on, else one that is registered, else the first one that is on. */
fun dialerAccount(accounts: List<AccountState>, selectedId: String?): AccountState? {
    val usable = accounts.filter { it.account.enabled }
    return usable.firstOrNull { it.account.id == selectedId }
        ?: usable.firstOrNull { it.status == RegistrationStatus.Registered }
        ?: usable.firstOrNull()
}

/** Types [key] at the cursor, replacing any selected text. */
private fun TextFieldState.type(key: Char) = edit {
    val at = selection
    replace(at.min, at.max, key.toString())
    selection = TextRange(at.min + 1)
}

/** Deletes the selection, or the character before the cursor. */
private fun TextFieldState.deleteBack() = edit {
    val at = selection
    val start = if (at.collapsed) (at.min - 1).coerceAtLeast(0) else at.min
    delete(start, at.max)
    selection = TextRange(start)
}

@Composable
private fun NoAccounts(anyAccounts: Boolean, onAddAccount: () -> Unit) {
    EmptyState(
        icon = R.drawable.ic_dialpad_outlined,
        title = if (anyAccounts) "All accounts are off" else "No accounts yet",
        text = if (anyAccounts) "Turn an account on in Settings to make calls." else "Add your extension on the Aster server to start calling.",
        modifier = Modifier.fillMaxSize().padding(bottom = LocalDockSpace.current),
        actionLabel = if (anyAccounts) null else "Add account",
        onAction = onAddAccount,
    )
}

private val MAX_WIDTH = 480.dp
private val MIN_KEY = 50.dp
private val MAX_KEY = 84.dp

/** Room for the account bar, the banner of a call and the gap under the call button. */
private val BAR_SPACE = 80.dp
private val BANNER_SPACE = 60.dp
private val KEYS_BOTTOM = 14.dp

/** Width of a digit as a share of the font size, with a little to spare. */
private const val DIGIT_WIDTH = 0.6f
private const val GAP_WIDTH = 0.27f

/** The characters and gaps of a full international number. */
private const val FULL_NUMBER = 13
private const val FULL_NUMBER_GAPS = 4

/** Typed digits from which a number can be worth saving. */
private const val MIN_TO_SAVE = 3

/** Saves an unknown number, in a new contact or in one that exists. */
@Composable
private fun SaveActions(onCreate: () -> Unit, onUpdate: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        ActionPill("New contact", null, R.drawable.ic_person_add, onCreate, Modifier.weight(1f, fill = false))
        ActionPill("Existing", null, R.drawable.ic_contacts_outlined, onUpdate, Modifier.weight(1f, fill = false).semantics { contentDescription = "Add to existing contact" })
    }
}

/** What an empty dialer offers: bringing back the last number, shown as [redial] with its contact, and pasting a copied phone number. */
@Composable
private fun StartActions(redial: String?, redialName: String?, onRedial: () -> Unit, onPaste: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        // Together they are as wide as the account bar, with the room left for a long number.
        if (redial != null) ActionPill(redial, listOfNotNull("Redial", redialName).joinToString(" · "), R.drawable.ic_history, onRedial, Modifier.weight(1f, fill = onPaste != null))
        if (onPaste != null) ActionPill("Paste", null, R.drawable.ic_content_paste, onPaste)
    }
}

/** An action in the same shape as a suggested contact: a round icon, the [label] and what it acts on. */
@Composable
private fun ActionPill(label: String, detail: String?, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.floatingBar().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(start = 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false)) {
            // A long number gets smaller rather than losing its last digits.
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize),
            )
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The SIP account calls go through, on top of the dialer; it opens the account list, and the button at its end the SIM's page in Aster. */
@Composable
private fun AccountSwitcher(state: AccountState, simLine: SimLine?, onOpenSimLine: (SimLine) -> Unit, onClick: () -> Unit) {
    val failed = state.status == RegistrationStatus.Failed
    val registered = state.status == RegistrationStatus.Registered
    SwitcherBar(
        title = state.account.label,
        detail = state.account.username,
        // The SIM only matters while the account can place calls.
        status = if (registered && simLine != null) simLine.brief else state.status.label(),
        statusColor = when {
            failed -> MaterialTheme.colorScheme.error
            registered && simLine?.problem == true -> extras.wait
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        chevronLabel = "Change account",
        onClick = onClick,
        modifier = Modifier.testTag("account-switcher").semantics { stateDescription = state.status.label() },
        trailing = {
            if (simLine != null) {
                IconButton(
                    onClick = { onOpenSimLine(simLine) },
                    modifier = Modifier.testTag("sim-line").semantics { contentDescription = "${simLine.text}. Open in Aster" },
                ) {
                    val tint = if (simLine.problem) extras.wait else extras.accent
                    Icon(painterResource(R.drawable.ic_sim_card), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                }
            }
        },
    ) { AccountBadge(state, ring = extras.floating) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSheet(
    usable: List<AccountState>,
    selectedId: String,
    offCount: Int,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit,
    onEdit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    // Slide the sheet away first, then run the action.
    val close: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        AccountPicker(
            usable = usable,
            selectedId = selectedId,
            offCount = offCount,
            onSelect = { id ->
                onSelect(id)
                close {}
            },
            onAdd = { close(onAdd) },
            onManage = { close(onManage) },
            onEdit = { id -> close { onEdit(id) } },
        )
    }
}

/** Every enabled account, then links to add and manage accounts. Holding an account opens its settings. */
@Composable
fun AccountPicker(
    usable: List<AccountState>,
    selectedId: String,
    offCount: Int,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val transparent = ListItemDefaults.colors(containerColor = Color.Transparent)
    LazyColumn(Modifier.fillMaxWidth().testTag("account-list")) {
        item {
            Text("Call from", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
        }
        items(usable, key = { it.account.id }) { state ->
            val isSelected = state.account.id == selectedId
            ListItem(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .semantics { selected = isSelected }
                    .combinedClickable(
                        role = Role.RadioButton,
                        onLongClickLabel = "Edit account",
                        onLongClick = { onEdit(state.account.id) },
                        onClick = { onSelect(state.account.id) },
                    )
                    .testTag("pick-${state.account.id}"),
                colors = if (isSelected) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else transparent,
                leadingContent = { AccountBadge(state, ring = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) },
                headlineContent = { Text(state.account.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Column {
                        Text("${state.account.username} · ${state.status.label()}", color = state.statusColor())
                        if (state.detail.isNotEmpty()) Text(state.detail)
                    }
                },
                trailingContent = if (isSelected) ({ Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }) else null,
            )
        }
        item { RowDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
        item {
            AddRow("Add account", onAdd, Modifier.padding(horizontal = 8.dp).clip(MaterialTheme.shapes.medium))
        }
        item {
            ListItem(
                modifier = Modifier.padding(horizontal = 8.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onManage),
                colors = transparent,
                leadingContent = { RowIcon(painterResource(R.drawable.ic_manage_accounts_outlined)) },
                headlineContent = { Text("Manage accounts", style = MaterialTheme.typography.titleMedium) },
                supportingContent = if (offCount > 0) ({ Text("$offCount turned off") }) else null,
            )
        }
    }
}

@Composable
private fun AccountState.statusColor(): Color =
    if (status == RegistrationStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

/** An icon button beside the call button. */
@Composable
private fun RowButton(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .alpha(if (enabled) 1f else 0f)
            .pressScale(source, 0.92f)
            .clip(CircleShape)
            .combinedClickable(source, ripple(), enabled = enabled, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = onLongClickLabel)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
    }
}

/** The number being dialled, with a cursor and paste; the keypad types into it, so the system keyboard stays hidden. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NumberField(state: TextFieldState, country: String, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val text = state.text
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        val gaps = remember(text, country) { numberGaps(text.toString(), country).size }
        // Sized so that a full phone number fits from the first digit on; only longer ones shrink, to a size that is still easy to read.
        val units = maxOf(FULL_NUMBER * DIGIT_WIDTH + FULL_NUMBER_GAPS * GAP_WIDTH, text.length * DIGIT_WIDTH + gaps * GAP_WIDTH)
        val digit = minOf(maxHeight * 0.68f, maxWidth / units).coerceAtLeast(24.dp)
        val fontSize = with(LocalDensity.current) { digit.toSp() }
        InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
            BasicTextField(
                state = state,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Number" }.testTag("number"),
                lineLimits = TextFieldLineLimits.SingleLine,
                // The gaps are only shown; the number itself stays as typed.
                outputTransformation = { numberGaps(asCharSequence().toString(), country).asReversed().forEach { insert(it, " ") } },
                textStyle = MaterialTheme.typography.displaySmall.copy(
                    fontSize = fontSize,
                    lineHeight = fontSize * 1.2f,
                    letterSpacing = 0.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                // An empty field shows nothing, not a lone cursor.
                cursorBrush = SolidColor(if (text.isEmpty()) Color.Transparent else MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun ActiveCallBanner(call: CallInfo, onOpenCall: () -> Unit) {
    val seconds = rememberElapsedSeconds(call.connectedAt)
    val text = when {
        call.phase == CallPhase.OnHold -> "Call on hold · Back to call"
        seconds != null -> "Back to call · ${formatDuration(seconds)}"
        else -> "Back to call"
    }
    Row(
        Modifier
            .padding(start = ScreenPadding, end = ScreenPadding, bottom = 12.dp)
            .widthIn(max = MAX_WIDTH)
            .fillMaxWidth()
            .clip(CircleShape)
            .background(CallGreenDeep)
            .clickable(role = Role.Button, onClick = onOpenCall)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = Color.White)
    }
}
