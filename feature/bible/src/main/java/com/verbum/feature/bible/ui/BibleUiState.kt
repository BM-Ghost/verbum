package com.verbum.feature.bible.ui

import com.verbum.core.common.model.ScriptureTargetSegment
import com.verbum.feature.bible.domain.model.BibleBook
import com.verbum.feature.bible.domain.model.BibleCrossReference
import com.verbum.feature.bible.domain.model.Verse
import com.verbum.feature.bible.ui.reading.ChapterBlock
import com.verbum.feature.bible.ui.reading.ReadingMode
import com.verbum.feature.bible.ui.reading.theme.ReadingThemeType

sealed interface BibleUiState {
    data object Loading : BibleUiState
    data class BooksLoaded(
        val oldTestament: List<BibleBook>,
        val newTestament: List<BibleBook>,
        val searchQuery: String = "",
        val searchResults: List<Verse> = emptyList(),
        val isSearching: Boolean = false,
        val isRefreshingOnline: Boolean = false,
        val onlineMessage: String? = null,
    ) : BibleUiState
    data class Error(val message: String) : BibleUiState
}

sealed interface BibleReaderUiState {
    data object Loading : BibleReaderUiState
    data class Loaded(
        val bookId: Int,
        val bookName: String,
        val chapter: Int,
        val totalChapters: Int,
        val verses: List<Verse>,
        val selectedVerse: Verse? = null,
        val readingMode: ReadingMode = ReadingMode.SCROLL,
        val themeType: ReadingThemeType = ReadingThemeType.CLASSIC,
        val chapterBlocks: List<ChapterBlock> = emptyList(),
        val showChapterNav: Boolean = false,
        val showSearch: Boolean = false,
        val searchQuery: String = "",
        val searchSuggestions: List<Verse> = emptyList(),
        val searchResults: List<Verse> = emptyList(),
        val isLoadingNextChapter: Boolean = false,
        /** Ordered passage segments for multi-verse highlighting and sequential Next/Prev stepping */
        val targetSegments: List<ScriptureTargetSegment> = emptyList(),
        val currentSegmentIndex: Int = 0,
        /** Active highlighted verses scoped strictly to [targetChapter] */
        val targetVerses: Set<Int> = emptySet(),
        val targetChapter: Int? = null,
        val focusedTargetVerse: Int? = null,
        val scrollTriggerCounter: Int = 0,
        /** Cross references for selected verse */
        val crossReferences: List<BibleCrossReference> = emptyList(),
        val isLoadingCrossReferences: Boolean = false,
        /** Currently visible verse for continue reading */
        val currentVerse: Int = 1,
    ) : BibleReaderUiState {
        val activeSegment: ScriptureTargetSegment?
            get() = targetSegments.getOrNull(currentSegmentIndex)

        val hasNextSegment: Boolean
            get() = currentSegmentIndex + 1 < targetSegments.size

        val hasPreviousSegment: Boolean
            get() = currentSegmentIndex > 0 && targetSegments.isNotEmpty()

        val nextSegment: ScriptureTargetSegment?
            get() = if (hasNextSegment) targetSegments[currentSegmentIndex + 1] else null
    }
    data class Error(val message: String) : BibleReaderUiState
}
