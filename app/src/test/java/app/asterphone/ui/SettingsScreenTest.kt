package app.asterphone.ui

import android.app.Application
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import app.asterphone.data.AsterPanelData
import app.asterphone.data.AsterReach
import app.asterphone.data.AsterServers
import app.asterphone.data.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w384dp-h832dp", application = Application::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val asked = mutableListOf<Any?>()

    private fun show(state: SettingsState = Samples.settings) =
        compose.setContent { AsterPhoneTheme { SettingsScreen(state, Samples.settingsActions(asked)) } }

    private fun tap(text: String) {
        compose.onNodeWithTag("settings").performScrollToNode(hasAnyDescendant(hasText(text)))
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    @Test
    fun eachRowOpensWhatItNames() {
        show()
        listOf("Manage accounts", "Call readiness", "Ringtone", "Notifications", "Add Aster panel", "Contact names").forEach(::tap)
        assertEquals(listOf(Page.Accounts, Page.Readiness, "ringtone", "notifications", "new panel", "contacts"), asked)
    }

    @Test
    fun listsEveryAccountWithItsStatusAndOpensItsSettings() {
        show()
        compose.onNodeWithText("Office · 501").assertExists()
        compose.onNodeWithText("Not registered").assertExists()
        tap("GSM line · 502")
        assertEquals(listOf<Any?>("a2"), asked)
    }

    @Test
    fun saysWhenThePhoneIsReadyForCalls() {
        show(Samples.settings.copy(checks = Samples.checks.filter { !it.needsAction }))
        compose.onNodeWithText("All set to receive calls").assertExists()
    }

    @Test
    fun theThemeIsChosenInPlace() {
        show()
        tap("Dark")
        tap("Light")
        assertEquals(listOf<Any?>(ThemeChoice.Dark, ThemeChoice.Light), asked)
    }

    @Test
    fun aSwitchRowIsTheSwitch() {
        show()
        tap("Vibrate")
        tap("Detailed SIP log")
        compose.onNodeWithTag("detailed-log").assertIsOff()
        assertEquals(listOf<Any?>(false, true), asked)
    }

    @Test
    fun anAsterServerSaysHowItStandsAndOpensItsAddress() {
        val server = AsterServers.build(Samples.accounts.map { it.account }, AsterPanelData()).single().copy(reach = AsterReach.Aster)
        show(Samples.settings.copy(servers = listOf(server)))
        tap("Aster · 192.0.2.10")
        assertEquals(listOf<Any?>(server.key), asked)
    }

    @Test
    fun clearingTheHistoryAsksFirst() {
        show()
        tap("Clear call history")
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<Any?>(), asked)
        tap("Clear call history")
        compose.onNodeWithText("Clear").performClick()
        assertEquals(listOf<Any?>("clear"), asked)
    }

    @Test
    fun theBarHasFourTabs() {
        val chosen = mutableListOf<Tab>()
        compose.setContent { AsterPhoneTheme { AppNavigationBar(Tab.Dial, { chosen += it }, settingsNeedAttention = true) } }
        compose.onNodeWithText("Keypad").assertIsSelected()
        compose.onNodeWithText("Recents").performClick()
        compose.onNodeWithText("Aster").performClick()
        compose.onNodeWithText("Settings").performClick()
        assertEquals(listOf(Tab.Recents, Tab.Aster, Tab.Settings), chosen)
    }
}
