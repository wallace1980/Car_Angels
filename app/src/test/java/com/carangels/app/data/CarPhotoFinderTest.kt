package com.carangels.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPhotoFinderTest {
    @Test
    fun `a category belongs to the car only when the whole model name matches`() {
        assertTrue(CarPhotoFinder.isCategoryOf("Porsche 911 T", "porsche 911 t"))
        assertTrue(CarPhotoFinder.isCategoryOf("Porsche 911 T 2.2 coupé", "Porsche 911 T"))
        assertFalse(CarPhotoFinder.isCategoryOf("Porsche 911 Turbo 3.0", "Porsche 911 T"))
        assertFalse(CarPhotoFinder.isCategoryOf("Porsche 911 Targa 4", "Porsche 911 T"))
    }

    @Test
    fun `accents are optional`() {
        assertTrue(CarPhotoFinder.isCategoryOf("Citroën DS 21", "Citroen DS"))
    }
}
