package app.asterphone.sip

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONException
import org.json.JSONObject

/** What the app knows about a call that the SIP library's call log doesn't keep. */
internal data class CallNote(
    val accountId: String? = null,
    val accountLabel: String = "",
    /** The number an incoming call was forwarded from. */
    val forwardedFrom: String? = null,
    /** Pauses and tones sent after the number was answered, such as ",,12". */
    val tones: String = "",
    /** The app turned the caller away because it was busy with other calls. */
    val busy: Boolean = false,
    /** Part of another call in the log, so not shown on its own. */
    val hidden: Boolean = false,
) {
    fun encode(): String = JSONObject()
        .putOpt("account", accountId)
        .put("label", accountLabel)
        .putOpt("forwarded", forwardedFrom)
        .put("tones", tones)
        .put("busy", busy)
        .put("hidden", hidden)
        .toString()

    companion object {
        fun decode(json: String): CallNote? = try {
            val o = JSONObject(json)
            CallNote(
                accountId = o.optString("account").ifEmpty { null },
                accountLabel = o.optString("label"),
                forwardedFrom = o.optString("forwarded").ifEmpty { null },
                tones = o.optString("tones"),
                busy = o.optBoolean("busy"),
                hidden = o.optBoolean("hidden"),
            )
        } catch (_: JSONException) {
            null
        }
    }
}

/** Keeps a [CallNote] for each call, by its SIP Call-ID. */
internal class CallNotes(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("call_notes", Context.MODE_PRIVATE))

    private val notes: MutableMap<String, CallNote> =
        prefs.all.mapNotNull { (id, json) -> (json as? String)?.let(CallNote::decode)?.let { id to it } }.toMap(mutableMapOf())

    operator fun get(callId: String?): CallNote? = notes[callId]

    operator fun set(callId: String, note: CallNote) {
        if (notes[callId] == note) return
        notes[callId] = note
        prefs.edit { putString(callId, note.encode()) }
    }

    fun remove(callIds: Collection<String>) {
        notes -= callIds.toSet()
        prefs.edit { callIds.forEach(::remove) }
    }

    /** Once there are many notes, drops those of calls no longer in the log. */
    fun prune(logged: Set<String>) {
        if (notes.size <= MAX_NOTES) return
        val gone = notes.keys - logged
        notes -= gone
        prefs.edit { gone.forEach(::remove) }
    }

    private companion object {
        const val MAX_NOTES = 1000
    }
}
