package com.isem.thirtyonedaysofandroidai.presentation.yaad

import android.content.res.Configuration
import android.graphics.ImageDecoder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.domain.AiError
import com.isem.thirtyonedaysofandroidai.domain.Note
import com.isem.thirtyonedaysofandroidai.domain.NoteKind
import com.isem.thirtyonedaysofandroidai.domain.PhotoResult
import com.isem.thirtyonedaysofandroidai.domain.SizeResult
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.AppLabel
import com.isem.thirtyonedaysofandroidai.presentation.components.AppTextField
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.ErrorCard
import com.isem.thirtyonedaysofandroidai.presentation.components.PlainIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.RetryingText
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TextLinkButton
import com.isem.thirtyonedaysofandroidai.presentation.components.TonalButton
import com.isem.thirtyonedaysofandroidai.presentation.components.text
import com.isem.thirtyonedaysofandroidai.presentation.theme.Amber
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberDarkContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.AmberLight
import com.isem.thirtyonedaysofandroidai.presentation.theme.OnAmberContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.OnAmberDarkContainer
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** Day 15, Screen 1: the notes, newest first, and Snap with "Take a photo" or "Choose a photo". */
@Composable
fun NotesScreen(
    state: YaadUiState,
    onTakePhoto: () -> Unit,
    onChoosePhoto: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenNote: (Long) -> Unit = {},
    onOpenLab: () -> Unit = {},
    onTypeNote: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenAsk: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
    onOpenGoals: () -> Unit = {},
    onOpenTalk: () -> Unit = {},
) {
    val reading = state.step == YaadStep.Reading
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                stringResource(R.string.yaad_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { SnapButton(enabled = !reading, onTakePhoto = onTakePhoto, onChoosePhoto = onChoosePhoto, onTypeNote = onTypeNote) }
        item {
            TonalButton(onClick = onOpenAssistant, icon = painterResource(R.drawable.ic_smart_toy), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.assistant_open))
            }
        }
        item {
            TonalButton(onClick = onOpenGoals, icon = painterResource(R.drawable.ic_flag), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.goals_open))
            }
        }
        item {
            TonalButton(onClick = onOpenTalk, icon = painterResource(R.drawable.ic_mic), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.talk_open))
            }
        }
        item {
            TonalButton(onClick = onOpenAsk, icon = painterResource(R.drawable.ic_question_answer), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ask_open))
            }
        }
        item {
            TonalButton(onClick = onOpenSearch, icon = painterResource(R.drawable.ic_search), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.search_open))
            }
        }
        item {
            TonalButton(onClick = onOpenLab, icon = painterResource(R.drawable.ic_compare), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.meaning_open))
            }
        }
        when (val step = state.step) {
            YaadStep.Reading -> item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                    Column {
                        Text(stringResource(R.string.yaad_reading), style = MaterialTheme.typography.bodyLarge)
                        RetryingText(state.retrying)
                    }
                }
            }
            is YaadStep.Error -> item { ErrorCard(text = step.error.text(), onRetry = onRetry) }
            else -> Unit
        }
        if (state.notes.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.yaad_empty),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        } else {
            items(state.notes, key = { it.id }) { note -> NoteRow(note, onClick = { onOpenNote(note.id) }) }
        }
    }
}

@Composable
private fun SnapButton(enabled: Boolean, onTakePhoto: () -> Unit, onChoosePhoto: () -> Unit, onTypeNote: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        PrimaryButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null)
            Text(stringResource(R.string.yaad_snap), modifier = Modifier.padding(start = 8.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.yaad_take_photo)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null) },
                onClick = { open = false; onTakePhoto() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.yaad_choose_photo)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_photo_library), contentDescription = null) },
                onClick = { open = false; onChoosePhoto() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.yaad_type_note)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_edit), contentDescription = null) },
                onClick = { open = false; onTypeNote() },
            )
        }
    }
}

@Composable
private fun NoteRow(note: Note, onClick: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoThumb(path = note.photoPath, kind = note.kind, size = 56)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    note.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                note.date?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            KindLabel(note.kind)
        }
    }
}

@Composable
internal fun KindLabel(kind: NoteKind) {
    AppLabel(text = kind.label())
}

@Composable
internal fun NoteKind.label(): String = stringResource(
    when (this) {
        NoteKind.BILL -> R.string.yaad_kind_bill
        NoteKind.INVITE -> R.string.yaad_kind_invite
        NoteKind.WHITEBOARD -> R.string.yaad_kind_whiteboard
        NoteKind.HANDWRITTEN -> R.string.yaad_kind_handwritten
        NoteKind.OTHER -> R.string.yaad_kind_other
    }
)

