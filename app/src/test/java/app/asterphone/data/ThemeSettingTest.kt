package app.asterphone.data

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ThemeSettingTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @After
    fun reset() = ThemeSetting.set(context, ThemeChoice.System)

    @Test
    fun theChoiceIsKept() {
        ThemeSetting.set(context, ThemeChoice.Dark)
        ThemeSetting.start(context)
        assertEquals(ThemeChoice.Dark, ThemeSetting.choice.value)
    }

    @Test
    fun onlyAChosenThemeOverridesThePhone() {
        assertNull(ThemeSetting.override(ThemeChoice.System))
        val dark = context.createConfigurationContext(ThemeSetting.override(ThemeChoice.Dark)!!).resources.configuration
        assertEquals(Configuration.UI_MODE_NIGHT_YES, dark.uiMode and Configuration.UI_MODE_NIGHT_MASK)
        assertEquals(context.resources.configuration.fontScale, dark.fontScale, 0f)
    }
}
