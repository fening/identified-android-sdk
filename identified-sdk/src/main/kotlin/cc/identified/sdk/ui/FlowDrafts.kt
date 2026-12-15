package cc.identified.sdk.ui

import androidx.compose.runtime.*
import cc.identified.sdk.core.CapturedPhoto
import cc.identified.sdk.core.HostedSession
import java.util.UUID

internal data class SelfieUploadProgress(val caseId: String, val photoIds: List<UUID>) {
    var acknowledged = 0
}

/** In-memory editing state survives Activity rotation but is never serialized. */
internal class FlowDrafts {
    var first by mutableStateOf("")
    var middle by mutableStateOf("")
    var last by mutableStateOf("")
    var dob by mutableStateOf("")
    var idType by mutableStateOf("")
    var idNumber by mutableStateOf("")
    var passportIssuer by mutableStateOf("")
    var idCountry by mutableStateOf(cc.identified.sdk.core.IdCountries.defaultCode)
    var reportOptIn by mutableStateOf(false)
    var reportEmail by mutableStateOf("")
    var addressCode by mutableStateOf("")
    var addressPhoto by mutableStateOf<ByteArray?>(null)
    var agreed by mutableStateOf(false)
    var recognizeInstallation by mutableStateOf(false)
    var allowMonitoring by mutableStateOf(false)
    var captureIndex by mutableIntStateOf(0)
    var captureRoute: Any? = null
    var cardCameraAspect by mutableStateOf<Float?>(null)
    var frames by mutableStateOf<Map<String, CapturedPhoto>?>(null)
    var pendingIdPhotoType: String? = null
    /**
     * Card-less ID photos per document type, so the retake count survives the
     * camera closing and reopening (see CardRetakePolicy).
     */
    val cardMisses = mutableMapOf<String, Int>()
    var selfieUploadProgress: SelfieUploadProgress? = null

    fun prefill(s: HostedSession) {
        first = s.firstName.orEmpty()
        middle = s.middleName.orEmpty()
        last = s.lastName.orEmpty()
        dob = s.idDetails?.dob.orEmpty()
        idType = s.idDetails?.idType.orEmpty()
        idNumber = s.idDetails?.idNumber.orEmpty()
        passportIssuer = s.idDetails?.passportIssuer.orEmpty()
        idCountry = cc.identified.sdk.core.IdCountries.country(s.idDetails?.idCountry).code
        reportOptIn = s.reportEmailOptIn == true
        reportEmail = s.reportEmail.orEmpty()
    }

    fun clearImages() {
        frames = null
        pendingIdPhotoType = null
        selfieUploadProgress = null
        addressPhoto = null
        captureIndex = 0
        captureRoute = null
        cardCameraAspect = null
    }
}
