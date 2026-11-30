package cc.identified.sdk.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    // Only consume the checklist tap on first entry. A recreated Activity
    // retains the draft route and returns to the instructions.
    var camera by remember { mutableStateOf(newRoute && openCamera && startAt == type && !allowIdPhoto) }
    val context = LocalContext.current.applicationContext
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
    BackHandler(enabled = camera) { camera = false }
    if (camera) {
        CameraScreen(
            if (selfie) CaptureKind.SELFIE else CaptureKind.CARD,
            docLabel(type, c),
            title = if (selfie) null else captureTitle,
            onUpload =
                if (allowIdPhoto) {
                    {
                        camera = false
                        choosePhoto()
                    }
                } else null,
            onCaptured = { captured ->
                camera = false
                if (selfie && !SelfieRole.all.all { captured[it]?.bytes?.isNotEmpty() == true })
                    m.errorKey("selfie.too_few")
                else frames = captured
            },
            onClose = { camera = false },
            onNoCamera = {
                if (allowIdPhoto) {
                    camera = false
                    m.errorKey("documents.no_camera_upload")
                } else m.noCamera()
            },
        )
        return
    }
    if (s.busy) {
        if (selfie)
            Processing(
                listOf("selfie.processing.scanning", "selfie.processing.matching"),
                "selfie.processing.detail",
                m::close,
            )
        else Processing(
                listOf(if (s.preparingIdPhoto) "documents.preparing" else "documents.uploading"),
                if (s.preparingIdPhoto) null else "documents.uploading_detail",
                m::close,
            )
        return
    }
    val captured = frames
    val filePhoto = !selfie && captured?.get("image")?.method == DocumentCaptureSource.FILE_UPLOAD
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
                        camera = continueToBack
                    }
                }
            }
        Unit
    }
    Shell(
        m,
        s,
        if (selfie) "selfie.title" else null,
        if (selfie && captured == null) "selfie.lede" else null,
        if (selfie) FlowScreen.SELFIE else FlowScreen.DOCUMENTS,
        compactTitle = captured != null,
        titleCopy =
            when {
                selfie -> null
                captured != null -> captureTitle
                else -> docLabel(type, c)
            },
        footer = {
            if (captured == null) {
                Primary(c.text(if (selfie) "brief.start_selfie" else "brief.take_id_photo"), tag = "identified-open-camera") {
                    m.clearCaptureError()
                    camera = true
                }
                if (allowIdPhoto) Secondary(c.text("documents.choose_photo"), action = choosePhoto)
            }
        },
    ) {
        if (captured != null) {
            CapturePreview(
                data = captured[if (selfie) "center" else "image"]?.let { it.previewBytes ?: it.bytes },
                label =
                    if (selfie) c.text("selfie.review.alt")
                    else c.text("camera.preview", docLabel(type, c)),
                selfie = selfie,
                onUse = use,
                onRetake = {
                    frames = null
                    draft.selfieUploadProgress = null
                    m.clearCaptureError()
                    if (filePhoto) choosePhoto() else camera = true
                },
                retakeLabel = if (filePhoto) c.text("documents.choose_another") else null,
                useLabel = if (continueToBack) c.text("camera.use_and_take_back") else null,
                retrying = s.error != null || s.errorKey != null,
                confirmBody = if (type == DocType.licenseBack) c.text("confirm.body_back") else null,
            )
        } else {
            if (selfie) {
                SelfieBrief()
            } else {
                val prefix =
                    when {
                        type == DocType.licenseBack -> "brief.license_back"
                        type == DocType.governmentId -> "brief.government_id"
                        else -> "brief.license_front"
                    }
                val pointPrefix = if (type == DocType.licenseBack) prefix else "brief.card"
                // CaptureBrief owns this spacing rather than inheriting the shell's content gap.
                Column {
                    Body(c.text("$prefix.lead"))
                    Column(
                        modifier = Modifier.padding(top = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (i in 1..3) BriefPoint(c.text("$pointPrefix.point$i"))
                    }
                }
            }
        }
        CapturedStrip(m.acceptedCaptures)
    }
}

/**
 * Pending evidence stays in the scrolling body, as the hosted capture components do. An ID photo
 * gets the mockup's "Confirm before continuing" check under a blue outline; a selfie keeps its
 * side-by-side review pills.
 */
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
    useLabel: String? = null,
    confirmBody: String? = null,
) {
    val c = LocalCopy.current
    val bitmap =
        remember(data) {
            data?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        }
    val photoShape =
        if (selfie) androidx.compose.foundation.shape.RoundedCornerShape(LocalAppearance.current.cornerRadius.coerceAtLeast(0f).dp)
        else androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
    val useText = if (retrying) c.text("camera.retry") else useLabel ?: c.text("camera.use")
    val retakeText = retakeLabel ?: c.text(if (retrying && !selfie) "camera.retake_photo" else "camera.retake")
    Column(Modifier.fillMaxWidth()) {
        if (bitmap != null) {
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
        if (selfie) {
            Text(
                c.text("selfie.review.text"),
                style =
                    MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 24.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp, start = 4.dp, end = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    Secondary(retakeText, enabled, tag = "identified-retake", action = onRetake)
                }
                Box(Modifier.weight(1f)) {
                    Primary(useText, enabled, tag = "identified-use-photo", action = onUse)
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp).semantics(mergeDescendants = true) {},
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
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
        FaceOutlineArt(Modifier.fillMaxWidth().height(170.dp))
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
