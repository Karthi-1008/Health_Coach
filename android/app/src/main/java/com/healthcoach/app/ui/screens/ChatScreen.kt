@file:OptIn(ExperimentalLayoutApi::class)

package com.healthcoach.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.healthcoach.app.ui.AppViewModel
import com.healthcoach.app.ui.UiState
import com.healthcoach.app.ui.components.fmt
import com.healthcoach.app.voice.VoiceController
import com.healthcoach.app.voice.localeFor

private val SUGGESTIONS = listOf(
    "I had two idlis and sambar for breakfast",
    "I drank two glasses of water",
    "How am I doing today?",
)

/**
 * Chat and voice in one screen.
 * - Type, or tap the mic to dictate one message (the reply is read aloud).
 * - Tap the call button for a hands-free conversation: listen, think, speak, listen again.
 * After each message the Rust core saves whatever is fully clear to the local database and the dashboard updates.
 */
@Composable
fun ChatScreen(ui: UiState, vm: AppViewModel) {
    val ctx = LocalContext.current
    val profile = ui.profile
    val voice = remember { VoiceController(ctx) }
    var callMode by remember { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf(VoiceController.State.Idle) }
    var partial by remember { mutableStateOf("") }
    var lastVia by remember { mutableStateOf("text") }
    var input by rememberSaveable { mutableStateOf("") }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(profile?.language, profile?.country) {
        voice.locale = localeFor(profile?.language ?: "English", profile?.country ?: "")
    }
    DisposableEffect(Unit) { onDispose { voice.release() } }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingAction?.invoke() else voiceError = "The microphone permission is needed for voice. You can still type."
        pendingAction = null
    }
    fun withMic(action: () -> Unit) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            pendingAction = action
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    SideEffect {
        voice.onPartial = { partial = it }
        voice.onFinal = { text ->
            partial = ""
            lastVia = "voice"
            vm.send(text, "voice")
        }
        voice.onState = { voiceState = it }
        voice.onSilence = {
            partial = ""
            if (callMode) voice.listen()
        }
        voice.onError = { msg ->
            voiceError = msg
            callMode = false
        }
    }

    // Read replies aloud when the user spoke; keep the call going.
    LaunchedEffect(Unit) {
        vm.replies.collect { reply ->
            if (lastVia == "voice") {
                voice.speak(reply) { if (callMode) voice.listen() }
            } else if (callMode) {
                voice.listen()
            }
        }
    }

    LaunchedEffect(ui.messages.size, ui.sending) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        lastVia = "text"
        voice.stopSpeaking()
        vm.send(text, "text")
    }

    fun close() {
        voice.stopAll()
        callMode = false
        vm.closeChat()
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                Text("Your coach", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (callMode) "On a call" else "Chat or talk. I'll log it for you.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledIconButton(
                onClick = {
                    if (callMode) {
                        callMode = false
                        lastVia = "text"
                        voice.stopAll()
                    } else {
                        withMic {
                            callMode = true
                            lastVia = "voice"
                            voiceError = null
                            voice.listen()
                        }
                    }
                },
                modifier = Modifier.size(44.dp),
            ) {
                Icon(if (callMode) Icons.Filled.CallEnd else Icons.Filled.Call, contentDescription = if (callMode) "End call" else "Start call")
            }
        }

        if (callMode) CallPanel(voiceState, partial, ui.sending)

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (ui.messages.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 24.dp)) {
                        Text(
                            "Hi${profile?.name?.takeIf { it.isNotBlank() }?.let { " ${it.substringBefore(' ')}" } ?: ""}! Tell me what you ate or drank today, or ask how you're doing.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SUGGESTIONS.forEach { s -> AssistChip(onClick = { lastVia = "text"; vm.send(s, "text") }, label = { Text(s) }) }
                        }
                    }
                }
            }
            itemsIndexed(ui.messages) { _, m -> Bubble(m.text, mine = m.role == "user") }
            if (ui.sending) item { Text("Thinking…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (ui.lastLogged.isNotEmpty() && !ui.sending) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Saved to your diary", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            ui.lastLogged.forEach {
                                Text(
                                    "${it.name}  ·  ${fmt(it.grams)} g  ·  ${fmt(it.kcal)} kcal" + if (it.estimated) "  (estimated)" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }

        voiceError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp))
        }

        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Type what you ate…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            if (!callMode) {
                IconButton(onClick = {
                    withMic {
                        lastVia = "voice"
                        voiceError = null
                        voice.listen()
                    }
                }) { Icon(Icons.Filled.Mic, contentDescription = "Speak", tint = MaterialTheme.colorScheme.primary) }
            }
            FilledIconButton(onClick = ::send, enabled = input.isNotBlank() && !ui.sending) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            text,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                .background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CallPanel(state: VoiceController.State, partial: String, thinking: Boolean) {
    val pulse = rememberInfiniteTransition(label = "call")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (state == VoiceController.State.Idle && !thinking) 1f else 1.18f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "call-scale",
    )
    val label = when {
        thinking -> "Thinking…"
        state == VoiceController.State.Listening -> "Listening…"
        state == VoiceController.State.Speaking -> "Speaking…"
        else -> "Ready"
    }
    val color = when {
        thinking -> MaterialTheme.colorScheme.secondary
        state == VoiceController.State.Speaking -> MaterialTheme.colorScheme.primary
        else -> Color(0xFF2BB0A6)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(84.dp).scale(scale).clip(CircleShape).background(color.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Mic, contentDescription = null, tint = Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
        if (partial.isNotBlank()) {
            Text(
                partial,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}
