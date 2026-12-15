package cc.identified.sdk.ui

import cc.identified.sdk.*
import cc.identified.sdk.core.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlowViewModelTest {
    private class Fake : FlowApi {
        var session =
            HostedSession(
                "s",
                "u",
                "p",
                "active",
                requiredDocuments = listOf("government_id", "selfie"),
            )
        var current = VerificationCase("c", "draft")
        val calls = mutableListOf<String>()
        var fail: Throwable? = null
        var failedUploadRole: String? = null
        var biometricError: Throwable? = null
        var gate: CompletableDeferred<Unit>? = null
        var emailStatus = ContactStatus(false, "")
        var phoneStatus = ContactStatus(false)
        var consentVersion: String? = null
        var requestError: ApiException? = null
        var monitoringError: ApiException? = null

        override suspend fun currentSession(): HostedSession {
            calls += "session"
            fail?.let { throw it }
            return session
        }

        override suspend fun saveMetadata(patch: JsonObject) {
            calls += "metadata:$patch"
            gate?.await()
            fail?.let { throw it }
        }

        override suspend fun recordConsent(scopes: List<String>, version: String) {
            calls += "consent:$scopes"
            consentVersion = version
        }

        override suspend fun recordWatchlistMonitoringConsent(language: String) {
            calls += "monitoring:$language"
            monitoringError?.let { throw it }
        }

        override suspend fun withdrawWatchlistMonitoringConsent() {
            calls += "monitoring:withdraw"
        }

        override suspend fun contactStatus(channel: ContactChannel): ContactStatus {
            calls += "contact-status:${channel.key}"
            return if (channel == ContactChannel.EMAIL) emailStatus else phoneStatus
        }

        override suspend fun requestContactCode(channel: ContactChannel, destination: String): ContactChallenge {
            calls += "contact-request:${channel.key}:$destination"
            requestError?.let { throw it }
            val challengeId = if (channel == ContactChannel.PHONE) destination else "challenge-1"
            return ContactChallenge(challengeId, "2026-11-23T20:34:00Z")
        }

        override suspend fun verifyContactCode(channel: ContactChannel, challengeId: String, code: String): ContactStatus {
            calls += "contact-verify:${channel.key}:$challengeId:$code"
            if (channel == ContactChannel.PHONE) {
                phoneStatus = ContactStatus(true, challengeId)
                return phoneStatus
            }
            emailStatus = ContactStatus(true, "ama@example.test")
            return emailStatus
        }

        override suspend fun getOrCreateCase(session: HostedSession): VerificationCase {
            calls += "create"
            return current
        }

        override suspend fun getCase(id: String): VerificationCase {
            calls += "case"
            fail?.let { throw it }
            return current
        }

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
            calls += "upload:$type:$role"
            uploadCardNotDetected += cardNotDetected
            uploadMethods += captureMethod
            uploadIds += uploadId
            if (failedUploadRole != null && role == failedUploadRole) throw ApiException(503, "Upload interrupted")
            fail?.let { throw it }
        }

        val uploadMethods = mutableListOf<DocumentCaptureSource?>()
        val uploadCardNotDetected = mutableListOf<Boolean>()
        val uploadIds = mutableListOf<UUID?>()

        override suspend fun runBiometricCheck(id: String) {
            calls += "biometric"
            biometricError?.let { throw it }
        }

        override suspend fun submitCase(id: String): String {
            calls += "submit"
            return "submitted"
        }

        override suspend fun resolveDigitalAddress(code: String) = DigitalAddress(code, 1.0, 2.0)

        override suspend fun encodeDigitalAddress(latitude: Double, longitude: Double) =
            DigitalAddress("GA1839124", latitude, longitude)
    }

    private fun resume(f: Fake) {
        f.session =
            f.session.copy(
                caseId = "c",
                caseStatus = "draft",
                consentRecorded = true,
                firstName = "Ama",
                lastName = "Mensah",
            )
    }

    private suspend fun TestScope.withModel(
        block: suspend TestScope.(FlowViewModel, Fake) -> Unit
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val f = Fake()
            block(FlowViewModel(f), f)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun firstRunConsentCreatesCaseAndAdvances() = runTest {
        withModel { m, f ->
            f.session = f.session.copy(watchlistMonitoringOffered = true)
            m.load()
            runCurrent()
            m.begin()
            assertEquals(Route.Consent, m.state.value.route)
            m.consent()
            runCurrent()
            assertEquals(Route.Step(Destination.Checklist), m.state.value.route)
            assertEquals(listOf("session", "consent:[identity, biometric]", "create"), f.calls)
        }
    }

    @Test
    fun newVerificationHonorsFrozenChecklistOmissionAfterConsent() = runTest {
        withModel { m, f ->
            f.session = CoreJson.decodeFromString<HostedSession>("""
                {"id":"s","subject_ref":"u","profile_key":"p","status":"active","collect_name":false,
                 "flow_template":{"steps":["consent","id_details","documents","review","status"],
                                  "config":{"checklist_mode":"always"}}}
            """.trimIndent())
            m.load()
            runCurrent()
            m.begin()
            assertEquals(Route.Consent, m.state.value.route)
            m.consent()
            runCurrent()
            assertEquals(Route.Step(Destination.IdDetails), m.state.value.route)
            assertFalse(m.state.value.canGoBack)
            assertEquals(listOf("session", "consent:[identity]", "create"), f.calls)
        }
    }

    @Test
    fun publishedPassportIssuerMustBeSelectedBeforeSavingDetails() = runTest {
        withModel { m, f ->
            f.session = CoreJson.decodeFromString<HostedSession>("""
                {"id":"s","subject_ref":"u","profile_key":"p","status":"active",
                 "flow_template":{"config":{"ask_passport_issuer":true,"allowed_passport_issuers":["GBR","GHA"]}}}
            """.trimIndent())
            m.load()
            runCurrent()
            m.saveIdDetails("1990-01-02", "passport", "TEST1234")
            runCurrent()
            m.saveIdDetails("1990-01-02", "passport", "TEST1234", "USA")
            runCurrent()
            assertEquals(listOf("session"), f.calls)
            assertEquals("id.passport_issuer_required", m.state.value.errorKey)
            m.saveIdDetails("1990-01-02", "passport", "TEST1234", "other")
            runCurrent()
            assertTrue(f.calls.single { it.startsWith("metadata:") }.contains("\"passport_issuer\":\"other\""))
            m.saveIdDetails("1990-01-02", "state_id", "TEST5678", "GBR")
            runCurrent()
            assertFalse(f.calls.last { it.startsWith("metadata:") }.contains("passport_issuer"))
        }
    }

    @Test
    fun idFileUploadIsScopedAndRetriesWithoutReplacingThePreview() = runTest {
        withModel { m, f ->
            resume(f)
            f.session = f.session.copy(
                requiredDocuments = listOf(DocType.governmentId, DocType.selfie),
                requiredChecks = listOf(CheckType.idDocument, CheckType.biometricLiveness),
                flowTemplate = HostedSession.FlowTemplate(config = HostedSession.FlowTemplate.Config(allowIdPhotoUpload = true)),
            )
            m.load()
            runCurrent()
            val photo = CapturedPhoto(byteArrayOf(1, 2, 3), DocumentCaptureSource.FILE_UPLOAD, mimeType = "image/png")
            assertFalse(m.state.value.canUploadIdPhoto(DocType.selfie))
            m.importIdPhoto(DocType.governmentId) { photo }
            runCurrent()
            assertSame(photo, m.drafts.frames?.get("image"))
            assertTrue(f.uploadIds.isEmpty())
            f.fail = ApiException(503, "Upload response lost")
            m.uploadCard(DocType.governmentId, photo) { fail("failed upload advanced") }
            runCurrent()
            assertSame(photo, m.drafts.frames?.get("image"))
            f.fail = null
            m.uploadCard(DocType.governmentId, photo) {}
            runCurrent()
            assertEquals(listOf(photo.uploadId, photo.uploadId), f.uploadIds)
            assertEquals(listOf(DocumentCaptureSource.FILE_UPLOAD, DocumentCaptureSource.FILE_UPLOAD), f.uploadMethods)
            f.fail = ApiException(400, "Invalid photo", code = "invalid_id_photo")
            m.uploadCard(DocType.governmentId, photo) { fail("a rejected photo advanced") }
            runCurrent()
            assertNull(m.drafts.frames)
            assertEquals("documents.invalid_photo", m.state.value.errorKey)
        }
    }

    @Test
    fun watchlistConsentIsIndependentAndCanBeWithdrawn() = runTest {
        withModel { m, f ->
            f.session = f.session.copy(requiredChecks = listOf(CheckType.backgroundScreening), watchlistMonitoringOffered = true)
            m.load()
            runCurrent()
            m.begin()
            m.consent(language = "fr", allowMonitoring = true)
            runCurrent()
            assertEquals(listOf("session", "consent:[identity, biometric, background]", "create", "monitoring:fr"), f.calls)
            assertEquals(Route.Step(Destination.Checklist), m.state.value.route)
            assertTrue(m.state.value.canWithdrawMonitoring)
            m.withdrawMonitoring()
            runCurrent()
            assertEquals("monitoring:withdraw", f.calls.last())
            assertEquals(MonitoringPreference.WITHDRAWN, m.state.value.monitoringPreference)
            assertFalse(m.state.value.canWithdrawMonitoring)
        }
    }

    @Test
    fun failedOptionalMonitoringDoesNotBlockVerificationOrWithdrawal() = runTest {
        withModel { m, f ->
            f.session = f.session.copy(watchlistMonitoringOffered = true)
            f.monitoringError = ApiException(503, "fixture unavailable")
            m.load()
            runCurrent()
            m.begin()
            m.consent(allowMonitoring = true)
            runCurrent()
            assertEquals(Route.Step(Destination.Checklist), m.state.value.route)
            assertEquals(MonitoringPreference.UNCONFIRMED, m.state.value.monitoringPreference)
            assertTrue(m.state.value.canWithdrawMonitoring)
        }
    }

    @Test
    fun resumedVerificationCanWithdrawEvenWhenNewMonitoringConsentIsUnavailable() = runTest {
        withModel { m, f ->
            resume(f)
            f.session = f.session.copy(caseStatus = CaseStatus.approved, watchlistMonitoringEnrolled = true)
            m.load()
            runCurrent()
            assertEquals(Route.Step(Destination.Status), m.state.value.route)
            assertTrue(m.state.value.canWithdrawMonitoring)
            m.withdrawMonitoring()
            runCurrent()
            assertEquals("monitoring:withdraw", f.calls.last())
            assertEquals(MonitoringPreference.WITHDRAWN, m.state.value.monitoringPreference)
        }
    }

    @Test
    fun resumedMetadataSaveReturnsToChecklistAfterRefetch() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.YourName)
            m.saveName("Ama", "", "Mensah")
            runCurrent()
            assertEquals(Route.Step(Destination.Checklist), m.state.value.route)
            assertEquals("session", f.calls.last())
        }
    }

    @Test
    fun partialSelfieNeverUploadsAndCenterIsLast() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.uploadSelfie(mapOf("center" to CapturedPhoto(byteArrayOf(1))))
            runCurrent()
            assertFalse(f.calls.any { it.startsWith("upload") })
            m.uploadSelfie(
                SelfieRole.all.associateWith { role ->
                    val method = if (role == "center") DocumentCaptureSource.MANUAL else DocumentCaptureSource.AUTOMATIC
                    CapturedPhoto(byteArrayOf(1), method)
                },
            )
            runCurrent()
            assertEquals(listOf(DocumentCaptureSource.AUTOMATIC, DocumentCaptureSource.AUTOMATIC, DocumentCaptureSource.MANUAL), f.uploadMethods)
            assertEquals(
                listOf(
                    "upload:selfie:left",
                    "upload:selfie:right",
                    "upload:selfie:center",
                    "biometric",
                ),
                f.calls.takeLast(4),
            )
        }
    }

    @Test
    fun interruptedSelfieRetriesOnlyUnacknowledgedFramesAndProcessing() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.Selfie)
            val frames = SelfieRole.all.associateWith { CapturedPhoto(byteArrayOf(1)) }
            f.failedUploadRole = "right"
            m.uploadSelfie(frames)
            runCurrent()
            assertEquals(listOf("upload:selfie:left", "upload:selfie:right"), f.calls.takeLast(2))
            assertTrue(m.acceptedCaptures.items.isEmpty())
            f.failedUploadRole = null
            f.biometricError = ApiException(503, "Processing unavailable")
            m.uploadSelfie(frames)
            runCurrent()
            assertEquals(Route.Step(Destination.Selfie), m.state.value.route)
            f.biometricError = null
            m.uploadSelfie(frames)
            runCurrent()
            assertEquals(
                listOf("upload:selfie:left", "upload:selfie:right", "upload:selfie:right", "upload:selfie:center", "biometric", "biometric"),
                f.calls.filter { it.startsWith("upload") || it == "biometric" },
            )
            assertEquals(listOf(frames.getValue("left").uploadId, frames.getValue("right").uploadId,
                frames.getValue("right").uploadId, frames.getValue("center").uploadId), f.uploadIds)
            assertEquals(Route.Step(Destination.Checklist), m.state.value.route)
        }
    }

    @Test
    fun duplicateSaveIsIgnoredWhileBusy() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.YourName)
            f.gate = CompletableDeferred()
            m.saveName("Ama", "", "Mensah")
            m.saveName("Ama", "", "Mensah")
            runCurrent()
            assertEquals(Route.Step(Destination.YourName), m.state.value.route)
            assertEquals(1, f.calls.count { it.startsWith("metadata") })
            f.gate!!.complete(Unit)
            runCurrent()
        }
    }

    @Test
    fun systemBackWhileBusyDoesNotCancelOrNavigateAndSaveCanFinish() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.YourName)
            m.drafts.first = "Ama"
            f.gate = CompletableDeferred()
            m.saveName("Ama", "", "Mensah")
            runCurrent()
            assertTrue(m.state.value.busy)
            val path = m.state.value.path
            m.back()
            assertEquals(path, m.state.value.path)
            assertNull(m.state.value.result)
            assertTrue(m.state.value.busy)
            assertEquals("Ama", m.drafts.first)
            f.gate!!.complete(Unit)
            runCurrent()
            assertNull(m.state.value.result)
            assertFalse(m.state.value.busy)
            assertEquals(Route.Step(Destination.Checklist), m.state.value.route)
            assertEquals(1, f.calls.count { it.startsWith("metadata") })
        }
    }

    @Test
    fun submitStoresClearedEmailAndCloseEmitsOnceWithSubmittedStatus() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.submit(false, "old@example.com")
            runCurrent()
            m.close()
            m.close()
            assertTrue(
                f.calls.first { it.startsWith("metadata") }.contains("\"report_email\":\"\"")
            )
            assertEquals(IdentifiedResult.Completed("c", "submitted"), m.state.value.result)
        }
    }

    @Test
    fun addressIsSavedBeforeUploadAndPagesAreBounded() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            repeat(5) {
                m.uploadAddressPage(byteArrayOf(1), "image/jpeg")
                runCurrent()
            }
            assertEquals(4, m.state.value.pages)
            assertEquals(
                listOf(
                    "upload:proof_of_address:null",
                    "upload:proof_of_address:page_2",
                    "upload:proof_of_address:page_3",
                    "upload:proof_of_address:page_4",
                ),
                f.calls.filter { it.startsWith("upload") },
            )
            assertTrue(
                f.calls.indexOfFirst { it.startsWith("metadata") } <
                    f.calls.indexOfFirst { it.startsWith("upload") }
            )
        }
    }

    @Test
    fun pollingStopsAtFinalStatus() = runTest {
        withModel { m, f ->
            resume(f)
            f.session = f.session.copy(caseStatus = "approved")
            f.current = f.current.copy(status = "approved")
            m.load()
            runCurrent()
            m.startPolling()
            runCurrent()
            advanceTimeBy(15000)
            runCurrent()
            assertEquals(1, f.calls.count { it == "case" })
        }
    }

    @Test
    fun closeCancelsSuspendedSaveWithoutLaterNavigation() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.YourName)
            f.gate = CompletableDeferred()
            m.saveName("Ama", "", "Mensah")
            runCurrent()
            m.close()
            f.gate!!.complete(Unit)
            runCurrent()
            assertEquals(IdentifiedResult.Cancelled, m.state.value.result)
            assertEquals(Route.Step(Destination.YourName), m.state.value.route)
            assertEquals(1, f.calls.count { it == "session" })
            assertEquals(IdentifiedResult.Cancelled, m.takeResult())
            assertNull(m.takeResult())
        }
    }

    @Test
    fun recreationDoesNotReloadOrLoseMemoryDrafts() = runTest {
        withModel { m, f ->
            m.loadIfNeeded()
            runCurrent()
            m.begin()
            m.drafts.first = "Ama"
            m.drafts.frames = mapOf("image" to CapturedPhoto(byteArrayOf(1), DocumentCaptureSource.MANUAL))
            m.loadIfNeeded()
            runCurrent()
            assertEquals(1, f.calls.count { it == "session" })
            assertEquals(Route.Consent, m.state.value.route)
            assertEquals("Ama", m.drafts.first)
            val retained = requireNotNull(m.drafts.frames?.get("image"))
            assertArrayEquals(byteArrayOf(1), retained.bytes)
            assertEquals(DocumentCaptureSource.MANUAL, retained.method)
        }
    }

    @Test
    fun refusedExhaustedPageCannotBeRetried() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            f.fail = ApiException(422, "Please contact support", true)
            m.uploadAddressPage(byteArrayOf(1), "image/jpeg")
            runCurrent()
            m.uploadAddressPage(byteArrayOf(2), "image/jpeg")
            runCurrent()
            assertTrue(m.state.value.exhausted)
            assertEquals("Please contact support", m.state.value.addressRefusal)
            assertEquals(1, f.calls.count { it.startsWith("upload") })
            assertEquals(0, m.state.value.pages)
        }
    }

    @Test
    fun invalidAndExpiredSessionsFinishWhileUnavailableCanRetry() = runTest {
        for ((code, message, expected) in
            listOf(
                Triple(404, "unknown", IdentifiedError.SessionInvalid),
                Triple(401, "session expired", IdentifiedError.SessionExpired),
            )) {
            withModel { m, f ->
                f.fail = ApiException(code, message)
                m.load()
                runCurrent()
                assertEquals(IdentifiedResult.Failed(expected), m.state.value.result)
            }
        }
        withModel { m, f ->
            f.fail = ApiException(503, "offline")
            m.load()
            runCurrent()
            assertEquals(Stage.UNAVAILABLE, m.state.value.stage)
            assertNull(m.state.value.result)
            f.fail = null
            m.load()
            runCurrent()
            assertEquals(Stage.READY, m.state.value.stage)
        }
    }

    @Test
    fun tooLargePreparedFileShowsErrorWithoutUploading() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            m.importAddressPage {
                ByteArray(m.state.value.policy.maxSizeBytes + 1) to "application/pdf"
            }
            runCurrent()
            assertEquals("poa.too_large", m.state.value.errorKey)
            assertFalse(f.calls.any { it.startsWith("upload") })
        }
    }

    @Test
    fun exhaustedRefusalSurvivesAddressChangeResolveAndConfirmation() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            f.fail =
                ApiException(422, "No attempts left. Contact the business that sent you.", true)
            m.uploadAddressPage(byteArrayOf(1), "image/jpeg")
            runCurrent()
            f.fail = null
            m.changeAddress()
            m.resolveAddress("GA-184-9124")
            runCurrent()
            assertEquals(
                "No attempts left. Contact the business that sent you.",
                m.state.value.addressRefusal,
            )
            m.confirmCandidate()
            runCurrent()
            assertEquals("GA1849124", m.state.value.address?.code)
            assertTrue(m.state.value.exhausted)
            assertEquals(
                "No attempts left. Contact the business that sent you.",
                m.state.value.addressRefusal,
            )
            m.uploadAddressPage(byteArrayOf(2), "image/jpeg")
            runCurrent()
            assertEquals(1, f.calls.count { it.startsWith("upload") })
        }
    }

    @Test
    fun failedReviewRefreshOffersRetryWithCachedMissingDocumentsAndRetryReplacesThem() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.refreshChecklist()
            runCurrent()
            m.open(Destination.Review)
            f.fail = ApiException(503, "Temporarily unavailable")
            m.loadCase()
            runCurrent()
            assertNotNull(m.state.value.current)
            assertTrue(m.state.value.current!!.documents.isEmpty())
            assertTrue(m.state.value.canRetryReview)
            assertEquals("Temporarily unavailable", m.state.value.error)
            f.fail = null
            f.current =
                f.current.copy(documents = listOf(VerificationDocument(docType = "government_id")))
            m.loadCase()
            runCurrent()
            assertFalse(m.state.value.canRetryReview)
            assertNull(m.state.value.error)
            assertTrue(FlowRules.hasDocument(m.state.value.current!!, "government_id"))
        }
    }

    @Test
    fun addressCameraPhotoWaitsForAcceptanceBeforeUploading() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.ProofOfAddress)
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            val photo = byteArrayOf(1, 2, 3)
            m.previewAddressPhoto(photo)
            runCurrent()
            assertSame(photo, m.drafts.addressPhoto)
            assertEquals(0, m.state.value.pages)
            assertFalse(f.calls.any { it.startsWith("upload") })
            m.useAddressPhoto()
            m.useAddressPhoto()
            runCurrent()
            assertNull(m.drafts.addressPhoto)
            assertEquals(1, m.state.value.pages)
            assertEquals(
                listOf("upload:proof_of_address:null"),
                f.calls.filter { it.startsWith("upload") },
            )
        }
    }

    @Test
    fun pendingAddressPhotoIsClearedOnLeavingAndFinishingAndLateCaptureIsIgnored() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.ProofOfAddress)
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            m.previewAddressPhoto(byteArrayOf(1))
            assertNotNull(m.drafts.addressPhoto)
            m.back()
            assertNull(m.drafts.addressPhoto)
            m.previewAddressPhoto(byteArrayOf(2))
            assertNull(m.drafts.addressPhoto)
            m.open(Destination.ProofOfAddress)
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            m.previewAddressPhoto(byteArrayOf(3))
            assertNotNull(m.drafts.addressPhoto)
            m.close()
            assertNull(m.drafts.addressPhoto)
            m.previewAddressPhoto(byteArrayOf(4))
            assertNull(m.drafts.addressPhoto)
            assertFalse(f.calls.any { it.startsWith("upload") })
        }
    }

    @Test
    fun acceptedAddressPhotoPreservesExhaustedRefusalAndCannotBeRestaged() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.ProofOfAddress)
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            m.previewAddressPhoto(byteArrayOf(1))
            f.fail = ApiException(422, "No attempts left", true)
            m.useAddressPhoto()
            runCurrent()
            assertNull(m.drafts.addressPhoto)
            assertTrue(m.state.value.exhausted)
            assertEquals("No attempts left", m.state.value.addressRefusal)
            m.previewAddressPhoto(byteArrayOf(2))
            m.useAddressPhoto()
            runCurrent()
            assertNull(m.drafts.addressPhoto)
            assertEquals(1, f.calls.count { it.startsWith("upload") })
        }
    }

    @Test
    fun acceptedPdfThumbnailSurvivesNavigationAndClearsAtFinish() = runTest {
        withModel { m, f ->
            resume(f)
            m.load()
            runCurrent()
            m.open(Destination.ProofOfAddress)
            m.confirmAddress(StatedAddress("GA1839124", source = AddressSource.TYPED))
            runCurrent()
            m.uploadAddressPage(byteArrayOf(1, 2), "application/pdf")
            runCurrent()
            assertTrue(m.acceptedCaptures.items.single().pdf)
            assertNull(m.acceptedCaptures.items.single().jpeg)
            m.open(Destination.Review)
            assertEquals(1, m.acceptedCaptures.items.size)
            m.close()
            assertTrue(m.acceptedCaptures.items.isEmpty())
        }
    }

    @Test
    fun requiredEmailBlocksSubmissionUntilServerConfirmsOwnership() = runTest {
        withModel { m, f ->
            resume(f)
            f.session = f.session.copy(requiredChecks = listOf(CheckType.contactEmail))
            m.load(); runCurrent()
            m.submit(false, ""); runCurrent()
            assertFalse(f.calls.contains("submit"))
            assertEquals("contact.email.required", m.state.value.errorKey)
            f.emailStatus = ContactStatus(true, "ama@example.test")
            m.submit(false, ""); runCurrent()
            assertTrue(f.calls.contains("submit"))
        }
    }

    @Test
    fun phoneProofIsSeparateAndChangingTheNumberClearsItsChallenge() = runTest {
        withModel { m, f ->
            resume(f)
            f.session = f.session.copy(requiredChecks = listOf(CheckType.contactEmail, CheckType.contactPhone))
            f.emailStatus = ContactStatus(true, "ama@example.test")
            m.load()
            runCurrent()
            m.submit(false, "")
            runCurrent()
            assertEquals("contact.phone.required", m.state.value.errorKey)
            assertFalse(f.calls.any { it == "submit" || it.startsWith("metadata:") })

            m.open(Destination.Review)
            m.openContact(ContactChannel.PHONE)
            m.requestContactCode(ContactChannel.PHONE, "+233 (20) 000-0000", nowMillis = 1_000)
            runCurrent()
            m.changeContactDestination(ContactChannel.PHONE)
            m.verifyContactCode(ContactChannel.PHONE, "123456", nowMillis = 2_000)
            runCurrent()
            assertFalse(f.calls.any { it.startsWith("contact-verify:") })

            m.requestContactCode(ContactChannel.PHONE, "+233 20 000 0001", nowMillis = 32_000)
            runCurrent()
            m.verifyContactCode(ContactChannel.PHONE, "654321", nowMillis = 33_000)
            runCurrent()
            assertTrue(f.calls.contains("contact-request:phone:+233200000000"))
            assertTrue(f.calls.contains("contact-verify:phone:+233200000001:654321"))
            assertEquals(Route.Step(Destination.Review), m.state.value.route)
            assertFalse(m.state.value.path.contains(Route.Step(Destination.ContactPhone)))
            m.submit(false, "")
            runCurrent()
            assertEquals(1, f.calls.count { it == "submit" })
        }
    }

    @Test
    fun phoneConsentRecordsTheLocalizedWordingVersion() = runTest {
        withModel { m, f ->
            f.session = f.session.copy(requiredChecks = listOf(CheckType.contactPhone), requiredDocuments = emptyList())
            m.load()
            runCurrent()
            m.consent(ConsentVersion.localized("fr"))
            runCurrent()
            assertEquals("2026-11-23-native-fr-phone", f.consentVersion)
            assertTrue(f.calls.contains("consent:[identity]"))
        }
    }

    @Test
    fun resendCooldownAndExpiredCodeDoNotCallVerify() = runTest {
        withModel { m, f ->
            resume(f)
            f.session = f.session.copy(requiredChecks = listOf(CheckType.contactEmail))
            m.load(); runCurrent()
            m.requestContactCode(ContactChannel.EMAIL, "ama@example.test", nowMillis = 1_000); runCurrent()
            m.requestContactCode(ContactChannel.EMAIL, "ama@example.test", nowMillis = 10_000); runCurrent()
            assertEquals(1, f.calls.count { it.startsWith("contact-request:") })
            m.requestContactCode(ContactChannel.EMAIL, "ama@example.test", nowMillis = 31_001); runCurrent()
            assertEquals(2, f.calls.count { it.startsWith("contact-request:") })
            m.verifyContactCode(ContactChannel.EMAIL, "123456", nowMillis = Long.MAX_VALUE); runCurrent()
            assertFalse(f.calls.any { it.startsWith("contact-verify:") })
            assertNull(m.state.value.contact(ContactChannel.EMAIL).challengeId)
        }
    }

    @Test
    fun serverRateLimitDelaysAnotherRequest() = runTest {
        withModel { m, f ->
            resume(f)
            m.load(); runCurrent()
            f.requestError = ApiException(429, "too many contact codes; try later")
            m.requestContactCode(ContactChannel.EMAIL, "ama@example.test", nowMillis = 1_000); runCurrent()
            assertEquals(61_000L, m.state.value.contact(ContactChannel.EMAIL).resendAtMillis)
            m.requestContactCode(ContactChannel.EMAIL, "ama@example.test", nowMillis = 20_000); runCurrent()
            assertEquals(1, f.calls.count { it.startsWith("contact-request:") })
        }
    }
}
