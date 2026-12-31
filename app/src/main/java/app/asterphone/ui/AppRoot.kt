package app.asterphone.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.asterphone.Notifications
import app.asterphone.R
import app.asterphone.data.AccountStore
import app.asterphone.data.AsterOrigin
import app.asterphone.data.AsterPanelSettings
import app.asterphone.data.AsterProbes
import app.asterphone.data.AsterServers
import app.asterphone.data.AsterStatusSource
import app.asterphone.data.PhoneContacts
import app.asterphone.data.SimLine
import app.asterphone.data.SimQuery
import app.asterphone.data.ThemeSetting
import app.asterphone.sip.CallPhase
import app.asterphone.sip.RegistrationStatus
import app.asterphone.sip.SipEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Bottom bar tabs. */
enum class Tab(val label: String) { Dial("Keypad"), Recents("Recents"), Aster("Aster"), Settings("Settings") }

/** Pages that open over the tabs and close with Back. */
enum class Page { Accounts, Readiness }

/** Where a notification leads. */
data class Destination(val tab: Tab, val page: Page? = null)

private const val NEW_ACCOUNT = ""

// Stands for the panel to add in the key of the server being edited.
private const val NEW_PANEL = ""

@Composable
fun AppRoot(
    store: AccountStore,
    panel: AsterPanelSettings,
    probes: AsterProbes,
    requested: Destination?,
    onRequestHandled: () -> Unit,
    onOpenCall: () -> Unit,
) {
    val accounts by SipEngine.accounts.collectAsStateWithLifecycle()
    val history by SipEngine.history.collectAsStateWithLifecycle()
    val call by SipEngine.call.collectAsStateWithLifecycle()
    val detailedLog by SipEngine.detailedLog.collectAsStateWithLifecycle()
    val dialAccount by SipEngine.dialAccount.collectAsStateWithLifecycle()
    val missedSeen by SipEngine.missedSeen.collectAsStateWithLifecycle()
    val theme by ThemeSetting.choice.collectAsStateWithLifecycle()
    val ringtone by SipEngine.ringtone.collectAsStateWithLifecycle()
    val vibrate by SipEngine.vibrate.collectAsStateWithLifecycle()
    val ringtoneName by rememberRingtoneName(ringtone)
    val checks = rememberSetupChecks()
    val contacts by PhoneContacts.directory.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.Dial) }
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    // A number to show in the dialer, set by tapping a Recents entry.
    var dialerNumber by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val panelData by panel.data.collectAsStateWithLifecycle()
    val servers = remember(accounts, panelData) { AsterServers.build(accounts.map { it.account }, panelData) }
    val currentServer = remember(servers, panelData.selected) { AsterServers.current(servers, panelData.selected) }
    var asterSheet by rememberSaveable { mutableStateOf(false) }
    // Set when the dialer's SIM line opened the panel, so Back leads to the dialer again.
    var asterFromDialer by rememberSaveable { mutableStateOf(false) }
    // The key of the server whose address is being edited, NEW_PANEL for a panel to add.
    var editingAster by rememberSaveable { mutableStateOf<String?>(null) }
    // The web view lives as long as the screen does, but only while the app is in the foreground.
    val asterHost = rememberSaveable(saver = Saver<AsterWebHost, HashMap<String, String>>(save = { HashMap(it.resumeUrls) }, restore = { AsterWebHost(context, it) })) {
        AsterWebHost(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { asterHost.release() }
    DisposableEffect(asterHost) { onDispose { asterHost.release() } }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(Unit) { panel.migrateLegacyAddress(store.accounts.first()) }
    // Each server's address is looked at when the panel, the list or the settings are shown; a minute has to pass between looks.
    val addresses = servers.map { it.address }
    val looking = foreground && (tab == Tab.Aster || tab == Tab.Settings)
    LaunchedEffect(looking, asterSheet, addresses) {
        if (looking) probes.refresh(addresses)
    }

    // The dialer's line about the SIM the selected account calls out through, looked up in the Aster of that account's own server.
    val callAccount = dialerAccount(accounts, dialAccount)?.account
    val simQuery = remember(callAccount, servers) { callAccount?.let { AsterServers.simQueryFor(it, servers) } }
    val simLine = rememberSimLine(simQuery, watching = tab == Tab.Dial && page == null && editingId == null && foreground)

    LaunchedEffect(requested) {
        if (requested != null) {
            tab = requested.tab
            asterFromDialer = false
            page = requested.page
            onRequestHandled()
        }
    }
    // A call missed while the list is open is seen right away; its notification comes just before the call goes.
    LaunchedEffect(tab, page, foreground, call == null) {
        if (tab == Tab.Recents && page == null && foreground) Notifications.cancelMissed(context)
    }

    val startCall: (String, String) -> Unit = { accountId, number ->
        val error = SipEngine.dial(accountId, number)
        if (error == null) onOpenCall() else Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
    }
    // Ask for the microphone before the first call; the call still goes ahead if it is refused.
    var pendingCall by remember { mutableStateOf<Pair<String, String>?>(null) }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingCall?.let { (accountId, number) -> startCall(accountId, number) }
        pendingCall = null
    }
    val dial: (String, String) -> Unit = { accountId, number ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startCall(accountId, number)
        } else {
            pendingCall = accountId to number
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // The dialer asks for contacts once, in place; later the readiness page offers it. Re-checked whenever the
    // checklist is rebuilt, which happens each time the app comes back to the foreground.
    var contactsAsked by remember { mutableStateOf(PhoneContacts.asked(context)) }
    val contactsAllowed = remember(checks) { PhoneContacts.allowed(context) }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        PhoneContacts.setAsked(context)
        contactsAsked = true
        if (granted) PhoneContacts.start(context)
    }

    val pickRingtone = rememberRingtonePicker(ringtone) { uri ->
        if (!SipEngine.setRingtone(uri)) Toast.makeText(context, "Android doesn't let the app play this sound", Toast.LENGTH_LONG).show()
    }

    // How deep the page shown last was: tabs, a page over them, or a form over that. It decides which side the next one slides in from.
    val lastDepth = remember { intArrayOf(FIRST_PAGE) }

    editingAster?.let { key ->
        val server = servers.firstOrNull { it.key == key }
        if (key != NEW_PANEL && server == null) {
            editingAster = null
        } else {
            val save: (String) -> Unit = { address ->
                // What the old address left behind is of no use at the new one.
                server?.panel?.takeIf { it.url != address }?.let(asterHost::reset)
                panel.update { it.withServerAddress(server, servers, address) }
                probes.refresh(listOf(address), force = true)
                editingAster = null
            }
            EnteringPage(depth = 2, lastDepth) {
                AsterAddressScreen(
                    server = server,
                    onSave = save,
                    onUseDefault = if (server != null && !server.added && server.custom) ({ save(server.defaultAddress) }) else null,
                    onRemove = if (server != null && server.added) {
                        {
                            server.panel?.let(asterHost::reset)
                            panel.update { it.withoutPanel(server.key.removePrefix(AsterServers.PANEL)) }
                            editingAster = null
                        }
                    } else null,
                    onClose = { editingAster = null },
                )
            }
            return
        }
    }

    editingId?.let { id ->
        EnteringPage(depth = 2, lastDepth) {
            AccountEditScreen(
                initial = if (id == NEW_ACCOUNT) null else accounts.firstOrNull { it.account.id == id }?.account,
                others = accounts.map { it.account }.filter { it.id != id },
                onSave = { account -> scope.launch { store.upsert(account); editingId = null } },
                onDelete = { scope.launch { store.delete(id); editingId = null } },
                onClose = { editingId = null },
            )
        }
        return
    }

    page?.let { open ->
        val close = { page = null }
        BackHandler(onBack = close)
        EnteringPage(depth = 1, lastDepth) {
            when (open) {
                Page.Accounts -> AccountsScreen(
                    accounts = accounts,
                    onAdd = { editingId = NEW_ACCOUNT },
                    onEdit = { editingId = it },
                    onToggle = { id, enabled -> scope.launch { store.setEnabled(id, enabled) } },
                    onRegisterAgain = SipEngine::refreshRegistrations,
                    onBack = close,
                )
                Page.Readiness -> SetupScreen(checks, onBack = close)
            }
        }
        return
    }

    val attention = checks.any { it.needsAction } || accounts.any { it.status == RegistrationStatus.Failed }
    EnteringPage(depth = 0, lastDepth) {
        BackHandler(enabled = tab == Tab.Aster && asterFromDialer) {
            tab = Tab.Dial
            asterFromDialer = false
        }
        val select: (Tab) -> Unit = {
            tab = it
            asterFromDialer = false
        }
        // Missed calls count as seen once the list of calls is open.
        val unseen = history.count { it.missed && it.startMillis > missedSeen }
        val looking = tab == Tab.Recents && foreground
        LaunchedEffect(looking, unseen) { if (looking && unseen > 0) SipEngine.markMissedSeen() }
        TabScaffold(tab, onSelect = select, settingsNeedAttention = attention, missedCalls = if (looking) 0 else unseen) { shown ->
            when (shown) {
                Tab.Dial -> DialerScreen(
                    accounts = accounts,
                    // A call that has ended is only kept to show how it ended on the call screen.
                    call = call?.takeIf { it.phase != CallPhase.Ended },
                    selectedAccountId = dialAccount,
                    lastDialed = history.firstOrNull { !it.incoming && it.number.isNotEmpty() }?.dialString,
                    onSelectAccount = SipEngine::setDialAccount,
                    onDial = dial,
                    onOpenCall = onOpenCall,
                    onAddAccount = { editingId = NEW_ACCOUNT },
                    onManageAccounts = { page = Page.Accounts },
                    onEditAccount = { editingId = it },
                    contacts = contacts,
                    onAllowContacts = if (contactsAllowed || contactsAsked) null else ({ contactsPermission.launch(Manifest.permission.READ_CONTACTS) }),
                    prefill = dialerNumber,
                    onPrefillConsumed = { dialerNumber = null },
                    simLine = simLine,
                    onOpenSimLine = { line ->
                        val server = callAccount?.let { account -> servers.firstOrNull { it.key == AsterServers.keyOf(account) } }
                        server?.panel?.let { address ->
                            asterHost.open(address, line.path)
                            panel.update { it.withSelected(server.key) }
                        }
                        asterSheet = false
                        tab = Tab.Aster
                        asterFromDialer = true
                    },
                )
                Tab.Recents -> RecentsScreen(
                    history = history,
                    accounts = accounts,
                    onCallBack = dial,
                    onOpenInDialer = { accountId, number ->
                        accountId?.let(SipEngine::setDialAccount)
                        dialerNumber = number
                        tab = Tab.Dial
                    },
                    onDelete = SipEngine::deleteCall,
                    onClear = SipEngine::clearHistory,
                )
                Tab.Aster -> AsterPanelTab(
                    host = asterHost,
                    servers = servers,
                    current = currentServer,
                    sheetOpen = asterSheet,
                    actions = AsterTabActions(
                        select = { server ->
                            panel.update { it.withSelected(server.key) }
                            asterSheet = false
                        },
                        recheck = { server -> probes.refresh(listOf(server.address), force = true) },
                        edit = { server -> editingAster = server?.key ?: NEW_PANEL },
                        openSheet = { asterSheet = true },
                        closeSheet = { asterSheet = false },
                    ),
                )
                Tab.Settings -> SettingsScreen(
                    SettingsState(
                        accounts = accounts,
                        checks = checks,
                        servers = servers,
                        theme = theme,
                        ringtone = ringtoneName ?: ringtone?.let { "Chosen ringtone" },
                        vibrate = vibrate,
                        contactNames = contactsAllowed,
                        hasHistory = history.isNotEmpty(),
                        detailedLog = detailedLog,
                    ),
                    SettingsActions(
                        open = { page = it },
                        editAccount = { editingId = it },
                        editServer = { server -> editingAster = server?.key ?: NEW_PANEL },
                        setTheme = { ThemeSetting.set(context, it) },
                        pickRingtone = pickRingtone,
                        setVibrate = SipEngine::setVibrate,
                        openNotifications = { context.open(notificationSettings(context)) },
                        // Android asks at most twice; after that, and to turn names off, its settings are the only way.
                        openContacts = {
                            if (contactsAllowed || contactsAsked) context.open(appDetails(context))
                            else contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                        },
                        clearHistory = { SipEngine.clearHistory(missedOnly = false) },
                        setDetailedLog = SipEngine::setDetailedLog,
                        openReleases = { context.open(Intent(Intent.ACTION_VIEW, RELEASES_URL.toUri())) },
                    ),
                )
            }
        }
    }
}

