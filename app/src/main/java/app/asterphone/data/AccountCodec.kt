package app.asterphone.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Converts the account list to and from JSON. Passwords pass through [seal] and [open] so they are never stored in plain text. */
object AccountCodec {

    /**
     * [previous] is the stored list this one replaces. An unchanged password keeps its sealed form from there, so one
     * that can't be opened at the moment, and reads as empty, isn't lost.
     */
    fun encode(accounts: List<SipAccount>, previous: String? = null, open: (String) -> String = { "" }, seal: (String) -> String): String {
        val array = JSONArray()
        val sealed = sealedPasswords(previous)
        for (a in accounts) {
            array.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("username", a.username)
                    .put("password", sealed[a.id]?.takeIf { a.password.isEmpty() || open(it) == a.password } ?: seal(a.password))
                    .put("host", a.host)
                    .put("port", a.port)
                    .put("transport", a.transport.name)
                    .put("expiry", a.expirySeconds)
                    .put("enabled", a.enabled),
            )
        }
        return array.toString()
    }

    private fun sealedPasswords(json: String?): Map<String, String> {
        val array = try {
            JSONArray(json ?: return emptyMap())
        } catch (_: JSONException) {
            return emptyMap()
        }
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            .associate { it.optString("id") to it.optString("password") }
            .filterValues { it.isNotEmpty() }
    }

    /** Returns the stored accounts; entries that can't be read are skipped. */
    fun decode(json: String, open: (String) -> String): List<SipAccount> {
        val array = try {
            JSONArray(json)
        } catch (e: JSONException) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (id.isEmpty()) return@mapNotNull null
            SipAccount(
                id = id,
                name = o.optString("name"),
                username = o.optString("username"),
                password = open(o.optString("password")),
                host = o.optString("host"),
                port = o.optInt("port", SipAccount.DEFAULT_PORT),
                transport = SipTransport.entries.firstOrNull { it.name == o.optString("transport") } ?: SipTransport.UDP,
                expirySeconds = o.optInt("expiry", SipAccount.DEFAULT_EXPIRY),
                enabled = o.optBoolean("enabled", true),
            )
        }
    }
}
