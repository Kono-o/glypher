package dev.glypher.glyph

import dev.glypher.core.matrix.Frame
import kotlinx.coroutines.flow.StateFlow

/**
 * The two ways Nothing's SDK lets a third-party app light the Glyph Matrix.
 *
 * From the official display-priority ladder (GlyphMatrix-Developer-Kit, image/23111_25111_priority.svg),
 * high to low: Flashlight > brightness preview > camera countdown > contact identifier >
 * notification/ringtone preview > [Toy, Phone (3) only] > Notification > Essential recording light >
 * **Third-party app (APP)** > Flip to Glyph > volume indicator > NFC effects > Essential notification >
 * **AOD toy (TOY)**.
 */
enum class MatrixChannel {
    /** `setAppMatrixFrame` / `closeAppMatrix`. Usable any time the process runs (system build 20250801+). */
    APP,

    /** `setMatrixFrame` / `turnOff`. Only while the system has our AOD toy service bound. */
    TOY,
}

enum class LinkStatus {
    /** Not started. */
    IDLE,
    CONNECTING,
    CONNECTED,
    /** The service dropped; the driver is reconnecting with backoff. */
    DISCONNECTED,
    /** Not a Phone (4a) Pro, or the SDK/service is missing. Frames go to the preview only. */
    UNSUPPORTED,
    ERROR,
}

data class LinkState(
    val status: LinkStatus,
    val detail: String = "",
    /** Frames successfully handed to the SDK (not proof of illumination; the SDK never confirms). */
    val framesSent: Long = 0,
    val lastError: String? = null,
)

/**
 * The only abstraction the rest of Glypher uses to reach the hardware.
 *
 * Implementations must be thread-safe, conflate (newest frame wins per channel), skip frames that
 * are identical to the last one sent on a channel, and never throw from [submit].
 */
interface MatrixDriver {
    val state: StateFlow<LinkState>

    /** Last frame submitted on any channel, after brightness. Drives in-app mirrors and widgets. */
    val mirror: StateFlow<Frame>

    /** Reference-counted: every [acquire] needs a matching [release]. The first acquire connects. */
    fun acquire()
    fun release()

    /**
     * Shows [frame] on [channel]. [brightness] (0..1) is a global multiplier applied by the driver,
     * because the SDK has no global matrix-brightness call.
     */
    fun submit(channel: MatrixChannel, frame: Frame, brightness: Float = 1f)

    /** Stops showing our content on [channel] (closeAppMatrix / turnOff). */
    fun clear(channel: MatrixChannel)

    /** Forget dedupe caches so the next frame is sent even if identical (re-assert after firmware lights). */
    fun invalidate()
}
