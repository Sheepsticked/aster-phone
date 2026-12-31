package app.asterphone.sip

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.MainThread
import androidx.core.content.edit
import androidx.core.net.toUri
import app.asterphone.BuildConfig
import app.asterphone.Notifications
import app.asterphone.call.CallNotifications
import app.asterphone.data.PhoneContacts
import app.asterphone.data.SipAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.linphone.core.Account
import org.linphone.core.Address
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.CallLog
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.LogLevel
import org.linphone.core.Reason
import org.linphone.core.RegistrationState
import org.linphone.core.tools.AndroidPlatformHelper

enum class RegistrationStatus { Off, Connecting, Registered, Failed }

data class AccountState(val account: SipAccount, val status: RegistrationStatus, val detail: String = "")

enum class CallPhase { Ringing, Dialing, Connected, OnHold, Ended }

data class CallInfo(
    val name: String,
    val number: String,
    val accountLabel: String,
    val incoming: Boolean,
    val phase: CallPhase,
    /** [SystemClock.elapsedRealtime] when the call connected, or null before that. */
    val connectedAt: Long?,
    val muted: Boolean,
    val speaker: Boolean,
    /** Why the call ended, when it wasn't a normal hang-up. */
    val endReason: String? = null,
    /** The account the call goes through, and its extension, when known. */
    val accountId: String? = null,
    val accountExtension: String = "",
    /** The number an incoming call was forwarded from, when the network said so. */
    val forwardedFrom: String? = null,
    /** Pauses and tones to send once the call is answered, such as ",,12". */
    val tones: String = "",
)

/** How an incoming call ended when nobody answered it here, other than being missed while it rang. */
enum class CallOutcome { Busy, Declined, AnsweredElsewhere, DeclinedElsewhere }

data class HistoryEntry(
    val name: String,
    val number: String,
    val accountId: String?,
    val accountLabel: String,
    val incoming: Boolean,
    val missed: Boolean,
    val startMillis: Long,
    val durationSeconds: Int,
    val outcome: CallOutcome? = null,
    /** The number, or its contact's name, an incoming call was forwarded from. */
    val forwardedFrom: String? = null,
    /** Pauses and tones that were dialled after the number. */
    val tones: String = "",
    /** The call's SIP Call-ID, to find it in the log. */
    val callId: String? = null,
) {
    /** What to dial to repeat the call. */
    val dialString: String get() = number + tones
}

/** Owns the single Linphone Core. Call everything on the main thread, which is where the Core runs. */
object SipEngine {
    private const val MAX_HISTORY = 200
    private const val SETTINGS = "settings"
    private const val KEY_DETAILED_LOG = "detailed_sip_log"
    private const val KEY_DIAL_ACCOUNT = "dial_account"
    private const val KEY_MISSED_SEEN = "missed_seen"
    private const val KEY_RINGTONE = "ringtone"
    private const val KEY_VIBRATE = "vibrate"
    private val AUDIO_CODECS = setOf("PCMU", "PCMA", "telephone-event")
    private val FINISHED = setOf(Call.State.End, Call.State.Error, Call.State.Released)
    private val RINGING = setOf(Call.State.IncomingReceived, Call.State.IncomingEarlyMedia)
    // A call the far end put on hold can still be put on hold here.
    internal val HOLDABLE = setOf(Call.State.StreamsRunning, Call.State.PausedByRemote)
    private const val PAUSED_RETRY_MILLIS = 60 * 60 * 1000L
    // Above the two calls the app handles, so that further callers reach turnAway instead of being refused unseen.
    private const val MAX_CALLS = 4
    private const val PAUSE_MILLIS = 2_000L
    private const val TONE_MILLIS = 400L
    private const val TRANSFER_GRACE_MILLIS = 1_000L
    private const val NETWORK_RECHECK_MILLIS = 30_000L

    // Only ever the application context, which lives as long as the process.
    @SuppressLint("StaticFieldLeak")
    private lateinit var context: Context
    private lateinit var core: Core
    private var applied: List<SipAccount>? = null
    private val linked = mutableMapOf<String, Account>()
    private val failures = mutableMapOf<String, String>()
    // Accounts whose password the server refused. They stop registering until something may have changed,
    // because retrying every minute keeps the phone awake for nothing.
    private val paused = mutableSetOf<String>()
    // Accounts the server has accepted and not refused or lost since.
    private val accepted = mutableSetOf<String>()
    private val handler = Handler(Looper.getMainLooper())
    private val retryPaused = Runnable { resumePaused() }
    private val recheckNetwork = Runnable { recoverNetwork() }
    // Calls in progress by [idOf], in the order they began, tracked from callbacks so they are known
    // before the Core lists them. A released call is removed.
    private val calls = LinkedHashMap<Long, Call>()
    // The call the user is dealing with; any other call is waiting or on hold.
    private var focusedId: Long? = null
    private val connectedAt = mutableMapOf<Long, Long>()
    // Calls that came in during another call, for which the SIP library only beeps while that call is talking.
    private val quiet = mutableSetOf<Long>()
    // The SIP Call-ID last seen for each call; it changes when the far end redirects the call.
    private val sipIds = mutableMapOf<Long, String>()
    private val tones = mutableMapOf<Long, String>()
    private lateinit var notes: CallNotes
    private var telecom: TelecomCalls? = null
    private lateinit var ringer: WaitingRinger

