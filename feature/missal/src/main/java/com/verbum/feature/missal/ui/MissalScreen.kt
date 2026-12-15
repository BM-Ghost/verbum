package com.verbum.feature.missal.ui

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.verbum.core.common.model.CelebrationRank
import com.verbum.core.common.model.DailyCommentary
import com.verbum.core.common.model.LiturgicalColor
import com.verbum.core.common.model.LiturgicalDayInfo
import com.verbum.core.common.model.MissalReadingType
import com.verbum.core.common.model.ScriptureReferenceResolver
import com.verbum.core.common.model.ScriptureTargetSegment
import com.verbum.core.ui.components.VerbumErrorState
import com.verbum.core.ui.components.VerbumLoadingIndicator
import com.verbum.core.ui.theme.CrimsonTextFamily
import com.verbum.core.ui.theme.LocalLiturgicalSeason
import com.verbum.core.ui.theme.VerbumPreviewVariant
import com.verbum.core.ui.theme.VerbumPreviewVariantProvider
import com.verbum.core.ui.theme.VerbumSpacing
import com.verbum.core.ui.theme.VerbumTheme
import com.verbum.feature.missal.domain.model.DailyReadings
import com.verbum.feature.missal.domain.model.MissalReading
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MissalScreen(
    onOpenInBible: ((List<ScriptureTargetSegment>) -> Unit)? = null,
    onReflectWithAi: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: MissalViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedSeason by viewModel.selectedSeason.collectAsStateWithLifecycle()

    VerbumTheme(liturgicalSeason = selectedSeason) {
        MissalContent(
            uiState = uiState,
            onSelectDate = viewModel::selectDate,
            onStepWeek = viewModel::stepWeek,
            onGoToToday = viewModel::goToToday,
            onRefresh = viewModel::refresh,
            onToggleCommentary = viewModel::toggleCommentary,
            onExpandCommentary = viewModel::expandCommentary,
            onOpenInBible = onOpenInBible,
            onReflectWithAi = onReflectWithAi,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MissalContent(
    uiState: MissalUiState,
    onSelectDate: (LocalDate) -> Unit,
    onStepWeek: (Long) -> Unit,
    onGoToToday: () -> Unit,
    onRefresh: () -> Unit,
    onToggleCommentary: () -> Unit,
    onExpandCommentary: () -> Unit,
    onOpenInBible: ((List<ScriptureTargetSegment>) -> Unit)?,
    onReflectWithAi: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    val loaded = uiState as? MissalUiState.Loaded

    if (showDatePicker) {
        val initialMillis = (loaded?.selectedDate ?: LocalDate.now())
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onSelectDate(picked)
                        }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            onGoToToday()
                            showDatePicker = false
                        }
                    ) { Text("Today") }
                    TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VerbumSpacing.screenPadding)
                .padding(top = VerbumSpacing.md, bottom = VerbumSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (loaded?.isTodaySelected != false) "Today's Mass" else "Daily Missal",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Lectionary & Liturgical Calendar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loaded != null && !loaded.isTodaySelected) {
                    Surface(
                        onClick = onGoToToday,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }

                if (loaded?.isRefreshing == true) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh readings",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Surface(
                    onClick = { showDatePicker = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = "Pick a date",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // 7-day liturgical week ribbon
        if (loaded != null) {
            LiturgicalWeekRibbon(
                weekDays = loaded.weekDays,
                selectedDate = loaded.selectedDate,
                liturgicalDays = loaded.weekLiturgicalDays,
                onSelectDate = onSelectDate,
                onStepWeek = onStepWeek,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = VerbumSpacing.screenPadding, vertical = VerbumSpacing.xs),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f))

        when (uiState) {
            is MissalUiState.Loading -> VerbumLoadingIndicator(message = "Loading Mass readings\u2026")
            is MissalUiState.Error -> VerbumErrorState(
                message = uiState.message,
                onRetry = onRefresh,
            )
            is MissalUiState.Loaded -> {
                MissalReadingsFeed(
                    state = uiState,
                    onGoToToday = onGoToToday,
                    onToggleCommentary = onToggleCommentary,
                    onExpandCommentary = onExpandCommentary,
                    onOpenInBible = onOpenInBible,
                    onReflectWithAi = onReflectWithAi,
                )
            }
        }
    }
}

