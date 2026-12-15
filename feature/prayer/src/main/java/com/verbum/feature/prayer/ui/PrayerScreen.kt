package com.verbum.feature.prayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowCircleRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.verbum.core.ui.components.VerbumErrorState
import com.verbum.core.ui.components.VerbumLoadingIndicator
import com.verbum.core.ui.theme.LocalLiturgicalSeason
import com.verbum.core.ui.theme.VerbumPreviewVariant
import com.verbum.core.ui.theme.VerbumPreviewVariantProvider
import com.verbum.core.ui.theme.VerbumSpacing
import com.verbum.core.ui.theme.VerbumTheme
import com.verbum.feature.prayer.data.NovenaProgress
import com.verbum.feature.prayer.domain.PrayerRecommendation
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory

@Composable
fun PrayerScreen(
    onPrayerSelected: (prayerId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PrayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val season = LocalLiturgicalSeason.current

    LaunchedEffect(season) {
        viewModel.refreshRecommendations(season)
    }

    PrayerContent(
        uiState = uiState,
        onPrayerSelected = onPrayerSelected,
        onCategorySelected = viewModel::selectCategory,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onRefresh = { viewModel.refreshAll(season) },
        modifier = modifier,
    )
}

@Composable
private fun PrayerContent(
    uiState: PrayerUiState,
    onPrayerSelected: (String) -> Unit,
    onCategorySelected: (PrayerCategory?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VerbumSpacing.screenPadding)
                .padding(top = VerbumSpacing.md, bottom = VerbumSpacing.xs),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Prayers & Novenas",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Seasonal devotions, 9-day novenas, rosary & Latin texts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (uiState is PrayerUiState.Loaded && uiState.isSyncingOpenFeeds) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh prayers",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        when (uiState) {
            is PrayerUiState.Loading -> VerbumLoadingIndicator(message = "Loading prayers & novenas\u2026")
            is PrayerUiState.Error -> VerbumErrorState(
                message = uiState.message,
                onRetry = onRefresh,
            )
            is PrayerUiState.Loaded -> {
                // Search bar
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = "Search prayers & novenas\u2026",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = VerbumSpacing.screenPadding, vertical = VerbumSpacing.xs),
                )

                // Horizontal category chips
                LazyRow(
                    contentPadding = PaddingValues(
                        horizontal = VerbumSpacing.screenPadding,
                        vertical = VerbumSpacing.xs,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "cat_all") {
                        CategoryFilterChip(
                            title = "All",
                            isSelected = uiState.selectedCategory == null,
                            onClick = { onCategorySelected(null) },
                        )
                    }
                    items(uiState.categories, key = { it.name }) { category ->
                        CategoryFilterChip(
                            title = "${category.emoji} ${category.displayName}",
                            isSelected = uiState.selectedCategory == category,
                            onClick = { onCategorySelected(category) },
                        )
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                    modifier = Modifier.padding(top = 4.dp),
                )

                val trimmedQuery = uiState.searchQuery.trim()
                val isSearching = trimmedQuery.isNotEmpty()
                val visibleCategories = uiState.selectedCategory?.let { listOf(it) } ?: uiState.categories

                LazyColumn(
                    contentPadding = PaddingValues(
                        top = VerbumSpacing.md,
                        bottom = 100.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Suggested For You / Timely Novenas Carousel
                    if (!isSearching && uiState.activeSuggestions.isNotEmpty()) {
                        item(key = "suggested_carousel") {
                            SuggestedPrayersSection(
                                title = if (uiState.selectedCategory == PrayerCategory.NOVENA) {
                                    "TIMELY NOVENAS"
                                } else {
                                    "SUGGESTED FOR YOU"
                                },
                                summary = uiState.readingInsightSummary,
                                recommendations = uiState.activeSuggestions,
                                novenaProgress = uiState.novenaProgress,
                                onPrayerSelected = onPrayerSelected,
                            )
                        }
                    }

                    // Category sections
                    visibleCategories.forEach { category ->
                        val allInCat = uiState.prayersByCategory[category].orEmpty()
                        val filtered = if (isSearching) {
                            allInCat.filter { prayer ->
                                prayer.title.contains(trimmedQuery, ignoreCase = true) ||
                                    prayer.text.contains(trimmedQuery, ignoreCase = true) ||
                                    prayer.themes.any { it.contains(trimmedQuery, ignoreCase = true) }
                            }
                        } else {
                            allInCat
                        }

                        if (filtered.isNotEmpty()) {
                            item(key = "header_${category.name}") {
                                Text(
                                    text = "${category.emoji} ${category.displayName}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(
                                        horizontal = VerbumSpacing.screenPadding,
                                        vertical = 2.dp,
                                    ),
                                )
                            }

                            items(filtered, key = { it.id }) { prayer ->
                                PrayerListCard(
                                    prayer = prayer,
                                    novenaProgress = uiState.novenaProgress[prayer.id] ?: NovenaProgress(),
                                    onClick = { onPrayerSelected(prayer.id) },
                                    modifier = Modifier.padding(horizontal = VerbumSpacing.screenPadding),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun SuggestedPrayersSection(
    title: String,
    summary: String?,
    recommendations: List<PrayerRecommendation>,
    novenaProgress: Map<String, NovenaProgress>,
    onPrayerSelected: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm)) {
        Column(
            modifier = Modifier.padding(horizontal = VerbumSpacing.screenPadding),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = VerbumSpacing.screenPadding),
            horizontalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
        ) {
            items(recommendations, key = { it.id }) { rec ->
                SuggestedPrayerCard(
                    recommendation = rec,
                    progress = novenaProgress[rec.prayer.id] ?: NovenaProgress(),
                    onClick = { onPrayerSelected(rec.prayer.id) },
                )
            }
        }
    }
}

@Composable
private fun SuggestedPrayerCard(
    recommendation: PrayerRecommendation,
    progress: NovenaProgress,
    onClick: () -> Unit,
) {
    val prayer = recommendation.prayer
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier = Modifier
            .width(248.dp)
            .height(156.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(container, container.copy(alpha = 0.55f))
                )
            )
            .border(BorderStroke(1.dp, primary.copy(alpha = 0.14f)), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(VerbumSpacing.md),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                ) {
                    Text(
                        text = recommendation.badgeLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (prayer.isNovena) {
                    Text(
                        text = if (progress.isInProgress) "DAY ${progress.nextDayNumber}/9" else "9 DAYS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = onContainer.copy(alpha = 0.75f),
                    )
                } else {
                    Text(text = prayer.category.emoji, fontSize = 14.sp)
                }
            }

            Text(
                text = prayer.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = onContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = recommendation.primaryReason,
                style = MaterialTheme.typography.bodySmall,
                color = onContainer.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (prayer.isNovena) "Open Novena" else "Pray Now",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = primary,
                )
                Icon(
                    imageVector = Icons.Outlined.ArrowCircleRight,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PrayerListCard(
    prayer: Prayer,
    novenaProgress: NovenaProgress,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VerbumSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = prayer.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )

                    when {
                        prayer.isNovena -> {
                            val pill = when {
                                novenaProgress.isInProgress -> "DAY ${novenaProgress.nextDayNumber}/9"
                                novenaProgress.isCompleted -> "COMPLETED"
                                else -> "9 DAYS"
                            }
                            PrayerTagPill(
                                text = pill,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        prayer.isScripturalRosary -> {
                            PrayerTagPill(
                                text = "SCRIPTURAL",
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                        prayer.latinText != null -> {
                            PrayerTagPill(
                                text = "LATIN",
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                contentColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    val source = prayer.source
                    if (!source.isNullOrBlank() && source != "Traditional") {
                        PrayerTagPill(
                            text = source.uppercase(),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Text(
                    text = prayer.text.replace("\n", " "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(VerbumSpacing.sm))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PrayerTagPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(shape = CircleShape, color = containerColor) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PrayerScreenPreview(
    @PreviewParameter(VerbumPreviewVariantProvider::class) variant: VerbumPreviewVariant,
) {
    VerbumTheme(liturgicalSeason = variant.season, darkTheme = variant.darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PrayerContent(
                uiState = PrayerUiState.Loaded(
                    prayersByCategory = mapOf(
                        PrayerCategory.NOVENA to listOf(
                            Prayer("novena_holy_spirit", "Novena to the Holy Spirit", PrayerCategory.NOVENA, "Nine days of prayer from Ascension to Pentecost."),
                        ),
                        PrayerCategory.ROSARY to listOf(
                            Prayer("joyful_mysteries", "Joyful Mysteries", PrayerCategory.ROSARY, "The Annunciation, Visitation, Nativity, Presentation, and Finding."),
                        ),
                    ),
                ),
                onPrayerSelected = {},
                onCategorySelected = {},
                onSearchQueryChange = {},
                onRefresh = {},
            )
        }
    }
}