    private val _accounts = MutableStateFlow<List<AccountState>>(emptyList())
    val accounts: StateFlow<List<AccountState>> = _accounts.asStateFlow()

    // The call the call screen shows.
    private val _call = MutableStateFlow<CallInfo?>(null)
    val call: StateFlow<CallInfo?> = _call.asStateFlow()

    // A second call next to the shown one: ringing while the user is in a call, or on hold.
    private val _otherCall = MutableStateFlow<CallInfo?>(null)
    val otherCall: StateFlow<CallInfo?> = _otherCall.asStateFlow()

    // Kept after the call is released, so the call screen can still show how it ended.
    private val _ended = MutableStateFlow<CallInfo?>(null)
    val ended: StateFlow<CallInfo?> = _ended.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    // The account the dialer calls through, remembered across restarts.
    private val _dialAccount = MutableStateFlow<String?>(null)
    val dialAccount: StateFlow<String?> = _dialAccount.asStateFlow()

    /** When the list of calls was last looked at; calls missed since then are new. */
    private val _missedSeen = MutableStateFlow(0L)
    val missedSeen: StateFlow<Long> = _missedSeen.asStateFlow()

    /** The address of the sound that rings for calls, or null for the phone's own ringtone. */
    private val _ringtone = MutableStateFlow<String?>(null)
    val ringtone: StateFlow<String?> = _ringtone.asStateFlow()

    private val _vibrate = MutableStateFlow(true)
    val vibrate: StateFlow<Boolean> = _vibrate.asStateFlow()

    // Writes every SIP message to the system log, for troubleshooting over adb.
    private val _detailedLog = MutableStateFlow(false)
    val detailedLog: StateFlow<Boolean> = _detailedLog.asStateFlow()

    @MainThread
    fun start(appContext: Context) {
        if (::core.isInitialized) return
        context = appContext.applicationContext
        val factory = Factory.instance()
        factory.setLoggerDomain("Linphone")
        factory.enableLogcatLogs(true)
        _detailedLog.value = BuildConfig.DEBUG || settings().getBoolean(KEY_DETAILED_LOG, false)
        _dialAccount.value = settings().getString(KEY_DIAL_ACCOUNT, null)
        // Calls from before the first start with this setting don't count as new.
        if (settings().contains(KEY_MISSED_SEEN)) _missedSeen.value = settings().getLong(KEY_MISSED_SEEN, 0L) else markMissedSeen()
        applyLogLevel()
        // With no config file the Core keeps its database, including call history, in the app's files directory.
        core = factory.createCore(null, null, context)
        configure(core)
        telecom = TelecomCalls.create(context)
        ringer = WaitingRinger(context)
        // Telecom takes audio focus for its calls, so the SIP library must not compete for it.
        if (telecom != null) core.config.setBool("audio", "android_disable_audio_focus_requests", true)
        applyRinging(settings().getString(KEY_RINGTONE, null)?.takeIf(::canPlay), settings().getBoolean(KEY_VIBRATE, true))
        notes = CallNotes(context)
        core.addListener(listener)
        core.start()
        notes.prune(core.callLogs.mapNotNull { it.callId }.toSet())
        loadHistory()
        NetworkWatcher(context, ::onNetworkChanged).start()
    }

    /**
     * The SIP library only reconnects when the network type changes, which misses Wi-Fi to Wi-Fi moves and
     * any change under a VPN. Reconnect on every address change so the server learns the new address at once.
     */
    private fun onNetworkChanged(moved: Boolean) {
        if (linked.isEmpty()) return
        if (moved) {
            resumePaused()
            if (core.callsNb == 0) {
                // Rebuilds the SIP sockets on the new network and registers again from there.
                core.isNetworkReachable = false
                core.isNetworkReachable = true
            } else {
                core.refreshRegisters()
            }
        }
        recoverNetwork()
    }

    /**
     * Linphone's Android helper can mark the network down after one failed background check and never look again
     * while the network stays the same. While it thinks the network is down, ask it to look again now and every 30 s.
     */
    private fun recoverNetwork() {
        handler.removeCallbacks(recheckNetwork)
        if (linked.isEmpty() || core.isNetworkReachable) return
        if (AndroidPlatformHelper.isReady()) AndroidPlatformHelper.instance().updateNetworkReachability()
        handler.postDelayed(recheckNetwork, NETWORK_RECHECK_MILLIS)
    }

