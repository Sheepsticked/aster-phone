package app.asterphone.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.asterphone.R
import app.asterphone.data.AsterReach
import app.asterphone.data.AsterServer
import kotlinx.coroutines.launch

/** What the Aster page's list can ask for. */
class AsterTabActions(
    /** Opens an Aster server in the tab. */
    val select: (AsterServer) -> Unit,
    /** Looks at a server's address again at once. */
    val recheck: (AsterServer) -> Unit,
    /** Edits a server's address, or with null adds a panel. */
    val edit: (AsterServer?) -> Unit,
    val openSheet: () -> Unit,
    val closeSheet: () -> Unit,
)

private fun AsterReach?.label(): String = when (this) {
    AsterReach.Aster -> "Aster"
    AsterReach.NoAster -> "No Aster panel"
    AsterReach.Unreachable -> "Not reachable"
    null -> "Checking…"
}

@Composable
private fun AsterReach?.dotColor(): Color = when (this) {
    AsterReach.Aster -> CallGreen
    AsterReach.Unreachable -> MaterialTheme.colorScheme.error
    AsterReach.NoAster -> MaterialTheme.colorScheme.outline
    null -> OrangeColors.last()
}

/** Aster's mark for a server, with what the last look at its address found as a dot at its edge, ringed by [ring]. */
@Composable
private fun ServerPicture(server: AsterServer, ring: Color) = Box {
    Picture(LEADING, if (server.isAster) BlueColors else NobodyColors) {
        Icon(painterResource(R.drawable.ic_stat_app), contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
    }
    CornerDot(ring) { Dot(server.reach.dotColor(), Modifier.size(10.dp)) }
}

/** The Aster server on the page, on the same bar as the dialer's account; it opens the list. */
@Composable
fun AsterServerBar(server: AsterServer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val problem = server.reach == AsterReach.Unreachable || server.reach == AsterReach.NoAster
    SwitcherBar(
        title = server.name,
        detail = "",
        // A server without a name of its own is titled by its address already.
        status = if (problem || server.detail.isEmpty()) server.reach.label() else server.detail,
        statusColor = if (server.reach == AsterReach.Unreachable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        chevronLabel = "Change Aster server",
        onClick = onClick,
        modifier = modifier.testTag("aster-server-bar"),
    ) { ServerPicture(server, extras.floating) }
}

/** A server in the settings; tapping it edits its address. */
@Composable
fun AsterServerRow(server: AsterServer, onClick: () -> Unit) = SettingRow(
    title = server.name,
    detail = listOf(server.reach.label(), server.detail).filter { it.isNotEmpty() }.distinct().joinToString(" · "),
    tone = if (server.reach == AsterReach.Unreachable) MaterialTheme.colorScheme.error else null,
    onClick = onClick,
    modifier = Modifier.testTag("settings-${server.key}"),
) { ServerPicture(server, extras.card) }

/** The list as a sheet over the page, like the dialer's list of accounts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsterServerSheet(servers: List<AsterServer>, currentKey: String?, actions: AsterTabActions) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    // Slide the sheet away first, then run the action.
    val close: (() -> Unit) -> Unit = { action ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            actions.closeSheet()
            action()
        }
    }
    ModalBottomSheet(onDismissRequest = actions.closeSheet, sheetState = sheetState) {
        AsterServerPicker(
            servers = servers,
            currentKey = currentKey,
            onSelect = { server -> close { actions.select(server) } },
            onRecheck = actions.recheck,
            onEdit = { server -> close { actions.edit(server) } },
            onAdd = { close { actions.edit(null) } },
        )
    }
}

/**
 * Every server: those with an Aster first, then the others, greyed, each with a "Set address" action, then "Add Aster panel".
 * Holding a server edits its address.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AsterServerPicker(
    servers: List<AsterServer>,
    currentKey: String?,
    onSelect: (AsterServer) -> Unit,
    onRecheck: (AsterServer) -> Unit,
    onEdit: (AsterServer) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transparent = ListItemDefaults.colors(containerColor = Color.Transparent)
    val (withAster, without) = servers.partition { it.isAster }
    LazyColumn(modifier.fillMaxWidth().testTag("aster-server-list")) {
        item {
            Text("Aster servers", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
        }
        items(withAster, key = { it.key }) { server ->
            val isCurrent = server.key == currentKey
            ListItem(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .semantics { selected = isCurrent }
                    .combinedClickable(
                        role = Role.RadioButton,
                        onLongClickLabel = "Edit address",
                        onLongClick = { onEdit(server) },
                        onClick = { onSelect(server) },
                    )
                    .testTag("pick-${server.key}"),
                colors = if (isCurrent) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else transparent,
                leadingContent = { ServerPicture(server, if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) },
                headlineContent = { Text(server.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(server.detail, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = if (isCurrent) ({ Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }) else null,
            )
        }
        if (without.isNotEmpty()) {
            if (withAster.isNotEmpty()) item { RowDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
            item {
                Text(
                    "Other servers",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
                )
            }
            items(without, key = { it.key }) { server ->
                OtherServerRow(server, onRecheck, onEdit, Modifier.padding(horizontal = 8.dp).clip(MaterialTheme.shapes.medium))
            }
        }
        item { RowDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
        item {
            AddRow("Add Aster panel", onAdd, Modifier.padding(horizontal = 8.dp).clip(MaterialTheme.shapes.medium).testTag("add-panel"))
        }
    }
}

/** A server without a panel: tapping it looks again, holding it or "Set address" edits its address. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OtherServerRow(
    server: AsterServer,
    onRecheck: (AsterServer) -> Unit,
    onEdit: (AsterServer) -> Unit,
    modifier: Modifier = Modifier,
    ring: Color = extras.card,
) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    ListItem(
        modifier = modifier
            .combinedClickable(
                onClickLabel = "Check again",
                onLongClickLabel = "Edit address",
                onLongClick = { onEdit(server) },
                onClick = { onRecheck(server) },
            )
            .testTag("pick-${server.key}"),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { ServerPicture(server, ring) },
        headlineContent = { Text(server.name, style = MaterialTheme.typography.titleMedium, color = grey, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(server.detail, color = grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(server.reach.label(), color = if (server.reach == AsterReach.Unreachable) MaterialTheme.colorScheme.error else grey)
            }
        },
        trailingContent = { QuietButton("Set address", { onEdit(server) }) },
    )
}

/** The page while no server has an Aster: what that means, the servers, and "Add Aster panel". */
@Composable
fun AsterNoServers(servers: List<AsterServer>, actions: AsterTabActions) {
    val looking = servers.any { it.reach == null }
    LazyColumn(
        Modifier.fillMaxSize().testTag("aster-no-servers"),
        contentPadding = PaddingValues(bottom = 24.dp + LocalDockSpace.current),
    ) {
        item { ScreenTitle("Aster") }
        item {
            Text(
                when {
                    looking -> "Looking for Aster on the servers of your accounts…"
                    servers.isEmpty() -> "There is no server to look at yet. Add an account, or add the address of an Aster panel."
                    else -> "No Aster panel found. Aster Phone looks for one on the server of each account, on the plain web port. " +
                        "If yours is somewhere else, set its address. Tap a server to look again."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            )
        }
        // The heading and "Add Aster panel" are rows of the same card.
        val rows = servers.size + 2
        item { GroupRow(0, rows) { CardTitle("Servers") } }
        itemsIndexed(servers, key = { _, server -> server.key }) { index, server ->
            GroupRow(index + 1, rows) { OtherServerRow(server, actions.recheck, onEdit = { actions.edit(it) }) }
        }
        item { GroupRow(rows - 1, rows) { AddRow("Add Aster panel", { actions.edit(null) }, Modifier.testTag("add-panel")) } }
    }
}
