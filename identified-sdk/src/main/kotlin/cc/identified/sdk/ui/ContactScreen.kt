package cc.identified.sdk.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import cc.identified.sdk.core.ContactChannel
import cc.identified.sdk.core.ContactRules
import java.util.Date
import kotlinx.coroutines.delay

/** The server owns challenge expiry, resend limits, and the verified state. */
@Composable
internal fun ContactScreen(model: FlowViewModel, state: FlowState, channel: ContactChannel) {
    val copy = LocalCopy.current
    val timeFormat = DateFormat.getTimeFormat(LocalContext.current)
    val contact = state.contact(channel)
    var destination by remember(channel) { mutableStateOf("") }
    var code by remember(channel) { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var statusRequested by remember(channel) { mutableStateOf(false) }
    // The previous capture can still be clearing its busy flag when this screen mounts.
    LaunchedEffect(model, channel, state.busy) {
        if (!state.busy && !statusRequested) {
            statusRequested = true
            model.refreshContactStatus(channel)
        }
    }
    LaunchedEffect(contact.destination) {
        if (destination.isBlank() && contact.destination.isNotBlank()) destination = contact.destination
    }
    LaunchedEffect(contact.challengeId) { code = "" }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    val loading = !statusRequested || state.busy
    val expired = contact.expiresAtMillis?.let { now >= it } ?: false
    val canResend = now >= (contact.resendAtMillis ?: 0L)
    val canSend = !loading && canResend && channel.normalizedDestination(destination) != null
    val prefix = "contact.${channel.key}"
    val verified = contact.verified == true
    val codeStage = contact.challengeId != null && !verified
    val brand = state.session?.branding?.displayName?.takeIf { it.isNotBlank() } ?: copy.text("contact.brand_fallback")
    val shown = channel.normalizedDestination(destination) ?: destination
    val changeDestination = {
        code = ""
        model.changeContactDestination(channel)
    }
    Shell(
        model, state, step = channel.screen,
        titleCopy = copy.text(
            when {
                verified -> "$prefix.confirmed"
                codeStage -> "contact.code_title"
                else -> "$prefix.title"
            }
        ),
        subtitleCopy = when {
            verified -> null
            codeStage -> copy.text("$prefix.sent", shown)
            channel == ContactChannel.EMAIL -> copy.text("contact.email.subtitle", brand)
            else -> copy.text("contact.phone.subtitle")
        },
        onBack = if (codeStage) ({ if (!loading) changeDestination() }) else null,
        footer = {
            when {
                verified -> Primary(copy.text("flow.continue"), !loading, "identified-contact-continue") {
                    model.continueAfterContact(channel)
                }
                !codeStage -> Primary(copy.text("contact.send"), canSend, "identified-contact-send") {
                    model.requestContactCode(channel, destination)
                }
                else -> Primary(copy.text("$prefix.verify"), !loading && !expired && ContactRules.validCode(code), "identified-contact-verify") {
                    model.verifyContactCode(channel, code)
                }
            }
        },
    ) {
        if (verified) {
            Support(copy.text("$prefix.verified", contact.destination))
        } else if (codeStage) {
            CodeBoxes(code, copy.text("contact.code"), !loading) { code = ContactRules.normalizedCode(it) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { model.requestContactCode(channel, destination) }, enabled = canSend) {
                    Text(copy.text("contact.resend"), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = changeDestination, enabled = !loading) {
                    Text(
                        copy.text("$prefix.change"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
            if (expired) Support(copy.text("contact.expired"))
            if (!canResend) contact.resendAtMillis?.let { Support(copy.text("contact.resend_at", timeFormat.format(Date(it)))) }
        } else {
            Field(
                copy.text("$prefix.field"), destination, "identified-contact-${channel.key}",
                {
                    destination = it
                    code = ""
                    model.changeContactDestination(channel)
                },
                if (channel == ContactChannel.PHONE) KeyboardType.Phone else KeyboardType.Email,
                enabled = !loading,
            )
            Text(
                copy.text("contact.expires_note"),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = faintTone(),
            )
            if (!canResend) contact.resendAtMillis?.let { Support(copy.text("contact.resend_at", timeFormat.format(Date(it)))) }
            if (loading && contact.verified == null) CircularProgressIndicator()
        }
    }
}

/** Six boxes over one real field, so paste and one-time-code autofill still work. */
@Composable
private fun CodeBoxes(value: String, label: String, enabled: Boolean, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth().focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .testTag("identified-contact-code")
            .semantics { contentDescription = label },
        decorationBox = { _ ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(6) { index ->
                    val active = focused && (index == value.length || (index == 5 && value.length == 6))
                    Box(
                        Modifier.weight(1f).height(54.dp)
                            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                            .border(
                                if (active) 2.dp else 1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(8.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            value.getOrNull(index)?.toString().orEmpty(),
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontFamily = FontFamily.Monospace),
                        )
                    }
                }
            }
        },
    )
}
