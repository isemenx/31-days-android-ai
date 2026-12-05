package com.isem.thirtyonedaysofandroidai.presentation.interview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.components.AppChip
import com.isem.thirtyonedaysofandroidai.presentation.components.PrimaryButton

@Composable
fun SetupScreen(
    topic: Topic,
    level: Level,
    onTopicChange: (Topic) -> Unit,
    onLevelChange: (Level) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.setup_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChipGroup(
                title = stringResource(R.string.setup_topic),
                options = Topic.entries,
                selected = topic,
                label = { stringResource(it.labelRes) },
                onSelect = onTopicChange,
            )
            ChipGroup(
                title = stringResource(R.string.setup_level),
                options = Level.entries,
                selected = level,
                label = { stringResource(it.labelRes) },
                onSelect = onLevelChange,
            )
        }
        Spacer(Modifier.padding(top = 12.dp))
        PrimaryButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.start_interview))
        }
    }
}

@Composable
private fun <T> ChipGroup(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 20.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                AppChip(selected = option == selected, onClick = { onSelect(option) }, label = label(option))
            }
        }
    }
}

@LightDarkPreviews
@Composable
private fun SetupScreenPreview() {
    InterviewPreviewFrame {
        SetupScreen(
            topic = Topic.COMPOSE,
            level = Level.MID,
            onTopicChange = {},
            onLevelChange = {},
            onStart = {},
        )
    }
}
