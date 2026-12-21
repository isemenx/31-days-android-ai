package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.androidengineers.agent_quickstart_android.model.AgentVisualState
import com.androidengineers.agent_quickstart_android.model.ConversationUiState
import com.androidengineers.agent_quickstart_android.model.TranscriptSpeaker
import com.androidengineers.agent_quickstart_android.model.TranscriptTurnStatus
import com.androidengineers.agent_quickstart_android.ui.ConversationViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class VoiceStatus { READY, CONNECTING, LISTENING, THINKING, SPEAKING, CONNECTED, ENDING, DISCONNECTED }

data class VoiceLine(val key: String, val fromUser: Boolean, val text: String, val live: Boolean)

data class VoiceSession(
    val status: VoiceStatus = VoiceStatus.READY,
    val inConversation: Boolean = false,
    val micOn: Boolean = true,
    val lines: List<VoiceLine> = emptyList(),
    val problem: String? = null,
) {
    val busy: Boolean get() = status == VoiceStatus.CONNECTING || status == VoiceStatus.ENDING
}

class VoiceActions(val start: () -> Unit, val end: () -> Unit, val toggleMic: () -> Unit)

@Composable
fun VoiceScreen(
    onChannel: (String?) -> Unit,
    voice: ConversationViewModel = conversationViewModel(),
    content: @Composable (VoiceSession, VoiceActions) -> Unit,
) {
    val state by voice.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val channel by rememberUpdatedState(onChannel)

    // The bridge lives exactly as long as the conversation.
    LaunchedEffect(state.channelName) { channel(state.channelName) }

    val granted = { ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    LaunchedEffect(Unit) { voice.updateMicrophonePermission(granted()) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        voice.updateMicrophonePermission(ok)
        if (ok) voice.startConversation()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? Activity
    // Agora bills by the minute: end in the background and when Talk is left, not on rotation.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isChangingConfigurations != true) voice.endWhenReady()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (activity?.isChangingConfigurations != true) voice.endWhenReady()
        }
    }

    val actions = remember(voice) {
        VoiceActions(
            start = {
                if (granted()) {
                    voice.updateMicrophonePermission(true)
                    voice.startConversation()
                } else {
                    askMic.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            end = voice::endConversation,
            toggleMic = voice::toggleMicrophone,
        )
    }
    content(state.toSession(), actions)
}

/** endConversation() does nothing while starting, so wait until it settles. */
private fun ConversationViewModel.endWhenReady() {
    viewModelScope.launch {
        val settled = uiState.first { !it.isStarting && !it.isStopping }
        if (settled.inConversation) endConversation()
    }
}

internal fun ConversationUiState.toSession(): VoiceSession {
    val status = when {
        isStopping -> VoiceStatus.ENDING
        isStarting -> VoiceStatus.CONNECTING
        !inConversation -> VoiceStatus.READY
        else -> when (agentVisualState) {
            AgentVisualState.LISTENING -> VoiceStatus.LISTENING
            AgentVisualState.THINKING -> VoiceStatus.THINKING
            AgentVisualState.SPEAKING -> VoiceStatus.SPEAKING
            AgentVisualState.DISCONNECTED -> VoiceStatus.DISCONNECTED
            AgentVisualState.WAITING, AgentVisualState.IDLE -> VoiceStatus.CONNECTED
        }
    }
    val turns = transcriptHistory + listOfNotNull(liveTranscript?.takeIf { live -> transcriptHistory.none { it.key == live.key } })
    return VoiceSession(
        status = status,
        inConversation = inConversation,
        micOn = micEnabled,
        lines = turns.filter { it.text.isNotBlank() }.map {
            VoiceLine(it.key, it.speaker == TranscriptSpeaker.USER, it.text.trim(), it.status == TranscriptTurnStatus.IN_PROGRESS)
        },
        problem = errorMessage ?: warningMessage,
    )
}

/** A Navigation 3 entry gives no APPLICATION_KEY, so the AndroidViewModel gets the Application by hand. */
@Composable
private fun conversationViewModel(): ConversationViewModel {
    val application = LocalContext.current.applicationContext as Application
    return viewModel(factory = viewModelFactory { initializer { ConversationViewModel(application) } })
}
