package com.healthcoach.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.healthcoach.app.core.Factor
import com.healthcoach.app.core.History
import com.healthcoach.app.ui.theme.Palette
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

/** Detail popup for one factor: today's value, why, where the target comes from, and a 7-day bar chart. */
@Composable
fun FactorDetailDialog(factor: Factor, history: History?, onDismiss: () -> Unit) {
    val color = Palette.status(factor.status)
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(iconFor(factor.icon), contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(factor.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                }
                Text(valueLabel(factor), style = MaterialTheme.typography.headlineSmall)
                Text(Palette.statusLabel(factor.status), color = color, style = MaterialTheme.typography.labelMedium)
                AnimatedBar(progress = factor.pct.toFloat(), color = color, height = 10.dp)
                factor.nudge?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = color) }
                if (factor.partial) {
                    Text(
                        "Some foods you logged have no value for this nutrient, so the total may be too low.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (history != null && history.points.isNotEmpty()) {
                    Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
                    WeekChart(history, color)
                }

                if (factor.tip.isNotBlank()) {
                    Text("Good sources: ${factor.tip}", style = MaterialTheme.typography.bodyMedium)
                }
                if (factor.source.isNotBlank()) {
                    Text(
                        "Target source: ${factor.source}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                factor.weightDelta7d?.let {
                    Text("Change in 7 days: ${if (it > 0) "+" else ""}${fmt(it)} kg", style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Close") }
            }
        }
    }
}

@Composable
private fun WeekChart(h: History, color: androidx.compose.ui.graphics.Color) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(h) { grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val maxValue = max(h.points.maxOf { it.value }, h.target) * 1.15
    val track = MaterialTheme.colorScheme.outline
    Column {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val n = h.points.size
            val slot = size.width / n
            val barW = slot * 0.55f
            h.points.forEachIndexed { i, p ->
                val ratio = if (maxValue > 0) (p.value / maxValue).toFloat() else 0f
                val barH = size.height * ratio * grow.value
                drawRoundRect(
                    color = color,
                    topLeft = Offset(i * slot + (slot - barW) / 2, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(8f, 8f),
                )
            }
            if (h.target > 0 && maxValue > 0) {
                val y = size.height - size.height * (h.target / maxValue).toFloat()
                drawLine(
                    color = track,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            h.points.forEach { p ->
                val label = runCatching {
                    LocalDate.parse(p.date).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
                }.getOrDefault("")
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text("Dashed line = your daily target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
