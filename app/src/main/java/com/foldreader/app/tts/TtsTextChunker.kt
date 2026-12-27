package com.foldreader.app.tts

/**
 * Pure-Kotlin helpers for line unwrapping, TTS paragraph/sentence chunking, and API key handling.
 */
object TtsTextChunker {

    /**
     * Joins single hard line breaks inside old PRC/MOBI/AZW3/EPUB text while keeping true paragraph
     * breaks, dialogue starts, and sentence-ending line breaks intact.
     */
    fun joinBrokenLines(raw: String): String {
        if (!raw.contains('\n') && !raw.contains('\r')) return raw
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val lines = normalized.split('\n')
        if (lines.size <= 1) return normalized

        val out = StringBuilder(normalized.length)
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.isEmpty()) {
                if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
                continue
            }
            if (out.isEmpty() || out.endsWith("\n")) {
                out.append(line)
                continue
            }
            val prevChar = out.last()
            val firstChar = line.first()
            val looksLikeSentenceEnd = prevChar in ".!?…:;\"'”’»)"
            val looksLikeDialogueOrList = firstChar in "-–—•*" ||
                line.startsWith("\"") || line.startsWith("“")
            if (looksLikeSentenceEnd || looksLikeDialogueOrList) {
                out.append('\n').append(line)
            } else {
                out.append(' ').append(line)
            }
        }
        return out.toString()
    }

    /**
     * Chunks readable blocks into natural sentence-bounded segments suitable for Gemini 3.8 TTS
     * (fast first-byte latency, clean prefetching, and accurate pause/resume).
     */
    fun chunkTexts(
        blocks: List<String>,
        maxChunkChars: Int = 550
    ): List<String> {
        val safeMax = maxChunkChars.coerceIn(120, 1200)
        val result = mutableListOf<String>()
        val buffer = StringBuilder()

        fun flushBuffer() {
            val text = buffer.toString().trim()
            if (hasSpeakableContent(text)) {
                result += text
            }
            buffer.setLength(0)
        }

        for (rawBlock in blocks) {
            val cleaned = rawBlock.replace(WHITESPACE_REGEX, " ").trim()
            if (!hasSpeakableContent(cleaned)) continue

            if (cleaned.length > safeMax) {
                flushBuffer()
                result += splitLongParagraph(cleaned, safeMax)
                continue
            }

            if (buffer.isEmpty()) {
                buffer.append(cleaned)
            } else if (buffer.length + 1 + cleaned.length <= safeMax) {
                buffer.append('\n').append(cleaned)
            } else {
                flushBuffer()
                buffer.append(cleaned)
            }
        }
        flushBuffer()
        return result
    }

    private fun splitLongParagraph(text: String, maxChars: Int): List<String> {
        val sentences = SENTENCE_SPLIT_REGEX.split(text)
            .map { it.trim() }
            .filter { hasSpeakableContent(it) }
        if (sentences.isEmpty()) return listOf(text.take(maxChars))

        val out = mutableListOf<String>()
        val cur = StringBuilder()

        for (sentence in sentences) {
            if (sentence.length > maxChars) {
                if (cur.isNotEmpty()) {
                    out += cur.toString().trim()
                    cur.setLength(0)
                }
                out += splitByWords(sentence, maxChars)
                continue
            }
            if (cur.isEmpty()) {
                cur.append(sentence)
            } else if (cur.length + 1 + sentence.length <= maxChars) {
                cur.append(' ').append(sentence)
            } else {
                out += cur.toString().trim()
                cur.setLength(0)
                cur.append(sentence)
            }
        }
        if (cur.isNotEmpty()) {
            val tail = cur.toString().trim()
            if (hasSpeakableContent(tail)) out += tail
        }
        return out
    }

    private fun splitByWords(sentence: String, maxChars: Int): List<String> {
        val words = sentence.split(' ')
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        for (w in words) {
            if (w.isEmpty()) continue
            if (cur.isEmpty()) {
                cur.append(w)
            } else if (cur.length + 1 + w.length <= maxChars) {
                cur.append(' ').append(w)
            } else {
                out += cur.toString()
                cur.setLength(0)
                cur.append(w)
            }
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }

    fun hasSpeakableContent(text: String): Boolean = text.any { it.isLetterOrDigit() }

    fun parseApiKeys(raw: String): List<String> = raw
        .split('\n', '\r', ',', ';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    fun maskApiKey(key: String): String {
        val trimmed = key.trim()
        if (trimmed.length <= 10) return "•".repeat(trimmed.length.coerceAtLeast(4))
        return "${trimmed.take(5)}••••${trimmed.takeLast(4)}"
    }

    private val WHITESPACE_REGEX = Regex("[\\t \\u00A0]+")
    private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?…])\\s+")
}
