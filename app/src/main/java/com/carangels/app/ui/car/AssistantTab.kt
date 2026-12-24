package com.carangels.app.ui.car

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.EngineState
import com.carangels.app.data.ChatRole
import com.carangels.app.ui.EmptyState

@Composable
fun AssistantTab(viewModel: CarViewModel, carName: String, onOpenEngine: () -> Unit) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    when (val state = engine) {
        is EngineState.Ready -> Conversation(viewModel, carName)

        is EngineState.Loading -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text(stringResource(R.string.engine_loading, state.accelerator.name))
        }

        EngineState.Idle, is EngineState.Failed -> EmptyState(
            title = stringResource(R.string.assistant_no_model_title),
            body = if (state is EngineState.Failed) stringResource(R.string.engine_failed, state.reason)
            else stringResource(R.string.assistant_no_model_body),
            action = stringResource(R.string.assistant_open_engine),
            onAction = onOpenEngine,
        )
    }
}

@Composable
private fun Conversation(viewModel: CarViewModel, carName: String) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val draft = viewModel.draft
    var question by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Newest first with a reversed layout keeps the latest text in view while it is being written.
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            reverseLayout = true,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            viewModel.chatError?.let {
                item { Text(stringResource(R.string.assistant_failed, it), color = MaterialTheme.colorScheme.error) }
            }
            if (draft != null) {
                item { Bubble(draft.ifBlank { stringResource(R.string.assistant_thinking) }, fromOwner = false) }
            }
            items(messages.asReversed(), key = { it.id }) { Bubble(it.text, it.role == ChatRole.OWNER) }
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(4.dp)) {
                    if (messages.isEmpty()) {
                        Text(
                            stringResource(R.string.assistant_empty, carName),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        stringResource(R.string.assistant_scope),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.assistant_input)) },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (draft != null) {
                FilledIconButton(viewModel::stop) { Icon(Icons.Default.Close, stringResource(R.string.assistant_stop)) }
            } else {
                FilledIconButton(
                    onClick = { viewModel.ask(question.trim()); question = "" },
                    enabled = question.isNotBlank(),
                ) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.assistant_send)) }
            }
        }
    }
}

@Composable
private fun Bubble(text: String, fromOwner: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), if (fromOwner) Alignment.CenterEnd else Alignment.CenterStart) {
        SelectionContainer {
            Text(
                if (fromOwner) AnnotatedString(text) else boldMarkdown(text),
                color = if (fromOwner) colors.onPrimaryContainer else colors.onSurface,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(if (fromOwner) colors.primaryContainer else colors.surfaceContainerLowest)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/** Models mark key terms as **bold**. Shows them that way instead of printing the asterisks. */
private fun boldMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}
