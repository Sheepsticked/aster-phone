package app.asterphone.ui

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.asterphone.data.AccountStore
import app.asterphone.data.AsterPanelSettings
import app.asterphone.data.AsterProbes
import app.asterphone.data.AsterReach
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How the tabs, the pages over them and Back work together. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w384dp-h832dp", application = Application::class)
class AppRootTest {
    @get:Rule
    val compose = createComposeRule()

    private var requested by mutableStateOf<Destination?>(null)
    private lateinit var dispatcher: OnBackPressedDispatcher

    @Before
    fun show() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = AccountStore(app)
        val panel = AsterPanelSettings(app)
        val probes = AsterProbes(MainScope(), record = { _, _ -> }, probe = { AsterReach.NoAster })
        compose.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            AsterPhoneTheme { AppRoot(store, panel, probes, requested, onRequestHandled = { requested = null }, onOpenCall = {}) }
        }
    }

    private fun back() {
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun assertOnSettings() = compose.onNodeWithTag("readiness-row").assertIsDisplayed()

    @Test
    fun everySettingsPageOpensAndBackReturnsToSettings() {
        compose.onNodeWithText("Settings").performClick()
        listOf("accounts-row" to "No accounts yet", "readiness-row" to "Microphone").forEach { (row, text) ->
            compose.onNodeWithTag(row).performClick()
            compose.onNodeWithText(text).assertIsDisplayed()
            compose.onNodeWithTag(row).assertDoesNotExist()
            back()
            assertOnSettings()
        }
    }

    @Test
    fun asterIsATabOfItsOwn() {
        compose.onNodeWithText("Aster").performClick()
        compose.onNodeWithText("Add Aster panel").assertIsDisplayed().performClick()
        compose.onNodeWithText("Address").assertIsDisplayed()
        back()
        compose.onNodeWithText("Add Aster panel").assertIsDisplayed()
        compose.onNodeWithText("Keypad").performClick()
        compose.onNodeWithText("Keypad").assertIsSelected()
    }

    @Test
    fun theArrowOnAPageReturnsToSettings() {
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithTag("accounts-row").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertOnSettings()
    }

    @Test
    fun backFromAnEditPageReturnsToThePageItCameFrom() {
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithTag("accounts-row").performClick()
        compose.onNodeWithText("Add account").performClick()
        compose.onNodeWithText("New account").assertIsDisplayed()
        back()
        compose.onNodeWithText("Accounts").assertIsDisplayed()
        back()
        assertOnSettings()
    }

    @Test
    fun aNotificationOpensItsPlaceOverWhateverIsOpen() {
        requested = Destination(Tab.Settings, Page.Accounts)
        compose.onNodeWithText("Accounts").assertIsDisplayed()
        requested = Destination(Tab.Recents)
        compose.onNodeWithText("No calls yet").assertIsDisplayed()
        compose.onNodeWithText("Keypad").performClick()
        compose.onNodeWithText("Keypad").assertIsSelected()
    }

    @Test
    fun backOnATabIsLeftToTheSystem() {
        compose.runOnIdle { assertFalse(dispatcher.hasEnabledCallbacks()) }
    }
}
