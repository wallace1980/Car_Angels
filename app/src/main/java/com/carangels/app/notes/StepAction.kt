package com.carangels.app.notes

import androidx.annotation.DrawableRes
import com.carangels.app.R

/**
 * What a step asks for, shown as a small picture beside it.
 *
 * The words are the beginnings of verbs in the five languages of the app. Looking them up is safer than asking a small
 * model for a category: a step without a known word simply gets the wrench.
 */
enum class StepAction(@DrawableRes val icon: Int, words: String) {
    LOOSEN(R.drawable.ic_rotate_left, "loosen|slacken|undo|unscrew|desserr|dévis|aflo[jx]|destorn|desatorn|allent|svit|lös|locker|abschraub"),
    TIGHTEN(R.drawable.ic_rotate_right, "tighten|torque|screw|serr|resserr|viss|apret|aprie|atorn|avvit|string|anzieh|festzieh|festschraub"),
    DRAIN(R.drawable.ic_water_drop, "drain|empty|bleed|vidang|vide[rz]|purg|dren|vací|vacia|scaric|svuot|spurg|ablass|ablas|entleer|entlüft"),
    FILL(R.drawable.ic_water_drop, "fill|refill|top up|pour|rempli|verse|rellen|llen|viert|riemp|rabbocc|versa|füll|auffüll|nachfüll|einfüll|gieß"),
    CLEAN(R.drawable.ic_cleaning_services, "clean|wipe|brush|degrease|nettoy|essuy|dégraiss|limpi|desengras|puli|sgrass|reinig|säuber|wisch|entfett"),
    LUBRICATE(R.drawable.ic_oil_barrel, "lubricat|grease|lubrifi|graiss|huile[rz]|engras|lubric|aceit|ingrass|schmier|fette|ölen"),
    MEASURE(R.drawable.ic_straighten, "measur|mesur|medi[rd]|mide|misur|mess"),
    CHECK(R.drawable.ic_visibility, "check|inspect|verif|look|test|examin|contrôl|vérif|inspect|revis|comprob|comprueb|control|esamin|ispezion|prüf|kontroll|überprüf"),
    LIFT(R.drawable.ic_car_repair, "lift|raise|jack|soulev|(?<!\\p{L}\\s)leve[rz]|elev|levant|sollev|alza|anheb|aufbock|heben"),
    ELECTRIC(R.drawable.ic_electric_bolt, "disconnect|connect|unplug|plug|débranch|branch|rebranch|descon|conect|scolleg|colleg|abklemm|anklemm|anschließ"),
    REPLACE(R.drawable.ic_swap_horiz, "replac|change|swap|remplac|reempl|sustit|cambi|sostitu|ersetz|austausch|wechsel|tausch"),
    WAIT(R.drawable.ic_hourglass_empty, "wait|let|allow|attend|laiss|esper|dej[ae]|aspett|lasci|warte|lass"),
    DRIVE(R.drawable.ic_directions_car, "drive|roule|conduc|guida|fahr|probefahr"),
    REMOVE(R.drawable.ic_output, "remov|take off|detach|pull|withdraw|tire[rz]|dépos|retir|enlev|démont|quit|desmont|extra|rimuov|togli|smont|estra|entfern|abnehm|ausbau|demont"),
    INSTALL(R.drawable.ic_input, "install|fit|refit|mount|insert|reassembl|put|place|slide|pose[rz]|repos|remont|mett|mont|insér|coloc|instal|pon|rimont|inseri|einbau|einsetz|setz|install"),
    OTHER(R.drawable.ic_build, ""),
    ;

    private val pattern = if (words.isEmpty()) null else Regex("(?<!\\p{L})(?:$words)", RegexOption.IGNORE_CASE)

    companion object {
        /** The action of the first known word, because an instruction starts with its verb. */
        fun of(step: String): StepAction =
            entries.mapNotNull { action -> action.pattern?.find(step)?.let { action to it.range.first } }.minByOrNull { it.second }?.first ?: OTHER
    }
}
