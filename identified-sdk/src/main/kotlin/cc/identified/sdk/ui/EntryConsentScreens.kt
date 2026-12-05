package cc.identified.sdk.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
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
    val checks = s.session?.requiredChecks.orEmpty()
    val needsAddress = DocType.proofOfAddress in documents
    Shell(
        m,
        s,
        footer = {
            Primary(
                c.text(if (s.session?.caseId == null) "entry.begin" else "entry.continue"),
                !s.busy,
                action = m::begin,
            )
            Text(
                c.text("entry.on_behalf", brand),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = faintTone(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            IdentityHero()
            Text(
                c.templateMessage(s.session) { it.entryTitle } ?: c.text("entry.title", brand),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                c.templateMessage(s.session) { it.entryBody } ?: c.text("entry.body", if (needsAddress) 4 else 2),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // As on the web, the language comes before the list.
            if (s.availableLanguages.size > 1) {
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
            // What the subject needs, as a tonal list.
            Column(
                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (FlowRules.documentSteps(documents, CapturePhase.DOCUMENTS).isNotEmpty())
                    NeedRow(NeedIcon.ID, c.text("entry.need.id"), c.text("entry.need.id_detail"))
                if (DocType.selfie in documents || checks.any { it.startsWith("biometric") })
                    NeedRow(NeedIcon.FACE, c.text("entry.need.selfie"), c.text("entry.need.selfie_detail"))
                if (needsAddress)
                    NeedRow(NeedIcon.HOME, c.text("entry.need.address"), c.text("entry.need.address_detail"))
                if (CheckType.contactEmail in checks)
                    NeedRow(NeedIcon.MAIL, c.text("entry.need.email"), c.text("entry.need.email_detail"))
                if (CheckType.contactPhone in checks)
                    NeedRow(NeedIcon.PHONE, c.text("entry.need.phone"), c.text("entry.need.phone_detail"))
            }
        }
    }
}

private enum class NeedIcon { ID, FACE, HOME, MAIL, PHONE }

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
                    NeedIcon.MAIL -> {
                        drawRoundRect(ink, o(.08f, .2f), androidx.compose.ui.geometry.Size(.84f * w, .6f * w),
                            androidx.compose.ui.geometry.CornerRadius(.08f * w), style = stroke)
                        val flap = androidx.compose.ui.graphics.Path().apply {
                            moveTo(.1f * w, .26f * w)
                            lineTo(.5f * w, .54f * w)
                            lineTo(.9f * w, .26f * w)
                        }
                        drawPath(flap, ink, style = stroke)
                    }
                    NeedIcon.PHONE -> {
                        drawRoundRect(ink, o(.26f, .06f), androidx.compose.ui.geometry.Size(.48f * w, .88f * w),
                            androidx.compose.ui.geometry.CornerRadius(.1f * w), style = stroke)
                        drawLine(ink, o(.44f, .8f), o(.56f, .8f), stroke.width, androidx.compose.ui.graphics.StrokeCap.Round)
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
    var showsPrivacyDetails by remember { mutableStateOf(false) }
    Shell(
        m,
        s,
        "consent.title",
        subtitle = "consent.subtitle",
        footer = {
            Primary(
                c.text(if (s.busy) "consent.button_busy" else "consent.button"),
                agreed && !s.busy,
                action = { m.consent(c.consentVersion, recognizeInstallation, c.language, allowMonitoring) },
            )
            Secondary(c.text("consent.cancel"), enabled = !s.busy, action = m::back)
        },
    ) {
        val rows = ConsentContent.summary(session, c)
        Surface(shape = reviewPanelShape(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth()) {
                rows.forEachIndexed { index, (label, value) ->
                    if (index != 0) HorizontalDivider(color = MaterialTheme.colorScheme.background)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp))
                        Text(value, modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
                    }
                }
            }
        }
        if ("background" in FlowRouting.consentScopes(session)) ScreeningSources(session)
        TextButton(
            onClick = { showsPrivacyDetails = !showsPrivacyDetails },
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.fillMaxWidth().semantics {
                stateDescription = c.text(if (showsPrivacyDetails) "capture.tips.expanded" else "capture.tips.collapsed")
            },
        ) {
            Text(c.text("consent.summary.details"))
            Spacer(Modifier.weight(1f))
            DisclosureChevron(showsPrivacyDetails, 16.dp)
        }
        if (showsPrivacyDetails) ConsentContent.sections(session, c).forEach { section ->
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
                    Spacer(Modifier.width(4.dp))
                    DisclosureChevron(expanded, 14.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // Optional choices: a checkbox on a tonal card, as on the web.
        if (session.watchlistMonitoringOffered && !session.watchlistMonitoringEnrolled) {
            ConsentOption(
                c.text("monitoring.allow"),
                c.text("monitoring.explainer"),
                allowMonitoring,
                !s.busy,
                "identified-monitoring-opt-in",
            ) { allowMonitoring = it }
        }
        if (session.appInstallationSignalScope != null) {
            ConsentOption(
                c.text("installation.opt_in"),
                c.text("installation.explainer"),
                recognizeInstallation,
                !s.busy,
                "identified-installation-opt-in",
            ) { recognizeInstallation = it }
        }
        Row(
            Modifier.fillMaxWidth(),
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
                    append(c.text("consent.agree.prefix", ConsentContent.agreedData(session, c)))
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
                    append(c.text("consent.agree.suffix"))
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


/** The background-check sources, listed before the subject agrees. */
@Composable
private fun ScreeningSources(session: HostedSession) {
    val c = LocalCopy.current
    val rows = buildList {
        add(c.text("consent.sources.criminal") to c.text("consent.sources.criminal_detail"))
        add(c.text("consent.sources.watchlist") to c.text("consent.sources.watchlist_detail"))
        add(c.text("consent.sources.licence") to c.text("consent.sources.licence_detail"))
        if (DocType.proofOfAddress in session.requiredDocuments)
            add(c.text("consent.sources.address") to c.text("consent.sources.address_detail"))
    }
    Column(Modifier.fillMaxWidth().testTag("identified-screening-sources"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            c.text("consent.sources.intro", ConsentContent.brand(session, c)),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            rows.forEach { (name, detail) ->
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .semantics(mergeDescendants = true) {},
                ) {
                    Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
                    Text(detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** An optional choice: a checkbox on a tonal card. */
@Composable
private fun ConsentOption(
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .toggleable(checked, enabled = enabled, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = onChange)
            .padding(16.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
            Text(detail, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
