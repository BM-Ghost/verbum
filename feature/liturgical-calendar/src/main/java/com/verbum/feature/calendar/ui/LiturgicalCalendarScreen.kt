package com.verbum.feature.calendar.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.verbum.core.common.model.LiturgicalSeason
import com.verbum.core.ui.components.VerbumLoadingState
import com.verbum.core.ui.theme.CrimsonTextFamily
import com.verbum.core.ui.theme.LocalLiturgicalSeason
import com.verbum.core.ui.theme.VerbumPreviewVariant
import com.verbum.core.ui.theme.VerbumPreviewVariantProvider
import com.verbum.core.ui.theme.VerbumSpacing
import com.verbum.core.ui.theme.VerbumTheme
import com.verbum.feature.calendar.domain.model.CelebrationRank
import com.verbum.feature.calendar.domain.model.LiturgicalColor
import com.verbum.feature.calendar.domain.model.LiturgicalDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun LiturgicalCalendarScreen(
    onNavigateBack: () -> Unit,
    onOpenMissalForDate: ((LocalDate) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeSeason = (uiState as? CalendarUiState.Success)?.selectedDay?.season
        ?: LocalLiturgicalSeason.current

    // Adapts screen colors to the selected date's liturgical season; reverts automatically when popped!
    VerbumTheme(liturgicalSeason = activeSeason) {
        LiturgicalCalendarContent(
            uiState = uiState,
            onNavigateBack = onNavigateBack,
            onSelectDay = viewModel::selectDay,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onGoToToday = viewModel::goToToday,
            onOpenMissalForDate = onOpenMissalForDate,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiturgicalCalendarContent(
    uiState: CalendarUiState,
    onNavigateBack: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGoToToday: () -> Unit,
    onOpenMissalForDate: ((LocalDate) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Liturgical Calendar") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onGoToToday) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        modifier = modifier,
    ) { padding ->
        when (uiState) {
            is CalendarUiState.Loading -> VerbumLoadingState(modifier = Modifier.padding(padding))
            is CalendarUiState.Error -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text(uiState.message, color = MaterialTheme.colorScheme.error)
            }
            is CalendarUiState.Success -> {
                CalendarBody(
                    state = uiState,
                    onSelectDay = onSelectDay,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    onOpenMissalForDate = onOpenMissalForDate,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@Composable
private fun CalendarBody(
    state: CalendarUiState.Success,
    onSelectDay: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenMissalForDate: ((LocalDate) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VerbumSpacing.screenPadding, vertical = VerbumSpacing.md),
        verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md),
    ) {
        // Month navigation header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                onClick = onPreviousMonth,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = state.currentMonth.format(monthFormatter),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.isLoadingCalendar) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Surface(
                onClick = onNextMonth,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next month",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Day-of-week header
        val weekdays = listOf(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEach { dow ->
                Text(
                    text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Calendar grid (7 columns)
        val firstDayOffset = state.currentMonth.atDay(1).dayOfWeek.value % 7
        val totalCells = firstDayOffset + state.days.size
        val rows = (totalCells + 6) / 7

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = row * 7 + col
                        val dayIndex = cellIndex - firstDayOffset
                        if (dayIndex in state.days.indices) {
                            val day = state.days[dayIndex]
                            CalendarDayCell(
                                day = day,
                                isSelected = day.date == state.selectedDay.date,
                                isToday = day.date == state.today.date,
                                onClick = { onSelectDay(day.date) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f))

        // Selected day details card
        SelectedDayDetailsCard(
            day = state.selectedDay,
            onOpenMissalForDate = onOpenMissalForDate,
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CalendarDayCell(
    day: LiturgicalDay,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val swatch = liturgicalSwatchColor(day.liturgicalColor)

    Column(
        modifier = modifier
            .aspectRatio(0.95f)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "${day.date.dayOfMonth}",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
            ),
            color = textColor,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(swatch)
                .then(
                    if (day.liturgicalColor == LiturgicalColor.WHITE) {
                        Modifier.border(
                            0.8.dp,
                            if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            CircleShape,
                        )
                    } else {
                        Modifier
                    }
                ),
        )
    }
}

@Composable
private fun SelectedDayDetailsCard(
    day: LiturgicalDay,
    onOpenMissalForDate: ((LocalDate) -> Unit)?,
) {
    val swatch = liturgicalSwatchColor(day.liturgicalColor)
    val romanPsalter = listOf("I", "II", "III", "IV")

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(VerbumSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .then(
                            if (day.liturgicalColor == LiturgicalColor.WHITE) {
                                Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    CircleShape,
                                )
                            } else Modifier
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${day.liturgicalColor.displayName} · ${day.season.displayName}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                day.psalterWeek?.let { week ->
                    val label = if (week in 1..4) romanPsalter[week - 1] else "$week"
                    Text(
                        text = "Psalter $label",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = day.celebration,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CrimsonTextFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = day.rank.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                day.liturgicalYear?.takeIf { it.isNotBlank() }?.let { year ->
                    Text(
                        text = "•",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                    Text(
                        text = year.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val saint = day.saintOfDay
            if (!saint.isNullOrBlank() && !saint.equals(day.celebration, ignoreCase = true)) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .padding(top = 2.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = saint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (day.optionalMemorials.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "ALSO COMMEMORATED",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    day.optionalMemorials.forEach { memorial ->
                        Text(
                            text = "• $memorial",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            if (onOpenMissalForDate != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { onOpenMissalForDate(day.date) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalance,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Read Mass Readings",
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun liturgicalSwatchColor(color: LiturgicalColor): Color = when (color) {
    LiturgicalColor.WHITE -> Color.White
    LiturgicalColor.RED -> Color(0xFFC62828)
    LiturgicalColor.GREEN -> Color(0xFF2E7D32)
    LiturgicalColor.VIOLET -> Color(0xFF6A1B9A)
    LiturgicalColor.ROSE -> Color(0xFFD81B60)
    LiturgicalColor.GOLD -> Color(0xFFD4A017)
    LiturgicalColor.BLACK -> Color(0xFF212121)
}

@Preview(showBackground = true)
@Composable
private fun LiturgicalCalendarPreview(
    @PreviewParameter(VerbumPreviewVariantProvider::class) variant: VerbumPreviewVariant,
) {
    VerbumTheme(liturgicalSeason = variant.season, darkTheme = variant.darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            val today = LiturgicalDay(
                date = LocalDate.now(),
                season = variant.season,
                celebration = "Sunday of ${variant.season.displayName}",
                rank = CelebrationRank.SUNDAY,
                liturgicalColor = LiturgicalColor.GREEN,
            )
            LiturgicalCalendarContent(
                uiState = CalendarUiState.Success(
                    currentMonth = YearMonth.now(),
                    days = listOf(today),
                    selectedDay = today,
                    today = today,
                ),
                onNavigateBack = {},
                onSelectDay = {},
                onPreviousMonth = {},
                onNextMonth = {},
                onGoToToday = {},
                onOpenMissalForDate = {},
            )
        }
    }
}
