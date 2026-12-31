package com.carangels.app.ui.settings

import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.data.Lesson
import com.carangels.app.data.LessonKind
import com.carangels.app.data.UNLIMITED
import com.carangels.app.learn.ModelTrainer
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.openLink
import com.carangels.app.ui.theme.Accent
import kotlinx.coroutines.delay

/** The extra training of the model in use: the button, the two minutes, and what came of it. */
@Composable
fun TrainingCard(viewModel: SettingsViewModel, onOpenStore: () -> Unit) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    val training by viewModel.training.collectAsStateWithLifecycle()
    val total by viewModel.trainingTotal.collectAsStateWithLifecycle()
    val used by viewModel.store.trainingsUsed.collectAsStateWithLifecycle()
    val limit = viewModel.store.trainings.active.collectAsStateWithLifecycle().value.limit
    val lessons by viewModel.lessons.collectAsStateWithLifecycle()
    var showing by rememberSaveable { mutableStateOf(false) }
    val model = (engine as? EngineState.Ready)?.model ?: viewModel.modelToTrain()?.name ?: return
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(16.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(R.drawable.ic_school, Accent.LAVENDER, size = 48.dp)
            Text(stringResource(R.string.train_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        when (val state = training) {
            is ModelTrainer.State.Running -> Running(state, viewModel)
            else -> {
                if (state is ModelTrainer.State.Done) Result(state)
                if (state == ModelTrainer.State.Idle) Text(stringResource(R.string.train_body, modelName(model)))
                total?.takeIf { it.times > 0 && state == ModelTrainer.State.Idle }?.let {
                    Text(stringResource(R.string.train_counts, it.topics, it.pages, it.rules), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                if (used < limit) {
                    Button(viewModel::train, Modifier.fillMaxWidth(), enabled = engine !is EngineState.Loading) { Text(stringResource(R.string.train_start)) }
                } else {
                    Text(stringResource(R.string.train_none_left))
                    Button(onOpenStore, Modifier.fillMaxWidth()) { Text(stringResource(R.string.documents_limit_action)) }
                }
                if (limit != UNLIMITED) Text(stringResource(R.string.train_used, used.coerceAtMost(limit), limit), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
        }
        if (training !is ModelTrainer.State.Running) {
            TextButton({ showing = true }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.learned_open)) }
            Text(stringResource(R.string.train_how), style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
    if (showing) LearnedSheet(viewModel, lessons, onDismiss = { showing = false })
}

private fun modelName(file: String) = ModelCatalog.byFile(file)?.name ?: file

@Composable
private fun Running(state: ModelTrainer.State.Running, viewModel: SettingsViewModel) {
    // Two minutes without a touch would switch the screen off, and Android may then stop the work.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val passed by produceState(0L, state.since) {
        while (true) {
            value = SystemClock.elapsedRealtime() - state.since
            delay(200)
        }
    }
    val left = (ModelTrainer.LIMIT_MS - passed).coerceIn(0, ModelTrainer.LIMIT_MS)
    LinearProgressIndicator({ (passed.toFloat() / ModelTrainer.LIMIT_MS).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(10.dp).clip(MaterialTheme.shapes.small), drawStopIndicator = {})
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.train_left, DateUtils.formatElapsedTime((left + 999) / 1000)), style = MaterialTheme.typography.titleMedium)
            Text(
                state.topic?.let { stringResource(R.string.train_now, viewModel.topicName(it)) } ?: stringResource(R.string.train_getting_ready),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        TextButton(viewModel::stopTraining) { Text(stringResource(R.string.assistant_stop)) }
    }
    Counts(state.counts)
}

@Composable
private fun Counts(counts: ModelTrainer.Counts) =
    Text(stringResource(R.string.train_counts, counts.topics, counts.pages, counts.rules), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Result(state: ModelTrainer.State.Done) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(4.dp)) {
        if (state.counts.isNothing) {
            Text(stringResource(R.string.train_nothing))
        } else {
            Text(stringResource(R.string.train_done), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Counts(state.counts)
        }
        if (state.webFailed) Text(stringResource(R.string.train_web_failed), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Everything the assistant remembers, so the owner can read it and remove what is wrong. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LearnedSheet(viewModel: SettingsViewModel, lessons: List<Lesson>, onDismiss: () -> Unit) {
    val cars by viewModel.carNames.collectAsStateWithLifecycle()
    val asked by viewModel.askedCount.collectAsStateWithLifecycle()
    var forgetting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val (told, rules) = lessons.partition { it.kind == LessonKind.OWNER }
    ModalBottomSheet(onDismiss) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Column(Modifier.padding(end = 8.dp, bottom = 8.dp), Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.learned_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(if (lessons.isEmpty() && asked == 0) R.string.learned_empty else R.string.learned_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            told.groupBy { it.carId }.forEach { (car, said) ->
                item(key = "car-$car") { Group(stringResource(R.string.learned_from_you, cars[car].orEmpty())) }
                items(said, key = { it.id }) { LessonRow(it, "", onOpen = null, onDelete = { viewModel.forget(it) }) }
            }
            if (rules.isNotEmpty()) item(key = "web") { Group(stringResource(R.string.learned_from_web)) }
            items(rules, key = { it.id }) { rule -> LessonRow(rule, viewModel.topicName(rule.topic), onOpen = rule.url?.let { url -> { context.openLink(url) } }, onDelete = { viewModel.forget(rule) }) }
            if (lessons.isNotEmpty() || asked > 0) item {
                TextButton({ forgetting = true }) { Text(stringResource(R.string.learned_forget_all), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (forgetting) ConfirmDelete(
        stringResource(R.string.learned_forget_title), stringResource(R.string.learned_forget_body),
        onConfirm = { viewModel.forgetEverything(); onDismiss() }, onDismiss = { forgetting = false },
    )
}

@Composable
private fun Group(title: String) = Text(title, Modifier.padding(top = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** @param onOpen opens the web page a rule comes from */
@Composable
private fun LessonRow(lesson: Lesson, topic: String, onOpen: (() -> Unit)?, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).then(if (onOpen == null) Modifier else Modifier.clickable(onClick = onOpen)).padding(vertical = 6.dp), Arrangement.spacedBy(2.dp)) {
            if (topic.isNotEmpty()) Text(topic, style = MaterialTheme.typography.titleSmall)
            Text(lesson.text, style = MaterialTheme.typography.bodyMedium)
            if (lesson.title.isNotEmpty()) Text(lesson.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        IconButton(onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.learned_delete)) }
    }
}