@Composable
private fun LiturgicalWeekRibbon(
    weekDays: List<LocalDate>,
    selectedDate: LocalDate,
    liturgicalDays: Map<LocalDate, LiturgicalDayInfo>,
    onSelectDate: (LocalDate) -> Unit,
    onStepWeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = { onStepWeek(-1) },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Previous week",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }

        weekDays.forEach { dayDate ->
            val isSelected = dayDate == selectedDate
            val isToday = dayDate == today
            val litColor = liturgicalDays[dayDate]?.liturgicalColor ?: LiturgicalColor.GREEN
            val swatch = missalSwatchColor(litColor)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else -> Color.Transparent
                        }
                    )
                    .clickable { onSelectDate(dayDate) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = dayDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = "${dayDate.dayOfMonth}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .then(
                            if (litColor == LiturgicalColor.WHITE) {
                                Modifier.border(
                                    0.8.dp,
                                    if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    CircleShape,
                                )
                            } else Modifier
                        ),
                )
            }
        }

        IconButton(
            onClick = { onStepWeek(1) },
            modifier = Modifier.size(28.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Next week",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MissalReadingsFeed(
    state: MissalUiState.Loaded,
    onGoToToday: () -> Unit,
    onToggleCommentary: () -> Unit,
    onExpandCommentary: () -> Unit,
    onOpenInBible: ((List<ScriptureTargetSegment>) -> Unit)?,
    onReflectWithAi: ((String) -> Unit)?,
) {
    val readings = state.dailyReadings
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Calculate item indices so quick-jump pills scroll cleanly
    val hasJumpBar = readings.readings.isNotEmpty()
    val hasNotice = !readings.notice.isNullOrBlank()
    val firstReadingIndex = 1 + (if (hasJumpBar) 1 else 0) + (if (hasNotice) 1 else 0)
    val commentaryIndex = firstReadingIndex + readings.readings.size

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            top = VerbumSpacing.md,
            bottom = 104.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md),
        modifier = Modifier.fillMaxSize(),
    ) {
        // 1. Authoritative Liturgical Day Banner
        item(key = "liturgical_banner") {
            LiturgicalDayBannerCard(
                readings = readings,
                modifier = Modifier.padding(horizontal = VerbumSpacing.screenPadding),
            )
        }

        // 2. Quick Jump Pills
        if (hasJumpBar) {
            item(key = "jump_bar") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = VerbumSpacing.screenPadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    readings.readings.forEachIndexed { idx, reading ->
                        item(key = "jump_${reading.id}") {
                            Surface(
                                onClick = {
                                    scope.launch { listState.animateScrollToItem(firstReadingIndex + idx) }
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = readingIcon(reading.type),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = reading.type.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    if (readings.commentary != null) {
                        item(key = "jump_reflection") {
                            Surface(
                                onClick = {
                                    onExpandCommentary()
                                    scope.launch { listState.animateScrollToItem(commentaryIndex) }
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FormatQuote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Reflection",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Notice card (offline / out of 30-day window)
        if (hasNotice) {
            item(key = "notice_card") {
                NoticeCard(
                    message = readings.notice.orEmpty(),
                    hasReadings = readings.readings.isNotEmpty(),
                    isTodaySelected = state.isTodaySelected,
                    onGoToToday = onGoToToday,
                    modifier = Modifier.padding(horizontal = VerbumSpacing.screenPadding),
                )
            }
        }

        // 4. Reading Cards
        items(readings.readings, key = { it.id }) { reading ->
            val segments = remember(reading.reference) {
                ScriptureReferenceResolver.resolveScriptureSegments(reading.reference)
            }
            RichMissalReadingCard(
                reading = reading,
                accentColor = missalAccentColor(readings.liturgicalColor, MaterialTheme.colorScheme.primary),
                onOpenInBible = if (onOpenInBible != null && segments.isNotEmpty()) {
                    { onOpenInBible(segments) }
                } else null,
                onReflectWithAi = onReflectWithAi?.let { handler ->
                    { handler("Help me reflect on today's ${reading.type.displayName} (${reading.reference})") }
                },
                modifier = Modifier.padding(horizontal = VerbumSpacing.screenPadding),
            )
        }

        // 5. Daily Patristic Reflection (expandable)
        readings.commentary?.let { commentary ->
            item(key = "daily_commentary") {
                DailyReflectionCard(
                    commentary = commentary,
                    isExpanded = state.isCommentaryExpanded,
                    onToggle = onToggleCommentary,
                    modifier = Modifier.padding(horizontal = VerbumSpacing.screenPadding),
                )
            }
        }
    }
}

@Composable
private fun LiturgicalDayBannerCard(
    readings: DailyReadings,
    modifier: Modifier = Modifier,
) {
    val swatch = missalSwatchColor(readings.liturgicalColor)
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(listOf(container, container.copy(alpha = 0.55f)))
            )
            .border(BorderStroke(1.dp, primary.copy(alpha = 0.14f)), RoundedCornerShape(22.dp))
            .padding(VerbumSpacing.lg),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .then(
                                    if (readings.liturgicalColor == LiturgicalColor.WHITE) {
                                        Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                            CircleShape,
                                        )
                                    } else Modifier
                                ),
                        )
                        Text(
                            text = "${readings.liturgicalColor.displayName} · ${readings.rank.displayName}".uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.9.sp,
                            ),
                            color = onContainer,
                        )
                    }
                }

                liturgicalCycleLabel(readings)?.let { cycle ->
                    Text(
                        text = cycle,
                        style = MaterialTheme.typography.labelSmall,
                        color = onContainer.copy(alpha = 0.8f),
                    )
                }
            }

            Text(
                text = readings.primaryTitle,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CrimsonTextFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = onContainer,
            )

            readings.liturgicalTitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer.copy(alpha = 0.82f),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = onContainer.copy(alpha = 0.85f),
                )
                Text(
                    text = readings.season.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = onContainer.copy(alpha = 0.85f),
                )
                Text("•", color = onContainer.copy(alpha = 0.45f))
                Text(
                    text = readings.date,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val saint = readings.saintOfDay
            if (!saint.isNullOrBlank() && !saint.equals(readings.primaryTitle, ignoreCase = true)) {
                HorizontalDivider(color = onContainer.copy(alpha = 0.14f))
                Text(
                    text = "✝  $saint",
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer.copy(alpha = 0.88f),
                )
            }
        }
    }
}

