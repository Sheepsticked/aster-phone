package app.asterphone.ui

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.asterphone.Notifications
import app.asterphone.data.PhoneContacts
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** One item of the background checklist. [ok] is null when the app can't check it. */
data class SetupCheck(
    val title: String,
    val detail: String,
    val ok: Boolean?,
    val required: Boolean,
    val actionLabel: String,
    val action: () -> Unit,
) {
    val needsAction: Boolean get() = required && ok == false
}

/** Builds the checklist and rebuilds it whenever the app comes back to the foreground. */
@Composable
fun rememberSetupChecks(): List<SetupCheck> {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var asked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh++
        PhoneContacts.start(context)
    }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    val unusedStatus by produceState(initialValue = UnusedAppRestrictionsConstants.ERROR, refresh) {
        value = unusedAppRestrictionsStatus(context)
    }

    val openSettings: (Intent) -> Unit = { intent ->
        try {
            settingsLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("Setup", "No settings screen for ${intent.action}", e)
            settingsLauncher.launch(appDetails(context))
        }
    }
    // Ask once; if Android no longer shows the prompt, send the user to the app's settings instead.
    val requestPermission: (String) -> Unit = { permission ->
        if (permission in asked) {
            openSettings(appDetails(context))
        } else {
            asked = asked + permission
            permissionLauncher.launch(permission)
        }
    }

    return remember(refresh, unusedStatus, asked) { buildChecks(context, unusedStatus, requestPermission, openSettings) }
}

private fun buildChecks(
    context: Context,
    unusedStatus: Int,
    requestPermission: (String) -> Unit,
    openSettings: (Intent) -> Unit,
): List<SetupCheck> = buildList {
    val packageUri = "package:${context.packageName}".toUri()
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    val notificationsOk = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    add(
        SetupCheck("Notifications", "Shows incoming calls, missed calls and connection problems.", notificationsOk, true, "Allow") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                requestPermission(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        },
    )

    val statusHidden = Notifications.isStatusHidden(context)
    add(
        SetupCheck(
            "Hide the background notification",
            if (statusHidden) "Hidden. Calls, missed calls and connection problems still show."
            else "Android shows a notification while the app waits for calls. You can turn it off; calls, missed calls and connection problems still show.",
            statusHidden,
            false,
            "Hide",
        ) { openSettings(Notifications.statusSettingsIntent(context)) },
    )

    add(
        SetupCheck("Microphone", "Lets the other side hear you.", granted(Manifest.permission.RECORD_AUDIO), true, "Allow") {
            requestPermission(Manifest.permission.RECORD_AUDIO)
        },
    )

    val restricted = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted
    val exempt = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    add(
        SetupCheck(
            "Run in background",
            if (restricted) "Battery is set to Restricted for this app. Open app info → Battery → Unrestricted."
            else "Keeps the app connected so calls arrive while the screen is off.",
            exempt && !restricted,
            true,
            "Allow",
        ) {
            if (restricted) openSettings(appDetails(context))
            else openSettings(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri))
        },
    )

    if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
        add(
            SetupCheck(
                "Samsung: Never sleeping apps",
                "Settings → Battery → Background usage limits → Never sleeping apps → + → Aster Phone. " +
                    "Also check app info → Battery is Unrestricted. The app can't check this for you.",
                null,
                false,
                "Open app info",
            ) { openSettings(appDetails(context)) },
        )
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val fullScreenOk = context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        add(
            SetupCheck("Full-screen calls", "Shows the call screen over the lock screen.", fullScreenOk, true, "Allow") {
                openSettings(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri))
            },
        )
    }

    val paused = unusedStatus == UnusedAppRestrictionsConstants.API_30_BACKPORT ||
        unusedStatus == UnusedAppRestrictionsConstants.API_30 ||
        unusedStatus == UnusedAppRestrictionsConstants.API_31
    add(
        SetupCheck(
            "Never pause the app",
            "Stops Android from pausing the app when you haven't opened it for a while. Turn off \"Pause app activity if unused\".",
            if (unusedStatus == UnusedAppRestrictionsConstants.ERROR) null else !paused,
            true,
            "Open",
        ) {
            openSettings(IntentCompat.createManageUnusedAppRestrictionsIntent(context, context.packageName))
        },
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(
            SetupCheck("Bluetooth headsets", "Lets calls use a Bluetooth headset.", granted(Manifest.permission.BLUETOOTH_CONNECT), false, "Allow") {
                requestPermission(Manifest.permission.BLUETOOTH_CONNECT)
            },
        )
    }

    add(
        SetupCheck(
            "Contacts",
            "Shows contact names for calls and suggests contacts as you type a number. Contacts stay on the phone.",
            granted(Manifest.permission.READ_CONTACTS),
            false,
            "Allow",
        ) { requestPermission(Manifest.permission.READ_CONTACTS) },
    )
}

