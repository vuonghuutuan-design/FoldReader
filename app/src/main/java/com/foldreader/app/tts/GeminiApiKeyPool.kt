package com.foldreader.app.tts

/**
 * Shared thread-safe API key rotation and HTTP 429/401/403 cooldown pool shared between
 * [GeminiTtsClient] (Gemini 3.8 TTS) and [GeminiLookupClient] (Gemini 4 Hydrogen reading assistant).
 */
object GeminiApiKeyPool {
    private val cooldownUntilMs = mutableMapOf<String, Long>()
    private var nextStartIndex = 0

    @Synchronized
    fun orderedKeys(keys: List<String>, nowMs: Long = System.currentTimeMillis()): List<String> {
        val clean = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return emptyList()
        val start = (nextStartIndex % clean.size).coerceAtLeast(0)
        val rotated = clean.indices.map { i -> clean[(start + i) % clean.size] }
        val ready = rotated.filter { (cooldownUntilMs[it] ?: 0L) <= nowMs }
        nextStartIndex = (start + 1) % clean.size
        return if (ready.isNotEmpty()) ready + rotated.filterNot { it in ready } else rotated
    }

    @Synchronized
    fun markRateLimited(apiKey: String, nowMs: Long = System.currentTimeMillis()) {
        cooldownUntilMs[apiKey.trim()] = nowMs + 60_000L
    }

    @Synchronized
    fun markRejected(apiKey: String, nowMs: Long = System.currentTimeMillis()) {
        cooldownUntilMs[apiKey.trim()] = nowMs + 300_000L
    }

    @Synchronized
    fun clearCooldown(apiKey: String) {
        cooldownUntilMs.remove(apiKey.trim())
    }
}
