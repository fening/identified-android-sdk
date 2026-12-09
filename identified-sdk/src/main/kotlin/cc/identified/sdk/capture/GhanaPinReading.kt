package cc.identified.sdk.capture

/** Main-thread state for taking turns between the automatic reader and the manual action. */
internal class GhanaPinReading {
    enum class Mode { AUTOMATIC, MANUAL }

    var fallback = false
        private set
    private var previousPin: String? = null
    private var lastFrameAt: Long? = null
    private var inFlight: Mode? = null
    private var manualMode = false
    private var manualPending = false

    val readingManually: Boolean get() = manualPending || inFlight == Mode.MANUAL
    val manualTookOver: Boolean get() = manualMode

    fun offerFallback() {
        fallback = true
    }

    fun requestManual(): Boolean {
        if (!fallback || readingManually) return false
        manualMode = true
        manualPending = true
        previousPin = null
        return true
    }

    fun takeFrame(now: Long): Mode? {
        if (inFlight != null) return null
        if (manualPending) {
            manualPending = false
            return Mode.MANUAL.also { inFlight = it }
        }
        if (manualMode) return null

        val interval = if (fallback) 900L else 450L
        if (lastFrameAt?.let { now - it < interval } == true) return null
        lastFrameAt = now
        return Mode.AUTOMATIC.also { inFlight = it }
    }

    fun finish(pin: String?): String? {
        val mode = inFlight
        inFlight = null
        if (mode == Mode.MANUAL) return pin
        if (mode != Mode.AUTOMATIC || manualMode) return null
        val matches = pin != null && pin == previousPin
        previousPin = pin
        return if (matches) pin else null
    }
}
