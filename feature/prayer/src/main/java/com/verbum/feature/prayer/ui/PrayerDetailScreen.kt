package com.verbum.feature.prayer.ui

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.verbum.core.common.model.ScriptureReferenceResolver
import com.verbum.core.common.model.ScriptureTargetSegment
import com.verbum.core.ui.components.VerbumErrorState
import com.verbum.core.ui.components.VerbumLoadingIndicator
import com.verbum.core.ui.theme.CrimsonTextFamily
import com.verbum.core.ui.theme.VerbumPreviewVariant
import com.verbum.core.ui.theme.VerbumPreviewVariantProvider
import com.verbum.core.ui.theme.VerbumSpacing
import com.verbum.core.ui.theme.VerbumTheme
import com.verbum.feature.prayer.data.NovenaProgress
import com.verbum.feature.prayer.domain.model.NovenaDay
import com.verbum.feature.prayer.domain.model.Prayer
import com.verbum.feature.prayer.domain.model.PrayerCategory
import com.verbum.feature.prayer.domain.model.RosaryMystery

private enum class PrayerLanguageMode(val label: String) {
    ENGLISH("English"),
    LATIN("Latin"),
    BOTH("Both"),
}

private enum class RosaryDecadeMode(val label: String) {
    STANDARD("Standard"),
    VERSE_PER_BEAD("Verse per Bead"),
}

