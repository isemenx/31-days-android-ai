package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.CREATE_TASK
import com.isem.thirtyonedaysofandroidai.domain.LIST_TASKS
import com.isem.thirtyonedaysofandroidai.domain.MAKE_PLAN
import com.isem.thirtyonedaysofandroidai.domain.NOTES_BETWEEN
import com.isem.thirtyonedaysofandroidai.domain.REMEMBER
import com.isem.thirtyonedaysofandroidai.domain.SEARCH_NOTES
import com.isem.thirtyonedaysofandroidai.domain.SET_REMINDER
import com.isem.thirtyonedaysofandroidai.domain.StepOutcome
import com.isem.thirtyonedaysofandroidai.domain.StopReason
import com.isem.thirtyonedaysofandroidai.domain.ToolStep
import com.isem.thirtyonedaysofandroidai.domain.VoiceRoute
import com.isem.thirtyonedaysofandroidai.domain.textOrNull
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PlainIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

@Composable
fun TalkScreen(
    state: TalkUiState,
    route: VoiceRoute,
    onBack: () -> Unit,
    onOpenTasks: () -> Unit,
    onAgree: () -> Unit,
    onAllow: () -> Unit,
    onDontAllow: () -> Unit,
    modifier: Modifier = Modifier,
    talk: @Composable () -> Unit = {},
    voice: VoiceSession? = null,
    voiceActions: VoiceActions? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        ) {
            BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.talk_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            PlainIconButton(
                onClick = onOpenTasks,
                painter = painterResource(R.drawable.ic_checklist),
                contentDescription = stringResource(R.string.assistant_tasks),
            )
        }
        when (state.agreed) {
            null -> Unit
            false -> Notice(route, onContinue = onAgree, onCancel = onBack)
            true -> {
                val listState = rememberLazyListState()
                val last = (voice?.lines?.size ?: 0) + state.happened.size
                LaunchedEffect(last, voice?.lines?.lastOrNull()?.text) {
                    if (voice != null && last > 0) listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (voice != null && voiceActions != null) {
                        item(key = "voice") { VoiceCard(voice, voiceActions) }
                        items(voice.lines, key = { "line-" + it.key }) { line ->
                            if (line.fromUser) QuestionBubble(line.text) else Said(stringResource(R.string.talk_yaad_said), line.text)
                        }
                    } else {
                        item(key = "session") { Session(state, talk) }
                    }
                    happened(state.happened)
                }
                state.pending?.let { ApprovalCard(it, onAllow = onAllow, onDontAllow = onDontAllow) }
                if (state.notificationsOff) {
                    Text(
                        stringResource(R.string.assistant_notifications_off),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceCard(session: VoiceSession, actions: VoiceActions) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                voiceStatusText(session.status),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                stringResource(if (session.inConversation) R.string.talk_voice_hint_on else R.string.talk_voice_hint_off),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            session.problem?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (session.inConversation) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(onClick = actions.toggleMic, enabled = !session.busy, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                        Text(stringResource(if (session.micOn) R.string.talk_mic_off else R.string.talk_mic_on))
                    }
                    PrimaryButton(onClick = actions.end, enabled = !session.busy, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.talk_end))
                    }
                }
            } else {
                PrimaryButton(onClick = actions.start, enabled = !session.busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_mic), contentDescription = null, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.talk_start), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun voiceStatusText(status: VoiceStatus): String = stringResource(
    when (status) {
        VoiceStatus.READY -> R.string.talk_status_ready
        VoiceStatus.CONNECTING -> R.string.talk_status_connecting
        VoiceStatus.LISTENING -> R.string.talk_status_listening
        VoiceStatus.THINKING -> R.string.talk_status_thinking
        VoiceStatus.SPEAKING -> R.string.talk_status_speaking
        VoiceStatus.CONNECTED -> R.string.talk_status_connected
        VoiceStatus.ENDING -> R.string.talk_status_ending
        VoiceStatus.DISCONNECTED -> R.string.talk_status_disconnected
    },
)

