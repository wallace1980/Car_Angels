package com.carangels.app.billing

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Everything the app sells, paid once. The same ids and prices must exist in Google Play Console, see
 * docs/GOOGLE_PLAY.md. An id can never be used again after it was deleted there.
 *
 * @param cents price in euros, shown until Google Play answers with the price in the owner's own currency
 * @param scans website scans the product adds. They are used up, so the product can be bought again.
 */
enum class Product(val id: String, val cents: Int, val scans: Int = 0) {
    CARS_10("cars_10", 999),
    CARS_UNLIMITED("cars_unlimited", 1999),
    CARS_UPGRADE("cars_10_to_unlimited", 999),

    DOCUMENTS_150("documents_150", 499),
    DOCUMENTS_500("documents_500", 899),
    DOCUMENTS_UPGRADE("documents_150_to_500", 399),

    CONVERSATIONS_10("conversations_10", 199),
    CONVERSATIONS_20("conversations_20", 349),
    CONVERSATIONS_UPGRADE("conversations_10_to_20", 149),

    TRAININGS_5("trainings_5", 299),
    TRAININGS_UNLIMITED("trainings_unlimited", 599),
    TRAININGS_UPGRADE("trainings_5_to_unlimited", 299),

    SCANS_1("website_scans_1", 99, scans = 1),
    SCANS_5("website_scans_5", 399, scans = 5),
    ;

    val isUsedUp get() = scans > 0

    /** "€9.99" in English, "9,99 €" in French. */
    fun listPrice(locale: Locale): String =
        NumberFormat.getCurrencyInstance(locale).apply { currency = Currency.getInstance("EUR") }.format(cents / 100.0)

    companion object {
        fun of(id: String): Product? = entries.find { it.id == id }
    }
}
