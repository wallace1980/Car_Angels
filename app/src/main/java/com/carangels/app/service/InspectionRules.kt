package com.carangels.app.service

import androidx.annotation.StringRes
import com.carangels.app.R
import com.carangels.app.data.Car
import com.carangels.app.data.Inspection
import com.carangels.app.data.InspectionResult
import java.time.LocalDate

/** What the law asks of one car. */
data class InspectionRule(
    /** What the inspection is called there. */
    val name: String,
    /** Years between two inspections. Null when the car is exempt or the interval is not known. */
    val years: Int?,
    val exempt: Boolean = false,
    @StringRes val note: Int? = null,
    /** An official page, or the closest to one, where the owner can check the rule. */
    val source: String? = null,
)

/**
 * Official inspections of private cars by country, checked in December 2026. Laws change and have exceptions, so the
 * screen always shows the source, and the date on the owner's certificate always wins over the rule.
 */
object InspectionRules {
    const val CHECKED = "2026-12"

    /** @return null for a country that is not in the table */
    fun forCar(car: Car, today: LocalDate = LocalDate.now()): InspectionRule? {
        val age = car.year?.let { today.year - it }
        fun older(years: Int) = age != null && age > years
        fun atLeast(years: Int) = age != null && age >= years
        return when (car.country) {
            "FR" -> InspectionRule(
                "Contrôle technique",
                years = if (car.historic) 5 else firstThen(age, first = 4, then = 2),
                exempt = car.historic && car.year != null && car.year < 1960,
                note = R.string.inspection_note_fr,
                source = "https://www.justice.fr/fiche/controle-technique-vehicule-collection-regles",
            )
            "GB" -> InspectionRule(
                "MOT",
                years = firstThen(age, first = 3, then = 1),
                exempt = older(40),
                note = R.string.inspection_note_gb,
                source = "https://www.gov.uk/historic-vehicles/vehicles-exempt-from-mot",
            )
            "DE" -> InspectionRule(
                "Hauptuntersuchung (HU)",
                years = firstThen(age, first = 3, then = 2),
                note = R.string.inspection_note_de,
                source = "https://www.gesetze-im-internet.de/stvzo_2012/anlage_viii.html",
            )
            "IT" -> InspectionRule(
                "Revisione",
                years = firstThen(age, first = 4, then = 2),
                note = R.string.inspection_note_it,
                source = "https://www.sicurauto.it/guide-utili/pratiche-auto/revisione-auto-storiche-e-depoca-quando-e-come-farla/",
            )
            "ES" -> InspectionRule(
                "ITV",
                years = when {
                    !car.historic -> if (atLeast(10)) 1 else firstThen(age, first = 4, then = 2)
                    atLeast(45) -> 4
                    atLeast(40) -> 3
                    else -> 2
                },
                exempt = car.historic && older(60),
                note = R.string.inspection_note_es,
                source = "https://www.motor.mapfre.es/consejos-practicos/itv/coche-historico-itv/",
            )
            "BE" -> InspectionRule(
                "Contrôle technique / Autokeuring",
                years = when {
                    !car.historic -> firstThen(age, first = 4, then = 1)
                    atLeast(50) -> 5
                    atLeast(30) -> 2
                    else -> 1
                },
                note = R.string.inspection_note_be,
                source = "https://www.vlaanderen.be/periodieke-oldtimerkeuring",
            )
            "NL" -> InspectionRule(
                "APK",
                years = if (atLeast(30)) 2 else 1,
                exempt = atLeast(50),
                note = R.string.inspection_note_nl,
                source = "https://www.anwb.nl/auto/onderhoud-en-reparatie/apk/apk-vervaldatum",
            )
            "CH" -> InspectionRule(
                "MFK / Expertise",
                years = if (car.historic) 6 else if (age != null && age < 5) 5 else if (age != null && age < 8) 3 else 2,
                note = R.string.inspection_note_ch,
                source = "https://www.ch.ch/en/vehicles-and-traffic/cars-and-other-vehicles/vehicle-testing/",
            )
            "AT" -> InspectionRule(
                "§57a-Begutachtung (Pickerl)",
                years = if (car.historic) 2 else if (age != null && age < 3) 3 else if (age != null && age < 5) 2 else 1,
                note = R.string.inspection_note_at,
                source = "https://www.oesterreich.gv.at/themen/mobilitaet/kfz/Seite.060500.html",
            )
            "IE" -> InspectionRule(
                "NCT",
                years = if (atLeast(30)) 2 else if (atLeast(10)) 1 else firstThen(age, first = 4, then = 2),
                exempt = car.year != null && car.year < 1980,
                note = R.string.inspection_note_ie,
                source = "https://www.rsa.ie/road-safety/road-users/vintage",
            )
            "LU" -> InspectionRule(
                "Contrôle technique",
                years = if (age != null && age < 4) 4 else if (age != null && age < 6) 2 else 1,
                note = R.string.inspection_note_lu,
                source = "https://guichet.public.lu/en/citoyens/transport/transports-individuels/vehicule-motorise/controle-technique-pneumatiques/controle-technique-obligatoire-vehicule.html",
            )
            "US" -> InspectionRule(
                "State safety inspection",
                years = null,
                note = R.string.inspection_note_us,
                source = "https://en.wikipedia.org/wiki/Vehicle_inspection_in_the_United_States",
            )
            else -> null
        }
    }

    private fun firstThen(age: Int?, first: Int, then: Int) = if (age != null && age < first) first else then

    /**
     * When the next inspection is due. The certificate's own date comes first. After a failed inspection there is no
     * date: the car needs a retest. An old certificate means nothing for a car that has become exempt.
     */
    fun nextDue(last: Inspection?, rule: InspectionRule?, today: LocalDate = LocalDate.now()): LocalDate? = when {
        last == null || last.result == InspectionResult.FAILED -> null
        rule?.exempt == true && last.validUntil?.isBefore(today) == true -> null
        last.validUntil != null -> last.validUntil
        rule?.years != null && !rule.exempt -> last.inspectedOn.plusYears(rule.years.toLong())
        else -> null
    }
}
