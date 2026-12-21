package com.isem.thirtyonedaysofandroidai.presentation.yaad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.isem.thirtyonedaysofandroidai.R
import com.isem.thirtyonedaysofandroidai.presentation.components.AppCard
import com.isem.thirtyonedaysofandroidai.presentation.components.BackIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.PlainIconButton
import com.isem.thirtyonedaysofandroidai.presentation.components.SecondaryButton
import com.isem.thirtyonedaysofandroidai.presentation.theme.ThirtyOneDaysOfAndroidAITheme

/** Day 20, Memory. */
@Composable
fun MemoryScreen(
    state: MemoryUiState,
    onBack: () -> Unit,
    onForget: (String) -> Unit,
    onForgetAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackIconButton(onClick = onBack, contentDescription = stringResource(R.string.yaad_back))
                Text(
                    stringResource(R.string.memory_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        item {
            Text(
                stringResource(R.string.memory_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val facts = state.facts ?: return@LazyColumn
        if (facts.isEmpty()) {
            item { Text(stringResource(R.string.memory_empty), style = MaterialTheme.typography.bodyLarge) }
        } else {
            items(facts, key = { it }) { fact ->
                AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fact, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        PlainIconButton(
                            onClick = { onForget(fact) },
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = stringResource(R.string.memory_forget, fact),
                        )
                    }
                }
            }
            item {
                SecondaryButton(onClick = onForgetAll, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(stringResource(R.string.memory_forget_all))
                }
            }
        }
    }
}

@Composable
private fun MemoryPreview(state: MemoryUiState) {
    ThirtyOneDaysOfAndroidAITheme { Surface { MemoryScreen(state, {}, {}, {}) } }
}

@Preview(name = "Memory", showBackground = true, heightDp = 700)
@Composable
private fun MemoryFactsPreview() = MemoryPreview(
    MemoryUiState(listOf("Prefers reminders at 8 am", "Pays the rent on the 1st of each month", "Works from home on Fridays")),
)

@Preview(name = "Memory, empty", showBackground = true, heightDp = 500)
@Composable
private fun MemoryEmptyPreview() = MemoryPreview(MemoryUiState(emptyList()))
