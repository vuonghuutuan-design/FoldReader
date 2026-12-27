package com.foldreader.app.translate

import com.foldreader.app.domain.model.TranslationEngine
import com.foldreader.app.domain.model.TranslationSourceLang
import com.foldreader.app.tts.GeminiApiKeyPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Dual-engine Vietnamese book translator supporting:
 * 1) Google Cloud Translation API v2 (`translation.googleapis.com/language/translate/v2`) using a user-supplied Google Cloud API Key.
 * 2) Google Gemini AI (`gemini-4-hydrogen` via `/v1beta/interactions`) reusing the rotating Gemini API Key pool for literary prose.
 *
 * Pure Kotlin + `HttpURLConnection` (zero heavy Google Cloud / Play Services SDK dependencies).
 */
object BookTranslationClient {

    private const val GOOGLE_TRANSLATE_V2_ENDPOINT = "https://translation.googleapis.com/language/translate/v2"
    private const val GEMINI_INTERACTIONS_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private const val GEMINI_MODEL_ID = "gemini-4-hydrogen"

    private const val MAX_GOOGLE_BATCH_ITEMS = 25
    private const val MAX_GOOGLE_BATCH_CHARS = 4500
    private const val MAX_GEMINI_BATCH_ITEMS = 10
    private const val MAX_GEMINI_BATCH_CHARS = 3600

    /**
     * Stable SHA-256 prefix hash used as cache key in Room (`translation_cache`).
     * Normalizes whitespace so reflow/joining variations match cleanly.
     */
    fun computeSourceHash(text: String): String {
        val normalized = text.trim().replace(Regex("\\s+"), " ")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (i in 0 until 16) {
            sb.append(String.format("%02x", digest[i]))
        }
        return sb.toString()
    }

    /**
     * Translates a list of distinct paragraphs/headings to Vietnamese (`vi`).
     * Returns map of `sourceHash -> vietnameseTranslation`.
     */
    suspend fun translateParagraphsToVietnamese(
        paragraphs: List<String>,
        engine: TranslationEngine,
        googleTranslateApiKey: String,
        geminiApiKeys: List<String>,
        sourceLang: TranslationSourceLang = TranslationSourceLang.AUTO,
        bookTitle: String = "",
        chapterTitle: String = ""
    ): Result<Map<String, String>> = withContext(Dispatchers.IO) {
        val uniqueItems = linkedMapOf<String, String>()
        for (raw in paragraphs) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val hash = computeSourceHash(clean)
            uniqueItems.putIfAbsent(hash, clean)
        }
        if (uniqueItems.isEmpty()) {
            return@withContext Result.success(emptyMap())
        }

