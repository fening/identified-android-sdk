package cc.identified.sdk.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.identified.sdk.core.ChecklistItem
import cc.identified.sdk.core.ContactChannel
import cc.identified.sdk.core.Destination
import cc.identified.sdk.core.DocType
import cc.identified.sdk.core.FlowRules
import cc.identified.sdk.core.HostedSession
import cc.identified.sdk.core.IDDetailsInput
import cc.identified.sdk.core.IdCountries
import cc.identified.sdk.core.SelfieRole
import cc.identified.sdk.core.VerificationDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.concurrent.TimeUnit

@Composable
internal fun reviewPanelShape(): RoundedCornerShape =
    RoundedCornerShape((LocalAppearance.current.cornerRadius.coerceAtLeast(0f) * 4 / 3).dp)

@Composable
internal fun ReviewIdentity(
    session: HostedSession,
    open: (Destination) -> Unit,
    contacts: List<Pair<ContactChannel, Boolean?>> = emptyList(),
    openContact: (ContactChannel) -> Unit = {},
) {
    val c = LocalCopy.current
    val name = session.fullName?.takeIf { it.isNotBlank() } ?: listOfNotNull(
        session.firstName, session.middleName, session.lastName,
    ).filter { it.isNotBlank() }.joinToString(" ")
    val details = session.idDetails
    val number = details?.idNumber.orEmpty()
    val dob = details?.dob?.takeIf { it.isNotBlank() }
    if (name.isBlank() && number.isBlank() && dob == null && contacts.isEmpty()) return
    Surface(shape = reviewPanelShape(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth()) {
            if (name.isNotBlank()) ReviewValue(
                c.text("review.name"), name, c.text("review.edit_name"),
                if (FlowRules.collectsName(session)) ({ open(Destination.YourName) }) else null,
            )
            if (number.isNotBlank()) {
                if (name.isNotBlank()) HorizontalDivider(color = MaterialTheme.colorScheme.background)
                val idLabel = when (details?.idType) {
                    IDDetailsInput.nationalID -> IdCountries.country(details.idCountry).nationalIdLabel(c.language)
                    IDDetailsInput.passport -> c.idType(IDDetailsInput.passport)
                    else -> c.text("review.id_number")
                }
                ReviewValue(idLabel, number, c.text("review.edit_id"), { open(Destination.IdDetails) }, monospaced = true)
            }
            if (dob != null) {
                if (name.isNotBlank() || number.isNotBlank()) HorizontalDivider(color = MaterialTheme.colorScheme.background)
                val displayDate = IDDetailsInput.date(dob)?.takeIf { IDDetailsInput.dobString(it) == dob }
                    ?.let { SimpleDateFormat("d MMM yyyy", c.locale).format(it) } ?: dob
                ReviewValue(c.text("id.dob"), displayDate)
            }
            // Email and phone sit in the same card, as on the web: Confirmed, Checking… or Confirm.
            contacts.forEachIndexed { index, (channel, verified) ->
                if (index > 0 || name.isNotBlank() || number.isNotBlank() || dob != null)
                    HorizontalDivider(color = MaterialTheme.colorScheme.background)
                ContactValue(channel, verified) { openContact(channel) }
            }
        }
    }
}

