package com.healthcoach.app.ui.components

import com.healthcoach.app.core.Factor
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToLong

/** 1234.0 -> "1234", 12.34 -> "12.3". */
fun fmt(x: Double): String =
    if (abs(x) >= 100 || abs(x - x.roundToLong()) < 0.05) x.roundToLong().toString() else "%.1f".format(x)

fun greeting(name: String): String {
    val h = LocalTime.now().hour
    val part = when {
        h < 5 -> "Good night"
        h < 12 -> "Good morning"
        h < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    return if (name.isBlank()) part else "$part, ${name.trim().substringBefore(' ')}"
}

fun valueLabel(f: Factor): String = when {
    f.id == "weight" -> "${fmt(f.consumed)} kg" + (f.bmi?.let { "  BMI ${fmt(it)}" } ?: "")
    f.min == null && f.max != null -> "${fmt(f.consumed)} ${f.unit} (limit ${fmt(f.max)})"
    f.target > 0 -> "${fmt(f.consumed)} / ${fmt(f.target)} ${f.unit}"
    else -> "${fmt(f.consumed)} ${f.unit}"
}