/**
 * Day 15, Screen 2: always shown before saving. The photo (tap to zoom), the editable fields, a yellow
 * "Please check:" card for what the model wasn't sure of, Save and Discard. An unreadable photo gets Retake.
 */
@Composable
fun ReviewScreen(
    step: YaadStep,
    sizes: SizeTest,
    onEdit: ((ReviewDraft) -> ReviewDraft) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onRetake: () -> Unit,
    onZoom: (String) -> Unit,
    onCompareSizes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackIconButton(onClick = onDiscard, contentDescription = stringResource(R.string.yaad_back))
            Text(
                stringResource(R.string.yaad_review_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        when (step) {
            is YaadStep.Review -> ReviewFields(step, sizes, onEdit, onSave, onDiscard, onZoom, onCompareSizes)
            YaadStep.Unreadable -> {
                AppCard(modifier = Modifier.fillMaxWidth(), borderColor = MaterialTheme.colorScheme.error) {
                    Text(stringResource(R.string.yaad_unreadable), style = MaterialTheme.typography.bodyLarge)
                }
                PrimaryButton(onClick = onRetake, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null)
                    Text(stringResource(R.string.yaad_retake), modifier = Modifier.padding(start = 8.dp))
                }
                SecondaryButton(onClick = onDiscard, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.yaad_discard))
                }
            }
            else -> Unit
        }
        // A typed note never goes to Gemini.
        if ((step as? YaadStep.Review)?.draft?.typed != true) {
            Text(
                stringResource(R.string.yaad_sent_to_gemini),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReviewFields(
    review: YaadStep.Review,
    sizes: SizeTest,
    onEdit: ((ReviewDraft) -> ReviewDraft) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onZoom: (String) -> Unit,
    onCompareSizes: () -> Unit,
) {
    val draft = review.draft
    draft.photoPath?.let { path ->
        val photo = rememberPhoto(path, maxSide = 1024)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 260.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClickLabel = stringResource(R.string.yaad_photo_cd)) { onZoom(path) },
            contentAlignment = Alignment.Center,
        ) {
            photo?.let {
                Image(it, contentDescription = stringResource(R.string.yaad_photo_cd), contentScale = ContentScale.Fit)
            }
        }
    }
    if (review.unsure.isNotEmpty()) PleaseCheckCard(review.unsure)

    Text(stringResource(R.string.yaad_kind), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NoteKind.entries.forEach { kind ->
            AppChip(selected = draft.kind == kind, onClick = { onEdit { it.copy(kind = kind) } }, label = kind.label())
        }
    }
    AppTextField(
        value = draft.title,
        onValueChange = { v -> onEdit { it.copy(title = v) } },
        label = stringResource(R.string.yaad_field_title),
        modifier = Modifier.fillMaxWidth(),
    )
    DateField(date = draft.date, onDate = { d -> onEdit { it.copy(date = d) } })
    AppTextField(
        value = draft.amount,
        onValueChange = { v -> onEdit { it.copy(amount = v) } },
        label = stringResource(R.string.yaad_field_amount),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        isError = !draft.amountValid,
        supportingText = if (draft.amountValid) null else stringResource(R.string.yaad_amount_invalid),
        modifier = Modifier.fillMaxWidth(),
    )
    AppTextField(
        value = draft.todos,
        onValueChange = { v -> onEdit { it.copy(todos = v) } },
        label = stringResource(R.string.yaad_field_todos),
        minLines = 2,
        modifier = Modifier.fillMaxWidth(),
    )
    AppTextField(
        value = draft.text,
        onValueChange = { v -> onEdit { it.copy(text = v) } },
        label = stringResource(R.string.yaad_field_text),
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
    PrimaryButton(onClick = onSave, enabled = draft.canSave, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.yaad_save))
    }
    SecondaryButton(onClick = onDiscard, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.yaad_discard))
    }
    if (draft.sourceUri != null) SizeTestBlock(sizes, onCompareSizes)
}

@Composable
private fun PleaseCheckCard(unsure: List<String>) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val container = if (dark) AmberDarkContainer else AmberContainer
    val onContainer = if (dark) OnAmberDarkContainer else OnAmberContainer
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (dark) AmberLight else Amber,
        containerColor = container,
    ) {
        Text(
            stringResource(R.string.yaad_please_check),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = onContainer,
        )
        Text(unsure.joinToString(" · "), style = MaterialTheme.typography.bodyLarge, color = onContainer)
    }
}

