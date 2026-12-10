package com.isem.thirtyonedaysofandroidai.presentation.localchat

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.ReplyStats
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCornerShape
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SendIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.StopIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TextLinkButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import org.koin.androidx.compose.koinViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LocalChatRoot(viewModel: LocalChatViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LocalChatScreen(
        state = state,
        onLoad = viewModel::load,
        onDraftChange = viewModel::onDraftChange,
        onSend = viewModel::send,
        onStop = viewModel::stop,
        onNewChat = viewModel::newChat,
    )
}

/** Day 10: the model card on top, the chat in the middle, the question box at the bottom. */
@Composable
fun LocalChatScreen(
    state: LocalChatUiState,
    onLoad: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            // Keeps the question box and Send above the keyboard.
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar(newChatEnabled = state.isLoaded && state.messages.isNotEmpty(), onNewChat = onNewChat)
        ModelCard(model = state.model, onLoad = onLoad)
        Messages(state = state, modifier = Modifier.weight(1f))
        InputRow(state = state, onDraftChange = onDraftChange, onSend = onSend, onStop = onStop)
    }
}

/** The screen's own top bar: the title and the New chat action. */
@Composable
private fun TopBar(newChatEnabled: Boolean, onNewChat: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.local_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        TextLinkButton(onClick = onNewChat, enabled = newChatEnabled) {
            Text(stringResource(R.string.local_new_chat))
        }
    }
}

@Composable
private fun ModelCard(model: ModelState, onLoad: () -> Unit) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (model is ModelState.Loaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
    ) {
        when (model) {
            ModelState.NotLoaded -> {
                Text(stringResource(R.string.local_not_loaded), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.local_not_loaded_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(12.dp))
                PrimaryButton(onClick = onLoad, minHeight = 48.dp) { Text(stringResource(R.string.local_load)) }
            }
            ModelState.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.local_loading), style = MaterialTheme.typography.titleMedium)
            }
            is ModelState.Loaded -> Text(
                text = stringResource(R.string.local_loaded, model.backend, model.loadMs),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            is ModelState.Missing -> {
                Text(stringResource(R.string.local_missing_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.local_missing_body, model.fileName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(8.dp))
                CommandBox("adb push ${model.fileName} ${model.folder}/")
                Spacer(Modifier.size(12.dp))
                SecondaryButton(onClick = onLoad, minHeight = 48.dp) { Text(stringResource(R.string.local_check_again)) }
            }
            is ModelState.Failed -> {
                Text(
                    text = stringResource(
                        when (model.error) {
                            LoadError.OUT_OF_MEMORY -> R.string.local_error_memory
                            LoadError.LOAD_FAILED -> R.string.local_error_load
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.size(12.dp))
                SecondaryButton(onClick = onLoad, minHeight = 48.dp) { Text(stringResource(R.string.local_try_again)) }
            }
        }
    }
}

/** The adb command in a monospaced box the user can select and copy. */
@Composable
private fun CommandBox(command: String) {
    Surface(
        shape = AppCornerShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SelectionContainer {
            Text(
                text = command,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
private fun Messages(state: LocalChatUiState, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val count = state.messages.size
    val lastLength = state.messages.lastOrNull()?.text?.length ?: 0
    // Follows the reply while it streams: a new piece makes the last item taller, not the list longer.
    LaunchedEffect(count, lastLength) {
        if (count > 0) listState.scrollToItem(count - 1, scrollOffset = 100_000)
    }
    if (count == 0) {
        Text(
            text = if (state.isLoaded) stringResource(R.string.local_empty) else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.fillMaxWidth(),
        )
        return
    }
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(state.messages, key = { it.id }) { message ->
            if (message.fromUser) UserBubble(message.text) else ModelBubble(message)
        }
    }
}

/** My questions: right, in filled green cards. */
@Composable
private fun UserBubble(text: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Spacer(Modifier.width(BubbleInset))
        Surface(
            shape = AppCornerShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Text(text = text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
        }
    }
}

/** Gemma's replies: left, in white outlined cards, with the timing in small grey text under them. */
@Composable
private fun ModelBubble(message: LocalMessage) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AppCard {
                if (message.text.isEmpty() && message.end == null) {
                    val thinking = stringResource(R.string.local_thinking)
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(18.dp)
                            .semantics { contentDescription = thinking },
                        strokeWidth = 2.dp,
                    )
                } else if (message.text.isNotEmpty()) {
                    Text(text = message.text, style = MaterialTheme.typography.bodyLarge)
                }
                when (message.end) {
                    ReplyEnd.OUT_OF_MEMORY, ReplyEnd.FAILED -> Text(
                        text = stringResource(
                            if (message.end == ReplyEnd.OUT_OF_MEMORY) R.string.local_reply_memory else R.string.local_reply_failed,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Unit
                }
            }
            footer(message)?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Spacer(Modifier.width(BubbleInset))
    }
}

/** "First token 640 ms · ≈ 24 tokens/s" once done, "Stopped" after Stop. */
@Composable
private fun footer(message: LocalMessage): String? = when {
    message.stats != null -> stringResource(
        R.string.local_stats,
        message.stats.firstTokenMs,
        speedText(message.stats.tokensPerSecond),
    )
    message.end == ReplyEnd.STOPPED -> stringResource(R.string.local_stopped)
    else -> null
}

/** Whole tokens a second from 10 up, one decimal below. */
internal fun speedText(tokensPerSecond: Double): String =
    if (tokensPerSecond >= 10) tokensPerSecond.roundToInt().toString()
    else String.format(Locale.US, "%.1f", tokensPerSecond)

/** The question box, with Send, or Stop while a reply streams. */
@Composable
private fun InputRow(state: LocalChatUiState, onDraftChange: (String) -> Unit, onSend: () -> Unit, onStop: () -> Unit) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTextField(
            value = state.draft,
            onValueChange = onDraftChange,
            placeholder = stringResource(R.string.local_placeholder),
            enabled = state.isLoaded,
            maxLines = 4,
            modifier = Modifier.weight(1f),
        )
        if (state.isStreaming) {
            StopIconButton(onClick = onStop, contentDescription = stringResource(R.string.stop))
        } else {
            SendIconButton(
                onClick = onSend,
                contentDescription = stringResource(R.string.send),
                enabled = state.canSend,
            )
        }
    }
}

/** Keeps every bubble at most ~85% of the width, so the two sides stay apart. */
private val BubbleInset = 48.dp

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
private annotation class LocalChatPreviews

@Composable
private fun LocalChatPreviewFrame(state: LocalChatUiState) {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            LocalChatScreen(state = state, onLoad = {}, onDraftChange = {}, onSend = {}, onStop = {}, onNewChat = {})
        }
    }
}

