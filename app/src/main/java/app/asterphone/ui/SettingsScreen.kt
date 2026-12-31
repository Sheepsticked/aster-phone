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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.asterphone.R
import app.asterphone.sip.AccountState
import app.asterphone.sip.RegistrationStatus

/** The Settings tab: a short list of pages, each with a line saying how it stands. */
@Composable
fun SettingsScreen(
    accounts: List<AccountState>,
    checks: List<SetupCheck>,
    detailedLog: Boolean,
    onDetailedLog: (Boolean) -> Unit,
    onOpen: (Page) -> Unit,
    onEditAccount: (String) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp + LocalDockSpace.current),
    ) {
        item { ScreenTitle("Settings") }
        val rows = accounts.size + 2
        item { GroupRow(0, rows) { CardTitle("Accounts") } }
        itemsIndexed(accounts, key = { _, state -> state.account.id }) { index, state ->
            GroupRow(index + 1, rows) { AccountRow(state, onClick = { onEditAccount(state.account.id) }) }
        }
        item { GroupRow(rows - 1, rows) { AccountsRow(accounts, onClick = { onOpen(Page.Accounts) }) } }
        item { GroupRow(0, 2) { CardTitle("Calls") } }
        item {
            val todo = checks.count { it.needsAction }
            GroupRow(1, 2) {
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
                    onClick = { onOpen(Page.Readiness) },
                    modifier = Modifier.testTag("readiness-row"),
                )
            }
        }
        item { GroupRow(0, 2) { CardTitle("Troubleshooting") } }
        item {
            GroupRow(1, 2) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = detailedLog, role = Role.Switch, onValueChange = onDetailedLog)
                        .heightIn(min = 68.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("detailed-log"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconTile(rememberVectorPainter(Icons.AutoMirrored.Filled.List), NobodyColors)
                    Spacer(Modifier.width(16.dp))
                    RowText("Detailed SIP log", "Writes every SIP message to the system log, readable with adb logcat.", tone = null, Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = detailedLog, onCheckedChange = null)
                }
            }
        }
    }
}

/** One account with how it stands; tapping it opens its settings. */
@Composable
private fun AccountRow(state: AccountState, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccountBadge(state)
        Spacer(Modifier.width(16.dp))
        val title = listOf(state.account.label, state.account.username).distinct().joinToString(" · ")
        val tone = when (state.status) {
            RegistrationStatus.Registered -> extras.ok
            RegistrationStatus.Failed -> MaterialTheme.colorScheme.error
            else -> null
        }
        RowText(title, state.status.label(), tone, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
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
        tone = null,
        onClick = onClick,
        modifier = Modifier.testTag("accounts-row"),
    )
}

@Composable
private fun PageRow(
    icon: Painter,
    colors: List<Color>,
    title: String,
    detail: String,
    tone: Color?,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, colors)
        Spacer(Modifier.width(16.dp))
        RowText(title, detail, tone, Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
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