    private fun configure(core: Core) {
        core.setUserAgent("AsterPhone", BuildConfig.VERSION_NAME)
        core.isAutoIterateEnabled = true
        // No client keepalives: on a LAN or VPN nothing in between needs them, and each one wakes the phone.
        core.isKeepAliveEnabled = false
        core.isPushNotificationEnabled = false
        core.isVideoCaptureEnabled = false
        core.isVideoDisplayEnabled = false
        core.isIpv6Enabled = false
        core.isNativeRingingEnabled = true
        core.setMaxCalls(MAX_CALLS)
        core.setUseRfc2833ForDtmf(true)
        core.setUseInfoForDtmf(false)
        // Random local ports for UDP and TCP; TLS is not used.
        val transports = core.transports
        transports.udpPort = -1
        transports.tcpPort = -1
        transports.tlsPort = 0
        core.setTransports(transports)
        // G.711 only: GSM gateway audio is narrowband, so Asterisk never has to transcode.
        for (payload in core.audioPayloadTypes) payload.enable(payload.mimeType in AUDIO_CODECS)
    }

    /** Replaces the Core's accounts with [list]; does nothing if the list is unchanged. */
    @MainThread
    fun applyAccounts(list: List<SipAccount>) {
        if (!::core.isInitialized || list == applied) return
        applied = list
        core.clearAccounts()
        core.clearAllAuthInfo()
        linked.clear()
        failures.clear()
        paused.clear()
        accepted.clear()
        val factory = Factory.instance()
        for (account in list.filter { it.enabled }) {
            val identity = factory.createAddress(account.identityUri())
            val server = factory.createAddress(account.serverUri())
            if (identity == null || server == null) {
                failures[account.id] = "Invalid server or username"
                continue
            }
            val params = core.createAccountParams()
            params.setIdentityAddress(identity)
            params.setServerAddress(server)
            params.isOutboundProxyEnabled = true
            params.isRegisterEnabled = true
            params.expires = account.expirySeconds
            params.isPublishEnabled = false
            params.pushNotificationAllowed = false
            params.remotePushNotificationAllowed = false
            core.addAuthInfo(factory.createAuthInfo(account.username, null, account.password, null, null, identity.domain))
            val linphoneAccount = core.createAccount(params)
            core.addAccount(linphoneAccount)
            linked[account.id] = linphoneAccount
        }
        core.defaultAccount = linked.values.firstOrNull()
        publishAccounts()
        loadHistory()
        syncKeepAlive()
        recoverNetwork()
    }

    /** Shows names from the phone's contacts, which load after the Core starts and can change at any time. */
    @MainThread
    fun onContactsChanged() {
        if (!::core.isInitialized) return
        loadHistory()
        publishCall()
    }

    @MainThread
    fun markMissedSeen() {
        val now = System.currentTimeMillis()
        settings().edit { putLong(KEY_MISSED_SEEN, now) }
        _missedSeen.value = now
    }

    fun setDialAccount(id: String) {
        settings().edit { putString(KEY_DIAL_ACCOUNT, id) }
        _dialAccount.value = id
    }

    /** Rings with the sound at [uri], or with the phone's own ringtone; false when the app can't play that sound. */
    @MainThread
    fun setRingtone(uri: String?): Boolean {
        if (uri != null && !canPlay(uri)) return false
        settings().edit { putString(KEY_RINGTONE, uri) }
        applyRinging(uri, _vibrate.value)
        return true
    }

    @MainThread
    fun setVibrate(on: Boolean) {
        settings().edit { putBoolean(KEY_VIBRATE, on) }
        applyRinging(_ringtone.value, on)
    }

    private fun applyRinging(ringtone: String?, vibrate: Boolean) {
        _ringtone.value = ringtone
        _vibrate.value = vibrate
        core.ring = ringtone
        core.isVibrationOnIncomingCallEnabled = vibrate
    }

    /** A sound that was deleted or that the app may not read would leave calls silent. */
    private fun canPlay(uri: String): Boolean = try {
        context.contentResolver.openAssetFileDescriptor(uri.toUri(), "r")?.use { true } ?: false
    } catch (e: Exception) {
        Log.w("SipEngine", "Can't open the ringtone", e)
        false
    }

    /** Takes one call out of the history. */
    @MainThread
    fun deleteCall(entry: HistoryEntry) = deleteCalls { log ->
        if (entry.callId.isNullOrEmpty()) log.callId.isNullOrEmpty() && log.startDate * 1000 == entry.startMillis else log.callId == entry.callId
    }

    /** Takes every call out of the history, or only the missed ones. */
    @MainThread
    fun clearHistory(missedOnly: Boolean) = deleteCalls { !missedOnly || isMissed(it) }

    /** Removes the logged calls that [match], with what the app keeps about them. A call in progress stays. */
    private fun deleteCalls(match: (CallLog) -> Boolean) {
        val open = calls.values.mapNotNull { it.callLog.callId }.toSet()
        val logs = core.callLogs
        val gone = logs.filter { it.callId !in open && match(it) }
        // The logs can't be read once they are removed.
        val callIds = gone.mapNotNull { log -> log.callId?.takeIf { it.isNotEmpty() } }
        if (gone.size == logs.size) core.clearCallLogs() else gone.forEach(core::removeCallLog)
        notes.remove(callIds)
        callIds.forEach { Notifications.cancelMissed(context, it) }
        loadHistory()
    }

