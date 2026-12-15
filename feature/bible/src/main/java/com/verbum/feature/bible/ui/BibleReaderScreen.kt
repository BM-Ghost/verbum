package com.verbum.feature.bible.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.verbum.core.common.model.ScriptureTargetSegment
import com.verbum.core.ui.components.VerbumErrorState
import com.verbum.core.ui.components.VerbumLoadingIndicator
import com.verbum.core.ui.theme.CrimsonTextFamily
import com.verbum.core.ui.theme.VerbumPreviewVariant
import com.verbum.core.ui.theme.VerbumPreviewVariantProvider
import com.verbum.core.ui.theme.VerbumSpacing
import com.verbum.core.ui.theme.VerbumTheme
import com.verbum.feature.bible.domain.model.BibleCrossReference
import com.verbum.feature.bible.domain.model.Verse
import com.verbum.feature.bible.ui.reading.ChapterBlock
import com.verbum.feature.bible.ui.reading.ChapterNavigator
import com.verbum.feature.bible.ui.reading.CodexReadingView
import com.verbum.feature.bible.ui.reading.ReadingMode
import com.verbum.feature.bible.ui.reading.ReadingToolbar
import com.verbum.feature.bible.ui.reading.ScrollReadingView
import com.verbum.feature.bible.ui.reading.SearchResultsOverlay
import com.verbum.feature.bible.ui.reading.VerseSearchBar
import com.verbum.feature.bible.ui.reading.theme.ReadingTheme
import com.verbum.feature.bible.ui.reading.theme.ReadingThemeType