@Composable
fun PrayerDetailScreen(
    onNavigateBack: () -> Unit,
    onOpenPassages: ((List<ScriptureTargetSegment>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: PrayerDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    PrayerDetailContent(
        uiState = uiState,
        onNavigateBack = onNavigateBack,
        onRetry = viewModel::retry,
        onToggleNovenaDay = viewModel::toggleNovenaDay,
        onResetNovena = viewModel::resetNovena,
        onMarkPrayedToday = viewModel::markPrayedToday,
        onOpenPassages = onOpenPassages,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrayerDetailContent(
    uiState: PrayerDetailUiState,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleNovenaDay: (Int) -> Unit,
    onResetNovena: () -> Unit,
    onMarkPrayedToday: () -> Unit,
    onOpenPassages: ((List<ScriptureTargetSegment>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var fontSizeSp by rememberSaveable { mutableFloatStateOf(19f) }
    var selectedNovenaDay by rememberSaveable { mutableIntStateOf(1) }
    var selectedMysteryNumber by rememberSaveable { mutableIntStateOf(1) }
    var activeBeadIndex by rememberSaveable { mutableIntStateOf(0) }
    var rosaryDecadeMode by rememberSaveable { mutableStateOf(RosaryDecadeMode.STANDARD) }
    var showOpeningPrayers by rememberSaveable { mutableStateOf(false) }
    var showClosingPrayers by rememberSaveable { mutableStateOf(false) }
    var completedMysteries by remember { mutableStateOf(setOf<Int>()) }
    var languageMode by rememberSaveable { mutableStateOf(PrayerLanguageMode.ENGLISH) }
    var initializedNovenaDay by rememberSaveable { mutableStateOf(false) }

    val loaded = uiState as? PrayerDetailUiState.Loaded
    LaunchedEffect(loaded?.prayer?.id) {
        if (loaded != null && loaded.prayer.isNovena && !initializedNovenaDay) {
            selectedNovenaDay = loaded.novenaProgress.nextDayNumber
            initializedNovenaDay = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = loaded?.prayer?.title ?: "Prayer",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(15f) },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text("A-", style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(
                        onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(28f) },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Text("A+", style = MaterialTheme.typography.labelLarge)
                    }
                    if (loaded != null) {
                        IconButton(
                            onClick = {
                                val payload = buildSharePayload(
                                    prayer = loaded.prayer,
                                    selectedMysteryNumber = selectedMysteryNumber,
                                    selectedNovenaDay = selectedNovenaDay,
                                )
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, loaded.prayer.title)
                                    putExtra(Intent.EXTRA_TEXT, payload)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Prayer"))
                            }
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share prayer")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        modifier = modifier,
    ) { innerPadding ->
        when (uiState) {
            is PrayerDetailUiState.Loading -> VerbumLoadingIndicator(
                modifier = Modifier.padding(innerPadding),
            )
            is PrayerDetailUiState.Error -> VerbumErrorState(
                message = uiState.message,
                onRetry = onRetry,
                modifier = Modifier.padding(innerPadding),
            )
            is PrayerDetailUiState.Loaded -> {
                val prayer = uiState.prayer
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = VerbumSpacing.screenPadding, vertical = VerbumSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(VerbumSpacing.lg),
                ) {
                    // Header Badges + Title
                    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    text = "${prayer.category.emoji} ${prayer.category.displayName.uppercase()}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        letterSpacing = 1.2.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                            prayer.seasonRecommendation?.let { seasonRec ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                ) {
                                    Text(
                                        text = seasonRec.displayName.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            letterSpacing = 0.8.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = prayer.title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = CrimsonTextFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        val source = prayer.source
                        if (!source.isNullOrBlank() && source != "Traditional") {
                            Text(
                                text = "Source: $source",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Specialized devotional layout
                    when {
                        prayer.isScripturalRosary -> {
                            ScripturalRosarySection(
                                prayer = prayer,
                                fontSizeSp = fontSizeSp,
                                selectedMysteryNumber = selectedMysteryNumber,
                                activeBeadIndex = activeBeadIndex,
                                decadeMode = rosaryDecadeMode,
                                showOpeningPrayers = showOpeningPrayers,
                                showClosingPrayers = showClosingPrayers,
                                completedMysteries = completedMysteries,
                                onSelectMystery = { num ->
                                    selectedMysteryNumber = num
                                    activeBeadIndex = 0
                                },
                                onSelectBead = { activeBeadIndex = it },
                                onSelectDecadeMode = { rosaryDecadeMode = it },
                                onToggleOpening = { showOpeningPrayers = !showOpeningPrayers },
                                onToggleClosing = { showClosingPrayers = !showClosingPrayers },
                                onToggleDecadeComplete = { num ->
                                    val updated = completedMysteries.toMutableSet()
                                    if (num in updated) {
                                        updated.remove(num)
                                    } else {
                                        updated.add(num)
                                        if (updated.size == prayer.rosaryMysteries.size) {
                                            onMarkPrayedToday()
                                        }
                                    }
                                    completedMysteries = updated
                                },
                                onAdvanceToNextMystery = { currentNum ->
                                    completedMysteries = completedMysteries + currentNum
                                    if (currentNum < prayer.rosaryMysteries.size) {
                                        selectedMysteryNumber = currentNum + 1
                                        activeBeadIndex = 0
                                    }
                                },
                                onOpenPassages = onOpenPassages,
                            )
                        }
                        prayer.isNovena && prayer.novenaDays.isNotEmpty() -> {
                            NovenaSection(
                                prayer = prayer,
                                fontSizeSp = fontSizeSp,
                                selectedDayNumber = selectedNovenaDay,
                                progress = uiState.novenaProgress,
                                onSelectDay = { selectedNovenaDay = it },
                                onToggleDayComplete = onToggleNovenaDay,
                                onResetNovena = {
                                    onResetNovena()
                                    selectedNovenaDay = 1
                                },
                                onOpenPassages = onOpenPassages,
                            )
                        }
                        else -> {
                            StandardPrayerSection(
                                prayer = prayer,
                                fontSizeSp = fontSizeSp,
                                languageMode = languageMode,
                                hasPrayedToday = uiState.hasPrayedToday,
                                onLanguageModeChange = { languageMode = it },
                                onMarkPrayedToday = onMarkPrayedToday,
                            )
                        }
                    }

                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScripturalRosarySection(
    prayer: Prayer,
    fontSizeSp: Float,
    selectedMysteryNumber: Int,
    activeBeadIndex: Int,
    decadeMode: RosaryDecadeMode,
    showOpeningPrayers: Boolean,
    showClosingPrayers: Boolean,
    completedMysteries: Set<Int>,
    onSelectMystery: (Int) -> Unit,
    onSelectBead: (Int) -> Unit,
    onSelectDecadeMode: (RosaryDecadeMode) -> Unit,
    onToggleOpening: () -> Unit,
    onToggleClosing: () -> Unit,
    onToggleDecadeComplete: (Int) -> Unit,
    onAdvanceToNextMystery: (Int) -> Unit,
    onOpenPassages: ((List<ScriptureTargetSegment>) -> Unit)?,
) {
    val activeMystery = prayer.rosaryMysteries.firstOrNull { it.number == selectedMysteryNumber }
        ?: prayer.rosaryMysteries.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md)) {
        // Collapsible Opening Prayers
        CollapsibleRosaryCard(
            title = "Opening Prayers",
            subtitle = "Sign of the Cross · Apostles' Creed · Our Father · 3 Hail Marys · Glory Be",
            isExpanded = showOpeningPrayers,
            onToggle = onToggleOpening,
        ) {
            RosaryStepRow("1. Sign of the Cross", "In the name of the Father, and of the Son, and of the Holy Spirit. Amen.")
            RosaryStepRow("2. Apostles' Creed", "I believe in God, the Father Almighty, Creator of heaven and earth, and in Jesus Christ, His only Son, our Lord, who was conceived by the Holy Spirit, born of the Virgin Mary, suffered under Pontius Pilate, was crucified, died and was buried; He descended into hell; on the third day He rose again from the dead; He ascended into heaven, and is seated at the right hand of God the Father Almighty; from there He will come to judge the living and the dead. I believe in the Holy Spirit, the holy Catholic Church, the communion of saints, the forgiveness of sins, the resurrection of the body, and life everlasting. Amen.")
            RosaryStepRow("3. Our Father", "Offer for the intentions of the Holy Father and the Church.")
            RosaryStepRow("4. Three Hail Marys", "For an increase in the theological virtues of Faith, Hope, and Charity.")
            RosaryStepRow("5. Glory Be", "Glory be to the Father, and to the Son, and to the Holy Spirit. As it was in the beginning, is now, and ever shall be, world without end. Amen.")
        }

        // Mystery Selector + Progress Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(VerbumSpacing.md),
                verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "SCRIPTURAL MYSTERIES",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.3.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${completedMysteries.size} of ${prayer.rosaryMysteries.size} Decades",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LinearProgressIndicator(
                    progress = {
                        completedMysteries.size.toFloat() / prayer.rosaryMysteries.size.coerceAtLeast(1).toFloat()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(prayer.rosaryMysteries, key = { it.number }) { mystery ->
                        val isSelected = mystery.number == selectedMysteryNumber
                        val isDone = mystery.number in completedMysteries
                        Surface(
                            onClick = { onSelectMystery(mystery.number) },
                            shape = CircleShape,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isDone -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (isDone) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = ordinalLabel(mystery.number),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isDone -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Mystery Detail Card
        if (activeMystery != null) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(VerbumSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md),
                ) {
                    // Header row: Mystery ordinal + Fruit of the Mystery
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${ordinalLabel(activeMystery.number).uppercase()} MYSTERY",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    letterSpacing = 1.3.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Eco,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = activeMystery.fruit,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }

                        Text(
                            text = activeMystery.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    // Primary Sacred Scripture Box + Clickable Bible deep-link
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(VerbumSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoStories,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "SACRED SCRIPTURE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.1.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                ScriptureReferencePill(
                                    reference = activeMystery.scriptureRef,
                                    onOpenPassages = onOpenPassages,
                                )
                            }

                            Text(
                                text = "\u201C${activeMystery.scripturePassage}\u201D",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = CrimsonTextFamily,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = (fontSizeSp - 1f).coerceAtLeast(16f).sp,
                                    lineHeight = ((fontSizeSp - 1f).coerceAtLeast(16f) * 1.45f).sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    // Meditation
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "MEDITATION",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = activeMystery.meditation,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = CrimsonTextFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.48f).sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f))

                    // Decade Prayer Guide (Standard vs Verse per Bead — full width, untruncated!)
                    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm)) {
                        Text(
                            text = "DECADE GUIDE",
                            style = MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            RosaryDecadeMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = decadeMode == mode,
                                    onClick = { onSelectDecadeMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = RosaryDecadeMode.entries.size,
                                    ),
                                ) {
                                    Text(
                                        text = mode.label,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (decadeMode == RosaryDecadeMode.STANDARD) {
                            StandardDecadeGuide(
                                mystery = activeMystery,
                                activeBeadIndex = activeBeadIndex,
                                fontSizeSp = fontSizeSp,
                                onSelectBead = onSelectBead,
                            )
                        } else {
                            BeadByBeadDecadeGuide(
                                mystery = activeMystery,
                                activeBeadIndex = activeBeadIndex,
                                fontSizeSp = fontSizeSp,
                                onSelectBead = onSelectBead,
                                onOpenPassages = onOpenPassages,
                            )
                        }
                    }

                    // Closing Petition & Decade Completion
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(VerbumSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "DECADE CLOSING · GLORY BE & FATIMA PRAYER",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = activeMystery.closingPetition,
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    val isDecadeComplete = activeMystery.number in completedMysteries
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
                    ) {
                        Button(
                            onClick = { onToggleDecadeComplete(activeMystery.number) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDecadeComplete) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (isDecadeComplete) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (isDecadeComplete) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isDecadeComplete) {
                                    "${ordinalLabel(activeMystery.number)} Decade Prayed"
                                } else {
                                    "Complete ${ordinalLabel(activeMystery.number)} Decade"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (activeMystery.number < prayer.rosaryMysteries.size) {
                            Surface(
                                onClick = { onAdvanceToNextMystery(activeMystery.number) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Next",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Closing Prayers
        CollapsibleRosaryCard(
            title = "Closing Prayers",
            subtitle = "Hail, Holy Queen (Salve Regina) · Concluding Rosary Collect",
            isExpanded = showClosingPrayers,
            onToggle = onToggleClosing,
        ) {
            RosaryStepRow(
                label = "Hail, Holy Queen (Salve Regina)",
                body = "Hail, holy Queen, Mother of mercy, our life, our sweetness, and our hope. To thee do we cry, poor banished children of Eve. To thee do we send up our sighs, mourning and weeping in this valley of tears. Turn then, most gracious advocate, thine eyes of mercy toward us, and after this our exile, show unto us the blessed fruit of thy womb, Jesus. O clement, O loving, O sweet Virgin Mary.\n\nV. Pray for us, O holy Mother of God.\nR. That we may be made worthy of the promises of Christ.",
            )
            RosaryStepRow(
                label = "Concluding Prayer",
                body = "O God, whose only-begotten Son, by His life, death, and resurrection, has purchased for us the rewards of eternal life, grant, we beseech Thee, that meditating upon these mysteries of the Most Holy Rosary of the Blessed Virgin Mary, we may imitate what they contain and obtain what they promise, through the same Christ our Lord. Amen.",
            )
        }
    }
}

@Composable
private fun StandardDecadeGuide(
    mystery: RosaryMystery,
    activeBeadIndex: Int,
    fontSizeSp: Float,
    onSelectBead: (Int) -> Unit,
) {
    val safeIndex = activeBeadIndex.coerceIn(0, 9)
    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm)) {
        Text(
            text = "Standard form (Rosarium Virginis Mariae §§29–33): pause briefly in silence after the Scripture above, then pray 1 Our Father and 10 Hail Marys contemplating the mystery.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        BeadRow(count = 10, activeIndex = safeIndex, onSelectBead = onSelectBead)

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(VerbumSpacing.md),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "HAIL MARY ${safeIndex + 1} OF 10",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                val hailMary = if (!mystery.clausula.isNullOrBlank()) {
                    "Hail Mary, full of grace, the Lord is with thee. Blessed art thou amongst women, and blessed is the fruit of thy womb, Jesus — ${mystery.clausula}. Holy Mary, Mother of God, pray for us sinners, now and at the hour of our death. Amen."
                } else {
                    "Hail Mary, full of grace, the Lord is with thee. Blessed art thou amongst women, and blessed is the fruit of thy womb, Jesus. Holy Mary, Mother of God, pray for us sinners, now and at the hour of our death. Amen."
                }
                Text(
                    text = hailMary,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = CrimsonTextFamily,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.45f).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        BeadStepControls(
            safeIndex = safeIndex,
            total = 10,
            nextLabel = "Next Hail Mary (${safeIndex + 2}/10)",
            completeLabel = "10/10 — pray Glory Be & Fatima Prayer",
            onPrevious = { onSelectBead((safeIndex - 1).coerceAtLeast(0)) },
            onNext = { onSelectBead((safeIndex + 1).coerceAtMost(9)) },
        )
    }
}

@Composable
private fun BeadByBeadDecadeGuide(
    mystery: RosaryMystery,
    activeBeadIndex: Int,
    fontSizeSp: Float,
    onSelectBead: (Int) -> Unit,
    onOpenPassages: ((List<ScriptureTargetSegment>) -> Unit)?,
) {
    val total = mystery.decadeVerses.size.coerceAtLeast(1)
    val safeIndex = activeBeadIndex.coerceIn(0, total - 1)
    val verse = mystery.decadeVerses.getOrNull(safeIndex) ?: mystery.scripturePassage

    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm)) {
        Text(
            text = "Optional Scriptural Rosary devotional aid: meditate on one verbatim Scripture verse before each Hail Mary.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        BeadRow(count = total, activeIndex = safeIndex, onSelectBead = onSelectBead)

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(VerbumSpacing.md),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "HAIL MARY ${safeIndex + 1} OF $total",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    extractTrailingReference(verse)?.let { beadRef ->
                        ScriptureReferencePill(
                            reference = beadRef,
                            onOpenPassages = onOpenPassages,
                        )
                    }
                }

                Text(
                    text = verse,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = CrimsonTextFamily,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.48f).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = "Hail Mary, full of grace, the Lord is with thee\u2026",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        BeadStepControls(
            safeIndex = safeIndex,
            total = total,
            nextLabel = "Next Bead (${safeIndex + 2}/$total)",
            completeLabel = "Decade complete — pray Glory Be",
            onPrevious = { onSelectBead((safeIndex - 1).coerceAtLeast(0)) },
            onNext = { onSelectBead((safeIndex + 1).coerceAtMost(total - 1)) },
        )
    }
}

@Composable
private fun BeadRow(
    count: Int,
    activeIndex: Int,
    onSelectBead: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (idx in 0 until count) {
            val isCurrent = idx == activeIndex
            val isPassed = idx < activeIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isCurrent -> MaterialTheme.colorScheme.primary
                            isPassed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        }
                    )
                    .clickable { onSelectBead(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${idx + 1}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = when {
                        isCurrent -> MaterialTheme.colorScheme.onPrimary
                        isPassed -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun BeadStepControls(
    safeIndex: Int,
    total: Int,
    nextLabel: String,
    completeLabel: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onPrevious,
            enabled = safeIndex > 0,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (safeIndex > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                )
                Text(
                    text = "Previous",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (safeIndex > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                )
            }
        }

        if (safeIndex < total - 1) {
            Surface(
                onClick = onNext,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = nextLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        } else {
            Text(
                text = completeLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CollapsibleRosaryCard(
    title: String,
    subtitle: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(VerbumSpacing.md),
            verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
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
                content()
            }
        }
    }
}

@Composable
private fun RosaryStepRow(label: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun NovenaSection(
    prayer: Prayer,
    fontSizeSp: Float,
    selectedDayNumber: Int,
    progress: NovenaProgress,
    onSelectDay: (Int) -> Unit,
    onToggleDayComplete: (Int) -> Unit,
    onResetNovena: () -> Unit,
    onOpenPassages: ((List<ScriptureTargetSegment>) -> Unit)?,
) {
    val activeDay: NovenaDay? = prayer.novenaDays.firstOrNull { it.dayNumber == selectedDayNumber }
        ?: prayer.novenaDays.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md)) {
        // Progress Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(VerbumSpacing.md),
                verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "NOVENA PROGRESS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.3.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${progress.completedDays.size} of ${prayer.novenaDays.size} Days",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                LinearProgressIndicator(
                    progress = {
                        progress.completedDays.size.toFloat() / prayer.novenaDays.size.coerceAtLeast(1).toFloat()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(prayer.novenaDays, key = { it.dayNumber }) { day ->
                        val isSelected = day.dayNumber == selectedDayNumber
                        val isCompleted = day.dayNumber in progress.completedDays
                        Surface(
                            onClick = { onSelectDay(day.dayNumber) },
                            shape = CircleShape,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isCompleted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (isCompleted) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = "Day ${day.dayNumber}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isCompleted -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Day Card
        if (activeDay != null) {
            val isCompleted = activeDay.dayNumber in progress.completedDays
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(VerbumSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "DAY ${activeDay.dayNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        activeDay.scriptureRef?.takeIf { it.isNotBlank() }?.let { ref ->
                            ScriptureReferencePill(reference = ref, onOpenPassages = onOpenPassages)
                        }
                    }

                    Text(
                        text = activeDay.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    if (activeDay.intention.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(VerbumSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "DAILY INTENTION",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = activeDay.intention,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Text(
                        text = activeDay.prayerText,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = CrimsonTextFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.52f).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
                    ) {
                        Button(
                            onClick = { onToggleDayComplete(activeDay.dayNumber) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCompleted) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (isCompleted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCompleted) "Day ${activeDay.dayNumber} Completed" else "Mark Day ${activeDay.dayNumber} Complete",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (isCompleted && activeDay.dayNumber < prayer.novenaDays.size) {
                            Surface(
                                onClick = { onSelectDay(activeDay.dayNumber + 1) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "Next",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // About This Novena Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(VerbumSpacing.md),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "ABOUT THIS NOVENA",
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = prayer.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                prayer.latinText?.let { latin ->
                    Text(
                        text = latin,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = CrimsonTextFamily,
                            fontStyle = FontStyle.Italic,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (progress.completedDays.isNotEmpty()) {
                    TextButton(
                        onClick = onResetNovena,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Text(
                            text = "Reset Novena Progress",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StandardPrayerSection(
    prayer: Prayer,
    fontSizeSp: Float,
    languageMode: PrayerLanguageMode,
    hasPrayedToday: Boolean,
    onLanguageModeChange: (PrayerLanguageMode) -> Unit,
    onMarkPrayedToday: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(VerbumSpacing.md)) {
        if (prayer.latinText != null) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PrayerLanguageMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = languageMode == mode,
                        onClick = { onLanguageModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = PrayerLanguageMode.entries.size,
                        ),
                    ) {
                        Text(mode.label, maxLines = 1)
                    }
                }
            }
        }

        if (languageMode == PrayerLanguageMode.ENGLISH || languageMode == PrayerLanguageMode.BOTH || prayer.latinText == null) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(VerbumSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
                ) {
                    if (languageMode == PrayerLanguageMode.BOTH) {
                        Text(
                            text = "ENGLISH",
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = prayer.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = CrimsonTextFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.52f).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        if (prayer.latinText != null && (languageMode == PrayerLanguageMode.LATIN || languageMode == PrayerLanguageMode.BOTH)) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(VerbumSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(VerbumSpacing.sm),
                ) {
                    Text(
                        text = "LATIN",
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = prayer.latinText,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = CrimsonTextFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.52f).sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    )
                }
            }
        }

        Button(
            onClick = onMarkPrayedToday,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (hasPrayedToday) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = if (hasPrayedToday) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(
                imageVector = if (hasPrayedToday) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = if (hasPrayedToday) "Prayed Today" else "Mark as Prayed Today")
        }
    }
}

@Composable
private fun ScriptureReferencePill(
    reference: String,
    onOpenPassages: ((List<ScriptureTargetSegment>) -> Unit)?,
) {
    val segments = remember(reference) { ScriptureReferenceResolver.resolveScriptureSegments(reference) }
    val clickable = onOpenPassages != null && segments.isNotEmpty()
    Surface(
        onClick = { if (clickable) onOpenPassages?.invoke(segments) },
        enabled = clickable,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = reference,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
            if (clickable) {
                Icon(
                    imageVector = Icons.Outlined.NorthEast,
                    contentDescription = "Read in Bible",
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun extractTrailingReference(beadText: String): String? {
    val open = beadText.lastIndexOf('(')
    val close = beadText.lastIndexOf(')')
    if (open < 0 || close <= open) return null
    val candidate = beadText.substring(open + 1, close).trim()
    return candidate.takeIf { ScriptureReferenceResolver.resolveScriptureSegments(it).isNotEmpty() }
}

private fun ordinalLabel(number: Int): String = when (number) {
    1 -> "1st"
    2 -> "2nd"
    3 -> "3rd"
    4 -> "4th"
    5 -> "5th"
    else -> "${number}th"
}

private fun buildSharePayload(
    prayer: Prayer,
    selectedMysteryNumber: Int,
    selectedNovenaDay: Int,
): String {
    val sb = StringBuilder().append(prayer.title).append("\n\n")
    when {
        prayer.isScripturalRosary -> {
            val mystery = prayer.rosaryMysteries.firstOrNull { it.number == selectedMysteryNumber }
                ?: prayer.rosaryMysteries.firstOrNull()
            if (mystery != null) {
                sb.append("${ordinalLabel(mystery.number)} Mystery: ${mystery.title}\n")
                sb.append("Fruit of the Mystery: ${mystery.fruit}\n")
                sb.append("Scripture (${mystery.scriptureRef}):\n${mystery.scripturePassage}\n\n")
                sb.append("${mystery.meditation}\n\n")
                sb.append(mystery.closingPetition)
            }
        }
        prayer.isNovena && prayer.novenaDays.isNotEmpty() -> {
            val day = prayer.novenaDays.firstOrNull { it.dayNumber == selectedNovenaDay }
                ?: prayer.novenaDays.firstOrNull()
            if (day != null) {
                sb.append("Day ${day.dayNumber}: ${day.title}\n")
                if (day.intention.isNotBlank()) sb.append("Intention: ${day.intention}\n\n")
                sb.append(day.prayerText)
                day.scriptureRef?.let { sb.append("\n($it)") }
            }
        }
        else -> sb.append(prayer.text)
    }
    prayer.latinText?.let { sb.append("\n\n— Latin —\n$it") }
    sb.append("\n\n— Shared from Verbum Dei")
    return sb.toString()
}

@Preview(showBackground = true)
@Composable
private fun PrayerDetailPreview(
    @PreviewParameter(VerbumPreviewVariantProvider::class) variant: VerbumPreviewVariant,
) {
    VerbumTheme(liturgicalSeason = variant.season, darkTheme = variant.darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PrayerDetailContent(
                uiState = PrayerDetailUiState.Loaded(
                    prayer = Prayer(
                        id = "hail_mary",
                        title = "Hail Mary",
                        category = PrayerCategory.DEVOTION,
                        text = "Hail Mary, full of grace, the Lord is with thee.",
                        latinText = "Ave Maria, gratia plena, Dominus tecum.",
                    ),
                ),
                onNavigateBack = {},
                onRetry = {},
                onToggleNovenaDay = {},
                onResetNovena = {},
                onMarkPrayedToday = {},
                onOpenPassages = {},
            )
        }
    }
}