    private fun isMissed(log: CallLog): Boolean = log.status == Call.Status.Missed ||
        (log.dir == Call.Dir.Incoming && outcomeOf(log.status, notes[log.callId]?.busy == true) == CallOutcome.Busy)

    @MainThread
    fun setDetailedLog(on: Boolean) {
        settings().edit { putBoolean(KEY_DETAILED_LOG, on) }
        _detailedLog.value = on
        applyLogLevel()
    }

    private fun applyLogLevel() =
        Factory.instance().loggingService.setLogLevel(if (_detailedLog.value) LogLevel.Message else LogLevel.Warning)

    private fun settings() = context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE)

    /** Starts or stops the keep-alive service to match whether any account is enabled. */
    @MainThread
    fun syncKeepAlive() {
        val list = applied ?: return
        if (list.any { it.enabled }) KeepAliveService.start(context) else KeepAliveService.stop(context)
    }

    /** Sends REGISTER again for every account, including those paused after a refused password. */
    @MainThread
    fun refreshRegistrations() {
        if (!::core.isInitialized) return
        recoverNetwork()
        // Paused accounts register on their own once resumed.
        val resumed = paused.toSet()
        resumePaused()
        linked.filterKeys { it !in resumed }.values.forEach { it.refreshRegister() }
    }

    /** Stops registering [id] after the server refused its password; Linphone would otherwise retry every minute. */
    private fun pause(id: String, account: Account) {
        if (!paused.add(id)) return
        account.params = account.params.clone().apply { isRegisterEnabled = false }
        handler.removeCallbacks(retryPaused)
        handler.postDelayed(retryPaused, PAUSED_RETRY_MILLIS)
    }

    private fun resumePaused() {
        handler.removeCallbacks(retryPaused)
        if (paused.isEmpty()) return
        val ids = paused.toList()
        paused.clear()
        for (id in ids) {
            val account = linked[id] ?: continue
            account.params = account.params.clone().apply { isRegisterEnabled = true }
        }
    }

    /** Starts a call and returns null, or returns a message explaining why it couldn't start. */
    @MainThread
    fun dial(accountId: String, number: String): String? {
        val account = applied.orEmpty().firstOrNull { it.id == accountId } ?: return "Choose an account"
        val linphoneAccount = linked[accountId] ?: return "${account.label} is turned off"
        if (core.callsNb > 0) return "Already in a call"
        val uri = account.uriFor(number) ?: return "Enter a number"
        val address = Factory.instance().createAddress(uri) ?: return "Can't call $number"
        val params = core.createCallParams(null) ?: return "Can't start a call"
        params.account = linphoneAccount
        params.isVideoEnabled = false
        _ended.value = null
        val call = core.inviteAddressWithParams(address, params) ?: return "The call didn't start"
        follow(call)
        focusedId = idOf(call)
        SipAccount.tonesIn(number).takeIf { it.isNotEmpty() }?.let { tones[idOf(call)] = it }
        writeNote(call)
        publishCall()
        return null
    }

    /** Answers the ringing call. A call in progress goes on hold; the SIP library does that when the new one is accepted. */
    @MainThread
    fun answer() {
        val call = ringingCall() ?: return
        focusedId = idOf(call)
        // Keeps the waiting ringer off while the other call pauses before this one connects.
        quiet -= idOf(call)
        val params = core.createCallParams(call)
        params?.isVideoEnabled = false
        call.acceptWithParams(params)
        publishCall()
    }

    /** Ends the shown call and answers the one waiting. */
    @MainThread
    fun hangUpAndAnswer() {
        val ringing = ringingCall() ?: return
        quiet -= idOf(ringing)
        shownCall()?.takeIf { it !== ringing && idOf(it) != idOf(ringing) }?.terminate()
        answer()
    }

    @MainThread
    fun decline() {
        ringingCall()?.decline(Reason.Declined)
    }

    /** Ends the shown call; a call waiting or on hold stays. */
    @MainThread
    fun hangUp() {
        val call = shownCall() ?: return
        if (call.state in RINGING) call.decline(Reason.Declined) else call.terminate()
    }

    /** Puts the shown call on hold and takes the held one off hold. */
    @MainThread
    fun swap() {
        val other = otherCallNow() ?: return
        if (other.state != Call.State.Paused) return
        focusedId = idOf(other)
        // Resuming puts the call in progress on hold first, in the SIP library.
        other.resume()
        publishCall()
    }

    @MainThread
    fun setMuted(muted: Boolean) {
        shownCall()?.microphoneMuted = muted
        publishCall()
    }

    /** Routes audio to the loudspeaker, or back to a headset or the earpiece. */
    @MainThread
    fun setSpeaker(on: Boolean) {
        val call = shownCall() ?: return
        val preferred = if (on) {
            listOf(AudioDevice.Type.Speaker)
        } else {
            listOf(AudioDevice.Type.Bluetooth, AudioDevice.Type.Headset, AudioDevice.Type.Headphones, AudioDevice.Type.Earpiece)
        }
        val device = preferred.firstNotNullOfOrNull { type ->
            core.audioDevices.firstOrNull { it.type == type && it.hasCapability(AudioDevice.Capabilities.CapabilityPlay) }
        }
        if (device != null) call.outputAudioDevice = device
        publishCall()
    }

    /**
     * The call in progress as it is right now, which can be ahead of [call] inside a state change. The call service
     * asks while the first call arrives, before this object follows it, so fall back to the Core's own list.
     */
    @MainThread
    fun currentCall(): CallInfo? {
        if (!::core.isInitialized) return null
        return (shownCall() ?: core.calls.firstOrNull { it.state !in FINISHED })?.let { describe(it) }
    }

    /** Puts the shown call on hold, or takes it off hold; taking it off hold puts any other call on hold. */
    @MainThread
    fun setHeld(held: Boolean) {
        val call = shownCall() ?: return
        if (held && call.state in HOLDABLE) call.pause()
        if (!held && call.state == Call.State.Paused) call.resume()
    }

    @MainThread
    fun sendDtmf(digit: Char) {
        shownCall()?.sendDtmf(digit)
    }

    private val listener = object : CoreListenerStub() {
        override fun onAccountRegistrationStateChanged(core: Core, account: Account, state: RegistrationState?, message: String) {
            val id = idOf(account) ?: return
            when (state) {
                RegistrationState.Ok -> accepted += id
                RegistrationState.Refreshing -> Unit
                else -> accepted -= id
            }
            when {
                state == RegistrationState.Failed -> {
                    failures[id] = describeFailure(account, message)
                    if (account.error == Reason.Unauthorized) pause(id, account)
                }
                // Keep showing why a paused account isn't registered.
                id !in paused -> failures.remove(id)
            }
            publishAccounts()
        }

        override fun onCallStateChanged(core: Core, call: Call, state: Call.State?, message: String) {
            val id = idOf(call)
            if (state == Call.State.IncomingReceived && id !in calls && turnAway(calls.values.map { phaseOf(it.state) })) {
                // Not followed, so neither Telecom nor the screen hears of it.
                val copy = isCopyOfRinging(call.remoteAddress, accountFor(call))
                writeNote(call, busy = !copy, hidden = copy)
                call.decline(Reason.Busy)
                if (!copy) notifyMissed(call)
                return
            }
            val followed = id in calls || (state != null && state !in FINISHED && follow(call))
            if (state != null && followed) telecom?.onCallState(call, state)
            if (followed) writeNote(call)
            when (state) {
                Call.State.IncomingReceived -> {
                    // The SIP library rings only for a call that comes when there is no other.
                    if (core.callsNb > 1) quiet += id
                    if (calls.values.count { it.state !in FINISHED } == 1) _ended.value = null
                }
                Call.State.Connected -> {
                    connectedAt.getOrPut(id) { SystemClock.elapsedRealtime() }
                    tones[id]?.let { sendTones(id, it) }
                    endTransferred(call)
                }
                // A call the user brings back, or one Telecom resumes, becomes the one shown.
                Call.State.Resuming, Call.State.StreamsRunning -> if (followed) focusedId = id
                Call.State.End, Call.State.Error -> if (followed && calls.values.none { it.state !in FINISHED }) {
                    _ended.value = describe(call)
                }
                Call.State.Released -> {
                    val note = notes[call.callLog.callId]
                    if (call.callLog.status == Call.Status.Missed && note?.busy != true && note?.hidden != true) notifyMissed(call)
                    forget(id)
                }
                else -> Unit
            }
            publishCall()
        }

        override fun onCallLogUpdated(core: Core, callLog: CallLog) {
            noteRefused(callLog)
            loadHistory()
        }

        override fun onNetworkReachable(core: Core, reachable: Boolean) {
            // A real outage usually ends with a network change the SIP library sees itself; this is the fallback.
            handler.removeCallbacks(recheckNetwork)
            if (!reachable) handler.postDelayed(recheckNetwork, NETWORK_RECHECK_MILLIS)
        }

        override fun onAudioDeviceChanged(core: Core, audioDevice: AudioDevice) = publishCall()
    }

    private fun publishAccounts() {
        _accounts.value = applied.orEmpty().map { account ->
            val linphoneAccount = linked[account.id]
            val status = when {
                !account.enabled -> RegistrationStatus.Off
                linphoneAccount == null || account.id in paused -> RegistrationStatus.Failed
                else -> when (linphoneAccount.state) {
                    RegistrationState.Ok -> RegistrationStatus.Registered
                    // The SIP library also calls the first tries refreshing when the server has yet to answer.
                    RegistrationState.Refreshing -> if (account.id in accepted) RegistrationStatus.Registered else RegistrationStatus.Connecting
                    RegistrationState.Failed -> RegistrationStatus.Failed
                    RegistrationState.Cleared -> RegistrationStatus.Off
                    else -> RegistrationStatus.Connecting
                }
            }
            val detail = if (status == RegistrationStatus.Failed) failures[account.id].orEmpty() else ""
            AccountState(account, status, detail)
        }
    }

    private fun publishCall() {
        // A released call gets no more callbacks, so one still listed here would stay on screen for good.
        calls.filterValues { it.state == Call.State.Released }.keys.forEach(::forget)
        val shown = shownCall()
        val info = shown?.let { describe(it) }
        val other = otherCallNow()?.let { describe(it) }
        _call.value = info
        _otherCall.value = other
        if (info == null || info.phase == CallPhase.Ended) {
            CallNotifications.cancelCall(context)
        } else {
            CallNotifications.showCall(context, info)
        }
        if (other?.phase == CallPhase.Ringing) CallNotifications.showWaiting(context, other) else CallNotifications.cancelWaiting(context)
        // The SIP library beeps in the earpiece for a call that comes during a call. Once no call is talking,
        // because it is on hold or has ended, ring like a first call.
        val quietRinging = calls.any { (id, call) -> id in quiet && call.state in RINGING }
        val talking = calls.values.any { phaseOf(it.state) == CallPhase.Connected || phaseOf(it.state) == CallPhase.Dialing }
        if (quietRinging && !talking) ringer.start(_ringtone.value, _vibrate.value) else ringer.stop()
    }

    private fun loadHistory() {
        val accounts = applied.orEmpty()
        // Until the log is read afresh, a redirected call can be in it twice under its last Call-ID.
        val logs = core.callLogs.filter { notes[it.callId]?.hidden != true }
            .distinctBy { log -> log.callId?.takeIf { it.isNotEmpty() } ?: log }
        _history.value = logs.sortedByDescending { it.startDate }.take(MAX_HISTORY).map { log ->
            val remote = log.remoteAddress
            val local = log.localAddress
            val note = notes[log.callId]
            val incoming = log.dir == Call.Dir.Incoming
            val account = if (note != null) {
                accounts.firstOrNull { it.id == note.accountId }
            } else {
                accountWithoutNote(accounts, local.username, local.domain, incoming)
            }
            val number = numberOf(remote)
            val outcome = if (incoming) outcomeOf(log.status, note?.busy == true) else null
            HistoryEntry(
                name = displayName(remote.displayName, number),
                number = number,
                accountId = account?.id,
                // A deleted account keeps the name it had.
                accountLabel = account?.label ?: note?.accountLabel.orEmpty(),
                incoming = incoming,
                missed = isMissed(log),
                startMillis = log.startDate * 1000,
                durationSeconds = log.duration,
                outcome = outcome,
                forwardedFrom = note?.forwardedFrom?.let { PhoneContacts.nameFor(it) ?: it },
                tones = note?.tones.orEmpty(),
                callId = log.callId,
            )
        }
    }

    /** Keeps what the call log lacks about [call]. A flag stays once set, and so does the account the call began with. */
    private fun writeNote(call: Call, busy: Boolean = false, hidden: Boolean = false) {
        val sipId = call.callLog.callId?.takeIf { it.isNotEmpty() } ?: return
        val id = idOf(call)
        val earlier = sipIds.put(id, sipId)?.takeIf { it != sipId }
        val old = notes[sipId] ?: notes[earlier]
        val account = if (old == null) accountFor(call) else null
        val base = old ?: CallNote(account?.id, account?.label.orEmpty(), forwardedNumber(call, account))
        // A call the far end transferred here goes on as another call, which nobody dialled.
        val note = base.copy(
            tones = tones[id] ?: base.tones,
            busy = base.busy || busy,
            hidden = base.hidden || hidden || call.transfererCall != null,
        )
        // The log has the call once for each number a redirect took it to; only the last one counts.
        if (earlier != null) notes[earlier] = base.copy(hidden = true)
        if (earlier == null && notes[sipId] == note) return
        notes[sipId] = note
        loadHistory()
    }

    /** Keeps a note of a call the SIP library refused by itself, as it does when the same caller is already ringing. */
    private fun noteRefused(log: CallLog) {
        val sipId = log.callId?.takeIf { it.isNotEmpty() } ?: return
        if (log.dir != Call.Dir.Incoming || log.status != Call.Status.EarlyAborted || notes[sipId] != null) return
        val account = accountWithoutNote(applied.orEmpty(), log.localAddress.username, log.localAddress.domain, incoming = true)
        val copy = isCopyOfRinging(log.remoteAddress, account)
        notes[sipId] = CallNote(account?.id, account?.label.orEmpty(), busy = !copy, hidden = copy)
    }

    /** Whether [caller] already rings on an account other than [account], as when a server rings several extensions at once. */
    private fun isCopyOfRinging(caller: Address, account: SipAccount?): Boolean {
        val number = numberOf(caller).ifEmpty { return false }
        return calls.values.any { it.state in RINGING && numberOf(it.remoteAddress) == number && accountFor(it)?.id != account?.id }
    }

    private fun notifyMissed(call: Call) {
        val info = describe(call)
        CallNotifications.showMissed(context, call.callLog.callId, info.name, info.accountLabel, info.forwardedFrom)
    }

    /** Sends [keys] one by one while the call lasts, waiting at each comma or semicolon and while the call is on hold. */
    private fun sendTones(id: Long, keys: String) {
        val call = calls[id]?.takeIf { it.state !in FINISHED } ?: return
        val key = keys.firstOrNull() ?: return
        val ready = call.state == Call.State.StreamsRunning
        val pause = key in SipAccount.PAUSES
        if (ready && !pause) call.sendDtmf(key)
        handler.postDelayed({ sendTones(id, if (ready) keys.drop(1) else keys) }, if (ready && pause) PAUSE_MILLIS else TONE_MILLIS)
    }

    /** Ends the call that was transferred to [call], in case the far end leaves that to this side. */
    private fun endTransferred(call: Call) {
        val from = call.transfererCall?.let(::idOf) ?: return
        // The far end is told first that the transfer worked.
        handler.postDelayed({ calls[from]?.takeIf { it.state !in FINISHED }?.terminate() }, TRANSFER_GRACE_MILLIS)
    }

    private fun phaseOf(state: Call.State?): CallPhase = when (state) {
        Call.State.IncomingReceived, Call.State.IncomingEarlyMedia, Call.State.PushIncomingReceived -> CallPhase.Ringing
        Call.State.Idle, Call.State.OutgoingInit, Call.State.OutgoingProgress,
        Call.State.OutgoingRinging, Call.State.OutgoingEarlyMedia -> CallPhase.Dialing
        Call.State.End, Call.State.Error, Call.State.Released -> CallPhase.Ended
        Call.State.Pausing, Call.State.Paused -> CallPhase.OnHold
        else -> CallPhase.Connected
    }

    private fun describe(call: Call): CallInfo {
        val remote = call.remoteAddress
        val number = numberOf(remote)
        val name = displayName(remote.displayName, number).ifEmpty { if (isWithheld(remote.username, remote.domain)) "Unknown" else remote.asStringUriOnly() }
        val phase = phaseOf(call.state)
        val account = accountFor(call)
        return CallInfo(
            name = name,
            number = number,
            accountLabel = account?.label.orEmpty(),
            incoming = call.dir == Call.Dir.Incoming,
            phase = phase,
            connectedAt = if (phase == CallPhase.Connected || phase == CallPhase.OnHold) connectedAt[idOf(call)] else null,
            muted = call.microphoneMuted,
            speaker = call.outputAudioDevice?.type == AudioDevice.Type.Speaker,
            endReason = if (phase == CallPhase.Ended) describeEnd(call) else null,
            accountId = account?.id,
            accountExtension = account?.username.orEmpty(),
            forwardedFrom = forwardedNumber(call, account)?.let { PhoneContacts.nameFor(it) ?: it },
            tones = tones[idOf(call)].orEmpty(),
        )
    }

    /** The caller's or called number, or an empty string when the caller withheld it. */
    private fun numberOf(address: Address): String =
        if (isWithheld(address.username, address.domain)) "" else address.username.orEmpty()

    private fun forwardedNumber(call: Call, account: SipAccount?): String? {
        if (call.dir != Call.Dir.Incoming) return null
        val number = call.diversionAddress?.username?.takeIf { it.isNotEmpty() }
            ?: historyInfoOrigin(call.remoteParams?.getCustomHeader("History-Info"))
            ?: return null
        // A forward to the same extension, such as a server's follow-me, says nothing new.
        return number.takeIf { it != account?.username && it != call.remoteAddress.username }
    }

    /** Starts following [call]; always true, for use in conditions. */
    private fun follow(call: Call): Boolean {
        calls.getOrPut(idOf(call)) { call }
        return true
    }

    // The SIP Call-ID is only set once the INVITE goes out, so calls are told apart by their native object.
    private fun idOf(call: Call): Long = call.nativePointer

    private fun forget(id: Long) {
        calls.remove(id)
        connectedAt.remove(id)
        quiet.remove(id)
        sipIds.remove(id)
        tones.remove(id)
        if (focusedId == id) focusedId = null
    }

    /** A reason for outgoing calls that didn't end with a normal hang-up; incoming calls end as the user chose. */
    private fun describeEnd(call: Call): String? {
        if (call.dir == Call.Dir.Incoming) return null
        val info = call.errorInfo
        // Asterisk ends answered calls with a Q.850 cause such as 16 (normal clearing); only SIP codes are shown.
        val sipCode = if (info.protocol.equals("SIP", ignoreCase = true)) info.protocolCode else 0
        return callEndText(call.reason, sipCode, info.phrase, answered = call.callLog.status == Call.Status.Success)
    }

    private fun accountFor(call: Call): SipAccount? {
        val accounts = applied.orEmpty()
        idOf(call.params.account)?.let { id -> return accounts.firstOrNull { it.id == id } }
        return matchAccount(accounts.filter { it.enabled }, call.toAddress.username, call.toAddress.domain)
    }

    private fun idOf(account: Account?): String? {
        if (account == null) return null
        linked.entries.firstOrNull { it.value === account }?.let { return it.key }
        val identity = account.params.identityAddress?.asStringUriOnly() ?: return null
        return linked.entries.firstOrNull { it.value.params.identityAddress?.asStringUriOnly() == identity }?.key
    }

    private fun describeFailure(account: Account, message: String): String {
        val info = account.errorInfo
        val sipCode = if (info.protocol.equals("SIP", ignoreCase = true)) info.protocolCode else 0
        return registrationFailureText(account.error, message, sipCode, info.phrase)
    }

    /** The contact's name for [number], else the name the caller sent, else the number. */
    internal fun displayName(sipName: String?, number: String): String =
        number.takeIf { it.isNotEmpty() }?.let(PhoneContacts::nameFor) ?: sipName?.takeIf { it.isNotBlank() } ?: number

    private fun pick(): CallPick<Long> {
        val pick = pickCalls(calls.keys.toList(), focusedId) { phaseOf(calls[it]?.state) }
        // Keep the choice, so a held call stays shown after the other call ends.
        if (pick.shown != null && phaseOf(calls[pick.shown]?.state) != CallPhase.Ended) focusedId = pick.shown
        return pick
    }

    private fun shownCall(): Call? = pick().shown?.let { calls[it] }

    private fun otherCallNow(): Call? = pick().other?.let { calls[it] }

    private fun ringingCall(): Call? = calls.values.firstOrNull { it.state in RINGING }
}