@Composable
private fun ContactValue(channel: ContactChannel, verified: Boolean?, confirm: () -> Unit) {
    val c = LocalCopy.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp)
            .testTag("identified-review-contact-${channel.key}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            c.text(if (channel == ContactChannel.EMAIL) "review.email" else "review.phone"),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (verified) {
            true -> {
                val ok = androidx.compose.ui.graphics.Color(LocalPalette.current.success)
                Text(
                    c.text("review.contact.confirmed"),
                    style = MaterialTheme.typography.labelMedium,
                    color = ok,
                    modifier = Modifier.background(ok.copy(alpha = .12f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
            null -> Text(c.text("review.contact.checking"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            false -> TextButton(
                onClick = confirm,
                modifier = Modifier.semantics { contentDescription = c.text("contact.${channel.key}.verify") },
            ) {
                Text(c.text("review.contact.confirm"), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun ReviewValue(
    label: String,
    value: String,
    editLabel: String? = null,
    edit: (() -> Unit)? = null,
    monospaced: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .padding(start = 16.dp, end = if (edit == null) 16.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(2f).padding(vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
        Text(
            value,
            modifier = Modifier.weight(3f).padding(vertical = 10.dp),
            style = if (monospaced) style.copy(fontFamily = FontFamily.Monospace) else style,
            textAlign = TextAlign.End,
        )
        if (edit != null) {
            val ink = MaterialTheme.colorScheme.primary
            IconButton(
                onClick = edit,
                modifier = Modifier.size(48.dp).semantics { contentDescription = checkNotNull(editLabel) },
            ) {
                Canvas(Modifier.size(20.dp)) {
                    val unit = size.width / 24
                    val pencil = Path().apply {
                        moveTo(4 * unit, 20 * unit)
                        lineTo(5 * unit, 15 * unit)
                        lineTo(16 * unit, 4 * unit)
                        // The web icon's rounded tip (a2.8 2.8 0 0 1 4 4).
                        quadraticTo(22 * unit, 2 * unit, 20 * unit, 8 * unit)
                        lineTo(9 * unit, 19 * unit)
                        close()
                        moveTo(13.5f * unit, 6.5f * unit)
                        lineTo(17.5f * unit, 10.5f * unit)
                    }
                    drawPath(pencil, ink, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
internal fun ReviewRows(
    items: List<ChecklistItem>,
    documents: List<VerificationDocument>,
    captures: List<AcceptedCapture>,
) {
    val description = LocalCopy.current.text("review.documents")
    Column(
        Modifier.semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { item ->
                    val candidates = documents.filter {
                        it.docType == item.key && it.superseded != true && it.status != "rejected"
                    }
                    val frontal = if (item.key == DocType.selfie)
                        candidates.firstOrNull { it.captureRole == SelfieRole.center }
                    else null
                    val current = frontal ?: candidates.firstOrNull { it.captureRole.isNullOrEmpty() }
                    val capture = captures.firstOrNull { it.docType == item.key }
                    val available = current?.mediaPurgedAt == null
                    key(item.key, current?.id) {
                        ReviewDocument(
                            item,
                            capture.takeIf { available },
                            current?.fileUrl.takeIf { available },
                            Modifier.weight(1f),
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ReviewDocument(item: ChecklistItem, capture: AcceptedCapture?, previewURL: String?, modifier: Modifier) {
    val c = LocalCopy.current
    val label = when (item.key) {
        DocType.governmentId, DocType.licenseFront -> c.text("review.documents.front")
        DocType.licenseBack -> c.text("review.documents.back")
        DocType.selfie -> c.text("review.documents.selfie")
        DocType.proofOfAddress -> c.text("review.documents.address")
        else -> docLabel(item.key, c)
    }
    val thumbnailURL = previewURL.takeIf { item.complete && capture == null }
    val remote by key(thumbnailURL) {
        produceState<ByteArray?>(null) {
            if (thumbnailURL != null) value = withContext(Dispatchers.IO) { reviewThumbnail(thumbnailURL) }
        }
    }
    val data = capture?.jpeg ?: remote
    val bitmap = remember(item.complete, data) {
        if (item.complete && data != null) BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap()
        else null
    }
    val status = c.text(if (item.complete) "review.captured" else "review.missing")
    val tileShape = RoundedCornerShape(LocalAppearance.current.cornerRadius.coerceAtLeast(0f).dp)
    Surface(modifier, shape = tileShape, color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val error = MaterialTheme.colorScheme.error
            val thumbnailShape = RoundedCornerShape(4.dp)
            val thumbnailDecoration = if (item.complete) Modifier.background(sunkTone()) else Modifier.drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    error,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))),
                )
            }
            Box(
                Modifier.size(48.dp, 36.dp).clip(thumbnailShape).then(thumbnailDecoration),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) Image(
                    bitmap, c.text("camera.preview", label),
                    Modifier.fillMaxSize().testTag("identified-review-photo-${item.key}"),
                    contentScale = ContentScale.Crop,
                ) else if (item.complete) {
                    ReviewEvidenceGlyph(selfie = item.key == DocType.selfie)
                }
            }
            Column(Modifier.weight(1f).semantics { contentDescription = "$label, $status" }) {
                Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!item.complete) Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Hosted tile artwork for captured documents whose thumbnail is unavailable. */
@Composable
private fun ReviewEvidenceGlyph(selfie: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(16.dp).clearAndSetSemantics {}) {
        val u = size.width / 24
        val path = Path().apply {
            if (selfie) {
                addOval(androidx.compose.ui.geometry.Rect(8 * u, 3 * u, 16 * u, 14 * u))
                moveTo(4 * u, 21 * u)
                quadraticTo(6 * u, 13.5f * u, 12 * u, 17 * u)
                quadraticTo(18 * u, 13.5f * u, 20 * u, 21 * u)
            } else {
                moveTo(6 * u, 3 * u)
                lineTo(14 * u, 3 * u)
                lineTo(19 * u, 8 * u)
                lineTo(19 * u, 21 * u)
                lineTo(6 * u, 21 * u)
                close()
                moveTo(14 * u, 3 * u)
                lineTo(14 * u, 8 * u)
                lineTo(19 * u, 8 * u)
            }
        }
        drawPath(path, ink, style = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Read the case's temporary media URL without credentials, redirects or persistent image caching. */
private val reviewMediaClient = OkHttpClient.Builder()
    .followRedirects(false)
    .callTimeout(10, TimeUnit.SECONDS)
    .build()

private fun reviewThumbnail(url: String): ByteArray? {
    val address = url.toHttpUrlOrNull()?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }
        ?: return null
    return try {
        reviewMediaClient.newCall(Request.Builder().url(address).build()).execute().use { response ->
            val limit = 16L * 1024 * 1024
            val body = response.body ?: return null
            if (!response.isSuccessful || body.contentLength() > limit ||
                body.contentType()?.subtype == "pdf") return null
            val source = body.source()
            if (source.request(limit + 1)) return null
            runCatching { captureThumbnail(source.readByteArray()) }.getOrNull()
        }
    } catch (_: IOException) {
        null
    }
}
