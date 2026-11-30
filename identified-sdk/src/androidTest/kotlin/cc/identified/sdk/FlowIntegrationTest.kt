package cc.identified.sdk

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.provider.MediaStore
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.platform.app.InstrumentationRegistry
import cc.identified.sdk.capture.CaptureKind
import cc.identified.sdk.capture.CaptureOverrides
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/**
 * Exercises the real Activity, Compose screens, API client and result contract. Camera fixtures
 * replace hardware only, with explicit debug-only injection.
 */
@RunWith(AndroidJUnit4::class)
class FlowIntegrationTest {
    @get:Rule val compose = createEmptyComposeRule()
    private lateinit var server: MockWebServer
    private var scenario: ActivityScenario<IdentifiedActivity>? = null
    private lateinit var backend: FixtureBackend

    @Before
    fun setup() {
        backend = FixtureBackend()
        server =
            MockWebServer().apply {
                dispatcher = backend
                start()
            }
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val bytes =
            ByteArrayOutputStream()
                .also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                .toByteArray()
        bitmap.recycle()
        CaptureOverrides.frames = { kind ->
            if (kind == CaptureKind.SELFIE)
                mapOf("center" to bytes, "left" to bytes, "right" to bytes)
            else mapOf("image" to bytes)
        }
    }

    @After
    fun cleanup() {
        scenario?.close()
        CaptureOverrides.frames = null
        server.shutdown()
    }

