package app.asterphone.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.MainThread
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeChoice { System, Light, Dark }

/** The theme chosen in the settings, kept across restarts. */
object ThemeSetting {
    private const val PREFS = "appearance"
    private const val KEY_THEME = "theme"

    private val _choice = MutableStateFlow(ThemeChoice.System)
    val choice: StateFlow<ThemeChoice> = _choice.asStateFlow()

    @MainThread
    fun start(context: Context) {
        val saved = prefs(context).getString(KEY_THEME, null)
        _choice.value = ThemeChoice.entries.firstOrNull { it.name == saved } ?: ThemeChoice.System
        if (_choice.value != ThemeChoice.System) tellAndroid(context)
    }

    @MainThread
    fun set(context: Context, choice: ThemeChoice) {
        prefs(context).edit { putString(KEY_THEME, choice.name) }
        _choice.value = choice
        tellAndroid(context)
    }

    /** From Android 12 on, the system draws the app's windows in the chosen theme from their first frame. */
    private fun tellAndroid(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
            when (_choice.value) {
                ThemeChoice.System -> UiModeManager.MODE_NIGHT_AUTO
                ThemeChoice.Light -> UiModeManager.MODE_NIGHT_NO
                ThemeChoice.Dark -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    /** What an activity has to override to show [choice], or null to follow the phone. */
    fun override(choice: ThemeChoice): Configuration? {
        val night = when (choice) {
            ThemeChoice.System -> return null
            ThemeChoice.Light -> Configuration.UI_MODE_NIGHT_NO
            ThemeChoice.Dark -> Configuration.UI_MODE_NIGHT_YES
        }
        // Zero leaves the phone's font size as it is.
        return Configuration().apply { fontScale = 0f; uiMode = night }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
