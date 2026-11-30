package cc.identified.sdk.ui

import androidx.compose.runtime.Composable

@Composable
internal fun InstallationPrivacyControl(model: FlowViewModel, state: FlowState) {
    if (state.session?.appInstallationSignalScope == null) return
    val copy = LocalCopy.current
    val withdrawal = state.installationWithdrawal
    if (withdrawal == InstallationWithdrawal.REMOVED) {
        Support(copy.text("installation.removed"))
    } else {
        Secondary(copy.text("installation.remove"), withdrawal != InstallationWithdrawal.PENDING, action = model::removeInstallationRecognition)
        if (withdrawal == InstallationWithdrawal.FAILED) Support(copy.text("installation.remove_failed"))
    }
}