@LocalChatPreviews
@Composable
private fun LocalChatNotLoadedPreview() = LocalChatPreviewFrame(LocalChatUiState())

@LocalChatPreviews
@Composable
private fun LocalChatMissingPreview() = LocalChatPreviewFrame(
    LocalChatUiState(
        model = ModelState.Missing(
            folder = "/storage/emulated/0/Android/data/com.isem.thirtyonedaysofandroidai/files",
            fileName = "gemma.litertlm",
        ),
    ),
)

@LocalChatPreviews
@Composable
private fun LocalChatLoadingPreview() = LocalChatPreviewFrame(LocalChatUiState(model = ModelState.Loading))

@LocalChatPreviews
@Composable
private fun LocalChatStreamingPreview() = LocalChatPreviewFrame(previewChat)

@LocalChatPreviews
@Composable
private fun LocalChatFailedPreview() = LocalChatPreviewFrame(
    LocalChatUiState(model = ModelState.Failed(LoadError.OUT_OF_MEMORY)),
)

private val previewChat = LocalChatUiState(
    model = ModelState.Loaded(backend = "GPU", loadMs = 3_420),
    messages = listOf(
        LocalMessage(0, true, "What does remember do in Compose?"),
        LocalMessage(
            1, false,
            "remember keeps a value across recompositions of the same composable. The value is lost when " +
                "the composable leaves the composition or the activity is recreated.",
            stats = ReplyStats(firstTokenMs = 640, tokensPerSecond = 24.3),
        ),
        LocalMessage(2, true, "And rememberSaveable?"),
        LocalMessage(3, false, "rememberSaveable also survives a configuration change"),
    ),
    isStreaming = true,
)
