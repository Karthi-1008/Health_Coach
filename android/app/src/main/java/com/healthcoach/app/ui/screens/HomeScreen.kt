@file:OptIn(ExperimentalMaterial3Api::class)

package com.healthcoach.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.healthcoach.app.core.Category
import com.healthcoach.app.core.Factor
import com.healthcoach.app.core.Meal
import com.healthcoach.app.core.MiniFactor
import com.healthcoach.app.core.Summary
import com.healthcoach.app.ui.AppViewModel
import com.healthcoach.app.ui.UiState
import com.healthcoach.app.ui.components.CategoryFlashCard
import com.healthcoach.app.ui.components.FactorDetailDialog
import com.healthcoach.app.ui.components.FactorMiniCard
import com.healthcoach.app.ui.components.FactorRow
import com.healthcoach.app.ui.components.NumberDialog
import com.healthcoach.app.ui.components.ProgressRing
import com.healthcoach.app.ui.components.fmt
import com.healthcoach.app.ui.components.greeting
import com.healthcoach.app.ui.theme.Palette
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One scrollable dashboard: summary, quick logging, "for you" factors, flashcards per category, today's meals. */
@Composable
fun HomeScreen(ui: UiState, vm: AppViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val dash = ui.dashboard

    LaunchedEffect(ui.error) {
        ui.error?.let {
            snackbar.showSnackbar(it)
            vm.dismissError()
        }
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!vm.askedNotifications) {
            vm.markNotificationsAsked()
            if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var quick by remember { mutableStateOf<Triple<String, String, String>?>(null) } // kind, title, unit
    var editing by remember { mutableStateOf<Meal?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = vm::openChat,
                icon = { Icon(Icons.Filled.Mic, contentDescription = null) },
                text = { Text("Talk or type") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header") { Header(ui, vm) }

            if (dash == null) {
                item(key = "loading") {
                    Text("Loading your day…", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                }
            } else {
                item(key = "summary") { SummaryCard(dash.summary) }

                item(key = "quick") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Quick log", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { AssistChip(onClick = { vm.logLifestyle("water", 250.0) }, label = { Text("+250 ml water") }) }
                            item { AssistChip(onClick = { vm.logLifestyle("water", 500.0) }, label = { Text("+500 ml water") }) }
                            item { AssistChip(onClick = { quick = Triple("sleep", "Hours slept last night", "hours") }, label = { Text("Sleep") }) }
                            item { AssistChip(onClick = { quick = Triple("activity", "Minutes of exercise", "minutes") }, label = { Text("Exercise") }) }
                            item { AssistChip(onClick = { quick = Triple("steps", "Steps today", "steps") }, label = { Text("Steps") }) }
                            item { AssistChip(onClick = { quick = Triple("weight", "Your weight", "kg") }, label = { Text("Weight") }) }
                        }
                    }
                }

                if (dash.forYou.isNotEmpty()) {
                    item(key = "foryou") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("For you today", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "The factors that matter most for your profile.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                                items(dash.forYou, key = { it.id }) { f -> FactorMiniCard(f, onClick = { vm.openFactor(f) }) }
                            }
                        }
                    }
                }

                items(dash.categories, key = { it.id }) { cat ->
                    CategoryFlashCard(cat, onFactor = vm::openFactor, onSeeAll = vm::showCategory)
                }

                item(key = "meals_h") { Text("Today's meals", style = MaterialTheme.typography.titleMedium) }
                if (ui.meals.isEmpty()) {
                    item(key = "meals_empty") {
                        Text(
                            "Nothing logged yet. Tap Talk or type and tell me what you ate.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(ui.meals, key = { it.id }) { m -> MealRow(m, onEdit = { editing = m }, onDelete = { vm.deleteMeal(m.id) }) }
                }
                item(key = "disclaimer") {
                    Text(
                        "Health Coach gives general guidance and is not medical advice. Values marked estimated are approximate.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    quick?.let { (kind, title, unit) ->
        NumberDialog(title = title, unit = unit, onDismiss = { quick = null }, onConfirm = { v ->
            vm.logLifestyle(kind, v)
            quick = null
        })
    }
    editing?.let { m ->
        NumberDialog(title = "Quantity of ${m.name}", unit = "grams", initial = fmt(m.grams), onDismiss = { editing = null }, onConfirm = { v ->
            vm.updateMeal(m.id, v)
            editing = null
        })
    }

    // Detail popup for one factor (fresh values are looked up so the popup follows live updates).
    ui.selected?.let { sel ->
        val fresh = dash?.categories?.flatMap { it.factors }?.firstOrNull { it.id == sel.id } ?: sel
        FactorDetailDialog(factor = fresh, history = ui.selectedHistory, onDismiss = vm::closeFactor)
    }

    // "See all factors" sheet for one category.
    ui.sheetCategory?.let { sc ->
        val cat: Category = dash?.categories?.firstOrNull { it.id == sc.id } ?: sc
        ModalBottomSheet(onDismissRequest = vm::hideCategory, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(cat.title, style = MaterialTheme.typography.titleLarge)
                cat.factors.forEach { f: Factor -> FactorRow(f, onClick = { vm.hideCategory(); vm.openFactor(f) }) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Header(ui: UiState, vm: AppViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting(ui.profile?.name.orEmpty()), style = MaterialTheme.typography.headlineMedium)
                Text(
                    LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = vm::openSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
        }
        ui.targetsStatus?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

@Composable
private fun SummaryCard(s: Summary) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val kcal = s.kcal
                val over = kcal != null && kcal.pct > 1.1
                ProgressRing(
                    progress = (kcal?.pct ?: 0.0).toFloat(),
                    color = if (over) Palette.status("over") else Palette.category("orange"),
                    modifier = Modifier.size(150.dp),
                    stroke = 14.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(fmt(kcal?.consumed ?: 0.0), style = MaterialTheme.typography.headlineMedium)
                        Text("of ${fmt(kcal?.target ?: 0.0)} kcal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val colors = listOf("purple", "teal", "blue")
                    s.macros.forEachIndexed { i, m -> MacroLine(m, Palette.category(colors.getOrElse(i) { "green" })) }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                AnimatedContent(targetState = s.coach, modifier = Modifier.weight(1f), label = "coach") { text ->
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (s.bmi > 0) {
                Text(
                    "BMI ${fmt(s.bmi)}  ·  ${s.bmiCategory}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MacroLine(m: MiniFactor, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ProgressRing(progress = m.pct.toFloat(), color = color, modifier = Modifier.size(38.dp), stroke = 5.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(m.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${fmt(m.consumed)} / ${fmt(m.target)} ${m.unit}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun MealRow(m: Meal, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.meal.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(m.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${fmt(m.grams)} g  ·  ${fmt(m.kcal)} kcal" + if (m.estimated) "  ·  estimated" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Change quantity") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
        }
    }
}