private fun appDetails(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

private suspend fun unusedAppRestrictionsStatus(context: Context): Int = suspendCancellableCoroutine { continuation ->
    val future = PackageManagerCompat.getUnusedAppRestrictionsStatus(context)
    future.addListener(
        {
            val status = runCatching { future.get() }.getOrDefault(UnusedAppRestrictionsConstants.ERROR)
            if (continuation.isActive) continuation.resume(status)
        },
        ContextCompat.getMainExecutor(context),
    )
}

/** What the phone must allow so calls arrive while it sleeps. */
@Composable
fun SetupScreen(checks: List<SetupCheck>, onBack: () -> Unit) = SubPage("Call readiness", onBack) {
    val todo = checks.filter { it.needsAction }
    val advised = checks.filter { !it.needsAction && it.ok != true }
    val done = checks.filter { it.ok == true }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp + LocalDockSpace.current)) {
        item {
            val required = checks.filter { it.required && it.ok != null }
            GroupRow(0, 1) {
                ReadinessHead(
                    done = required.count { it.ok == true },
                    of = required.size,
                    text = if (todo.isEmpty()) "All set. Calls can arrive while the phone sleeps."
                    else "${todo.size} ${if (todo.size == 1) "step needs" else "steps need"} attention so calls arrive while the phone sleeps.",
                )
            }
        }
        checkGroup("Needs attention", todo)
        checkGroup("Recommended", advised)
        checkGroup("Done", done)
    }
}

/** How far the required steps are: a bar with one piece for each of them. */
@Composable
private fun ReadinessHead(done: Int, of: Int, text: String) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(if (done == of) "Ready for calls" else "$done of $of steps done", style = MaterialTheme.typography.titleLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(of) { step ->
                val color by animateColorAsState(if (step < done) okColor else extras.keyPressed, tween(300), label = "step")
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(color))
            }
        }
    }
}

/** A titled group of checks, or nothing when there are none. */
private fun LazyListScope.checkGroup(title: String, checks: List<SetupCheck>) {
    if (checks.isEmpty()) return
    item { GroupRow(0, checks.size + 1) { CardTitle(title) } }
    itemsIndexed(checks) { index, check -> GroupRow(index + 1, checks.size + 1) { CheckRow(check) } }
}

/** One check. A finished one is only its title; the others say what they are for and offer the step to take. */
@Composable
private fun CheckRow(check: SetupCheck) {
    val done = check.ok == true
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        val (icon, tint, description) = when {
            done -> Triple(Icons.Filled.Check, okColor, "Done")
            check.needsAction -> Triple(Icons.Filled.Warning, MaterialTheme.colorScheme.error, "Needs action")
            else -> Triple(Icons.Outlined.Info, MaterialTheme.colorScheme.onSurfaceVariant, if (check.ok == null) "Check yourself" else "Optional")
        }
        Box(Modifier.width(LEADING), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).align(if (done) Alignment.CenterVertically else Alignment.Top)) {
            Text(check.title, style = MaterialTheme.typography.titleMedium)
            if (!done) {
                Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                if (check.needsAction) PrimaryButton(check.actionLabel, check.action)
                else SecondaryButton(check.actionLabel, check.action)
            }
        }
    }
}
