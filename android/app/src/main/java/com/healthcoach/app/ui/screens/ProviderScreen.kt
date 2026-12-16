package com.healthcoach.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.healthcoach.app.core.ProviderInfo

/**
 * The user picks a provider and pastes a key. Base URL, model and protocol are chosen by the Rust core.
 * Providers are grouped Free, Free trial, Paid (the grouping comes from `tier` in providers.rs).
 */
@Composable
fun ProviderScreen(
    providers: List<ProviderInfo>,
    connecting: Boolean,
    error: String?,
    canCancel: Boolean,
    onConnect: (providerId: String, key: String) -> Unit,
    onCancel: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val groups = listOf("free" to "Free", "trial" to "Free trial", "paid" to "Paid")

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Connect your AI", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Pick a provider and paste your API key. That's all. The app sets up the rest. Your key is stored encrypted on this phone and is only sent to the provider you choose.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            groups.forEach { (tier, title) ->
                val list = providers.filter { it.tier == tier }
                if (list.isNotEmpty()) {
                    item(key = "h_$tier") {
                        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                    items(list, key = { it.id }) { p ->
                        ProviderCard(
                            p = p,
                            expanded = selected == p.id,
                            key = key,
                            show = show,
                            connecting = connecting,
                            onSelect = { selected = if (selected == p.id) "" else p.id; key = "" },
                            onKey = { key = it },
                            onToggleShow = { show = !show },
                            onGetKey = { runCatching { uri.openUri(p.keyUrl) } },
                            onConnect = { onConnect(p.id, key) },
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }

        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp))
        }
        if (canCancel) {
            TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text("Keep my current provider") }
        }
    }
}

@Composable
private fun ProviderCard(
    p: ProviderInfo,
    expanded: Boolean,
    key: String,
    show: Boolean,
    connecting: Boolean,
    onSelect: () -> Unit,
    onKey: (String) -> Unit,
    onToggleShow: () -> Unit,
    onGetKey: () -> Unit,
    onConnect: () -> Unit,
) {
    Card(
        onClick = onSelect,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (expanded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (expanded) 4.dp else 1.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (p.connected) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Connected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.size(8.dp))
                TierBadge(p.tier)
            }
            Text(p.limits, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(p.voice, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = key,
                        onValueChange = onKey,
                        label = { Text("Paste your API key") },
                        singleLine = true,
                        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = onToggleShow) {
                                Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Show or hide key")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = onGetKey, modifier = Modifier.weight(1f)) { Text("Get a key") }
                        Button(onClick = onConnect, enabled = key.isNotBlank() && !connecting, modifier = Modifier.weight(1f)) {
                            if (connecting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Connect")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TierBadge(tier: String) {
    val (label, color) = when (tier) {
        "free" -> "Free" to MaterialTheme.colorScheme.primary
        "trial" -> "Trial" to MaterialTheme.colorScheme.secondary
        else -> "Paid" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
        Text(label, color = color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
