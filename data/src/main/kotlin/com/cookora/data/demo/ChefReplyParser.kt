package com.cookora.data.demo

data class ChefReply(val text: String, val recipeIds: List<String>, val timerSeconds: Int?)

/** Pulls the [[timer:300]] and [[recipe:id]] markers out of an answer, also while it is still streaming. */
object ChefReplyParser {
    private val marker = Regex("""\[\[(timer|recipe):([A-Za-z0-9_-]+)]]""")
    private val unfinished = Regex("""\[(\[[^\[\]]*]?)?$""")

    fun parse(raw: String): ChefReply {
        val found = marker.findAll(raw).map { it.groupValues[1] to it.groupValues[2] }.toList()
        return ChefReply(
            text = raw.replace(marker, "").replace(unfinished, "").trim(),
            recipeIds = found.filter { it.first == "recipe" }.map { it.second }.distinct(),
            timerSeconds = found.firstNotNullOfOrNull { (type, value) ->
                value.toIntOrNull()?.takeIf { type == "timer" && it in 1..86_400 }
            },
        )
    }
}
