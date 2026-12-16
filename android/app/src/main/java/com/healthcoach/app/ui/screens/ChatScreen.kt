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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.healthcoach.app.ui.AppViewModel
import com.healthcoach.app.ui.UiState
import com.healthcoach.app.ui.components.fmt
import com.healthcoach.app.voice.VoiceController
import com.healthcoach.app.voice.localeFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SUGGESTIONS = listOf(
    "I had two idlis and sambar for breakfast",
    "I drank two glasses of water",
    "How am I doing today?",
)

/** Time between the end of the coach's reply and the next listening turn. */
private const val LISTEN_GAP_MS = 500L

private enum class CallPhase { Listening, Thinking, Speaking, Gap, Ready }

/**
 * Chat and voice in one screen.
 * - Type, or tap the mic to dictate one message (the reply is read aloud).
 * - Tap the call button for a hands-free conversation. The call moves in clear turns:
 *   listening (your turn) → thinking → speaking (coach's turn, tap to interrupt) → short gap → listening.
 *   The mic is off while the coach thinks and speaks, so the phone never records itself.
 * After each message the Rust core saves whatever is fully clear to the local database and the dashboard updates.
 */
@Composable
fun ChatScreen(ui: UiState, vm: AppViewModel) {
    val ctx = LocalContext.current
    val profile = ui.profile
    val voice = remember { VoiceController(ctx) }
    val scope = rememberCoroutineScope()
    var callMode by remember { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf(VoiceController.State.Idle) }
    var partial by remember { mutableStateOf("") }
    var lastVia by remember { mutableStateOf("text") }
    var input by rememberSaveable { mutableStateOf("") }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var awaitingReply by remember { mutableStateOf(false) }
    var gap by remember { mutableStateOf(false) }
    var pendingListen by remember { mutableStateOf<Job?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(profile?.language, profile?.country) {
        voice.locale = localeFor(profile?.language ?: "English", profile?.country ?: "")
    }
    DisposableEffect(Unit) { onDispose { pendingListen?.cancel(); voice.release() } }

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

    fun cancelPendingListen() {
        pendingListen?.cancel()
        pendingListen = null
        gap = false
    }

    /** Starts a listening turn after a short delay. Only runs when the call is still on and nobody is talking. */
    fun scheduleListen(delayMs: Long = LISTEN_GAP_MS) {
        pendingListen?.cancel()
        pendingListen = null
        if (!callMode) return
        gap = delayMs >= 300
        pendingListen = scope.launch {
            delay(delayMs)
            gap = false
            if (callMode && !awaitingReply && !ui.sending && voiceState != VoiceController.State.Speaking) {
                voiceError = null
                voice.listen()
            }
        }
    }

    fun startCall() = withMic {
        cancelPendingListen()
        callMode = true
        lastVia = "voice"
        voiceError = null
        awaitingReply = false
        scheduleListen(120)
    }

    fun endCall() {
        cancelPendingListen()
        callMode = false
        awaitingReply = false
        lastVia = "text"
        partial = ""
        voice.stopAll()
    }

    fun interruptAndTalk() {
        // User talks over the coach: stop the voice at once, then listen after a very short gap.
        cancelPendingListen()
        awaitingReply = false
        voice.stopSpeaking()
        scheduleListen(120)
    }

    SideEffect {
        voice.onPartial = { partial = it }
        voice.onFinal = { text ->
            partial = ""
            gap = false
            // Drop an extra final result while the last one is still being sent.
            if (text.isNotBlank() && !awaitingReply && !ui.sending) {
                awaitingReply = true
                lastVia = "voice"
                vm.send(text, "voice")
            }
        }
        voice.onState = { voiceState = it }
        voice.onSilence = {
            partial = ""
            if (callMode && !awaitingReply && !ui.sending) scheduleListen(400)
        }
        voice.onError = { msg ->
            partial = ""
            voiceError = msg
            // A single failed turn must not end the call. Try again after a longer pause.
            if (callMode && !awaitingReply && !ui.sending) scheduleListen(1500)
        }
    }

    // Read replies aloud. Outside a call only when the user spoke; in a call every reply, then listen again.
    LaunchedEffect(Unit) {
        vm.replies.collect { reply ->
            awaitingReply = false
            cancelPendingListen()
            if (callMode) {
                voice.speak(reply) {
                    if (callMode) scheduleListen(LISTEN_GAP_MS)
                }
            } else if (lastVia == "voice") {
                voice.speak(reply)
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
        if (callMode) awaitingReply = true
        vm.send(text, "text")
    }

    fun close() {
        cancelPendingListen()
        awaitingReply = false
        voice.stopAll()
        callMode = false
        vm.closeChat()
    }

    val phase: CallPhase = when {
        ui.sending -> CallPhase.Thinking
        gap -> CallPhase.Gap
        voiceState == VoiceController.State.Listening -> CallPhase.Listening
        voiceState == VoiceController.State.Speaking -> CallPhase.Speaking
        else -> CallPhase.Ready
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Column(Modifier.weight(1f)) {
                Text("Your coach", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (callMode) "On a call · turn by turn" else "Chat or talk. I'll log it for you.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledIconButton(
                onClick = { if (callMode) endCall() else startCall() },
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (callMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                ),
            ) {
                Icon(if (callMode) Icons.Filled.CallEnd else Icons.Filled.Call, contentDescription = if (callMode) "End call" else "Start call")
            }
        }

        if (callMode) {
            CallPanel(
                phase = phase,
                partial = partial,
                onInterrupt = ::interruptAndTalk,
                onTalk = { scheduleListen(0) },
            )
        }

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
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Saved to your diary", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            ui.lastLogged.forEach {
                                Text(
                                    "${it.name}  ·  ${fmt(it.grams)} g  ·  ${fmt(it.kcal)} kcal",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                val origin = when {
                                    it.source.isNotBlank() -> "Data: ${it.source}"
                                    it.estimated -> "Data: estimate"
                                    else -> ""
                                }
                                if (origin.isNotBlank()) {
                                    Text(
                                        origin + if (it.estimated && it.source.isNotBlank()) " (approximate)" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    )
                                }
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
                placeholder = { Text(if (callMode) "Or type your answer…" else "Type what you ate…") },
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

private val TURN_TEAL = Color(0xFF2BB0A6)
private val TURN_ORANGE = Color(0xFFF4893B)
private val TURN_GREEN = Color(0xFF2E7D5B)
private val TURN_GREY = Color(0xFF8A9A90)

@Composable
private fun CallPanel(phase: CallPhase, partial: String, onInterrupt: () -> Unit, onTalk: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "call")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (phase == CallPhase.Ready || phase == CallPhase.Gap) 1f else 1.10f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "call-scale",
    )
    val color = when (phase) {
        CallPhase.Listening -> TURN_TEAL
        CallPhase.Thinking -> TURN_ORANGE
        CallPhase.Speaking -> TURN_GREEN
        CallPhase.Gap, CallPhase.Ready -> TURN_GREY
    }
    val title = when (phase) {
        CallPhase.Listening -> "Your turn — I'm listening"
        CallPhase.Thinking -> "Thinking about your answer…"
        CallPhase.Speaking -> "Coach is speaking"
        CallPhase.Gap -> "Your turn in a moment…"
        CallPhase.Ready -> "Ready for your turn"
    }
    val hint = when (phase) {
        CallPhase.Listening -> "Speak when you are ready. I wait for you to finish."
        CallPhase.Thinking -> "Please wait. The coach will answer, then listen again."
        CallPhase.Speaking -> "Tap below to interrupt and speak."
        CallPhase.Gap -> "A short gap, so the mic does not hear the end of the reply."
        CallPhase.Ready -> "Tap the mic below to talk. You can also type."
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SpeakerChip("You", active = phase == CallPhase.Listening, color = TURN_TEAL, activeLabel = "You · speaking")
                SpeakerChip(
                    "Coach",
                    active = phase == CallPhase.Thinking || phase == CallPhase.Speaking,
                    color = TURN_ORANGE,
                    activeLabel = if (phase == CallPhase.Thinking) "Coach · thinking" else "Coach · speaking",
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.size(76.dp).scale(scale).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    if (phase == CallPhase.Ready) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = Color.White)
                    } else {
                        Waveform(Color.White)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            if (partial.isNotBlank() && phase == CallPhase.Listening) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "You: $partial",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            when (phase) {
                CallPhase.Speaking -> Button(onClick = onInterrupt) { Text("Interrupt & talk") }
                CallPhase.Ready -> Button(onClick = onTalk) {
                    Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tap to talk")
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun SpeakerChip(label: String, active: Boolean, color: Color, activeLabel: String) {
    val bg = if (active) color else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        if (active) activeLabel else label,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
    )
}

@Composable
private fun Waveform(color: Color) {
    val wave = rememberInfiniteTransition(label = "wave")
    val h1 by wave.animateFloat(0.35f, 1f, infiniteRepeatable(tween(380), RepeatMode.Reverse), label = "w1")
    val h2 by wave.animateFloat(1f, 0.35f, infiniteRepeatable(tween(480), RepeatMode.Reverse), label = "w2")
    val h3 by wave.animateFloat(0.5f, 1f, infiniteRepeatable(tween(330), RepeatMode.Reverse), label = "w3")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(h1, h2, h3).forEach { h ->
            Box(Modifier.width(4.dp).height((22f * h).dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}
