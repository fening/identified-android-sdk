package cc.identified.sdk.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    val brandName = s.session?.branding?.displayName?.takeIf { it.isNotEmpty() }
    val brand = brandName ?: c.text("entry.brand_fallback")
    val documents = s.session?.requiredDocuments.orEmpty()
    Shell(
        m,
        s,
        footer = {
            Primary(
                c.text(if (s.session?.caseId == null) "entry.begin" else "entry.continue"),
                !s.busy,
                action = m::begin,
            )
            if (brandName != null) {
                Text(
                    c.text("entry.on_behalf", brandName),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = faintTone(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            IdentityHero()
            Text(
                c.templateMessage(s.session) { it.entryTitle } ?: c.text("entry.title"),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                c.templateMessage(s.session) { it.entryBody } ?: c.text("entry.body", brand),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // What the subject needs, as a tonal list.
            Column(
                Modifier.fillMaxWidth().clip(cardShape()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (FlowRules.documentSteps(documents, CapturePhase.DOCUMENTS).isNotEmpty())
                    NeedRow(NeedIcon.ID, c.text("entry.need.id"), c.text("entry.need.id_detail"))
                if (DocType.selfie in documents)
                    NeedRow(NeedIcon.FACE, c.text("entry.need.selfie"), c.text("entry.need.selfie_detail"))
                if (DocType.proofOfAddress in documents)
                    NeedRow(NeedIcon.HOME, c.text("entry.need.address"), c.text("entry.need.address_detail"))
            }
            Text(
                c.text(
                    "entry.small_print",
                    c.text(
                        if (DocType.proofOfAddress in documents) "entry.duration_long"
                        else "entry.duration_short"
                    ),
                ),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            run {
                Column {
                    Text(c.text("entry.language"), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.availableLanguages.forEach { language ->
                            val selected = c.messageLocale == language
                            FilterChip(
                                selected = selected,
                                onClick = { if (!selected) m.selectLanguage(language) },
                                label = { Text(flowLanguageLabel(language)) },
                                shape = androidx.compose.foundation.shape.CircleShape,
                                modifier = Modifier.testTag("identified-language-$language"),
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class NeedIcon { ID, FACE, HOME }

@Composable
private fun NeedRow(icon: NeedIcon, title: String, detail: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.background, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp).clearAndSetSemantics {}) {
                val w = size.width
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                    1.7.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                )
                fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * w, y * w)
                when (icon) {
                    NeedIcon.ID -> {
                        drawRoundRect(ink, o(.06f, .2f), androidx.compose.ui.geometry.Size(.88f * w, .6f * w),
                            androidx.compose.ui.geometry.CornerRadius(.1f * w), style = stroke)
                        drawCircle(ink, .09f * w, o(.32f, .44f), style = stroke)
                        drawLine(ink, o(.2f, .66f), o(.44f, .66f), stroke.width, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(ink, o(.56f, .42f), o(.8f, .42f), stroke.width, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(ink, o(.56f, .58f), o(.74f, .58f), stroke.width, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                    NeedIcon.FACE -> {
                        drawCircle(ink, .42f * w, o(.5f, .5f), style = stroke)
                        drawCircle(ink, .04f * w, o(.36f, .42f))
                        drawCircle(ink, .04f * w, o(.64f, .42f))
                        drawArc(ink, 20f, 140f, false, o(.3f, .38f), androidx.compose.ui.geometry.Size(.4f * w, .32f * w), style = stroke)
                    }
                    NeedIcon.HOME -> {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(.1f * w, .48f * w)
                            lineTo(.5f * w, .12f * w)
                            lineTo(.9f * w, .48f * w)
                            moveTo(.22f * w, .4f * w)
                            lineTo(.22f * w, .88f * w)
                            lineTo(.78f * w, .88f * w)
                            lineTo(.78f * w, .4f * w)
                            moveTo(.42f * w, .88f * w)
                            lineTo(.42f * w, .64f * w)
                            lineTo(.58f * w, .64f * w)
                            lineTo(.58f * w, .88f * w)
                        }
                        drawPath(path, ink, style = stroke)
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                color = ink,
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ConsentScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    val session = s.session ?: return
    var agreed by m.drafts::agreed
    var recognizeInstallation by m.drafts::recognizeInstallation
    var allowMonitoring by m.drafts::allowMonitoring
    Shell(
        m,
        s,
        "consent.title",
        lockup = false,
        subtitleCopy = c.text("consent.subtitle", ConsentContent.brand(session, c)),
        footer = {
            Primary(
                c.text(if (s.busy) "consent.button_busy" else "consent.button"),
                agreed && !s.busy,
                action = { m.consent(c.consentVersion, recognizeInstallation, c.language, allowMonitoring) },
            )
        },
    ) {
        ConsentContent.sections(session, c).forEach { section ->
            var expanded by remember(section.title) { mutableStateOf(false) }
            Panel {
                Text(
                    section.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                )
                Text(
                    section.body,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (expanded)
                    section.more.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(0.dp),
                    modifier =
                        Modifier.heightIn(min = 44.dp).semantics {
                            stateDescription =
                                c.text(if (expanded) "consent.show_less" else "consent.learn_more")
                        },
                ) {
                    Text(
                        c.text(if (expanded) "consent.show_less" else "consent.learn_more"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    )
                    Text(
                        if (expanded) "⌃" else "⌄",
                        modifier = Modifier.padding(start = 4.dp).clearAndSetSemantics {},
                    )
                }
            }
        }
        if (session.watchlistMonitoringOffered && !session.watchlistMonitoringEnrolled) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allowMonitoring,
                        onCheckedChange = { allowMonitoring = it },
                        enabled = !s.busy,
                        modifier = Modifier.testTag("identified-monitoring-opt-in").semantics {
                            contentDescription = c.text("monitoring.allow")
                        },
                    )
                    Body(c.text("monitoring.allow"))
                }
                Support(c.text("monitoring.explainer"))
            }
        }
        if (session.appInstallationSignalScope != null) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = recognizeInstallation,
                        onCheckedChange = { recognizeInstallation = it },
                        enabled = !s.busy,
                        modifier = Modifier.testTag("identified-installation-opt-in").semantics {
                            contentDescription = c.text("installation.opt_in")
                        },
                    )
                    Body(c.text("installation.opt_in"))
                }
                Support(c.text("installation.explainer"))
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .06f),
                    MaterialTheme.shapes.large,
                )
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(
                checked = agreed,
                onCheckedChange = { agreed = it },
                enabled = !s.busy,
                modifier =
                    Modifier.testTag("identified-consent-toggle").semantics {
                        contentDescription = c.text("consent.agree.checkbox")
                    },
            )
            val termsColor = MaterialTheme.colorScheme.onSurface
            val agreement =
                androidx.compose.ui.text.buildAnnotatedString {
                    append(c.text("consent.agree.prefix"))
                    append(" ")
                    pushStringAnnotation("terms", "terms")
                    pushStyle(
                        androidx.compose.ui.text.SpanStyle(
                            color = termsColor,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        )
                    )
                    append(c.text("consent.agree.terms"))
                    pop()
                    pop()
                    append(" ")
                    append(c.text("consent.agree.suffix", ConsentContent.agreedData(session, c)))
                }
            @Suppress("DEPRECATION")
            androidx.compose.foundation.text.ClickableText(
                text = agreement,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                modifier =
                    Modifier.weight(1f).padding(top = 12.dp).semantics {
                        onClick(label = c.text("consent.agree.terms")) {
                            if (!s.busy) m.terms()
                            true
                        }
                    },
                onClick = { offset ->
                    if (
                        !s.busy &&
                            agreement.getStringAnnotations("terms", offset, offset).isNotEmpty()
                    )
                        m.terms()
                },
            )
        }
    }
}

@Composable
internal fun TermsScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    val brand =
        s.session?.branding?.displayName?.takeIf { it.isNotEmpty() }
            ?: c.text("terms.brand_fallback")
    Shell(
        m,
        s,
        "terms.title",
        lockup = false,
        footer = { Primary(c.text("flow.done"), tag = "identified-done", action = m::back) },
    ) {
        for (i in 1..7) {
            Text(c.text("terms.$i.title"), style = MaterialTheme.typography.titleMedium)
            val count =
                when (i) {
                    5 -> 4
                    6 -> 2
                    7 -> 4
                    else -> 3
                }
            for (p in 1..count) Body(
                when ("$i.$p") {
                    "1.2" -> c.text("terms.1.p2", brand)
                    "7.3" -> c.text("terms.7.p3", ConsentVersion.forChecks(c.consentVersion, s.session?.requiredChecks.orEmpty()))
                    else -> c.text("terms.$i.p$p")
                }
            )
        }
    }
}