/** The call the call screen shows, and a second call waiting or on hold beside it. */
internal data class CallPick<T>(val shown: T?, val other: T?)

/**
 * Chooses which of [calls] the screen shows: the [focused] call while it lasts, else a call already answered,
 * else a ringing one. An ended call stays shown only when no other call is left.
 */
internal fun <T> pickCalls(calls: List<T>, focused: T?, phaseOf: (T) -> CallPhase): CallPick<T> {
    val open = calls.filter { phaseOf(it) != CallPhase.Ended }
    val shown = focused?.takeIf { it in open }
        ?: open.firstOrNull { phaseOf(it) != CallPhase.Ringing }
        ?: open.firstOrNull()
        ?: focused?.takeIf { it in calls }
        ?: calls.lastOrNull()
    return CallPick(shown, open.firstOrNull { it != shown })
}

/**
 * The number a call was forwarded from, read from a History-Info header that lists the targets it went to in turn:
 * the target just before the first one with a forwarding cause, or the only target listed, as Asterisk sends it.
 * A list without causes is plain routing, not forwarding.
 */
internal fun historyInfoOrigin(header: String?): String? {
    val targets = Regex("<([^>]*)>").findAll(header ?: return null).map { it.groupValues[1] }.toList()
    val forwarded = targets.indexOfFirst { Regex("[;?&]cause=", RegexOption.IGNORE_CASE).containsMatchIn(it) }
    val origin = when {
        forwarded > 0 -> targets[forwarded - 1]
        targets.size == 1 -> targets[0]
        else -> return null
    }
    return Regex("^(?:sips?|tel):([^@;?]+)").find(origin)?.groupValues?.get(1)
}

