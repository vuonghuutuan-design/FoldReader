package com.foldreader.app.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.foldreader.app.data.preferences.ReadingPreferencesStore
import com.foldreader.app.data.repository.BookRepository
import com.foldreader.app.domain.model.Book
import com.foldreader.app.domain.model.BookContent
import com.foldreader.app.domain.model.Bookmark
import com.foldreader.app.domain.model.Highlight
import com.foldreader.app.domain.model.HighlightColor
import com.foldreader.app.domain.model.ReadingPreferences
import com.foldreader.app.domain.model.SearchResult
import com.foldreader.app.domain.model.TextReplacement
import com.foldreader.app.domain.model.TranslationDisplayMode
import com.foldreader.app.domain.model.TranslationEngine
import com.foldreader.app.translate.BookTranslationClient
import com.foldreader.app.translate.ChapterTranslationTransformer
import com.foldreader.app.tts.GeminiLookupClient
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TextSelection(
    val text: String,
    val progressInUnit: Float
)

data class AiLookupMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isError: Boolean = false
)

data class QuickTranslationPopupState(
    val sourceText: String,
    val progressInUnit: Float,
    val engineLabel: String,
    val translatedText: String? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

private data class WorkspaceState(
    val splitModeEnabled: Boolean = false,
    val activeWorkspaceTab: Int = 0, // 0 = Sổ tay, 1 = Tra cứu AI
    val notebookQuote: String = "",
    val aiMessages: List<AiLookupMessage> = emptyList(),
    val isAiLoading: Boolean = false,
    val lastInteractionId: String? = null
)

private data class TranslationStatusState(
    val isTranslating: Boolean = false,
    val statusMessage: String? = null,
    val cachedCount: Int = 0,
    val quickPopup: QuickTranslationPopupState? = null
)

data class ReaderUiState(
    val isLoading: Boolean = true,
    val book: Book? = null,
    val content: BookContent? = null,
    val currentUnitIndex: Int = 0,
    val progressInUnit: Float = 0f,
    val jumpSeq: Long = 0L,
    val bookmarks: List<Bookmark> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    val activeSelection: TextSelection? = null,
    val editingHighlight: Highlight? = null,
    val searchQuery: String = "",
    val searchResults: List<SearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val showChrome: Boolean = false,
    val error: String? = null,
    val textReplacements: List<TextReplacement> = emptyList(),
    val splitModeEnabled: Boolean = false,
    val activeWorkspaceTab: Int = 0,
    val notebookQuote: String = "",
    val aiMessages: List<AiLookupMessage> = emptyList(),
    val isAiLoading: Boolean = false,
    val chapterTranslations: Map<String, String> = emptyMap(),
    val isTranslating: Boolean = false,
    val translationStatusMessage: String? = null,
    val cachedTranslationCount: Int = 0,
    val quickTranslationPopup: QuickTranslationPopupState? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModel(
    private val bookId: String,
    private val repository: BookRepository,
    private val preferencesStore: ReadingPreferencesStore
) : ViewModel() {

    private val isLoading = MutableStateFlow(true)
    private val bookFlow = MutableStateFlow<Book?>(null)
    private val contentFlow = MutableStateFlow<BookContent?>(null)
    private val currentUnitIndex = MutableStateFlow(0)
    private val progressInUnit = MutableStateFlow(0f)
    private val jumpSeq = MutableStateFlow(0L)
    private val activeSelection = MutableStateFlow<TextSelection?>(null)
    private val editingHighlight = MutableStateFlow<Highlight?>(null)
    private val searchQuery = MutableStateFlow("")
    private val searchResults = MutableStateFlow<List<SearchResult>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private val showChrome = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)
    private val workspaceState = MutableStateFlow(WorkspaceState())
    private val translationStatus = MutableStateFlow(TranslationStatusState())

    private var searchJob: Job? = null
    private var aiJob: Job? = null
    private var pageTranslationJob: Job? = null
    private var chapterTranslationJob: Job? = null
    private var quickTranslationJob: Job? = null
    private var lastAttemptedPageKey: String = ""

    private val activeTranslationEngineFlow = preferencesStore.preferencesFlow
        .map { it.translationEngine }
        .distinctUntilChanged()

    private val chapterTranslationsFlow = combine(
        currentUnitIndex,
        activeTranslationEngineFlow
    ) { unitIdx, engine -> unitIdx to engine.name }
        .distinctUntilChanged()
        .flatMapLatest { (unitIdx, engineName) ->
            repository.observeChapterTranslations(bookId, unitIdx, engineName)
        }

    private val searchAndChromeFlow = combine(
        searchQuery,
        searchResults,
        isSearching,
        showChrome,
        errorFlow
    ) { q, res, busy, chrome, err ->
        SearchChromeSnapshot(q, res, busy, chrome, err)
    }

    private val translationCombinedFlow = combine(
        chapterTranslationsFlow,
        translationStatus
    ) { map, status ->
        TranslationCombinedSnapshot(map, status)
    }

    private data class SearchChromeSnapshot(
        val query: String,
        val results: List<SearchResult>,
        val isSearching: Boolean,
        val showChrome: Boolean,
        val error: String?
    )

    private data class TranslationCombinedSnapshot(
        val chapterMap: Map<String, String>,
        val status: TranslationStatusState
    )

    val uiState: StateFlow<ReaderUiState> = combine(
        isLoading,
        bookFlow,
        contentFlow,
        currentUnitIndex,
        progressInUnit,
        jumpSeq,
        repository.observeBookmarks(bookId),
        repository.observeHighlights(bookId),
        activeSelection,
        editingHighlight,
        searchAndChromeFlow,
        repository.observeTextReplacements(),
        workspaceState,
        translationCombinedFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val sc = values[10] as SearchChromeSnapshot
        val ws = values[12] as WorkspaceState
        val tr = values[13] as TranslationCombinedSnapshot
        ReaderUiState(
            isLoading = values[0] as Boolean,
            book = values[1] as Book?,
            content = values[2] as BookContent?,
            currentUnitIndex = values[3] as Int,
            progressInUnit = values[4] as Float,
            jumpSeq = values[5] as Long,
            bookmarks = values[6] as List<Bookmark>,
            highlights = values[7] as List<Highlight>,
            activeSelection = values[8] as TextSelection?,
            editingHighlight = values[9] as Highlight?,
            searchQuery = sc.query,
            searchResults = sc.results,
            isSearching = sc.isSearching,
            showChrome = sc.showChrome,
            error = sc.error,
            textReplacements = values[11] as List<TextReplacement>,
            splitModeEnabled = ws.splitModeEnabled,
            activeWorkspaceTab = ws.activeWorkspaceTab,
            notebookQuote = ws.notebookQuote,
            aiMessages = ws.aiMessages,
            isAiLoading = ws.isAiLoading,
            chapterTranslations = tr.chapterMap,
            isTranslating = tr.status.isTranslating,
            translationStatusMessage = tr.status.statusMessage,
            cachedTranslationCount = tr.status.cachedCount,
            quickTranslationPopup = tr.status.quickPopup
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReaderUiState()
    )

    init {
        load()
        refreshCachedTranslationCount()
    }

    private fun load() {
        viewModelScope.launch {
            isLoading.value = true
            errorFlow.value = null
            val book = repository.getBook(bookId)
            if (book == null) {
                errorFlow.value = "Không tìm thấy sách trong thư viện"
                isLoading.value = false
                return@launch
            }
            bookFlow.value = book
            currentUnitIndex.value = book.currentUnitIndex
            progressInUnit.value = book.progressInUnit

            repository.loadBookContent(book)
                .onSuccess { loaded -> contentFlow.value = loaded }
                .onFailure { err -> errorFlow.value = err.message ?: "Không mở được nội dung sách" }
            isLoading.value = false
        }
    }

    fun toggleChrome() {
        showChrome.value = !showChrome.value
    }

    fun setChromeVisible(visible: Boolean) {
        showChrome.value = visible
    }

    // Read-Note-AI Parallel Mode ("Đọc - Ghi song song")
    fun toggleSplitMode() {
        workspaceState.update { it.copy(splitModeEnabled = !it.splitModeEnabled) }
    }

    fun openWorkspaceTab(tabIndex: Int, quote: String? = null) {
        workspaceState.update { cur ->
            cur.copy(
                splitModeEnabled = true,
                activeWorkspaceTab = tabIndex.coerceIn(0, 1),
                notebookQuote = quote ?: cur.notebookQuote
            )
        }
    }

    fun selectWorkspaceTab(tabIndex: Int) {
        workspaceState.update { it.copy(activeWorkspaceTab = tabIndex.coerceIn(0, 1)) }
    }

    fun sendSelectionToNotebook(selection: TextSelection) {
        activeSelection.value = null
        workspaceState.update {
            it.copy(
                splitModeEnabled = true,
                activeWorkspaceTab = 0,
                notebookQuote = selection.text
            )
        }
    }

    fun sendSelectionToAi(selection: TextSelection, prompt: String, pageExcerpt: String) {
        activeSelection.value = null
        workspaceState.update {
            it.copy(
                splitModeEnabled = true,
                activeWorkspaceTab = 1,
                notebookQuote = selection.text
            )
        }
        askAi(question = prompt, pageExcerpt = selection.text.ifBlank { pageExcerpt })
    }

    fun clearNotebookQuote() {
        workspaceState.update { it.copy(notebookQuote = "") }
    }

    fun saveQuickNotebookEntry(quote: String, note: String, color: HighlightColor) {
        val content = contentFlow.value ?: return
        val unit = currentUnitIndex.value
        val unitLabel = when (content) {
            is BookContent.Pdf -> "Trang ${unit + 1}"
            is BookContent.Reflowable -> content.chapters.getOrNull(unit)?.title ?: "Chương ${unit + 1}"
        }
        val selected = quote.trim().ifEmpty { unitLabel }
        workspaceState.update { it.copy(notebookQuote = "") }
        viewModelScope.launch {
            repository.addHighlight(
                bookId = bookId,
                unitIndex = unit,
                progressInUnit = progressInUnit.value,
                selectedText = selected.take(500),
                note = note.trim(),
                color = color
            )
        }
    }

    fun askAi(question: String, pageExcerpt: String) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) return

        aiJob?.cancel()
        val userMsg = AiLookupMessage(
            id = "u_${System.nanoTime()}",
            isUser = true,
            text = cleanQuestion
        )
        workspaceState.update { cur ->
            cur.copy(
                aiMessages = cur.aiMessages + userMsg,
                isAiLoading = true
            )
        }

        val bookTitle = bookFlow.value?.title.orEmpty()
        val chapterTitle = when (val c = contentFlow.value) {
            is BookContent.Reflowable -> c.chapters.getOrNull(currentUnitIndex.value)?.title.orEmpty()
            is BookContent.Pdf -> "Trang ${currentUnitIndex.value + 1}"
            null -> ""
        }
        val prevId = workspaceState.value.lastInteractionId

        aiJob = viewModelScope.launch {
            val prefs = preferencesStore.preferencesFlow.first()
            val result = GeminiLookupClient.ask(
                apiKeys = prefs.geminiApiKeys,
                bookTitle = bookTitle,
                chapterTitle = chapterTitle,
                excerpt = pageExcerpt,
                question = cleanQuestion,
                previousInteractionId = prevId
            )
            result.onSuccess { res ->
                val aiMsg = AiLookupMessage(
                    id = "a_${System.nanoTime()}",
                    isUser = false,
                    text = res.text
                )
                workspaceState.update { cur ->
                    cur.copy(
                        aiMessages = cur.aiMessages + aiMsg,
                        isAiLoading = false,
                        lastInteractionId = res.interactionId ?: cur.lastInteractionId
                    )
                }
            }.onFailure { err ->
                val errMsg = AiLookupMessage(
                    id = "e_${System.nanoTime()}",
                    isUser = false,
                    text = err.message ?: "Không gọi được Gemini AI",
                    isError = true
                )
                workspaceState.update { cur ->
                    cur.copy(
                        aiMessages = cur.aiMessages + errMsg,
                        isAiLoading = false
                    )
                }
            }
        }
    }

    fun saveAiAnswerToNotebook(answerText: String) {
        val excerpt = workspaceState.value.notebookQuote.trim()
        saveQuickNotebookEntry(
            quote = excerpt,
            note = answerText.trim(),
            color = HighlightColor.BLUE
        )
    }

    fun clearAiConversation() {
        aiJob?.cancel()
        workspaceState.update {
            it.copy(aiMessages = emptyList(), isAiLoading = false, lastInteractionId = null)
        }
    }

    fun jumpToUnit(unitIndex: Int, progress: Float = 0f) {
        val totalUnits = bookFlow.value?.totalUnits ?: 1
        val clampedUnit = unitIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
        val clampedProgress = progress.coerceIn(0f, 1f)
        currentUnitIndex.value = clampedUnit
        progressInUnit.value = clampedProgress
        jumpSeq.value = jumpSeq.value + 1L
        activeSelection.value = null
        persistProgress(clampedUnit, clampedProgress, totalUnits)
    }

    fun updateProgress(unitIndex: Int, progress: Float) {
        val totalUnits = bookFlow.value?.totalUnits ?: 1
        val clampedUnit = unitIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
        val clampedProgress = progress.coerceIn(0f, 1f)
        currentUnitIndex.value = clampedUnit
        progressInUnit.value = clampedProgress
        persistProgress(clampedUnit, clampedProgress, totalUnits)
    }

    fun onTextSelected(text: String, progress: Float) {
        val cleaned = text.trim()
        activeSelection.value = if (cleaned.isNotEmpty()) {
            TextSelection(text = cleaned.take(500), progressInUnit = progress.coerceIn(0f, 1f))
        } else {
            null
        }
    }

    fun clearSelection() {
        activeSelection.value = null
    }

    fun saveQuickHighlight(color: HighlightColor, note: String = "") {
        val selection = activeSelection.value ?: return
        val unit = currentUnitIndex.value
        activeSelection.value = null
        viewModelScope.launch {
            repository.addHighlight(
                bookId = bookId,
                unitIndex = unit,
                progressInUnit = selection.progressInUnit,
                selectedText = selection.text,
                note = note,
                color = color
            )
        }
    }

    fun savePageNote(note: String, color: HighlightColor) {
        val content = contentFlow.value ?: return
        val unit = currentUnitIndex.value
        val label = when (content) {
            is BookContent.Pdf -> "Trang ${unit + 1}"
            is BookContent.Reflowable -> content.chapters.getOrNull(unit)?.title ?: "Chương ${unit + 1}"
        }
        viewModelScope.launch {
            repository.addHighlight(
                bookId = bookId,
                unitIndex = unit,
                progressInUnit = progressInUnit.value,
                selectedText = label,
                note = note,
                color = color
            )
        }
    }

    fun openHighlightEditor(highlight: Highlight) {
        editingHighlight.value = highlight
    }

    fun openHighlightEditorById(highlightId: Long) {
        val found = uiState.value.highlights.firstOrNull { it.id == highlightId } ?: return
        editingHighlight.value = found
    }

    fun dismissHighlightEditor() {
        editingHighlight.value = null
    }

    fun updateEditingHighlight(note: String, color: HighlightColor) {
        val target = editingHighlight.value ?: return
        editingHighlight.value = null
        viewModelScope.launch {
            repository.updateHighlight(target.id, note, color)
        }
    }

    fun deleteHighlight(highlightId: Long) {
        if (editingHighlight.value?.id == highlightId) {
            editingHighlight.value = null
        }
        viewModelScope.launch {
            repository.deleteHighlight(highlightId)
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
        searchJob?.cancel()
        val content = contentFlow.value
        if (content == null || query.trim().length < 2) {
            searchResults.value = emptyList()
            isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            isSearching.value = true
            delay(200)
            searchResults.value = repository.searchInBook(content, query)
            isSearching.value = false
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchQuery.value = ""
        searchResults.value = emptyList()
        isSearching.value = false
    }

    fun addCurrentBookmark() {
        val content = contentFlow.value ?: return
        val unit = currentUnitIndex.value
        val label = when (content) {
            is BookContent.Reflowable -> content.chapters.getOrNull(unit)?.title ?: "Chương ${unit + 1}"
            is BookContent.Pdf -> "Trang ${unit + 1}"
        }
        viewModelScope.launch {
            repository.addBookmark(bookId, unit, progressInUnit.value, label)
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmarkId)
        }
    }

    fun updatePreferences(transform: (ReadingPreferences) -> ReadingPreferences) {
        viewModelScope.launch {
            preferencesStore.update(transform)
        }
    }

    fun recordReadingTime(deltaMs: Long) {
        if (deltaMs < 1_000L) return
        viewModelScope.launch {
            repository.addReadingTime(bookId, deltaMs)
        }
    }

    // --- Vietnamese Translation (Google Cloud Translation API v2 + Gemini AI) ---

    private var latestChapterTextsUnit: Int = -1
    private var latestChapterTexts: List<String> = emptyList()

    fun updateChapterTranslatableTexts(unitIndex: Int, texts: List<String>) {
        latestChapterTextsUnit = unitIndex
        latestChapterTexts = texts
    }

    fun requestTranslateVisibleTexts(unitIndex: Int, visibleTexts: List<String>) {
        if (visibleTexts.isEmpty()) return
        val signature = "$unitIndex:${visibleTexts.size}:${visibleTexts.first().hashCode()}:${visibleTexts.last().hashCode()}"
        if (signature == lastAttemptedPageKey && pageTranslationJob?.isActive == true) return
        lastAttemptedPageKey = signature

        pageTranslationJob?.cancel()
        pageTranslationJob = viewModelScope.launch {
            val prefs = preferencesStore.preferencesFlow.first()
            if (prefs.translationDisplayMode == TranslationDisplayMode.OFF) return@launch

            val existing = repository.getChapterTranslations(bookId, unitIndex, prefs.translationEngine.name)
            val missing = ChapterTranslationTransformer.findMissingTexts(visibleTexts, existing)
            if (missing.isEmpty()) return@launch

            // Guard against spamming network calls when user has not configured any API key yet
            val hasCredential = when (prefs.translationEngine) {
                TranslationEngine.GOOGLE_CLOUD -> prefs.googleTranslateApiKey.isNotBlank()
                TranslationEngine.GEMINI_AI -> prefs.geminiApiKeys.any { it.isNotBlank() }
            }
            if (!hasCredential) {
                translationStatus.update {
                    it.copy(
                        isTranslating = false,
                        statusMessage = if (prefs.translationEngine == TranslationEngine.GOOGLE_CLOUD) {
                            "Chưa có Google Cloud Translation API Key. Bấm nút Dịch để khai báo key hoặc đổi sang Gemini AI."
                        } else {
                            "Chưa có Gemini API Key. Bấm nút Dịch để khai báo key hoặc đổi sang Google Translate."
                        }
                    )
                }
                return@launch
            }

            translationStatus.update { it.copy(isTranslating = true, statusMessage = null) }
            val chapterTitle = (contentFlow.value as? BookContent.Reflowable)
                ?.chapters?.getOrNull(unitIndex)?.title.orEmpty()

            BookTranslationClient.translateParagraphsToVietnamese(
                paragraphs = missing,
                engine = prefs.translationEngine,
                googleTranslateApiKey = prefs.googleTranslateApiKey,
                geminiApiKeys = prefs.geminiApiKeys,
                sourceLang = prefs.translationSourceLang,
                bookTitle = bookFlow.value?.title.orEmpty(),
                chapterTitle = chapterTitle
            ).onSuccess { translatedMap ->
                repository.saveChapterTranslations(bookId, unitIndex, prefs.translationEngine.name, translatedMap)
                val totalCached = repository.countBookTranslations(bookId)
                translationStatus.update {
                    it.copy(isTranslating = false, statusMessage = null, cachedCount = totalCached)
                }
            }.onFailure { err ->
                translationStatus.update {
                    it.copy(
                        isTranslating = false,
                        statusMessage = err.message ?: "Dịch sang tiếng Việt thất bại."
                    )
                }
            }
        }
    }

    fun translateCurrentChapterAll() {
        val unitIdx = currentUnitIndex.value
        val texts = if (latestChapterTextsUnit == unitIdx) latestChapterTexts else emptyList()
        if (texts.isEmpty()) {
            translationStatus.update {
                it.copy(statusMessage = "Chương hiện tại chưa có đoạn văn bản để dịch.")
            }
            return
        }

        chapterTranslationJob?.cancel()
        chapterTranslationJob = viewModelScope.launch {
            val prefs = preferencesStore.preferencesFlow.first()
            val existing = repository.getChapterTranslations(bookId, unitIdx, prefs.translationEngine.name)
            val missing = ChapterTranslationTransformer.findMissingTexts(texts, existing)
            if (missing.isEmpty()) {
                translationStatus.update {
                    it.copy(
                        isTranslating = false,
                        statusMessage = "Toàn bộ chương này đã được dịch & lưu sẵn offline!"
                    )
                }
                return@launch
            }

            translationStatus.update {
                it.copy(isTranslating = true, statusMessage = "Đang dịch ${missing.size} đoạn bằng ${prefs.translationEngine.shortLabel}…")
            }

            val chapterTitle = (contentFlow.value as? BookContent.Reflowable)
                ?.chapters?.getOrNull(unitIdx)?.title.orEmpty()

            BookTranslationClient.translateParagraphsToVietnamese(
                paragraphs = missing,
                engine = prefs.translationEngine,
                googleTranslateApiKey = prefs.googleTranslateApiKey,
                geminiApiKeys = prefs.geminiApiKeys,
                sourceLang = prefs.translationSourceLang,
                bookTitle = bookFlow.value?.title.orEmpty(),
                chapterTitle = chapterTitle
            ).onSuccess { translatedMap ->
                repository.saveChapterTranslations(bookId, unitIdx, prefs.translationEngine.name, translatedMap)
                val totalCached = repository.countBookTranslations(bookId)
                if (prefs.translationDisplayMode == TranslationDisplayMode.OFF) {
                    preferencesStore.update { it.copy(translationDisplayMode = TranslationDisplayMode.BILINGUAL_SPREAD) }
                }
                translationStatus.update {
                    it.copy(
                        isTranslating = false,
                        cachedCount = totalCached,
                        statusMessage = "Đã dịch xong ${translatedMap.size} đoạn & lưu offline."
                    )
                }
            }.onFailure { err ->
                translationStatus.update {
                    it.copy(
                        isTranslating = false,
                        statusMessage = err.message ?: "Không dịch được chương hiện tại."
                    )
                }
            }
        }
    }

    fun quickTranslateSelection(selection: TextSelection) {
        activeSelection.value = null
        val snippet = selection.text.trim()
        if (snippet.isEmpty()) return

        quickTranslationJob?.cancel()
        quickTranslationJob = viewModelScope.launch {
            val prefs = preferencesStore.preferencesFlow.first()
            val unitIdx = currentUnitIndex.value
            val hash = BookTranslationClient.computeSourceHash(snippet)

            // Instant cache hit check
            val existing = repository.getChapterTranslations(bookId, unitIdx, prefs.translationEngine.name)[hash]
            if (!existing.isNullOrBlank()) {
                translationStatus.update {
                    it.copy(
                        quickPopup = QuickTranslationPopupState(
                            sourceText = snippet,
                            progressInUnit = selection.progressInUnit,
                            engineLabel = "${prefs.translationEngine.shortLabel} (Offline cache)",
                            translatedText = existing,
                            isLoading = false
                        )
                    )
                }
                return@launch
            }

            translationStatus.update {
                it.copy(
                    quickPopup = QuickTranslationPopupState(
                        sourceText = snippet,
                        progressInUnit = selection.progressInUnit,
                        engineLabel = prefs.translationEngine.shortLabel,
                        isLoading = true
                    )
                )
            }

            val chapterTitle = (contentFlow.value as? BookContent.Reflowable)
                ?.chapters?.getOrNull(unitIdx)?.title.orEmpty()

            BookTranslationClient.translateSingleText(
                text = snippet,
                engine = prefs.translationEngine,
                googleTranslateApiKey = prefs.googleTranslateApiKey,
                geminiApiKeys = prefs.geminiApiKeys,
                sourceLang = prefs.translationSourceLang,
                bookTitle = bookFlow.value?.title.orEmpty(),
                chapterTitle = chapterTitle
            ).onSuccess { vi ->
                repository.saveChapterTranslations(bookId, unitIdx, prefs.translationEngine.name, mapOf(hash to vi))
                val totalCached = repository.countBookTranslations(bookId)
                translationStatus.update {
                    it.copy(
                        cachedCount = totalCached,
                        quickPopup = QuickTranslationPopupState(
                            sourceText = snippet,
                            progressInUnit = selection.progressInUnit,
                            engineLabel = prefs.translationEngine.shortLabel,
                            translatedText = vi,
                            isLoading = false
                        )
                    )
                }
            }.onFailure { err ->
                translationStatus.update {
                    it.copy(
                        quickPopup = QuickTranslationPopupState(
                            sourceText = snippet,
                            progressInUnit = selection.progressInUnit,
                            engineLabel = prefs.translationEngine.shortLabel,
                            isLoading = false,
                            error = err.message ?: "Không dịch được đoạn này."
                        )
                    )
                }
            }
        }
    }

    fun dismissQuickTranslation() {
        quickTranslationJob?.cancel()
        translationStatus.update { it.copy(quickPopup = null) }
    }

    fun clearTranslationStatus() {
        translationStatus.update { it.copy(statusMessage = null) }
    }

    fun clearBookTranslations() {
        viewModelScope.launch {
            repository.clearBookTranslations(bookId)
            lastAttemptedPageKey = ""
            translationStatus.update {
                it.copy(
                    cachedCount = 0,
                    statusMessage = "Đã xóa bộ nhớ đệm bản dịch của sách này."
                )
            }
        }
    }

    private fun refreshCachedTranslationCount() {
        viewModelScope.launch {
            val count = repository.countBookTranslations(bookId)
            translationStatus.update { it.copy(cachedCount = count) }
        }
    }

    private fun persistProgress(unitIndex: Int, progress: Float, totalUnits: Int) {
        viewModelScope.launch {
            repository.saveProgress(bookId, unitIndex, progress, totalUnits)
        }
    }

    companion object {
        fun factory(
            bookId: String,
            repository: BookRepository,
            preferencesStore: ReadingPreferencesStore
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReaderViewModel(bookId, repository, preferencesStore) as T
            }
        }
    }
}
