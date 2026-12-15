package com.verbum.feature.bible.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.verbum.core.common.extensions.asResult
import com.verbum.core.common.model.ScriptureTargetSegment
import com.verbum.core.common.model.VerseLocation
import com.verbum.core.common.result.VerbumResult
import com.verbum.feature.bible.data.BibleRepository
import com.verbum.feature.bible.domain.GetChapterCountUseCase
import com.verbum.feature.bible.domain.GetCrossReferencesUseCase
import com.verbum.feature.bible.domain.GetVersesUseCase
import com.verbum.feature.bible.domain.SearchBibleUseCase
import com.verbum.feature.bible.domain.ToggleBookmarkUseCase
import com.verbum.feature.bible.domain.model.Verse
import com.verbum.feature.bible.ui.reading.ChapterBlock
import com.verbum.feature.bible.ui.reading.ReadingMode
import com.verbum.feature.bible.ui.reading.theme.ReadingThemeType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BibleReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getVerses: GetVersesUseCase,
    private val getChapterCount: GetChapterCountUseCase,
    private val toggleBookmark: ToggleBookmarkUseCase,
    private val searchBible: SearchBibleUseCase,
    private val repository: BibleRepository,
    private val getCrossReferences: GetCrossReferencesUseCase,
) : ViewModel() {

    private val bookId: Int = savedStateHandle.get<Int>("bookId") ?: 1
    private val initialChapter: Int = savedStateHandle.get<Int>("chapter") ?: 1
    private var pendingInitialVerse: Int? = savedStateHandle.get<Int>("verse")?.takeIf { it > 0 }
    private val selectedChapter = MutableStateFlow(initialChapter)
    private val totalChapters = MutableStateFlow(1)
    private var pendingNavigationChapter: Int? = null
    private var searchJob: Job? = null
    private var suggestionJob: Job? = null
    private var onPassageSwitchNeeded: ((List<ScriptureTargetSegment>, Int) -> Unit)? = null
    private var pendingSegments: Pair<List<ScriptureTargetSegment>, Int>? = null

    private val _uiState = MutableStateFlow<BibleReaderUiState>(BibleReaderUiState.Loading)
    val uiState: StateFlow<BibleReaderUiState> = _uiState.asStateFlow()

    init {
        loadSavedPreferences()
        loadChapterCount()
        observeVerses()
    }

    private fun recordProgress(chapter: Int, verse: Int = 1) {
        viewModelScope.launch {
            repository.recordReadingPosition(bookId, chapter, verse)
        }
    }

    private fun loadSavedPreferences() {
        viewModelScope.launch {
            val savedTheme = repository.getReadingTheme()?.let { id ->
                ReadingThemeType.entries.firstOrNull { it.name == id }
            }
            val savedMode = repository.getReadingMode()?.let { name ->
                ReadingMode.entries.firstOrNull { it.name == name }
            }

            _uiState.first { it is BibleReaderUiState.Loaded }.let { state ->
                val loaded = state as BibleReaderUiState.Loaded
                val theme = savedTheme ?: loaded.themeType
                val resolvedTheme = theme.resolve(false)
                val mode = when {
                    savedMode != null && resolvedTheme.allowedModes?.contains(savedMode.name) != false -> savedMode
                    resolvedTheme.allowedModes != null ->
                        ReadingMode.entries.firstOrNull { it.name in (resolvedTheme.allowedModes ?: emptyList()) }
                            ?: ReadingMode.SCROLL
                    else -> savedMode ?: loaded.readingMode
                }
                _uiState.value = loaded.copy(themeType = theme, readingMode = mode)
            }
        }
    }

    private fun loadChapterCount() {
        viewModelScope.launch {
            val chapterCount = getChapterCount(bookId)
            totalChapters.value = chapterCount
            val current = _uiState.value
            if (current is BibleReaderUiState.Loaded) {
                _uiState.value = current.copy(totalChapters = chapterCount)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeVerses() {
        selectedChapter
            .flatMapLatest { chapter ->
                getVerses(bookId, chapter)
                    .asResult()
                    .map { result -> chapter to result }
            }
            .onEach { (chapter, result) ->
                val existing = _uiState.value as? BibleReaderUiState.Loaded
                _uiState.value = when (result) {
                    is VerbumResult.Loading -> existing?.copy(chapter = chapter) ?: BibleReaderUiState.Loading
                    is VerbumResult.Success -> {
                        val verses = result.data
                        val existingState = (_uiState.value as? BibleReaderUiState.Loaded) ?: existing
                        val bookName = verses.firstOrNull()?.bookName.orEmpty()

                        val existingBlocks = existingState?.chapterBlocks.orEmpty()
                        val newBlock = ChapterBlock(chapter = chapter, verses = verses)
                        val updatedBlocks = if (existingBlocks.any { it.chapter == chapter }) {
                            existingBlocks.map { if (it.chapter == chapter) newBlock else it }
                        } else {
                            (existingBlocks + newBlock).sortedBy { it.chapter }
                        }

                        val initVerse = pendingInitialVerse
                        val initialSegs = existingState?.targetSegments ?: if (initVerse != null) {
                            listOf(ScriptureTargetSegment(bookId, bookName, chapter, listOf(initVerse)))
                        } else {
                            emptyList()
                        }
                        val initialTargetVerses = existingState?.targetVerses
                            ?: if (initVerse != null) setOf(initVerse) else emptySet()
                        val initialTargetChapter = existingState?.targetChapter
                            ?: if (initVerse != null) chapter else null
                        val initialFocusedVerse = existingState?.focusedTargetVerse ?: initVerse
                        val initialScrollTrigger = existingState?.scrollTriggerCounter
                            ?: if (initVerse != null) 1 else 0

                        pendingInitialVerse = null

                        BibleReaderUiState.Loaded(
                            bookId = bookId,
                            bookName = bookName,
                            chapter = chapter,
                            totalChapters = totalChapters.value,
                            verses = verses,
                            selectedVerse = existingState?.selectedVerse,
                            readingMode = existingState?.readingMode ?: ReadingMode.SCROLL,
                            themeType = existingState?.themeType ?: ReadingThemeType.CLASSIC,
                            chapterBlocks = updatedBlocks,
                            showChapterNav = existingState?.showChapterNav ?: false,
                            showSearch = existingState?.showSearch ?: false,
                            searchQuery = existingState?.searchQuery.orEmpty(),
                            searchSuggestions = existingState?.searchSuggestions.orEmpty(),
                            searchResults = existingState?.searchResults.orEmpty(),
                            isLoadingNextChapter = existingState?.isLoadingNextChapter ?: false,
                            targetSegments = initialSegs,
                            currentSegmentIndex = existingState?.currentSegmentIndex ?: 0,
                            targetVerses = initialTargetVerses,
                            targetChapter = initialTargetChapter,
                            focusedTargetVerse = initialFocusedVerse,
                            scrollTriggerCounter = initialScrollTrigger,
                            crossReferences = existingState?.crossReferences.orEmpty(),
                            isLoadingCrossReferences = existingState?.isLoadingCrossReferences ?: false,
                            currentVerse = existingState?.currentVerse ?: 1,
                        )
                    }
                    is VerbumResult.Error -> BibleReaderUiState.Error("Failed to load chapter")
                }

                val currentState = _uiState.value
                val queued = pendingSegments
                if (currentState is BibleReaderUiState.Loaded && queued != null) {
                    pendingSegments = null
                    setTargetSegments(queued.first, queued.second)
                }
            }
            .launchIn(viewModelScope)
    }

    fun setPassageSwitchCallback(callback: (List<ScriptureTargetSegment>, Int) -> Unit) {
        onPassageSwitchNeeded = callback
    }

    fun setTargetSegments(segments: List<ScriptureTargetSegment>, startIndex: Int = 0) {
        if (segments.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, segments.lastIndex)
        val current = _uiState.value as? BibleReaderUiState.Loaded
        if (current == null) {
            pendingSegments = segments to safeIndex
            return
        }
        applySegment(current, segments, safeIndex)
    }

    fun setTargetVerses(verses: List<Verse>, tappedVerse: Verse? = null) {
        if (verses.isEmpty()) return
        val segments = ScriptureTargetSegment.fromOrderedLocations(
            verses.map { VerseLocation(it.bookId, it.bookName, it.chapter, it.verseNumber) }
        )
        val startIndex = if (tappedVerse != null) {
            segments.indexOfFirst {
                it.bookId == tappedVerse.bookId &&
                    it.chapter == tappedVerse.chapter &&
                    tappedVerse.verseNumber in it.verses
            }.coerceAtLeast(0)
        } else {
            0
        }
        setTargetSegments(segments, startIndex)
    }

    fun goToNextSegment() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        if (!current.hasNextSegment) return
        val nextIndex = current.currentSegmentIndex + 1
        applySegment(current, current.targetSegments, nextIndex)
    }

    fun goToPreviousSegment() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        if (!current.hasPreviousSegment) return
        val prevIndex = current.currentSegmentIndex - 1
        applySegment(current, current.targetSegments, prevIndex)
    }

    fun clearTargetSegments() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        _uiState.value = current.copy(
            targetSegments = emptyList(),
            currentSegmentIndex = 0,
            targetVerses = emptySet(),
            targetChapter = null,
            focusedTargetVerse = null,
        )
    }

    private fun applySegment(
        current: BibleReaderUiState.Loaded,
        segments: List<ScriptureTargetSegment>,
        index: Int,
    ) {
        val target = segments.getOrNull(index) ?: return

        if (target.bookId != bookId) {
            onPassageSwitchNeeded?.invoke(segments, index)
            return
        }

        val targetSet = target.verses.toSet()
        val firstVerse = target.firstVerse
        val nextCounter = current.scrollTriggerCounter + 1

        if (target.chapter != current.chapter) {
            pendingNavigationChapter = if (current.readingMode == ReadingMode.SCROLL) target.chapter else null
            val loadedBlock = current.chapterBlocks.firstOrNull { it.chapter == target.chapter }
            _uiState.value = current.copy(
                chapter = target.chapter,
                verses = loadedBlock?.verses ?: current.verses,
                targetSegments = segments,
                currentSegmentIndex = index,
                targetVerses = targetSet,
                targetChapter = target.chapter,
                focusedTargetVerse = firstVerse,
                scrollTriggerCounter = nextCounter,
            )
            if (selectedChapter.value != target.chapter) {
                selectedChapter.value = target.chapter
            }
            recordProgress(target.chapter, firstVerse)
        } else {
            _uiState.value = current.copy(
                targetSegments = segments,
                currentSegmentIndex = index,
                targetVerses = targetSet,
                targetChapter = target.chapter,
                focusedTargetVerse = firstVerse,
                scrollTriggerCounter = nextCounter,
            )
            recordProgress(target.chapter, firstVerse)
        }
    }

    fun onPreviousChapter() {
        val current = _uiState.value
        if (current is BibleReaderUiState.Loaded && current.chapter > 1) {
            navigateToChapter(current.chapter - 1)
        }
    }

    fun onNextChapter() {
        val current = _uiState.value
        if (current is BibleReaderUiState.Loaded && current.chapter < current.totalChapters) {
            navigateToChapter(current.chapter + 1)
        }
    }

    fun onVisibleChapterChange(chapter: Int) {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val pending = pendingNavigationChapter
        if (pending != null) {
            if (chapter == pending) {
                pendingNavigationChapter = null
            } else {
                return
            }
        }
        if (current.chapter != chapter) {
            _uiState.value = current.copy(chapter = chapter)
            recordProgress(chapter)
        }
    }

    fun onVisibleVerseChange(chapter: Int, firstVerse: Int) {
        recordProgress(chapter, firstVerse)
    }

    fun onChapterSelected(chapter: Int) {
        val current = _uiState.value
        if (current is BibleReaderUiState.Loaded) {
            _uiState.value = current.copy(showChapterNav = false)
            navigateToChapter(chapter)
        }
    }

    private fun navigateToChapter(chapter: Int) {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        if (chapter !in 1..current.totalChapters) return

        pendingNavigationChapter = if (current.readingMode == ReadingMode.SCROLL) chapter else null

        val loadedBlock = current.chapterBlocks.firstOrNull { it.chapter == chapter }
        _uiState.value = if (loadedBlock != null) {
            current.copy(chapter = chapter, verses = loadedBlock.verses)
        } else {
            current.copy(chapter = chapter)
        }

        if (selectedChapter.value != chapter) {
            selectedChapter.value = chapter
        }
        recordProgress(chapter)
    }

    fun onLoadNextChapter() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        if (current.isLoadingNextChapter) return

        val lastLoaded = current.chapterBlocks.maxOfOrNull { it.chapter } ?: current.chapter
        val nextChapter = lastLoaded + 1
        if (nextChapter > current.totalChapters) return

        _uiState.value = current.copy(isLoadingNextChapter = true)

        viewModelScope.launch {
            try {
                val verses = getVerses(bookId, nextChapter).first()
                val updated = _uiState.value as? BibleReaderUiState.Loaded ?: return@launch
                val newBlock = ChapterBlock(chapter = nextChapter, verses = verses)
                _uiState.value = updated.copy(
                    chapterBlocks = (updated.chapterBlocks + newBlock).sortedBy { it.chapter },
                    isLoadingNextChapter = false,
                )
            } catch (_: Exception) {
                val updated = _uiState.value as? BibleReaderUiState.Loaded ?: return@launch
                _uiState.value = updated.copy(isLoadingNextChapter = false)
            }
        }
    }

    fun onVerseSelected(verse: Verse) {
        val current = _uiState.value
        if (current is BibleReaderUiState.Loaded) {
            _uiState.value = current.copy(
                selectedVerse = verse,
                crossReferences = emptyList(),
                isLoadingCrossReferences = true,
            )
            viewModelScope.launch {
                val references = runCatching {
                    getCrossReferences(bookId, verse.chapter, verse.verseNumber)
                }.getOrDefault(emptyList())
                val loaded = _uiState.value as? BibleReaderUiState.Loaded ?: return@launch
                if (loaded.selectedVerse == verse) {
                    _uiState.value = loaded.copy(
                        crossReferences = references,
                        isLoadingCrossReferences = false,
                    )
                }
            }
        }
    }

    fun onDismissVerseActions() {
        val current = _uiState.value
        if (current is BibleReaderUiState.Loaded) {
            _uiState.value = current.copy(selectedVerse = null)
        }
    }

    fun onToggleBookmark(verse: Verse) {
        viewModelScope.launch {
            toggleBookmark(verse.bookId, verse.chapter, verse.verseNumber)
        }
    }

    fun onReadingModeChange(mode: ReadingMode) {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val theme = current.themeType.resolve(false)
        val allowed = theme.allowedModes
        if (allowed != null && mode.name !in allowed) return

        _uiState.value = current.copy(readingMode = mode)
        viewModelScope.launch { repository.setReadingMode(mode.name) }
    }

    fun onThemeChange(themeType: ReadingThemeType) {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val newTheme = themeType.resolve(false)
        val newMode = newTheme.allowedModes?.let { modes ->
            if (current.readingMode.name !in modes) {
                ReadingMode.entries.firstOrNull { it.name in modes } ?: ReadingMode.SCROLL
            } else {
                current.readingMode
            }
        } ?: current.readingMode
        _uiState.value = current.copy(themeType = themeType, readingMode = newMode)
        viewModelScope.launch {
            repository.setReadingTheme(themeType.name)
            repository.setReadingMode(newMode.name)
        }
    }

    fun onToggleChapterNav() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        _uiState.value = current.copy(showChapterNav = !current.showChapterNav)
    }

    fun onToggleSearch() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        _uiState.value = current.copy(
            showSearch = !current.showSearch,
            searchQuery = if (current.showSearch) "" else current.searchQuery,
            searchSuggestions = if (current.showSearch) emptyList() else current.searchSuggestions,
            searchResults = if (current.showSearch) emptyList() else current.searchResults,
        )
    }

    fun onSearchQueryChange(query: String) {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        suggestionJob?.cancel()
        searchJob?.cancel()
        _uiState.value = current.copy(
            searchQuery = query,
            searchSuggestions = emptyList(),
            searchResults = emptyList(),
        )

        if (query.length >= 2 && searchBible.parseInReaderShorthand(query.trim(), current.chapter) == null) {
            suggestionJob = viewModelScope.launch {
                delay(300)
                val results = searchBible(query)
                val updated = _uiState.value as? BibleReaderUiState.Loaded ?: return@launch
                if (updated.searchQuery == query) {
                    _uiState.value = updated.copy(searchSuggestions = results.take(8))
                }
            }
        }
    }

    fun onSearch() {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val q = current.searchQuery.trim()

        val nav = searchBible.parseInReaderShorthand(q, current.chapter)
        if (nav != null) {
            suggestionJob?.cancel()
            searchJob?.cancel()
            val cleaned = current.copy(
                showSearch = false,
                searchQuery = "",
                searchSuggestions = emptyList(),
                searchResults = emptyList(),
            )
            _uiState.value = cleaned
            val segment = ScriptureTargetSegment(
                bookId = bookId,
                bookName = current.bookName,
                chapter = nav.chapter.coerceIn(1, current.totalChapters.coerceAtLeast(1)),
                verses = nav.verses.ifEmpty { listOf(1) },
            )
            applySegment(cleaned, listOf(segment), 0)
            return
        }

        if (q.length < 2) return

        suggestionJob?.cancel()
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val results = searchBible(q)
            val updated = _uiState.value as? BibleReaderUiState.Loaded ?: return@launch
            _uiState.value = updated.copy(
                searchSuggestions = emptyList(),
                searchResults = results,
            )
        }
    }

    fun onClearSearch() {
        suggestionJob?.cancel()
        searchJob?.cancel()
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        _uiState.value = current.copy(
            searchQuery = "",
            searchSuggestions = emptyList(),
            searchResults = emptyList(),
        )
    }

    fun onSearchSuggestionClick(verse: Verse) {
        suggestionJob?.cancel()
        searchJob?.cancel()
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val pool = current.searchSuggestions.ifEmpty { listOf(verse) }
        val cleaned = current.copy(
            showSearch = false,
            searchQuery = "",
            searchSuggestions = emptyList(),
            searchResults = emptyList(),
        )
        _uiState.value = cleaned
        setTargetVerses(pool, tappedVerse = verse)
    }

    fun onSearchResultClick(verse: Verse) {
        suggestionJob?.cancel()
        searchJob?.cancel()
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val pool = current.searchResults.ifEmpty { listOf(verse) }
        val cleaned = current.copy(
            showSearch = false,
            searchResults = emptyList(),
            searchQuery = "",
            searchSuggestions = emptyList(),
        )
        _uiState.value = cleaned
        setTargetVerses(pool, tappedVerse = verse)
    }

    fun onOpenCrossReference(reference: com.verbum.feature.bible.domain.model.BibleCrossReference) {
        val current = _uiState.value as? BibleReaderUiState.Loaded ?: return
        val verses = (reference.toVerseStart..reference.toVerseEnd.coerceAtLeast(reference.toVerseStart)).toList()
        val segment = ScriptureTargetSegment(
            bookId = reference.toBookId,
            bookName = reference.toBookName,
            chapter = reference.toChapter,
            verses = verses,
        )
        val cleaned = current.copy(selectedVerse = null)
        _uiState.value = cleaned
        applySegment(cleaned, listOf(segment), 0)
    }
}