@Composable
private fun DateField(date: String?, onDate: (String?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.yaad_field_date), style = MaterialTheme.typography.labelLarge)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TonalButton(onClick = { picking = true }, icon = painterResource(R.drawable.ic_event)) {
            Text(date ?: stringResource(R.string.yaad_no_date))
        }
        if (date != null) {
            PlainIconButton(
                onClick = { onDate(null) },
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.yaad_clear_date),
            )
        }
    }
    if (picking) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = date?.let(::utcMillis))
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextLinkButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDate(localDate(it).toString()) }
                    picking = false
                }) { Text(stringResource(R.string.yaad_ok)) }
            },
            dismissButton = {
                TextLinkButton(onClick = { picking = false }) { Text(stringResource(R.string.yaad_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** The date picker works in UTC milliseconds; the note keeps "YYYY-MM-DD". */
private fun utcMillis(date: String): Long? =
    runCatching { LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()

private fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** Course step 6 on the photo under review: size, image tokens, time and what each size read. */
@Composable
private fun SizeTestBlock(sizes: SizeTest, onCompare: () -> Unit) {
    TextLinkButton(onClick = onCompare, enabled = !sizes.running) { Text(stringResource(R.string.yaad_compare)) }
    if (sizes.running) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.yaad_compare_running), style = MaterialTheme.typography.bodyMedium)
        }
    }
    sizes.error?.let { Text(it.text(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    sizes.rows.forEach { row -> SizeRow(row) }
}

@Composable
private fun SizeRow(row: SizeResult) {
    val unknown = stringResource(R.string.yaad_unknown)
    val none = stringResource(R.string.yaad_none)
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
        Text(
            stringResource(
                R.string.yaad_compare_row,
                row.maxSide,
                String.format(Locale.US, "%,d", row.kb),
                row.imageTokens?.let { String.format(Locale.US, "%,d", it) } ?: unknown,
                String.format(Locale.US, "%,d", row.ms),
            ),
            style = MaterialTheme.typography.titleSmall,
        )
        val read = row.result as? PhotoResult.Read
        Text(
            if (read == null) stringResource(R.string.yaad_compare_unreadable)
            else stringResource(
                R.string.yaad_compare_read,
                read.note.title,
                read.note.date ?: none,
                read.note.amount?.let(::formatAmount) ?: none,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The zoomed photo in a dialog: pinch to zoom and pan, tap Close or Back to leave. */
@Composable
fun PhotoZoom(path: String, onClose: () -> Unit) {
    val photo = rememberPhoto(path, maxSide = 2048)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).transformable(transform),
        contentAlignment = Alignment.Center,
    ) {
        photo?.let {
            Image(
                it,
                contentDescription = stringResource(R.string.yaad_photo_zoom_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            )
        }
        PlainIconButton(
            onClick = onClose,
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.yaad_close),
            tint = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
        )
    }
}

/**
 * A note's square picture: its photo, or the icon of its kind when it has none (a typed note) or the
 * file is gone. While a photo loads the square stays empty, so it doesn't flash the icon first.
 */
@Composable
internal fun PhotoThumb(path: String?, kind: NoteKind, size: Int) {
    val photo = path?.let { rememberPhotoLoad(it, maxSide = size * 3) } ?: PhotoLoad.Missing
    // A tinted tile for the icon: surfaceVariant is the card's own colour in the dark theme.
    val tile = if (photo == PhotoLoad.Missing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(tile),
        contentAlignment = Alignment.Center,
    ) {
        when (photo) {
            PhotoLoad.Loading -> Unit
            is PhotoLoad.Loaded ->
                Image(photo.bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            PhotoLoad.Missing -> Icon(
                painterResource(kindIcon(kind)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size((size * 0.5f).dp),
            )
        }
    }
}

private fun kindIcon(kind: NoteKind): Int = when (kind) {
    NoteKind.BILL -> R.drawable.ic_receipt
    NoteKind.INVITE -> R.drawable.ic_event
    NoteKind.WHITEBOARD -> R.drawable.ic_whiteboard
    NoteKind.HANDWRITTEN -> R.drawable.ic_edit
    NoteKind.OTHER -> R.drawable.ic_note
}

private sealed interface PhotoLoad {
    data object Loading : PhotoLoad
    data class Loaded(val bitmap: ImageBitmap) : PhotoLoad
    data object Missing : PhotoLoad
}

@Composable
private fun rememberPhotoLoad(path: String, maxSide: Int): PhotoLoad {
    val photo by produceState<PhotoLoad>(PhotoLoad.Loading, path, maxSide) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                if (!file.exists()) return@runCatching PhotoLoad.Missing
                PhotoLoad.Loaded(
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                        val scale = maxSide.toFloat() / maxOf(info.size.width, info.size.height)
                        if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                    }.asImageBitmap(),
                )
            }.getOrDefault(PhotoLoad.Missing)
        }
    }
    return photo
}

/** The app's copy of a photo, read off the main thread at about [maxSide] px. Null while loading or if missing. */
@Composable
internal fun rememberPhoto(path: String, maxSide: Int): ImageBitmap? =
    (rememberPhotoLoad(path, maxSide) as? PhotoLoad.Loaded)?.bitmap

// --- Previews ---

private val sampleNotes = listOf(
    Note(id = 3, kind = NoteKind.BILL, title = "Electricity bill, December", text = "…", date = "2026-12-28", amount = 84.2, todos = "Pay the bill", photoPath = null),
    Note(id = 2, kind = NoteKind.INVITE, title = "Anna's birthday party", text = "…", date = "2026-12-19", amount = null, todos = "Reply by Thursday", photoPath = null),
    Note(id = 1, kind = NoteKind.WHITEBOARD, title = "Sprint planning notes", text = "…", date = null, amount = null, todos = "", photoPath = null),
)

private val sampleDraft = ReviewDraft(
    kind = NoteKind.BILL, title = "Electricity bill, December", date = "2026-12-28", amount = "84.20",
    todos = "Pay the bill", text = "Energy Co.\nAmount due 84.20 EUR\nDue 28.12.2026", photoPath = null, sourceUri = "content://x",
)

@Preview(name = "Notes", showBackground = true)
@Preview(name = "Notes, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotesPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { NotesScreen(YaadUiState(notes = sampleNotes), {}, {}, {}) }
    }
}

@Preview(name = "Notes, empty", showBackground = true)
@Composable
private fun NotesEmptyPreview() {
    ThirtyOneDaysOfAndroidAITheme { Surface { NotesScreen(YaadUiState(), {}, {}, {}) } }
}

@Preview(name = "Notes, reading", showBackground = true)
@Composable
private fun NotesReadingPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { NotesScreen(YaadUiState(notes = sampleNotes, step = YaadStep.Reading, retrying = AiError.SERVER_BUSY), {}, {}, {}) }
    }
}

