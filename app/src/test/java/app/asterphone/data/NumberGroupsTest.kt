package app.asterphone.data

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class NumberGroupsTest {
    @Test
    fun phoneNumbersAreGroupedAsTheirCountryWritesThem() {
        assertEquals("202 555 0143", grouped("2025550143", "us"))
        assertEquals("+44 20 7946 0018", grouped("+442079460018", "US"))
        assertEquals("020 7946 0999", grouped("02079460999", "GB"))
    }

    @Test
    fun everythingElseStaysAsTyped() {
        listOf("", "+", "501", "*97#", "600,,12", "*4312025550143", "sip.user").forEach { assertEquals(it, grouped(it, "US")) }
    }

    @Test
    fun anUnknownCountryDoesNotBreakTheNumber() {
        assertEquals("2025550143", grouped("2025550143", "").replace(" ", ""))
    }
}