/**
 * The account a call was addressed to. A forwarded call can still be addressed to the number first dialled, so
 * when no username matches, the only account on that server is used, and failing that the only account.
 */
internal fun matchAccount(accounts: List<SipAccount>, user: String?, host: String?): SipAccount? =
    accounts.firstOrNull { it.username == user && it.host == host }
        ?: accounts.firstOrNull { it.username == user }
        ?: accounts.filter { it.host == host }.singleOrNull()
        ?: accounts.singleOrNull()

/**
 * The account of a logged call that has no note. Only a sure match counts: calls out carry the account's own address,
 * while calls in are often addressed to the phone's address, where the username alone has to do.
 */
internal fun accountWithoutNote(accounts: List<SipAccount>, user: String?, host: String?, incoming: Boolean): SipAccount? =
    accounts.firstOrNull { it.username == user && it.host == host }
        ?: if (incoming) accounts.filter { it.username == user }.singleOrNull() else null

/** How an incoming call ended when it was neither answered here nor simply missed, else null. */
internal fun outcomeOf(status: Call.Status?, busy: Boolean): CallOutcome? = when {
    // The SIP library logs a caller it refused by itself as aborted early.
    busy || status == Call.Status.EarlyAborted -> CallOutcome.Busy
    status == Call.Status.Declined -> CallOutcome.Declined
    status == Call.Status.AcceptedElsewhere -> CallOutcome.AnsweredElsewhere
    status == Call.Status.DeclinedElsewhere -> CallOutcome.DeclinedElsewhere
    else -> null
}

/** Whether a SIP address stands for a caller who hides their number. */
internal fun isWithheld(user: String?, host: String?): Boolean =
    user.equals("anonymous", ignoreCase = true) || host.equals("anonymous.invalid", ignoreCase = true)

/**
 * Whether a new incoming call should get busy instead of ringing: there is no room for it, or another call
 * is still ringing or being dialled, so it couldn't be answered by putting that call on hold.
 */
internal fun turnAway(others: List<CallPhase>): Boolean {
    val open = others.filter { it != CallPhase.Ended }
    return open.size >= 2 || open.any { it == CallPhase.Ringing || it == CallPhase.Dialing }
}
