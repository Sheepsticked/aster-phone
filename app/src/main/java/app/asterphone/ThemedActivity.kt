package app.asterphone

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.asterphone.data.ThemeSetting
import kotlinx.coroutines.launch

/** An activity in the theme chosen in the settings. Before Android 12 it applies the theme itself. */
abstract class ThemedActivity : ComponentActivity() {
    private val applied = ThemeSetting.choice.value

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) ThemeSetting.override(applied)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            lifecycleScope.launch { ThemeSetting.choice.collect { if (it != applied) recreate() } }
        }
    }
}
