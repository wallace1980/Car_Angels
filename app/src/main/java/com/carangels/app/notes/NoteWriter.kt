package com.carangels.app.notes

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.graphics.drawable.toBitmap
import com.carangels.app.LanguageSetting
import com.carangels.app.R
import com.carangels.app.UserException
import com.carangels.app.ai.LlmEngine
import com.carangels.app.ai.answer
import com.carangels.app.data.Car
import com.carangels.app.data.ChatMessage
import com.carangels.app.data.ChatRole
import com.carangels.app.data.Conversation
import com.carangels.app.data.DocumentKind
import com.carangels.app.data.GarageRepository
import com.carangels.app.data.MessageLink
import com.carangels.app.data.MessagePicture
import com.carangels.app.data.Note
import com.carangels.app.data.PagePictures
import com.carangels.app.data.PageSearch
import com.carangels.app.data.ServiceDao
import com.carangels.app.data.ShownPage
import com.carangels.app.data.VideoReader
import com.carangels.app.service.InspectionRules
import com.carangels.app.ui.car.sketchWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Turns a conversation into a PDF of at most two pages and stores it with the car's generated notes. */
class NoteWriter(
    private val app: Context,
    private val garage: GarageRepository,
    private val service: ServiceDao,
    private val pictures: PagePictures,
    private val pageFigures: PageFigures,
    private val llm: LlmEngine,
    private val language: LanguageSetting,
) {
    /** @throws UserException when the conversation has no answer yet, or the model writes nothing */
    suspend fun write(carId: String, conversation: Conversation): Note {
        val car = checkNotNull(garage.car(carId))
        val messages = garage.observeMessages(conversation.id).first()
        if (messages.none { it.role == ChatRole.ASSISTANT }) throw nothingToWrite()
        val (source, complete) = NoteText.conversation(messages)
        val text = NoteText.parse(
            llm.answer(NoteText.instructions(language.current), NoteText.question(car.identity, source, knownTitles(car), language.current)),
        ).withoutCar(listOf(car.make, car.model, car.name))
        if (text.parts.isEmpty()) throw nothingToWrite()

        val shown = garage.observeShownPages(conversation.id).first()
        val pages = cited(messages, shown, ShownPage::messageId, ShownPage::position)
            .distinctBy { it.document.id to it.page }
        val links = cited(messages, garage.observeLinks(conversation.id).first(), MessageLink::messageId, MessageLink::position)
            .distinctBy { it.url }
        val title = text.title.ifEmpty { conversation.title }
        val manual = ManualValues(pages.map { garage.textOf(it) })
        val job = PageSearch.forQuestion((listOf(title) + messages.filter { it.role == ChatRole.OWNER }.map { it.text } + text.steps.map { it.text }).joinToString(" "))
        val drawings = garage.observePictures(conversation.id).first().filter { it.messageId in messages.map(ChatMessage::id) }
        val content = content(car, title, text, source, complete, pages, links, manual, manual.rows(MAX_VALUES, job::matches), drawings)
        return garage.addNote(carId, title) { NotePdf.write(content, it) }
    }

    private fun nothingToWrite() = UserException("Nothing to write", R.string.problem_note)

    /** The names the owner already knows, so a note about the yearly oil change is called the same as that service. */
    private suspend fun knownTitles(car: Car): List<String> =
        listOfNotNull(InspectionRules.forCar(car)?.name) + service.observeServices(car.id).first().map { it.item.title }.take(MAX_TITLES)

    /** Only sources whose number appears in their answer. When no answer cites any, the ones shown first. */
    private fun <T> cited(messages: List<ChatMessage>, sources: List<T>, message: (T) -> Long, position: (T) -> Int): List<T> {
        val citations = messages.associate { it.id to NoteText.CITATION.findAll(it.text).flatMap { match -> NUMBER.findAll(match.value) }.map { n -> n.value.toInt() }.toSet() }
        val ordered = sources.sortedBy(message)
        return ordered.filter { position(it) in citations[message(it)].orEmpty() }.ifEmpty { if (citations.values.all { it.isEmpty() }) ordered.take(2) else emptyList() }
    }

    private suspend fun content(
        car: Car, title: String, text: NoteText, source: String, complete: Boolean, pages: List<ShownPage>, links: List<MessageLink>,
        manual: ManualValues, manualRows: List<NoteRow>, drawings: List<MessagePicture>,
    ): NoteContent = withContext(Dispatchers.IO) {
        val words = language.resources()
        val locale = words.configuration.locales[0]
        val figures = NoteText.unsupportedFigures(text, source)
        // What the manual calls a value. A torque that is on none of its pages can still come from a web page.
        fun origin(value: String): String = manual.nameOf(value)?.let { words.getString(R.string.note_manual, it) }
            ?: words.getString(R.string.note_manual_missing).takeIf { manual.rows.isNotEmpty() && !manual.contains(value) && links.isEmpty() && NoteRow("", value).torque != null }.orEmpty()
        NoteContent(
            title = title,
            facts = listOfNotNull(
                listOf(car.name, car.identity).filter { it.isNotBlank() }.joinToString(" · "),
                DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(LocalDate.now()),
                car.odometerKm?.let { "${words.getString(R.string.edit_mileage)}: ${car.unit.format(it, locale)}" },
            ),
            photo = garage.photoFile(car)?.let { pictures.load(it, DocumentKind.IMAGE, page = 1, width = PHOTO_WIDTH) },
            goal = text.goal,
            steps = text.steps.map { step ->
                val torques = NoteText.MEASURE.findAll(step.text).map { it.value }.filter { NoteRow("", it).torque != null }
                step.copy(details = step.details + torques.map(::origin).filter { it.isNotEmpty() }.distinct())
            },
            parts = text.rows(NotePart.PARTS),
            tools = text.tools,
            manualValues = manualRows,
            values = text.values { words.getString(R.string.note_step, it) }.filter { manual.nameOf(it.value) == null }.map { it.copy(remark = origin(it.value)) },
            safety = text.safety,
            figures = (figures(words, pages) + webFigures(car.id, drawings)).take(MAX_FIGURES),
            sketches = Sketches.of(sketchText(text, manualRows)),
            sketchWords = words.sketchWords(),
            remarks = listOfNotNull(
                figures.takeIf { it.isNotEmpty() }?.let {
                    NoteContent.Remark(words.getString(R.string.note_figures), listOf(words.getString(R.string.note_figures_body, it.joinToString("; "))))
                },
                sources(words, pages, links).takeIf { it.isNotEmpty() }?.let { NoteContent.Remark(words.getString(R.string.note_sources), it) },
                words.getString(R.string.note_incomplete).takeUnless { complete }?.let { NoteContent.Remark("", listOf(it)) },
            ),
            words = NoteContent.Words(
                goal = words.getString(R.string.note_goal),
                steps = words.getString(R.string.note_steps),
                parts = words.getString(R.string.note_parts),
                tools = words.getString(R.string.note_tools),
                manualValues = words.getString(R.string.note_values_manual),
                values = words.getString(R.string.note_values),
                safety = words.getString(R.string.note_safety),
                warning = words.getString(R.string.note_warning),
                pageNumber = { page, all -> words.getString(R.string.page_of, page, all) },
                shortened = words.getString(R.string.note_shortened),
            ),
            icon = StepAction.entries.associateWith { icon(it.icon) }::getValue,
            warningIcon = icon(R.drawable.ic_warning),
            titleFont = app.resources.getFont(R.font.jost),
        )
    }

    /** Everything in the note that has a value, as text. The manual's own names come first and win. */
    private fun sketchText(text: NoteText, manual: List<NoteRow>): String {
        val rows = manual + text.rows(NotePart.VALUES) + text.rows(NotePart.PARTS)
        return "| Part | Value |\n" + rows.filter { it.value.isNotEmpty() }.joinToString("") { "| ${it.name} | ${it.value} |\n" } + "\n" + text.steps.joinToString("\n") { "1. ${it.text}" }
    }

    /** Drawings and photos from the web pages of the conversation. The caption names the website. */
    private fun webFigures(carId: String, drawings: List<MessagePicture>): List<NoteContent.Figure> = drawings.asReversed().take(2).mapNotNull { drawing ->
        pictures.load(garage.pictureFile(carId, drawing), DocumentKind.IMAGE, page = 1, width = PICTURE_WIDTH)?.let {
            NoteContent.Figure("${drawing.caption} (${Uri.parse(drawing.pageUrl).host.orEmpty().removePrefix("www.")})", it)
        }
    }

    /** The drawings on the cited pages, photos and moments of videos as they are. A whole page only when no drawing could be cut out. */
    private fun figures(words: Resources, pages: List<ShownPage>): List<NoteContent.Figure> {
        val shown = pages.take(MAX_PAGES)
            .mapNotNull { page -> pictures.load(page.document, page.page, PICTURE_WIDTH)?.let { page to it } }
        val cut = shown.flatMap { (page, picture) ->
            val parts = if (page.document.kind == DocumentKind.PDF) pageFigures.of(picture) else listOf(picture)
            parts.map { NoteContent.Figure(caption(words, page), it) }
        }
        return cut.take(MAX_FIGURES).ifEmpty { shown.take(1).map { (page, picture) -> NoteContent.Figure(caption(words, page), picture) } }
    }

    /** Large enough to stay sharp when the note is printed. */
    private fun icon(@DrawableRes id: Int): Bitmap = checkNotNull(app.getDrawable(id)).toBitmap(ICON_SIZE, ICON_SIZE)

    private fun sources(words: Resources, pages: List<ShownPage>, links: List<MessageLink>): List<String> =
        pages.take(MAX_SOURCES).map { caption(words, it) } + links.take(MAX_SOURCES).map { "${it.title}: ${it.url.take(MAX_URL)}" }

    private fun caption(words: Resources, shown: ShownPage) = shown.caption(words)

    private companion object {
        const val MAX_TITLES = 25
        const val MAX_SOURCES = 6
        const val MAX_URL = 160
        const val MAX_PAGES = 4
        const val MAX_VALUES = 10
        const val MAX_FIGURES = 4
        const val PICTURE_WIDTH = 1300
        const val PHOTO_WIDTH = 600
        const val ICON_SIZE = 96
        val NUMBER = Regex("\\d+")
    }
}

/** The document, with the page of a PDF or the moment of a video. */
fun ShownPage.caption(words: Resources): String = when (document.kind) {
    DocumentKind.PDF -> words.getString(R.string.page_caption, document.title, page)
    DocumentKind.VIDEO -> words.getString(R.string.video_caption, document.title, VideoReader.clock(page))
    DocumentKind.IMAGE -> document.title
}
