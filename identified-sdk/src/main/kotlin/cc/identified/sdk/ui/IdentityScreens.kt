package cc.identified.sdk.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*
import java.text.Collator

@Composable
internal fun NameScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    var first by m.drafts::first
    var middle by m.drafts::middle
    var last by m.drafts::last
    Shell(
        m,
        s,
        "name.title",
        "name.subtitle",
        FlowScreen.YOUR_NAME,
        footer = {
            Primary(c.text(if (s.busy) "flow.saving" else "flow.continue"), !s.busy) {
                m.saveName(first, middle, last)
            }
        },
    ) {
        if (s.session?.firstName.isNullOrEmpty() && !s.session?.fullName.isNullOrEmpty())
            Body(c.text("name.previous", s.session!!.fullName!!))
        Field(c.text("name.first"), first, "identified-first-name", { first = it })
        Field(c.text("name.middle"), middle, "identified-middle-name", { middle = it })
        Field(c.text("name.last"), last, "identified-last-name", { last = it })
    }
}

/**
 * IdDetails.tsx: first "Provide an ID" (issuing country and ID type, a tap moves on), then the
 * details for that ID.
 */
@Composable
internal fun IdScreen(m: FlowViewModel, s: FlowState) {
    val c = LocalCopy.current
    var showsDobPicker by remember { mutableStateOf(false) }
    val options = IDDetailsInput.options(s.session?.allowedIdTypes.orEmpty(), s.session?.requiredChecks.orEmpty())
    var dob by m.drafts::dob
    var type by m.drafts::idType
    var number by m.drafts::idNumber
    var issuer by m.drafts::passportIssuer
    var countryCode by m.drafts::idCountry
    var showsIssuerPicker by remember { mutableStateOf(false) }
    var showsCountryPicker by remember { mutableStateOf(false) }
    // Back from the documents with everything saved, or a single choice: open on the details.
    var showsDetails by rememberSaveable {
        mutableStateOf(options.size == 1 || (type.isNotEmpty() && dob.isNotEmpty() && number.isNotEmpty()))
    }
    LaunchedEffect(options) {
        if (options.size == 1) {
            type = options[0].key
            showsDetails = true
        } else if (options.none { it.key == type }) type = ""
    }
    val country = IdCountries.country(countryCode)
    val isNationalId = type == IDDetailsInput.nationalID
    val isGhanaCard = isNationalId && country.code == IdCountries.defaultCode
    val issuerCodes = IDDetailsInput.passportIssuerOptions(s.session, type)
    val issuers = remember(issuerCodes, c.locale) {
        val other = IDDetailsInput.otherPassportIssuer
        val order = Collator.getInstance(c.locale)
        issuerCodes.filter { it != other }
            .map { it to IDDetailsInput.passportIssuerName(it, c.locale) }
            .sortedWith { left, right -> order.compare(left.second, right.second) } +
            issuerCodes.filter { it == other }.map { it to c.text("id.passport_issuer_other") }
    }
    val backToChoice = showsDetails && options.size > 1
    androidx.activity.compose.BackHandler(enabled = backToChoice && !s.busy) {
        showsDetails = false
        m.errorKey(null)
    }
    CompositionLocalProvider(LocalIdCountry provides country) {
        val registry = country.nationalId.registry
        Shell(
            m,
            s,
            step = FlowScreen.ID_DETAILS,
            titleCopy = when {
                !showsDetails -> c.text("id.choose.title")
                isNationalId -> c.text("id.details.title", country.nationalIdLabel(c.language))
                else -> c.text("id.title")
            },
            subtitleCopy = when {
                !showsDetails -> c.text("id.choose.subtitle")
                isNationalId && registry != null -> c.text("id.details.registry", registry)
                else -> c.text("id.subtitle")
            },
            onBack = if (backToChoice) ({ showsDetails = false; m.errorKey(null) }) else null,
            footer = {
                if (showsDetails)
                    Primary(
                        c.text(if (s.busy) "flow.saving" else "id.next"),
                        !s.busy && options.isNotEmpty() && number.isNotBlank(),
                    ) {
                        m.saveIdDetails(dob, type, number, issuer, country.code)
                    }
                else if (options.isNotEmpty())
                    Primary(c.text("id.next"), type.isNotEmpty() && !s.busy, tag = "identified-id-next") {
                        m.errorKey(null)
                        showsDetails = true
                    }
            },
        ) {
            if (showsDetails) {
                if (issuers.isNotEmpty()) {
                    SelectionField(
                        c.text("id.passport_issuer"),
                        issuers.firstOrNull { it.first == issuer }?.second.orEmpty(),
                        "identified-passport-issuer",
                        !s.busy,
                    ) {
                        showsIssuerPicker = true
                    }
                }
                // The web's order: the number, its hint, then the date of birth.
                if (isGhanaCard) {
                    GhanaPinField(country.numberLabel(c.language), number, !s.busy) { number = it }
                } else {
                    Field(
                        if (isNationalId) country.numberLabel(c.language) else c.text("id.number"),
                        number,
                        "identified-id-number",
                        { number = it },
                        type =
                            if (isNationalId && country.nationalId.pattern?.startsWith("^\\d") == true)
                                androidx.compose.ui.text.input.KeyboardType.Number
                            else androidx.compose.ui.text.input.KeyboardType.Text,
                    )
                    if (isNationalId) Support(country.hint(c.language))
                }
                SecondaryDate(dob, enabled = !s.busy) { showsDobPicker = true }
            } else {
                if (options.isNotEmpty()) {
                    SelectionField(
                        c.text("id.country"),
                        country.name(c.language),
                        "identified-id-country",
                        !s.busy,
                    ) {
                        showsCountryPicker = true
                    }
                    Text(
                        c.text("id.choose.hint"),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = faintTone(),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                Column(
                    Modifier.fillMaxWidth()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .selectableGroup()
                        .semantics { contentDescription = c.text("id.type") },
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    options.forEach { option ->
                        IdTypeRow(option.key, country, selected = type == option.key, enabled = !s.busy) {
                            if (type != option.key) {
                                type = option.key
                                number = ""
                                issuer = ""
                            }
                            m.errorKey(null)
                        }
                    }
                }
                if (options.isEmpty()) Text(c.text("id.unavailable"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (showsCountryPicker) {
        val countries = remember(c.language) { IdCountries.sorted(c.language) }
        IDChoiceSheet(
            c.text("id.country"),
            countries.map { it.code to it.name(c.language) },
            countryCode,
            searchLabel = c.text("id.country.search"),
            emptyLabel = c.text("id.country.none"),
            onDismiss = { showsCountryPicker = false },
        ) {
            if (it != countryCode) {
                countryCode = it
                if (type == IDDetailsInput.nationalID) number = ""
                m.errorKey(null)
            }
            showsCountryPicker = false
        }
    }
    if (showsIssuerPicker) {
        IDChoiceSheet(c.text("id.passport_issuer"), issuers, issuer, onDismiss = { showsIssuerPicker = false }) {
            issuer = it
            m.errorKey(null)
            showsIssuerPicker = false
        }
    }
    if (showsDobPicker) {
        DobPicker(value = dob, onSelected = { dob = it }, onDismiss = { showsDobPicker = false })
    }
}

/** One ID type on "Provide an ID": a radio row, as on the web. Next moves on to the details. */
@Composable
private fun IdTypeRow(key: String, country: IdCountry, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalCopy.current
    val title = if (key == IDDetailsInput.nationalID) country.nationalIdLabel(c.language) else c.idType(key)
    val registry = country.nationalId.registry
    val detail = if (key == IDDetailsInput.nationalID && registry != null) c.text("id.recommended", registry) else null
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(MaterialTheme.colorScheme.surface)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag("identified-id-type-$key")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style =
                    MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    ),
            )
            if (detail != null)
                Text(detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IDChoiceSheet(
    title: String,
    options: List<Pair<String, String>>,
    selection: String,
    searchLabel: String? = null,
    emptyLabel: String? = null,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val c = LocalCopy.current
    var query by remember { mutableStateOf("") }
    val shown =
        if (searchLabel == null || query.isBlank()) options
        else options.filter { it.second.contains(query.trim(), ignoreCase = true) || it.first.equals(query.trim(), ignoreCase = true) }
    PickerSheet(title, onDismiss) {
        if (searchLabel != null) {
            Box(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp)) {
                Field(searchLabel, query, "identified-picker-search", { query = it })
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    title.uppercase(c.locale),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        letterSpacing = 1.04.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (shown.isEmpty() && emptyLabel != null) {
                item { Text(emptyLabel, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(shown, key = { it.first }) { (key, label) ->
                val selected = key == selection
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .background(
                            if (selected) accentSoft()
                            else androidx.compose.ui.graphics.Color.Transparent,
                            androidx.compose.foundation.shape.RoundedCornerShape(
                                (LocalAppearance.current.cornerRadius.coerceAtLeast(0f) * .75f).dp
                            ),
                        )
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(key) })
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                        modifier = Modifier.weight(1f),
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (selected) {
                        Text("✓", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }
        }
    }
}

@Composable
internal fun SecondaryDate(value: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalCopy.current
    val display =
        remember(value, c.locale) {
            DobDates.parse(value)?.let { DobDates.display(it, c.locale) } ?: value
        }
    SelectionField(
        c.text("id.dob"),
        display,
        "identified-dob",
        enabled,
        calendar = true,
        action = onClick,
    )
}
