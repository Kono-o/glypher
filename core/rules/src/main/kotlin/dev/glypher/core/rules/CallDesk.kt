package dev.glypher.core.rules

/**
 * Keeps track of calls from two directions: the phone itself (telephony) and apps such as WhatsApp or
 * Discord, whose calls only show up as notifications. Together they are one thing: "it rings", "a call
 * is on", and from whom.
 *
 * Not thread-safe; everything arrives on the main thread. Names live here only while the call does.
 */
class CallDesk(
    private val onState: (State) -> Unit,
    /** A call is over: [answered] or missed. */
    private val onOver: (answered: Boolean, name: String?, app: String?) -> Unit,
    /** Runs something a little later (a main-thread handler). */
    private val later: (delayMs: Long, () -> Unit) -> Unit,
) {
    enum class Phase { IDLE, RINGING, ACTIVE }

    data class State(val ringing: Boolean = false, val active: Boolean = false, val name: String? = null, val app: String? = null)

    private data class AppCall(val app: String, val name: String?, val phase: Phase, val answered: Boolean)

    private val calls = LinkedHashMap<String, AppCall>()
    private var phone = Phase.IDLE
    private var phoneAnswered = false
    private var phoneName: String? = null
    private var phoneApp: String? = null
    private var phoneKey: String? = null
    private var last = State()

    /** Telephony says. */
    fun phone(phase: Phase) {
        val before = phone
        phone = phase
        if (phase == Phase.ACTIVE) phoneAnswered = true
        if (phase == Phase.IDLE && before != Phase.IDLE) {
            onOver(phoneAnswered, phoneName, phoneApp)
            phoneAnswered = false
            phoneName = null
        }
        publish()
    }

    /** The phone app's own notification: it adds the name, which telephony doesn't tell. */
    fun phoneCaller(key: String, app: String, name: String?) {
        phoneKey = key
        phoneApp = app
        if (name != null) phoneName = name
        publish()
    }

    fun app(key: String, app: String, name: String?, ringing: Boolean) {
        val before = calls[key]
        calls[key] = AppCall(app, name ?: before?.name, if (ringing) Phase.RINGING else Phase.ACTIVE, !ringing || before?.answered == true)
        publish()
    }

    /**
     * An app's call notification went away. Many apps swap the ringing notification for another one when
     * the call is answered, so wait a moment before calling it missed.
     */
    fun gone(key: String) {
        if (key == phoneKey) {
            phoneKey = null
            // A late "Call ended" must not lend its name to the next caller.
            if (phone == Phase.IDLE) phoneName = null
            publish()
        }
        val call = calls.remove(key) ?: return
        publish()
        later(SWAP_MS) { if (calls.values.none { it.app == call.app }) onOver(call.answered, call.name, call.app) }
    }

    /** Notification access is gone, and with it any way to tell when these calls end. */
    fun forgetApps() {
        calls.clear()
        publish()
    }

    private fun publish() {
        val call = calls.values.lastOrNull { it.phase == Phase.RINGING } ?: calls.values.lastOrNull()
        val aboutPhone = phone != Phase.IDLE && (call == null || phoneName != null)
        val state = State(
            ringing = phone == Phase.RINGING || calls.values.any { it.phase == Phase.RINGING },
            active = phone == Phase.ACTIVE || calls.values.any { it.phase == Phase.ACTIVE },
            name = if (aboutPhone) phoneName else call?.name ?: phoneName,
            app = if (aboutPhone) phoneApp else call?.app,
        )
        if (state != last) { last = state; onState(state) }
    }

    private companion object { const val SWAP_MS = 1_500L }
}
