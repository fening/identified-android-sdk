package cc.identified.sdk.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
internal fun ReviewScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    var optIn by m.drafts::reportOptIn
    var email by m.drafts::reportEmail
    var loadRequested by remember(m) { mutableStateOf(false) }
    LaunchedEffect(m, s.busy) {
        if (!loadRequested && !s.busy) {
            loadRequested = true
            m.loadCase()
        }
    }
    val items =
        s.current?.let {
            FlowRules.checklist(
                it,
                FlowRules.orderedCaptureSteps(s.session?.requiredDocuments.orEmpty()),
            )
        }
    val missingContacts = s.requiredContacts.filter { s.contact(it).verified != true }
    if (s.busy && s.current != null) {
        if (s.reviewSubmitting) {
            Processing(
                listOf("review.processing.submitting", "review.processing.checking", "review.processing.almost"),
                "review.processing.detail",
                m::close,
            )
        } else {
            Processing(listOf("review.loading"), null, m::close)
        }
        return
    }
    Shell(
        m,
        s,
        "review.title",
        "review.subtitle",
        FlowScreen.REVIEW,
        footer = {
            Primary(
                c.text("review.submit"),
                !s.busy && items != null && items.all { it.complete } && missingContacts.isEmpty(),
                "identified-submit",
            ) {
                m.submit(optIn, email)
            }
        },
    ) {
        if (items == null && s.busy) CircularProgressIndicator()
        if (s.canRetryReview || (items == null && !s.busy)) {
            Secondary(c.text("checklist.retry"), action = m::loadCase)
        }
        s.session?.let { session ->
            ReviewIdentity(session, m::open, s.requiredContacts.map { it to s.contact(it).verified }, m::openContact)
        }
        if (items != null) ReviewRows(items, s.current?.documents.orEmpty(), m.acceptedCaptures.items)
        if (s.current != null) {
            MonitoringPrivacyControl(m, s)
            InstallationPrivacyControl(m, s)
        }
        ReviewEmailPanel {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("identified-report-opt-in")
                        .toggleable(
                            value = optIn,
                            role = Role.Checkbox,
                            onValueChange = { optIn = it },
                        )
                        .semantics(mergeDescendants = true) {
                            contentDescription = c.text("review.email.opt_in")
                        },
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val checkShape =
                    androidx.compose.foundation.shape.RoundedCornerShape(
                        (LocalAppearance.current.cornerRadius.coerceAtLeast(0f) * .125f).dp
                    )
                val checkInk = MaterialTheme.colorScheme.onPrimary
                Box(
                    Modifier.padding(top = 2.dp)
                        .size(20.dp)
                        .background(
                            if (optIn) MaterialTheme.colorScheme.primary else webSurface(),
                            checkShape,
                        )
                        .border(
                            1.dp,
                            if (optIn) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            checkShape,
                        )
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    if (optIn)
                        Canvas(Modifier.size(16.dp)) {
                            val check =
                                androidx.compose.ui.graphics.Path().apply {
                                    moveTo(size.width * .2f, size.height * .5f)
                                    lineTo(size.width * .43f, size.height * .73f)
                                    lineTo(size.width * .82f, size.height * .28f)
                                }
                            drawPath(
                                check,
                                checkInk,
                                style =
                                    androidx.compose.ui.graphics.drawscope.Stroke(
                                        2.dp.toPx(),
                                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                    ),
                            )
                        }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        c.text("review.email.opt_in"),
                        style =
                            MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            ),
                    )
                    Support(c.text("review.email.detail"))
                }
            }
            if (optIn) {
                Field(
                    c.text("review.email.label"),
                    email,
                    "identified-report-email",
                    { email = it },
                    KeyboardType.Email,
                )
                Support(c.text("review.email.note"))
            }
        }
    }
}

