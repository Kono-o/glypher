package dev.glypher.glyph

import dev.glypher.core.matrix.Frame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Preview-only driver for emulators, non-Nothing phones, tests and the in-app simulator.
 * Behaves like the real driver (dedupe, brightness, channel bookkeeping) without hardware.
 */
class FakeMatrixDriver(
    private val reason: String = "Preview only: not running on a Phone (4a) Pro",
) : MatrixDriver {
    private val _state = MutableStateFlow(LinkState(LinkStatus.IDLE))
    override val state: StateFlow<LinkState> = _state.asStateFlow()

    private val _mirror = MutableStateFlow(Frame.BLANK)
    override val mirror: StateFlow<Frame> = _mirror.asStateFlow()

    private val lock = Any()
    private var refs = 0
    private val last = HashMap<MatrixChannel, Frame>()

    /** Every frame actually "sent", for tests. */
    val history: MutableList<Pair<MatrixChannel, Frame>> = mutableListOf()

    override fun acquire() = synchronized(lock) {
        if (refs++ == 0) _state.value = LinkState(LinkStatus.UNSUPPORTED, reason)
    }

    override fun release() = synchronized(lock) {
        if (refs > 0 && --refs == 0) _state.value = LinkState(LinkStatus.IDLE)
    }

    override fun submit(channel: MatrixChannel, frame: Frame, brightness: Float) {
        val scaled = Brightness.apply(frame, brightness)
        synchronized(lock) {
            if (last[channel] == scaled) return
            last[channel] = scaled
            history += channel to scaled
        }
        _mirror.value = scaled
        _state.update { it.copy(framesSent = it.framesSent + 1) }
    }

    override fun clear(channel: MatrixChannel) {
        synchronized(lock) { last.remove(channel) }
        _mirror.value = Frame.BLANK
    }

    override fun invalidate() = synchronized(lock) { last.clear() }
}
