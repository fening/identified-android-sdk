package cc.identified.sdk.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*
import cc.identified.sdk.platform.FilePreparation

@Composable
internal fun CaptureScreen(m: FlowViewModel, s: FlowState, startAt: String?, selfie: Boolean, openCamera: Boolean = false) {
    val c = LocalCopy.current
    val steps =
        FlowRules.documentSteps(s.session?.requiredDocuments.orEmpty(), CapturePhase.DOCUMENTS)
    val draft = m.drafts
    val newRoute = draft.captureRoute != s.route
    if (newRoute) {
        draft.clearImages()
        draft.captureRoute = s.route
        draft.captureIndex = steps.indexOf(startAt).coerceAtLeast(0)
    }
    var index by draft::captureIndex
    val type = if (selfie) DocType.selfie else steps.getOrNull(index) ?: return
    var frames by draft::frames
    val allowIdPhoto = !selfie && s.canUploadIdPhoto(type)
    // A checklist tap may request permission. Restored ID steps only open
    // automatically with an existing grant. An explicit close wins for that side.
    var cameraChoice by remember {
        mutableStateOf(if (newRoute && openCamera && startAt == type && !allowIdPhoto) index to true else null)
    }
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var cameraGranted by remember { mutableStateOf(hasCameraPermission(context)) }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) cameraGranted = hasCameraPermission(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val choice = cameraChoice?.takeIf { it.first == index }?.second
    val camera = choice ?: (!selfie && !s.busy && frames == null && cameraGranted &&
        s.caseId != null && s.session?.consentRecorded == true)
    val setCamera: (Boolean) -> Unit = { cameraChoice = index to it }
    val captured = frames
    val cardAspect = draft.cardCameraAspect ?: (4f / 3)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val requested = draft.pendingIdPhotoType
        draft.pendingIdPhotoType = null
        if (uri != null && requested == type && allowIdPhoto) {
            m.importIdPhoto(type) { FilePreparation.readIDPhoto(context, uri) }
        }
    }
    val choosePhoto = {
        if (allowIdPhoto) {
            draft.pendingIdPhotoType = type
            picker.launch(arrayOf("image/jpeg", "image/png"))
        }
    }
    val captureTitle = c.text(if (type == DocType.licenseBack) "capture.title.back" else "capture.title.front")
    val openCapture = {
        m.clearCaptureError()
        setCamera(true)
    }
    val closeCapture = {
        m.clearCaptureError()
        setCamera(false)
        frames = null
        draft.selfieUploadProgress = null
    }
    BackHandler(enabled = !s.busy && (camera || captured != null)) { closeCapture() }
    val accept: (Map<String, CapturedPhoto>) -> Unit = { result ->
        setCamera(false)
        if (selfie && !SelfieRole.all.all { result[it]?.bytes?.isNotEmpty() == true }) {
            m.errorKey("selfie.too_few")
        } else if (selfie) {
            frames = result
        } else if (result["image"] != null) {
            val image = result.getValue("image")
            val details = s.session?.idDetails
            val misses = draft.cardMisses[type] ?: 0
            val check = CardRetakePolicy.check(
                image.cardFound, misses, CardRetakePolicy.isExempt(details?.idType, details?.idCountry),
            )
            if (check != CardPhotoCheck.ACCEPTED) draft.cardMisses[type] = misses + 1
            frames = result + ("image" to image.copy(cardCheck = check))
        }
    }
    if (selfie && camera) {
        // The hosted selfie stays in the page: Back, the rounded viewfinder with the
        // live hint under it, and the shutter row pinned at the bottom.
        CameraScreen(
            CaptureKind.SELFIE,
            docLabel(type, c),
            accept,
            closeCapture,
            m::noCamera,
            inlineSelfie = { viewfinder, controls ->
                Shell(
                    m,
                    s,
                    lockup = false,
                    onBack = closeCapture,
                    footer = { controls() },
                ) { viewfinder() }
            },
        )
        return
    }
    if (selfie && s.busy) {
        Processing(
            listOf("selfie.processing.scanning", "selfie.processing.matching"),
            "selfie.processing.detail",
            m::close,
        )
        return
    }
    val filePhoto = !selfie && captured?.get("image")?.method == DocumentCaptureSource.FILE_UPLOAD
    val retryPhoto = !selfie && captured != null && !s.busy && s.error != null
    val continueToBack = !selfie && !filePhoto && s.mode == NavigationMode.FIRST_RUN &&
        (type == DocType.licenseFront || type == DocType.governmentId) &&
        steps.getOrNull(index + 1) == DocType.licenseBack && !s.canUploadIdPhoto(DocType.licenseBack)
    val use: () -> Unit = {
        if (selfie) {
            m.uploadSelfie(captured.orEmpty())
        } else
            captured?.get("image")?.let { image ->
                m.uploadCard(type, image) {
                    if (s.mode == NavigationMode.RESUME || index == steps.lastIndex)
                        m.completed(FlowScreen.DOCUMENTS)
                    else {
                        index++
                        frames = null
                        cameraChoice = if (continueToBack) index to true else null
                    }
                }
            }
        Unit
    }
    val content: @Composable (
        viewfinder: (@Composable () -> Unit)?,
        controls: (@Composable () -> Unit)?,
    ) -> Unit = { viewfinder, controls ->
        Shell(
            m,
            s,
            if (selfie) (if (captured != null) "selfie.review.title" else "selfie.title") else null,
            if (selfie && captured == null) "selfie.lede" else null,
            if (selfie) FlowScreen.SELFIE else FlowScreen.DOCUMENTS,
            compactTitle = if (selfie) captured != null else filePhoto || retryPhoto,
            titleCopy = when {
                selfie -> null
                filePhoto || retryPhoto -> c.text("confirm.title")
                else -> captureTitle
            },
            subtitleCopy = if (!selfie && !filePhoto && !retryPhoto) c.text("capture.clarity") else null,
            onBack = if (camera || captured != null) closeCapture else null,
            footer = {
                if (captured == null && !s.busy) {
                    if (selfie) {
                        Primary(c.text("brief.start_selfie"), tag = "identified-open-camera", action = openCapture)
                    } else {
                        if (allowIdPhoto) {
                            TextButton(
                                onClick = { setCamera(false); choosePhoto() },
                                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("identified-upload-instead"),
                            ) {
                                Text(c.text(if (controls == null) "documents.choose_photo" else "capture.upload_instead"))
                            }
                        }
                        if (controls != null) controls()
                        else CardShutterRow(c.text("brief.take_id_photo"), onShutter = openCapture, tag = "identified-open-camera")
                    }
                }
            },
        ) {
            if (captured != null) {
                CapturePreview(
                    data = captured[if (selfie) "center" else "image"]?.let { it.previewBytes ?: it.bytes },
                    label = if (selfie) c.text("selfie.review.alt") else c.text("camera.preview", docLabel(type, c)),
                    selfie = selfie,
                    onUse = use,
                    onRetake = {
                        closeCapture()
                        if (filePhoto) choosePhoto() else setCamera(true)
                    },
                    retakeLabel = if (filePhoto) c.text("documents.choose_another") else null,
                    retrying = s.error != null || s.errorKey != null,
                    inlineCard = !selfie,
                    originalDisplayAspect = captured["image"]?.originalDisplayAspect,
                    processing = s.busy,
                    cardCheck = if (selfie) CardPhotoCheck.ACCEPTED else captured["image"]?.cardCheck ?: CardPhotoCheck.ACCEPTED,
                )
                // The web keeps "Tips for a good photo" under the ID confirm too.
                if (!selfie && !filePhoto && !s.busy) CardCaptureTips(type, s.session?.idDetails?.idType)
            } else if (selfie) {
                SelfieBrief()
            } else {
                if (viewfinder != null) viewfinder()
                else CardCaptureFrame(
                    cardAspect,
                    openLabel = c.text("capture.open"),
                    onOpen = if (s.busy) null else openCapture,
                )
                if (s.busy) Body(c.text("documents.preparing"))
                else CardCaptureTips(type, s.session?.idDetails?.idType)
            }
            CapturedStrip(m.acceptedCaptures)
        }
    }
    if (!selfie && camera && captured == null && !s.busy) {
        CameraScreen(
            CaptureKind.CARD,
            docLabel(type, c),
            onCaptured = accept,
            onClose = closeCapture,
            onNoCamera = {
                if (allowIdPhoto) {
                    setCamera(false)
                    m.errorKey("documents.no_camera_upload")
                } else m.noCamera()
            },
            cardAspect = cardAspect,
            onCardAspect = { draft.cardCameraAspect = it },
            requestPermissionOnEntry = choice == true,
            inlineCard = content,
        )
    } else {
        content(null, null)
    }
}