private const val FIRST_PAGE = -1

/** Slides a page in a little way: from the end when it lies deeper than the one before it, else from the start. The first one just shows. */
@Composable
private fun EnteringPage(depth: Int, lastDepth: IntArray, content: @Composable () -> Unit) {
    val from = remember { if (lastDepth[0] == FIRST_PAGE) 0 else if (depth >= lastDepth[0]) 1 else -1 }
    SideEffect { lastDepth[0] = depth }
    val shown = remember { Animatable(if (from == 0) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, calmSpring()) }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) from else -from
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).graphicsLayer {
            alpha = shown.value.coerceIn(0f, 1f)
            translationX = (1f - shown.value) * direction * 56.dp.toPx()
        },
    ) { content() }
}

/**
 * The line for [query], looked up when [query] or [watching] changes and again every minute while [watching]. Aster's answers are
 * kept for a minute, so coming back to the dialer is usually free. Without an answer for this query there is no line.
 */
@Composable
private fun rememberSimLine(query: SimQuery?, watching: Boolean): SimLine? {
    var answer by remember { mutableStateOf<Pair<SimQuery, SimLine?>?>(null) }
    LaunchedEffect(query, watching) {
        if (query == null || !watching) return@LaunchedEffect
        while (true) {
            answer = query to AsterStatusSource.shared.lineFor(query) { panelCookie(query.panel) }
            delay(AsterStatusSource.MAX_AGE_MILLIS)
        }
    }
    return answer?.takeIf { watching && it.first == query }?.second
}

