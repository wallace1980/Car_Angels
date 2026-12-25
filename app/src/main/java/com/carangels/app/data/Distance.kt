package com.carangels.app.data

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Distances are stored in kilometres and shown in the car's unit. A whole number of miles survives the round trip,
 * because rounding to a kilometre is finer than a mile.
 */
enum class DistanceUnit(val symbol: String, private val km: Double) {
    KM("km", 1.0),
    MILES("mi", 1.609344),
    ;

    fun toKm(value: Int): Int = (value * km).roundToInt()

    fun fromKm(value: Int): Int = (value / km).roundToInt()

    /** For example "84,000 km". */
    fun format(km: Int, locale: Locale = Locale.getDefault()): String =
        "${NumberFormat.getIntegerInstance(locale).format(fromKm(km))} $symbol"

    /** For an estimate: "2,900 mi" rather than "2,897 mi". */
    fun formatRounded(km: Int): String {
        val value = fromKm(km)
        val step = if (value >= 1_000) 100 else 10
        return "${NumberFormat.getIntegerInstance().format((value + step / 2) / step * step)} $symbol"
    }

    /** For example "84,000 km (52,195 mi)", for readers in another country. */
    fun formatBoth(km: Int, locale: Locale = Locale.getDefault()): String =
        "${format(km, locale)} (${other.format(km, locale)})"

    private val other get() = if (this == KM) MILES else KM
}

/** The country where the car is registered. It decides the default unit and the inspection rules. */
object HomeCountry {
    /** Countries whose road signs and odometers use miles. */
    private val MILES = setOf(
        "US", "GB", "IM", "JE", "GG", "LR", "PR", "GU", "VI", "AS", "MP", "VG", "AI", "KY", "TC", "FK", "MS", "SH",
        "BS", "BZ", "AG", "DM", "GD", "KN", "LC", "VC",
    )

    fun unitFor(country: String?): DistanceUnit = if (country in MILES) DistanceUnit.MILES else DistanceUnit.KM

    fun name(country: String, locale: Locale = Locale.getDefault()): String =
        Locale.Builder().setRegion(country).build().getDisplayCountry(locale)

    /** Country codes sorted by name. */
    fun all(locale: Locale = Locale.getDefault()): List<String> = Locale.getISOCountries().sortedBy { name(it, locale) }

    /** The flag as an emoji: the two letters of the code, each as its "regional indicator" symbol. */
    fun flag(country: String): String = country.uppercase(Locale.ROOT).map { REGIONAL_A + (it - 'A') }.joinToString("") { String(Character.toChars(it)) }

    private const val REGIONAL_A = 0x1F1E6

    /** The country in the phone's settings. */
    fun ofPhone(): String? = Locale.getDefault().country.takeIf { it in Locale.getISOCountries() }
}
