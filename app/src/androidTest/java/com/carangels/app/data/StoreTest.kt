package com.carangels.app.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.carangels.app.billing.Product
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.concurrent.thread

/** What an owner who is not the test user may use, before and after a purchase. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun store(premium: Boolean = false) = Store(context, premium, FILE)

    @After fun cleanUp() {
        context.deleteSharedPreferences(FILE)
    }

    @Test fun withoutAPurchaseEverythingIsAtTheFreeLevel() {
        val store = store()
        assertEquals(2, store.cars.active.value.limit)
        assertEquals(70, store.documents.active.value.limit)
        assertEquals(5, store.conversations.active.value.limit)
        assertEquals(1, store.siteScans.value)
        assertEquals(Product.CARS_10, store.cars.productFor(CarPlan.PLUS))
        assertEquals(Product.CARS_UNLIMITED, store.cars.productFor(CarPlan.MAX))
        assertThrows(IllegalStateException::class.java) { store.cars.use(CarPlan.MAX) }
        assertThrows(IllegalStateException::class.java) { store.addTestScans(1) }
    }

    @Test fun aPurchaseOpensItsLevelAndStaysAfterARestart() {
        store().setOwned(setOf(Product.CARS_10), complete = false)
        val store = store()
        assertEquals(CarPlan.PLUS, store.cars.active.value)
        assertEquals("Other options stay closed", DocumentPlan.INCLUDED, store.documents.active.value)
        assertEquals("Only the difference is left to pay", Product.CARS_UPGRADE, store.cars.productFor(CarPlan.MAX))
        assertNull(store.cars.productFor(CarPlan.PLUS))

        store.setOwned(setOf(Product.CARS_UPGRADE), complete = false)
        assertEquals(CarPlan.MAX, store.cars.active.value)
        assertNull(store.cars.productFor(CarPlan.MAX))
    }

    @Test fun aRefundClosesTheLevel() {
        val store = store()
        store.setOwned(setOf(Product.CARS_10, Product.CARS_UPGRADE, Product.DOCUMENTS_500), complete = true)
        assertEquals(CarPlan.MAX, store.cars.active.value)
        assertEquals("Nothing cheaper is offered below the best level", null, store.documents.productFor(DocumentPlan.PLUS))

        // The first purchase was paid back, so the upgrade alone opens nothing.
        store.setOwned(setOf(Product.CARS_UPGRADE), complete = true)
        assertEquals(CarPlan.INCLUDED, store.cars.active.value)
        assertEquals(DocumentPlan.INCLUDED, store.documents.active.value)
    }

    @Test fun scansOfOnePurchaseCountOnce() {
        val store = store()
        // Google Play can report the same purchase from two threads at the same time.
        (1..8).map { thread { store.addBoughtScans("token-a", 5) } }.forEach { it.join() }
        assertEquals(6, store.siteScans.value)
        store.addBoughtScans("token-b", 1)
        repeat(3) { store.useSiteScan() }
        assertEquals(4, store().siteScans.value)
        store().addBoughtScans("token-a", 5)
        assertEquals(4, store().siteScans.value)
    }

    @Test fun trainingsAreCountedOverAllModelsAndLevels() {
        val store = store()
        assertEquals(2, store.trainings.active.value.limit)
        repeat(2) { store.useTraining() }
        assertFalse(store.canTrain)
        assertFalse("A restart gives nothing back", store().canTrain)

        store.setOwned(setOf(Product.TRAININGS_5), complete = false)
        repeat(2) { store.useTraining() }
        assertTrue(store.canTrain)
        store.useTraining()
        assertFalse(store.canTrain)

        assertEquals(Product.TRAININGS_UPGRADE, store.trainings.productFor(TrainingPlan.MAX))
        store.setOwned(setOf(Product.TRAININGS_UPGRADE), complete = false)
        repeat(20) { store.useTraining() }
        assertTrue(store.canTrain)
    }

    @Test fun theTestUserCanTryEveryLevel() {
        val store = store(premium = true)
        assertEquals(UNLIMITED, store.cars.active.value.limit)
        store.cars.use(CarPlan.INCLUDED)
        assertEquals(CarPlan.INCLUDED, store(premium = true).cars.active.value)
        assertEquals("A level chosen in a test never opens anything for an owner", CarPlan.INCLUDED, store().cars.active.value)
    }

    private companion object {
        const val FILE = "store-test"
    }
}
