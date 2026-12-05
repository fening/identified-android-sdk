package cc.identified.sdk.ui

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import cc.identified.sdk.*
import cc.identified.sdk.capture.*
import cc.identified.sdk.core.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IdentifiedContent(
    configuration: IdentifiedConfiguration,
    onFinish: (IdentifiedResult) -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    val factory =
        remember(configuration) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    FlowViewModel(
                        ClientFlowApi(ApiClient(configuration.baseUrl, configuration.sessionToken)),
                        InstallationRecognitionStore(java.io.File(appContext.noBackupFilesDir, "cc.identified.recognition")),
                    )
                        as T
            }
        }
    val model: FlowViewModel = viewModel(factory = factory)
    val state by model.state.collectAsState()
    val callback by rememberUpdatedState(onFinish)
    val context = LocalContext.current
    val appConfiguration = LocalConfiguration.current
    val appDirection = LocalLayoutDirection.current
    val selectedLocale = state.languageChoice
        ?: state.session?.flowTemplate?.selectedLocale(appConfiguration.locales.toLanguageTags().split(","))
    val preferredLocale = selectedLocale?.let {
        val locale = Locale.forLanguageTag(it)
        if (locale.language == "fr" || locale.language == "en") locale else Locale.ENGLISH
    }
    val copyContext = remember(context, appConfiguration, preferredLocale) {
        if (preferredLocale == null) context else ContextThemeWrapper(context, context.theme).apply {
            applyOverrideConfiguration(Configuration(appConfiguration).apply { setLocale(preferredLocale) })
        }
    }
    val copy = remember(copyContext, selectedLocale) { Copy(copyContext, selectedLocale) }
    LaunchedEffect(model) { model.loadIfNeeded() }
    LaunchedEffect(state.result) { model.takeResult()?.let(callback) }
    IdentifiedTheme(configuration.appearance) {
        // The resource override belongs to the SDK flow, including camera and picker resources.
        CompositionLocalProvider(
            LocalContext provides copyContext,
            LocalConfiguration provides if (preferredLocale == null) appConfiguration else copyContext.resources.configuration,
            LocalLayoutDirection provides if (preferredLocale == null) appDirection else LayoutDirection.Ltr,
            LocalCopy provides copy,
            LocalReturnButtonTitle provides configuration.returnButtonTitle?.trim()?.takeIf { it.isNotEmpty() },
        ) {
            BackHandler { model.back() }
            Surface(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                color = MaterialTheme.colorScheme.background,
            ) {
                when (state.stage) {
                    Stage.LOADING -> Shell(model, state) { Loading(copy.text("entry.checking")) }
                    Stage.UNAVAILABLE ->
                        Shell(
                            model,
                            state,
                            "entry.unavailable.title",
                            "entry.unavailable.body",
                            footer = {
                                Primary(
                                    copy.text("entry.unavailable.retry"),
                                    !state.busy,
                                    "identified-continue",
                                    action = model::load,
                                )
                            },
                        ) {}
                    Stage.READY ->
                        key(state.route) {
                            when (val route = state.route) {
                                Route.Entry -> EntryScreen(model, state)
                                Route.Consent -> ConsentScreen(model, state)
                                Route.Terms -> {
                                    ConsentScreen(model, state)
                                    ModalBottomSheet(
                                        onDismissRequest = model::back,
                                        sheetState =
                                            rememberModalBottomSheetState(
                                                skipPartiallyExpanded = true
                                            ),
                                    ) {
                                        TermsScreen(model, state)
                                    }
                                }
                                is Route.Step ->
                                    when (val d = route.destination) {
                                        Destination.Checklist -> ChecklistScreen(model, state)
                                        Destination.YourName -> NameScreen(model, state)
                                        Destination.IdDetails -> IdScreen(model, state)
                                        is Destination.Documents ->
                                            CaptureScreen(model, state, d.startAt, selfie = false, openCamera = d.openCamera)
                                        Destination.Selfie ->
                                            CaptureScreen(model, state, null, true)
                                        Destination.ProofOfAddress -> AddressScreen(model, state)
                                        Destination.ContactEmail -> ContactScreen(model, state, ContactChannel.EMAIL)
                                        Destination.ContactPhone -> ContactScreen(model, state, ContactChannel.PHONE)
                                        Destination.Review -> ReviewScreen(model, state)
                                        Destination.Status -> StatusScreen(model, state)
                                    }
                            }
                        }
                }
            }
        }
    }
}
