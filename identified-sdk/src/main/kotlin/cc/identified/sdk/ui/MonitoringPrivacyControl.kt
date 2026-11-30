package cc.identified.sdk.ui

import androidx.compose.runtime.Composable

@Composable
internal fun MonitoringPrivacyControl(model: FlowViewModel, state: FlowState) {
    val copy = LocalCopy.current
    val preference = state.monitoringPreference
    if (preference == MonitoringPreference.WITHDRAWN) {
        Support(copy.text("monitoring.withdrawn"))
    } else if (state.canWithdrawMonitoring) {
        if (preference == MonitoringPreference.UNCONFIRMED) Support(copy.text("monitoring.unconfirmed"))
        Secondary(copy.text("monitoring.withdraw"), preference != MonitoringPreference.WITHDRAWING, action = model::withdrawMonitoring)
        if (preference == MonitoringPreference.WITHDRAWAL_FAILED) Support(copy.text("monitoring.withdraw_failed"))
    }
}
