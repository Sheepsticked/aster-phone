package app.asterphone.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val RELEASES_URL = "https://github.com/Sheepsticked/aster-phone/releases"

/** Opens [intent], or says that this phone has nothing for it. */
fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w("SystemScreens", "No screen for ${intent.action}", e)
        Toast.makeText(this, "This phone has no app for that", Toast.LENGTH_SHORT).show()
    }
}

fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

/** Opens Android's list of ringtones; [onPicked] gets the sound's address, or null for the phone's own ringtone. */
@Composable
fun rememberRingtonePicker(current: String?, onPicked: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val picked = IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            onPicked(picked?.takeIf { it != Settings.System.DEFAULT_RINGTONE_URI }?.toString())
        }
    }
    return {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Ringtone")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_RINGTONE_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.toUri() ?: Settings.System.DEFAULT_RINGTONE_URI)
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("SystemScreens", "No ringtone picker", e)
            Toast.makeText(context, "This phone has no app for that", Toast.LENGTH_SHORT).show()
        }
    }
}

/** The name of the ringtone at [uri], or null while it is looked up and for the phone's own ringtone. */
@Composable
fun rememberRingtoneName(uri: String?): State<String?> {
    val context = LocalContext.current
    return produceState<String?>(null, uri) {
        value = uri?.let {
            withContext(Dispatchers.IO) {
                try {
                    RingtoneManager.getRingtone(context, it.toUri())?.getTitle(context)
                } catch (_: RuntimeException) {
                    null
                }
            }
        }
    }
}
