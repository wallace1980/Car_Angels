package com.carangels.app.ui.car

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.carangels.app.ui.IconBadge
import com.carangels.app.ui.theme.Accent
import com.carangels.app.web.BrowserSearch
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.carangels.app.ui.UpdateReminder
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.carangels.app.R
import com.carangels.app.ai.EngineState
import com.carangels.app.ai.ModelCatalog
import com.carangels.app.data.ChatRole
import com.carangels.app.data.Conversation
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.MessageLink
import com.carangels.app.data.MessagePicture
import coil3.compose.AsyncImage
import androidx.compose.ui.platform.LocalResources
import com.carangels.app.ui.ViewedFile
import com.carangels.app.notes.caption
import com.carangels.app.data.PagePictures
import com.carangels.app.data.ShownPage
import com.carangels.app.explain
import com.carangels.app.guide.JobCard
import com.carangels.app.ui.ConfirmDelete
import com.carangels.app.ui.EmptyState
import com.carangels.app.ui.LoadingProgress
import com.carangels.app.ui.PageViewer
import com.carangels.app.ui.openLink
import com.carangels.app.ui.rememberPage

@Composable
fun AssistantTab(viewModel: CarViewModel, carName: String, onOpenModels: () -> Unit, onOpenStore: () -> Unit, onOpenNotes: () -> Unit) {
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    when (val state = engine) {
        is EngineState.Ready -> Conversation(viewModel, carName, onOpenModels, onOpenStore, onOpenNotes)

        is EngineState.Loading -> Column(
            Modifier.fillMaxSize().padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(ModelCatalog.byFile(state.model)?.name ?: state.model, style = MaterialTheme.typography.titleLarge)
            LoadingProgress(state, Modifier.widthIn(max = 420.dp))
        }

        EngineState.Idle, is EngineState.Failed -> EmptyState(
            title = stringResource(R.string.assistant_no_model_title),
            body = if (state is EngineState.Failed) stringResource(R.string.engine_failed, explain(state.reason))
            else stringResource(R.string.assistant_no_model_body),
            action = stringResource(R.string.assistant_open_engine),
            onAction = onOpenModels,
        )
    }
}

