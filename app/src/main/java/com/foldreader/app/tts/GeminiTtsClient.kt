package com.foldreader.app.tts

import android.content.Context
import android.util.Base64
import com.foldreader.app.domain.model.GeminiVoiceOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * REST client for Gemini 3.8 TTS using the Interactions API (`POST /v1beta/interactions`)
 * and Extended Voice Library (`GET /v1beta/voices`), built on standard [HttpURLConnection]
 * with zero extra network dependencies, multi-key rotation, and local WAV caching.
 */
class GeminiTtsClient(context: Context) {

    private val cacheDir = File(context.cacheDir, "tts_wav").apply { mkdirs() }

    sealed interface TtsError {
        data object NoApiKey : TtsError
        data class AllKeysExhausted(val message: String) : TtsError
        data class HttpError(val code: Int, val message: String) : TtsError
        data class NetworkError(val message: String) : TtsError
    }

    class TtsException(val error: TtsError, message: String) : Exception(message)

    suspend fun synthesizeToWavFile(
        apiKeys: List<String>,
        modelId: String,
        voiceName: String,
        stylePrompt: String,
        text: String
    ): Result<File> = withContext(Dispatchers.IO) {
        val orderedKeys = GeminiApiKeyPool.orderedKeys(apiKeys)
        if (orderedKeys.isEmpty()) {
            return@withContext Result.failure(
                TtsException(TtsError.NoApiKey, "Chưa có Gemini API Key. Hãy thêm key trong Cài đặt TTS.")
            )
        }

        val cacheFile = cacheFileFor(modelId, voiceName, stylePrompt, text)
        if (cacheFile.exists() && cacheFile.length() > 44L) {
            cacheFile.setLastModified(System.currentTimeMillis())
            return@withContext Result.success(cacheFile)
        }

        var lastError: TtsException? = null

        for (apiKey in orderedKeys) {
            try {
                val wavBytes = requestSpeechWav(
                    apiKey = apiKey,
                    modelId = modelId,
                    voiceName = voiceName,
                    stylePrompt = stylePrompt,
                    text = text
                )
                cacheFile.writeBytes(wavBytes)
                trimCache()
                return@withContext Result.success(cacheFile)
            } catch (e: TtsException) {
                lastError = e
                when (val err = e.error) {
                    is TtsError.HttpError -> {
                        if (err.code == 429) {
                            GeminiApiKeyPool.markRateLimited(apiKey)
                            continue
                        } else if (err.code == 401 || err.code == 403) {
                            GeminiApiKeyPool.markRejected(apiKey)
                            continue
                        } else {
                            return@withContext Result.failure(e)
                        }
                    }
                    else -> return@withContext Result.failure(e)
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    TtsException(
                        TtsError.NetworkError(e.message ?: "Lỗi kết nối mạng"),
                        "Không kết nối được Gemini API: ${e.message ?: "kiểm tra mạng"}"
                    )
                )
            }
        }

        Result.failure(
            lastError ?: TtsException(
                TtsError.AllKeysExhausted("Tất cả API key đều hết lượt hoặc không hợp lệ"),
                "Tất cả Gemini API Key đều đang giới hạn lượt hoặc không hợp lệ."
            )
        )
    }

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Key trống"))
        runCatching {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/voices?page_size=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("x-goog-api-key", clean)
            }
            try {
                val code = conn.responseCode
                val body = readBody(conn, code)
                if (code in 200..299) {
                    GeminiApiKeyPool.clearCooldown(clean)
                    "Kết nối thành công!"
                } else {
                    throw IllegalStateException("HTTP $code: ${extractErrorMessage(body)}")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun fetchVoices(apiKeys: List<String>): Result<List<GeminiVoiceOption>> =
        withContext(Dispatchers.IO) {
            val ordered = GeminiApiKeyPool.orderedKeys(apiKeys)
            if (ordered.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Hãy thêm Gemini API Key trước khi tải danh sách giọng."))
            }
            val apiKey = ordered.first()
            runCatching {
                val viVoices = queryVoicesEndpoint(apiKey, "language_code=vi-VN&page_size=60")
                val combined = if (viVoices.size >= 8) {
                    viVoices
                } else {
                    val audiobookVoices = queryVoicesEndpoint(apiKey, "context=Audiobook&page_size=60")
                    (viVoices + audiobookVoices + GeminiVoiceOption.PREBUILT_DEFAULTS)
                        .distinctBy { it.id }
                }
                if (combined.isEmpty()) GeminiVoiceOption.PREBUILT_DEFAULTS else combined
            }
        }

    private fun queryVoicesEndpoint(apiKey: String, query: String): List<GeminiVoiceOption> {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/voices?$query")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${extractErrorMessage(body)}")
            }
            parseVoicesJson(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun requestSpeechWav(
        apiKey: String,
        modelId: String,
        voiceName: String,
        stylePrompt: String,
        text: String
    ): ByteArray {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/interactions")
        val payload = JSONObject().apply {
            put("model", modelId)
            put("input", JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "user_input")
                    put("content", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", text)
                            if (stylePrompt.isNotBlank()) {
                                put("annotations", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("type", "speech_metadata")
                                        put("style", stylePrompt.trim())
                                    })
                                })
                            }
                        })
                    })
                })
            })
            put("response_format", JSONObject().apply {
                put("type", "audio")
            })
            put("generation_config", JSONObject().apply {
                put("speech_config", JSONArray().apply {
                    put(JSONObject().apply {
                        put("voice", voiceName.trim().ifEmpty { "Sulafat" })
                    })
                })
            })
        }

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 45_000
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val body = readBody(conn, code)
            if (code !in 200..299) {
                val msg = extractErrorMessage(body)
                throw TtsException(TtsError.HttpError(code, msg), "Gemini API lỗi ($code): $msg")
            }
            val base64Audio = extractAudioBase64(body)
                ?: throw TtsException(
                    TtsError.NetworkError("Không có dữ liệu âm thanh trong phản hồi"),
                    "Phản hồi Gemini không chứa âm thanh."
                )
            return Base64.decode(base64Audio, Base64.DEFAULT)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBody(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun extractErrorMessage(body: String): String = runCatching {
        val obj = JSONObject(body)
        obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: obj.optString("message").takeIf { it.isNotBlank() }
            ?: body.take(140)
    }.getOrDefault(body.take(140).ifBlank { "Lỗi không xác định" })

    private fun extractAudioBase64(body: String): String? {
        val root = JSONObject(body)
        val steps = root.optJSONArray("steps") ?: return null
        var lastAudio: String? = null
        for (i in 0 until steps.length()) {
            val step = steps.optJSONObject(i) ?: continue
            if (step.optString("type") != "model_output") continue
            val content = step.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val item = content.optJSONObject(j) ?: continue
                if (item.optString("type") == "audio") {
                    val data = item.optString("data")
                    if (data.isNotBlank()) lastAudio = data
                }
            }
        }
        return lastAudio
    }

    private fun parseVoicesJson(body: String): List<GeminiVoiceOption> {
        val root = JSONObject(body)
        val arr = root.optJSONArray("voices") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                val id = v.optString("id").ifBlank { v.optString("name").substringAfterLast('/') }
                if (id.isBlank()) continue
                val display = v.optString("display_name").ifBlank { id }
                val lang = v.optString("language_code")
                val desc = buildString {
                    val gender = v.optString("gender")
                    val pitch = v.optString("pitch")
                    val rawDesc = v.optString("description")
                    val meta = listOf(lang, gender, pitch).filter { it.isNotBlank() }.joinToString(" · ")
                    append(if (meta.isNotBlank()) meta else rawDesc)
                    if (meta.isNotBlank() && rawDesc.isNotBlank()) {
                        append(" — ")
                        append(rawDesc.take(40))
                    }
                }
                add(GeminiVoiceOption(id = id, displayName = display, description = desc))
            }
        }
    }

    private fun cacheFileFor(modelId: String, voice: String, style: String, text: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$modelId|$voice|$style|$text".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(28)
        return File(cacheDir, "$digest.wav")
    }

    private fun trimCache(maxFiles: Int = 24) {
        val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size > maxFiles) {
            files.drop(maxFiles).forEach { runCatching { it.delete() } }
        }
    }
}
