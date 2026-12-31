package app.asterphone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.asterphone.BuildConfig
import app.asterphone.R
import app.asterphone.data.AsterServer
import app.asterphone.data.ThemeChoice
import app.asterphone.sip.AccountState
import app.asterphone.sip.RegistrationStatus

/** What the Settings tab shows. */
data class SettingsState(
    val accounts: List<AccountState>,
    val checks: List<SetupCheck>,
    val servers: List<AsterServer>,
    val theme: ThemeChoice,
    /** The chosen ringtone's name, or null for the phone's own. */
    val ringtone: String?,
    val vibrate: Boolean,
    val contactNames: Boolean,
    val hasHistory: Boolean,
    val detailedLog: Boolean,
)

/** What the Settings tab can ask for. */
class SettingsActions(
    val open: (Page) -> Unit,
    val editAccount: (String) -> Unit,
    /** Edits a server's Aster address, or with null adds a panel. */
    val editServer: (AsterServer?) -> Unit,
    val setTheme: (ThemeChoice) -> Unit,
    val pickRingtone: () -> Unit,
    val setVibrate: (Boolean) -> Unit,
    val openNotifications: () -> Unit,
    val openContacts: () -> Unit,
    val clearHistory: () -> Unit,
    val setDetailedLog: (Boolean) -> Unit,
    val openReleases: () -> Unit,
)

/** The Settings tab: cards of rows, each with a line saying how it stands. */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("settings"),
        contentPadding = PaddingValues(bottom = 24.dp + LocalDockSpace.current),
    ) {
        item { ScreenTitle("Settings") }
        card("Accounts") {
            state.accounts.forEach { account -> AccountRow(account, onClick = { actions.editAccount(account.account.id) }) }
            AccountsRow(state.accounts, onClick = { actions.open(Page.Accounts) })
        }
        card("Appearance") { ThemeRow(state.theme, actions.setTheme) }
        card("Calls") {
            ReadinessRow(state.checks, onClick = { actions.open(Page.Readiness) })
            PageRow(
                painterResource(R.drawable.ic_music_note), BlueColors, "Ringtone", state.ringtone ?: "The phone's ringtone",
                onClick = actions.pickRingtone,
            )
            SwitchRow(
                painterResource(R.drawable.ic_vibration), TealColors, "Vibrate", "While a call rings",
                state.vibrate, actions.setVibrate, Modifier.testTag("vibrate"),
            )
            PageRow(
                rememberVectorPainter(Icons.Filled.Notifications), RedColors, "Notifications", "Choose which ones Android shows",
                onClick = actions.openNotifications,
            )
        }
        card("Aster") {
            state.servers.forEach { server -> AsterServerRow(server, onClick = { actions.editServer(server) }) }
            AddRow("Add Aster panel", { actions.editServer(null) }, Modifier.testTag("settings-add-panel"))
        }
        card("Contacts and history") {
            PageRow(
                painterResource(R.drawable.ic_contacts_outlined), TealColors, "Contact names",
                if (state.contactNames) "Shown for calls and while you type" else "Off. Tap to allow contacts",
                onClick = actions.openContacts,
            )
            PageRow(
                rememberVectorPainter(Icons.Filled.Delete), if (state.hasHistory) RedColors else NobodyColors, "Clear call history",
                if (state.hasHistory) "Deletes every call in Recents" else "There are no calls",
                onClick = if (state.hasHistory) ({ confirmClear = true }) else null,
                leadsOn = false,
            )
        }
        card("Help") {
            SwitchRow(
                rememberVectorPainter(Icons.AutoMirrored.Filled.List), NobodyColors, "Detailed SIP log",
                "Writes every SIP message to the system log, readable with adb logcat.",
                state.detailedLog, actions.setDetailedLog, Modifier.testTag("detailed-log"),
            )
            PageRow(
                rememberVectorPainter(Icons.Filled.Info), BlueColors, "Version ${BuildConfig.VERSION_NAME}", "See new versions on GitHub",
                onClick = actions.openReleases,
            )
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Clear call history?",
            text = "Every call in Recents is deleted from this phone.",
            action = "Clear",
            onConfirm = actions.clearHistory,
            onClose = { confirmClear = false },
        )
    }
}

