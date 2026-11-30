package cc.identified.sdk.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*

/** Shared hosted-flow chrome. The action slot measures to zero when it emits no children. */
@Composable
internal fun Shell(
    model: FlowViewModel,
    state: FlowState,
    title: String? = null,
    subtitle: String? = null,
    step: FlowScreen? = null,
    lockup: Boolean = true,
    compactTitle: Boolean = false,
    centeredContent: Boolean = false,
    titleCopy: String? = null,
    subtitleCopy: String? = null,
    /** Overrides Back for a screen with steps of its own. */
    onBack: (() -> Unit)? = null,
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalCopy.current
    val headingCopy = titleCopy ?: title?.let { c.text(it) }
    val supportingCopy = subtitleCopy ?: subtitle?.let { c.text(it) }
    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .testTag(
                "identified-screen-${step?.name?.lowercase() ?: state.route.javaClass.simpleName.lowercase()}"
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    NavigationIcon(c.text("camera.back"), false, !state.busy, action = onBack)
                } else if (state.canGoBack) {
                    NavigationIcon(c.text("camera.back"), false, !state.busy, action = model::back)
                }
                if (lockup && LocalAppearance.current.showsLockup) BrandLockup()
                Spacer(Modifier.weight(1f))
                NavigationIcon(c.text("flow.close"), true, true, "identified-close", model::close)
            }
            if (step != null && state.session != null) {
                val position =
                    FlowRules.position(
                        step,
                        state.session.requiredDocuments,
                        FlowRules.collectsName(state.session),
                        state.session.requiredChecks,
                    )
                val accent = MaterialTheme.colorScheme.primary
                val track = sunkTone()
                Column(
                    Modifier.padding(top = 12.dp).semantics(mergeDescendants = true) {
                        progressBarRangeInfo =
                            ProgressBarRangeInfo(
                                position.step.toFloat(),
                                0f..position.total.toFloat(),
                            )
                    }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(position.total) { i ->
                            Box(
                                Modifier.weight(1f)
                                    .height(4.dp)
                                    .background(if (i < position.step) accent else track, CircleShape)
                            )
                        }
                    }
                    Text(
                        c.text("flow.step", position.step, position.total)
                            .uppercase(c.locale),
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 1.32.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 24.dp, vertical = if (compactTitle) 12.dp else 16.dp),
                verticalArrangement = if (centeredContent) Arrangement.Center else Arrangement.Top,
            ) {
                headingCopy?.let {
                    Text(
                        it,
                        style =
                            if (compactTitle) MaterialTheme.typography.titleMedium
                            else MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                supportingCopy?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = if (headingCopy == null) 0.dp else 10.dp),
                    )
                }
                Column(
                    Modifier.fillMaxWidth()
                        .padding(
                            top =
                                if (headingCopy != null || supportingCopy != null) {
                                    if (compactTitle) 16.dp else 20.dp
                                } else 0.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    content()
                    ErrorMessage(state)
                }
            }
        }
        // A plain foot, as on the web: the pill sits on the page. Padding belongs inside each
        // measured action area so an empty slot has no blank band.
        androidx.compose.ui.layout.Layout(
            content = {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = footer,
                )
            },
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background),
        ) { measurables, constraints ->
            val horizontal = 24.dp.roundToPx()
            val top = 12.dp.roundToPx()
            val bottom = 16.dp.roundToPx()
            val child =
                measurables
                    .single()
                    .measure(
                        constraints.copy(
                            minWidth = 0,
                            minHeight = 0,
                            maxWidth = (constraints.maxWidth - horizontal * 2).coerceAtLeast(0),
                            maxHeight = (constraints.maxHeight / 2 - top - bottom).coerceAtLeast(0),
                        )
                    )
            val height = if (child.height == 0) 0 else child.height + top + bottom
            layout(constraints.maxWidth, height) {
                child.placeRelative(horizontal, if (height == 0) 0 else top)
            }
        }
    }
}

@Composable
internal fun NavigationIcon(
    label: String,
    close: Boolean,
    enabled: Boolean,
    tag: String = "",
    action: () -> Unit,
) {
    // Only 24dp participates in header layout. The real 44dp button extends downward
    // into non-interactive header spacing, rather than above the OS-safe content edge.
    // No clipping modifier is applied; the glyph stays centered in the 24dp visual row.
    androidx.compose.ui.layout.Layout(
        content = {
            IconButton(
                onClick = action,
                enabled = enabled,
                modifier =
                    Modifier.size(44.dp).testTag(tag).semantics { contentDescription = label },
            ) {
                val ink = MaterialTheme.colorScheme.onSurfaceVariant
                Canvas(Modifier.size(20.dp).offset(y = (-10).dp).clearAndSetSemantics {}) {
                    val stroke = 1.8.dp.toPx()
                    if (close) {
                        drawLine(
                            ink,
                            androidx.compose.ui.geometry.Offset(
                                size.width * .25f,
                                size.height * .25f,
                            ),
                            androidx.compose.ui.geometry.Offset(
                                size.width * .75f,
                                size.height * .75f,
                            ),
                            stroke,
                            androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                        drawLine(
                            ink,
                            androidx.compose.ui.geometry.Offset(
                                size.width * .75f,
                                size.height * .25f,
                            ),
                            androidx.compose.ui.geometry.Offset(
                                size.width * .25f,
                                size.height * .75f,
                            ),
                            stroke,
                            androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    } else {
                        val path =
                            androidx.compose.ui.graphics.Path().apply {
                                moveTo(size.width * .625f, size.height * .25f)
                                lineTo(size.width * .375f, size.height * .5f)
                                lineTo(size.width * .625f, size.height * .75f)
                            }
                        drawPath(
                            path,
                            ink,
                            style =
                                androidx.compose.ui.graphics.drawscope.Stroke(
                                    stroke,
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                                ),
                        )
                    }
                }
            }
        }
    ) { measurables, _ ->
        val target = 44.dp.roundToPx()
        val child =
            measurables.single().measure(androidx.compose.ui.unit.Constraints.fixed(target, target))
        layout(target, 24.dp.roundToPx()) { child.placeRelative(0, 0) }
    }
}

@Composable
internal fun BrandLockup() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clearAndSetSemantics {},
    ) {
        Image(
            androidx.compose.ui.res.painterResource(
                cc.identified.sdk.R.drawable.identified_brand_mark
            ),
            null,
            Modifier.size(20.dp),
        )
        Text(
            "identified.cc",
            style =
                MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "↗",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