/** The panel's cookie header from the web view's cookie store; null when there is none or no web view to ask. */
private fun panelCookie(panel: AsterOrigin): String? = try {
    CookieManager.getInstance().getCookie(panel.urlFor("/"))
} catch (_: RuntimeException) {
    null
}

/** Height at the bottom of a tab that the navigation bar covers; what scrolls there needs this much room at its end. */
val LocalDockSpace = compositionLocalOf { 0.dp }

/** Space under the navigation bar, above the gesture bar. */
private val NAV_BOTTOM = 6.dp

/** The tabs with the navigation bar under them; a tab's page changes with a short slide in the direction of the new tab. */
@Composable
fun TabScaffold(
    tab: Tab,
    onSelect: (Tab) -> Unit,
    settingsNeedAttention: Boolean,
    missedCalls: Int = 0,
    insets: WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
    content: @Composable (Tab) -> Unit,
) {
    val around = insets.asPaddingValues()
    val below = around.calculateBottomPadding()
    val above = around.calculateTopPadding()
    // Pages made of cards lie on grey.
    val page by animateColorAsState(
        if (tab == Tab.Settings || tab == Tab.Aster) extras.groupedPage else MaterialTheme.colorScheme.background,
        tween(180),
        label = "page",
    )
    Box(Modifier.fillMaxSize().background(page).windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))) {
        CompositionLocalProvider(LocalDockSpace provides below + NAV_BOTTOM + BAR_HEIGHT) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(180, delayMillis = 50)) + slideInHorizontally(calmSpring()) { way * it / 12 }) togetherWith fadeOut(tween(90)) using null
                },
                label = "tab",
            ) { shown -> Box(Modifier.fillMaxSize().padding(top = above)) { content(shown) } }
        }
        AppNavigationBar(tab, onSelect, settingsNeedAttention, Modifier.align(Alignment.BottomCenter).padding(bottom = below + NAV_BOTTOM), missedCalls)
    }
}

