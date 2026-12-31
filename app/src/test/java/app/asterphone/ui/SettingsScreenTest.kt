package app.asterphone.ui

import android.app.Application
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

    private val opened = mutableListOf<Page>()
    private var detailedLog: Boolean? = null

    private val edited = mutableListOf<String>()

    private fun show(checks: List<SetupCheck> = Samples.checks) = compose.setContent {
        AsterPhoneTheme {
            SettingsScreen(Samples.accounts, checks, detailedLog = false, onDetailedLog = { detailedLog = it }, onOpen = { opened += it }, onEditAccount = { edited += it })
        }
    }

    @Test
    fun eachRowOpensItsPage() {
        show()
        listOf("Manage accounts", "Call readiness").forEach { compose.onNodeWithText(it).performClick() }
        assertEquals(listOf(Page.Accounts, Page.Readiness), opened)
    }

    @Test
    fun listsEveryAccountWithItsStatusAndOpensItsSettings() {
        show()
        compose.onNodeWithText("Office · 501").assertExists()
        compose.onNodeWithText("Not registered").assertExists()
        compose.onNodeWithText("GSM line · 502").performClick()
        assertEquals(listOf("a2"), edited)
    }

    @Test
    fun saysWhenThePhoneIsReadyForCalls() {
        show(Samples.checks.filter { !it.needsAction })
        compose.onNodeWithText("All set to receive calls").assertExists()
    }

    @Test
    fun theWholeLogRowIsASwitch() {
        show()
        compose.onNodeWithTag("detailed-log").assertIsOff().performClick()
        assertEquals(true, detailedLog)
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
