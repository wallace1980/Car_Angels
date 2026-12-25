package com.carangels.app.data

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln

/** A page that matches a question. */
data class FoundPage(val document: CarDocument, val page: DocumentPage, val excerpt: String)

/**
 * Finds the pages that answer a question by the words they contain.
 *
 * Questions are reduced to concepts. A concept matches any word with the same beginning, or a synonym in English or
 * French, because owners often ask in one language while the manual is written in the other.
 */
class PageSearch private constructor(private val concepts: List<Set<String>>) {
    val isEmpty get() = concepts.isEmpty()

    /** The SQLite full-text query that selects candidate pages. */
    val matchQuery: String get() = concepts.flatten().distinct().joinToString(" OR ") { "$it*" }

    /** Best pages first. Pages that only touch a small part of the question are left out. */
    fun rank(candidates: List<DocumentPage>): List<DocumentPage> {
        val counts = candidates.map { page ->
            val words = words(page.text)
            concepts.map { stems -> words.count { word -> stems.any(word::startsWith) } }
        }
        val rarity = concepts.indices.map { i -> ln(1.0 + candidates.size.toDouble() / (1 + counts.count { it[i] > 0 })) + 0.1 }
        val needed = (concepts.size + 1) / 2
        return candidates.zip(counts)
            .filter { (_, count) -> count.count { it > 0 } >= needed }
            .sortedByDescending { (page, count) ->
                val score = concepts.indices.sumOf { rarity[it] * count[it] / (count[it] + 1.5) }
                val coverage = count.count { it > 0 }.toDouble() / concepts.size
                score * coverage * if (page.hasPicture) 1.2 else 1.0
            }
            .map { it.first }
    }

    /** The part of [text] that mentions the question most. */
    fun excerpt(text: String, length: Int = 900): String {
        if (concepts.isEmpty()) return text.trim().take(length)
        val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n").trim()
        if (clean.length <= length) return clean
        val step = length / 3
        val start = (0..clean.length - length step step).maxBy { from ->
            val words = words(clean.substring(from, from + length))
            concepts.sumOf { stems -> minOf(3, words.count { word -> stems.any(word::startsWith) }) }
        }
        return clean.substring(start, start + length).trim()
    }

    companion object {
        fun forQuestion(question: String): PageSearch {
            val concepts = words(question)
                .filter { word -> (word.length >= 3 || word.any(Char::isDigit)) && word !in IGNORED }
                .map(::stem)
                .distinct()
                .map { stem -> setOf(stem) + SYNONYMS.filter { group -> group.any { matches(stem, it) } }.flatten() }
                .distinct()
            return PageSearch(concepts)
        }

        private fun words(text: String): List<String> =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotEmpty() }

        /** Cuts common endings, so "adjusting", "adjusted" and "adjustment" are the same word. */
        private fun stem(word: String): String {
            if (word.any(Char::isDigit)) return word
            val ending = ENDINGS.firstOrNull { word.endsWith(it) && word.length - it.length >= if (it == "s") 3 else 4 } ?: ""
            return word.removeSuffix(ending)
        }

        private fun matches(stem: String, synonym: String) =
            stem == synonym || (minOf(stem.length, synonym.length) >= 4 && abs(stem.length - synonym.length) <= 2 &&
                (stem.startsWith(synonym) || synonym.startsWith(stem)))

        private val ENDINGS = listOf("ements", "ement", "ments", "ment", "ings", "ing", "ers", "er", "ed", "es", "s", "e")

        /** Words that say nothing about which page is wanted. */
        private val IGNORED = (
            "the and for with what which when where how does did can could should would you your this that these those from " +
                "into are was were have has had not but its about need want tell show give please help car cars vehicle own " +
                "make get use using work way best change changing replace replacing repair repairing fix fixing remove " +
                "removing install check checking picture pictures photo image diagram drawing schematic manual page " +
                "les des une est sont dans pour avec sur que qui quoi quel quelle quels quelles comment quand mon mes son ses " +
                "votre vos cette ces faire fait dois doit peut puis faut voiture vehicule changer remplacer reparer verifier " +
                "montrer montre moi image schema dessin manuel aux par pas plus"
            ).split(" ").toSet()

        /** Stems that mean the same. English first, then French, both without accents. */
        private val SYNONYMS = listOf(
            "oil huile", "brake frein", "engine motor moteur", "gearbox transmission boite", "clutch embrayage",
            "wheel roue", "tyre tire pneu", "steer direction", "suspension", "spring ressort", "damper shock amortisseur",
            "coolant antifreeze refroidiss", "radiator radiateur", "pump pompe", "fuel petrol gasoline essence carburant",
            "carburettor carburetor carburateur", "ignition allumage", "spark bougie", "plug bougie", "distributor allumeur delco",
            "battery batterie accumulateur", "wiring wire electrical cabl electrique faisceau", "fuse fusible",
            "alternator alternateur", "generator dynamo", "starter demarreur", "exhaust echappement", "valve soupape",
            "tappet culbuteur poussoir", "head culasse", "gasket seal joint", "belt courroie", "chain chaine", "filter filtre",
            "bearing roulement palier", "piston", "crankshaft vilebrequin", "camshaft arbre came", "pad plaquette",
            "disc disque", "drum tambour", "caliper etrier", "hose durite flexible", "light lamp phare", "door porte",
            "service maintenance entretien revision", "interval every periodic intervalle tous chaque", "mile kilomet km",
            "torque couple serrage", "clearance gap jeu", "pressure pression", "drain vidange", "window glass vitre glace",
        ).map { it.split(" ").toSet() }
    }
}

/** The useful part of a web page. */
data class WebPage(val title: String, val url: String, val excerpt: String)
