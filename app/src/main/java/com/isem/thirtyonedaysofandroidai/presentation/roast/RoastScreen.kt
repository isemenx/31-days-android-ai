package com.isem.thirtyonedaysofandroidai.presentation.roast

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.RoastResult
import com.isem.thirtyonedaysofandroidai.domain.Style
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.io.File
import kotlin.math.roundToInt

// The victim from the Day 4 task.
private val sampleCode = """
    fun loadUsers() {
        Thread.sleep(5000) // wait for the API
        textView.text = users!!.toString()
    }
""".trimIndent()

@Composable
fun RoastRoot(
    modifier: Modifier = Modifier,
    viewModel: RoastViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RoastScreen(
        state = state,
        onStyleChange = viewModel::setStyle,
        onRoast = viewModel::roast,
        onCancel = viewModel::cancel,
        modifier = modifier,
    )
}

@Composable
fun RoastScreen(
    state: RoastUiState,
    onStyleChange: (Style) -> Unit,
    onRoast: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var code by rememberSaveable { mutableStateOf(sampleCode) }
    var shareError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardLayer = rememberGraphicsLayer()
    val shareTitle = stringResource(R.string.roast_share_title)

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text(stringResource(R.string.roast_code_label)) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Style.entries.forEach { style ->
                FilterChip(
                    selected = state.style == style,
                    onClick = { onStyleChange(style) },
                    label = { Text(stringResource(style.labelRes)) },
                    enabled = !state.isStreaming,
                )
            }
        }

        if (state.isStreaming) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.stop)) }
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        } else {
            Button(
                onClick = {
                    shareError = null
                    onRoast(code)
                },
                enabled = code.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.roast_me), style = MaterialTheme.typography.titleMedium)
            }
        }

        (state.error ?: shareError)?.let { error ->
            Text(
                text = stringResource(R.string.error_prefix, error),
                color = MaterialTheme.colorScheme.error,
            )
        }

        val card = state.card
        if (card != null && state.code != null) {
            RoastCard(
                code = state.code,
                result = card,
                modifier = Modifier.drawWithContent {
                    // Records the card into a layer, so Share can turn just the card into an image.
                    cardLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(cardLayer)
                },
            )
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        shareError = runCatching { shareCard(context, cardLayer, shareTitle) }
                            .exceptionOrNull()
                            ?.let { it.message ?: it.toString() }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.roast_share))
            }
        } else {
            state.reply?.let { reply ->
                if (!state.isStreaming && !state.cancelled) {
                    Text(
                        text = stringResource(R.string.roast_plain_reply),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(text = reply, style = MaterialTheme.typography.bodyLarge)
            }
            if (state.cancelled) {
                Text(
                    text = stringResource(R.string.cancelled),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val Style.labelRes: Int
    get() = when (this) {
        Style.PLAIN -> R.string.style_plain
        Style.PERSONA -> R.string.style_persona
        Style.EXAMPLES -> R.string.style_examples
    }

// The card is always dark, whatever the app theme, so a shared image looks the same everywhere.
private val CardBackground = Color(0xFF16161D)
private val CodeBackground = Color(0xFF23232D)
private val CardText = Color(0xFFF4F4F6)
private val CardMuted = Color(0xFFA0A0B0)
private val FixText = Color(0xFFB5E8C4)
private val ScoreRed = Color(0xFFFF5A5F)
private val ScoreAmber = Color(0xFFFFB020)
private val ScoreGreen = Color(0xFF3DDC84)

/** Red for 0–4, amber for 5–7, green for 8–10. */
internal fun scoreColor(score: Int): Color = when {
    score <= 4 -> ScoreRed
    score <= 7 -> ScoreAmber
    else -> ScoreGreen
}

/** The shareable card: the code, the roast, the fix, a big score and a footer. */
@Composable
fun RoastCard(
    code: String,
    result: RoastResult,
    modifier: Modifier = Modifier,
) {
    val monospace = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CardBackground)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = code,
            style = monospace,
            color = CardMuted,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.codeBlock(),
        )
        Text(
            text = result.roast,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = CardText,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.roast_fix_label),
                style = MaterialTheme.typography.labelLarge,
                color = CardMuted,
            )
            Text(text = result.fix, style = monospace, color = FixText, modifier = Modifier.codeBlock())
        }
        CountingScore(score = result.score)
        Text(
            text = stringResource(R.string.roast_footer),
            style = MaterialTheme.typography.labelSmall,
            color = CardMuted,
        )
    }
}

