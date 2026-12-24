package com.cookora.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.cookora.R
import com.cookora.domain.logic.Achievement
import com.cookora.domain.logic.DailyQuest
import com.cookora.domain.logic.Progress
import com.cookora.domain.logic.ProgressCalculator
import com.cookora.domain.model.DiaryEntry
import com.cookora.domain.model.Recipe
import com.cookora.domain.repository.JourneyRepository
import com.cookora.domain.repository.PreferencesRepository
import com.cookora.domain.repository.RecipeRepository
import com.cookora.ui.components.DishImage
import com.cookora.ui.components.EmptyState
import com.cookora.ui.components.GlassCard
import com.cookora.ui.components.ProgressRing
import com.cookora.ui.components.RoundIconButton
import com.cookora.ui.components.SecondaryButton
import com.cookora.ui.components.SectionTitle
import com.cookora.ui.components.dishBrush
import com.cookora.ui.cook.ShareableCard
import com.cookora.ui.currentLocale
import com.cookora.ui.date
import com.cookora.ui.emoji
import com.cookora.ui.formatNumber
import com.cookora.ui.label
import com.cookora.ui.money
import com.cookora.ui.stateWhileVisible
import com.cookora.ui.theme.Brand
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class ProfileState(
    val name: String,
    val progress: Progress,
    val diary: List<DiaryEntry>,
    val cookedDays: Set<LocalDate>,
    val recipes: Map<String, Recipe>,
)

private fun DiaryEntry.day(): LocalDate = cookedAt.atZone(ZoneId.systemDefault()).toLocalDate()

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val journey: JourneyRepository,
    recipes: RecipeRepository,
    preferences: PreferencesRepository,
) : ViewModel() {
    val state = combine(journey.diary, recipes.recipes, preferences.preferences) { diary, all, prefs ->
        ProfileState(
            name = prefs.name,
            progress = ProgressCalculator.calculate(diary, LocalDate.now(), ZoneId.systemDefault()),
            diary = diary.sortedByDescending { it.cookedAt },
            cookedDays = diary.map { it.day() }.toSet(),
            recipes = all.associateBy { it.id },
        )
    }.stateWhileVisible<ProfileState?>(this, null)

    fun delete(entry: DiaryEntry) {
        viewModelScope.launch { journey.delete(entry.id) }
    }
}

@Composable
fun ProfileScreen(onSettings: () -> Unit, onFavorites: () -> Unit, onRecipe: (String) -> Unit, viewModel: ProfileViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<DiaryEntry?>(null) }
    val ready = state ?: return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item("title") {
                Row(Modifier.statusBarsPadding().padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.journey_title), Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.displaySmall,
                    )
                    RoundIconButton(Icons.Rounded.Favorite, stringResource(R.string.favorites), onFavorites)
                    RoundIconButton(Icons.Rounded.Settings, stringResource(R.string.settings), onSettings)
                }
            }
            item("level") { LevelCard(ready.name, ready.progress) }
            item("stats") { Stats(ready.progress) }
            item("quests") { Quests(ready.progress.questsDone) }
            item("calendar") { CookingCalendar(ready.cookedDays) }
            item("achievements") { Achievements(ready.progress.achievements) }
            item("diary") { SectionTitle(stringResource(R.string.diary)) }
            if (ready.diary.isEmpty()) {
                item("empty") { EmptyState(stringResource(R.string.diary_empty)) { Mascot(MascotMood.COOKING, Modifier.size(200.dp)) } }
            }
            items(ready.diary, key = { it.id }) { entry ->
                DiaryRow(entry, ready.recipes[entry.recipeId], { opened = entry }, Modifier.animateItem())
            }
        }
    }
    opened?.let { entry ->
        DiarySheet(
            entry, ready.recipes[entry.recipeId], { opened = null },
            {
                opened = null
                onRecipe(entry.recipeId)
            },
        ) {
            viewModel.delete(entry)
            opened = null
        }
    }
}