@Composable
private fun RichMissalReadingCard(
    reading: MissalReading,
    accentColor: Color,
    onOpenInBible: (() -> Unit)?,
    onReflectWithAi: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(VerbumSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = readingIcon(reading.type),
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = reading.type.displayName.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        ),
                        color = accentColor,
                    )
                }

                Text(
                    text = reading.reference,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (reading.title.isNotBlank() && !reading.title.equals(reading.type.displayName, ignoreCase = true)) {
                Text(
                    text = reading.title,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = reading.text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = CrimsonTextFamily,
                    fontSize = 18.sp,
                    lineHeight = 28.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (onOpenInBible != null || onReflectWithAi != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onOpenInBible != null) {
                        Surface(
                            onClick = onOpenInBible,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoStories,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Open in Bible",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (onReflectWithAi != null) {
                        Surface(
                            onClick = onReflectWithAi,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Reflect",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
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
private fun DailyReflectionCard(
    commentary: DailyCommentary,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(VerbumSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FormatQuote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "DAILY REFLECTION",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.3.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = commentary.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isExpanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f))
                commentary.author?.takeIf { it.isNotBlank() }?.let { author ->
                    Text(
                        text = author,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = commentary.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = CrimsonTextFamily,
                        fontSize = 17.sp,
                        lineHeight = 27.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                commentary.source?.takeIf { it.isNotBlank() }?.let { source ->
                    Text(
                        text = source,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    message: String,
    hasReadings: Boolean,
    isTodaySelected: Boolean,
    onGoToToday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(VerbumSpacing.md),
            verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (!hasReadings && !isTodaySelected) {
                Button(
                    onClick = onGoToToday,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Jump to Today's Mass")
                }
            }
        }
    }
}

private fun readingIcon(type: MissalReadingType): ImageVector = when (type) {
    MissalReadingType.FIRST_READING -> Icons.Outlined.MenuBook
    MissalReadingType.PSALM -> Icons.Outlined.MusicNote
    MissalReadingType.SECOND_READING -> Icons.Outlined.MenuBook
    MissalReadingType.GOSPEL -> Icons.Outlined.AutoStories
}

private fun liturgicalCycleLabel(readings: DailyReadings): String? {
    val parts = mutableListOf<String>()
    readings.liturgicalYear?.takeIf { it.isNotBlank() }?.let {
        parts.add(it.replaceFirstChar { c -> c.uppercase() })
    }
    readings.psalterWeek?.let { week ->
        val roman = listOf("I", "II", "III", "IV")
        val label = if (week in 1..4) roman[week - 1] else "$week"
        parts.add("Psalter $label")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private fun missalSwatchColor(color: LiturgicalColor): Color = when (color) {
    LiturgicalColor.WHITE -> Color.White
    LiturgicalColor.RED -> Color(0xFFC62828)
    LiturgicalColor.GREEN -> Color(0xFF2E7D32)
    LiturgicalColor.VIOLET -> Color(0xFF6A1B9A)
    LiturgicalColor.ROSE -> Color(0xFFD81B60)
    LiturgicalColor.GOLD -> Color(0xFFD4A017)
    LiturgicalColor.BLACK -> Color(0xFF212121)
}

private fun missalAccentColor(color: LiturgicalColor, fallbackPrimary: Color): Color = when (color) {
    LiturgicalColor.WHITE, LiturgicalColor.GOLD -> fallbackPrimary
    LiturgicalColor.ROSE -> Color(0xFFD81B60)
    LiturgicalColor.RED -> Color(0xFFC62828)
    LiturgicalColor.GREEN -> Color(0xFF2E7D32)
    LiturgicalColor.VIOLET -> Color(0xFF6A1B9A)
    LiturgicalColor.BLACK -> fallbackPrimary
}

@Preview(showBackground = true)
@Composable
private fun MissalScreenPreview(
    @PreviewParameter(VerbumPreviewVariantProvider::class) variant: VerbumPreviewVariant,
) {
    VerbumTheme(liturgicalSeason = variant.season, darkTheme = variant.darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            val today = LocalDate.now()
            MissalContent(
                uiState = MissalUiState.Loaded(
                    dailyReadings = DailyReadings(
                        dateKey = today.toString(),
                        date = "Sunday",
                        season = variant.season,
                        feastOrMemorial = "Sunday of ${variant.season.displayName}",
                        liturgicalColor = LiturgicalColor.GREEN,
                        rank = CelebrationRank.SUNDAY,
                        readings = listOf(
                            MissalReading(
                                id = "1",
                                type = MissalReadingType.GOSPEL,
                                title = "Holy Gospel according to John",
                                reference = "John 3:16-18",
                                text = "For God so loved the world that he gave his only Son...",
                            ),
                        ),
                    ),
                    selectedDate = today,
                    selectedSeason = variant.season,
                    isTodaySelected = true,
                    weekDays = (0L..6L).map { today.plusDays(it) },
                    weekLiturgicalDays = emptyMap(),
                ),
                onSelectDate = {},
                onStepWeek = {},
                onGoToToday = {},
                onRefresh = {},
                onToggleCommentary = {},
                onExpandCommentary = {},
                onOpenInBible = {},
                onReflectWithAi = {},
            )
        }
    }
}
