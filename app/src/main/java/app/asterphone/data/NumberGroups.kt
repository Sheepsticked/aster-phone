package app.asterphone.data

import android.telephony.PhoneNumberUtils

private const val SHORTEST_GROUPED = 7

/**
 * Where a gap makes [number] easier to read, as positions in it, following how numbers are written in [country] (an ISO code).
 * Empty for extensions, feature codes and anything else that is not a plain phone number.
 */
fun numberGaps(number: String, country: String): List<Int> {
    val digits = number.removePrefix("+")
    if (digits.length < SHORTEST_GROUPED || !digits.all { it in '0'..'9' }) return emptyList()
    val written = PhoneNumberUtils.formatNumber(number, country.uppercase()) ?: return emptyList()
    val gaps = mutableListOf<Int>()
    var at = 0
    var apart = false
    for (char in written) {
        when {
            at < number.length && char == number[at] -> {
                if (apart && at > 0) gaps += at
                apart = false
                at++
            }
            char.isDigit() -> return emptyList()
            else -> apart = true
        }
    }
    return if (at == number.length) gaps else emptyList()
}

/** [number] with a space at each of its [numberGaps]. */
fun grouped(number: String, country: String): String =
    numberGaps(number, country).foldRight(StringBuilder(number)) { at, text -> text.insert(at, ' ') }.toString()
