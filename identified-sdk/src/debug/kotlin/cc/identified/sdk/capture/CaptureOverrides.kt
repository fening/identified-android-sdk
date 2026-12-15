package cc.identified.sdk.capture

/** Explicit test-APK injection only. Never activated by camera failure or app preferences. */
internal object CaptureOverrides {
    var frames: ((CaptureKind) -> Map<String, ByteArray>)? = null
    /**
     * Run the card check on fixture card frames as on a real still. Off by
     * default, so tests with plain synthetic frames are unaffected.
     */
    var checkCards: Boolean = false
}