@Composable
private fun Conversation(viewModel: CarViewModel, carName: String, onOpenModels: () -> Unit, onOpenStore: () -> Unit, onOpenNotes: () -> Unit) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val draft = viewModel.draft
    val pages by viewModel.shownPages.collectAsStateWithLifecycle()
    val pagesByMessage = remember(pages) { pages.groupBy { it.messageId } }
    val links by viewModel.links.collectAsStateWithLifecycle()
    val linksByMessage = remember(links) { links.groupBy { it.messageId } }
    val webPictures by viewModel.webPictures.collectAsStateWithLifecycle()
    val picturesByMessage = remember(webPictures) { webPictures.groupBy { it.messageId } }
    val conversation by viewModel.conversation.collectAsStateWithLifecycle()
    val count by viewModel.conversationCount.collectAsStateWithLifecycle()
    val limit = viewModel.conversationLimit.collectAsStateWithLifecycle().value.limit
    val full = conversation == null && count >= limit
    val useWeb = conversation?.useWeb ?: viewModel.newUsesWeb
    var choosing by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<ShownPage?>(null) }
    var enlarged by remember { mutableStateOf<MessagePicture?>(null) }
    var question by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val resources = LocalResources.current
    val headings = remember(resources) { JobCard.Headings.of(resources) }
    val list = rememberLazyListState()
    // The list keeps its place when something is added, which would hide the new question, answer or pictures.
    LaunchedEffect(conversation?.id, messages.size, draft != null, pages.size, links.size) { list.scrollToItem(0) }

    val hearing by viewModel.hearing.collectAsStateWithLifecycle()
    val readAloud by viewModel.readAloud.collectAsStateWithLifecycle()
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val speakerProblem by viewModel.speakerProblem.collectAsStateWithLifecycle()
    val reminder by viewModel.modelReminder.collectAsStateWithLifecycle()
    var microphoneBlocked by rememberSaveable { mutableStateOf(false) }
    val askHeard = { heard: String -> viewModel.ask("${question.trim()} $heard".trim()); question = "" }
    val microphone = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
        microphoneBlocked = !allowed
        if (allowed) viewModel.listen(askHeard)
    }
    // The microphone is never on behind another screen.
    DisposableEffect(Unit) { onDispose(viewModel::cancelListening) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.cancelListening() }
    // With dirty hands, nobody wants to wake the screen while waiting for a spoken answer.
    val view = LocalView.current
    val handsFree = hearing != null || reading != null || (readAloud && draft != null)
    DisposableEffect(handsFree) {
        view.keepScreenOn = handsFree
        onDispose { view.keepScreenOn = false }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable { choosing = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    conversation?.title ?: stringResource(R.string.conversation_new),
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.conversation_choose))
            }
            IconToggleButton(readAloud, viewModel::setReadAloud) {
                Icon(painterResource(if (readAloud) R.drawable.ic_volume_up else R.drawable.ic_volume_off), stringResource(R.string.speak_toggle))
            }
            IconButton(viewModel::startNewConversation, enabled = conversation != null) {
                Icon(Icons.Default.Add, stringResource(R.string.conversation_new))
            }
        }
        HorizontalDivider()
        reminder?.let { UpdateReminder(it, onOpenModels, viewModel::remindLater, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
        // Newest first with a reversed layout keeps the latest text in view while it is being written.
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            reverseLayout = true,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
        ) {
            // In the list, so the input field keeps its height when the keyboard is open.
            if (full) {
                item {
                    Column {
                        Text(stringResource(R.string.conversation_limit, count, limit), color = MaterialTheme.colorScheme.error)
                        TextButton(onOpenStore) { Text(stringResource(R.string.documents_limit_action)) }
                    }
                }
            }
            viewModel.chatError?.let {
                item { Text(stringResource(R.string.assistant_failed, explain(it)), color = MaterialTheme.colorScheme.error) }
            }
            if (viewModel.webFailed) {
                item {
                    Column {
                        Text(stringResource(R.string.web_failed), color = MaterialTheme.colorScheme.error)
                        messages.lastOrNull { it.role == ChatRole.OWNER }?.let { BrowserButtons(viewModel, it.text) }
                    }
                }
            }
            if (draft != null) {
                item {
                    val waiting = if (viewModel.searchingWeb) R.string.web_searching else R.string.assistant_thinking
                    val part = viewModel.guideStep?.let { (done, all) -> stringResource(R.string.guide_writing, (done + 1).coerceAtMost(all), all) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val card = if (part == null) null else remember(draft, headings) { JobCard.read(draft, headings) }
                        if (card != null) JobCardView(card, viewModel, emptyList(), onOpen = {}) else if (draft.isNotBlank()) Bubble(draft, fromOwner = false)
                        if (draft.isBlank() || part != null) Waiting(part ?: stringResource(waiting))
                    }
                }
            }
            items(messages.asReversed(), key = { it.id }) { message ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val card = if (message.role == ChatRole.OWNER) null else remember(message.id, headings) { JobCard.read(message.text, headings) }
                    if (card != null) JobCardView(card, viewModel, pagesByMessage[message.id].orEmpty(), onOpen = { page -> viewing = page }) else Bubble(message.text, message.role == ChatRole.OWNER)
                    if (message.role == ChatRole.ASSISTANT) SketchList(message.text)
                    if (message.role == ChatRole.ASSISTANT) {
                        val current = reading == message.id
                        IconButton({ if (current) viewModel.stopReading() else viewModel.read(message) }) {
                            Icon(
                                painterResource(if (current) R.drawable.ic_stop_circle else R.drawable.ic_volume_up),
                                stringResource(if (current) R.string.speak_stop else R.string.speak_answer),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    pagesByMessage[message.id]?.let { PageStrip(it, viewModel.pictures, onOpen = { page -> viewing = page }) }
                    picturesByMessage[message.id]?.let { WebPictureStrip(it, viewModel, onOpen = { picture -> enlarged = picture }) }
                    linksByMessage[message.id]?.let { links ->
                        WebLinks(links)
                        messages.lastOrNull { it.role == ChatRole.OWNER && it.id < message.id }?.let { BrowserButtons(viewModel, it.text) }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(4.dp)) {
                    if (messages.isEmpty()) {
                        IconBadge(R.drawable.ic_forum, Accent.LAVENDER, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp), size = 72.dp)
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
        val writing = viewModel.noteState == CarViewModel.NoteState.Writing
        viewModel.noteState?.let { NoteStatus(it, onStop = viewModel::stopNote, onOpenNotes) }
        VoiceStatus(viewModel, reading != null, speakerProblem, microphoneBlocked, onAllowOnline = { viewModel.allowOnline(askHeard) })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = useWeb,
                onClick = { viewModel.setUseWeb(!useWeb) },
                enabled = draft == null,
                label = { Text(stringResource(if (useWeb) R.string.web_on else R.string.web_off)) },
                leadingIcon = { Icon(if (useWeb) painterResource(R.drawable.ic_language) else painterResource(R.drawable.ic_travel_explore), contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
            if (messages.any { it.role == ChatRole.ASSISTANT }) {
                AssistChip(
                    viewModel::writeNote,
                    label = { Text(stringResource(R.string.note_make)) },
                    enabled = draft == null && !writing,
                    leadingIcon = { Icon(painterResource(R.drawable.ic_checklist), contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = hearing?.let { "${question.trim()} ${it.text}".trim() } ?: question,
                onValueChange = { question = it },
                modifier = Modifier.weight(1f),
                readOnly = hearing != null,
                placeholder = { Text(stringResource(if (hearing != null) R.string.voice_listening else R.string.assistant_input)) },
                trailingIcon = {
                    MicrophoneButton(
                        hearing,
                        enabled = draft == null && !full && !writing,
                        onStart = {
                            microphoneBlocked = false
                            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viewModel.listen(askHeard)
                            else microphone.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onFinish = viewModel::finishListening,
                    )
                },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (hearing != null) {
                FilledIconButton(viewModel::cancelListening) { Icon(Icons.Default.Close, stringResource(R.string.cancel)) }
            } else if (draft != null) {
                FilledIconButton(viewModel::stop) { Icon(Icons.Default.Close, stringResource(R.string.assistant_stop)) }
            } else {
                FilledIconButton(
                    onClick = { viewModel.ask(question.trim()); question = "" },
                    enabled = question.isNotBlank() && !full && !writing,
                ) { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.assistant_send)) }
            }
        }
    }

    if (choosing) ConversationSheet(viewModel, conversation?.id, count, limit, onDismiss = { choosing = false })
    viewing?.let { shown ->
        PageViewer(
            pictures = viewModel.pictures,
            viewed = shown.document.viewed(viewModel.file(shown.document)),
            startPage = shown.page,
            onOpenFile = { context.open(shown.document, viewModel.file(shown.document)) },
            onClose = { viewing = null },
        )
    }
    enlarged?.let { picture ->
        PageViewer(
            pictures = viewModel.pictures,
            viewed = ViewedFile(picture.caption, viewModel.file(picture), DocumentKind.IMAGE, pageCount = 1),
            startPage = 1,
            onOpenFile = { context.openLink(picture.pageUrl) },
            onClose = { enlarged = null },
        )
    }
}

/** Drawings and photos from web pages, each with the website it comes from. */
@Composable
private fun WebPictureStrip(pictures: List<MessagePicture>, viewModel: CarViewModel, onOpen: (MessagePicture) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        pictures.forEach { picture ->
            Column(Modifier.width(210.dp).clickable { onOpen(picture) }) {
                Box(Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.small).background(Color.White), Alignment.TopStart) {
                    AsyncImage(viewModel.file(picture), contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    if (picture.source > 0) SourceNumber(picture.source)
                }
                Text(picture.caption, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Uri.parse(picture.pageUrl).host.orEmpty().removePrefix("www."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SourceNumber(number: Int) {
    Text(
        "[$number]",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Opens the same search in the browser. The app cannot read these engines itself. */
@Composable
private fun BrowserButtons(viewModel: CarViewModel, question: String) {
    val context = LocalContext.current
    Column(Modifier.padding(top = 4.dp)) {
        Text(stringResource(R.string.web_more), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrowserSearch.entries.forEach { engine ->
                val label = stringResource(R.string.web_search_on, engine.label)
                AssistChip(
                    { context.openLink(viewModel.searchAddress(engine, question)) },
                    label = { Text(engine.label) },
                    modifier = Modifier.semantics { contentDescription = label },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_travel_explore), contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
        }
    }
}

/** Progress and result of the PDF note, above the input field. */
@Composable
private fun NoteStatus(state: CarViewModel.NoteState, onStop: () -> Unit, onOpenNotes: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (state) {
                    CarViewModel.NoteState.Writing -> stringResource(R.string.note_writing)
                    is CarViewModel.NoteState.Saved -> stringResource(R.string.note_saved, state.note.title)
                    is CarViewModel.NoteState.Failed -> stringResource(R.string.note_failed, explain(state.reason))
                },
                Modifier.weight(1f),
                color = if (state is CarViewModel.NoteState.Failed) MaterialTheme.colorScheme.error else Color.Unspecified,
            )
            when (state) {
                CarViewModel.NoteState.Writing -> TextButton(onStop) { Text(stringResource(R.string.assistant_stop)) }
                is CarViewModel.NoteState.Saved -> TextButton(onOpenNotes) { Text(stringResource(R.string.note_open)) }
                is CarViewModel.NoteState.Failed -> Unit
            }
        }
        if (state == CarViewModel.NoteState.Writing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 8.dp))
    }
}

/** All conversations about this car. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationSheet(viewModel: CarViewModel, current: Long?, count: Int, limit: Int, onDismiss: () -> Unit) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<Conversation?>(null) }
    ModalBottomSheet(onDismiss) {
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.conversation_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.conversation_used, count, limit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(conversations, key = { it.id }) { conversation ->
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.openConversation(conversation.id); onDismiss() }.padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        Text(
                            conversation.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (conversation.id == current) FontWeight.Bold else null,
                        )
                        Text(
                            DateUtils.getRelativeTimeSpanString(conversation.updatedAt).toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton({ deleting = conversation }) {
                        Icon(Icons.Default.Delete, stringResource(R.string.conversation_delete, conversation.title))
                    }
                }
            }
        }
    }
    deleting?.let {
        ConfirmDelete(
            title = stringResource(R.string.conversation_delete_title),
            body = stringResource(R.string.conversation_delete_body, it.title),
            onConfirm = { viewModel.deleteConversation(it.id) },
            onDismiss = { deleting = null },
        )
    }
}

/** The web pages an answer is based on, numbered as the answer cites them. */
@Composable
private fun WebLinks(links: List<MessageLink>) {
    val context = LocalContext.current
    Column(Modifier.widthIn(max = 480.dp)) {
        links.forEach { link ->
            Row(
                Modifier.fillMaxWidth().clickable { context.openLink(link.url) }.padding(vertical = 8.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Text("[${link.position}]", style = MaterialTheme.typography.labelLarge)
                Column {
                    Text(link.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        Uri.parse(link.url).host.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The pages an answer is based on, numbered as the answer cites them. */
@Composable
private fun PageStrip(pages: List<ShownPage>, pictures: PagePictures, onOpen: (ShownPage) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        pages.forEach { shown ->
            Column(Modifier.width(150.dp).clickable { onOpen(shown) }) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    Alignment.TopStart,
                ) {
                    rememberPage(pictures, shown.document, shown.page, width = 480)?.let {
                        Image(
                            it.asImageBitmap(),
                            contentDescription = null,
                            Modifier.fillMaxSize(),
                            alignment = if (shown.document.kind == DocumentKind.PDF) Alignment.TopCenter else Alignment.Center,
                            contentScale = if (shown.document.kind == DocumentKind.PDF) ContentScale.Crop else ContentScale.Fit,
                        )
                    }
                    SourceNumber(shown.position)
                }
                Text(
                    shown.caption(LocalResources.current),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Bubble(text: String, fromOwner: Boolean) {
    val accent = Accent.LAVENDER.colors
    // The corner next to the writer is sharp, as in a speech bubble.
    val round = 20.dp
    val shape = if (fromOwner) RoundedCornerShape(round, round, 4.dp, round) else RoundedCornerShape(round, round, round, 4.dp)
    Box(Modifier.fillMaxWidth(), if (fromOwner) Alignment.CenterEnd else Alignment.CenterStart) {
        val bubble = Modifier
            .widthIn(max = if (fromOwner) 340.dp else 560.dp)
            .clip(shape)
            .background(if (fromOwner) accent.container else MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(horizontal = 16.dp, vertical = 12.dp)
        if (fromOwner) SelectionContainer { Text(text, bubble, color = accent.ink) } else AnswerView(text, bubble)
    }
}

/** Shown until the first words of an answer arrive. */
@Composable
private fun Waiting(text: String) {
    val pulse = rememberInfiniteTransition(label = "waiting")
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 16.dp, vertical = 12.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        repeat(3) { dot ->
            val alpha by pulse.animateFloat(0.25f, 1f, infiniteRepeatable(tween(500, delayMillis = dot * 160), RepeatMode.Reverse), label = "dot")
            Box(Modifier.size(8.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape).background(Accent.LAVENDER.colors.strong))
        }
        Text(text, Modifier.padding(start = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
