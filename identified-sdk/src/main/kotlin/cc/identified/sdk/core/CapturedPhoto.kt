package cc.identified.sdk.core

import java.util.UUID

internal enum class DocumentCaptureSource(val wireValue: String) {
    AUTOMATIC("camera_auto"),
    MANUAL("camera_manual"),
    FILE_UPLOAD("file_upload"),
}

internal data class CapturedPhoto(
    val bytes: ByteArray,
    val method: DocumentCaptureSource? = null,
    val uploadId: UUID = UUID.randomUUID(),
    val mimeType: String = "image/jpeg",
    val previewBytes: ByteArray? = null,
    val originalDisplayAspect: Float? = null,
    /**
     * The card camera's check of this still: true when it found a card, false
     * when it found none, null when not checked (file uploads, selfies, or a
     * still that could not be analysed).
     */
    val cardFound: Boolean? = null,
    /** The outcome of the card check at this step, set by the documents screen. */
    val cardCheck: CardPhotoCheck = CardPhotoCheck.ACCEPTED,
)
