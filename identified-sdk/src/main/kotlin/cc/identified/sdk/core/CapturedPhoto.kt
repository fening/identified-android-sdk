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
)
