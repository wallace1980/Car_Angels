package com.carangels.app.data

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ln

/**
 * A page that matches a question.
 *
 * @param otherYears the years it is for, when the car is not from one of them
 */
data class FoundPage(val document: CarDocument, val page: DocumentPage, val excerpt: String, val otherYears: YearRange? = null)

/**
 * Finds the pages that answer a question by the words they contain.
 *
 * Questions are reduced to concepts. A concept matches any word with the same beginning, or a synonym in one of the
 * app's five languages, because owners often ask in one language while the manual is written in another.
 */
class PageSearch private constructor(private val concepts: List<Set<String>>) {
    val isEmpty get() = concepts.isEmpty()

    /** For each concept the SQLite full-text query that finds its pages. */
    val conceptQueries: List<String> get() = concepts.map { stems -> stems.distinct().joinToString(" OR ") { if (it.isWhole) it.dropLast(1) else "$it*" } }

    /** How many things the question names. */
    val size get() = concepts.size

    /**
     * Best pages first. Pages that only touch a small part of the question are left out.
     *
     * @param factor makes some kinds of pages count more
     */
    fun rank(candidates: List<DocumentPage>, factor: (DocumentPage) -> Double = { 1.0 }): List<DocumentPage> {
        val counts = candidates.map { page ->
            val words = words(page.text)
            concepts.map { stems -> words.count { word -> stems.any { it.hits(word) } } }
        }
        val rarity = concepts.indices.map { i -> ln(1.0 + candidates.size.toDouble() / (1 + counts.count { it[i] > 0 })) + 0.1 }
        val needed = (concepts.size + 1) / 2
        return candidates.zip(counts)
            .filter { (_, count) -> count.count { it > 0 } >= needed }
            .sortedByDescending { (page, count) ->
                val score = concepts.indices.sumOf { rarity[it] * count[it] / (count[it] + 1.5) }
                val coverage = count.count { it > 0 }.toDouble() / concepts.size
                score * coverage * factor(page) * if (page.hasPicture) 1.2 else 1.0
            }
            .map { it.first }
    }

    /** How many concepts of the question are in [text]. */
    fun matches(text: String): Int = hits(text).size

    /** Which concepts of the question are in [text], by their place in the question. */
    fun hits(text: String): Set<Int> = words(text).let { words -> concepts.indices.filterTo(mutableSetOf()) { i -> words.any { word -> concepts[i].any { it.hits(word) } } } }

    /** The part of [text] that mentions the question most. */
    fun excerpt(text: String, length: Int = 900): String {
        if (concepts.isEmpty()) return text.trim().take(length)
        val clean = text.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n").trim()
        if (clean.length <= length) return clean
        val step = length / 3
        val best = ((0..clean.length - length step step) + (clean.length - length)).maxBy { from ->
            val words = words(clean.substring(from, from + length))
            concepts.sumOf { stems -> minOf(3, words.count { word -> stems.any { it.hits(word) } }) }
        }
        // Starts with a whole line, so a table row or a step is not cut in half.
        val start = if (best == 0) 0 else clean.indexOf('\n', best - 1).takeIf { it in best - 1..best + length / 4 }?.plus(1) ?: best
        return cut(clean.substring(start), length)
    }

    /** What two names have in common when they mean the same job, whatever the order of their words. */
    val key: Set<String> get() = concepts.map { it.min() }.toSet()

