package cc.identified.sdk.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
    val position = if (step != null && state.session != null) FlowRules.position(
        step,
        state.session.requiredDocuments,
        FlowRules.collectsName(state.session),
        state.session.requiredChecks,
    ) else null
    val stepDescription = position?.let { c.text("flow.step", it.step, it.total) }
    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .testTag(
                "identified-screen-${step?.name?.lowercase() ?: state.route.javaClass.simpleName.lowercase()}"
            )
    ) {
        FlowHeader(
            onBack = onBack ?: if (state.canGoBack) model::back else null,
            backEnabled = !state.busy,
            branding = if (lockup) state.session?.branding else null,
            showsBrand = lockup,
        )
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
                        modifier = Modifier.semantics {
                            heading()
                            if (stepDescription != null) stateDescription = stepDescription
                        },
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

/**
 * The hosted header (`FlowShell` header): 16dp from the top, a 40dp row with 20dp sides, the
 * back arrow on the left and the business name with its initial badge on the right. Like the
 * web there is no close button: system Back on the first screen leaves the flow.
 */
@Composable
internal fun FlowHeader(
    onBack: (() -> Unit)?,
    backEnabled: Boolean,
    branding: HostedSession.Branding?,
    showsBrand: Boolean,
) {
    val c = LocalCopy.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 16.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) NavigationIcon(c.text("camera.back"), false, backEnabled, action = onBack)
        Spacer(Modifier.weight(1f))
        if (showsBrand) {
            val name = branding?.displayName?.trim().orEmpty()
            if (name.isNotEmpty()) TenantBadge(name, branding?.primaryColor, branding?.logoUrl)
            else if (LocalAppearance.current.showsLockup) BrandLockup()
        }
    }
}

/**
 * The web `TenantBadge`: the name in 13sp, then the business's uploaded logo on a 24dp rounded
 * tile, or, with no logo or while it loads or fails, a 24dp disc with its initial.
 */
@Composable
internal fun TenantBadge(name: String, primaryColor: String?, logoUrl: String? = null) {
    val logo by produceState(initialValue = logoUrl?.let(BusinessLogoLoader::cached), logoUrl) {
        value = logoUrl?.let { BusinessLogoLoader.load(it) }
    }
    val tint = primaryColor?.trim()?.takeIf { Regex("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})$").matches(it) }
        ?.let { hex ->
            val full = if (hex.length == 4) "#" + hex.drop(1).map { "$it$it" }.joinToString("") else hex
            Color(android.graphics.Color.parseColor(full))
        } ?: Color(0xffe8590c)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("identified-tenant-badge"),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        val bitmap = logo
        if (bitmap != null) {
            val tile = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(24.dp).clip(tile).background(Color.White, tile)
                    .border(1.dp, Color.Black.copy(alpha = 0.1f), tile)
                    .testTag("identified-tenant-logo").clearAndSetSemantics {},
            )
        } else {
            Box(
                Modifier.size(24.dp).background(tint, androidx.compose.foundation.shape.CircleShape).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
            }
        }
    }
}

/** A 22dp glyph in a 40dp target; the back arrow's ink starts at the header's 20dp edge. */
@Composable
internal fun NavigationIcon(
    label: String,
    close: Boolean,
    enabled: Boolean,
    tag: String = "",
    action: () -> Unit,
) {
    IconButton(
        onClick = action,
        enabled = enabled,
        modifier = Modifier.size(40.dp).offset(x = if (close) 9.dp else (-9).dp).testTag(tag)
            .semantics { contentDescription = label },
    ) {
        val ink = if (close) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
        Canvas(Modifier.size(22.dp).clearAndSetSemantics {}) {
            val u = size.width / 24f
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                2 * u,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
            val path = androidx.compose.ui.graphics.Path().apply {
                if (close) {
                    moveTo(6 * u, 6 * u); lineTo(18 * u, 18 * u)
                    moveTo(18 * u, 6 * u); lineTo(6 * u, 18 * u)
                } else {
                    // The web's "M20 12H4m6-6-6 6 6 6".
                    moveTo(20 * u, 12 * u); lineTo(4 * u, 12 * u)
                    moveTo(10 * u, 6 * u); lineTo(4 * u, 12 * u); lineTo(10 * u, 18 * u)
                }
            }
            drawPath(path, ink, style = stroke)
        }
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
