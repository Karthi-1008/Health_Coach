package com.healthcoach.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.healthcoach.app.core.Category
import com.healthcoach.app.core.Factor
import com.healthcoach.app.ui.theme.Palette

/**
 * One health-factor category as an animated flashcard.
 * Front: progress ring, headline and the top 3 factors. Back (tap to flip): the top 5 factors with nudges.
 * Cards that need attention pulse gently (the dashboard already sorts them to the top).
 */
@Composable
fun CategoryFlashCard(
    cat: Category,
    onFactor: (Factor) -> Unit,
    onSeeAll: (Category) -> Unit,
    modifier: Modifier = Modifier,
) {
    var flipped by rememberSaveable(cat.id) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "flip",
    )
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (cat.attention && !flipped) 1.02f else 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse",
    )
    val accent = Palette.category(cat.color)

    Card(
        onClick = { flipped = !flipped },
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 16f * density
                scaleX = pulse
                scaleY = pulse
            }
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (cat.attention) 6.dp else 2.dp),
    ) {
        if (rotation <= 90f) {
            Front(cat, accent, onFactor)
        } else {
            Box(Modifier.graphicsLayer { rotationY = 180f }) { Back(cat, accent, onFactor, onSeeAll) }
        }
    }
}

@Composable
private fun Front(cat: Category, accent: androidx.compose.ui.graphics.Color, onFactor: (Factor) -> Unit) {
    Column(Modifier.padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(progress = cat.ringPct.toFloat(), color = accent, modifier = Modifier.size(76.dp), stroke = 9.dp) {
                Icon(iconFor(cat.icon), contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(cat.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    cat.headline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cat.attention) Palette.status("low") else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${cat.onTrack} of ${cat.total} on track",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Filled.Autorenew, contentDescription = "Flip card", tint = accent.copy(alpha = 0.7f))
        }
        val shown = cat.factors.filter { it.status != "nodata" }.take(3)
        if (shown.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            shown.forEach {
                FactorRow(it, onClick = { onFactor(it) }, showNudge = false)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun Back(
    cat: Category,
    accent: androidx.compose.ui.graphics.Color,
    onFactor: (Factor) -> Unit,
    onSeeAll: (Category) -> Unit,
) {
    Column(Modifier.padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(iconFor(cat.icon), contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(cat.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("tap to flip back", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        cat.factors.take(5).forEach {
            FactorRow(it, onClick = { onFactor(it) }, showNudge = true)
            Spacer(Modifier.height(8.dp))
        }
        if (cat.factors.size > 5) {
            TextButton(onClick = { onSeeAll(cat) }) { Text("See all ${cat.factors.size} factors") }
        }
    }
}

/** One factor: icon, name, value, animated progress bar and (optionally) the coach nudge. */
@Composable
fun FactorRow(f: Factor, onClick: () -> Unit, modifier: Modifier = Modifier, showNudge: Boolean = true) {
    val color = Palette.status(f.status)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(iconFor(f.icon), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                f.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(valueLabel(f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedBar(progress = f.pct.toFloat(), color = color)
        if (f.partial) {
            Text(
                "Partial data: some foods have no value for this yet",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showNudge && f.nudge != null) {
            Text(f.nudge, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

/** Compact card for the horizontal "For you" row. */
@Composable
fun FactorMiniCard(f: Factor, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = Palette.status(f.status)
    Card(
        onClick = onClick,
        modifier = modifier.width(150.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ProgressRing(progress = f.pct.toFloat(), color = color, modifier = Modifier.size(64.dp), stroke = 7.dp) {
                Icon(iconFor(f.icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            }
            Text(f.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (f.status == "nodata") "No data yet" else "${(f.pct * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
