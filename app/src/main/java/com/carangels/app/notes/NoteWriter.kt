package com.carangels.app.notes

import android.content.res.Resources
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
import com.carangels.app.data.Note
import com.carangels.app.data.PagePictures
import com.carangels.app.data.ServiceDao
import com.carangels.app.data.ShownPage
import com.carangels.app.service.InspectionRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Turns a conversation into a PDF of at most two pages and stores it with the car's generated notes. */
class NoteWriter(
    private val garage: GarageRepository,
    private val service: ServiceDao,
    private val pictures: PagePictures,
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
        )
        if (text.parts.isEmpty()) throw nothingToWrite()

        val pages = cited(messages, garage.observeShownPages(conversation.id).first(), ShownPage::messageId, ShownPage::position)
            .distinctBy { it.document.id to it.page }
        val links = cited(messages, garage.observeLinks(conversation.id).first(), MessageLink::messageId, MessageLink::position)
            .distinctBy { it.url }
        val title = text.title.ifEmpty { conversation.title }
        val content = content(car, title, text, source, complete, pages, links)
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
    ): NoteContent = withContext(Dispatchers.IO) {
        val words = language.resources()
        val locale = words.configuration.locales[0]
        val figures = NoteText.unsupportedFigures(text, source)
        val sections = NotePart.entries.mapNotNull { part ->
            text.parts[part]?.let { lines ->
                val style = when (part) {
                    NotePart.SUMMARY -> NoteContent.Style.TEXT
                    NotePart.STEPS -> NoteContent.Style.NUMBERS
                    else -> NoteContent.Style.BULLETS
                }
                NoteContent.Section(words.getString(part.heading), lines, style)
            }
        } + listOfNotNull(
            figures.takeIf { it.isNotEmpty() }?.let {
                NoteContent.Section(words.getString(R.string.note_figures), listOf(words.getString(R.string.note_figures_body, it.joinToString("; "))), NoteContent.Style.TEXT, fixed = true)
            },
            sources(words, pages, links).takeIf { it.isNotEmpty() }?.let {
                NoteContent.Section(words.getString(R.string.note_sources), it, NoteContent.Style.BULLETS, fixed = true)
            },
            words.getString(R.string.note_incomplete).takeUnless { complete }?.let { NoteContent.Section("", listOf(it), NoteContent.Style.TEXT, fixed = true) },
        )
        NoteContent(
            title = title,
            facts = listOfNotNull(
                listOf(car.name, car.identity).filter { it.isNotBlank() }.joinToString(" · "),
                DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(LocalDate.now()),
                car.odometerKm?.let { "${words.getString(R.string.edit_mileage)}: ${car.unit.format(it, locale)}" },
            ),
            sections = sections,
            pictures = pages.filter { it.document.kind != DocumentKind.VIDEO }.take(2).mapNotNull { shown ->
                pictures.load(shown.document, shown.page, PICTURE_WIDTH)?.let { NoteContent.Picture(caption(words, shown), it) }
            },
            warning = words.getString(R.string.note_warning),
            pageNumber = { page, all -> words.getString(R.string.page_of, page, all) },
            shortened = words.getString(R.string.note_shortened),
        )
    }

    private fun sources(words: Resources, pages: List<ShownPage>, links: List<MessageLink>): List<String> =
        pages.take(MAX_SOURCES).map { caption(words, it) } + links.take(MAX_SOURCES).map { "${it.title}: ${it.url.take(MAX_URL)}" }

    private fun caption(words: Resources, shown: ShownPage) =
        if (shown.document.kind == DocumentKind.PDF) words.getString(R.string.page_caption, shown.document.title, shown.page) else shown.document.title

    private companion object {
        const val MAX_TITLES = 25
        const val MAX_SOURCES = 6
        const val MAX_URL = 160
        const val PICTURE_WIDTH = 900
        val NUMBER = Regex("\\d+")
    }
}