@Composable
fun BibleReaderScreen(
    onNavigateBack: () -> Unit,
    onAskAi: (String) -> Unit,
    onPassageSwitchNeeded: (segments: List<ScriptureTargetSegment>, startIndex: Int) -> Unit = { _, _ -> },
    initialSegments: List<ScriptureTargetSegment>? = null,
    initialSegmentIndex: Int = 0,
    initialVerses: List<Verse>? = null,
    modifier: Modifier = Modifier,
    viewModel: BibleReaderViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialSegments, initialSegmentIndex) {
        if (!initialSegments.isNullOrEmpty()) {
            viewModel.setTargetSegments(initialSegments, initialSegmentIndex)
        }
    }

    LaunchedEffect(initialVerses) {
        if (initialSegments.isNullOrEmpty() && !initialVerses.isNullOrEmpty()) {
            viewModel.setTargetVerses(initialVerses)
        }
    }

    LaunchedEffect(onPassageSwitchNeeded) {
        viewModel.setPassageSwitchCallback(onPassageSwitchNeeded)
    }

    BibleReaderContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onVerseClick = viewModel::onVerseSelected,
        onDismissVerseActions = viewModel::onDismissVerseActions,
        onBookmarkClick = viewModel::onToggleBookmark,
        onOpenCrossReference = viewModel::onOpenCrossReference,
        onPreviousChapter = viewModel::onPreviousChapter,
        onNextChapter = viewModel::onNextChapter,
        onChapterSelected = viewModel::onChapterSelected,
        onLoadNextChapter = viewModel::onLoadNextChapter,
        onReadingModeChange = viewModel::onReadingModeChange,
        onThemeChange = viewModel::onThemeChange,
        onToggleChapterNav = viewModel::onToggleChapterNav,
        onToggleSearch = viewModel::onToggleSearch,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onSearch = viewModel::onSearch,
        onClearSearch = viewModel::onClearSearch,
        onSuggestionClick = viewModel::onSearchSuggestionClick,
        onSearchResultClick = viewModel::onSearchResultClick,
        onVisibleChapterChange = viewModel::onVisibleChapterChange,
        onVisibleVerseChange = viewModel::onVisibleVerseChange,
        onAskAi = { verse ->
            onAskAi("${verse.bookName} ${verse.chapter}:${verse.verseNumber}")
        },
        onPreviousSegment = viewModel::goToPreviousSegment,
        onNextSegment = viewModel::goToNextSegment,
        onDismissPassages = viewModel::clearTargetSegments,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BibleReaderContent(
    uiState: BibleReaderUiState,
    onNavigateBack: () -> Unit,
    onVerseClick: (Verse) -> Unit,
    onDismissVerseActions: () -> Unit,
    onBookmarkClick: (Verse) -> Unit,
    onOpenCrossReference: (BibleCrossReference) -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onChapterSelected: (Int) -> Unit,
    onLoadNextChapter: () -> Unit,
    onReadingModeChange: (ReadingMode) -> Unit,
    onThemeChange: (ReadingThemeType) -> Unit,
    onToggleChapterNav: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSuggestionClick: (Verse) -> Unit,
    onSearchResultClick: (Verse) -> Unit,
    onVisibleChapterChange: (Int) -> Unit,
    onVisibleVerseChange: (chapter: Int, verse: Int) -> Unit,
    onAskAi: (Verse) -> Unit,
    onPreviousSegment: () -> Unit,
    onNextSegment: () -> Unit,
    onDismissPassages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    when (uiState) {
        is BibleReaderUiState.Loading -> VerbumLoadingIndicator()
        is BibleReaderUiState.Error -> VerbumErrorState(
            message = uiState.message,
            onRetry = {},
        )
        is BibleReaderUiState.Loaded -> {
            val isDark = isSystemInDarkTheme()
            val theme = remember(uiState.themeType, isDark) {
                uiState.themeType.resolve(isDark)
            }

            Box(modifier = modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    ReadingToolbar(
                        bookName = uiState.bookName,
                        chapter = uiState.chapter,
                        totalChapters = uiState.totalChapters,
                        readingMode = uiState.readingMode,
                        currentThemeType = uiState.themeType,
                        theme = theme,
                        onNavigateBack = onNavigateBack,
                        onPreviousChapter = onPreviousChapter,
                        onNextChapter = onNextChapter,
                        onToggleSearch = onToggleSearch,
                        onToggleChapterNav = onToggleChapterNav,
                        onReadingModeChange = onReadingModeChange,
                        onThemeChange = onThemeChange,
                    )

                    AnimatedVisibility(
                        visible = uiState.showSearch,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        VerseSearchBar(
                            query = uiState.searchQuery,
                            suggestions = uiState.searchSuggestions,
                            onQueryChange = onSearchQueryChange,
                            onSearch = onSearch,
                            onClear = onClearSearch,
                            onSuggestionClick = onSuggestionClick,
                            theme = theme,
                        )
                    }

                    when (uiState.readingMode) {
                        ReadingMode.SCROLL -> {
                            ScrollReadingView(
                                chapters = uiState.chapterBlocks,
                                currentChapter = uiState.chapter,
                                bookName = uiState.bookName,
                                theme = theme,
                                onVerseClick = onVerseClick,
                                onLoadNextChapter = onLoadNextChapter,
                                onVisibleChapterChange = onVisibleChapterChange,
                                onVisibleVerseChange = onVisibleVerseChange,
                                targetVerses = uiState.targetVerses,
                                targetChapter = uiState.targetChapter,
                                focusedTargetVerse = uiState.focusedTargetVerse,
                                scrollTriggerCounter = uiState.scrollTriggerCounter,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ReadingMode.CODEX -> {
                            CodexReadingView(
                                chapter = uiState.chapter,
                                totalChapters = uiState.totalChapters,
                                verses = uiState.verses,
                                bookName = uiState.bookName,
                                theme = theme,
                                onVerseClick = onVerseClick,
                                onChapterChange = onChapterSelected,
                                targetVerses = uiState.targetVerses,
                                targetChapter = uiState.targetChapter,
                                focusedTargetVerse = uiState.focusedTargetVerse,
                                scrollTriggerCounter = uiState.scrollTriggerCounter,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.showChapterNav,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ChapterNavigator(
                        totalChapters = uiState.totalChapters,
                        currentChapter = uiState.chapter,
                        bookName = uiState.bookName,
                        theme = theme,
                        onChapterSelected = onChapterSelected,
                        onDismiss = onToggleChapterNav,
                    )
                }

                SearchResultsOverlay(
                    results = uiState.searchResults,
                    theme = theme,
                    onVerseClick = onSearchResultClick,
                    onDismiss = onToggleSearch,
                    visible = uiState.searchResults.isNotEmpty(),
                )

                // Floating passage navigation pill (matches iOS multi-segment stepping pill)
                val activeSegment = uiState.activeSegment
                if (activeSegment != null && uiState.targetSegments.isNotEmpty()) {
                    PassageNavigationPill(
                        activeSegment = activeSegment,
                        currentIndex = uiState.currentSegmentIndex,
                        totalSegments = uiState.targetSegments.size,
                        currentBookId = uiState.bookId,
                        nextSegment = uiState.nextSegment,
                        hasPrevious = uiState.hasPreviousSegment,
                        hasNext = uiState.hasNextSegment,
                        theme = theme,
                        onPrevious = onPreviousSegment,
                        onNext = onNextSegment,
                        onDismiss = onDismissPassages,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                    )
                }

                // Bottom sheet for verse actions
                uiState.selectedVerse?.let { verse ->
                    ModalBottomSheet(
                        onDismissRequest = onDismissVerseActions,
                        sheetState = rememberModalBottomSheetState(),
                        dragHandle = { BottomSheetDefaults.DragHandle() },
                    ) {
                        VerseActionsSheet(
                            verse = verse,
                            crossReferences = uiState.crossReferences,
                            isLoadingCrossReferences = uiState.isLoadingCrossReferences,
                            onBookmark = { onBookmarkClick(verse) },
                            onShare = {
                                val text = "\"${verse.text}\"\n— ${verse.bookName} ${verse.chapter}:${verse.verseNumber}\n\nShared from Verbum Dei"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Verse"))
                            },
                            onAskAi = { onAskAi(verse) },
                            onCrossReferenceClick = onOpenCrossReference,
                            onDismiss = onDismissVerseActions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PassageNavigationPill(
    activeSegment: ScriptureTargetSegment,
    currentIndex: Int,
    totalSegments: Int,
    currentBookId: Int,
    nextSegment: ScriptureTargetSegment?,
    hasPrevious: Boolean,
    hasNext: Boolean,
    theme: ReadingTheme,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = theme.toolbarBackground,
        border = BorderStroke(1.dp, theme.accentColor.copy(alpha = 0.2f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = activeSegment.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (totalSegments > 1) {
                    Text(
                        text = "Passage ${currentIndex + 1} of $totalSegments",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textColor.copy(alpha = 0.65f),
                    )
                }
            }

            if (hasPrevious) {
                Surface(
                    onClick = onPrevious,
                    shape = CircleShape,
                    color = theme.accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowUp,
                            contentDescription = "Previous passage",
                            tint = theme.accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (hasNext && nextSegment != null) {
                val nextLabel = if (nextSegment.bookId == currentBookId) {
                    "Next: ${nextSegment.shortLabel}"
                } else {
                    "Next: ${nextSegment.label}"
                }
                Surface(
                    onClick = onNext,
                    shape = CircleShape,
                    color = theme.accentColor,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = nextLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Next passage",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Clear highlight",
                    tint = theme.textColor.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun VerseActionsSheet(
    verse: Verse,
    crossReferences: List<BibleCrossReference>,
    isLoadingCrossReferences: Boolean,
    onBookmark: () -> Unit,
    onShare: () -> Unit,
    onAskAi: () -> Unit,
    onCrossReferenceClick: (BibleCrossReference) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(VerbumSpacing.lg),
    ) {
        Text(
            text = "${verse.bookName} ${verse.chapter}:${verse.verseNumber}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(VerbumSpacing.sm))
        Text(
            text = verse.text,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = CrimsonTextFamily),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(VerbumSpacing.lg))

        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { onBookmark(); onDismiss() }) {
                Icon(
                    imageVector = if (verse.isBookmarked) Icons.Filled.Bookmark
                    else Icons.Filled.BookmarkBorder,
                    contentDescription = "Bookmark",
                )
                Spacer(Modifier.width(VerbumSpacing.sm))
                Text(if (verse.isBookmarked) "Remove Bookmark" else "Bookmark")
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { onShare(); onDismiss() }) {
                Icon(Icons.Filled.Share, contentDescription = "Share")
                Spacer(Modifier.width(VerbumSpacing.sm))
                Text("Share")
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { onAskAi(); onDismiss() }) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = "Ask AI")
                Spacer(Modifier.width(VerbumSpacing.sm))
                Text("Ask Verbum AI")
            }
        }
        Text(
            text = "Related passages",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = VerbumSpacing.sm),
        )
        when {
            isLoadingCrossReferences -> Text(
                text = "Loading local references...",
                style = MaterialTheme.typography.bodySmall,
            )
            crossReferences.isEmpty() -> Text(
                text = "No related passages found.",
                style = MaterialTheme.typography.bodySmall,
            )
            else -> crossReferences.take(8).forEach { reference ->
                val refText = "${reference.toBookName} ${reference.toChapter}:${reference.toVerseStart}" +
                    if (reference.toVerseEnd > reference.toVerseStart) "-${reference.toVerseEnd}" else ""
                Text(
                    text = refText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCrossReferenceClick(reference) }
                        .padding(vertical = VerbumSpacing.xs),
                )
            }
        }

        Spacer(Modifier.height(VerbumSpacing.lg))
    }
}

@Preview(showBackground = true)
@Composable
private fun BibleReaderPreview(
    @PreviewParameter(VerbumPreviewVariantProvider::class) variant: VerbumPreviewVariant,
) {
    VerbumTheme(liturgicalSeason = variant.season, darkTheme = variant.darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            BibleReaderContent(
                uiState = BibleReaderUiState.Loaded(
                    bookId = 50,
                    bookName = "John",
                    chapter = 1,
                    totalChapters = 21,
                    verses = listOf(
                        Verse(50, "John", 1, 1, "In the beginning was the Word, and the Word was with God, and the Word was God."),
                    ),
                    chapterBlocks = listOf(
                        ChapterBlock(
                            chapter = 1,
                            verses = listOf(
                                Verse(50, "John", 1, 1, "In the beginning was the Word, and the Word was with God, and the Word was God."),
                            ),
                        ),
                    ),
                ),
                onNavigateBack = {},
                onVerseClick = {},
                onDismissVerseActions = {},
                onBookmarkClick = {},
                onOpenCrossReference = {},
                onPreviousChapter = {},
                onNextChapter = {},
                onChapterSelected = {},
                onLoadNextChapter = {},
                onReadingModeChange = {},
                onThemeChange = {},
                onToggleChapterNav = {},
                onToggleSearch = {},
                onSearchQueryChange = {},
                onSearch = {},
                onClearSearch = {},
                onSuggestionClick = {},
                onSearchResultClick = {},
                onVisibleChapterChange = {},
                onVisibleVerseChange = { _, _ -> },
                onAskAi = {},
                onPreviousSegment = {},
                onNextSegment = {},
                onDismissPassages = {},
            )
        }
    }
}
