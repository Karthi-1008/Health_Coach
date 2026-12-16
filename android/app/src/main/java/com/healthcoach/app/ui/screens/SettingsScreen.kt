package com.healthcoach.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.healthcoach.app.ui.AppViewModel
import com.healthcoach.app.ui.UiState
import com.healthcoach.app.ui.components.fmt
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(ui: UiState, vm: AppViewModel) {
    val profile = ui.profile
    val providerName = ui.providers.firstOrNull { it.id == ui.connectedProviderId }?.name ?: ui.connectedProviderId.ifEmpty { "None" }
    var usda by remember(ui.usdaKey) { mutableStateOf(ui.usdaKey) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::closeSettings) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            SettingsCard("Your profile") {
                if (profile != null) {
                    Text(
                        listOf(profile.name.ifBlank { "You" }, "${profile.age} yrs", profile.gender).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "${fmt(profile.heightCm)} cm  ·  ${fmt(profile.weightKg)} kg  ·  BMI ${fmt(profile.bmi)} (${profile.bmiCategory})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        listOf(profile.city, profile.state, profile.country).filter { it.isNotBlank() }.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = vm::editProfile) { Text("Edit profile") }
            }

            SettingsCard("AI provider") {
                Text("Connected: $providerName", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Your key is stored encrypted on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = vm::changeProvider) { Text("Change provider or key") }
            }

            SettingsCard("Daily targets") {
                Text(
                    "Targets start from WHO and standard reference values. Tap below to let your AI adjust them for your age, country and health conditions, using a web search.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                ui.targetsStatus?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                Button(onClick = vm::refreshTargets) { Text("Refresh my targets") }
            }

            SettingsCard("Reminders") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Water and nutrient reminders", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = ui.remindersEnabled, onCheckedChange = vm::setReminders)
                }
            }

            SettingsCard("Food database") {
                Text(
                    "Optional: paste your own free USDA FoodData Central key (api.data.gov) for a higher food lookup limit.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(usda, { usda = it }, label = { Text("USDA API key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.setUsdaKey(usda) }, enabled = !ui.usdaChecking) {
                        Text(if (ui.usdaChecking) "Checking…" else "Save key")
                    }
                    OutlinedButton(onClick = vm::checkFoodDb, enabled = !ui.usdaChecking) { Text("Test connection") }
                }
                val db = ui.foodDb
                if (db != null) {
                    Text(
                        "In use: ${db.using}" + if (db.keyHint.isNotBlank()) " (${db.keyHint})" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    db.last?.let { last ->
                        val when_ = runCatching { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(last.at * 1000)) }.getOrDefault("")
                        Text(
                            "Last lookup: ${last.query} → ${last.source} (USDA: ${last.usda})" + if (when_.isNotBlank()) " · $when_" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } ?: Text(
                        "No food looked up yet in this session. The card in chat shows the source for each saved food.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ui.usdaMessage?.let {
                    val good = ui.foodDb?.ok == true
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }

            Text(
                "Health Coach 0.1.0. Your health data stays in a database on this phone. Only the text of your chat goes to the AI provider you chose. This app gives general guidance and is not medical advice.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
