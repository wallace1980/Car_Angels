package com.carangels.app.data

/** Gives German words their umlauts back when they were typed on a keyboard without them: "Motoroel" is "Motoröl". */
object Umlauts {
    /** Only parts of words of the trade, because "neue" and "Steuer" are right as they are. */
    private val PARTS = listOf(
        "oel" to "öl", "kuehl" to "kühl", "fluessig" to "flüssig", "zuend" to "zünd", "pruef" to "prüf", "entlueft" to "entlüft", "luefter" to "lüfter", "daempf" to "dämpf", "loese" to "löse", "rueck" to "rück",
        "duese" to "düse", "kruemm" to "krümm", "buerst" to "bürst", "schluess" to "schlüss", "traeg" to "träg", "raeder" to "räder", "ueber" to "über", "oeffn" to "öffn", "schlaeuch" to "schläuch",
        "gehaeus" to "gehäus", "saeule" to "säule", "getraenk" to "getränk", "waermetausch" to "wärmetausch", "fuell" to "füll", "moeglich" to "möglich", "fuer" to "für", "tuer" to "tür", "stoess" to "stöß", "kaelte" to "kälte",
    )
    private val ANY = Regex(PARTS.joinToString("|") { it.first }.let { "(?<!n)(?:$it)" }, RegexOption.IGNORE_CASE)
    private val BY_NAME = PARTS.toMap()

    fun restore(text: String): String = ANY.replace(text) { match -> BY_NAME.getValue(match.value.lowercase()).let { if (match.value[0].isUpperCase()) it.replaceFirstChar(Char::uppercase) else it } }
}
