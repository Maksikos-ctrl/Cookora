package com.cookora.domain.logic

enum class VoiceCommand { NEXT, PREVIOUS, REPEAT, START_TIMER, STOP_TIMER }

/** Matches short spoken phrases. Stems are used because Slavic languages inflect these words. */
object VoiceCommandParser {
    private val stems: Map<String, Map<VoiceCommand, List<String>>> = mapOf(
        "en" to stems("next|continue|forward", "previous|back", "repeat|again", "start timer|timer", "stop timer|cancel timer"),
        "sk" to stems("ďalej|ďalší|ďalšia|pokračuj", "späť|predchádz", "zopakuj|znova|ešte raz", "časovač", "zastav|zruš"),
        "cs" to stems("dál|další|pokračuj", "zpět|předchoz", "zopakuj|znovu|ještě jednou", "časovač|minutk", "zastav|zruš"),
        "ru" to stems("дальше|далее|следующ|вперёд|вперед", "назад|предыдущ", "повтор|ещё раз|еще раз", "таймер", "останов|отмен|стоп"),
        "uk" to stems("далі|наступн|вперед", "назад|попередн", "повтор|ще раз", "таймер", "зупин|скасу|стоп"),
        "pl" to stems("dalej|następn|kontynuuj", "wstecz|poprzedn|cofnij", "powtórz|jeszcze raz", "minutnik|timer", "zatrzymaj|anuluj"),
        "de" to stems("weiter|nächste", "zurück|vorherig", "wiederhol|nochmal", "timer", "stopp|abbrechen"),
        "fr" to stems("suivant|continue", "précédent|retour", "répète|encore", "minuteur|minuterie", "arrête|annule"),
        "es" to stems("siguiente|continúa|adelante", "anterior|atrás", "repite|otra vez", "temporizador", "para |detén|cancela"),
        "it" to stems("avanti|prossim|continua", "indietro|precedente", "ripeti|ancora", "timer", "ferma|annulla"),
        "pt" to stems("próxim|seguinte|continua", "anterior|voltar", "repete|repita|outra vez", "temporizador", "para |parar|cancela"),
        "hu" to stems("tovább|következő", "vissza|előző", "ismét|újra|még egyszer", "időzítő", "állítsd le|leállít|mégse"),
    )

    private fun stems(next: String, previous: String, repeat: String, start: String, stop: String) = mapOf(
        // Order matters: "stop timer" also contains "timer".
        VoiceCommand.STOP_TIMER to stop.split('|'),
        VoiceCommand.START_TIMER to start.split('|'),
        VoiceCommand.PREVIOUS to previous.split('|'),
        VoiceCommand.REPEAT to repeat.split('|'),
        VoiceCommand.NEXT to next.split('|'),
    )

    fun parse(phrase: String, languageTag: String): VoiceCommand? {
        val text = phrase.lowercase()
        val language = languageTag.substringBefore('-').lowercase()
        return listOfNotNull(stems[language], stems["en"].takeIf { language != "en" })
            .firstNotNullOfOrNull { commands ->
                commands.entries.firstOrNull { (_, words) -> words.any { it in text } }?.key
            }
    }
}