private fun LazyListScope.happened(lines: List<HappenedLine>) {
    item(key = "happened") {
        Text(
            stringResource(R.string.talk_happened),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
        )
    }
    if (lines.isEmpty()) {
        item(key = "nothing") {
            Text(
                stringResource(R.string.talk_happened_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    items(lines.asReversed(), key = { it.id }) { line ->
        Text(happenedText(line), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Session(state: TalkUiState, talk: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.talk_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        talk()
        state.heard?.let { heard -> Said(stringResource(R.string.talk_you_said), heard) }
        when {
            state.thinking -> {
                Text(
                    stringResource(R.string.talk_thinking),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                RetryingText(state.retrying)
            }
            state.answer != null -> Said(stringResource(R.string.talk_yaad_said), spoken(state.answer))
        }
        state.firstSoundMs?.let { ms ->
            Text(
                stringResource(R.string.talk_first_sound, ms),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Said(who: String, text: String) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(who, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Notice(route: VoiceRoute, onContinue: () -> Unit, onCancel: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.talk_notice_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(if (route == VoiceRoute.AGORA) R.string.talk_notice_agora else R.string.talk_notice_phone),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(onClick = onCancel, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.talk_cancel))
                }
                PrimaryButton(onClick = onContinue, minHeight = 48.dp, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.talk_continue))
                }
            }
        }
    }
}

@Composable
private fun happenedText(line: HappenedLine): String {
    val step = line.step
    val arg = { name: String -> line.args.textOrNull(name).orEmpty() }
    if (step.outcome != StepOutcome.DONE || step.status == "already exists" || step.status == "already set") return stepText(step)
    return when (step.tool) {
        SEARCH_NOTES -> stringResource(R.string.talk_did_search)
        CREATE_TASK -> stringResource(R.string.talk_did_task, arg("title"))
        SET_REMINDER -> stringResource(R.string.talk_did_reminder, arg("message"))
        REMEMBER -> stringResource(R.string.talk_did_remember, arg("fact"))
        LIST_TASKS -> stringResource(R.string.talk_did_list)
        NOTES_BETWEEN -> stringResource(R.string.talk_did_dated)
        MAKE_PLAN -> stringResource(R.string.talk_did_plan)
        else -> stepText(step)
    }
}

@Composable
private fun spoken(answer: TalkAnswer): String = spoken(LocalContext.current.resources, answer)

internal fun spoken(resources: Resources, answer: TalkAnswer): String = when (answer) {
    is TalkAnswer.Said -> answer.text.ifBlank { resources.getString(R.string.talk_spoken_empty) }
    is TalkAnswer.Stopped -> resources.getString(
        when (answer.why) {
            is StopReason.Unreachable -> R.string.talk_spoken_unreachable
            StopReason.ByUser -> R.string.talk_spoken_by_you
            else -> R.string.talk_spoken_too_long
        },
    )
}

@Composable
fun TalkButton(
    reply: suspend (heard: String) -> String,
    modifier: Modifier = Modifier,
    onFirstSound: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firstSound by rememberUpdatedState(onFirstSound)
    var unavailable by remember { mutableStateOf(false) }
    val voice = remember { Voice(context.applicationContext) { ms -> scope.launch { firstSound(ms) } } }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) voice.stop() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !heard.isNullOrBlank()) {
            val heardAt = SystemClock.elapsedRealtime()
            scope.launch { voice.speak(reply(heard), heardAt) }
        }
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton(
            onClick = {
                voice.stop() // a tap interrupts the old answer
                try {
                    listen.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM),
                    )
                    unavailable = false
                } catch (e: ActivityNotFoundException) {
                    unavailable = true
                }
            },
        ) {
            Icon(painterResource(R.drawable.ic_mic), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(stringResource(R.string.talk_button), modifier = Modifier.padding(start = 8.dp))
        }
        if (unavailable) {
            Text(
                stringResource(R.string.talk_no_recognizer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Keeps an answer until TextToSpeech is ready: speak() before init is silently dropped. */
private class Voice(context: android.content.Context, private val onFirstSound: (Long) -> Unit) {
    private var ready = false
    private var waiting: Pair<String, Long>? = null
    private var started: Long = 0
    private val tts: TextToSpeech = TextToSpeech(context) { status ->
        ready = status == TextToSpeech.SUCCESS
        waiting?.let { (text, at) -> if (ready) speak(text, at) }
        waiting = null
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = onFirstSound(SystemClock.elapsedRealtime() - started)
            override fun onDone(utteranceId: String?) = Unit
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) = Unit
        })
    }

    fun speak(text: String, heardAt: Long) {
        if (!ready) {
            waiting = text to heardAt
            return
        }
        started = heardAt
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "yaad")
    }

    fun stop() {
        waiting = null
        tts.stop()
    }

    fun shutdown() = tts.shutdown()
}

@Composable
private fun TalkPreview(state: TalkUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            TalkScreen(
                state = state, route = VoiceRoute.PHONE, onBack = {}, onOpenTasks = {}, onAgree = {}, onAllow = {}, onDontAllow = {},
                talk = {
                    PrimaryButton(onClick = {}) {
                        Icon(painterResource(R.drawable.ic_mic), contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(stringResource(R.string.talk_button), modifier = Modifier.padding(start = 8.dp))
                    }
                },
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun TalkVoicePreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            TalkScreen(
                state = TalkUiState(
                    agreed = true,
                    pending = PendingApproval(CREATE_TASK, "Add task: Call the plumber"),
                    happened = listOf(HappenedLine(1, ToolStep(SEARCH_NOTES, StepOutcome.DONE, found = 2), emptyMap())),
                ),
                route = VoiceRoute.AGORA, onBack = {}, onOpenTasks = {}, onAgree = {}, onAllow = {}, onDontAllow = {},
                voice = VoiceSession(
                    status = VoiceStatus.LISTENING,
                    inConversation = true,
                    lines = listOf(
                        VoiceLine("1", fromUser = false, text = "Hi there!", live = false),
                        VoiceLine("2", fromUser = true, text = "When is my internet bill due?", live = false),
                        VoiceLine("3", fromUser = false, text = "It's due on Friday the twenty-fifth.", live = false),
                        VoiceLine("4", fromUser = true, text = "Add a task to call the plumber", live = true),
                    ),
                ),
                voiceActions = VoiceActions({}, {}, {}),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TalkNoticePreview() = TalkPreview(TalkUiState(agreed = false))

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TalkAnsweredPreview() = TalkPreview(
    TalkUiState(
        agreed = true,
        heard = "When is my internet bill due?",
        answer = TalkAnswer.Said("Your internet bill of two hundred and fifty hryvnias is due on Friday the twenty-fifth."),
        firstSoundMs = 2_140,
        happened = listOf(HappenedLine(1, ToolStep(SEARCH_NOTES, StepOutcome.DONE, found = 3), emptyMap())),
    ),
)

@Preview(showBackground = true)
@Composable
private fun TalkAllowPreview() = TalkPreview(
    TalkUiState(
        agreed = true,
        heard = "Add a task to call the plumber",
        thinking = true,
        pending = PendingApproval(CREATE_TASK, "Add task: Call the plumber"),
        happened = listOf(
            HappenedLine(1, ToolStep(SEARCH_NOTES, StepOutcome.DONE, found = 1), emptyMap()),
            HappenedLine(2, ToolStep(CREATE_TASK, StepOutcome.DECLINED), mapOf("title" to JsonPrimitive("Call the plumber"))),
        ),
    ),
)