private val RedColors = PeopleColors[0]
private val TealColors = PeopleColors[4]

/** A card with its [title] as the first row. */
private fun LazyListScope.card(title: String, rows: @Composable () -> Unit) {
    item(key = title) {
        GroupRow(0, 1) {
            CardTitle(title)
            rows()
        }
    }
}

/** One account with how it stands; tapping it opens its settings. */
@Composable
private fun AccountRow(state: AccountState, onClick: () -> Unit) {
    val title = listOf(state.account.label, state.account.username).distinct().joinToString(" · ")
    val tone = when (state.status) {
        RegistrationStatus.Registered -> extras.ok
        RegistrationStatus.Failed -> MaterialTheme.colorScheme.error
        else -> null
    }
    SettingRow(title, state.status.label(), tone, onClick, leading = { AccountBadge(state) })
}

/** Leads to adding accounts and turning them on and off, and says how many can take calls. */
@Composable
private fun AccountsRow(accounts: List<AccountState>, onClick: () -> Unit) {
    val enabled = accounts.filter { it.account.enabled }
    val registered = enabled.count { it.status == RegistrationStatus.Registered }
    PageRow(
        icon = painterResource(R.drawable.ic_manage_accounts_outlined),
        colors = BlueColors,
        title = "Manage accounts",
        detail = when {
            accounts.isEmpty() -> "Add an account to start calling"
            enabled.isEmpty() -> "All accounts are off"
            else -> "$registered of ${enabled.size} registered"
        },
        onClick = onClick,
        modifier = Modifier.testTag("accounts-row"),
    )
}

@Composable
private fun ReadinessRow(checks: List<SetupCheck>, onClick: () -> Unit) {
    val todo = checks.count { it.needsAction }
    PageRow(
        icon = painterResource(R.drawable.ic_fact_check_outlined),
        colors = if (todo > 0) OrangeColors else GreenColors,
        title = "Call readiness",
        detail = when (todo) {
            0 -> "All set to receive calls"
            1 -> "1 step needs attention"
            else -> "$todo steps need attention"
        },
        tone = if (todo > 0) extras.wait else null,
        onClick = onClick,
        modifier = Modifier.testTag("readiness-row"),
    )
}

/** The theme, chosen in place. */
@Composable
private fun ThemeRow(theme: ThemeChoice, onTheme: (ThemeChoice) -> Unit) {
    Column(Modifier.padding(bottom = 14.dp)) {
        SettingRow(
            "Theme",
            when (theme) {
                ThemeChoice.System -> "Light or dark, like the phone"
                ThemeChoice.Light -> "Always light"
                ThemeChoice.Dark -> "Always dark"
            },
            leading = { IconTile(painterResource(R.drawable.ic_contrast), OrangeColors) },
        )
        SegmentedTabs(
            labels = ThemeChoice.entries.map { it.name },
            selected = theme.ordinal,
            onSelect = { onTheme(ThemeChoice.entries[it]) },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().semantics { contentDescription = "Theme" },
        )
    }
}

@Composable
private fun PageRow(
    icon: Painter,
    colors: List<Color>,
    title: String,
    detail: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tone: Color? = null,
    leadsOn: Boolean = true,
) = SettingRow(title, detail, tone, onClick, modifier, leadsOn) { IconTile(icon, colors) }

/** A setting that is on or off; the whole row is the switch. */
@Composable
private fun SwitchRow(
    icon: Painter,
    colors: List<Color>,
    title: String,
    detail: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, colors)
        Spacer(Modifier.width(16.dp))
        RowText(title, detail, tone = null, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = on, onCheckedChange = null)
    }
}

/** A row of a settings card; the arrow marks one that opens something. */
@Composable
internal fun SettingRow(
    title: String,
    detail: String,
    tone: Color? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    leadsOn: Boolean = true,
    leading: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(Modifier.width(16.dp))
        RowText(title, detail, tone, Modifier.weight(1f))
        if (onClick != null && leadsOn) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun RowText(title: String, detail: String, tone: Color?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            color = tone ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
