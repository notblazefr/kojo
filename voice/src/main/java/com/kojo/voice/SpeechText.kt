package com.kojo.voice

/**
 * Converts assistant responses into clean speech text and splits long responses
 * into bounded chunks without dropping words.
 */
object SpeechText {
    fun prepare(source: String): String {
        var text = source
        text = text.replace(Regex("(?s)\\x60\\x60\\x60.*?\\x60\\x60\\x60"), " ")
        text = text.replace(Regex("(?s)~~~.*?~~~"), " ")
        text = text.replace(Regex("""!\[([^\]]*)\]\([^)]*\)"""), "$1")
        text = text.replace(Regex("""\[([^\]]+)\]\([^)]*\)"""), "$1")
        text = text.replace(Regex("""<https?://[^>]+>"""), " ")
        text = text.replace(Regex("""(?m)^\s{0,3}#{1,6}\s*"""), "")
        text = text.replace(Regex("""(?m)^\s*>\s?"""), "")
        text = text.replace(Regex("""(?m)^\s*[-*+]\s+"""), "")
        text = text.replace(Regex("""(?m)^\s*\d+[.)]\s+"""), "")
        text = text.replace(Regex("""(\*\*|__|~~|\x60|\*|_)"""), "")
        text = text.replace(Regex("""<[^>]+>"""), " ")
        return text.replace(Regex("""\s+"""), " ").trim()
    }

    fun chunks(source: String, maxChars: Int = 420): List<String> {
        require(maxChars > 0) { "maxChars must be positive" }
        val text = prepare(source)
        if (text.isBlank()) return emptyList()
        if (text.length <= maxChars) return listOf(text)

        val chunks = mutableListOf<String>()
        var current = StringBuilder()
        val sentences = text.split(Regex("""(?<=[.!?])\s+"""))
        for (sentence in sentences) {
            val candidateLength = if (current.isEmpty()) sentence.length else current.length + 1 + sentence.length
            if (candidateLength <= maxChars) {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
                continue
            }
            if (current.isNotEmpty()) {
                chunks += current.toString()
                current = StringBuilder()
            }
            if (sentence.length <= maxChars) {
                current.append(sentence)
                continue
            }
            for (word in sentence.split(Regex("""\s+"""))) {
                if (word.length > maxChars) {
                    if (current.isNotEmpty()) {
                        chunks += current.toString()
                        current = StringBuilder()
                    }
                    val pieces = word.chunked(maxChars)
                    chunks.addAll(pieces.dropLast(1))
                    current.append(pieces.last())
                } else {
                    val size = if (current.isEmpty()) word.length else current.length + 1 + word.length
                    if (size > maxChars && current.isNotEmpty()) {
                        chunks += current.toString()
                        current = StringBuilder()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(word)
                }
            }
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }
}
