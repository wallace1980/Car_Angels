package com.carangels.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarListsTest {
    @Test fun `every make has models with possible years`() {
        assertTrue(CarLists.makes.size >= 40)
        assertEquals(CarLists.makes.size, CarLists.makes.toSet().size)
        for (make in CarLists.makes) {
            val models = CarLists.models(make)
            assertTrue(make, models.isNotEmpty() && models.size == models.toSet().size)
            for (model in models) {
                val years = checkNotNull(CarLists.years(make, model))
                assertTrue("$make $model $years", years.first in 1885..2020 && years.last in years.first..2026)
            }
        }
    }

    @Test fun `known cars are found whatever the case`() {
        assertTrue("E-Type" in CarLists.models("jaguar"))
        assertTrue(1967 in checkNotNull(CarLists.years("Jaguar", "e-type")))
        assertTrue(CarLists.models("Something else").isEmpty())
        assertNull(CarLists.years("Jaguar", "Beetle"))
    }

    @Test fun `typing narrows the list and a complete entry shows all of it`() {
        val all = listOf("Alfa Romeo", "Jaguar", "Jensen", "Ajax")
        assertEquals(listOf("Jaguar", "Ajax"), CarLists.matching("ja", all))
        assertEquals(all, CarLists.matching("Jaguar", all))
        assertEquals(all, CarLists.matching("  ", all))
        assertTrue(CarLists.matching("zzz", all).isEmpty())
    }
}