@Composable
private fun LevelCard(name: String, progress: Progress) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(Brand.action).padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ProgressRing(progress.levelFraction, Modifier.size(124.dp), Brand.Apricot, 10.dp) {
            Mascot(MascotMood.CELEBRATING, Modifier.size(96.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (name.isNotBlank()) Text(name, color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(progress.level.label), color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.xp, progress.xp), color = Brand.Apricot, style = MaterialTheme.typography.titleMedium)
            progress.level.next?.let {
                Text(
                    stringResource(R.string.xp_to_next, it.minXp - progress.xp), color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Stats(progress: Progress) {
    val locale = currentLocale()
    val rating = if (progress.averageRating > 0) formatNumber(progress.averageRating, locale) else "–"
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("🔥", progress.streakDays.toString(), R.string.stat_streak, Modifier.weight(1f))
            Stat("🍽️", progress.dishes.toString(), R.string.stat_dishes, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("⏱️", formatNumber(progress.totalMinutes / 60.0, locale), R.string.stat_hours, Modifier.weight(1f))
            Stat("⭐", rating, R.string.stat_rating, Modifier.weight(1f))
            Stat("💶", money(progress.totalCostEur), R.string.stat_spent, Modifier.weight(1.3f))
        }
    }
}

@Composable
private fun Stat(emoji: String, value: String, label: Int, modifier: Modifier) {
    GlassCard(modifier.semantics(mergeDescendants = true) {}, padding = PaddingValues(14.dp)) {
        Text(emoji)
        Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Quests(done: Set<DailyQuest>) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.quests))
        DailyQuest.entries.forEach { quest ->
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(if (quest in done) "✅" else "⬜")
                Text(stringResource(quest.label), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun CookingCalendar(cooked: Set<LocalDate>) {
    val locale = currentLocale()
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous), { month = month.minusMonths(1) })
            Text(
                "${month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }} ${month.year}",
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            )
            RoundIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next), { month = month.plusMonths(1) })
        }
        Row(Modifier.padding(top = 10.dp)) {
            repeat(7) {
                Text(
                    firstDay.plus(it.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, locale), Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                )
            }
        }
        val offset = Math.floorMod(month.atDay(1).dayOfWeek.value - firstDay.value, 7)
        val rows = (offset + month.lengthOfMonth() + 6) / 7
        repeat(rows) { row ->
            Row {
                repeat(7) { column ->
                    val number = row * 7 + column - offset + 1
                    val day = if (number in 1..month.lengthOfMonth()) month.atDay(number) else null
                    DayCell(day, day in cooked, day == today, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate?, cooked: Boolean, today: Boolean, modifier: Modifier) {
    val dish = stringResource(R.string.stat_dishes)
    val background = when {
        cooked -> MaterialTheme.colorScheme.primary
        today -> MaterialTheme.colorScheme.secondaryContainer
        else -> Color.Transparent
    }
    Box(modifier.aspectRatio(1f).padding(3.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        if (day != null) {
            Text(
                day.dayOfMonth.toString(),
                if (cooked) Modifier.semantics { contentDescription = "${day.dayOfMonth}, $dish" } else Modifier,
                color = if (cooked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Achievements(earned: Set<Achievement>) {
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle(stringResource(R.string.achievements), action = "${earned.size}/${Achievement.entries.size}")
        FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), maxItemsInEachRow = 4, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Achievement.entries.forEach { item ->
                val has = item in earned
                Column(
                    Modifier.weight(1f).alpha(if (has) 1f else 0.4f).semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier.size(58.dp).clip(CircleShape).background(
                            if (has) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        contentAlignment = Alignment.Center,
                    ) { Text(item.emoji, style = MaterialTheme.typography.headlineSmall) }
                    Text(stringResource(item.label), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun DiaryRow(entry: DiaryEntry, recipe: Recipe?, onClick: () -> Unit, modifier: Modifier) {
    GlassCard(modifier.fillMaxWidth(), onClick, PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val frame = Modifier.size(84.dp).clip(MaterialTheme.shapes.medium)
            when {
                entry.photoPath != null -> AsyncImage(entry.photoPath, null, frame, contentScale = ContentScale.Crop)
                recipe != null -> DishImage(recipe, frame.background(dishBrush(recipe)).padding(4.dp))
                else -> Box(frame.background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) { Text("🍽️") }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(recipe?.title ?: entry.recipeTitle, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("★".repeat(entry.rating), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                Text(
                    "${date(entry.day())}  ·  ≈ ${money(entry.costEur)}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiarySheet(entry: DiaryEntry, recipe: Recipe?, onDismiss: () -> Unit, onOpen: () -> Unit, onDelete: () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (recipe != null) {
                ShareableCard(recipe, entry.photoPath, entry.rating, null)
            } else {
                Text(entry.recipeTitle, style = MaterialTheme.typography.headlineMedium)
            }
            Text(
                listOf(
                    date(entry.day()),
                    stringResource(R.string.minutes_short, entry.minutes),
                    "${entry.kcalPerServing} ${stringResource(R.string.kcal)}",
                    "≈ ${money(entry.costEur)}",
                ).joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (entry.note.isNotEmpty()) Text(entry.note, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.delete), onDelete, Modifier.weight(1f))
                if (recipe != null) SecondaryButton(stringResource(R.string.steps), onOpen, Modifier.weight(1f))
            }
        }
    }
}
