package com.foldreader.app.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.TtsEngine
import com.foldreader.app.domain.model.TtsSleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

data class TtsPlaybackState(
    val isBarVisible: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val currentChunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val sleepTimer: TtsSleepTimer = TtsSleepTimer.OFF,
    val remainingSleepSeconds: Int = 0,
    val statusMessage: String? = null
)

/**
 * Manages story read-aloud playback using Gemini 3.8 TTS (WAV via MediaPlayer + PlaybackParams
 * with parallel next-chunk prefetch) or offline Android TextToSpeech fallback.
 */
class StoryTtsPlayer(
    private val context: Context,
    val geminiClient: GeminiTtsClient = GeminiTtsClient(context),
    private val onChapterFinished: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    private var chunks: List<String> = emptyList()
    private var currentPrefs: ReadingPreferences = ReadingPreferences()
    private var mediaPlayer: MediaPlayer? = null
    private var androidTts: TextToSpeech? = null
    private var androidTtsReady = false
    private var playJob: Job? = null
    private var prefetchJob: Deferred<Result<File>>? = null
    private var prefetchedChunkIndex: Int = -1
    private var sleepJob: Job? = null

    fun isActivelySpeaking(): Boolean = _state.value.isPlaying || _state.value.isLoading

    fun showBar() {
        _state.update { it.copy(isBarVisible = true) }
    }

    fun hideBar() {
        stop()
        _state.update { it.copy(isBarVisible = false, statusMessage = null) }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun setChapterChunks(newChunks: List<String>, startIndex: Int = 0, autoContinue: Boolean = false) {
        val safeIdx = startIndex.coerceIn(0, (newChunks.size - 1).coerceAtLeast(0))
        chunks = newChunks
        cancelPrefetch()
        _state.update {
            it.copy(
                currentChunkIndex = safeIdx,
                totalChunks = newChunks.size
            )
        }
        if (autoContinue && newChunks.isNotEmpty()) {
            startFrom(safeIdx, currentPrefs)
        }
    }

    fun togglePlayPause(prefs: ReadingPreferences) {
        currentPrefs = prefs
        val cur = _state.value
        if (cur.isPlaying || cur.isLoading) {
            pause()
        } else {
            if (chunks.isEmpty()) {
                _state.update { it.copy(isBarVisible = true, statusMessage = "Chương này không có văn bản để đọc.") }
                return
            }
            startFrom(cur.currentChunkIndex.coerceIn(0, chunks.lastIndex), prefs)
        }
    }

    fun updatePreferences(prefs: ReadingPreferences) {
        val oldSpeed = currentPrefs.ttsSpeed
        currentPrefs = prefs
        if (oldSpeed != prefs.ttsSpeed) {
            applySpeedLive(prefs.ttsSpeed)
        }
    }

    fun setSleepTimer(timer: TtsSleepTimer) {
        sleepJob?.cancel()
        sleepJob = null
        when (timer) {
            TtsSleepTimer.OFF -> {
                _state.update { it.copy(sleepTimer = TtsSleepTimer.OFF, remainingSleepSeconds = 0) }
            }
            TtsSleepTimer.END_OF_CHAPTER -> {
                _state.update { it.copy(sleepTimer = TtsSleepTimer.END_OF_CHAPTER, remainingSleepSeconds = 0) }
            }
            else -> {
                val totalSeconds = (timer.minutes ?: 0) * 60
                _state.update { it.copy(sleepTimer = timer, remainingSleepSeconds = totalSeconds) }
                sleepJob = scope.launch {
                    var rem = totalSeconds
                    while (rem > 0) {
                        delay(1_000L)
                        rem--
                        _state.update { it.copy(remainingSleepSeconds = rem) }
                    }
                    pause()
                    _state.update {
                        it.copy(
                            sleepTimer = TtsSleepTimer.OFF,
                            remainingSleepSeconds = 0,
                            statusMessage = "Đã tự dừng đọc theo hẹn giờ ngủ."
                        )
                    }
                }
            }
        }
    }

    fun pause() {
        playJob?.cancel()
        playJob = null
        cancelPrefetch()
        runCatching { mediaPlayer?.pause() }
        runCatching { androidTts?.stop() }
        _state.update { it.copy(isPlaying = false, isLoading = false) }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        cancelPrefetch()
        releaseMediaPlayer()
        runCatching { androidTts?.stop() }
        _state.update { it.copy(isPlaying = false, isLoading = false) }
    }

    fun release() {
        stop()
        sleepJob?.cancel()
        runCatching { androidTts?.shutdown() }
        androidTts = null
        androidTtsReady = false
        scope.cancel()
    }

    private fun startFrom(chunkIndex: Int, prefs: ReadingPreferences) {
        currentPrefs = prefs
        if (chunks.isEmpty() || chunkIndex !in chunks.indices) return
        playJob?.cancel()
        _state.update {
            it.copy(
                isBarVisible = true,
                isLoading = true,
                isPlaying = false,
                currentChunkIndex = chunkIndex,
                totalChunks = chunks.size,
                statusMessage = null
            )
        }

        if (prefs.ttsEngine == TtsEngine.ANDROID_LOCAL) {
            playAndroidLocal(chunkIndex, prefs)
            return
        }

        val modelId = prefs.ttsEngine.modelId ?: "gemini-3.8-flash-tts"
        if (prefs.geminiApiKeys.isEmpty()) {
            _state.update {
                it.copy(
                    isLoading = false,
                    isPlaying = false,
                    statusMessage = "Chưa có Gemini API Key. Bấm biểu tượng bánh răng để gắn key hoặc chuyển sang Giọng máy (Offline)."
                )
            }
            return
        }

        playJob = scope.launch {
            val text = chunks[chunkIndex]
            val result = if (prefetchedChunkIndex == chunkIndex && prefetchJob != null) {
                val res = prefetchJob!!.await()
                prefetchJob = null
                prefetchedChunkIndex = -1
                res
            } else {
                cancelPrefetch()
                geminiClient.synthesizeToWavFile(
                    apiKeys = prefs.geminiApiKeys,
                    modelId = modelId,
                    voiceName = prefs.ttsVoice,
                    stylePrompt = prefs.ttsStyle,
                    text = text
                )
            }

            result.onSuccess { wavFile ->
                playWavFile(wavFile, chunkIndex, prefs)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        isPlaying = false,
                        statusMessage = err.message ?: "Lỗi gọi Gemini TTS"
                    )
                }
            }
        }
    }

    private fun playWavFile(wavFile: File, chunkIndex: Int, prefs: ReadingPreferences) {
        releaseMediaPlayer()
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setOnCompletionListener {
                advanceAfterChunk(chunkIndex)
            }
            setOnErrorListener { _, _, _ ->
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isLoading = false,
                        statusMessage = "Không phát được tệp âm thanh."
                    )
                }
                true
            }
        }
        mediaPlayer = player

        runCatching {
            player.setDataSource(wavFile.absolutePath)
            player.prepare()
            player.start()
            applySpeedLive(prefs.ttsSpeed)
            _state.update {
                it.copy(
                    isLoading = false,
                    isPlaying = true,
                    currentChunkIndex = chunkIndex,
                    statusMessage = null
                )
            }
            prefetchNextChunk(chunkIndex + 1, prefs)
        }.onFailure { err ->
            releaseMediaPlayer()
            _state.update {
                it.copy(
                    isLoading = false,
                    isPlaying = false,
                    statusMessage = "Lỗi phát âm thanh: ${err.message}"
                )
            }
        }
    }

    private fun prefetchNextChunk(nextIndex: Int, prefs: ReadingPreferences) {
        val modelId = prefs.ttsEngine.modelId ?: return
        if (nextIndex !in chunks.indices || prefs.geminiApiKeys.isEmpty()) return
        cancelPrefetch()
        prefetchedChunkIndex = nextIndex
        prefetchJob = scope.async {
            geminiClient.synthesizeToWavFile(
                apiKeys = prefs.geminiApiKeys,
                modelId = modelId,
                voiceName = prefs.ttsVoice,
                stylePrompt = prefs.ttsStyle,
                text = chunks[nextIndex]
            )
        }
    }

    private fun playAndroidLocal(chunkIndex: Int, prefs: ReadingPreferences) {
        if (androidTts == null) {
            androidTts = TextToSpeech(context.applicationContext) { status ->
                androidTtsReady = (status == TextToSpeech.SUCCESS)
                if (androidTtsReady) {
                    val vi = Locale("vi", "VN")
                    val res = androidTts?.setLanguage(vi)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        androidTts?.setLanguage(Locale.getDefault())
                    }
                    androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            val idx = utteranceId?.toIntOrNull() ?: return
                            scope.launch { advanceAfterChunk(idx) }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            scope.launch {
                                _state.update {
                                    it.copy(isPlaying = false, isLoading = false, statusMessage = "Lỗi đọc giọng máy.")
                                }
                            }
                        }
                    })
                    scope.launch { speakWithAndroidTts(chunkIndex, prefs.ttsSpeed) }
                } else {
                    scope.launch {
                        _state.update {
                            it.copy(isPlaying = false, isLoading = false, statusMessage = "Thiết bị không sẵn sàng TTS.")
                        }
                    }
                }
            }
            return
        }
        if (androidTtsReady) {
            speakWithAndroidTts(chunkIndex, prefs.ttsSpeed)
        }
    }

    private fun speakWithAndroidTts(chunkIndex: Int, speed: Float) {
        val text = chunks.getOrNull(chunkIndex) ?: return
        val engine = androidTts ?: return
        engine.setSpeechRate(speed.coerceIn(0.75f, 2.0f))
        val rc = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, chunkIndex.toString())
        if (rc == TextToSpeech.SUCCESS) {
            _state.update {
                it.copy(isLoading = false, isPlaying = true, currentChunkIndex = chunkIndex, statusMessage = null)
            }
        } else {
            _state.update {
                it.copy(isLoading = false, isPlaying = false, statusMessage = "Không thể khởi chạy giọng đọc máy.")
            }
        }
    }

    private fun advanceAfterChunk(finishedIndex: Int) {
        val next = finishedIndex + 1
        if (next in chunks.indices) {
            startFrom(next, currentPrefs)
        } else {
            if (_state.value.sleepTimer == TtsSleepTimer.END_OF_CHAPTER) {
                stop()
                _state.update {
                    it.copy(
                        sleepTimer = TtsSleepTimer.OFF,
                        remainingSleepSeconds = 0,
                        statusMessage = "Đã dừng khi hết chương theo hẹn giờ ngủ."
                    )
                }
            } else {
                _state.update { it.copy(isPlaying = false, isLoading = false) }
                onChapterFinished()
            }
        }
    }

    private fun applySpeedLive(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 2.0f)
        val mp = mediaPlayer
        if (mp != null && _state.value.isPlaying) {
            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(clamped) }
        }
        androidTts?.setSpeechRate(clamped)
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchedChunkIndex = -1
    }

    private fun releaseMediaPlayer() {
        mediaPlayer?.let {
            runCatching { if (it.isPlaying) it.stop() }
            runCatching { it.release() }
        }
        mediaPlayer = null
    }
}