@Preview(name = "Notes, offline", showBackground = true)
@Composable
private fun NotesErrorPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface { NotesScreen(YaadUiState(notes = sampleNotes, step = YaadStep.Error(AiError.OFFLINE)), {}, {}, {}) }
    }
}

@Preview(name = "Review", showBackground = true, heightDp = 1200)
@Preview(name = "Review, dark", showBackground = true, heightDp = 1200, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReviewPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            ReviewScreen(
                step = YaadStep.Review(sampleDraft, unsure = listOf("84.20", "Energy Co.")),
                sizes = SizeTest(),
                onEdit = {}, onSave = {}, onDiscard = {}, onRetake = {}, onZoom = {}, onCompareSizes = {},
            )
        }
    }
}

@Preview(name = "Review, bad amount and sizes", showBackground = true, heightDp = 1400, fontScale = 1.5f)
@Composable
private fun ReviewBadAmountPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            ReviewScreen(
                step = YaadStep.Review(sampleDraft.copy(amount = "12,5x", date = null), unsure = emptyList()),
                sizes = SizeTest(
                    rows = listOf(
                        SizeResult(384, 31, 258, 1_204, PhotoResult.Unreadable),
                        SizeResult(1024, 164, 258, 1_532, PhotoResult.Read(sampleDraft.toNote(), emptyList())),
                    ),
                ),
                onEdit = {}, onSave = {}, onDiscard = {}, onRetake = {}, onZoom = {}, onCompareSizes = {},
            )
        }
    }
}

@Preview(name = "Unreadable", showBackground = true)
@Preview(name = "Unreadable, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun UnreadablePreview() {
    ThirtyOneDaysOfAndroidAITheme {
        Surface {
            ReviewScreen(
                step = YaadStep.Unreadable, sizes = SizeTest(),
                onEdit = {}, onSave = {}, onDiscard = {}, onRetake = {}, onZoom = {}, onCompareSizes = {},
            )
        }
    }
}
