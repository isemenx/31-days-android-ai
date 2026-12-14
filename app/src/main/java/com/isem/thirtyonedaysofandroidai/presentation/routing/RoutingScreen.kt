package com.isem.thirtyonedaysofandroidai.presentation.routing

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Badge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.CloudPolicy
import com.isem.thirtyonedaysofandroidai.domain.Decision
import com.isem.thirtyonedaysofandroidai.domain.Kind
import com.isem.thirtyonedaysofandroidai.domain.RoutingRules
import com.isem.thirtyonedaysofandroidai.domain.Where
import com.isem.thirtyonedaysofandroidai.domain.Why
import com.isem.thirtyonedaysofandroidai.domain.estimateTokens
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TonalButton
import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.androidx.compose.koinViewModel
import java.util.Locale

@Composable
fun RoutingRoot(onOpenModelSetup: () -> Unit, viewModel: RoutingViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(RoutingPage.CHAT) }
    BackHandler(enabled = page != RoutingPage.CHAT) { page = RoutingPage.CHAT }

    // The phone's model is loaded while the tab is on screen and the app in front, and closed when
    // the app goes to the background or the tab is left. A rotation keeps it.
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalContext.current as? Activity
    val currentViewModel by rememberUpdatedState(viewModel)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> currentViewModel.onForeground()
                Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) currentViewModel.onBackground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (activity?.isChangingConfigurations != true) currentViewModel.onBackground()
        }
    }

    when (page) {
        RoutingPage.CHAT -> RoutingScreen(
            state = state,
            maxDeviceTokens = RoutingRules().deviceMaxInputTokens,
            onKind = viewModel::setKind,
            onPrompt = viewModel::setPrompt,
            onExample = viewModel::useExample,
            onPrivate = viewModel::setPrivate,
            onSend = viewModel::send,
            onStop = viewModel::stop,
            onOpenSettings = { page = RoutingPage.SETTINGS },
            onOpenLog = { page = RoutingPage.LOG },
            onOpenModelSetup = onOpenModelSetup,
        )
        RoutingPage.SETTINGS -> CloudSettingsScreen(
            policy = state.policy,
            onPolicy = viewModel::setPolicy,
            onBack = { page = RoutingPage.CHAT },
        )
        RoutingPage.LOG -> RouteLogScreen(decisions = state.decisions, onBack = { page = RoutingPage.CHAT })
    }
}

/** Day 14: the task, the text, Keep this private and Send; the answer with where it ran and why. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutingScreen(
    state: RoutingUiState,
    maxDeviceTokens: Int,
    onKind: (Kind) -> Unit,
    onPrompt: (String) -> Unit,
    onExample: () -> Unit,
    onPrivate: (Boolean) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenModelSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.routing_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.routing_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        StatusCard(state = state, onOpenSettings = onOpenSettings, onOpenLog = onOpenLog)
        Text(text = stringResource(R.string.routing_task), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kind.entries.forEach { kind ->
                AppChip(
                    selected = state.kind == kind,
                    onClick = { onKind(kind) },
                    label = kind.label(),
                    enabled = !state.isAnswering,
                )
            }
        }
        AppTextField(
            value = state.prompt,
            onValueChange = onPrompt,
            label = stringResource(R.string.routing_prompt),
            enabled = !state.isAnswering,
            minLines = 3,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.routing_tokens, estimateTokens(state.prompt).grouped(), maxDeviceTokens.grouped()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TonalButton(onClick = onExample, icon = painterResource(R.drawable.ic_shuffle), enabled = !state.isAnswering) {
                Text(stringResource(R.string.routing_example))
            }
        }
        PrivateSwitch(checked = state.private, enabled = !state.isAnswering, onCheckedChange = onPrivate)
        if (state.isAnswering) {
            SecondaryButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.routing_stop))
            }
        } else {
            PrimaryButton(onClick = onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.routing_send))
            }
        }
        state.blocked?.let { why ->
            BlockedCard(why = why, onOpenSettings = onOpenSettings, onOpenModelSetup = onOpenModelSetup)
        }
        state.error?.let { error -> ErrorCard(text = error.text(), onRetry = onSend) }
        if (state.source != null || (state.isAnswering && state.blocked == null)) {
            ReplyCard(source = state.source, reply = state.reply, isAnswering = state.isAnswering)
        }
    }
}

@Composable
private fun StatusCard(state: RoutingUiState, onOpenSettings: () -> Unit, onOpenLog: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.device == DeviceStatus.LOADING) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(text = state.device.label(), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = stringResource(R.string.routing_policy_status, state.policy.label()),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                TonalButton(onClick = onOpenSettings, icon = painterResource(R.drawable.ic_settings)) {
                    Text(stringResource(R.string.routing_settings))
                }
                TonalButton(onClick = onOpenLog, icon = painterResource(R.drawable.ic_history)) {
                    Text(stringResource(R.string.routing_log))
                    if (state.decisions.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Text(state.decisions.size.toString()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateSwitch(checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(R.string.routing_private), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.routing_private_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ReplyCard(source: SourceLabel?, reply: String, isAnswering: Boolean) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            source?.let { SourceChip(it) }
            when {
                reply.isNotEmpty() -> Text(text = reply, style = MaterialTheme.typography.bodyLarge)
                isAnswering -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.routing_waiting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The small label above a reply: a phone or a cloud, then the reason. Green for the phone, blue for the cloud (as on Day 9). */
