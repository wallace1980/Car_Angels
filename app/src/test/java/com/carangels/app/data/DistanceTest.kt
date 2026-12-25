package com.carangels.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class DistanceTest {
    @Test fun `whole miles survive being stored in kilometres`() {
        for (miles in 0..200_000) assertEquals(miles, DistanceUnit.MILES.fromKm(DistanceUnit.MILES.toKm(miles)))
    }

    @Test fun `the home country decides the unit`() {
        assertEquals(DistanceUnit.MILES, HomeCountry.unitFor("GB"))
        assertEquals(DistanceUnit.MILES, HomeCountry.unitFor("US"))
        assertEquals(DistanceUnit.KM, HomeCountry.unitFor("FR"))
        assertEquals(DistanceUnit.KM, HomeCountry.unitFor("IE"))
        assertEquals(DistanceUnit.KM, HomeCountry.unitFor(null))
    }

    @Test fun `both units are shown for buyers abroad`() {
        assertEquals("84,000 km (52,195 mi)", DistanceUnit.KM.formatBoth(84_000, Locale.ENGLISH))
    }

    @Test fun `old mileage texts are understood or left alone`() {
        assertEquals(Mileage(84_000, DistanceUnit.KM), Mileage.parse("84 000 km"))
        assertEquals(Mileage(84_000, DistanceUnit.KM), Mileage.parse("84.000 Km"))
        assertEquals(Mileage(52_000, DistanceUnit.MILES), Mileage.parse("52k miles"))
        assertEquals(Mileage(52_000, DistanceUnit.KM), Mileage.parse("52k km"))
        assertEquals(Mileage(52_123, null), Mileage.parse("52123"))
        assertNull(Mileage.parse("about 52000"))
        assertNull(Mileage.parse("52000 km since the rebuild"))
    }

    @Test fun `the flag comes from the country code`() {
        assertEquals("\uD83C\uDDEB\uD83C\uDDF7", HomeCountry.flag("FR"))
        assertEquals("\uD83C\uDDEC\uD83C\uDDE7", HomeCountry.flag("GB"))
    }
}