        val entries = uniqueItems.entries.toList()
        when (engine) {
            TranslationEngine.GOOGLE_CLOUD -> {
                val key = googleTranslateApiKey.trim()
                if (key.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Chưa khai báo Google Cloud Translation API Key. Bấm biểu tượng Dịch (G) để nhập API Key hoặc chuyển sang Gemini AI."
                        )
                    )
                }
                runCatching {
                    val result = linkedMapOf<String, String>()
                    val batches = partitionBatches(entries, MAX_GOOGLE_BATCH_ITEMS, MAX_GOOGLE_BATCH_CHARS)
                    for (batch in batches) {
                        val translatedList = callGoogleTranslateV2(
                            apiKey = key,
                            texts = batch.map { it.value },
                            sourceLangCode = sourceLang.code
                        )
                        for (i in batch.indices) {
                            val vi = translatedList.getOrNull(i)?.trim().orEmpty()
                            if (vi.isNotEmpty()) {
                                result[batch[i].key] = vi
                            }
                        }
                    }
                    result
                }
            }

            TranslationEngine.GEMINI_AI -> {
                val orderedKeys = GeminiApiKeyPool.orderedKeys(geminiApiKeys)
                if (orderedKeys.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Chưa có Gemini API Key. Hãy khai báo Gemini API Key trong cài đặt Dịch hoặc cài đặt Gemini TTS."
                        )
                    )
                }
                runCatching {
                    val result = linkedMapOf<String, String>()
                    val batches = partitionBatches(entries, MAX_GEMINI_BATCH_ITEMS, MAX_GEMINI_BATCH_CHARS)
                    for (batch in batches) {
                        val translatedMap = callGeminiBatchWithRotation(
                            apiKeys = geminiApiKeys,
                            texts = batch.map { it.value },
                            sourceLang = sourceLang,
                            bookTitle = bookTitle,
                            chapterTitle = chapterTitle
                        )
                        for (i in batch.indices) {
                            val vi = translatedMap[i]?.trim().orEmpty()
                            if (vi.isNotEmpty()) {
                                result[batch[i].key] = vi
                            }
                        }
                    }
                    result
                }
            }
        }
    }

    suspend fun translateSingleText(
        text: String,
        engine: TranslationEngine,
        googleTranslateApiKey: String,
        geminiApiKeys: List<String>,
        sourceLang: TranslationSourceLang = TranslationSourceLang.AUTO,
        bookTitle: String = "",
        chapterTitle: String = ""
    ): Result<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return Result.success("")
        val hash = computeSourceHash(clean)
        return translateParagraphsToVietnamese(
            paragraphs = listOf(clean),
            engine = engine,
            googleTranslateApiKey = googleTranslateApiKey,
            geminiApiKeys = geminiApiKeys,
            sourceLang = sourceLang,
            bookTitle = bookTitle,
            chapterTitle = chapterTitle
        ).mapCatching { map ->
            map[hash]?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Không nhận được bản dịch tiếng Việt.")
        }
    }

    suspend fun testGoogleTranslateApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Hãy nhập Google Cloud API Key trước khi kiểm tra."))
        }
        runCatching {
            val translated = callGoogleTranslateV2(
                apiKey = clean,
                texts = listOf("Hello world, reading books is wonderful."),
                sourceLangCode = "en"
            ).firstOrNull().orEmpty()
            if (translated.isBlank()) {
                throw IllegalStateException("API trả về rỗng.")
            }
            "Kết nối Google Cloud Translation thành công: \"$translated\""
        }
    }

    internal fun partitionBatches(
        items: List<Map.Entry<String, String>>,
        maxCount: Int,
        maxChars: Int
    ): List<List<Map.Entry<String, String>>> {
        val batches = mutableListOf<List<Map.Entry<String, String>>>()
        var current = mutableListOf<Map.Entry<String, String>>()
        var charSum = 0

        for (item in items) {
            val len = item.value.length
            if (current.isNotEmpty() && (current.size >= maxCount || charSum + len > maxChars)) {
                batches += current
                current = mutableListOf()
                charSum = 0
            }
            current += item
            charSum += len
        }
        if (current.isNotEmpty()) {
            batches += current
        }
        return batches
    }

    private fun callGoogleTranslateV2(
        apiKey: String,
        texts: List<String>,
        sourceLangCode: String?
    ): List<String> {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "$GOOGLE_TRANSLATE_V2_ENDPOINT?key=$encodedKey"
        val payload = JSONObject().apply {
            put("q", JSONArray().apply { texts.forEach { put(it) } })
            put("target", "vi")
            put("format", "text")
            if (!sourceLangCode.isNullOrBlank()) {
                put("source", sourceLangCode)
            }
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }

        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val apiMsg = extractGoogleApiError(body)
                val friendly = when (code) {
                    400 -> "Google Translate API Key không hợp lệ hoặc sai tham số ($apiMsg)."
                    403 -> "Google Cloud Translation API chưa được bật hoặc Key bị chặn quyền ($apiMsg)."
                    429 -> "Google Cloud Translation vượt hạn mức tạm thời (HTTP 429)."
                    else -> "Lỗi Google Cloud Translation (HTTP $code): $apiMsg"
                }
                throw IllegalStateException(friendly)
            }

            return parseGoogleTranslateV2Response(body)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseGoogleTranslateV2Response(jsonBody: String): List<String> {
        if (!jsonBody.contains("\"translations\"")) {
            throw IllegalStateException("Phản hồi Google Translate thiếu trường translations.")
        }
        val rawValues = extractJsonStringFieldValues(jsonBody, "translatedText")
        return rawValues.map { unescapeBasicHtmlEntities(it) }
    }

    private fun callGeminiBatchWithRotation(
        apiKeys: List<String>,
        texts: List<String>,
        sourceLang: TranslationSourceLang,
        bookTitle: String,
        chapterTitle: String
    ): Map<Int, String> {
        val orderedKeys = GeminiApiKeyPool.orderedKeys(apiKeys)
        var lastError: Throwable? = null

        for (key in orderedKeys) {
            try {
                return callGeminiTranslateBatch(
                    apiKey = key,
                    texts = texts,
                    sourceLang = sourceLang,
                    bookTitle = bookTitle,
                    chapterTitle = chapterTitle
                )
            } catch (e: HttpCodeException) {
                lastError = e
                when (e.code) {
                    429 -> {
                        GeminiApiKeyPool.markRateLimited(key)
                        continue
                    }
                    401, 403 -> {
                        GeminiApiKeyPool.markRejected(key)
                        continue
                    }
                    else -> throw e
                }
            }
        }

        throw (lastError ?: IllegalStateException("Tất cả Gemini API Key đều đang bận hoặc không hợp lệ."))
    }

    private fun callGeminiTranslateBatch(
        apiKey: String,
        texts: List<String>,
        sourceLang: TranslationSourceLang,
        bookTitle: String,
        chapterTitle: String
    ): Map<Int, String> {
        val systemInstruction = buildString {
            append("Bạn là dịch giả văn học chuyên nghiệp sang tiếng Việt cho ứng dụng đọc sách FoldReader. ")
            append("Hãy dịch tự nhiên, chuẩn ngữ cảnh, giữ nguyên sắc thái văn phong và tên riêng hợp lý. ")
            if (bookTitle.isNotBlank()) {
                append("Sách đang đọc: \"$bookTitle\"")
                if (chapterTitle.isNotBlank()) append(" · Chương: \"$chapterTitle\"")
                append(". ")
            }
            if (sourceLang != TranslationSourceLang.AUTO) {
                append("Ngôn ngữ nguồn: ${sourceLang.label}. ")
            }
            append("QUAN TRỌNG: Chỉ trả về đúng một mảng JSON gồm các chuỗi tiếng Việt theo ĐÚNG THỨ TỰ và ĐÚNG SỐ LƯỢNG đoạn đầu vào, ví dụ: [\"Đoạn dịch 1\", \"Đoạn dịch 2\"]. Không thêm lời giải thích hay markdown thừa.")
        }

        val inputJson = JSONArray().apply {
            texts.forEach { put(it) }
        }.toString()

        val payload = JSONObject().apply {
            put("model", GEMINI_MODEL_ID)
            put("system_instruction", systemInstruction)
            put("input", "Dịch ${texts.size} đoạn sau sang tiếng Việt và trả về mảng JSON đúng ${texts.size} phần tử:\n$inputJson")
            put("generation_config", JSONObject().apply {
                put("temperature", 0.25)
            })
        }

        val conn = (URL(GEMINI_INTERACTIONS_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 45_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                throw HttpCodeException(code, "Lỗi Gemini AI (HTTP $code): ${extractGoogleApiError(body)}")
            }

            val rawText = extractGeminiInteractionText(body)
            return parseGeminiTranslatedArray(rawText, expectedSize = texts.size)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseGeminiTranslatedArray(rawOutput: String, expectedSize: Int): Map<Int, String> {
        val cleaned = rawOutput.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val startBracket = cleaned.indexOf('[')
        val endBracket = cleaned.lastIndexOf(']')
        if (startBracket >= 0 && endBracket > startBracket) {
            val candidate = cleaned.substring(startBracket, endBracket + 1)
            val parsed = parseJsonStringArray(candidate)
            if (parsed != null && parsed.isNotEmpty()) {
                val map = linkedMapOf<Int, String>()
                val limit = minOf(parsed.size, expectedSize)
                for (i in 0 until limit) {
                    val item = parsed[i].trim()
                    if (item.isNotEmpty()) map[i] = item
                }
                if (map.isNotEmpty()) return map
            }
        }

        // Fallback if single paragraph requested and model returned plain Vietnamese text
        if (expectedSize == 1 && cleaned.isNotEmpty()) {
            return mapOf(0 to cleaned)
        }

        // Line-based numbered fallback e.g. "[0] ..." or "1. ..."
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size == expectedSize) {
            val map = linkedMapOf<Int, String>()
            lines.forEachIndexed { idx, line ->
                val stripped = line.replace(Regex("^(\\[\\d+]|\\d+[.)])\\s*"), "").trim()
                if (stripped.isNotEmpty()) map[idx] = stripped
            }
            if (map.isNotEmpty()) return map
        }

        throw IllegalStateException("Gemini trả về định dạng dịch chưa khớp ($expectedSize đoạn). Hãy thử lại.")
    }

    private fun parseJsonStringArray(json: String): List<String>? {
        var i = 0
        val n = json.length
        while (i < n && json[i].isWhitespace()) i++
        if (i >= n || json[i] != '[') return null
        i++

        val result = mutableListOf<String>()
        while (i < n) {
            while (i < n && json[i].isWhitespace()) i++
            if (i >= n) return null
            if (json[i] == ']') return result
            if (json[i] != '"') return null
            val (str, nextIdx) = readJsonStringAt(json, i) ?: return null
            result += str
            i = nextIdx
            while (i < n && json[i].isWhitespace()) i++
            if (i < n && json[i] == ',') {
                i++
            } else if (i < n && json[i] == ']') {
                return result
            } else {
                return null
            }
        }
        return null
    }

    private fun extractJsonStringFieldValues(json: String, fieldName: String): List<String> {
        val values = mutableListOf<String>()
        var i = 0
        val n = json.length
        while (i < n) {
            if (json[i] == '"') {
                val parsed = readJsonStringAt(json, i) ?: break
                val key = parsed.first
                i = parsed.second
                var j = i
                while (j < n && json[j].isWhitespace()) j++
                if (j < n && json[j] == ':') {
                    j++
                    while (j < n && json[j].isWhitespace()) j++
                    if (key == fieldName && j < n && json[j] == '"') {
                        val valParsed = readJsonStringAt(json, j) ?: break
                        values += valParsed.first
                        i = valParsed.second
                    }
                }
            } else {
                i++
            }
        }
        return values
    }

    private fun readJsonStringAt(json: String, openQuoteIdx: Int): Pair<String, Int>? {
        val n = json.length
        if (openQuoteIdx >= n || json[openQuoteIdx] != '"') return null
        val sb = StringBuilder()
        var i = openQuoteIdx + 1
        while (i < n) {
            val c = json[i]
            when {
                c == '"' -> return sb.toString() to (i + 1)
                c == '\\' -> {
                    i++
                    if (i >= n) return null
                    when (val esc = json[i]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 >= n) return null
                            val hex = json.substring(i + 1, i + 5)
                            val code = hex.toIntOrNull(16) ?: return null
                            sb.append(code.toChar())
                            i += 4
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
            i++
        }
        return null
    }

    private fun extractGeminiInteractionText(rawJson: String): String {
        val root = JSONObject(rawJson)
        val outputs = root.optJSONArray("outputs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until outputs.length()) {
            val item = outputs.optJSONObject(i) ?: continue
            if (item.optString("type") == "text") {
                val txt = item.optString("text")
                if (txt.isNotBlank()) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append(txt.trim())
                }
            }
        }
        return sb.toString().trim()
    }

    private fun extractGoogleApiError(raw: String): String {
        return runCatching {
            val root = JSONObject(raw)
            root.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: raw.take(180)
        }.getOrDefault(raw.take(180))
    }

    internal fun unescapeBasicHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var out = input
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")

        // Numeric HTML entities like &#8217; or &#x2019;
        out = Regex("&#(x?[0-9a-fA-F]+);").replace(out) { m ->
            val code = m.groupValues[1]
            val cp = if (code.startsWith("x", ignoreCase = true)) {
                code.drop(1).toIntOrNull(16)
            } else {
                code.toIntOrNull(10)
            }
            if (cp != null && Character.isValidCodePoint(cp)) {
                String(Character.toChars(cp))
            } else {
                m.value
            }
        }
        return out
    }

    private class HttpCodeException(val code: Int, message: String) : Exception(message)
}
