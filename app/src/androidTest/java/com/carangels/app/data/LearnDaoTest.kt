package com.carangels.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carangels.app.learn.Learning
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** What is learned: it adds up, stays with its car and model, and goes when the owner says so. */
@RunWith(AndroidJUnit4::class)
class LearnDaoTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).build()
    private val dao = database.learn()
    private val learning = Learning(dao) { "m1" }
    private val ada = Car(id = "a", name = "Ada", make = "MG", model = "MGB", year = 1972, createdAt = 0)

    private fun manual(id: String, car: String, pages: Int) = CarDocument(id, car, "Manual $id", DocumentKind.PDF, "application/pdf", "$id.pdf", 1, 0, pageCount = pages, readState = ReadState.READY)

    @Before fun fill() = runBlocking {
        for (car in listOf(ada, ada.copy(id = "b", name = "Bob"))) database.dao().saveCar(car, emptyList())
        for (document in listOf(manual("a1", "a", 30), manual("a2", "a", 2), manual("b1", "b", 1))) database.dao().addDocument(document, UNLIMITED)
    }

    @After fun close() = database.close()

    private fun card(document: String, car: String, model: String = "m1") = DocumentCard(document, model, car, "Brakes", 0)

    @Test fun aNewModelGoesThroughEveryDocumentOfTheCarOnce() = runBlocking {
        assertEquals("The short one first", "a2", dao.observeNextWithoutCard(listOf("a"), "m1").first()?.id)
        dao.saveCard(card("a2", "a"))
        assertEquals("a1", dao.observeNextWithoutCard(listOf("a"), "m1").first()?.id)
        dao.saveCard(card("a1", "a"))
        assertNull(dao.observeNextWithoutCard(listOf("a"), "m1").first())
        assertEquals(2, dao.observeCardCount("a", "m1").first())
        assertEquals("Another model starts from the beginning", "a2", dao.observeNextWithoutCard(listOf("a"), "m2").first()?.id)
        dao.deleteCards("a", "m1")
        assertEquals("a2", dao.observeNextWithoutCard(listOf("a"), "m1").first()?.id)
    }

    @Test fun trainingsOfAModelAddUp() = runBlocking {
        repeat(3) { dao.addTraining(Training(model = "m1", finishedAt = it.toLong(), topics = 2, pages = 5, webPages = 1, rules = 3)) }
        dao.addTraining(Training(model = "m2", finishedAt = 0, topics = 9, pages = 9, webPages = 9, rules = 9))
        assertEquals(TrainingTotal(3, 6, 15, 3, 9), dao.observeTotal("m1").first())
    }

    @Test fun whatTheOwnerSaidStaysWithTheCar() = runBlocking {
        learning.remember(ada, "I replaced the clutch in May. How do I bleed it?", answered = true, secrets = emptyList())
        learning.remember(ada, "I replaced the clutch in May. How do I bleed it?", answered = true, secrets = emptyList())
        val told = learning.told("a", "Is the clutch fine?")
        assertTrue(told.toString(), told.single().startsWith("I replaced the clutch in May."))
        assertTrue(learning.told("b", "Is the clutch fine?").isEmpty())
    }

    @Test fun aPageThatHelpedCountsMoreNextTime() = runBlocking {
        val question = "How do I bleed the front brakes?"
        val document = manual("a1", "a", 30)
        val asked = learning.remember(ada, question, answered = true, secrets = emptyList())
        learning.helped(asked, listOf(document to 7))
        learning.opened("a", question, document, 7)
        fun page(number: Int) = DocumentPage(0, "a1", "a", number, "", false)
        val weights = learning.weights("a", "Bleeding the front brakes")
        assertTrue(weights.of(page(7)) > weights.of(page(8)))
        assertEquals(1.0, learning.weights("a", "Change the engine oil").of(page(7)), 0.0)
        assertEquals("The other car learned nothing", 1.0, learning.weights("b", question).of(page(7)), 0.0)
    }

    @Test fun deletingACarOrADocumentForgetsWhatWasLearnedFromIt() = runBlocking {
        dao.saveCard(card("a1", "a")); dao.saveCard(card("b1", "b"))
        dao.saveAdvice(listOf(PageAdvice("m1", "OIL", "a1", 3, "a", true), PageAdvice("m1", "OIL", "b1", 1, "b", true)))
        learning.remember(ada, "I replaced the clutch in May.", answered = true, secrets = emptyList())
        database.dao().deleteDocument(manual("a1", "a", 30))
        assertTrue(dao.advice("a", "m1", "OIL").isEmpty())
        assertEquals(0, dao.observeCardCount("a", "m1").first())
        database.dao().deleteCar("a")
        assertEquals(0, dao.observeAskedCount().first())
        assertTrue(dao.observeLessons("m1").first().isEmpty())
        assertEquals(1, dao.advice("b", "m1", "OIL").size)
    }

    @Test fun aRuleOfATrainingComesWithItsSubject() = runBlocking {
        fun rule(topic: String, text: String, car: String? = null, model: String = "m1") = Lesson(kind = LessonKind.WEB, model = model, carId = car, topic = topic, title = topic, url = "https://example.org/$topic$car$model", text = text, learnedAt = 1)
        dao.addLessons(
            listOf(
                rule("CHARGING", "To find a parasitic battery drain, turn off all electrical parts first."),
                rule("BATTERY", "Keep the terminals of the battery clean."),
                rule("OIL_PRESSURE", "A worn oil pump lowers the pressure of the engine oil."),
                rule("ENGINE_OIL", "Warm the engine before you drain the oil."),
                rule("RUST", "Look behind the trim of the doors for rust.", car = "b"),
                rule("HOSES", "Squeeze the coolant hoses to find soft spots.", model = "m2"),
            ),
        )
        suspend fun titles(question: String) = learning.rules("a", question).map { it.title }
        assertEquals(listOf("BATTERY", "CHARGING"), titles("I fitted a new alternator in May. Why does the battery drain over night?"))
        assertEquals("Not every rule that names the engine oil", listOf("ENGINE_OIL"), titles("How do I change the engine oil?"))
        assertTrue("A rule for the other car", titles("Where do I look for rust on the doors?").isEmpty())
        assertTrue("A rule of another model", titles("How do I check the coolant hoses?").isEmpty())
        assertTrue(titles("What colour was she in 1970?").isEmpty())
    }

    @Test fun theOwnerCanForgetEverything() = runBlocking {
        learning.remember(ada, "I replaced the clutch in May.", answered = true, secrets = emptyList())
        dao.addLessons(listOf(Lesson(kind = LessonKind.WEB, model = "m1", carId = null, topic = "OIL", title = "Oil", url = "https://example.org", text = "Warm the engine first.", learnedAt = 1)))
        assertEquals(2, dao.observeLessons("m1").first().size)
        assertEquals("A rule belongs to the model that noted it", 1, dao.observeLessons("m2").first().size)
        dao.saveTopic(TrainedTopic("m1", "OIL", 2, 0))
        dao.forgetAll()
        assertTrue(dao.observeLessons("m1").first().isEmpty())
        assertTrue(dao.topics("m1").isEmpty())
        assertEquals(0, dao.observeAskedCount().first())
    }
}
