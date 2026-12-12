package com.isem.thirtyonedaysofandroidai.presentation.setup

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.DownloadError
import com.isem.thirtyonedaysofandroidai.domain.DownloadState
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.androidx.compose.koinViewModel

@Composable
fun ModelSetupRoot(onStartChatting: () -> Unit, viewModel: ModelSetupViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Granted or not, the download starts: without the permission it runs with no visible notification.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.download()
    }
    val download = {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else viewModel.download()
    }
    ModelSetupScreen(
        state = state,
        onDownload = download,
        onCancel = viewModel::cancel,
        onWifiOnlyChange = viewModel::onWifiOnlyChange,
        onStartChatting = onStartChatting,
    )
}

/** Day 12: one card that always shows the download's true state, and what can be done in it. */
@Composable
fun ModelSetupScreen(
    state: ModelSetupUiState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onStartChatting: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                text = stringResource(R.string.modelsetup_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.modelsetup_model, state.modelName, state.totalMb),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AppCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = when (state.state) {
                DownloadState.Ready -> MaterialTheme.colorScheme.primary
                is DownloadState.Failed -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outline
            },
        ) {
            StateContent(state, onDownload, onCancel, onStartChatting)
            if (state.showsWifiSwitch) {
                Spacer(Modifier.size(8.dp))
                WifiOnlyRow(state.wifiOnly, onWifiOnlyChange)
            }
        }
        if (state.state is DownloadState.NotDownloaded || state.state is DownloadState.Downloading) {
            Text(
                text = stringResource(R.string.modelsetup_background_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StateContent(
    state: ModelSetupUiState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onStartChatting: () -> Unit,
) {
    when (val download = state.state) {
        null -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        DownloadState.NotDownloaded -> {
            Text(stringResource(R.string.modelsetup_needed, state.totalMb), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(12.dp))
            PrimaryButton(onClick = onDownload, minHeight = 48.dp) { Text(stringResource(R.string.modelsetup_download)) }
        }
        is DownloadState.Waiting -> {
            // WorkManager waits for the network and the back-off together, so both lines are true at once.
            Text(
                text = stringResource(if (download.wifiOnly) R.string.modelsetup_waiting_wifi else R.string.modelsetup_waiting_network),
                style = MaterialTheme.typography.titleMedium,
            )
            if (download.attempt > 0) {
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.modelsetup_waiting_retry, download.attempt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(12.dp))
            SecondaryButton(onClick = onCancel, minHeight = 48.dp) { Text(stringResource(R.string.modelsetup_cancel)) }
        }
        is DownloadState.Downloading -> {
            Text(stringResource(R.string.modelsetup_downloading), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(12.dp))
            LinearProgressIndicator(
                progress = { (download.doneMb.toFloat() / download.totalMb).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(R.string.modelsetup_progress, download.doneMb, download.totalMb),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.size(12.dp))
            SecondaryButton(onClick = onCancel, minHeight = 48.dp) { Text(stringResource(R.string.modelsetup_cancel)) }
        }
        DownloadState.Checking -> {
            Text(stringResource(R.string.modelsetup_checking), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(12.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        DownloadState.Ready -> {
            Text(
                text = stringResource(R.string.modelsetup_ready),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = stringResource(R.string.modelsetup_ready_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(12.dp))
            PrimaryButton(onClick = onStartChatting, minHeight = 48.dp) { Text(stringResource(R.string.modelsetup_start_chatting)) }
        }
        is DownloadState.Failed -> {
            Text(
                text = errorText(download.error),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.size(12.dp))
            PrimaryButton(onClick = onDownload, minHeight = 48.dp) { Text(stringResource(R.string.modelsetup_try_again)) }
        }
    }
}

@Composable
private fun errorText(error: DownloadError): String = when (error) {
    is DownloadError.NotEnoughSpace -> stringResource(R.string.modelsetup_error_space, error.neededMb)
    DownloadError.Damaged -> stringResource(R.string.modelsetup_error_damaged)
    is DownloadError.Network -> stringResource(R.string.modelsetup_error_network, error.message)
    DownloadError.Unknown -> stringResource(R.string.modelsetup_error_unknown)
}

/** The whole row toggles, so the target is the row, not only the 48dp switch. */
@Composable
private fun WifiOnlyRow(wifiOnly: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = wifiOnly, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.modelsetup_wifi_only), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = wifiOnly, onCheckedChange = null)
    }
}

private val previewBase = ModelSetupUiState(modelName = "gemma-4-E2B-it.litertlm", totalMb = 2_588)

@Composable
private fun SetupPreviewFrame(state: ModelSetupUiState) {
    ThirtyOneDaysOfAndroidAITheme { ModelSetupScreen(state, {}, {}, {}, {}) }
}

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupNotDownloadedPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.NotDownloaded))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupWaitingWifiPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Waiting(wifiOnly = true, attempt = 0)))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupWaitingNetworkPreview() =
    SetupPreviewFrame(previewBase.copy(state = DownloadState.Waiting(wifiOnly = false, attempt = 0), wifiOnly = false))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupWaitingRetryPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Waiting(wifiOnly = true, attempt = 2)))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupDownloadingPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Downloading(1_035, 2_588)))

@Preview(showBackground = true, heightDp = 420, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SetupDownloadingDarkPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Downloading(1_035, 2_588)))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupCheckingPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Checking))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupReadyPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Ready))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupDamagedPreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Failed(DownloadError.Damaged)))

@Preview(showBackground = true, heightDp = 420)
@Composable
private fun SetupNoSpacePreview() = SetupPreviewFrame(previewBase.copy(state = DownloadState.Failed(DownloadError.NotEnoughSpace(2_688))))

@Preview(showBackground = true, heightDp = 420, fontScale = 2f)
@Composable
private fun SetupNetworkErrorLargeFontPreview() =
    SetupPreviewFrame(previewBase.copy(state = DownloadState.Failed(DownloadError.Network("Unable to resolve host \"huggingface.co\""))))

@Preview(showBackground = true, heightDp = 200)
@Composable
private fun SetupStartingPreview() = SetupPreviewFrame(previewBase)
