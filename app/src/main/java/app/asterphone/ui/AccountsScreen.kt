package app.asterphone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.asterphone.R
import app.asterphone.sip.AccountState
import app.asterphone.sip.RegistrationStatus

@Composable
fun AccountsScreen(
    accounts: List<AccountState>,
    onAdd: () -> Unit,
    onEdit: (id: String) -> Unit,
    onToggle: (id: String, enabled: Boolean) -> Unit,
    onRegisterAgain: () -> Unit,
    onBack: () -> Unit,
) = SubPage(
    title = "Accounts",
    onBack = onBack,
    actions = {
        if (accounts.any { it.account.enabled }) {
            IconButton(onClick = onRegisterAgain) { Icon(Icons.Filled.Refresh, contentDescription = "Register all again") }
        }
    },
) {
    if (accounts.isEmpty()) {
        EmptyState(
            icon = R.drawable.ic_manage_accounts_outlined,
            title = "No accounts yet",
            text = "Add your extension on the Aster server to start calling.",
            modifier = Modifier.fillMaxSize(),
            actionLabel = "Add account",
            onAction = onAdd,
        )
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + LocalDockSpace.current)) {
            itemsIndexed(accounts, key = { _, state -> state.account.id }) { index, state ->
                GroupRow(index, accounts.size + 1) {
                    AccountRow(state, onEdit = { onEdit(state.account.id) }, onToggle = { onToggle(state.account.id, it) }, onRegisterAgain = onRegisterAgain)
                }
            }
            item { GroupRow(accounts.size, accounts.size + 1) { AddRow("Add account", onAdd) } }
        }
    }
}

@Composable
private fun AccountRow(state: AccountState, onEdit: () -> Unit, onToggle: (Boolean) -> Unit, onRegisterAgain: () -> Unit) {
    val account = state.account
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit account", onClick = onEdit).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountBadge(state)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(account.label, style = MaterialTheme.typography.titleMedium)
                Text(account.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.status != RegistrationStatus.Failed) AccountStatus(state)
            }
            Switch(checked = account.enabled, onCheckedChange = onToggle)
        }
        // A failure takes the whole width under the row, so its reason stays readable.
        if (state.status == RegistrationStatus.Failed) {
            Column(Modifier.padding(start = TEXT_INSET - 16.dp, top = 6.dp)) {
                AccountStatus(state)
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Register again", onRegisterAgain)
            }
        }
    }
}
