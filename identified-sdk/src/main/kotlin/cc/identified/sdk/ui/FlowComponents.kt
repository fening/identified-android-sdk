package cc.identified.sdk.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*
import kotlinx.coroutines.delay

@Composable
internal fun Primary(
    text: String,
    enabled: Boolean = true,
    tag: String = "identified-continue",
    minHeight: androidx.compose.ui.unit.Dp = 50.dp,
    action: () -> Unit,
) {
    val interaction = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val pressed by interaction.collectIsPressedAsState()
    Button(
        interactionSource = interaction,
        onClick = action,
        enabled = enabled,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = minHeight)
                .testTag(tag)
                .graphicsLayer {
                    scaleX = if (pressed) .97f else 1f
                    scaleY = if (pressed) .97f else 1f
                },
        elevation =
            ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
        // The web's olive pill.
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
internal fun Secondary(
    text: String,
    enabled: Boolean = true,
    tag: String = "",
    minHeight: androidx.compose.ui.unit.Dp = 50.dp,
    action: () -> Unit,
) {
    OutlinedButton(
        onClick = action,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = minHeight).then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag)),
        shape = CircleShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurface,
            style =
                MaterialTheme.typography.labelLarge.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                ),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
internal fun Body(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun Panel(
    color: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit,
) {
    // A tonal card with no border, as the web's are. A caller may still ask for an outline.
    Surface(
        Modifier.fillMaxWidth(),
        shape = cardShape(),
        border = if (borderColor == Color.Transparent) null else BorderStroke(1.dp, borderColor),
        color = color,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun ErrorMessage(state: FlowState) {
    val c = LocalCopy.current
    val error =
        state.error
            ?: state.errorKey?.let {
                when (it) {
                    "poa.too_large" -> c.text(it, ProofOfAddressRules.megabytes(state.policy.maxSizeBytes))
                    // The country's number label and hint, from the draft the subject typed.
                    "id.invalid_number" ->
                        LocalIdCountry.current.let { country ->
                            c.text(it, country.numberLabel(c.language), country.hint(c.language))
                        }
                    else -> c.text(it)
                }
            }
    if (error != null)
        Text(
            error,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
}

@Composable
internal fun Loading(text: String, detail: String? = null) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 240.dp).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Every wait shows the same soft shape. Nothing spins.
        MorphingShape(Modifier.size(64.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (detail != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = faintTone(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun Processing(keys: List<String>, detail: String?, onClose: () -> Unit) {
    val c = LocalCopy.current
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(keys) {
        while (index < keys.lastIndex) {
            delay(3000)
            index++
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        FlowHeader(onBack = null, backEnabled = false, branding = null, showsBrand = false)
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            MorphingShape(Modifier.size(64.dp))
            Spacer(Modifier.height(20.dp))
            Text(
                c.text(keys[index]),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (detail != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    c.text(detail),
                    style = MaterialTheme.typography.bodySmall,
                    color = faintTone(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/**
 * FloatingLabelField.tsx: an outlined field whose label sits on the outline once filled.
 *
 * [format] rewrites what was typed (a Ghana Card PIN gains "GHA-" and its dash). The cursor then
 * stays behind the character just typed, or the next key would land in the middle of the number.
 */
@Composable
internal fun Field(
    label: String,
    value: String,
    tag: String,
    onChange: (String) -> Unit,
    type: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    format: ((String) -> String)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactions = remember {
        androidx.compose.foundation.interaction.MutableInteractionSource()
    }
    val focused by interactions.collectIsFocusedAsState()
    val floating = focused || value.isNotEmpty()
    val ground = webSurface()
    Box(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        val textStyle =
            MaterialTheme.typography.bodyLarge.copy(
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        val cursorBrush =
            androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary)
        val keyboard = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false)
        val outline =
            Modifier.fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag(tag)
                .background(ground, MaterialTheme.shapes.large)
                .border(
                    if (focused) 2.dp else 1.dp,
                    if (focused) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    MaterialTheme.shapes.large,
                )
                .semantics { contentDescription = label }
        val decoration: @Composable (@Composable () -> Unit) -> Unit = { inner ->
            Box(
                Modifier.padding(start = 14.dp, end = if (trailing == null) 14.dp else 54.dp)
                    .padding(top = 16.dp, bottom = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                inner()
            }
        }
        if (format == null)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                enabled = enabled,
                singleLine = true,
                interactionSource = interactions,
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                keyboardOptions = keyboard,
                modifier = outline,
                decorationBox = decoration,
            )
        else
            BasicTextField(
                state = formattedText(value, onChange),
                enabled = enabled,
                inputTransformation = remember(format) { FormatAsTyped(format) },
                lineLimits = TextFieldLineLimits.SingleLine,
                interactionSource = interactions,
                textStyle = textStyle,
                cursorBrush = cursorBrush,
                keyboardOptions = keyboard,
                modifier = outline,
                decorator = { decoration(it) },
            )
        Text(
            label,
            style =
                if (floating) MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp)
                else MaterialTheme.typography.bodyLarge,
            color =
                if (focused) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                if (floating)
                    Modifier.padding(start = 10.dp)
                        .offset(y = (-8).dp)
                        .background(ground)
                        .padding(horizontal = 4.dp)
                        .clearAndSetSemantics {}
                else
                    Modifier.align(Alignment.CenterStart)
                        .padding(start = 14.dp, end = if (trailing == null) 0.dp else 54.dp)
                        .clearAndSetSemantics {},
        )
        if (trailing != null) {
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 3.dp)) { trailing() }
        }
    }
}

/** Rewrites each edit before the field shows it, so the next key always meets the formatted text. */
private class FormatAsTyped(private val format: (String) -> String) : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val typed = asCharSequence().toString()
        val text = format(typed)
        if (text == typed) return
        val cursor = IDDetailsInput.cursorAfterFormat(typed, selection.end, text)
        replace(0, length, text)
        placeCursorBeforeCharAt(cursor)
    }
}

/** The text of a formatting field, kept equal to [value]: edits go to [onChange], a new [value] comes in. */
@Composable
private fun formattedText(value: String, onChange: (String) -> Unit): TextFieldState {
    val state = remember { TextFieldState(value) }
    val settled = remember { arrayOf(value) }
    val text = state.text.toString()
    SideEffect {
        if (text != settled[0]) {
            settled[0] = text
            onChange(text)
        } else if (value != text) {
            settled[0] = value
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    return state
}

@Composable
internal fun SelectionField(
    label: String,
    value: String,
    tag: String,
    enabled: Boolean,
    calendar: Boolean = false,
    action: () -> Unit,
) {
    val ground = webSurface()
    Box(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag(tag)
                .background(ground, MaterialTheme.shapes.large)
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                .clickable(enabled = enabled, role = Role.Button, onClick = action)
                .semantics {
                    contentDescription = label
                    stateDescription = value
                }
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                value.ifEmpty { label },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            val ink = MaterialTheme.colorScheme.onSurfaceVariant
            Canvas(Modifier.size(18.dp).clearAndSetSemantics {}) {
                val path = androidx.compose.ui.graphics.Path()
                if (calendar) {
                    drawRoundRect(
                        ink,
                        androidx.compose.ui.geometry.Offset(size.width * .1f, size.height * .2f),
                        androidx.compose.ui.geometry.Size(size.width * .8f, size.height * .7f),
                        androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                    )
                    drawLine(
                        ink,
                        androidx.compose.ui.geometry.Offset(size.width * .1f, size.height * .4f),
                        androidx.compose.ui.geometry.Offset(size.width * .9f, size.height * .4f),
                        1.dp.toPx(),
                    )
                    drawLine(
                        ink,
                        androidx.compose.ui.geometry.Offset(size.width * .3f, size.height * .05f),
                        androidx.compose.ui.geometry.Offset(size.width * .3f, size.height * .3f),
                        1.dp.toPx(),
                    )
                    drawLine(
                        ink,
                        androidx.compose.ui.geometry.Offset(size.width * .7f, size.height * .05f),
                        androidx.compose.ui.geometry.Offset(size.width * .7f, size.height * .3f),
                        1.dp.toPx(),
                    )
                } else {
                    // The web's "m7 10 5 5 5-5" in a 24 box, stroke 1.8, drawn at 18dp.
                    val u = size.width / 24f
                    path.moveTo(7 * u, 10 * u)
                    path.lineTo(12 * u, 15 * u)
                    path.lineTo(17 * u, 10 * u)
                    drawPath(
                        path,
                        ink,
                        style =
                            androidx.compose.ui.graphics.drawscope.Stroke(
                                1.8f * u,
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                join = androidx.compose.ui.graphics.StrokeJoin.Round,
                            ),
                    )
                }
            }
        }
        if (value.isNotEmpty())
            Text(
                label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.padding(start = 10.dp)
                        .offset(y = (-8).dp)
                        .background(ground)
                        .padding(horizontal = 4.dp)
                        .clearAndSetSemantics {},
            )
    }
}

/** Default web grounds; an integrator's explicit surface still wins. */
@Composable
internal fun webSurface(): Color =
    if (LocalPalette.current == Palette.Light || LocalPalette.current == Palette.Dark)
        MaterialTheme.colorScheme.background
    else MaterialTheme.colorScheme.surface

/** The welcome illustration: an ID card in a soft wash, with a small check. */
@Composable
internal fun IdentityHero() {
    val info = infoTone()
    val wash = heroWash()
    val card = MaterialTheme.colorScheme.background
    val soft = accentSoft()
    val blob = blobTone()
    Canvas(Modifier.size(width = 132.dp, height = 112.dp).clearAndSetSemantics {}) {
        val u = size.width / 132f
        val line = Color(0xFFC4C8BB)
        fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x * u, y * u)
        fun sz(w: Float, h: Float) = androidx.compose.ui.geometry.Size(w * u, h * u)
        drawCircle(wash, 50f * u, o(66f, 58f))
        drawRoundRect(card, o(22f, 40f), sz(70f, 46f), androidx.compose.ui.geometry.CornerRadius(6f * u))
        drawRoundRect(
            line,
            o(22f, 40f),
            sz(70f, 46f),
            androidx.compose.ui.geometry.CornerRadius(6f * u),
            style = androidx.compose.ui.graphics.drawscope.Stroke(1f * u),
        )
        drawRoundRect(soft, o(30f, 50f), sz(18f, 24f), androidx.compose.ui.geometry.CornerRadius(3f * u))
        listOf(52f to 30f, 61f to 22f, 70f to 26f).forEach { (y, w) ->
            drawRoundRect(line, o(54f, y), sz(w, 4f), androidx.compose.ui.geometry.CornerRadius(2f * u))
        }
        // `WelcomeArt`: a blue shield with a tick beside the card.
        val shield =
            androidx.compose.ui.graphics.Path().apply {
                moveTo(96f * u, 30f * u)
                lineTo(114f * u, 37f * u)
                lineTo(114f * u, 50f * u)
                cubicTo(114f * u, 61f * u, 106f * u, 69f * u, 96f * u, 72f * u)
                cubicTo(86f * u, 69f * u, 78f * u, 61f * u, 78f * u, 50f * u)
                lineTo(78f * u, 37f * u)
                close()
            }
        drawPath(shield, info)
        val check =
            androidx.compose.ui.graphics.Path().apply {
                moveTo(88f * u, 50f * u)
                lineTo(94f * u, 56f * u)
                lineTo(105f * u, 44f * u)
            }
        drawPath(
            check,
            Color.White,
            style =
                androidx.compose.ui.graphics.drawscope.Stroke(
                    3.5f * u,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
        )
        drawCircle(Color(0xFFF2B705), 3f * u, o(22f, 28f))
        drawCircle(blob, 3f * u, o(114f, 86f))
    }
}

/** One horizontal document row; only its label column grows at large font scales. */
@Composable
internal fun DocumentRow(
    number: Int,
    label: String,
    complete: Boolean,
    status: String,
    replacement: String? = null,
    enabled: Boolean = true,
    onReplace: () -> Unit = {},
) {
    val light = LocalPalette.current == Palette.Light
    // The web's checklist (Checklist.tsx): a #F6F6F6 card, a slate #E2E8F0 number disc,
    // and a #F1F5F9 disc with slate #1E293B ink once done (not the success green).
    val doneInk = if (light) Color(0xFF1E293B) else Color(LocalPalette.current.success)
    val discFill =
        when {
            light && complete -> Color(0xFFF1F5F9)
            light -> Color(0xFFE2E8F0)
            complete -> Color(LocalPalette.current.success).copy(alpha = .12f)
            else -> MaterialTheme.colorScheme.outline
        }
    Panel(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(44.dp)
                    .background(discFill, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (complete) "✓" else number.toString(),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    ),
                    color = if (complete) doneInk else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style =
                        MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        ),
                )
                if (replacement != null)
                    TextButton(
                        onClick = onReplace,
                        enabled = enabled,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            replacement,
                            style = MaterialTheme.typography.bodySmall,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        )
                    }
            }
            Text(
                status,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight =
                        if (complete) androidx.compose.ui.text.font.FontWeight.Medium
                        else androidx.compose.ui.text.font.FontWeight.Normal,
                ),
                color = if (complete) doneInk else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 90.dp),
            )
        }
    }
}

@Composable
internal fun BriefPoint(text: String) {
    Panel {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.padding(top = 9.dp)
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
            Text(
                text,
                style =
                    MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 24.sp),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun Support(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun ChecklistSkeleton(count: Int) {
    val loading = LocalCopy.current.text("checklist.loading")
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics { contentDescription = loading },
    ) {
        repeat(count) {
            Panel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier.size(44.dp)
                            .background(MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Box(
                        Modifier.weight(1f)
                            .height(16.dp)
                            .background(MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Box(
                        Modifier.width(56.dp)
                            .height(12.dp)
                            .background(MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
internal fun TintedPanel(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    Panel(
        color =
            if (palette == Palette.Light) Color(0xFFF4F4F5) else MaterialTheme.colorScheme.surface,
        borderColor =
            if (palette == Palette.Light) Color(0xFFD4D4D8)
            else if (palette == Palette.Dark) Color(0xFFD4D4D8).copy(alpha = .3f)
            else MaterialTheme.colorScheme.outline,
        content = content,
    )
}

@Composable
internal fun StatusCard(
    title: String,
    detail: String,
    badge: String,
    note: String? = null,
    active: Boolean = false,
    tone: Color = Color(LocalPalette.current.success),
    items: List<ScreeningItem> = emptyList(),
) {
    val card: @Composable ColumnScope.() -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(36.dp)
                    .background(tone.copy(alpha = .12f), MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(10.dp).background(tone, CircleShape))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            fontSize = 14.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        ),
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                badge.uppercase(java.util.Locale.getDefault()),
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                    ),
                color = tone,
                modifier =
                    Modifier.widthIn(max = 100.dp)
                        .background(tone.copy(alpha = .1f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        if (active)
            LinearProgressIndicator(
                Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = tone,
                trackColor = tone.copy(alpha = .12f),
            )
        items.forEach { item ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            ScreeningRow(item)
        }
        if (note != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Text(
                note,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (active) TintedPanel(content = card) else Panel(content = card)
}

/** One search on the status screen, as in `Status.tsx`. */
@Composable
private fun ScreeningRow(item: ScreeningItem) {
    val c = LocalCopy.current
    val name = when (item.kind) {
        "global_watchlist" -> c.text("status.screening.global_watchlist")
        "criminal_record" -> c.text("status.screening.criminal_record")
        "driving_licence" -> c.text("status.screening.driving_licence")
        "proof_of_address" -> c.text("status.screening.proof_of_address")
        else -> c.text("status.screening.other")
    }
    val accent = MaterialTheme.colorScheme.primary
    val warning = Color(LocalPalette.current.warning)
    val page = MaterialTheme.colorScheme.background
    val (label, foreground, background) = when (item.state) {
        ScreeningState.CLEAR -> Triple(c.text("status.screening.state.clear"), accent, accentSoft())
        ScreeningState.NEEDS_YOU -> Triple(c.text("status.screening.state.needs_you"), warning, warning.copy(alpha = .12f))
        ScreeningState.IN_REVIEW -> Triple(c.text("status.screening.state.in_review"), MaterialTheme.colorScheme.onSurface, page)
        ScreeningState.RUNNING -> Triple(c.text("status.screening.state.running"), accent, page)
    }
    Row(
        Modifier.fillMaxWidth().testTag("identified-screening-${item.kind}").semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(24.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            if (item.state == ScreeningState.CLEAR) {
                Box(Modifier.size(20.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                    Text("✓", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall)
                }
            } else MorphingShape(Modifier.size(12.dp))
        }
        Text(
            name,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            modifier = Modifier.weight(1f),
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
            color = foreground,
            modifier = Modifier.background(background, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
internal fun StatusGlyph(tone: StatusTone, color: Color) {
    Canvas(Modifier.size(44.dp).clearAndSetSemantics {}) {
        val unit = size.width / 24f
        val path =
            androidx.compose.ui.graphics.Path().apply {
                when (tone) {
                    StatusTone.SUCCESS -> {
                        moveTo(5 * unit, 12 * unit)
                        lineTo(10 * unit, 17 * unit)
                        lineTo(19 * unit, 7 * unit)
                    }
                    StatusTone.FAILURE -> {
                        moveTo(17 * unit, 7 * unit)
                        lineTo(7 * unit, 17 * unit)
                        moveTo(7 * unit, 7 * unit)
                        lineTo(17 * unit, 17 * unit)
                    }
                    StatusTone.ATTENTION -> {
                        moveTo(12 * unit, 8 * unit)
                        lineTo(12 * unit, 13 * unit)
                        moveTo(12 * unit, 16 * unit)
                        lineTo(12.01f * unit, 16 * unit)
                    }
                    StatusTone.WAITING -> {
                        moveTo(12 * unit, 7 * unit)
                        lineTo(12 * unit, 12 * unit)
                        lineTo(15 * unit, 14 * unit)
                    }
                }
            }
        drawPath(
            path,
            color,
            style =
                androidx.compose.ui.graphics.drawscope.Stroke(
                    2 * unit,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
        )
    }
}

/**
 * The hosted flow's disclosure chevron, "M6 9l6 6 6-6" in a 24 box with a 2 stroke,
 * turned over when open. Drawn rather than typed: the "⌄" glyph sat in a tall,
 * narrow text box and read as a stray mark.
 */
@Composable
internal fun DisclosureChevron(
    open: Boolean,
    size: androidx.compose.ui.unit.Dp,
    color: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current,
) {
    Canvas(
        Modifier.size(size)
            .graphicsLayer { rotationZ = if (open) 180f else 0f }
            .clearAndSetSemantics {}
    ) {
        val u = this.size.width / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(6 * u, 9 * u)
            lineTo(12 * u, 15 * u)
            lineTo(18 * u, 9 * u)
        }
        drawPath(
            path,
            color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                2 * u,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}