@Composable
private fun ReviewEmailPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = reviewPanelShape(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
internal fun StatusScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    DisposableEffect(m) {
        m.startPolling()
        onDispose { m.stopPolling() }
    }
    val current = s.current
    val summary = current?.let(StatusRules::summary)
    val showsCompletion = current != null && HostedSession.FlowTemplate.showsCompletionCopy(current.status)
    val completionTitle = if (showsCompletion) c.templateMessage(s.session) { it.completionTitle } else null
    val completionBody = if (showsCompletion) c.templateMessage(s.session) { it.completionBody } else null
    val timelineStatuses = listOf(CaseStatus.submitted, CaseStatus.inReview, CaseStatus.manualReview)
    val reviewTimeline = current?.status in timelineStatuses && summary?.background?.pending == false &&
        completionTitle == null && completionBody == null
    val workspace = s.session?.branding?.displayName?.takeIf { it.isNotBlank() }
    val reviewWorkspace = workspace ?: c.text("status.workspace_fallback")
    val returnTitle = LocalReturnButtonTitle.current
    val supportEmail = s.session?.branding?.supportEmail?.trim()?.takeIf { it.isNotEmpty() }
    val verifiedHeadline = summary?.kind == StatusKind.VERIFIED
    val fixHeadline = current?.status == CaseStatus.changesRequested
    Shell(
        m,
        s,
        title = if (reviewTimeline) "status.manual.completed" else null,
        subtitleCopy = when {
            !reviewTimeline -> null
            current?.status == CaseStatus.manualReview -> c.text("status.manual.workspace", reviewWorkspace)
            else -> c.text("status.timeline.received")
        },
        centeredContent = !reviewTimeline && !verifiedHeadline && !fixHeadline,
        footer = {
            when {
                fixHeadline -> {
                    val retake = current?.replacementPendingDocuments?.firstOrNull()
                    Primary(
                        if (retake != null) c.text("status.retake", docLabel(retake, c)) else c.text("status.resubmit"),
                        action = m::resubmit,
                    )
                }
                current?.status == CaseStatus.approved ->
                    Primary(returnTitle ?: c.text("flow.done"), tag = "identified-done", action = m::close)
                // Status.tsx: anything but approved hands back with an outlined "Return to <business>".
                else -> Secondary(returnTitle ?: c.text("status.return", reviewWorkspace), tag = "identified-done", action = m::close)
            }
            if (supportEmail != null) {
                Text(
                    c.text("status.support", supportEmail),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        if (current == null || summary == null) {
            if (s.error == null) CircularProgressIndicator()
        } else if (verifiedHeadline) {
            VerifiedHeadline(current, reviewWorkspace)
        } else if (fixHeadline) {
            FixHeadline(current, s.session?.requiredDocuments.orEmpty(), summary.reviewerNote)
        } else if (reviewTimeline) {
            WorkspaceReviewTimeline(
                reviewWorkspace,
                summary.reviewIssue,
                submitted = submittedTime(current.submittedAt ?: current.updatedAt, c),
                registry = StatusRules.verifiedRegistry(s.session?.idDetails, current.checks),
            )
        } else {
            val prefix =
                when (summary.kind) {
                    StatusKind.FULLY_VERIFIED -> "fully_verified"
                    StatusKind.VERIFIED -> "verified"
                    StatusKind.NOT_APPROVED -> "not_approved"
                    StatusKind.CLOSED -> "closed"
                    StatusKind.AUTOMATED_REVIEW -> "automated"
                    StatusKind.MANUAL_REVIEW -> "manual"
                    StatusKind.BACKGROUND_PENDING -> "background_pending"
                    StatusKind.IN_REVIEW -> "in_review"
                    StatusKind.SUBMITTED -> "submitted"
                    StatusKind.CHANGES_REQUESTED -> "changes"
                    StatusKind.BACKGROUND_IN_PROGRESS -> "background"
                    StatusKind.PENDING -> "pending"
                }
            val toneColor =
                Color(
                    when (summary.tone) {
                        StatusTone.SUCCESS -> LocalPalette.current.success
                        StatusTone.FAILURE -> LocalPalette.current.error
                        StatusTone.ATTENTION -> LocalPalette.current.warning
                        StatusTone.WAITING -> LocalPalette.current.textPrimary
                    }
                )
            val success = summary.tone == StatusTone.SUCCESS
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .size(88.dp)
                    .then(
                        if (summary.tone == StatusTone.WAITING) Modifier
                        else
                            Modifier.background(
                                if (success) accentSoft() else toneColor.copy(alpha = .14f),
                                CircleShape,
                            )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // Every wait shows the same soft shape as the web, not a clock.
                if (summary.tone == StatusTone.WAITING) MorphingShape(Modifier.size(68.dp))
                else StatusGlyph(summary.tone, if (success) MaterialTheme.colorScheme.primary else toneColor)
            }
            val title = c.text("status.$prefix.title")
            // The result email only goes out when the subject opted in on the review screen.
            val body = when {
                summary.kind != StatusKind.BACKGROUND_PENDING -> c.text("status.$prefix.body")
                s.session?.reportEmailOptIn == true -> c.text("status.background_pending.body_email", reviewWorkspace)
                else -> c.text("status.background_pending.body", reviewWorkspace)
            }
            Text(
                completionTitle ?: title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Text(
                completionBody ?: body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.widthIn(max = 304.dp).align(Alignment.CenterHorizontally),
            )
            if (completionTitle != null || completionBody != null) {
                Column(
                    Modifier.widthIn(max = 304.dp).align(Alignment.CenterHorizontally),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(c.text("status.current"), style = MaterialTheme.typography.labelLarge)
                    if (completionTitle != null) Text(title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    if (completionBody != null) Text(body, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            if (summary.background.pending) {
                val verified =
                    current.status == CaseStatus.backgroundPending ||
                        current.status == CaseStatus.approved
                val review = current.status == CaseStatus.manualReview
                StatusCard(
                    c.text("status.identity.title"),
                    c.text(
                        if (verified) "status.identity.done"
                        else if (review) "status.identity.review" else "status.identity.running"
                    ),
                    c.text(
                        if (verified) "status.badge.verified"
                        else if (review) "status.badge.needs_review" else "status.badge.in_progress"
                    ),
                    tone =
                        Color(
                            if (review) LocalPalette.current.warning
                            else LocalPalette.current.success
                        ),
                )
                StatusCard(
                    if (summary.background.count == 0) c.text("status.screening.none")
                    else
                        c.text(
                            if (summary.background.count == 1) "status.screening.one"
                            else "status.screening.many",
                            summary.background.count,
                        ),
                    c.text("status.auto.updates"),
                    c.text("status.badge.in_progress"),
                    c.text("status.screening.note"),
                    active = true,
                    items = summary.background.items,
                )
            } else if (current.status == CaseStatus.automatedReview)
                StatusCard(
                    c.text("status.auto.title"),
                    c.text("status.auto.updates"),
                    c.text("status.badge.live"),
                    c.text("status.auto.note"),
                    active = true,
                )
            if (summary.kind in listOf(StatusKind.MANUAL_REVIEW, StatusKind.IN_REVIEW, StatusKind.SUBMITTED)) {
                WorkspaceReviewTimeline(workspace, summary.reviewIssue)
            }
        }
        if (current != null) {
            Text(
                c.text("status.case_id") + current.id,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            MonitoringPrivacyControl(m, s)
            InstallationPrivacyControl(m, s)
        }
    }
}


/** Keep the hosted timeline's local-time notation for a server timestamp. */
private fun submittedTime(value: String?, c: Copy): String? {
    val timestamp = value?.replace(Regex("\\.\\d+(?=[Z+-])"), "") ?: return null
    val position = ParsePosition(0)
    val date = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).apply {
        isLenient = false
    }.parse(timestamp, position)?.takeIf { position.index == timestamp.length } ?: return null
    val today = Calendar.getInstance()
    val submitted = Calendar.getInstance().apply { time = date }
    val isToday = submitted.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        submitted.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    val time = SimpleDateFormat("HH:mm", c.locale).format(date)
    return if (isToday) c.text("status.timeline.today", time)
    else c.text("status.timeline.date_time", SimpleDateFormat("d MMM", c.locale).format(date), time)
}


@Composable
private fun WorkspaceReviewTimeline(
    workspace: String?,
    issue: ReviewIssue?,
    submitted: String? = null,
    registry: String? = null,
) {
    val c = LocalCopy.current
    val surface = MaterialTheme.colorScheme.surface
    Card(colors = CardDefaults.cardColors(containerColor = surface), shape = reviewPanelShape()) {
        val rowPadding = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
        Column {
            Row(rowPadding, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                ReviewStepDot("✓", completed = true)
                Column {
                    Text(c.text("status.timeline.submitted"), style = MaterialTheme.typography.bodyMedium)
                    if (submitted != null) Support(submitted)
                }
            }
            if (registry != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.background)
                Row(rowPadding, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ReviewStepDot("✓", completed = true)
                    Text(c.text("status.timeline.registry", registry), style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.background)
            Row(
                rowPadding.testTag("identified-workspace-review"),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                ReviewStepDot(if (registry == null) "2" else "3")
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val title = if (workspace == null) c.text("status.timeline.review")
                        else c.text("status.timeline.review_by", workspace)
                    Text(title, style = MaterialTheme.typography.bodyMedium)
                    Support(c.text("status.badge.in_progress"))
                    if (issue != null) {
                        val key = when (issue) {
                            is ReviewIssue.TypeMismatch -> "mismatch"
                            ReviewIssue.NameNeedsConfirmation -> "name"
                            ReviewIssue.NumberNeedsConfirmation -> "number"
                        }
                        Column(
                            Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(c.text("status.reason.$key.title"), style = MaterialTheme.typography.titleSmall)
                            Support(c.text("status.reason.$key.message"))
                            if (issue is ReviewIssue.TypeMismatch) {
                                Support(c.text("status.reason.selected", issue.selected))
                                Support(c.text("status.reason.detected", issue.detected))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewStepDot(mark: String, completed: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(24.dp)
            .background(if (completed) colors.primary else colors.onSurface, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(mark, color = if (completed) colors.onPrimary else colors.surface, style = MaterialTheme.typography.labelMedium)
    }
}


/** Approved with no background screening: the web's celebration layout. */
@Composable
private fun ColumnScope.VerifiedHeadline(current: VerificationCase, workspace: String) {
    val c = LocalCopy.current
    val selfie = current.checks.any {
        it.checkType in setOf(CheckType.biometricFaceMatch, CheckType.biometricLiveness) &&
            it.status in setOf("passed", "approved", "clear")
    } || current.documents.any { it.docType == DocType.selfie }
    Column(
        Modifier.fillMaxWidth().testTag("identified-status-verified"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        VerifiedBadge()
        Text(
            c.text("status.verified.title"),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            c.text("status.verified.thanks", workspace),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        TonalList {
            StepRow(c.text("status.verified.document"), done = true) { OkChip(c.text("status.chip.verified")) }
            if (selfie) StepRow(c.text("status.verified.selfie"), done = true) { OkChip(c.text("status.chip.verified")) }
        }
    }
}

/** Changes requested: the reviewer's note and the step to redo. */
@Composable
private fun FixHeadline(current: VerificationCase, sessionDocuments: List<String>, note: String?) {
    val c = LocalCopy.current
    val replacements = current.replacementPendingDocuments
    val documents = current.requiredDocuments.ifEmpty { sessionDocuments }
    val warning = Color(LocalPalette.current.warning)
    Column(Modifier.fillMaxWidth().testTag("identified-status-fix"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            c.text(if (replacements.size == 1) "status.fix.one" else "status.changes.title"),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp),
            modifier = Modifier.semantics { heading() },
        )
        if (note != null) {
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                    append(c.text("status.fix.from"))
                    pop()
                    append(" ")
                    append(note)
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                color = warning,
                modifier = Modifier.fillMaxWidth()
                    .background(warning.copy(alpha = .12f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        TonalList {
            StepRow(c.text("status.fix.details"), done = true)
            documents.forEachIndexed { index, key ->
                val redo = key in replacements
                StepRow(
                    docLabel(key, c),
                    detail = if (redo) c.text("status.fix.retake_needed") else null,
                    done = !redo,
                    number = index + 1,
                )
            }
        }
    }
}

/** `TonalList` in FlowKit: tonal rows split by hairlines in the page colour. */
@Composable
internal fun TonalList(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(1.dp),
        content = content,
    )
}

/** `ListRow` with a leading `StepDot`. */
@Composable
private fun StepRow(
    title: String,
    detail: String? = null,
    done: Boolean,
    number: Int = 0,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ReviewStepDot(if (done) "✓" else number.toString(), completed = done)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

/** `Chip tone="ok"` in FlowKit. */
@Composable
private fun OkChip(text: String) {
    val ok = Color(LocalPalette.current.success)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
        color = ok,
        modifier = Modifier.background(ok.copy(alpha = .12f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

/**
 * The mockup's "Verified shield" celebration (`identified-ui-white.html`): a scalloped olive badge
 * spins in, the blue shield pops, the tick draws and confetti flings out and fades. Plays once;
 * reduced motion shows the end state.
 */
@Composable
private fun VerifiedBadge() {
    val label = LocalCopy.current.text("status.chip.verified")
    val still = reducedMotion()
    val time = remember { androidx.compose.animation.core.Animatable(if (still) VerifiedCelebration.DURATION else 0f) }
    LaunchedEffect(Unit) {
        if (still) return@LaunchedEffect
        // Wait for the first frame and the screen transition so the burst from zero is seen, not skipped.
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.delay(300)
        time.animateTo(
            VerifiedCelebration.DURATION,
            androidx.compose.animation.core.tween((VerifiedCelebration.DURATION * 1000).toInt(), easing = androidx.compose.animation.core.LinearEasing),
        )
    }
    Canvas(Modifier.size(132.dp, 112.dp).clearAndSetSemantics { contentDescription = label }) {
        VerifiedCelebration.draw(this, time.value.toDouble())
    }
}

/** The celebration's keyframes in seconds, from the mockup's 4.5 s CSS loop, played once. */
internal object VerifiedCelebration {
    const val DURATION = 4.2f

    private fun span(t: Double, a: Double, b: Double) = ((t - a) / (b - a)).coerceIn(0.0, 1.0)
    private fun easeOut(p: Double) = 1 - (1 - p) * (1 - p) * (1 - p)
    private fun easeOutBack(p: Double): Double {
        val c = 1.9
        val q = p - 1
        return 1 + (c + 1) * q * q * q + c * q * q
    }

    /** Badge scale and rotation in degrees. */
    fun burst(t: Double): Pair<Double, Double> {
        val p = span(t, 0.0, 0.63)
        return maxOf(0.0, easeOutBack(p)) to -40 * (1 - easeOut(p))
    }

    fun shield(t: Double): Double = when {
        t < 0.27 -> 0.0
        t < 0.9 -> 1.12 * easeOut(span(t, 0.27, 0.9))
        else -> 1.12 - 0.12 * easeOut(span(t, 0.9, 1.26))
    }

    fun tick(t: Double): Double = easeOut(span(t, 0.99, 1.62))

    /** A confetti bit: offset as a multiple of its fling vector, scale and opacity. */
    data class Bit(val offset: Double, val scale: Double, val opacity: Double)

    fun bit(t: Double): Bit = when {
        t < 1.17 -> Bit(-2.0, 0.4, 0.0)
        t < 3.15 -> easeOut(span(t, 1.17, 3.15)).let { Bit(-2 + 2 * it, 0.4 + 0.6 * it, span(t, 1.17, 1.62)) }
        else -> Bit(easeOut(span(t, 3.15, 4.14)), 1.0, 1 - span(t, 3.15, 4.14))
    }

    private val badge = floatArrayOf(66f, 8f, 76f, 16f, 88f, 13f, 92f, 25f, 104f, 29f, 101f, 41f, 109f, 51f, 101f, 61f, 104f, 73f,
        92f, 77f, 88f, 89f, 76f, 86f, 66f, 94f, 56f, 86f, 44f, 89f, 40f, 77f, 28f, 73f, 31f, 61f, 23f, 51f, 31f, 41f, 28f, 29f,
        40f, 25f, 44f, 13f, 56f, 16f)

    private class Piece(val cx: Float, val cy: Float, val fx: Float, val fy: Float, val color: Long, val arc: FloatArray? = null, val r: Float = 0f)

    private val pieces = listOf(
        Piece(102f, 27f, 8f, -8f, 0xFF7C9A52, floatArrayOf(100f, 20f, 106f, 28f, 100f, 34f)),
        Piece(27f, 90f, -8f, 8f, 0xFF7C9A52, floatArrayOf(28f, 84f, 22f, 90f, 30f, 96f)),
        Piece(104f, 88f, 8f, 8f, 0xFFF2B705, r = 3f),
        Piece(24f, 30f, -8f, -8f, 0xFFE8590C, r = 3f),
        Piece(114f, 56f, 10f, 0f, 0xFF1A62D2, r = 2f),
        Piece(18f, 60f, -10f, 0f, 0xFFF2B705, r = 2f),
        Piece(92f, 104f, 4f, 10f, 0xFFE8590C, r = 2f),
    )

    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, t: Double) = with(scope) {
        val u = minOf(size.width / 132f, size.height / 112f)
        withTransform({
            translate((size.width - 132f * u) / 2, (size.height - 112f * u) / 2)
            scale(u, u, androidx.compose.ui.geometry.Offset.Zero)
        }) {
            val (bs, br) = burst(t)
            val badgePath = androidx.compose.ui.graphics.Path().apply {
                moveTo(badge[0], badge[1])
                for (i in 2 until badge.size step 2) lineTo(badge[i], badge[i + 1])
                close()
            }
            withTransform({
                rotate(br.toFloat(), androidx.compose.ui.geometry.Offset(66f, 56f))
                scale(bs.toFloat(), bs.toFloat(), androidx.compose.ui.geometry.Offset(66f, 56f))
            }) { drawPath(badgePath, Color(0xFFF0F3EA)) }

            val ss = shield(t).toFloat()
            if (ss > 0f) withTransform({ scale(ss, ss, androidx.compose.ui.geometry.Offset(66f, 55f)) }) {
                drawPath(
                    androidx.compose.ui.graphics.Path().apply {
                        moveTo(66f, 30f); lineTo(88f, 38f); lineTo(88f, 53f)
                        cubicTo(88f, 67f, 79f, 76f, 66f, 80f)
                        cubicTo(53f, 76f, 44f, 67f, 44f, 53f)
                        lineTo(44f, 38f); close()
                    },
                    Color(0xFF1A62D2),
                )
                val drawn = tick(t).toFloat()
                if (drawn > 0f) {
                    val full = androidx.compose.ui.graphics.Path().apply { moveTo(56f, 55f); lineTo(63f, 62f); lineTo(77f, 47f) }
                    val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(full, false) }
                    val part = androidx.compose.ui.graphics.Path()
                    measure.getSegment(0f, measure.length * drawn, part, true)
                    drawPath(part, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(4f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
            }

            val b = bit(t)
            if (b.opacity > 0) for (p in pieces) {
                withTransform({
                    translate(p.fx * b.offset.toFloat(), p.fy * b.offset.toFloat())
                    scale(b.scale.toFloat(), b.scale.toFloat(), androidx.compose.ui.geometry.Offset(p.cx, p.cy))
                }) {
                    val color = Color(p.color).copy(alpha = b.opacity.toFloat())
                    val arc = p.arc
                    if (arc != null) drawPath(
                        androidx.compose.ui.graphics.Path().apply { moveTo(arc[0], arc[1]); quadraticTo(arc[2], arc[3], arc[4], arc[5]) },
                        color,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(3f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                    else drawCircle(color, p.r, androidx.compose.ui.geometry.Offset(p.cx, p.cy))
                }
            }
        }
    }
}

/** The host's [cc.identified.sdk.IdentifiedConfiguration.returnButtonTitle]. */
internal val LocalReturnButtonTitle = androidx.compose.runtime.staticCompositionLocalOf<String?> { null }