/** The bottom bar, floating over the page; a tinted capsule and a filled icon mark the selected tab. */
@Composable
fun AppNavigationBar(tab: Tab, onSelect: (Tab) -> Unit, settingsNeedAttention: Boolean, modifier: Modifier = Modifier, missedCalls: Int = 0) {
    Row(modifier.padding(horizontal = ScreenPadding).widthIn(max = 480.dp).fillMaxWidth().floatingBar().padding(4.dp).selectableGroup()) {
        Tab.entries.forEach { item ->
            val selected = tab == item
            val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, tween(150), label = "tab")
            val back by animateColorAsState(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (selected) 1f else 0f), tween(150), label = "tab")
            Column(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(back)
                    // The colour answers the touch, so there is no ripple over it.
                    .selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = { onSelect(item) })
                    .heightIn(min = BAR_HEIGHT - 8.dp)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val badge = item == Tab.Settings && settingsNeedAttention
                BadgedBox(
                    badge = {
                        if (badge) Badge(Modifier.semantics { stateDescription = "Needs attention" })
                        if (item == Tab.Recents && missedCalls > 0) {
                            val missed = if (missedCalls == 1) "1 missed call" else "$missedCalls missed calls"
                            Badge(Modifier.clearAndSetSemantics { stateDescription = missed }) { Text(if (missedCalls > 99) "99+" else "$missedCalls") }
                        }
                    },
                ) {
                    Icon(item.icon(selected), contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
                }
                Text(item.label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
            }
        }
    }
}

/** Filled for the selected tab, outlined otherwise. */
@Composable
private fun Tab.icon(selected: Boolean): Painter = when (this) {
    Tab.Dial -> painterResource(if (selected) R.drawable.ic_dialpad else R.drawable.ic_dialpad_outlined)
    Tab.Recents -> painterResource(if (selected) R.drawable.ic_history else R.drawable.ic_history_outlined)
    Tab.Aster -> painterResource(if (selected) R.drawable.ic_stat_app else R.drawable.ic_aster_outlined)
    Tab.Settings -> rememberVectorPainter(if (selected) Icons.Filled.Settings else Icons.Outlined.Settings)
}