@Composable
private fun CardCaptureTips(type: String, selectedIdType: String?) {
    val c = LocalCopy.current
    var expanded by remember { mutableStateOf(false) }
    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.semantics {
            stateDescription = c.text(if (expanded) "capture.tips.expanded" else "capture.tips.collapsed")
        },
        contentPadding = PaddingValues(horizontal = 4.dp),
    ) {
        Text(
            c.text("capture.tips"),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
        )
    }
    if (expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val prefix = if (type == DocType.licenseBack) "brief.license_back" else "brief.card"
            for (i in 1..3) {
                val key = if (i == 3 && type == DocType.licenseBack &&
                    selectedIdType in setOf("drivers_license", "state_id")) "capture.tips.barcode"
                else "$prefix.point$i"
                BriefPoint(c.text(key))
            }
        }
    }
}

@Composable
internal fun CapturePreview(
    data: ByteArray?,
    label: String,
    selfie: Boolean,
    onUse: () -> Unit,
    onRetake: () -> Unit,
    enabled: Boolean = true,
    retrying: Boolean = false,
    retakeLabel: String? = null,
    confirmBody: String? = null,
    inlineCard: Boolean = false,
    originalDisplayAspect: Float? = null,
    processing: Boolean = false,
    cardCheck: CardPhotoCheck = CardPhotoCheck.ACCEPTED,
) {
    val c = LocalCopy.current
    val bitmap =
        remember(data) {
            data?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
    val photoShape =
        // The web's rounded-2xl: twice the field radius.
        if (selfie) cardShape()
        else androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
    val useText = if (retrying) c.text("capture.retry_upload") else c.text("camera.use")
    val retakeText = retakeLabel ?: c.text(if (retrying && !selfie) "camera.retake_photo" else "camera.retake")
    Column(Modifier.fillMaxWidth()) {
        if (inlineCard) {
            if (bitmap != null) {
                val aspect = originalDisplayAspect ?: (bitmap.width.toFloat() / bitmap.height)
                CardCaptureFrame(aspect) {
                    Image(bitmap, label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
            if (processing) {
                Column(
                    Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Body(c.text("documents.uploading"))
                    Support(c.text("documents.uploading_detail"))
                }
                return@Column
            }
        } else if (bitmap != null) {
            val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
            val cap =
                (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .52f)
                    .dp
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth()
                        .height((maxWidth / ratio).coerceAtMost(cap))
                        .clip(photoShape)
                        .border(
                            if (selfie) 1.dp else 2.dp,
                            if (selfie) MaterialTheme.colorScheme.outline else infoTone(),
                            photoShape,
                        ),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Image(
                        bitmap,
                        label,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        if (selfie || inlineCard) {
            // The hosted review: 15px text with relaxed leading, then 52px pills
            // 16px below it (8px apart on the ID confirm, as on the web).
            Text(
                when {
                    selfie -> c.text("selfie.review.text")
                    cardCheck == CardPhotoCheck.RETAKE_REQUIRED -> c.text("card_check.retake")
                    cardCheck == CardPhotoCheck.KEEP_FOR_REVIEW -> c.text("card_check.keep")
                    else -> confirmBody ?: c.text("confirm.body")
                },
                style =
                    MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                        // CSS keeps the half-leading above the first line and below
                        // the last; Compose trims it by default.
                        lineHeightStyle =
                            if (selfie) MaterialTheme.typography.bodyMedium.lineHeightStyle
                            else androidx.compose.ui.text.style.LineHeightStyle(
                                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                            ),
                    ),
                color = if (cardCheck == CardPhotoCheck.ACCEPTED) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp)
                    .then(if (cardCheck == CardPhotoCheck.ACCEPTED) Modifier else Modifier.testTag("identified-card-check")),
            )
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (selfie) 10.dp else 8.dp),
            ) {
                val height = if (selfie) 50.dp else 52.dp
                if (cardCheck == CardPhotoCheck.RETAKE_REQUIRED) {
                    Primary(c.text("card_check.retake_button"), enabled, tag = "identified-retake", minHeight = height, action = onRetake)
                } else {
                    Primary(useText, enabled, tag = "identified-use-photo", minHeight = height, action = onUse)
                    Secondary(retakeText, enabled, tag = "identified-retake", minHeight = height, action = onRetake)
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!inlineCard) Text(
                    c.text("confirm.title"),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 25.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Text(
                    confirmBody ?: c.text("confirm.body"),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = faintTone(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Primary(useText, enabled, tag = "identified-use-photo", action = onUse)
                Secondary(retakeText, enabled, tag = "identified-retake", action = onRetake)
            }
        }
    }
}

/** "Let's make sure it's you": a face outline and two tips in one tonal group. */
@Composable
private fun SelfieBrief() {
    val c = LocalCopy.current
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SelfiePoseGuide()
        Column(
            Modifier.fillMaxWidth().clip(cardShape()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SelfieTip(c.text("selfie.tip.light"), sun = true)
            SelfieTip(c.text("selfie.tip.glasses"), sun = false)
        }
    }
}

@Composable
private fun SelfieTip(text: String, sun: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.background, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp).clearAndSetSemantics {}) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                val mid = center
                if (sun) {
                    drawCircle(ink, size.minDimension * .2f, mid, style = stroke)
                    for (i in 0 until 8) {
                        val a = Math.toRadians(i * 45.0)
                        val dx = kotlin.math.cos(a).toFloat()
                        val dy = kotlin.math.sin(a).toFloat()
                        drawLine(
                            ink,
                            androidx.compose.ui.geometry.Offset(mid.x + dx * size.width * .33f, mid.y + dy * size.width * .33f),
                            androidx.compose.ui.geometry.Offset(mid.x + dx * size.width * .46f, mid.y + dy * size.width * .46f),
                            1.7.dp.toPx(),
                            androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    }
                } else {
                    val r = size.width * .19f
                    val y = size.height * .56f
                    drawCircle(ink, r, androidx.compose.ui.geometry.Offset(size.width * .27f, y), style = stroke)
                    drawCircle(ink, r, androidx.compose.ui.geometry.Offset(size.width * .73f, y), style = stroke)
                    drawLine(
                        ink,
                        androidx.compose.ui.geometry.Offset(size.width * .44f, y - r * .3f),
                        androidx.compose.ui.geometry.Offset(size.width * .56f, y - r * .3f),
                        1.7.dp.toPx(),
                        androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            color = ink,
            modifier = Modifier.weight(1f),
        )
    }
}
