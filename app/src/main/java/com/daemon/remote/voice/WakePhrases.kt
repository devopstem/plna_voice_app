package com.daemon.remote.voice

/**
 * Локальное «разбуди Daemon» по русской/латинской фразе из STT.
 * После wake-слова остаток строки — команда skill; иначе ждём следующую фразу.
 */
object WakePhrases {
    val DEFAULT = listOf(
        "деймон",
        "демон",
        "daemon",
        "эй деймон",
        "ок деймон",
        "слушай деймон",
        "привет деймон",
        "хей деймон",
        "hey daemon",
        "ok daemon",
    )

    data class Match(
        val woke: Boolean,
        /** Текст команды без wake-фразы; пусто = только wake. */
        val command: String,
    )

    fun normalize(raw: String): String =
        raw.lowercase()
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun match(transcript: String, phrases: List<String> = DEFAULT): Match {
        val text = normalize(transcript)
        if (text.isEmpty()) return Match(woke = false, command = "")

        val sorted = phrases
            .map { normalize(it) }
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }

        for (phrase in sorted) {
            if (text == phrase) {
                return Match(woke = true, command = "")
            }
            val idx = text.indexOf(phrase)
            if (idx >= 0) {
                val before = text.substring(0, idx).trim()
                val after = text.substring(idx + phrase.length).trim()
                // «деймон открой браузер» или «открой браузер деймон»
                val command = listOf(before, after)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                    .trim()
                return Match(woke = true, command = command)
            }
        }
        return Match(woke = false, command = "")
    }
}
