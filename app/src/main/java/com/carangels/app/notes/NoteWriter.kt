package com.carangels.app.notes

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.graphics.drawable.toBitmap
import com.carangels.app.LanguageSetting
import com.carangels.app.R
import com.carangels.app.UserException
import com.carangels.app.ai.CarPrompt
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
import com.carangels.app.data.ServiceItem
import com.carangels.app.data.ShownPage
import com.carangels.app.data.VideoReader
import com.carangels.app.guide.CardValue
import com.carangels.app.guide.JobCard
import com.carangels.app.guide.JobGuide
import com.carangels.app.guide.Schematic
import com.carangels.app.guide.Procedures
import com.carangels.app.guide.Schematics
import com.carangels.app.service.InspectionRules
import com.carangels.app.ui.car.sketchWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Turns a conversation or a service into a job card as a PDF, and stores it with the car's generated notes. */
class NoteWriter(
    private val app: Context,
    private val garage: GarageRepository,
    private val service: ServiceDao,
    private val pictures: PagePictures,
    private val pageFigures: PageFigures,
    private val stepFigures: StepFigures,
    private val schematics: Schematics,
    private val llm: LlmEngine,
    private val language: LanguageSetting,
    private val guide: JobGuide,
) {
    /** @throws UserException when the conversation has no answer yet, or the model writes nothing */
    suspend fun write(carId: String, conversation: Conversation): Note {
        val car = checkNotNull(garage.car(carId))
        val messages = garage.observeMessages(conversation.id).first()
        if (messages.none { it.role == ChatRole.ASSISTANT }) throw nothingToWrite()
        val headings = JobCard.Headings.of(language.resources())
        val answers = messages.filter { it.role == ChatRole.ASSISTANT }
        val aboutSteps = messages.zipWithNext().filter { (question, _) -> question.role == ChatRole.OWNER && CarPrompt.stepOf(messages.takeWhile { it.id != question.id }, question.text) != null }.map { it.second.id }
        // When the conversation ends with a job card, short questions and explanations of its steps, the note is that card, with every detail.
        answers.lastOrNull { it.text.length > SHORT_ANSWER && it.id !in aboutSteps }?.let { last ->
            JobCard.read(last.text, headings)?.let { return writeCard(car, conversation, messages, last, it) }
        }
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

    /** Writes the job card of an answer. What the owner asked about it afterwards goes below it. */
    private suspend fun writeCard(car: Car, conversation: Conversation, messages: List<ChatMessage>, answer: ChatMessage, card: JobCard): Note {
        val pages = garage.observeShownPages(conversation.id).first().filter { it.messageId == answer.id }.sortedBy { it.position }
        val links = garage.observeLinks(conversation.id).first().filter { it.messageId == answer.id }.sortedBy { it.position }
        val drawings = garage.observePictures(conversation.id).first().filter { it.messageId == answer.id }
        val later = messages.dropWhile { it.id != answer.id }.drop(1).zipWithNext()
            .filter { (question, reply) -> question.role == ChatRole.OWNER && reply.role == ChatRole.ASSISTANT }
            .map { (question, reply) -> "${question.text} – ${reply.text.replace(NoteText.CITATION, "").replace(Regex("[*#|]+"), "").replace(Regex("\\s+"), " ").trim()}" }
        val title = card.title.ifEmpty { conversation.title }
        val content = cardContent(car, title, "", card, pages, links.associate { it.position to "${it.title}: ${it.url.take(MAX_URL)}" }, later) { webFigures(car.id, drawings) }
        return garage.addNote(car.id, title) { NotePdf.write(content, it) }
    }

    /**
     * Writes the DIY note of a service: how to do it on this car, step by step.
     *
     * @param onProgress how many parts of the note are done
     */
    suspend fun writeFor(carId: String, item: ServiceItem, useWeb: Boolean, onProgress: (done: Int, all: Int) -> Unit): Note {
        val material = guide.gather(carId, item.title, question = "", Procedures.of(item.title), useWeb)
        val card = guide.write(material, background = true) { _, done, all -> onProgress(done, all) }
        if (card.steps.size < 2) throw nothingToWrite()
        val pages = material.pages.mapIndexed { index, it -> ShownPage(0, index + 1, it.page.number, it.document) }
        val web = material.web
        val links = web?.pages.orEmpty().mapIndexed { index, it -> pages.size + index + 1 to "${it.title}: ${it.url.take(MAX_URL)}" }.toMap()
        val car = material.car
        val interval = interval(item, car)
        val content = cardContent(car, item.title, interval, card, pages, links, emptyList()) {
            web?.pictures.orEmpty().take(2).mapNotNull { picture ->
                BitmapFactory.decodeByteArray(picture.jpeg, 0, picture.jpeg.size)?.let { NoteContent.Figure("${picture.caption} (${host(picture.pageUrl)})", it) }
            }
        }
        return garage.addNote(carId, item.title) { NotePdf.write(content, it) }
    }

    /** "Every 5,000 mi or 12 months" */
    private fun interval(item: ServiceItem, car: Car): String {
        val words = language.resources()
        val distance = item.everyKm?.let { car.unit.format(it, words.configuration.locales[0]) }
        val time = item.everyMonths?.let { if (it % 12 == 0) words.getQuantityString(R.plurals.years, it / 12, it / 12) else words.getQuantityString(R.plurals.months, it, it) }
        return if (distance != null && time != null) words.getString(R.string.service_interval_both, distance, time) else (distance ?: time)?.let { words.getString(R.string.service_interval, it) }.orEmpty()
    }

    /**
     * @param links titles and addresses of web pages, by the number the card cites them with
     * @param later questions and answers that came after the card
     */
    private suspend fun cardContent(
        car: Car, title: String, interval: String, card: JobCard, pages: List<ShownPage>, links: Map<Int, String>, later: List<String>, webFigures: () -> List<NoteContent.Figure>,
    ): NoteContent = withContext(Dispatchers.IO) {
        val words = language.resources()
        val inManual = words.getString(R.string.guide_see_manual)
        // On paper there is no warning beside a value, so one that nobody can check is not printed.
        fun sure(text: String) = ValueCheck.replaceMarked(text, inManual)
        val byNumber = pages.associateBy { it.position }
        val lookUp = words.getString(R.string.guide_look_up)
        fun source(value: CardValue): String = byNumber[value.source]?.caption(words) ?: links[value.source]?.substringBefore(": ") ?: words.getString(R.string.guide_from_car)
        val (missing, known) = card.values.partition { it.value == lookUp }
        val (manual, other) = known.partition { it.source in byNumber }
        val cited = (card.steps + card.parts + card.tools + card.checks).flatMap { NoteText.CITATION.findAll(it).flatMap { match -> NUMBER.findAll(match.value) } }.map { it.value.toInt() } + card.values.mapNotNull { it.source }
        val used = pages.filter { it.position in cited }.ifEmpty { pages }
        val rows = known.map { NoteRow(it.name, it.value) }
        val label = " ${words.getString(R.string.guide_on_this_car)} "
        val steps = card.steps.map { step ->
            val text = sure(step).replace("**", "")
            // What the manual says about this car stands on a line of its own.
            NoteText.sentences(text.substringBefore(label)).let { NoteStep(it.first(), it.drop(1), own = text.substringAfter(label, "").takeIf(String::isNotEmpty)?.let { own -> label.trim() + " " + own }) }
        }
        fun NoteContent.Figure.isNew(others: List<NoteContent.Figure>) = others.none { it.caption == caption }
        val placed = stepFigures.of(card.steps, used).flatMap { (step, all) ->
            val number: Int = step + 1
            val name = words.getString(R.string.note_step, number)
            all.map { NoteContent.Figure("$name · ${it.page.caption(words)}${it.marked.joinToString(", ").let { marked -> if (marked.isEmpty()) "" else " · $marked" }}", it.bitmap) }
        }
        val drawings = placed.ifEmpty { figures(words, used) }
        val drawer = SchematicDrawer()
        val principles = schematics.of(card).mapValues { (_, it) ->
            NoteContent.Drawing(it.words.title, it.drawing.height / Schematic.WIDTH, it.words.legend, it.words.notes) { canvas, x, y, width -> drawer.draw(canvas, it.drawing, x, y, width) }
        }
        NoteContent(
            title = title,
            facts = facts(car, words) + listOf(interval).filter { it.isNotEmpty() },
            photo = photo(car),
            goal = JobCard.Headings.of(words).intro(card).orEmpty(),
            steps = steps,
            parts = card.parts.map { part ->
                // "Oil filter: a spin-on filter or an element" is a sentence, "Oil filter: C 104" a name and its value.
                val text = sure(part).replace(NoteText.CITATION, "")
                NoteText.row(text).takeIf { row -> row.value.any(Char::isDigit) } ?: NoteRow(text.trimEnd('.'), "")
            },
            tools = card.tools.map { sure(it).replace(NoteText.CITATION, "").trimEnd('.') },
            manualValues = manual.map { NoteRow(it.name, it.value, source(it)) },
            values = other.map { NoteRow(it.name, it.value, source(it)) },
            missing = missing.map { NoteRow(it.name, it.value) },
            safety = card.safety.map(::sure),
            notices = card.notices,
            drawings = principles,
            figures = (drawings + webFigures().filter { it.isNew(drawings) }).take(MAX_FIGURES),
            sketches = Sketches.of("| Part | Value |\n" + rows.joinToString("") { "| ${it.name} | ${it.value} |\n" } + "\n" + card.steps.joinToString("\n") { "1. $it" }),
            sketchWords = words.sketchWords(),
            checks = card.checks.map(::sure),
            remarks = listOfNotNull(
                later.takeIf { it.isNotEmpty() }?.let { NoteContent.Remark(words.getString(R.string.note_later), it) },
                (pages.map { "[${it.position}] ${it.caption(words)}" } + links.toSortedMap().map { "[${it.key}] ${it.value}" }).takeIf { it.isNotEmpty() }?.let { NoteContent.Remark(words.getString(R.string.note_sources), it) },
                NoteContent.Remark("", listOfNotNull(words.getString(R.string.guide_origin), words.getString(R.string.schematic_origin).takeIf { principles.isNotEmpty() }, words.getString(R.string.guide_no_values).takeIf { card.values.isEmpty() })),
            ),
            words = noteWords(words).copy(goal = "", values = words.getString(R.string.note_values_other), missing = words.getString(R.string.note_values_missing)),
            icon = StepAction.entries.associateWith { icon(it.icon) }::getValue,
            warningIcon = icon(R.drawable.ic_warning),
            titleFont = app.resources.getFont(R.font.jost),
        )
    }

    private fun facts(car: Car, words: Resources): List<String> {
        val locale = words.configuration.locales[0]
        return listOfNotNull(
            listOf(car.name, car.identity).filter { it.isNotBlank() }.joinToString(" · "),
            DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(LocalDate.now()),
            car.odometerKm?.let { "${words.getString(R.string.edit_mileage)}: ${car.unit.format(it, locale)}" },
        )
    }

    private fun photo(car: Car): Bitmap? = garage.photoFile(car)?.let { pictures.load(it, DocumentKind.IMAGE, page = 1, width = PHOTO_WIDTH) }

    private fun noteWords(words: Resources) = NoteContent.Words(
        goal = words.getString(R.string.note_goal),
        steps = words.getString(R.string.note_steps),
        parts = words.getString(R.string.note_parts),
        tools = words.getString(R.string.note_tools),
        manualValues = words.getString(R.string.note_values_manual),
        values = words.getString(R.string.note_values),
        safety = words.getString(R.string.note_safety),
        checks = words.getString(R.string.guide_checks),
        notices = words.getString(R.string.guide_notices),
        warning = words.getString(R.string.note_warning),
        pageNumber = { page, all -> words.getString(R.string.page_of, page, all) },
        shortened = words.getString(R.string.note_shortened),
    )

    private fun host(url: String) = Uri.parse(url).host.orEmpty().removePrefix("www.")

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
        val figures = NoteText.unsupportedFigures(text, source)
        // What the manual calls a value. A torque that is on none of its pages can still come from a web page.
        fun origin(value: String): String = manual.nameOf(value)?.let { words.getString(R.string.note_manual, it) }
            ?: words.getString(R.string.note_manual_missing).takeIf { manual.rows.isNotEmpty() && !manual.contains(value) && links.isEmpty() && NoteRow("", value).torque != null }.orEmpty()
        NoteContent(
            title = title,
            facts = facts(car, words),
            photo = photo(car),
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
            words = noteWords(words),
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
            NoteContent.Figure("${drawing.caption} (${host(drawing.pageUrl)})", it)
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

        /** A longer answer is more than a remark about the one before it. */
        const val SHORT_ANSWER = 700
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