@Composable
private fun SourceChip(source: SourceLabel) {
    val onPhone = source.where == Where.DEVICE
    val color = if (onPhone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, color),
        contentColor = color,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                painter = painterResource(if (onPhone) R.drawable.ic_phone else R.drawable.ic_cloud),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(
                    if (onPhone) R.string.routing_source_device else R.string.routing_source_cloud,
                    source.why.text(),
                ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun BlockedCard(why: Why, onOpenSettings: () -> Unit, onOpenModelSetup: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = why.text(), style = MaterialTheme.typography.bodyLarge)
            // A missing model can be downloaded; the cloud setting only helps when it, not the private switch, blocked it.
            if (why == Why.NOT_DOWNLOADED_NO_CLOUD || why == Why.NOT_DOWNLOADED_PRIVATE) {
                PrimaryButton(onClick = onOpenModelSetup) { Text(stringResource(R.string.routing_open_download)) }
            }
            if (why == Why.NOT_DOWNLOADED_NO_CLOUD || why == Why.TOO_LONG_NO_CLOUD) {
                SecondaryButton(onClick = onOpenSettings) { Text(stringResource(R.string.routing_open_settings)) }
            }
        }
    }
}

/** "Use the cloud": Never, Wi-Fi only or Allowed, kept with DataStore. */
@Composable
fun CloudSettingsScreen(policy: CloudPolicy, onPolicy: (CloudPolicy) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle(text = stringResource(R.string.routing_settings_title), onBack = onBack)
        Text(text = stringResource(R.string.routing_use_cloud), style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.selectableGroup()) {
            CloudPolicy.entries.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(selected = option == policy, role = Role.RadioButton, onClick = { onPolicy(option) }),
                ) {
                    RadioButton(selected = option == policy, onClick = null)
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(text = option.label(), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = option.hint(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.routing_settings_private_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The last 50 decisions: task, route, reason, whether it fell back, and the time. */
@Composable
fun RouteLogScreen(decisions: List<Decision>, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle(text = stringResource(R.string.routing_log_title), onBack = onBack)
        Text(
            text = stringResource(if (decisions.isEmpty()) R.string.routing_log_empty else R.string.routing_log_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        decisions.forEach { DecisionRow(it) }
    }
}

@Composable
private fun DecisionRow(decision: Decision) {
    val onPhone = decision.route == Where.DEVICE
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(if (onPhone) R.drawable.ic_phone else R.drawable.ic_cloud),
                contentDescription = null,
                tint = if (onPhone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${decision.kind.label()} · " +
                        stringResource(if (onPhone) R.string.routing_log_route_device else R.string.routing_log_route_cloud),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = decision.why.text() + if (decision.fellBack) " · " + stringResource(R.string.routing_log_fell_back) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.routing_log_ms, decision.totalMs.grouped()),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PageTitle(text: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.routing_back))
        Text(text = text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
    }
}

/** 1,234: the thousands comma the app uses in English. */
private fun Number.grouped(): String = String.format(Locale.US, "%,d", this)

@Composable
private fun Kind.label(): String = stringResource(
    when (this) {
        Kind.SHORT -> R.string.routing_kind_short
        Kind.SUMMARY -> R.string.routing_kind_summary
        Kind.JSON -> R.string.routing_kind_json
    },
)

@Composable
private fun CloudPolicy.label(): String = stringResource(
    when (this) {
        CloudPolicy.NEVER -> R.string.routing_policy_never
        CloudPolicy.WIFI_ONLY -> R.string.routing_policy_wifi
        CloudPolicy.ALLOWED -> R.string.routing_policy_allowed
    },
)

@Composable
private fun CloudPolicy.hint(): String = stringResource(
    when (this) {
        CloudPolicy.NEVER -> R.string.routing_policy_never_hint
        CloudPolicy.WIFI_ONLY -> R.string.routing_policy_wifi_hint
        CloudPolicy.ALLOWED -> R.string.routing_policy_allowed_hint
    },
)

@Composable
private fun DeviceStatus.label(): String = stringResource(
    when (this) {
        DeviceStatus.NOT_DOWNLOADED -> R.string.routing_device_not_downloaded
        DeviceStatus.LOADING -> R.string.routing_device_loading
        DeviceStatus.READY -> R.string.routing_device_ready
        DeviceStatus.RELEASED -> R.string.routing_device_released
        DeviceStatus.FAILED -> R.string.routing_device_failed
    },
)

@Composable
private fun Why.text(): String = stringResource(
    when (this) {
        Why.NOT_DOWNLOADED_NO_CLOUD -> R.string.routing_why_not_downloaded_no_cloud
        Why.TOO_LONG_NO_CLOUD -> R.string.routing_why_too_long_no_cloud
        Why.NOT_DOWNLOADED_PRIVATE -> R.string.routing_why_not_downloaded_private
        Why.TOO_LONG_PRIVATE -> R.string.routing_why_too_long_private
        Why.MOBILE_DATA -> R.string.routing_why_mobile_data
        Why.PRIVATE -> R.string.routing_why_private
        Why.OFFLINE -> R.string.routing_why_offline
        Why.CLOUD_OFF -> R.string.routing_why_cloud_off
        Why.DEVICE_NOT_READY -> R.string.routing_why_device_not_ready
        Why.TOO_LONG -> R.string.routing_why_too_long
        Why.PHONE_HOT -> R.string.routing_why_phone_hot
        Why.BATTERY_SAVER -> R.string.routing_why_battery_saver
        Why.FASTER_HERE -> R.string.routing_why_faster_here
        Why.BETTER_IN_CLOUD -> R.string.routing_why_better_in_cloud
        Why.DEVICE_FAILED -> R.string.routing_why_device_failed
        Why.CLOUD_FAILED -> R.string.routing_why_cloud_failed
    },
)

// Previews: one per distinct state.

private val sampleDecisions = listOf(
    Decision(Kind.SHORT, Where.DEVICE, Why.OFFLINE, fellBack = false, totalMs = 1_834),
    Decision(Kind.SUMMARY, Where.CLOUD, Why.BETTER_IN_CLOUD, fellBack = false, totalMs = 854),
    Decision(Kind.JSON, Where.DEVICE, Why.FASTER_HERE, fellBack = true, totalMs = 3_204),
)

@Composable
private fun PreviewChat(state: RoutingUiState) = ThirtyOneDaysOfAndroidAITheme {
    Surface {
        RoutingScreen(
            state = state, maxDeviceTokens = 3_000, onKind = {}, onPrompt = {}, onExample = {}, onPrivate = {},
            onSend = {}, onStop = {}, onOpenSettings = {}, onOpenLog = {}, onOpenModelSetup = {},
        )
    }
}

@Preview(name = "Answer from the phone", heightDp = 900)
@Preview(name = "Answer from the phone · dark", heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RoutingDevicePreview() = PreviewChat(
    RoutingUiState(
        prompt = "In one sentence, what does a ViewModel do in Android?",
        device = DeviceStatus.READY,
        source = SourceLabel(Where.DEVICE, Why.FASTER_HERE),
        reply = "A ViewModel keeps a screen's state and survives configuration changes.",
        decisions = sampleDecisions,
    ),
)

@Preview(name = "Cloud, private off, streaming", heightDp = 900)
@Composable
private fun RoutingCloudPreview() = PreviewChat(
    RoutingUiState(
        kind = Kind.SUMMARY,
        prompt = "Summarise in three bullets: …",
        device = DeviceStatus.LOADING,
        source = SourceLabel(Where.CLOUD, Why.DEVICE_NOT_READY),
        reply = "• On-device GenAI APIs",
        isAnswering = true,
    ),
)

@Preview(name = "Waiting for the first words", heightDp = 900)
@Composable
private fun RoutingWaitingPreview() = PreviewChat(
    RoutingUiState(prompt = "Hello", private = true, device = DeviceStatus.READY, isAnswering = true),
)

@Preview(name = "Blocked: no model, no cloud", heightDp = 900)
@Composable
private fun RoutingBlockedPreview() = PreviewChat(
    RoutingUiState(prompt = "Hello", blocked = Why.NOT_DOWNLOADED_NO_CLOUD, policy = CloudPolicy.NEVER),
)

@Preview(name = "Blocked: too long and private", heightDp = 900)
@Composable
private fun RoutingTooLongPreview() = PreviewChat(
    RoutingUiState(prompt = "x".repeat(400), private = true, device = DeviceStatus.READY, blocked = Why.TOO_LONG_PRIVATE),
)

@Preview(name = "Error, model released", heightDp = 900)
@Composable
private fun RoutingErrorPreview() = PreviewChat(
    RoutingUiState(prompt = "Hello", device = DeviceStatus.RELEASED, error = AiError.OFFLINE),
)

@Preview(name = "Empty, model failed", heightDp = 900, fontScale = 2f)
@Composable
private fun RoutingEmptyLargeFontPreview() = PreviewChat(RoutingUiState(device = DeviceStatus.FAILED))

@Preview(name = "Settings")
@Preview(name = "Settings · dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CloudSettingsPreview() = ThirtyOneDaysOfAndroidAITheme {
    Surface { CloudSettingsScreen(policy = CloudPolicy.WIFI_ONLY, onPolicy = {}, onBack = {}) }
}

@Preview(name = "Route log")
@Preview(name = "Route log · dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteLogPreview() = ThirtyOneDaysOfAndroidAITheme {
    Surface { RouteLogScreen(decisions = sampleDecisions, onBack = {}) }
}

@Preview(name = "Route log · empty")
@Composable
private fun RouteLogEmptyPreview() = ThirtyOneDaysOfAndroidAITheme {
    Surface { RouteLogScreen(decisions = emptyList(), onBack = {}) }
}