private fun Modifier.codeBlock(): Modifier = this
    .fillMaxWidth()
    .clip(RoundedCornerShape(12.dp))
    .background(CodeBackground)
    .padding(12.dp)

/** A huge number that counts up from 0 to [score]; its colour follows the number shown. */
@Composable
private fun CountingScore(score: Int) {
    // Previews show the final number, as they render a single frame.
    val start = if (LocalInspectionMode.current) score.toFloat() else 0f
    val shown = remember(score) { Animatable(start) }
    LaunchedEffect(score) {
        shown.animateTo(
            targetValue = score.toFloat(),
            animationSpec = tween(durationMillis = 600 + score * 80, easing = FastOutSlowInEasing),
        )
    }
    val value = shown.value.roundToInt()
    val description = stringResource(R.string.roast_score_description, score)
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Text(
            text = value.toString(),
            style = TextStyle(fontSize = 96.sp, lineHeight = 96.sp, fontWeight = FontWeight.Black),
            color = scoreColor(value),
        )
        Text(
            text = stringResource(R.string.roast_out_of_ten),
            style = MaterialTheme.typography.headlineSmall,
            color = CardMuted,
            modifier = Modifier.padding(start = 4.dp, bottom = 14.dp),
        )
    }
}

/** Saves the recorded card as a PNG in the cache folder and opens the share sheet. */
private suspend fun shareCard(context: Context, layer: GraphicsLayer, title: String) {
    val bitmap = layer.toImageBitmap().asAndroidBitmap()
    val file = withContext(Dispatchers.IO) {
        // A hardware bitmap can't always be compressed, so copy it into a software one first.
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        val software = if (isHardware) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
        File(context.cacheDir, "roasts").apply { mkdirs() }
            .resolve("roast.png")
            .also { file -> file.outputStream().use { software.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}

private val previewResult = RoastResult(
    roast = "Thread.sleep on the main thread. Bold move. The ANR dialog will be proud of you.",
    fix = """
        suspend fun loadUsers() {
            val users = api.getUsers()
            textView.text = users.toString()
        }
    """.trimIndent(),
    score = 2,
)

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun RoastScreenCardPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        RoastScreen(
            state = RoastUiState(code = sampleCode, reply = "…", card = previewResult),
            onStyleChange = {},
            onRoast = {},
            onCancel = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RoastScreenStreamingPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        RoastScreen(
            state = RoastUiState(
                style = Style.PERSONA,
                isStreaming = true,
                code = sampleCode,
                reply = "Roast: Thread.sleep on the main thread. Bold",
            ),
            onStyleChange = {},
            onRoast = {},
            onCancel = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun RoastScreenPlainReplyPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        RoastScreen(
            state = RoastUiState(
                style = Style.PLAIN,
                code = sampleCode,
                reply = "This function blocks the main thread for five seconds. Consider using coroutines.",
            ),
            onStyleChange = {},
            onRoast = {},
            onCancel = {},
        )
    }
}

@Preview
@Composable
private fun RoastCardAmberPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        RoastCard(
            code = "GlobalScope.launch { loadUsers() }",
            result = RoastResult("Not bad. Annoyingly not bad.", "viewModelScope.launch { loadUsers() }", 6),
        )
    }
}

@Preview
@Composable
private fun RoastCardGreenPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        RoastCard(
            code = "val name = user?.profile?.name ?: \"Guest\"",
            result = RoastResult("I came here to roast and found nothing. I'm upset.", "// Nothing to fix. Sadly.", 9),
        )
    }
}
