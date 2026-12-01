package com.isem.thirtyonedaysofandroidai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isem.thirtyonedaysofandroidai.ui.theme.ThirtyOneDaysOfAndroidAITheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThirtyOneDaysOfAndroidAITheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    GeminiRoot(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun GeminiRoot(
    modifier: Modifier = Modifier,
    viewModel: GeminiViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    GeminiScreen(state = state, onSend = viewModel::send, modifier = modifier)
}

@Composable
fun GeminiScreen(
    state: GeminiUiState,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultPrompt = stringResource(R.string.prompt_default)
    var prompt by rememberSaveable { mutableStateOf(defaultPrompt) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text(stringResource(R.string.prompt_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = { onSend(prompt) },
                enabled = prompt.isNotBlank() && !state.isLoading,
            ) {
                Text(stringResource(R.string.send))
            }
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        state.error?.let { error ->
            Text(
                text = stringResource(R.string.error_prefix, error),
                color = MaterialTheme.colorScheme.error,
            )
        }

        state.reply?.let { reply ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.promptTokens?.let { tokens ->
                    Text(
                        text = stringResource(R.string.reply_tokens, tokens),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(text = reply, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiScreenReplyPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        GeminiScreen(
            state = GeminiUiState(
                reply = "A token is a small chunk of text, often a word or part of a word, that a language model reads and writes.",
                promptTokens = 10,
            ),
            onSend = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun GeminiScreenLoadingPreview() {
    ThirtyOneDaysOfAndroidAITheme {
        GeminiScreen(state = GeminiUiState(isLoading = true), onSend = {})
    }
}
