package com.foldreader.app.tts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AiLookupResult(
    val text: String,
    val interactionId: String?
)

/**
 * Lightweight REST client for Gemini 4 Hydrogen (`gemini-4-hydrogen`) reading comprehension,
 * vocabulary explanations, non-spoiler chapter summaries, and natural Vietnamese translation
 * inside the right-hand "Đọc - Ghi song song" panel.
 */
object GeminiLookupClient {

    private const val MODEL_ID = "gemini-4-hydrogen"

    suspend fun ask(
        apiKeys: List<String>,
        bookTitle: String,
        chapterTitle: String,
        excerpt: String,
        question: String,
        previousInteractionId: String? = null
    ): Result<AiLookupResult> = withContext(Dispatchers.IO) {
        val orderedKeys = GeminiApiKeyPool.orderedKeys(apiKeys)
        if (orderedKeys.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Chưa có Gemini API Key. Hãy gán key trong Cài đặt TTS hoặc Tra cứu AI.")
            )
        }

        val systemInstruction = buildString {
            append("Bạn là trợ lý đọc sách thông minh chạy trong ứng dụng FoldReader. ")
            append("Hãy trả lời bằng tiếng Việt ngắn gọn, rõ ràng, đúng trọng tâm và KHÔNG tiết lộ trước nội dung các chương sau. ")
            append("Sách đang đọc: \"$bookTitle\"")
            if (chapterTitle.isNotBlank()) append(" · Phần hiện tại: \"$chapterTitle\"")
            append(".")
        }

        val promptInput = buildString {
            if (excerpt.isNotBlank()) {
                append("Trích đoạn đang xem trên trang:\n\"\"\"\n")
                append(excerpt.take(2600))
                append("\n\"\"\"\n\n")
            }
            append("Yêu cầu của người đọc: ")
            append(question.trim())
        }

        var lastError: Throwable? = null
        for (apiKey in orderedKeys) {
            try {
                val res = executeRequest(
                    apiKey = apiKey,
                    systemInstruction = systemInstruction,
                    promptInput = promptInput,
                    previousInteractionId = previousInteractionId
                )
                return@withContext Result.success(res)
            } catch (e: HttpStatusException) {
                lastError = e
                when (e.code) {
                    429 -> {
                        GeminiApiKeyPool.markRateLimited(apiKey)
                        continue
                    }
                    401, 403 -> {
                        GeminiApiKeyPool.markRejected(apiKey)
                        continue
                    }
                    else -> return@withContext Result.failure(e)
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    IllegalStateException("Không kết nối được Gemini AI: ${e.message ?: "kiểm tra mạng"}")
                )
            }
        }

        Result.failure(
            lastError ?: IllegalStateException("Tất cả Gemini API Key đều đang giới hạn lượt hoặc không hợp lệ.")
        )
    }

    private fun executeRequest(
        apiKey: String,
        systemInstruction: String,
        promptInput: String,
        previousInteractionId: String?
    ): AiLookupResult {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/interactions")
        val payload = JSONObject().apply {
            put("model", MODEL_ID)
            put("system_instruction", systemInstruction)
            put("input", promptInput)
            if (!previousInteractionId.isNullOrBlank()) {
                put("previous_interaction_id", previousInteractionId)
            }
        }

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 45_000
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Api-Revision", "2026-05-20")
        }

        return try {
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw HttpStatusException(code, extractErrorMessage(body, code))
            }
            val root = JSONObject(body)
            val id = root.optString("id").takeIf { it.isNotBlank() }
            val text = extractOutputText(root)
            if (text.isBlank()) {
                throw IllegalStateException("Gemini không trả về nội dung văn bản.")
            }
            AiLookupResult(text = text, interactionId = id)
        } finally {
            conn.disconnect()
        }
    }

    private fun extractOutputText(root: JSONObject): String {
        val steps = root.optJSONArray("steps") ?: return root.optString("output_text").orEmpty()
        val parts = mutableListOf<String>()
        for (i in 0 until steps.length()) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") != "model_output") continue
            val content = step.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val item = content.optJSONObject(j) ?: continue
                if (item.optString("type") == "text") {
                    val t = item.optString("text")
                    if (t.isNotBlank()) parts += t
                }
            }
        }
        return parts.joinToString("\n").trim()
    }

    private fun extractErrorMessage(body: String, code: Int): String = runCatching {
        val obj = JSONObject(body)
        val msg = obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: obj.optString("message").takeIf { it.isNotBlank() }
            ?: body.take(160)
        "Gemini lỗi ($code): $msg"
    }.getOrDefault("Gemini lỗi HTTP $code")

    private class HttpStatusException(val code: Int, message: String) : Exception(message)
}
