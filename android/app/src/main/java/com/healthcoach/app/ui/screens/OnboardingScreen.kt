@file:OptIn(ExperimentalLayoutApi::class)

package com.healthcoach.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.healthcoach.app.core.Profile
import com.healthcoach.app.ui.components.AnimatedBar
import com.healthcoach.app.ui.components.fmt
import com.healthcoach.app.voice.LANGUAGES

private val COUNTRIES = listOf("India", "United States", "United Kingdom", "Canada", "Australia", "Singapore", "UAE", "Pakistan", "Bangladesh", "Sri Lanka", "Nepal", "Germany")
private val CONDITIONS = listOf(
    "Diabetes", "Pre-diabetes", "High blood pressure", "High cholesterol", "Thyroid problem", "PCOS/PCOD",
    "Anaemia", "Heart disease", "Kidney disease", "Osteoporosis", "Pregnant", "Breastfeeding", "None",
)
private val DECIMAL = Regex("""\d{0,3}(\.\d?)?""")

@Composable
fun OnboardingScreen(
    initial: Profile?,
    saving: Boolean,
    error: String?,
    onSave: (Profile) -> Unit,
    onCancel: (() -> Unit)?,
) {
    val p = initial ?: Profile()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(p.name) }
    var age by rememberSaveable { mutableStateOf(if (p.age > 0) p.age.toString() else "") }
    var gender by rememberSaveable { mutableStateOf(p.gender) }
    var height by rememberSaveable { mutableStateOf(if (p.heightCm > 0) fmt(p.heightCm) else "") }
    var weight by rememberSaveable { mutableStateOf(if (p.weightKg > 0) fmt(p.weightKg) else "") }
    var country by rememberSaveable { mutableStateOf(p.country) }
    var region by rememberSaveable { mutableStateOf(p.state) }
    var city by rememberSaveable { mutableStateOf(p.city) }
    var language by rememberSaveable { mutableStateOf(p.language) }
    var diet by rememberSaveable { mutableStateOf(p.diet) }
    var activity by rememberSaveable { mutableStateOf(p.activity) }
    var goal by rememberSaveable { mutableStateOf(p.goal) }
    var conditions by rememberSaveable { mutableStateOf(p.conditions.joinToString("|")) }
    var allergies by rememberSaveable { mutableStateOf(p.allergies.joinToString(", ")) }

    val ageN = age.toIntOrNull()
    val heightN = height.toDoubleOrNull()
    val weightN = weight.toDoubleOrNull()
    val step0Ok = ageN != null && ageN in 5..110 && heightN != null && heightN in 80.0..250.0 && weightN != null && weightN in 15.0..350.0
    val step1Ok = country.isNotBlank()
    val canNext = when (step) {
        0 -> step0Ok
        1 -> step1Ok
        else -> true
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(
            if (onCancel != null) "Edit your profile" else "Let's set up your coach",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            "A few quick questions so your coach knows your body, your region and your health. Everything stays on this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        AnimatedBar(progress = (step + 1) / 3f, color = MaterialTheme.colorScheme.primary, height = 6.dp)
        Spacer(Modifier.height(16.dp))

        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "onboarding-step",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (s) {
                    0 -> {
                        SectionTitle("About you")
                        OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            age, { v -> if (v.length <= 3 && v.all { it.isDigit() }) age = v },
                            label = { Text("Age") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                        )
                        Label("Gender")
                        Chips(listOf("male" to "Male", "female" to "Female", "other" to "Other"), gender) { gender = it }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                height, { v -> if (DECIMAL.matches(v)) height = v },
                                label = { Text("Height (cm)") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                weight, { v -> if (DECIMAL.matches(v)) weight = v },
                                label = { Text("Weight (kg)") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                            )
                        }
                        if (heightN != null && weightN != null && heightN >= 80 && weightN >= 15) {
                            val bmi = weightN / ((heightN / 100) * (heightN / 100))
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                                Text(
                                    "Your BMI is ${fmt(bmi)}, calculated by the app.",
                                    modifier = Modifier.padding(14.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        if (ageN != null && ageN < 18) {
                            Text(
                                "Targets for children and teens are approximate. Please check them with a doctor.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    1 -> {
                        SectionTitle("Where you live")
                        Text(
                            "Guidelines and everyday foods differ by country, state and city, so your coach uses them.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(country, { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Chips(COUNTRIES.map { it to it }, country) { country = it }
                        OutlinedTextField(region, { region = it }, label = { Text("State or region") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(city, { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Label("Language for your coach")
                        Chips(LANGUAGES.map { it to it }, language) { language = it }
                    }

                    else -> {
                        SectionTitle("Health and habits")
                        Label("What do you eat?")
                        Chips(listOf("veg" to "Vegetarian", "non_veg" to "Non-vegetarian", "eggetarian" to "Eggetarian", "vegan" to "Vegan"), diet) { diet = it }
                        Label("How active are you?")
                        Chips(
                            listOf("sedentary" to "Mostly sitting", "light" to "Light", "moderate" to "Moderate", "active" to "Active", "very_active" to "Very active"),
                            activity,
                        ) { activity = it }
                        Label("Your goal")
                        Chips(listOf("maintain" to "Stay healthy", "lose" to "Lose weight", "gain" to "Gain weight"), goal) { goal = it }
                        Label("Any health conditions? (pick all that apply)")
                        val chosen = conditions.split("|").filter { it.isNotBlank() }.toSet()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CONDITIONS.forEach { c ->
                                FilterChip(
                                    selected = c in chosen,
                                    onClick = {
                                        val next = if (c in chosen) chosen - c else if (c == "None") setOf(c) else (chosen - "None") + c
                                        conditions = next.joinToString("|")
                                    },
                                    label = { Text(c) },
                                )
                            }
                        }
                        OutlinedTextField(
                            allergies, { allergies = it },
                            label = { Text("Allergies or foods to avoid (comma separated)") }, modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Health Coach gives general guidance and is not medical advice.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) {
                OutlinedButton(onClick = { step -= 1 }, modifier = Modifier.weight(1f)) { Text("Back") }
            } else if (onCancel != null) {
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
            }
            Button(
                onClick = {
                    if (step < 2) {
                        step += 1
                    } else {
                        onSave(
                            Profile(
                                name = name.trim(),
                                age = ageN ?: 0,
                                gender = gender,
                                heightCm = heightN ?: 0.0,
                                weightKg = weightN ?: 0.0,
                                country = country.trim(),
                                state = region.trim(),
                                city = city.trim(),
                                diet = diet,
                                activity = activity,
                                goal = goal,
                                conditions = conditions.split("|").filter { it.isNotBlank() && it != "None" },
                                allergies = allergies.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                                language = language,
                            ),
                        )
                    }
                },
                enabled = canNext && !saving,
                modifier = Modifier.weight(1f),
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(if (step < 2) "Next" else "Finish")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}
