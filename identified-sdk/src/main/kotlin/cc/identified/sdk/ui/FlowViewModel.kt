package cc.identified.sdk.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cc.identified.sdk.*
import cc.identified.sdk.core.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject

/** A narrow boundary makes the coordinator testable without an Activity or camera. */
internal interface FlowApi {
    suspend fun currentSession(): HostedSession

    suspend fun saveMetadata(patch: JsonObject)

    suspend fun recordConsent(scopes: List<String>, version: String = ConsentVersion.current)

    suspend fun recordWatchlistMonitoringConsent(language: String): Unit = error("Monitoring consent API unavailable")

    suspend fun withdrawWatchlistMonitoringConsent(): Unit = error("Monitoring consent API unavailable")

    suspend fun recordInstallationRecognition(token: String, language: String): Unit =
        error("Recognition API unavailable")

    suspend fun removeInstallationRecognition(): Unit = error("Recognition API unavailable")

    suspend fun contactStatus(channel: ContactChannel): ContactStatus = error("Contact API unavailable")

    suspend fun requestContactCode(channel: ContactChannel, destination: String): ContactChallenge = error("Contact API unavailable")

    suspend fun verifyContactCode(channel: ContactChannel, challengeId: String, code: String): ContactStatus = error("Contact API unavailable")

    suspend fun getOrCreateCase(session: HostedSession): VerificationCase

    suspend fun getCase(id: String): VerificationCase

    suspend fun uploadDocument(
        id: String,
        type: String,
        role: String?,
        data: ByteArray,
        mime: String,
        captureMethod: DocumentCaptureSource? = null,
        uploadId: UUID? = null,
        cardNotDetected: Boolean = false,
    )

    suspend fun runBiometricCheck(id: String)

    suspend fun submitCase(id: String): String

    suspend fun resolveDigitalAddress(code: String): DigitalAddress

    suspend fun encodeDigitalAddress(latitude: Double, longitude: Double): DigitalAddress
}

internal class ClientFlowApi(private val client: ApiClient) : FlowApi {
    override suspend fun currentSession() = client.currentSession()

    override suspend fun saveMetadata(patch: JsonObject) {
        client.saveMetadata(patch)
    }

    override suspend fun recordConsent(scopes: List<String>, version: String) {
        client.recordConsent(scopes, version)
    }

    override suspend fun recordWatchlistMonitoringConsent(language: String) = client.recordWatchlistMonitoringConsent(language)

    override suspend fun withdrawWatchlistMonitoringConsent() = client.withdrawWatchlistMonitoringConsent()

    override suspend fun recordInstallationRecognition(token: String, language: String) =
        client.recordInstallationRecognition(token, language)

    override suspend fun removeInstallationRecognition() = client.removeInstallationRecognition()

    override suspend fun contactStatus(channel: ContactChannel) = client.contactStatus(channel)

    override suspend fun requestContactCode(channel: ContactChannel, destination: String) = client.requestContactCode(channel, destination)

    override suspend fun verifyContactCode(channel: ContactChannel, challengeId: String, code: String) =
        client.verifyContactCode(channel, challengeId, code)

    override suspend fun getOrCreateCase(session: HostedSession) = client.getOrCreateCase(session)

    override suspend fun getCase(id: String) = client.getCase(id)

    override suspend fun uploadDocument(
        id: String,
        type: String,
        role: String?,
        data: ByteArray,
        mime: String,
        captureMethod: DocumentCaptureSource?,
        uploadId: UUID?,
        cardNotDetected: Boolean,
    ) {
        client.uploadDocument(id, type, role, data, mime, captureMethod, uploadId, cardNotDetected)
    }

    override suspend fun runBiometricCheck(id: String) {
        client.runBiometricCheck(id)
    }

    override suspend fun submitCase(id: String) = client.submitCase(id).status

    override suspend fun resolveDigitalAddress(code: String) = client.resolveDigitalAddress(code)

    override suspend fun encodeDigitalAddress(latitude: Double, longitude: Double) =
        client.encodeDigitalAddress(latitude, longitude)
}

internal sealed interface Route {
    data object Entry : Route

    data object Consent : Route

    data object Terms : Route

    data class Step(val destination: Destination) : Route
}

internal enum class Stage {
    LOADING,
    UNAVAILABLE,
    READY,
}

