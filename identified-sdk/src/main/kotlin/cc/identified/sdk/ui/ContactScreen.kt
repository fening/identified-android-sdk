package cc.identified.sdk.ui

import android.text.format.DateFormat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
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
    Shell(
        model, state, step = channel.screen,
        title = "$prefix.title",
        subtitle = "$prefix.subtitle",
        footer = {
            when {
                contact.verified == true -> Primary(copy.text("flow.continue"), !loading, "identified-contact-continue") {
                    model.continueAfterContact(channel)
                }
                contact.challengeId == null -> Primary(copy.text("contact.send"), canSend, "identified-contact-send") {
                    model.requestContactCode(channel, destination)
                }
                else -> Primary(copy.text("$prefix.verify"), !loading && !expired && ContactRules.validCode(code), "identified-contact-verify") {
                    model.verifyContactCode(channel, code)
                }
            }
        },
    ) {
        if (contact.verified == true) {
            Support(copy.text("$prefix.verified", contact.destination))
        } else {
            Support(copy.text("$prefix.instructions"))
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
            if (contact.challengeId != null) {
                Field(
                    copy.text("contact.code"), code, "identified-contact-code",
                    { code = ContactRules.normalizedCode(it) }, KeyboardType.Number, enabled = !loading,
                )
                if (expired) {
                    Support(copy.text("contact.expired"))
                } else {
                    contact.expiresAtMillis?.let { Support(copy.text("contact.expiry", timeFormat.format(Date(it)))) }
                }
                Secondary(copy.text("contact.resend"), canSend) { model.requestContactCode(channel, destination) }
            }
            if (!canResend) {
                contact.resendAtMillis?.let { Support(copy.text("contact.resend_at", timeFormat.format(Date(it)))) }
            }
            if (loading && contact.verified == null) CircularProgressIndicator()
        }
    }
}