    private fun launch(appearance: Appearance = Appearance()) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent =
            IdentifiedVerification.Contract()
                .createIntent(
                    context,
                    IdentifiedConfiguration("fixture-token", server.url("/").toString(), appearance),
                )
        scenario = ActivityScenario.launchActivityForResult(intent)
    }

    private fun mappedTag(name: String) =
        "identified-" +
            when (name) {
                "begin" -> "continue"
                "address-find" -> "find-address"
                else -> name
            }

    private fun tag(name: String) = compose.onNodeWithTag(mappedTag(name))

    private fun awaitTag(name: String) {
        try {
            compose.waitUntil(15_000) {
                runCatching {
                        compose
                            .onAllNodesWithTag(mappedTag(name))
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                    .getOrDefault(false)
            }
        } catch (error: Throwable) {
            val hierarchy =
                runCatching { compose.onRoot().printToString() }.getOrElse { it.message.orEmpty() }
            val ended = if (scenario?.state == androidx.lifecycle.Lifecycle.State.DESTROYED)
                runCatching { scenario!!.result.let { IdentifiedVerification.Contract().parseResult(it.resultCode, it.resultData) } }.getOrNull() else null
            throw AssertionError(
                "Missing tag ${mappedTag(name)}; activity=${scenario?.state}; requests=${backend.requests.map { it.path }}; result=$ended; hierarchy=$hierarchy",
                error,
            )
        }
    }

    private fun tap(name: String) {
        awaitTag(name)
        compose.waitUntil(15_000) {
            runCatching {
                    compose
                        .onAllNodes(hasTestTag(mappedTag(name)) and isEnabled())
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
                .getOrDefault(false)
        }
        runCatching { tag(name).performScrollTo() }
        tag(name).performClick()
    }

    private fun awaitText(text: String) {
        compose.waitUntil(15_000) {
            runCatching { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
                .getOrDefault(false)
        }
    }

    private fun tapText(text: String) {
        awaitText(text)
        runCatching { compose.onNodeWithText(text).performScrollTo() }
        compose.onNodeWithText(text).performClick()
    }

    private fun awaitResult(): IdentifiedResult {
        compose.waitUntil(15_000) {
            scenario!!.state == androidx.lifecycle.Lifecycle.State.DESTROYED
        }
        val result = scenario!!.result
        assertEquals(Activity.RESULT_OK, result.resultCode)
        return IdentifiedVerification.Contract().parseResult(result.resultCode, result.resultData)
    }

    @Test
    fun invalidAndExpiredSessionsReturnTypedFailure() {
        backend.failure = "session expired"
        launch()
        assertEquals(IdentifiedResult.Failed(IdentifiedError.SessionExpired), awaitResult())
        assertEquals(1, backend.requests.size)
        assertEquals("Bearer fixture-token", backend.requests.single().getHeader("Authorization"))
    }

    @Test
    fun unknownSessionReturnsInvalid() {
        backend.failure = "invalid session token"
        launch()
        assertEquals(IdentifiedResult.Failed(IdentifiedError.SessionInvalid), awaitResult())
    }

    @Test
    fun activityIsPrivateAndSecureAndRotationKeepsSessionInMemory() {
        launch()
        awaitTag("begin")
        scenario!!.onActivity {
            assertTrue(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            assertFalse(it.intent.extras.toString().contains("fixture-token"))
            @Suppress("DEPRECATION")
            val info = it.packageManager.getActivityInfo(it.componentName, 0)
            assertFalse(info.exported)
        }
        scenario!!.recreate()
        awaitTag("begin")
        tap("close")
        assertEquals(IdentifiedResult.Cancelled, awaitResult())
    }

    @Test
    fun sessionLanguageSelectsFrenchConsentWithoutChangingTheActivityLocale() {
        backend.flowLocale = "fr-CA"
        backend.publishedCopy = true
        backend.requirePhone = true
        backend.offerInstallationRecognition = true
        val appLocales = ApplicationProvider.getApplicationContext<Context>().resources.configuration.locales
        launch()
        awaitText("Accueil Canada de Test business")
        awaitText("Welcome details from Test business")
        tapText("Commencer la vérification")
        compose.onNodeWithText("Consentement et confidentialité").assertExists()
        tap("installation-opt-in")
        tap("consent-toggle")
        tap("continue")
        compose.waitUntil(15_000) { backend.requests.any { it.path == "/api/v1/sessions/app-installation-signal" } }
        val consent = backend.requests.single { it.path == "/api/v1/sessions/consent" }
        assertEquals("2026-11-23-native-fr-phone", JSONObject(consent.body.clone().readUtf8()).getString("version"))
        val installation = backend.requests.single { it.path == "/api/v1/sessions/app-installation-signal" }
        assertEquals("2026-11-24-app-installation-fr", JSONObject(installation.body.clone().readUtf8()).getString("version"))
        scenario!!.onActivity {
            assertEquals(appLocales, it.applicationContext.resources.configuration.locales)
            assertEquals(appLocales, it.resources.configuration.locales)
        }
        awaitText("Liste de Test business")
        awaitText("Checklist details from Test business")
        tap("continue")
        awaitTag("first-name")
        tag("first-name").performTextInput("Ama")
        tag("last-name").performTextInput("Mensah")
        closeSoftKeyboard()
        tap("continue")
        tap("dob")
        tap("dob-confirm")
        awaitTag("id-number")
        tag("id-number").performTextInput("GHA-123456789-0")
        closeSoftKeyboard()
        tap("continue")
        awaitText("Capture test frame")
        compose.onNodeWithText("Retour").assertExists()
        assertTrue(backend.uploads.isEmpty())
    }

    @Test
    fun languageChoiceSurvivesRecreationAndClearsPendingConsentForNewWording() {
        backend.flowLocale = "fr-CA"
        backend.publishedCopy = true
        backend.offerInstallationRecognition = true
        launch()
        tapText("Commencer la vérification")
        tap("consent-toggle")
        tap("installation-opt-in")
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        tapText("English")
        scenario!!.recreate()
        awaitText("Welcome from Test business")
        tapText("Begin verification")
        compose.onNodeWithText("Consent & privacy").assertExists()
        tag("consent-toggle").assertIsOff()
        tag("installation-opt-in").assertIsOff()
        assertFalse(backend.requests.any { it.path == "/api/v1/sessions/consent" })
        tap("consent-toggle")
        tap("continue")
        compose.waitUntil(15_000) { backend.requests.any { it.path == "/api/v1/sessions/consent" } }
        val consent = backend.requests.single { it.path == "/api/v1/sessions/consent" }
        assertEquals("2026-11-23-native", JSONObject(consent.body.clone().readUtf8()).getString("version"))
    }

    @Test
    fun resumedSubmittedCaseShowsStatusAndReturnsItsLatestValue() {
        backend.resumed = true
        backend.caseStatus = "manual_review"
        launch()
        tap("done")
        assertEquals(IdentifiedResult.Completed("case-1", "manual_review"), awaitResult())
    }

    @Test
    fun approvedCaseKeepsItsActualOutcomeWhenCompletionMessagesArePublished() {
        backend.resumed = true
        backend.caseStatus = "approved"
        backend.publishedCopy = true
        launch()
        awaitText("You’re verified")
        compose.onNodeWithText("Submitted to Test business").assertDoesNotExist()
        tap("done")
        assertEquals(IdentifiedResult.Completed("case-1", "approved"), awaitResult())
    }

    @Test
    fun optionalPublishedLanguageUsesEnglishForBundledConsent() {
        backend.publishedCopy = true
        launch()
        tap("language-pt-BR")
        awaitText("Boas-vindas de Test business")
        tapText("Begin verification")
        compose.onNodeWithText("Consent & privacy").assertExists()
    }

    @Test
    fun directIdIntakeResumesAtTheChecklistAfterReopening() {
        backend.omitIntroChecklist = true
        backend.collectName = false
        launch()
        tap("begin")
        tap("consent-toggle")
        tap("continue")
        awaitTag("id-number")
        compose.onNodeWithText("Your ID details").assertExists()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        assertEquals(IdentifiedResult.Cancelled, awaitResult())

        launch()
        tap("begin")
        awaitText("Just a few quick steps — it takes about a minute.")
        tap("continue")
        awaitTag("id-number")
        assertEquals(1, backend.requests.count { it.path == "/api/v1/sessions/consent" })
        assertEquals(1, backend.requests.count { it.path == "/api/verification/cases" && it.method == "POST" })
    }

    @Test
    fun passportIssuerResumesAndStateIdAddsTheBack() {
        backend.issuerFlow = true
        backend.omitIntroChecklist = true
        backend.collectName = false
        launch()
        tap("begin")
        tap("consent-toggle")
        tap("continue")
        // "Provide an ID": choosing a type moves on to the details.
        tap("id-type-passport")
        awaitTag("passport-issuer")
        tap("continue")
        awaitText("Select your passport issuer.")
        assertFalse(backend.requests.any { it.path == "/api/v1/sessions/metadata" })
        tap("passport-issuer")
        compose.onNodeWithText("Another issuer or I’m not sure").assertExists()
        tapText("United Kingdom")
        tap("continue")
        awaitText("Capture test frame")
        val first = backend.requests.single { it.path == "/api/v1/sessions/metadata" }
        assertEquals("GBR", JSONObject(first.body.clone().readUtf8()).getJSONObject("metadata").getString("passport_issuer"))
        tapText("Back")
        tap("close")
        assertEquals(IdentifiedResult.Cancelled, awaitResult())

        backend.caseStatus = "changes_requested"
        launch()
        tap("begin")
        tapText("Update ID details")
        tag("passport-issuer").assertTextContains("United Kingdom")
        // Back returns to the ID types without leaving the step.
        compose.onNodeWithContentDescription("Back").performClick()
        tap("id-type-state_id")
        tag("passport-issuer").assertDoesNotExist()
        tag("id-number").performTextInput("STATE0001")
        closeSoftKeyboard()
        tap("continue")
        awaitText("Back of ID")
        val last = backend.requests.last { it.path == "/api/v1/sessions/metadata" }
        val metadata = JSONObject(last.body.clone().readUtf8()).getJSONObject("metadata")
        assertEquals("state_id", metadata.getString("id_type"))
        assertFalse(metadata.has("passport_issuer"))
    }

    @SdkSuppress(minSdkVersion = 29)
    @Test
    fun publishedIdPhotoUploadUsesSystemPickerPreviewAndRetry() {
        backend.allowIdPhotoUpload = true
        backend.resumed = true
        backend.metadataComplete = true
        backend.interruptCaptures = true
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        val name = "identified-synthetic-id-${UUID.randomUUID()}.png"
        val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "image/png")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }))
        val bytes = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).let { bitmap ->
            try {
                ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            } finally {
                bitmap.recycle()
            }
        }
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            launch()
            tap("begin")
            tap("continue")
            tapText("Upload an ID photo")
            pickLocalTestPhoto(name)
            awaitTag("use-photo")
            awaitText("Choose another photo")
            assertTrue(backend.uploads.isEmpty())
            tap("use-photo")
            awaitText("Try again")
            tap("use-photo")
            awaitText("Just a few quick steps — it takes about a minute.")
            assertEquals(listOf("license_front"), backend.uploads)
            val attempts = backend.uploadAttempts.filter { it.first == "license_front" }
            assertEquals(2, attempts.size)
            assertEquals(attempts.first().second, attempts.last().second)
            val uploads = backend.requests.filter { it.path?.endsWith("/documents") == true }
            assertEquals(2, uploads.size)
            for (upload in uploads) {
                val body = upload.body.clone().readByteArray()
                val headers = String(body, Charsets.ISO_8859_1)
                val source = Regex("name=\"capture_source\"[^\\r\\n]*(?:\\r\\n[^\\r\\n]+)*\\r\\n\\r\\n([^\\r\\n]+)")
                    .find(headers)?.groupValues?.get(1)
                assertEquals("file_upload", source)
                assertTrue(headers.contains("Content-Type: image/png"))
                assertTrue(headers.contains(String(bytes, Charsets.ISO_8859_1)))
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }

    private fun pickLocalTestPhoto(name: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil(15_000) {
            automation.rootInActiveWindow?.packageName?.contains("documentsui", ignoreCase = true) == true
        }
        fun find(predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
            fun search(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
                if (predicate(node)) return node
                return (0 until node.childCount).firstNotNullOfOrNull { node.getChild(it)?.let(::search) }
            }
            return automation.rootInActiveWindow?.let(::search)
        }
        fun click(node: AccessibilityNodeInfo): Boolean {
            var current: AccessibilityNodeInfo? = node
            repeat(6) {
                val item = current ?: return false
                if (item.isClickable && item.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                current = item.parent
            }
            return false
        }
        val inRecent = find { it.text?.toString() == name }
        if (inRecent != null && click(inRecent)) return
        val drawer = find { it.contentDescription?.toString() == "Show roots" }
        if (drawer != null) {
            assertTrue(click(drawer))
            compose.waitUntil(8_000) { find { it.text?.toString() == "Downloads" }?.let(::click) == true }
        }
        compose.waitUntil(12_000) { find { it.text?.toString() == name }?.let(::click) == true }
    }

    @Test
    fun optionalWatchlistMonitoringCanBeWithdrawn() {
        backend.offerWatchlistMonitoring = true
        backend.screening = true
        launch()
        tap("begin")
        awaitTag("monitoring-opt-in")
        tag("monitoring-opt-in").assertIsOff()
        tap("monitoring-opt-in")
        tap("consent-toggle")
        tap("continue")
        tapText("Withdraw watchlist monitoring consent")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Watchlist monitoring is off for this verification.").fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(backend.monitoringEnrolled)
        assertEquals(listOf("POST", "DELETE"), backend.requests.filter {
            it.path == "/api/v1/sessions/watchlist-monitoring-consent"
        }.map { it.method })
    }

    @Test
    fun optionalInstallationRecognitionCanBeWithdrawn() {
        backend.offerInstallationRecognition = true
        launch()
        tap("begin")
        awaitTag("installation-opt-in")
        tag("installation-opt-in").assertIsOff()
        tap("installation-opt-in")
        tap("consent-toggle")
        tap("continue")
        tapText("Remove app recognition")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("App recognition is off for this verification.").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(backend.installationWithdrawn)
        assertEquals(listOf("POST", "DELETE"), backend.requests.filter {
            it.path == "/api/v1/sessions/app-installation-signal"
        }.map { it.method })
    }

    @Test
    fun requiredPhoneReachesReviewAfterCodeVerification() {
        backend.resumed = true
        backend.includeIdentity = true
        backend.requirePhone = true
        launch()
        tap("begin")
        tap("continue")
        awaitTag("contact-phone")
        tag("contact-send").assertIsNotEnabled()
        tag("contact-phone").performTextInput("+233 (20) 000-0000")
        closeSoftKeyboard()
        tap("contact-send")
        awaitTag("contact-code")
        tag("contact-code").performTextInput("123456")
        closeSoftKeyboard()
        tap("contact-verify")
        tap("submit")
        tap("done")
        assertEquals(IdentifiedResult.Completed("case-1", "manual_review"), awaitResult())
        val requestPaths = backend.requests.map { it.path }
        assertTrue(requestPaths.indexOf("/api/contact/phone/request") < requestPaths.indexOf("/api/contact/phone/verify"))
        assertTrue(requestPaths.indexOf("/api/contact/phone/verify") < requestPaths.indexOf("/api/verification/cases/case-1/submit"))
    }

    @Test
    fun fullStandardProfileSubmitsAllEvidenceInOrder() = runStandardProfile(retry = false)

    @Test
    fun interruptedCaptureRetriesKeepTheSameUploadIds() = runStandardProfile(retry = true)

    private fun runStandardProfile(retry: Boolean) {
        backend.interruptCaptures = retry
        backend.publishedCopy = !retry
        backend.omitIntroChecklist = !retry
        launch()
        tap("begin")
        tap("consent-toggle")
        tap("continue")
        if (!backend.omitIntroChecklist) tap("continue") // checklist to name
        awaitTag("first-name")
        tag("first-name").performTextInput("Ama")
        tag("last-name").performTextInput("Mensah")
        closeSoftKeyboard()
        tap("continue")
        tap("dob")
        tap("dob-confirm")
        awaitTag("id-number")
        tag("id-number").performTextInput("GHA-123456789-0")
        closeSoftKeyboard()
        tap("continue")
        repeat(2) { index ->
            compose.onNodeWithText("Upload an ID photo").assertDoesNotExist()
            tapText("Capture test frame")
            tap("use-photo")
            if (retry && index == 0) tapText("Try again")
        }
        tap("open-camera")
        tapText("Capture test frame")
        tap("use-photo")
        if (retry) {
            tapText("Try again")
            compose.waitUntil(15_000) {
                compose.onAllNodesWithText("Synthetic biometric service unavailable").fetchSemanticsNodes().isNotEmpty()
            }
            tapText("Try again")
        }
        tap("submit")
        if (backend.publishedCopy) {
            awaitText("Submitted to Test business")
            awaitText("Manual review required")
        }
        tap("done")
        assertEquals(IdentifiedResult.Completed("case-1", "manual_review"), awaitResult())
        assertEquals(
            listOf("license_front", "license_back", "selfie:left", "selfie:right", "selfie:center"),
            backend.uploads,
        )
        if (retry) {
            val attempts = backend.uploadAttempts
            assertEquals(
                listOf("license_front", "license_front", "license_back", "selfie:left", "selfie:right", "selfie:right", "selfie:center"),
                attempts.map { it.first },
            )
            assertEquals(5, attempts.map { it.second }.toSet().size)
            assertEquals(attempts[0].second, attempts[1].second)
            assertEquals(attempts[4].second, attempts[5].second)
            assertEquals(2, backend.biometricAttempts)
        }
        assertTrue(backend.requests.any { it.path?.endsWith("/checks/biometric") == true })
        assertTrue(backend.requests.all { it.getHeader("X-API-Key") == null })
    }

    @Test
    fun screeningResumeSavesAddressBeforePrimaryAndExtraPage() {
        backend.resumed = true
        backend.screening = true
        backend.includeIdentity = true
        launch()
        tap("begin")
        tap("continue")
        awaitTag("address-code")
        tag("address-code").performTextInput("GA1839124")
        tap("address-find") // server 503; unresolved typed address is accepted
        tapText("Take a photo instead")
        tapText("Capture test frame")
        awaitTag("use-photo")
        assertTrue("Camera evidence must wait for explicit acceptance", backend.uploads.isEmpty())
        tap("use-photo")
        tapText("Add another page")
        tapText("Capture test frame")
        awaitTag("use-photo")
        assertEquals(1, backend.uploads.size)
        tap("use-photo")
        tap("continue")
        tap("continue") // resumed checklist to review
        tap("submit")
        tap("done")
        assertEquals(IdentifiedResult.Completed("case-1", "manual_review"), awaitResult())
        val paths = backend.requests.map { it.path.orEmpty() }
        val addressIndex =
            backend.requests.indexOfFirst { it.body.clone().readUtf8().contains("stated_address") }
        val uploadIndex = paths.indexOfFirst { it.endsWith("/documents") }
        assertTrue(addressIndex >= 0 && addressIndex < uploadIndex)
        assertEquals(listOf("proof_of_address", "proof_of_address:page_2"), backend.uploads)
    }

    @Test
    fun requestedNameCorrectionUnlocksResubmission() {
        backend.resumed = true
        backend.includeIdentity = true
        backend.caseStatus = "changes_requested"
        launch()
        tap("begin")
        tapText("Update name")
        awaitTag("first-name")
        tag("first-name").performTextReplacement("Akosua")
        tap("continue")
        tap("continue")
        tap("submit")
        tap("done")
        assertEquals(IdentifiedResult.Completed("case-1", "manual_review"), awaitResult())
        assertTrue(backend.correctionApplied)
        assertTrue(backend.uploads.isEmpty())
    }

    @Test
    fun datePickerUsesTheHostsDarkSurfaceAndAccent() {
        backend.resumed = true
        backend.includeIdentity = true
        backend.caseStatus = "changes_requested"
        val palette = Palette.Dark.copy(surface = 0xFF123456, accent = 0xFF33AADD)
        launch(Appearance(dark = palette, colorScheme = ColorSchemePreference.DARK))
        tap("begin")
        tapText("Update ID details")
        // Synthetic fixture only: allow a pixel assertion in this test. The
        // production FLAG_SECURE behavior is asserted in a separate test.
        scenario!!.onActivity { it.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        tap("dob")
        awaitTag("dob-dialog")
        val image = tag("dob-dialog").captureToImage().toPixelMap()
        assertEquals(Color(palette.surface), image[image.width / 2, 2])
        var accentPixels = 0
        for (y in 0 until image.height step 2) for (x in 0 until image.width step 2) if (
            image[x, y] == Color(palette.accent)
        )
            accentPixels++
        assertTrue("Selected calendar date must use the host accent", accentPixels > 20)
        tap("dob-confirm")
        tap("close")
        assertEquals(IdentifiedResult.Cancelled, awaitResult())
    }

    @Test
    fun exhaustedAddressRefusalStaysVisibleAfterAddressChange() {
        backend.resumed = true
        backend.screening = true
        backend.includeIdentity = true
        backend.refuseAddress = true
        launch()
        tap("begin")
        tap("continue")
        awaitTag("address-code")
        tag("address-code").performTextInput("GA1839124")
        tap("address-find")
        tapText("Take a photo instead")
        tapText("Capture test frame")
        tap("use-photo")
        awaitTag("address-refusal")
        tag("address-refusal").assertTextEquals("Synthetic proof refused: no attempts remain")
        tapText("Change")
        awaitTag("address-code")
        tag("address-code").performTextReplacement("GA1849124")
        tap("address-find")
        awaitTag("address-refusal")
        tag("address-refusal").assertTextEquals("Synthetic proof refused: no attempts remain")
        compose.onNodeWithText("Take a photo instead").assertDoesNotExist()
        tap("close")
        assertEquals(IdentifiedResult.Cancelled, awaitResult())
    }
}

/** Synthetic data only. This is an API-contract fixture, not an OCR/biometric provider. */
private class FixtureBackend : Dispatcher() {
    @Volatile var failure: String? = null
    @Volatile var flowLocale: String? = null
    @Volatile var publishedCopy = false
    @Volatile var omitIntroChecklist = false
    @Volatile var collectName = true
    @Volatile var issuerFlow = false
    @Volatile var allowIdPhotoUpload = false
    @Volatile var metadataComplete = false
    @Volatile var resumed = false
    @Volatile var screening = false
    @Volatile var includeIdentity = false
    @Volatile var caseStatus = "draft"
    @Volatile var correctionApplied = false
    @Volatile var refuseAddress = false
    @Volatile var requirePhone = false
    @Volatile var offerInstallationRecognition = false
    @Volatile var offerWatchlistMonitoring = false
    @Volatile var monitoringEnrolled = false
    private var backgroundConsent = false
    @Volatile var installationWithdrawn = false
    private var installationRecorded = false
    private var phoneRequested = false
    private var phoneVerified = false
    private var first = ""
    private var last = ""
    private var idComplete = false
    private var selectedIdType = "passport"
    private var selectedIdNumber = "TEST1234"
    private var passportIssuer: String? = null
    private var created = false
    private var consent = false
    @Volatile var interruptCaptures = false
    @Volatile var biometricAttempts = 0
    val uploadAttempts = CopyOnWriteArrayList<Pair<String, UUID>>()
    val uploads = CopyOnWriteArrayList<String>()
    val requests = CopyOnWriteArrayList<RecordedRequest>()

    private fun response(data: JSONObject) =
        MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody(JSONObject().put("data", data).toString())

    private fun documents(): List<JSONObject> {
        val all =
            if (includeIdentity)
                listOf(
                    "license_front",
                    "license_back",
                    "selfie:left",
                    "selfie:right",
                    "selfie:center",
                ) + uploads
            else uploads
        return all.map { value ->
            JSONObject()
                .put("id", value)
                .put("doc_type", value.substringBefore(':'))
                .put("status", "uploaded")
                .apply { if (value.contains(':')) put("capture_role", value.substringAfter(':')) }
        }
    }

    private fun currentCase() =
        JSONObject()
            .put("id", "case-1")
            .put("status", caseStatus)
            .put("documents", JSONArray(documents()))
            .put("checks", JSONArray())

    override fun dispatch(request: RecordedRequest): MockResponse {
        requests += request
        val path = request.requestUrl!!.encodedPath
        failure?.let {
            return MockResponse()
                .setResponseCode(401)
                .setBody(JSONObject().put("error", it).toString())
        }
        if (path == "/api/v1/sessions/current") {
            val docs =
                (if (issuerFlow) mutableListOf("government_id", "selfie")
                else mutableListOf("license_front", "license_back", "selfie")).apply {
                    if (issuerFlow && selectedIdType == "state_id") add(1, "license_back")
                    if (screening) add("proof_of_address")
                }
            return response(
                JSONObject()
                    .put("id", "session-1")
                    .put("subject_ref", "synthetic-person")
                    .put(
                        "profile_key",
                        if (screening) "screening_identity" else "standard_identity",
                    )
                    .put("status", "active")
                    .put("required_documents", JSONArray(docs))
                    .put(
                        "required_checks",
                        JSONArray(
                            buildList {
                                addAll(listOf("id_document", "biometric_liveness", "biometric_face_match"))
                                if (screening) add("background_screening")
                                if (requirePhone) add("contact_phone")
                            }
                        ),
                    )
                    .put("collect_name", collectName)
                    .put("allowed_id_types", JSONArray(if (issuerFlow) listOf("passport", "state_id") else listOf("national_id")))
                    .put("consent_recorded", consent || resumed)
                    .put("watchlist_monitoring_offered", offerWatchlistMonitoring)
                    .put("watchlist_monitoring_enrolled", monitoringEnrolled)
                    .apply { if (offerInstallationRecognition) put("app_installation_signal_scope", "ba".repeat(32)) }
                    .put("identity_name_complete", !collectName || includeIdentity || metadataComplete || first.isNotEmpty())
                    .put("identity_details_complete", includeIdentity || metadataComplete || idComplete)
                    .put("first_name", first.ifEmpty { if (includeIdentity || metadataComplete) "Ama" else "" })
                    .put("last_name", last.ifEmpty { if (includeIdentity || metadataComplete) "Mensah" else "" })
                    .put("correction_applied", correctionApplied)
                    .put("branding", JSONObject().put("display_name", "Test business"))
                    .apply {
                        if (issuerFlow) put("id_details", JSONObject()
                            .put("dob", "1990-01-02").put("id_type", selectedIdType)
                            .put("id_number", selectedIdNumber).put("passport_issuer", passportIssuer))
                        if (flowLocale != null || publishedCopy || omitIntroChecklist || allowIdPhotoUpload) {
                            val template = JSONObject().put("version", 1).put("locale", flowLocale)
                            if (publishedCopy) template.put("config", JSONObject("""
                                {"copy_locale":"en","copy":{
                                    "entry_title":"Welcome from {{business}}","entry_body":"Welcome details from {{business}}",
                                    "checklist_body":"Checklist details from {{business}}",
                                    "completion_title":"Submitted to {{business}}"},
                                 "localized_copy":{
                                    "fr-CA":{"entry_title":"Accueil Canada de {{business}}","checklist_title":"Liste de {{business}}"},
                                    "pt-BR":{"entry_title":"Boas-vindas de {{business}}"}
                                 }}
                            """.trimIndent()))
                            if (omitIntroChecklist) {
                                val steps = buildList {
                                    add("consent")
                                    if (collectName) add("name")
                                    addAll(listOf("id_details", "documents", "selfie", "review", "status"))
                                }
                                template.put("steps", JSONArray(steps))
                            }
                            if (issuerFlow) template.put("config", JSONObject()
                                .put("ask_passport_issuer", true)
                                .put("allowed_passport_issuers", JSONArray(listOf("GHA", "GBR")))
                                .put("require_card_back", true))
                            if (allowIdPhotoUpload) template.put("config", (template.optJSONObject("config") ?: JSONObject())
                                .put("allow_id_photo_upload", true))
                            put("flow_template", template)
                        }
                        if (created || resumed) {
                            put("case_id", "case-1")
                            put("case_status", caseStatus)
                        }
                    }
            )
        }
        if (path == "/api/v1/sessions/consent") {
            consent = true
            if (offerWatchlistMonitoring) {
                val scopes = JSONObject(request.body.clone().readUtf8()).getJSONArray("scopes")
                backgroundConsent = (0 until scopes.length()).any { scopes.getString(it) == "background" }
            }
            return response(JSONObject())
        }
        if (offerWatchlistMonitoring && path == "/api/v1/sessions/watchlist-monitoring-consent") {
            if (request.method == "POST" && backgroundConsent && created) {
                val payload = JSONObject(request.body.clone().readUtf8())
                monitoringEnrolled = payload.optBoolean("accepted") &&
                    payload.optString("version") == "2026-11-24-watchlist-monitoring"
                if (monitoringEnrolled) return MockResponse().setResponseCode(204)
            } else if (request.method == "DELETE" && monitoringEnrolled) {
                monitoringEnrolled = false
                return MockResponse().setResponseCode(204)
            }
            return MockResponse().setResponseCode(400)
        }
        if (offerInstallationRecognition && path == "/api/v1/sessions/app-installation-signal") {
            if (request.method == "POST" && consent && created) {
                val payload = JSONObject(request.body.clone().readUtf8())
                installationRecorded = payload.optBoolean("accepted") &&
                    payload.optString("version") == "2026-11-24-app-installation" &&
                    Regex("[a-f0-9]{64}").matches(payload.optString("token"))
                if (installationRecorded) return MockResponse().setResponseCode(204)
            } else if (request.method == "DELETE" && installationRecorded) {
                installationWithdrawn = true
                return MockResponse().setResponseCode(204)
            }
            return MockResponse().setResponseCode(400)
        }
        if (requirePhone && path.startsWith("/api/contact/phone/")) {
            val number = "+233200000000"
            if (path.endsWith("/request")) {
                phoneRequested = JSONObject(request.body.clone().readUtf8()).optString("phone") == number
                if (!phoneRequested) return MockResponse().setResponseCode(400)
                return response(JSONObject().put("challenge_id", "ui-phone").put("expires_at", "2039-01-01T00:00:00Z"))
            }
            if (path.endsWith("/verify")) {
                val payload = JSONObject(request.body.clone().readUtf8())
                phoneVerified = phoneRequested && payload.optString("challenge_id") == "ui-phone" &&
                    payload.optString("code") == "123456"
                if (!phoneVerified) return MockResponse().setResponseCode(400)
            }
            return response(JSONObject().put("verified", phoneVerified).put("destination", if (phoneVerified) number else ""))
        }
        if (path == "/api/verification/cases" && request.method == "POST") {
            created = true
            return response(currentCase())
        }
        if (path == "/api/v1/sessions/metadata") {
            val meta = JSONObject(request.body.clone().readUtf8()).getJSONObject("metadata")
            if (meta.has("first_name")) first = meta.getString("first_name")
            if (meta.has("last_name")) last = meta.getString("last_name")
            if (meta.has("id_number")) idComplete = true
            if (issuerFlow && meta.has("id_type")) {
                selectedIdType = meta.getString("id_type")
                selectedIdNumber = meta.getString("id_number")
                passportIssuer = if (selectedIdType == "passport") meta.optString("passport_issuer").ifEmpty { null } else null
            }
            if (meta.has("first_name") || meta.has("id_number")) correctionApplied = true
            return response(JSONObject())
        }
        if (path.endsWith("/documents")) {
            val body = request.body.clone().readUtf8()
            fun field(name: String) =
                Regex("name=\"$name\"[^\r\n]*(?:\r\n[^\r\n]+)*\r\n\r\n([^\r\n]+)")
                    .find(body)
                    ?.groupValues
                    ?.get(1)
            val type = field("type").orEmpty()
            val role = field("capture_role")
            if (type == "proof_of_address" && refuseAddress)
                return MockResponse()
                    .setResponseCode(422)
                    .setBody(
                        "{\"error\":\"Synthetic proof refused: no attempts remain\",\"exhausted\":true}"
                    )
            val slot = type + (role?.let { ":$it" } ?: "")
            if (interruptCaptures) {
                val uploadId = runCatching { UUID.fromString(field("client_upload_id")) }.getOrNull()
                    ?: return MockResponse().setResponseCode(400).setBody("{\"error\":\"Invalid fixture upload ID\"}")
                val prior = uploadAttempts.firstOrNull { it.second == uploadId }
                uploadAttempts += slot to uploadId
                if (prior != null) {
                    if (prior.first != slot) return MockResponse().setResponseCode(409)
                    return MockResponse().setBody("{\"success\":true}")
                }
            }
            uploads += slot
            if (interruptCaptures && (slot == "license_front" || slot == "selfie:right")) {
                return MockResponse().setResponseCode(503).setBody("{\"error\":\"Synthetic upload response lost\"}")
            }
            return MockResponse().setBody("{\"success\":true}")
        }
        if (path.endsWith("/checks/biometric")) {
            biometricAttempts++
            if (interruptCaptures && biometricAttempts == 1) {
                return MockResponse().setResponseCode(503).setBody("{\"error\":\"Synthetic biometric service unavailable\"}")
            }
            return response(
                JSONObject().put("check_type", "biometric_face_match").put("status", "completed")
            )
        }
        if (path.endsWith("/submit")) {
            if (requirePhone && !phoneVerified) return MockResponse().setResponseCode(400)
            caseStatus = "manual_review"
            return response(JSONObject().put("case_id", "case-1").put("status", caseStatus))
        }
        if (path == "/api/verification/cases/case-1") return response(currentCase())
        if (path.contains("/addresses/"))
            return MockResponse().setResponseCode(503).setBody("{\"error\":\"lookup unavailable\"}")
        return MockResponse().setResponseCode(404).setBody("{\"error\":\"not found\"}")
    }
}