internal enum class InstallationWithdrawal { READY, PENDING, REMOVED, FAILED }

internal enum class MonitoringPreference { UNCHANGED, UNCONFIRMED, WITHDRAWING, WITHDRAWN, WITHDRAWAL_FAILED }

internal data class ContactProgress(
    val verified: Boolean? = null,
    val destination: String = "",
    val challengeId: String? = null,
    val expiresAtMillis: Long? = null,
    val resendAtMillis: Long? = null,
)

internal data class FlowState(
    val stage: Stage = Stage.LOADING,
    val path: List<Route> = emptyList(),
    val session: HostedSession? = null,
    val current: VerificationCase? = null,
    val mode: NavigationMode = NavigationMode.FIRST_RUN,
    val busy: Boolean = false,
    val reviewSubmitting: Boolean = false,
    val preparingIdPhoto: Boolean = false,
    val error: String? = null,
    val errorKey: String? = null,
    val result: IdentifiedResult? = null,
    val address: StatedAddress? = null,
    val candidate: DigitalAddress? = null,
    val candidateSource: AddressSource = AddressSource.TYPED,
    val lookupUnavailable: Boolean = false,
    val pages: Int = 0,
    val exhausted: Boolean = false,
    val addressRefusal: String? = null,
    val reviewLoadFailed: Boolean = false,
    val installationWithdrawal: InstallationWithdrawal = InstallationWithdrawal.READY,
    val monitoringPreference: MonitoringPreference = MonitoringPreference.UNCHANGED,
    val contacts: Map<ContactChannel, ContactProgress> = emptyMap(),
    val languageChoice: String? = null,
) {
    val availableLanguages: List<String>
        get() = session?.flowTemplate?.availableLocales ?: listOf("en", "fr")
    val requiredContacts: List<ContactChannel>
        get() = ContactChannel.required(session?.requiredChecks.orEmpty())

    fun contact(channel: ContactChannel) = contacts[channel] ?: ContactProgress()

    val canWithdrawMonitoring: Boolean
        get() = when (monitoringPreference) {
            MonitoringPreference.WITHDRAWN -> false
            MonitoringPreference.UNCHANGED -> session?.watchlistMonitoringEnrolled == true
            else -> true
        }

    val canRetryReview: Boolean
        get() = reviewLoadFailed && !busy

    val route: Route
        get() = path.lastOrNull() ?: Route.Entry

    val canGoBack: Boolean
        get() = when (route) {
            Route.Entry, Route.Step(Destination.Checklist), Route.Step(Destination.Status) -> false
            Route.Step(Destination.YourName), Route.Step(Destination.IdDetails) -> path.size > 1
            else -> true
        }

    val caseId: String?
        get() = current?.id ?: session?.caseId

    val checklistDestination: Destination?
        get() = if (session != null && current != null) FlowRouting.checklistContinue(current, session, mode) else null

    val canPhotographAfterIdDetails: Boolean
        get() = caseId != null && session?.let { FlowRouting.cameraDocumentAfterIdDetails(it, mode) } != null

    fun canUploadIdPhoto(type: String): Boolean =
        caseId != null && session?.flowTemplate?.config?.allowIdPhotoUpload == true &&
            type in session.requiredDocuments && CheckType.idDocument in session.requiredChecks &&
            DocType.isGovernmentIdPhoto(type)

    val policy: ProofOfAddressPolicy
        get() = session?.proofOfAddressPolicy ?: ProofOfAddressPolicy.standard
}