    companion object {
        /** The beginning of [text], up to the end of a line or sentence. */
        fun cut(text: String, length: Int): String {
            if (text.length <= length) return text.trim()
            val end = maxOf(text.lastIndexOf('\n', length), text.lastIndexOf(". ", length) + 1)
            return text.take(if (end >= length * 3 / 4) end else length).trim()
        }

        fun forQuestion(question: String): PageSearch {
            // In Spanish and Italian "cambio de/dell'..." is a change of something. Alone, "cambio" is the gearbox.
            val concepts = words(question.replace(Regex("(?i)\\bcambio\\s+de(l|ll[ao'’])?\\s*"), ""))
                .filter { word -> (word.length >= 3 || word.any(Char::isDigit) || "$word." in WHOLE_WORDS) && word !in IGNORED }
                .map { word -> if ("$word." in WHOLE_WORDS) "$word." else stem(word) }
                .distinct()
                .map { stem -> setOf(stem) + synonyms(stem) }
                .distinct()
            return PageSearch(concepts)
        }

        private fun synonyms(stem: String): List<String> {
            val direct = SYNONYMS.filter { group -> group.any { matches(stem, it) } }
            if (direct.isNotEmpty()) return direct.flatten()
            // German joins words: "Zylinderkopfdichtung". The longest part that is known decides.
            val part = SYNONYMS.flatten().filter { it.length >= 5 && it in stem }.maxByOrNull { it.length } ?: return emptyList()
            return SYNONYMS.first { part in it }.toList()
        }

        /** A stem that ends with a dot only stands for that whole word, because it is short or starts other words. */
        private val String.isWhole get() = endsWith('.')

        private fun String.hits(word: String) = if (isWhole) length == word.length + 1 && startsWith(word) else word.startsWith(this)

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
            stem == synonym || (!stem.isWhole && !synonym.isWhole && minOf(stem.length, synonym.length) >= 4 && abs(stem.length - synonym.length) <= 2 &&
                (stem.startsWith(synonym) || synonym.startsWith(stem)))

        private val ENDINGS = listOf("ements", "ement", "ments", "ment", "ings", "ing", "ers", "er", "ed", "es", "s", "e")

        /** Words that say nothing about which page is wanted: English, French, Spanish, Italian, German. */
        private val IGNORED = (
            "the and for with what which when where why how does did can could should would you your this that these those from " +
                "into are was were have has had not but its about need want tell show give please help car cars vehicle own " +
                "make get use using work way best change changing replace replacing repair repairing fix fixing remove " +
                "removing install check checking picture pictures photo image diagram drawing schematic manual page " +
                "pourquoi perche warum wieso les des une est sont dans pour avec sur que qui quoi quel quelle quels quelles comment quand mon mes son ses " +
                "votre vos cette ces faire fait dois doit peut puis faut voiture vehicule changer remplacer reparer verifier " +
                "montrer montre moi image schema dessin manuel aux par pas plus " +
                "los las una uno del con para por como cual cuales cuando donde mis sus este esta estos estas ser son hay hacer " +
                "hago debo debe puedo puede coche auto vehiculo cambiar cambio reemplazar sustituir reparar revisar comprobar " +
                "mostrar muestra esquema dibujo foto imagen " +
                "gli dei della delle dello degli dell nel nella con per come quale quali quando dove mia mio miei sono essere " +
                "fare devo deve posso puo macchina veicolo cambiare sostituire riparare controllare verificare mostra " +
                "disegno immagine manuale " +
                "der die das den dem des ein eine einen einem einer und oder fur mit von vom zum zur wie was wann welche " +
                "welcher welches mein meine meinen meinem ist sind muss kann soll ich man wird werden wagen fahrzeug " +
                "wechseln wechsle tauschen ersetzen reparieren prufen zeig zeige bild zeichnung handbuch seite"
            ).split(" ").toSet() - "cambio"

        /**
         * Stems that mean the same, without accents: English, French, Spanish, Italian, German. A dot marks a word that
         * must match as a whole.
         */
        private val SYNONYMS = listOf(
            "oil huile aceite olio ol. oel motorol getriebeol olwechsel olstand olfilter",
            "brake frein freno freni brems",
            "bleed purg sangrad sangrar spurg spurgar entluft",
            "fluid liquide liquido flussigkeit bremsflussigkeit",
            "engine motor moteur",
            "gearbox transmission boite caja transmision cambio trasmissione getriebe",
            "clutch embrayage embrague frizione kupplung",
            "wheel roue rueda ruota ruote rad. rader. felge",
            "tyre tire pneu neumatico gomme. gomma. reifen",
            "steer direction direccion sterzo lenkung",
            "suspension sospension aufhangung radaufhangung fahrwerk",
            "spring ressort muelle molla molle feder",
            "damper shock amortisseur amortiguador ammortizzator stossdampfer stoßdampfer",
            "coolant antifreeze refroidiss refrigerante anticongelante antigelo raffreddament kuhlmittel kuhlwasser kuhlflussigkeit frostschutz",
            "radiator radiateur radiador radiatore kuhler",
            "pump pompe pompa bomba wasserpump benzinpump kraftstoffpump olpump",
            "fuel petrol gasoline essence carburant gasolina combustible benzina carburante benzin kraftstoff",
            "carburettor carburetor carburateur carburador carburatore vergaser",
            "ignition allumage encendido accension zundung zundzeitpunkt",
            "spark bougie bujia candela candele zundkerz",
            "plug bougie bujia candela candele zundkerz",
            "distributor allumeur delco distribuidor distributore spinterogeno verteiler zundverteiler",
            "battery batterie accumulateur bateria batteria",
            "wiring wire electrical cabl cable electrique faisceau electric elettric impianto kabel verkabelung elektri schaltplan",
            "fuse fusible fusibile fusibili sicherung",
            "alternator alternateur alternador alternatore lichtmaschine",
            "generator dynamo dinamo lichtmaschine",
            "starter demarreur arranque avviamento motorino anlasser",
            "exhaust echappement escape. scarico marmitta auspuff",
            "valve soupape valvula valvola valvole ventile ventil. ventilspiel",
            "tappet culbuteur poussoir taque punterie stossel stoßel",
            "head culasse culata testata zylinderkopf",
            "gasket seal joint junta guarnizion dichtung",
            "belt courroie correa cinghia riemen keilriemen zahnriemen",
            "chain chaine cadena catena kette steuerkette",
            "filter filtre filtro filtri",
            "bearing roulement palier rodamiento cojinete cuscinett lager",
            "piston kolben",
            "crankshaft vilebrequin ciguenal kurbelwelle",
            "camshaft arbre came camme leva. levas nockenwelle",
            "pad plaquette pastilla pastiglia pastiglie bremsbelag",
            "disc disque disco dischi bremsscheibe",
            "drum tambour tambor tamburo tamburi trommel bremstrommel",
            "caliper etrier pinza pinze bremssattel",
            "hose durite flexible manguito manguera manicotto schlauch bremsschlauch",
            "light lamp phare faro. faros. fari. luces scheinwerfer licht",
            "door porte puerta porta. portiera tur. turen",
            "service maintenance entretien revision mantenimiento manutenzione tagliando wartung inspektion",
            "interval every periodic intervalle tous chaque cada intervalo ogni alle. jede",
            "mile kilomet km chilomet milla. millas miglia meile",
            "torque couple serrage apriete serraggio coppia. drehmoment anzugsmoment",
            "clearance gap jeu holgura gioco ventilspiel elektrodenabstand",
            "pressure pression presion druck reifendruck",
            "drain vidange vaciar vaciado svuotare svuotamento ablassen",
            "bolt screw nut vis. boulon ecrou tornillo perno tuerca vite. viti. bullon dado. dadi. schraub mutter radschraub radmutter",
            "front avant delanter anterior vorn. vorder",
            "rear arriere traser posterior hinten hinter",
            "window glass vitre glace ventanilla finestrino vetro fenster",
        ).map { it.split(" ").toSet() }

        private val WHOLE_WORDS = SYNONYMS.flatten().filter { it.endsWith('.') }.toSet()
    }
}

/** The useful part of a web page. */
data class WebPage(val title: String, val url: String, val excerpt: String)

/**
 * A drawing or photo from a web page.
 *
 * @param source the number the answer uses to cite the web page
 */
class WebPicture(val caption: String, val pageUrl: String, val jpeg: ByteArray, val source: Int = 0)
