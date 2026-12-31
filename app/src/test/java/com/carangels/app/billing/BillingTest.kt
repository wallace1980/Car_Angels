package com.carangels.app.billing

import com.carangels.app.data.CarPlan
import com.carangels.app.data.ConversationPlan
import com.carangels.app.data.DocumentPlan
import com.carangels.app.data.TrainingPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.Locale

class BillingTest {
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val key = Base64.getEncoder().encodeToString(keys.public.encoded)

    private fun sign(text: String): String = Signature.getInstance("SHA1withRSA").run {
        initSign(keys.private)
        update(text.toByteArray())
        Base64.getEncoder().encodeToString(sign())
    }

    @Test fun `only purchases signed by Google are accepted`() {
        val purchase = """{"productId":"cars_10"}"""
        assertTrue(PurchaseSignature.isGenuine(key, purchase, sign(purchase)))
        assertFalse(PurchaseSignature.isGenuine(key, purchase.replace("cars_10", "cars_unlimited"), sign(purchase)))
        assertFalse(PurchaseSignature.isGenuine(key, purchase, "not a signature"))
        assertFalse(PurchaseSignature.isGenuine(key, purchase, ""))
    }

    @Test fun `ids fit the rules of Play Console and are never reused`() {
        assertEquals(Product.entries.size, Product.entries.map { it.id }.toSet().size)
        for (product in Product.entries) assertTrue(product.id, Regex("[a-z0-9][a-z0-9_.]{0,39}").matches(product.id))
    }

    private fun cents(product: Product?) = checkNotNull(product).cents

    @Test fun `prices are written as in the owner's language`() {
        assertEquals("€9.99", Product.CARS_10.listPrice(Locale.UK))
        assertEquals("9,99 €", Product.CARS_10.listPrice(Locale.FRANCE).replace('\u00a0', ' '))
    }

    @Test fun `going up one level at a time never costs more than buying the top level`() {
        for ((plus, max) in listOf(CarPlan.PLUS to CarPlan.MAX, DocumentPlan.PLUS to DocumentPlan.MAX, ConversationPlan.PLUS to ConversationPlan.MAX, TrainingPlan.PLUS to TrainingPlan.MAX)) {
            assertTrue(cents(plus.product) < cents(max.product))
            assertTrue(cents(plus.product) + cents(max.upgrade) <= cents(max.product))
        }
        assertTrue("A pack is cheaper per scan", cents(Product.SCANS_5) < 5 * cents(Product.SCANS_1))
    }
}