/** All state is memory-only: no SavedStateHandle, token persistence or image files. */
internal class FlowViewModel(
    private val api: FlowApi,
    private val installationStore: InstallationRecognitionStore? = null,
) : ViewModel() {
    private val mutable = MutableStateFlow(FlowState())
    val state = mutable.asStateFlow()
    private var launchHadCase = false
    private var poll: Job? = null
    private var operation: Job? = null
    private var delivered = false
    val drafts = FlowDrafts()
    val acceptedCaptures = AcceptedCaptures()
    private var loaded = false

    fun loadIfNeeded() {
        if (!loaded && !state.value.busy) load()
    }

    private fun update(change: (FlowState) -> FlowState) {
        if (mutable.value.result == null) mutable.value = change(mutable.value)
    }

    private fun work(reviewSubmitting: Boolean = false, block: suspend () -> Unit) {
        if (state.value.busy || state.value.result != null) return
        update { it.copy(busy = true, reviewSubmitting = reviewSubmitting, error = null, errorKey = null) }
        operation =
            viewModelScope.launch {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handle(e)
                } finally {
                    update { it.copy(busy = false, reviewSubmitting = false) }
                }
            }
    }

    fun load() = work {
        acceptedCaptures.clear()
        update { it.copy(stage = Stage.LOADING) }
        try {
            val s = api.currentSession()
            ensureActiveOperation()
            loaded = true
            drafts.prefill(s)
            launchHadCase = s.caseId != null
            val route = FlowRouting.launchRoute(s)
            update {
                it.copy(
                    session = s,
                    mode = FlowRouting.navigationMode(launchHadCase, s.caseStatus),
                    stage = Stage.READY,
                    path =
                        if (route is LaunchRoute.Status) listOf(Route.Step(Destination.Status))
                        else emptyList(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ApiException && e.status == 404)
                finish(IdentifiedResult.Failed(IdentifiedError.SessionInvalid))
            else {
                handle(e)
                update { it.copy(stage = Stage.UNAVAILABLE) }
            }
        }
    }

    fun selectLanguage(language: String) {
        val current = state.value
        if (current.stage != Stage.READY || current.route != Route.Entry || current.busy ||
            current.languageChoice == language || language !in current.availableLanguages) return
        // An applicant must accept the wording shown after changing languages.
        drafts.agreed = false
        drafts.recognizeInstallation = false
        drafts.allowMonitoring = false
        update { it.copy(languageChoice = language) }
    }

    fun begin() {
        if (state.value.busy) return
        val s = state.value.session ?: return
        acceptedCaptures.clear()
        update {
            it.copy(
                path =
                    listOf(
                        if (s.caseId != null && s.consentRecorded == true)
                            Route.Step(Destination.Checklist)
                        else Route.Consent
                    ),
                error = null,
                errorKey = null,
            )
        }
    }

    fun terms() {
        if (!state.value.busy) update { it.copy(path = it.path + Route.Terms) }
    }

    fun consent(
        version: String = ConsentVersion.current,
        recognizeInstallation: Boolean = false,
        language: String = "en",
        allowMonitoring: Boolean = false,
    ) = work {
        val s = state.value.session ?: return@work
        api.recordConsent(FlowRouting.consentScopes(s), ConsentVersion.forChecks(version, s.requiredChecks))
        ensureActiveOperation()
        val c = api.getOrCreateCase(s)
        ensureActiveOperation()
        val scope = s.appInstallationSignalScope
        if (scope != null && installationStore != null) {
            try {
                if (recognizeInstallation) {
                    val token = installationStore.token(scope)
                    withTimeoutOrNull(2500L) { api.recordInstallationRecognition(token, language) }
                } else {
                    installationStore.forget(scope)
                    if (s.caseId != null) withTimeoutOrNull(2500L) { api.removeInstallationRecognition() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Recognition is optional and a failure leaves normal verification available.
            }
        }
        ensureActiveOperation()
        if (allowMonitoring && s.watchlistMonitoringOffered && !s.watchlistMonitoringEnrolled) {
            val accepted = try {
                withTimeoutOrNull(2500L) { api.recordWatchlistMonitoringConsent(language) } != null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            ensureActiveOperation()
            update {
                if (accepted) it.copy(session = it.session?.copy(watchlistMonitoringEnrolled = true))
                else it.copy(monitoringPreference = MonitoringPreference.UNCONFIRMED)
            }
        }
        update {
            val destination = FlowRouting.firstStepAfterConsent(c.status, s, it.mode)
            it.copy(current = c, path = listOf(Route.Step(destination)))
        }
    }

    fun withdrawMonitoring() {
        val current = state.value
        if (!current.canWithdrawMonitoring || current.monitoringPreference == MonitoringPreference.WITHDRAWING) return
        update { it.copy(monitoringPreference = MonitoringPreference.WITHDRAWING) }
        viewModelScope.launch {
            val withdrawn = try {
                withTimeoutOrNull(2500L) { api.withdrawWatchlistMonitoringConsent() } != null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            update {
                if (withdrawn) it.copy(
                    session = it.session?.copy(watchlistMonitoringEnrolled = false),
                    monitoringPreference = MonitoringPreference.WITHDRAWN,
                ) else it.copy(monitoringPreference = MonitoringPreference.WITHDRAWAL_FAILED)
            }
        }
    }

    fun removeInstallationRecognition() {
        val current = state.value
        val scope = current.session?.appInstallationSignalScope ?: return
        if (current.installationWithdrawal == InstallationWithdrawal.PENDING ||
            current.installationWithdrawal == InstallationWithdrawal.REMOVED) return
        update { it.copy(installationWithdrawal = InstallationWithdrawal.PENDING) }
        viewModelScope.launch {
            val changed = try {
                installationStore?.forget(scope)
                withTimeoutOrNull(2500L) { api.removeInstallationRecognition() } != null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            update { it.copy(installationWithdrawal = if (changed) InstallationWithdrawal.REMOVED else InstallationWithdrawal.FAILED) }
        }
    }

    fun refreshChecklist() = work {
        val c = api.getCase(requireCase())
        val s =
            if (launchHadCase || c.status == CaseStatus.changesRequested) api.currentSession()
            else state.value.session
        update {
            it.copy(
                current = c,
                session = s,
                mode = FlowRouting.navigationMode(launchHadCase, c.status),
            )
        }
    }

    fun loadCase() = work {
        update { it.copy(reviewLoadFailed = false, contacts = emptyMap()) }
        try {
            val c = api.getCase(requireCase())
            val contacts = state.value.requiredContacts.associateWith { channel ->
                val status = api.contactStatus(channel)
                ContactProgress(verified = status.verified, destination = status.destination)
            }
            ensureActiveOperation()
            update { it.copy(current = c, contacts = contacts) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            update { it.copy(reviewLoadFailed = true) }
            throw e
        }
    }

    private fun updateContact(channel: ContactChannel, transform: (ContactProgress) -> ContactProgress) {
        update { it.copy(contacts = it.contacts + (channel to transform(it.contact(channel)))) }
    }

    fun refreshContactStatus(channel: ContactChannel) = work {
        updateContact(channel) { it.copy(verified = null) }
        try {
            val status = api.contactStatus(channel)
            ensureActiveOperation()
            updateContact(channel) { it.copy(verified = status.verified, destination = status.destination.ifEmpty { it.destination }) }
        } catch (e: ApiException) {
            if (e.status != 0) throw e
            errorKey("contact.load_failed")
        }
    }

    fun changeContactDestination(channel: ContactChannel) {
        if (!state.value.busy) {
            updateContact(channel) { it.copy(challengeId = null, expiresAtMillis = null, destination = "") }
        }
    }

    fun requestContactCode(channel: ContactChannel, value: String, nowMillis: Long = System.currentTimeMillis()) {
        val destination = channel.normalizedDestination(value) ?: return errorKey("contact.${channel.key}.invalid")
        if (nowMillis < (state.value.contact(channel).resendAtMillis ?: 0L)) return
        work {
            try {
                val challenge = api.requestContactCode(channel, destination)
                ensureActiveOperation()
                updateContact(channel) {
                    it.copy(
                        challengeId = challenge.challengeId,
                        expiresAtMillis = ContactRules.expiryMillis(challenge.expiresAt),
                        resendAtMillis = nowMillis + ContactRules.resendDelayMillis,
                        destination = destination,
                    )
                }
            } catch (e: ApiException) {
                when (e.status) {
                    0 -> errorKey("contact.send_failed")
                    429 -> {
                        updateContact(channel) { it.copy(resendAtMillis = nowMillis + 60_000L) }
                        errorKey("contact.rate_limited")
                    }
                    else -> throw e
                }
            }
        }
    }

    fun verifyContactCode(channel: ContactChannel, code: String, nowMillis: Long = System.currentTimeMillis()) {
        val contact = state.value.contact(channel)
        val challenge = contact.challengeId ?: return
        if (!ContactRules.validCode(code)) return
        if (nowMillis >= (contact.expiresAtMillis ?: Long.MAX_VALUE)) {
            updateContact(channel) { it.copy(challengeId = null, expiresAtMillis = null) }
            return errorKey("contact.expired")
        }
        work {
            try {
                val status = api.verifyContactCode(channel, challenge, code)
                ensureActiveOperation()
                if (!status.verified) return@work errorKey("contact.invalid_code")
                updateContact(channel) {
                    ContactProgress(verified = true, destination = status.destination)
                }
                finishContact(channel)
            } catch (e: ApiException) {
                when (e.status) {
                    0 -> errorKey("contact.verify_failed")
                    400 -> errorKey("contact.invalid_code")
                    else -> throw e
                }
            }
        }
    }

    fun continueAfterContact(channel: ContactChannel) {
        if (!state.value.busy) finishContact(channel)
    }

    private fun finishContact(channel: ContactChannel) {
        val s = state.value
        if (s.path.dropLast(1).lastOrNull() == Route.Step(Destination.Review)) {
            update { it.copy(path = it.path.dropLast(1), error = null, errorKey = null) }
        } else if (channel == ContactChannel.EMAIL && ContactChannel.PHONE in s.requiredContacts) {
            go(Destination.ContactPhone)
        } else {
            go(Destination.Review)
        }
    }

    fun openContact(channel: ContactChannel) {
        if (!state.value.busy) go(channel.route)
    }

    fun continueChecklist() {
        val s = state.value
        if (!s.busy) s.checklistDestination?.let(::go)
    }

    fun open(destination: Destination) {
        if (state.value.busy) return
        val s = state.value.session ?: return
        if (destination == Destination.ProofOfAddress) resetAddress()
        go(FlowRouting.guarded(destination, s))
    }

    fun replace(type: String) =
        open(
            when (type) {
                DocType.selfie -> Destination.Selfie
                DocType.proofOfAddress -> Destination.ProofOfAddress
                else -> Destination.Documents(type)
            }
        )

    private suspend fun save(patch: JsonObject) {
        try {
            api.saveMetadata(patch)
        } catch (e: ApiException) {
            if (
                e.status == 500 &&
                    e.message.orEmpty().contains("verification details changed", ignoreCase = true)
            ) {
                try {
                    val latest = api.currentSession()
                    update { it.copy(session = latest) }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {}
            }
            throw e
        }
    }

    fun saveName(first: String, middle: String, last: String) {
        val f = NameInput.normalise(first)
        val m = NameInput.normalise(middle)
        val l = NameInput.normalise(last)
        when (NameInput.validate(f, m, l)) {
            NameInput.Problem.MISSING -> return errorKey("name.missing")
            NameInput.Problem.TOO_LONG -> return errorKey("name.too_long")
            null -> Unit
        }
        work {
            save(MetadataPatch.name(f, m, l))
            refetchComplete(FlowScreen.YOUR_NAME)
        }
    }

    fun saveIdDetails(
        dob: String,
        type: String,
        number: String,
        passportIssuer: String? = null,
        country: String? = null,
    ) {
        if (dob.isBlank()) return errorKey("id.missing_dob")
        if (type.isBlank()) return errorKey("id.missing_type")
        when (IDDetailsInput.numberProblem(type, number, country)) {
            IDDetailsInput.Problem.INVALID_GHANA_CARD -> return errorKey("id.invalid_ghana")
            IDDetailsInput.Problem.INVALID_NATIONAL_NUMBER -> return errorKey("id.invalid_number")
            else -> Unit
        }
        if (number.isBlank()) return
        val issuers = IDDetailsInput.passportIssuerOptions(state.value.session, type)
        if (issuers.isNotEmpty() && passportIssuer !in issuers) return errorKey("id.passport_issuer_required")
        val cameraRequested = state.value.canPhotographAfterIdDetails
        work {
            save(
                MetadataPatch.idDetails(
                    dob,
                    type,
                    number.trim(),
                    IDDetailsInput.label(type, country),
                    passportIssuer?.takeIf { it in issuers },
                    country,
                )
            )
            refetchComplete(FlowScreen.ID_DETAILS, cameraRequested)
        }
    }

    private suspend fun refetchComplete(screen: FlowScreen, cameraRequested: Boolean = false) {
        val previous = state.value
        val s = api.currentSession()
        ensureActiveOperation()
        update { it.copy(session = s) }
        if (previous.path.dropLast(1).lastOrNull() == Route.Step(Destination.Review)) {
            update { it.copy(path = previous.path.dropLast(1), error = null, errorKey = null) }
            return
        }
        val cameraDocument = if (cameraRequested && previous.caseId != null &&
            s.caseId == previous.caseId && s.consentRecorded == true) {
            FlowRouting.cameraDocumentAfterIdDetails(s, previous.mode)
        } else null
        if (cameraDocument != null) go(Destination.Documents(cameraDocument, openCamera = true))
        else completed(screen)
    }

    fun completed(screen: FlowScreen) {
        if (state.value.result != null) return
        state.value.session?.let { go(FlowRouting.afterCompleting(screen, it, state.value.mode)) }
    }

    fun uploadCard(type: String, photo: CapturedPhoto, onAccepted: () -> Unit) = work {
        if (photo.method == DocumentCaptureSource.FILE_UPLOAD && !state.value.canUploadIdPhoto(type)) {
            drafts.frames = null
            errorKey("documents.file_unavailable")
            return@work
        }
        try {
            if (photo.cardCheck == CardPhotoCheck.RETAKE_REQUIRED) return@work
            api.uploadDocument(
                requireCase(), type, null, photo.bytes, photo.mimeType, photo.method, photo.uploadId,
                cardNotDetected = photo.cardCheck.cardNotDetected,
            )
        } catch (error: ApiException) {
            if (error.code != "invalid_id_photo" && error.status != 413) throw error
            ensureActiveOperation()
            drafts.frames = null
            errorKey("documents.invalid_photo")
            return@work
        }
        ensureActiveOperation()
        acceptedCaptures.record(type, photo.previewBytes ?: photo.bytes, if (photo.previewBytes == null) photo.mimeType else "image/jpeg")
        onAccepted()
    }

    fun importIdPhoto(type: String, read: suspend () -> CapturedPhoto) = work {
        if (!state.value.canUploadIdPhoto(type)) return@work
        update { it.copy(preparingIdPhoto = true) }
        val photo = try {
            read()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ensureActiveOperation()
            errorKey("documents.invalid_photo")
            return@work
        } finally {
            update { it.copy(preparingIdPhoto = false) }
        }
        ensureActiveOperation()
        if (state.value.canUploadIdPhoto(type)) drafts.frames = mapOf("image" to photo)
    }

    fun uploadSelfie(frames: Map<String, CapturedPhoto>) {
        if (!SelfieRole.all.all { frames[it]?.bytes?.isNotEmpty() == true } ||
            frames.values.any { it.method == DocumentCaptureSource.FILE_UPLOAD })
            return errorKey("selfie.too_few")
        work {
            val caseId = requireCase()
            val roles = listOf("left", "right", "center")
            val photoIds = roles.map { frames.getValue(it).uploadId }
            val previous = drafts.selfieUploadProgress
            val progress = if (previous?.caseId == caseId && previous.photoIds == photoIds) previous
                else SelfieUploadProgress(caseId, photoIds).also { drafts.selfieUploadProgress = it }

            for (role in roles.drop(progress.acknowledged)) {
                val photo = frames.getValue(role)
                api.uploadDocument(caseId, DocType.selfie, role, photo.bytes, "image/jpeg", photo.method, photo.uploadId)
                ensureActiveOperation()
                progress.acknowledged += 1
            }
            api.runBiometricCheck(caseId)
            ensureActiveOperation()
            acceptedCaptures.record(DocType.selfie, frames.getValue("center").bytes, "image/jpeg")
            completed(FlowScreen.SELFIE)
        }
    }

    fun resolveAddress(code: String) = work {
        val normalized = DigitalAddressCode.storageForm(code)
        try {
            val address = api.resolveDigitalAddress(normalized)
            update { it.copy(candidate = address, candidateSource = AddressSource.TYPED) }
        } catch (e: ApiException) {
            if (e.status == 503)
                saveAddress(StatedAddress(normalized, source = AddressSource.TYPED), true)
            else throw e
        }
    }

    fun locate(location: suspend () -> Pair<Double, Double>) = work {
        val (lat, lng) = location()
        val address = api.encodeDigitalAddress(lat, lng)
        update { it.copy(candidate = address, candidateSource = AddressSource.CURRENT_LOCATION) }
    }

    fun clearCandidate() {
        if (!state.value.busy) update { it.copy(candidate = null, error = null, errorKey = null) }
    }

    fun confirmCandidate() {
        val s = state.value
        val c = s.candidate ?: return
        confirmAddress(
            StatedAddress(
                DigitalAddressCode.storageForm(c.code),
                c.area,
                c.district,
                c.region,
                s.candidateSource,
            )
        )
    }

    fun confirmAddress(address: StatedAddress) = work { saveAddress(address, false) }

    private suspend fun saveAddress(address: StatedAddress, unavailable: Boolean) {
        try {
            save(MetadataPatch.statedAddress(address))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handle(e) /* Supporting evidence: nonfatal failures do not block capture. */
        }
        if (state.value.result == null)
            update {
                it.copy(
                    address = address,
                    candidate = null,
                    lookupUnavailable = unavailable,
                    error = null,
                    errorKey = null,
                )
            }
    }

    fun resetAddress() {
        if (!state.value.busy) drafts.addressPhoto = null
        if (!state.value.busy)
            update {
                it.copy(address = null, candidate = null, pages = 0, lookupUnavailable = false)
            }
    }

    fun changeAddress() {
        if (state.value.pages == 0) resetAddress()
    }

    /** Camera evidence is memory-only and cannot upload until explicitly accepted. */
    fun previewAddressPhoto(data: ByteArray) {
        val s = state.value
        if (
            s.result != null ||
                s.busy ||
                s.route != Route.Step(Destination.ProofOfAddress) ||
                s.address == null ||
                s.exhausted ||
                s.pages >= 4
        )
            return
        if (data.size > s.policy.maxSizeBytes) return errorKey("poa.too_large")
        drafts.addressPhoto = data
    }

    fun useAddressPhoto() {
        val s = state.value
        val photo = drafts.addressPhoto ?: return
        if (
            s.result != null ||
                s.busy ||
                s.route != Route.Step(Destination.ProofOfAddress) ||
                s.address == null ||
                s.exhausted ||
                s.pages >= 4
        )
            return
        drafts.addressPhoto = null
        uploadAddressPage(photo, "image/jpeg")
    }

    fun uploadAddressPage(data: ByteArray, mime: String) {
        val s = state.value
        if (s.address == null || s.exhausted || s.pages >= 4) return
        if (data.size > s.policy.maxSizeBytes) return errorKey("poa.too_large")
        work {
            update { it.copy(addressRefusal = null) }
            try {
                api.uploadDocument(
                    requireCase(),
                    DocType.proofOfAddress,
                    if (s.pages == 0) null else "page_${s.pages+1}",
                    data,
                    mime,
                )
                ensureActiveOperation()
                acceptedCaptures.record(DocType.proofOfAddress, data, mime)
                update { it.copy(pages = it.pages + 1) }
            } catch (e: ApiException) {
                if (e.status == 422)
                    update {
                        it.copy(
                            exhausted = e.exhausted,
                            addressRefusal = e.message,
                            error = null,
                            errorKey = null,
                        )
                    }
                else throw e
            }
        }
    }

    /** Picker reads are also owned by the ViewModel and cancelled with it. */
    fun importAddressPage(read: suspend () -> Pair<ByteArray, String>) {
        if (
            state.value.busy ||
                state.value.exhausted ||
                state.value.pages >= 4 ||
                state.value.address == null
        )
            return
        work {
            val (data, mime) = read()
            if (data.size > state.value.policy.maxSizeBytes) {
                errorKey("poa.too_large")
                return@work
            }
            val s = state.value
            update { it.copy(addressRefusal = null) }
            try {
                api.uploadDocument(
                    requireCase(),
                    DocType.proofOfAddress,
                    if (s.pages == 0) null else "page_${s.pages+1}",
                    data,
                    mime,
                )
                ensureActiveOperation()
                acceptedCaptures.record(DocType.proofOfAddress, data, mime)
                update { it.copy(pages = it.pages + 1) }
            } catch (e: ApiException) {
                if (e.status == 422)
                    update {
                        it.copy(
                            exhausted = e.exhausted,
                            addressRefusal = e.message,
                            error = null,
                            errorKey = null,
                        )
                    }
                else throw e
            }
        }
    }

    fun submit(optIn: Boolean, email: String) {
        if (optIn && !ReviewInput.isValidEmail(email)) return errorKey("review.email.invalid")
        work(reviewSubmitting = true) {
            val id = requireCase()
            for (channel in state.value.requiredContacts) {
                updateContact(channel) { it.copy(verified = null) }
                val status = api.contactStatus(channel)
                ensureActiveOperation()
                updateContact(channel) { it.copy(verified = status.verified, destination = status.destination) }
                if (!status.verified) return@work errorKey("contact.${channel.key}.required")
            }
            save(MetadataPatch.reportDelivery(optIn, if (optIn) email.trim() else ""))
            val status = api.submitCase(id)
            ensureActiveOperation()
            update {
                it.copy(
                    current = it.current?.copy(status = status),
                    session = it.session?.copy(caseStatus = status),
                )
            }
            go(Destination.Status)
        }
    }

    fun startPolling(interval: Long = 5000) {
        if (poll?.isActive == true || state.value.result != null) return
        poll =
            viewModelScope.launch {
                while (
                    isActive &&
                        state.value.result == null &&
                        state.value.route == Route.Step(Destination.Status)
                ) {
                    try {
                        val c = api.getCase(requireCase())
                        update { it.copy(current = c, error = null, errorKey = null) }
                        if (!FlowRouting.shouldKeepPolling(c.status)) break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        handle(e)
                    }
                    delay(interval)
                }
            }
    }

    fun stopPolling() {
        poll?.cancel()
        poll = null
    }

    fun resubmit() {
        if (!state.value.busy) {
            stopPolling()
            update {
                it.copy(
                    mode = NavigationMode.RESUME,
                    path = listOf(Route.Step(Destination.Checklist)),
                    error = null,
                    errorKey = null,
                )
            }
        }
    }

    fun back() {
        if (state.value.result != null) return
        if (state.value.busy) return
        val s = state.value
        val destination = (s.route as? Route.Step)?.destination
        val firstIndex = if (destination is Destination.Documents) {
            FlowRules.documentSteps(s.session?.requiredDocuments.orEmpty(), CapturePhase.DOCUMENTS)
                .indexOf(destination.startAt).coerceAtLeast(0)
        } else 0
        if (destination is Destination.Documents && drafts.captureIndex > firstIndex) {
            drafts.captureIndex--
            drafts.frames = null
            update { it.copy(error = null, errorKey = null) }
            return
        }
        drafts.clearImages()
        if (state.value.canGoBack) update { it.copy(path = it.path.dropLast(1), error = null, errorKey = null) }
        else close()
    }

    fun close() {
        val s = state.value
        val id = s.caseId
        finish(
            if (s.route == Route.Step(Destination.Status) && id != null)
                IdentifiedResult.Completed(id, s.current?.status ?: s.session?.caseStatus.orEmpty())
            else IdentifiedResult.Cancelled
        )
    }

    fun noCamera() = finish(IdentifiedResult.Failed(IdentifiedError.NoCamera))

    fun clearCaptureError() {
        update { it.copy(error = null, errorKey = null) }
    }

    fun errorKey(key: String?) {
        update { it.copy(error = null, errorKey = key) }
    }

    private fun requireCase() = state.value.caseId ?: error("No verification case is available")

    private fun go(destination: Destination) {
        if (state.value.result != null) return
        drafts.clearImages()
        if (destination != Destination.Status) stopPolling()
        update {
            it.copy(
                path =
                    if (destination == Destination.Checklist || destination == Destination.Status)
                        listOf(Route.Step(destination))
                    else it.path + Route.Step(destination),
                error = null,
                errorKey = null,
            )
        }
    }

    private fun handle(e: Exception) {
        if (e is CancellationException) throw e
        val failure =
            if (e is ApiException)
                when (e.sessionFailure) {
                    SessionFailure.EXPIRED -> IdentifiedError.SessionExpired
                    SessionFailure.INVALID -> IdentifiedError.SessionInvalid
                    else -> null
                }
            else null
        if (failure != null) finish(IdentifiedResult.Failed(failure))
        else update { it.copy(error = e.message ?: "Request failed", errorKey = null) }
    }

    private fun finish(result: IdentifiedResult) {
        if (state.value.result == null) {
            stopPolling()
            operation?.cancel()
            drafts.clearImages()
            acceptedCaptures.clear()
            update { it.copy(result = result, busy = false) }
        }
    }

    private suspend fun ensureActiveOperation() {
        currentCoroutineContext().ensureActive()
        check(state.value.result == null)
    }

    override fun onCleared() {
        drafts.clearImages()
        acceptedCaptures.clear()
        super.onCleared()
    }

    fun takeResult(): IdentifiedResult? {
        if (delivered) return null
        return state.value.result?.also { delivered = true }
    }
}
