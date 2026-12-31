package app.asterphone.ui

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import android.view.textclassifier.TextClassifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import java.util.Locale

/** The country whose way of writing numbers the dialer follows: the mobile network's, else the phone's region. */
@Composable
fun rememberCountry(): String {
    val context = LocalContext.current
    return remember(context) {
        context.getSystemService(TelephonyManager::class.java)?.networkCountryIso?.takeIf { it.length == 2 } ?: Locale.getDefault().country
    }
}

/** Reads the phone number on the clipboard; null while there is none. Only calling it reads the text where Android can tell without. */
@Composable
fun rememberCopiedNumber(): (() -> String?)? {
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    var available by remember { mutableStateOf(false) }
    // Android only shows the clipboard to the window in use.
    val focused = LocalWindowInfo.current.isWindowFocused
    DisposableEffect(clipboard, focused) {
        val check = { available = focused && clipboard.holdsNumber(context) }
        val listener = ClipboardManager.OnPrimaryClipChangedListener { check() }
        check()
        clipboard.addPrimaryClipChangedListener(listener)
        onDispose { clipboard.removePrimaryClipChangedListener(listener) }
    }
    return if (available) ({ clipboard.text(context) }) else null
}

private fun ClipboardManager.text(context: Context): String? =
    primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()

private fun ClipboardManager.holdsNumber(context: Context): Boolean {
    val description = primaryClipDescription ?: return false
    // Newer versions tell the user about every read, so there the system's own guess at the content has to do.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return description.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE &&
            description.getConfidenceScore(TextClassifier.TYPE_PHONE) >= LIKELY
    }
    return text(context)?.let(::looksLikeNumber) == true
}

/** Whether [text] is a phone number and nothing else. */
internal fun looksLikeNumber(text: String): Boolean =
    text.length <= 30 && text.count { it.isDigit() } in 3..15 && text.trim().all { it.isDigit() || it in "+-() ./\u00A0" }

private const val LIKELY = 0.6f
